package com.example.data.cloud

import com.example.domain.BuiltBusSummary
import com.example.domain.BusSummaryContract
import com.example.domain.BusSummaryLocalSchemaValidator
import com.example.domain.BusSummaryTrigger
import com.example.domain.DriverBridgeAccessPolicy
import com.example.domain.MemberAccessProfile
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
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
 * Abstraction for batch-writing `busSummaries/{busKey}` so [BusSummaryPublisher] can be
 * thoroughly unit-tested on the JVM without Firestore/Android dependencies.
 */
interface BusSummaryBatchWriter {
    suspend fun writeBatch(orgId: String, summaries: List<BuiltBusSummary>): Result<Int>
}

/**
 * Production Firestore writer using `SetOptions.mergeFields(...)` to preserve `driverUids` and
 * `lastLinkCode` while explicitly clearing omitted optional top-level fields (`vehicleChecks`)
 * via `FieldValue.delete()`.
 */
class FirestoreBusSummaryBatchWriter(
    private val dbProvider: () -> FirebaseFirestore
) : BusSummaryBatchWriter {

    override suspend fun writeBatch(orgId: String, summaries: List<BuiltBusSummary>): Result<Int> {
        if (orgId.isBlank() || summaries.isEmpty()) return Result.success(0)
        return runCatching {
            val db = dbProvider()
            val col = db.collection("organisations").document(orgId).collection("busSummaries")
            var written = 0
            for (chunk in summaries.chunked(MAX_BATCH_SIZE)) {
                val existsByKey = HashMap<String, Boolean>(chunk.size)
                for (summary in chunk) {
                    val snap = col.document(summary.busKey).get().await()
                    existsByKey[summary.busKey] = snap.exists()
                }
                val batch = db.batch()
                var ops = 0
                for (summary in chunk) {
                    val docRef = col.document(summary.busKey)
                    val exists = existsByKey[summary.busKey] == true
                    if (!exists) {
                        val createMap = LinkedHashMap<String, Any>(summary.payload)
                        createMap.remove("lastLinkCode")
                        if ("driverUids" !in createMap) {
                            createMap["driverUids"] = emptyList<String>()
                        }
                        batch.set(docRef, createMap)
                    } else {
                        val writeMap = LinkedHashMap<String, Any>(summary.payload)
                        // Never overwrite live driverUids or lastLinkCode during background summary refreshes.
                        writeMap.remove("driverUids")
                        writeMap.remove("lastLinkCode")
                        val mergeFields = ArrayList<String>(writeMap.keys)
                        if ("vehicleChecks" !in writeMap) {
                            writeMap["vehicleChecks"] = FieldValue.delete()
                            mergeFields.add("vehicleChecks")
                        }
                        if ("childKeysTruncated" !in writeMap) {
                            writeMap["childKeysTruncated"] = FieldValue.delete()
                            mergeFields.add("childKeysTruncated")
                        }
                        batch.set(docRef, writeMap, SetOptions.mergeFields(mergeFields))
                    }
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

data class BusSummaryTriggerEvent(
    val trigger: BusSummaryTrigger,
    val outcome: String,
    val timestampMs: Long,
    val documentBytes: Int,
    val truncated: Boolean
)

data class BusSummaryBusDiagnostics(
    val busKey: String,
    val lastPublishedAtMs: Long = 0L,
    val lastDocumentBytes: Int = 0,
    val lastTruncated: Boolean = false,
    val linkedDriverCount: Int = 0,
    val recentTriggers: List<BusSummaryTriggerEvent> = emptyList()
)

/**
 * Debounced, batched (`<= 400`), hash-deduplicated publisher for `organisations/{orgId}/busSummaries/{busKey}`.
 *
 * Mirrors [ChildSummaryPublisher]:
 * - Never blocks or crashes the main app if a publish fails (queues for quiet retry).
 * - Deduplicates identical semantic summaries using SHA-256 `summaryHash`.
 * - Tracks per-bus diagnostics (last published time, doc size bytes, truncated flag, linked driver count,
 *   and last 10 triggers) for the "ड्राइवर-लिंक जाँच / Driver link check" health card.
 */
class BusSummaryPublisher(
    private val writer: BusSummaryBatchWriter,
    private val scope: CoroutineScope,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val onQuietFailure: (String) -> Unit = {}
) {
    private val mutex = Mutex()
    private val pendingByKey = LinkedHashMap<String, PendingEntry>()
    private val lastPublishedHashByKey = HashMap<String, String>()
    private val failedRetryQueue = LinkedHashMap<String, PendingEntry>()
    private var debounceJob: Job? = null

    private val _busDiagnostics = MutableStateFlow<Map<String, BusSummaryBusDiagnostics>>(emptyMap())
    val busDiagnostics: StateFlow<Map<String, BusSummaryBusDiagnostics>> = _busDiagnostics.asStateFlow()

    private data class PendingEntry(
        val orgId: String,
        val summary: BuiltBusSummary,
        val trigger: BusSummaryTrigger,
        val forceWrite: Boolean = false
    )

    fun enqueue(
        orgId: String,
        summary: BuiltBusSummary,
        trigger: BusSummaryTrigger,
        forceWrite: Boolean = false
    ) {
        if (orgId.isBlank() || summary.busKey.isBlank()) return
        scope.launch {
            val cacheKey = "$orgId::${summary.busKey}"
            mutex.withLock {
                if (!forceWrite && lastPublishedHashByKey[cacheKey] == summary.summaryHash) {
                    recordTriggerLocked(
                        busKey = summary.busKey,
                        trigger = trigger,
                        outcome = "SKIPPED_UNCHANGED",
                        publishedAtMs = null,
                        documentBytes = summary.estimatedBytes,
                        truncated = summary.truncated
                    )
                    return@withLock
                }
                pendingByKey[cacheKey] = PendingEntry(orgId, summary, trigger, forceWrite)
                scheduleFlushLocked()
            }
        }
    }

    fun enqueueIfPermitted(
        orgId: String,
        schoolDocId: String,
        accessProfile: MemberAccessProfile?,
        summary: BuiltBusSummary,
        trigger: BusSummaryTrigger,
        forceWrite: Boolean = false
    ): Boolean {
        if (!DriverBridgeAccessPolicy.canWriteBusSummary(accessProfile, schoolDocId)) {
            return false
        }
        enqueue(orgId, summary, trigger, forceWrite)
        return true
    }

    suspend fun publishImmediate(
        orgId: String,
        summary: BuiltBusSummary,
        trigger: BusSummaryTrigger = BusSummaryTrigger.MANUAL_SYNC,
        forceWrite: Boolean = true
    ): Result<Boolean> {
        if (orgId.isBlank() || summary.busKey.isBlank()) {
            return Result.failure(IllegalArgumentException("orgId and busKey are required"))
        }
        val validation = BusSummaryLocalSchemaValidator.validate(orgId, summary.busKey, summary.payload)
        if (!validation.valid) {
            return Result.failure(IllegalArgumentException(validation.failureReasonEn))
        }
        val cacheKey = "$orgId::${summary.busKey}"
        if (!forceWrite) {
            val same = mutex.withLock { lastPublishedHashByKey[cacheKey] == summary.summaryHash }
            if (same) {
                mutex.withLock {
                    recordTriggerLocked(
                        busKey = summary.busKey,
                        trigger = trigger,
                        outcome = "SKIPPED_UNCHANGED",
                        publishedAtMs = null,
                        documentBytes = summary.estimatedBytes,
                        truncated = summary.truncated
                    )
                }
                return Result.success(false)
            }
        }
        val res = writer.writeBatch(orgId, listOf(summary))
        return res.fold(
            onSuccess = {
                val now = nowProvider()
                mutex.withLock {
                    lastPublishedHashByKey[cacheKey] = summary.summaryHash
                    pendingByKey.remove(cacheKey)
                    failedRetryQueue.remove(cacheKey)
                    recordTriggerLocked(
                        busKey = summary.busKey,
                        trigger = trigger,
                        outcome = "WRITTEN",
                        publishedAtMs = now,
                        documentBytes = summary.estimatedBytes,
                        truncated = summary.truncated
                    )
                }
                Result.success(true)
            },
            onFailure = { e ->
                mutex.withLock {
                    failedRetryQueue[cacheKey] = PendingEntry(orgId, summary, trigger, forceWrite)
                    recordTriggerLocked(
                        busKey = summary.busKey,
                        trigger = trigger,
                        outcome = "FAILED",
                        publishedAtMs = null,
                        documentBytes = summary.estimatedBytes,
                        truncated = summary.truncated
                    )
                }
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
            val validEntries = entries.filter { entry ->
                BusSummaryLocalSchemaValidator.validate(orgId, entry.summary.busKey, entry.summary.payload).valid
            }
            if (validEntries.isEmpty()) continue
            val toWrite = validEntries.filter { entry ->
                val cacheKey = "$orgId::${entry.summary.busKey}"
                entry.forceWrite || mutex.withLock { lastPublishedHashByKey[cacheKey] != entry.summary.summaryHash }
            }
            if (toWrite.isEmpty()) continue

            val res = writer.writeBatch(orgId, toWrite.map { it.summary })
            res.onSuccess { count ->
                val now = nowProvider()
                mutex.withLock {
                    toWrite.forEach { entry ->
                        val cacheKey = "$orgId::${entry.summary.busKey}"
                        lastPublishedHashByKey[cacheKey] = entry.summary.summaryHash
                        recordTriggerLocked(
                            busKey = entry.summary.busKey,
                            trigger = entry.trigger,
                            outcome = "WRITTEN",
                            publishedAtMs = now,
                            documentBytes = entry.summary.estimatedBytes,
                            truncated = entry.summary.truncated
                        )
                    }
                }
                totalWritten += count
            }.onFailure {
                mutex.withLock {
                    toWrite.forEach { entry ->
                        val cacheKey = "$orgId::${entry.summary.busKey}"
                        failedRetryQueue[cacheKey] = entry
                        recordTriggerLocked(
                            busKey = entry.summary.busKey,
                            trigger = entry.trigger,
                            outcome = "FAILED_QUEUED",
                            publishedAtMs = null,
                            documentBytes = entry.summary.estimatedBytes,
                            truncated = entry.summary.truncated
                        )
                    }
                }
                onQuietFailure("Driver bus summary sync queued — will retry when online.")
            }
        }
        return totalWritten
    }

    fun markLocalHash(orgId: String, busKey: String, summaryHash: String) {
        if (orgId.isBlank() || busKey.isBlank() || summaryHash.isBlank()) return
        scope.launch {
            mutex.withLock {
                lastPublishedHashByKey["$orgId::$busKey"] = summaryHash
            }
        }
    }

    fun recordExternalTrigger(
        busKey: String,
        trigger: BusSummaryTrigger,
        outcome: String,
        publishedAtMs: Long? = null,
        documentBytes: Int? = null,
        truncated: Boolean? = null,
        linkedDriverCount: Int? = null,
        timestampMs: Long = nowProvider()
    ) {
        if (busKey.isBlank()) return
        scope.launch {
            mutex.withLock {
                recordTriggerLocked(
                    busKey = busKey,
                    trigger = trigger,
                    outcome = outcome,
                    publishedAtMs = publishedAtMs,
                    documentBytes = documentBytes,
                    truncated = truncated,
                    linkedDriverCount = linkedDriverCount,
                    timestampMs = timestampMs
                )
            }
        }
    }

    fun updateLinkedDriverCount(
        busKey: String,
        linkedDriverCount: Int,
        publishedAtMs: Long? = null,
        documentBytes: Int? = null,
        truncated: Boolean? = null
    ) {
        if (busKey.isBlank()) return
        scope.launch {
            mutex.withLock {
                val curMap = _busDiagnostics.value
                val prev = curMap[busKey] ?: BusSummaryBusDiagnostics(busKey = busKey)
                val updated = prev.copy(
                    linkedDriverCount = linkedDriverCount.coerceAtLeast(0),
                    lastPublishedAtMs = publishedAtMs?.takeIf { it > 0L } ?: prev.lastPublishedAtMs,
                    lastDocumentBytes = documentBytes?.takeIf { it > 0 } ?: prev.lastDocumentBytes,
                    lastTruncated = truncated ?: prev.lastTruncated
                )
                _busDiagnostics.value = curMap + (busKey to updated)
            }
        }
    }

    fun clearCache() {
        scope.launch {
            mutex.withLock {
                debounceJob?.cancel()
                debounceJob = null
                pendingByKey.clear()
                lastPublishedHashByKey.clear()
                failedRetryQueue.clear()
                _busDiagnostics.value = emptyMap()
            }
        }
    }

    private fun scheduleFlushLocked() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(debounceMs)
            flushNow()
        }
    }

    private fun recordTriggerLocked(
        busKey: String,
        trigger: BusSummaryTrigger,
        outcome: String,
        publishedAtMs: Long?,
        documentBytes: Int?,
        truncated: Boolean?,
        linkedDriverCount: Int? = null,
        timestampMs: Long = nowProvider()
    ) {
        val curMap = _busDiagnostics.value
        val prev = curMap[busKey] ?: BusSummaryBusDiagnostics(busKey = busKey)
        val event = BusSummaryTriggerEvent(
            trigger = trigger,
            outcome = outcome,
            timestampMs = timestampMs,
            documentBytes = documentBytes ?: prev.lastDocumentBytes,
            truncated = truncated ?: prev.lastTruncated
        )
        val updatedEvents = (listOf(event) + prev.recentTriggers).take(MAX_RECENT_TRIGGERS)
        val updated = prev.copy(
            lastPublishedAtMs = publishedAtMs ?: prev.lastPublishedAtMs,
            lastDocumentBytes = documentBytes ?: prev.lastDocumentBytes,
            lastTruncated = truncated ?: prev.lastTruncated,
            linkedDriverCount = linkedDriverCount ?: prev.linkedDriverCount,
            recentTriggers = updatedEvents
        )
        _busDiagnostics.value = curMap + (busKey to updated)
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS: Long = 1_500L
        const val MAX_RECENT_TRIGGERS: Int = 10
    }
}
