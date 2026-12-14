package com.example.data.cloud

import com.example.domain.BuiltBusRoute
import com.example.domain.BusRouteLocalSchemaValidator
import com.example.domain.BusRouteTrigger
import com.example.domain.DriverBridgeAccessPolicy
import com.example.domain.MemberAccessProfile
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * Abstraction for batch-writing `organisations/{orgId}/busRoutes/{busKey}` so
 * [BusRoutePublisher] is 100% JVM unit-testable without Android/Firebase dependencies.
 */
interface BusRouteBatchWriter {
    suspend fun writeBatch(orgId: String, routes: List<BuiltBusRoute>): Result<Int>
}

class FirestoreBusRouteBatchWriter(
    private val dbProvider: () -> FirebaseFirestore
) : BusRouteBatchWriter {

    override suspend fun writeBatch(orgId: String, routes: List<BuiltBusRoute>): Result<Int> {
        if (orgId.isBlank() || routes.isEmpty()) return Result.success(0)
        return runCatching {
            val db = dbProvider()
            val col = db.collection("organisations").document(orgId).collection("busRoutes")
            var written = 0
            for (chunk in routes.chunked(MAX_BATCH_SIZE)) {
                val batch = db.batch()
                var ops = 0
                for (route in chunk) {
                    batch.set(col.document(route.busKey), route.payload)
                    ops++
                }
                if (ops > 0) {
                    batch.commit().await()
                    written += ops
                }
            }
            written
        }
    }

    companion object {
        const val MAX_BATCH_SIZE: Int = 400
    }
}

data class BusRouteTriggerEvent(
    val trigger: BusRouteTrigger,
    val outcome: String,
    val timestampMs: Long,
    val shiftCount: Int,
    val stopCount: Int,
    val truncated: Boolean,
    val documentBytes: Int
)

data class BusRoutePublishDiagnostics(
    val busKey: String,
    val lastPublishedAtMs: Long = 0L,
    val lastDocumentBytes: Int = 0,
    val lastTruncated: Boolean = false,
    val shiftCount: Int = 0,
    val stopCount: Int = 0,
    val recentTriggers: List<BusRouteTriggerEvent> = emptyList()
)

/**
 * TASK M17 — Debounced, batched (`<= 400`), SHA-256 hash-deduplicated publisher for
 * `organisations/{orgId}/busRoutes/{busKey}`.
 *
 * Mirrors [BusSummaryPublisher] and [BusViewerPublisher]:
 * - Permission gated to Owner or active staff with `transport == EDIT` or `settings == EDIT`
 *   (matching `firestore.rules` `match /busRoutes/{I}` `N5`).
 * - Validates every document locally via [BusRouteLocalSchemaValidator] before writing.
 * - Records writes/skips/failures to [WriteMeter] under `"busRoutes"`.
 * - Queues failed writes for quiet retry without crashing or blocking the UI.
 */
class BusRoutePublisher(
    private val writer: BusRouteBatchWriter,
    private val scope: CoroutineScope,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val onQuietFailure: (String) -> Unit = {}
) {
    private val mutex = Mutex()
    private val pendingByKey = LinkedHashMap<String, PendingEntry>()
    private val lastPublishedHashByKey = HashMap<String, String>()
    private val failedRetryQueue = LinkedHashMap<String, PendingEntry>()
    private var debounceJob: Job? = null
    private var retryJob: Job? = null

    private val _routeDiagnostics = MutableStateFlow<Map<String, BusRoutePublishDiagnostics>>(emptyMap())
    val routeDiagnostics: StateFlow<Map<String, BusRoutePublishDiagnostics>> = _routeDiagnostics.asStateFlow()

    private data class PendingEntry(
        val orgId: String,
        val route: BuiltBusRoute,
        val trigger: BusRouteTrigger,
        val forceWrite: Boolean = false
    )

    fun enqueue(
        orgId: String,
        route: BuiltBusRoute,
        trigger: BusRouteTrigger,
        forceWrite: Boolean = false
    ) {
        if (orgId.isBlank() || route.busKey.isBlank()) return
        scope.launch {
            val cacheKey = "$orgId::${route.busKey}"
            mutex.withLock {
                if (!forceWrite && lastPublishedHashByKey[cacheKey] == route.routeHash) {
                    WriteMeter.recordSkippedUnchanged(COLLECTION_LABEL, 1)
                    recordTriggerLocked(route, trigger, "SKIPPED_UNCHANGED", publishedAtMs = null)
                    return@withLock
                }
                pendingByKey[cacheKey] = PendingEntry(orgId, route, trigger, forceWrite)
                scheduleFlushLocked()
            }
        }
    }

    fun enqueueIfPermitted(
        orgId: String,
        schoolDocId: String,
        accessProfile: MemberAccessProfile?,
        route: BuiltBusRoute,
        trigger: BusRouteTrigger,
        forceWrite: Boolean = false
    ): Boolean {
        if (!DriverBridgeAccessPolicy.canManageDriverLinks(accessProfile, schoolDocId)) {
            return false
        }
        enqueue(orgId, route, trigger, forceWrite)
        return true
    }

    suspend fun publishImmediate(
        orgId: String,
        route: BuiltBusRoute,
        trigger: BusRouteTrigger = BusRouteTrigger.MANUAL_SYNC,
        forceWrite: Boolean = false
    ): Result<Boolean> {
        if (orgId.isBlank() || route.busKey.isBlank()) {
            return Result.failure(IllegalArgumentException("orgId and busKey are required"))
        }
        val validation = BusRouteLocalSchemaValidator.validate(orgId, route.busKey, route.payload)
        if (!validation.valid) {
            return Result.failure(IllegalArgumentException(validation.failureReasonEn))
        }
        val cacheKey = "$orgId::${route.busKey}"
        if (!forceWrite) {
            val same = mutex.withLock { lastPublishedHashByKey[cacheKey] == route.routeHash }
            if (same) {
                mutex.withLock {
                    pendingByKey.remove(cacheKey)
                    WriteMeter.recordSkippedUnchanged(COLLECTION_LABEL, 1)
                    recordTriggerLocked(route, trigger, "SKIPPED_UNCHANGED", publishedAtMs = null)
                }
                return Result.success(false)
            }
        }
        val res = writer.writeBatch(orgId, listOf(route))
        return res.fold(
            onSuccess = {
                val now = nowProvider()
                mutex.withLock {
                    lastPublishedHashByKey[cacheKey] = route.routeHash
                    pendingByKey.remove(cacheKey)
                    failedRetryQueue.remove(cacheKey)
                    WriteMeter.recordWrite(COLLECTION_LABEL, 1)
                    recordTriggerLocked(route, trigger, "WRITTEN_IMMEDIATE", publishedAtMs = now)
                }
                Result.success(true)
            },
            onFailure = { e ->
                mutex.withLock {
                    failedRetryQueue[cacheKey] = PendingEntry(orgId, route, trigger, forceWrite)
                    WriteMeter.recordFailure(COLLECTION_LABEL, 1)
                    recordTriggerLocked(route, trigger, "FAILED_QUEUED", publishedAtMs = null)
                    scheduleRetryLocked()
                }
                onQuietFailure("Bus route sync queued for retry: ${e.message.orEmpty()}")
                Result.failure(e)
            }
        )
    }

    suspend fun flushNow(): Int {
        val batchItems: List<PendingEntry> = mutex.withLock {
            debounceJob?.cancel()
            debounceJob = null
            if (pendingByKey.isEmpty() && failedRetryQueue.isEmpty()) return 0
            val merged = LinkedHashMap<String, PendingEntry>(failedRetryQueue)
            merged.putAll(pendingByKey)
            pendingByKey.clear()
            failedRetryQueue.clear()
            merged.values.toList()
        }
        if (batchItems.isEmpty()) return 0

        var totalWritten = 0
        val byOrg = batchItems.groupBy { it.orgId }
        for ((orgId, entries) in byOrg) {
            val validEntries = ArrayList<PendingEntry>(entries.size)
            for (entry in entries) {
                val cacheKey = "$orgId::${entry.route.busKey}"
                val same = mutex.withLock { !entry.forceWrite && lastPublishedHashByKey[cacheKey] == entry.route.routeHash }
                if (same) {
                    mutex.withLock {
                        WriteMeter.recordSkippedUnchanged(COLLECTION_LABEL, 1)
                        recordTriggerLocked(entry.route, entry.trigger, "SKIPPED_UNCHANGED", publishedAtMs = null)
                    }
                    continue
                }
                val v = BusRouteLocalSchemaValidator.validate(orgId, entry.route.busKey, entry.route.payload)
                if (!v.valid) {
                    mutex.withLock {
                        WriteMeter.recordFailure(COLLECTION_LABEL, 1)
                        recordTriggerLocked(entry.route, entry.trigger, "SCHEMA_REJECTED", publishedAtMs = null)
                    }
                    continue
                }
                validEntries.add(entry)
            }
            if (validEntries.isEmpty()) continue

            for (chunk in validEntries.chunked(FirestoreBusRouteBatchWriter.MAX_BATCH_SIZE)) {
                val res = writer.writeBatch(orgId, chunk.map { it.route })
                res.fold(
                    onSuccess = { count ->
                        totalWritten += count
                        val now = nowProvider()
                        mutex.withLock {
                            WriteMeter.recordWrite(COLLECTION_LABEL, count)
                            for (entry in chunk) {
                                lastPublishedHashByKey["$orgId::${entry.route.busKey}"] = entry.route.routeHash
                                recordTriggerLocked(entry.route, entry.trigger, "WRITTEN", publishedAtMs = now)
                            }
                        }
                    },
                    onFailure = { e ->
                        mutex.withLock {
                            WriteMeter.recordFailure(COLLECTION_LABEL, chunk.size)
                            for (entry in chunk) {
                                failedRetryQueue["$orgId::${entry.route.busKey}"] = entry
                                recordTriggerLocked(entry.route, entry.trigger, "FAILED_QUEUED", publishedAtMs = null)
                            }
                            scheduleRetryLocked()
                        }
                        onQuietFailure("Bus route sync queued for retry (${chunk.size}): ${e.message.orEmpty()}")
                    }
                )
            }
        }
        return totalWritten
    }

    fun clearSessionCaches() {
        debounceJob?.cancel()
        debounceJob = null
        retryJob?.cancel()
        retryJob = null
        pendingByKey.clear()
        lastPublishedHashByKey.clear()
        failedRetryQueue.clear()
        _routeDiagnostics.value = emptyMap()
    }

    private fun scheduleFlushLocked() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            flushNow()
        }
    }

    private fun scheduleRetryLocked() {
        if (retryJob?.isActive == true) return
        retryJob = scope.launch {
            if (retryDelayMs > 0L) delay(retryDelayMs)
            val hasWork = mutex.withLock { failedRetryQueue.isNotEmpty() }
            if (hasWork) {
                flushNow()
            }
        }
    }

    private fun recordTriggerLocked(
        route: BuiltBusRoute,
        trigger: BusRouteTrigger,
        outcome: String,
        publishedAtMs: Long?
    ) {
        val current = LinkedHashMap(_routeDiagnostics.value)
        val prev = current[route.busKey] ?: BusRoutePublishDiagnostics(busKey = route.busKey)
        val totalStops = route.shifts.firstOrNull()?.stops?.size ?: 0
        val event = BusRouteTriggerEvent(
            trigger = trigger,
            outcome = outcome,
            timestampMs = publishedAtMs ?: nowProvider(),
            shiftCount = route.shifts.size,
            stopCount = totalStops,
            truncated = route.truncated,
            documentBytes = route.estimatedBytes
        )
        val events = (listOf(event) + prev.recentTriggers).take(MAX_RECENT_TRIGGERS)
        current[route.busKey] = prev.copy(
            lastPublishedAtMs = publishedAtMs ?: prev.lastPublishedAtMs,
            lastDocumentBytes = route.estimatedBytes,
            lastTruncated = route.truncated,
            shiftCount = route.shifts.size,
            stopCount = totalStops,
            recentTriggers = events
        )
        _routeDiagnostics.value = current
    }

    companion object {
        const val COLLECTION_LABEL: String = "busRoutes"
        const val DEFAULT_DEBOUNCE_MS: Long = 1_500L
        const val DEFAULT_RETRY_DELAY_MS: Long = 15_000L
        const val MAX_RECENT_TRIGGERS: Int = 10
    }
}
