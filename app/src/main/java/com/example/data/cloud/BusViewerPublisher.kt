package com.example.data.cloud

import com.example.domain.BuiltBusViewers
import com.example.domain.BusViewerLocalSchemaValidator
import com.example.domain.BusViewerTrigger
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
 * Abstraction for batch-writing `busViewers/{busKey}` so [BusViewerPublisher] can be
 * thoroughly unit-tested on the JVM without Firestore/Android dependencies.
 */
interface BusViewerBatchWriter {
    suspend fun writeBatch(orgId: String, viewersList: List<BuiltBusViewers>): Result<Int>
}

class FirestoreBusViewerBatchWriter(
    private val dbProvider: () -> FirebaseFirestore
) : BusViewerBatchWriter {

    override suspend fun writeBatch(orgId: String, viewersList: List<BuiltBusViewers>): Result<Int> {
        if (orgId.isBlank() || viewersList.isEmpty()) return Result.success(0)
        return runCatching {
            val db = dbProvider()
            val col = db.collection("organisations").document(orgId).collection("busViewers")
            var written = 0
            for (chunk in viewersList.chunked(MAX_BATCH_SIZE)) {
                val batch = db.batch()
                var ops = 0
                for (viewers in chunk) {
                    val docRef = col.document(viewers.busKey)
                    batch.set(docRef, viewers.payload)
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

data class BusViewerTriggerEvent(
    val trigger: BusViewerTrigger,
    val outcome: String,
    val timestampMs: Long,
    val guardianCount: Int,
    val truncated: Boolean,
    val documentBytes: Int
)

data class BusViewerPublishDiagnostics(
    val busKey: String,
    val guardianCount: Int = 0,
    val totalUniqueGuardians: Int = 0,
    val truncated: Boolean = false,
    val lastPublishedAtMs: Long = 0L,
    val lastDocumentBytes: Int = 0,
    val recentTriggers: List<BusViewerTriggerEvent> = emptyList()
)

/**
 * Debounced (`1,500 ms`), batched (`<= 400`), SHA-256 hash-deduplicated publisher for
 * `organisations/{orgId}/busViewers/{busKey}`.
 *
 * Also supports immediate non-debounced writes ([publishImmediate]) when a guardian is unlinked
 * or a student is marked LEFT / archived / erased so live-location access is revoked right away.
 */
class BusViewerPublisher(
    private val writer: BusViewerBatchWriter,
    private val scope: CoroutineScope,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val onQuietFailure: (String) -> Unit = {}
) {
    private val mutex = Mutex()
    private val pendingByKey = LinkedHashMap<String, PendingEntry>()
    private val lastPublishedHashByKey = HashMap<String, String>()
    private val failedRetryQueue = LinkedHashMap<String, PendingEntry>()
    private val guardianUidsCache = HashMap<String, List<String>>()
    private var debounceJob: Job? = null

    private val _viewerDiagnostics = MutableStateFlow<Map<String, BusViewerPublishDiagnostics>>(emptyMap())
    val viewerDiagnostics: StateFlow<Map<String, BusViewerPublishDiagnostics>> = _viewerDiagnostics.asStateFlow()

    private data class PendingEntry(
        val orgId: String,
        val viewers: BuiltBusViewers,
        val trigger: BusViewerTrigger,
        val forceWrite: Boolean = false
    )

    fun updateGuardianUidsCache(entries: Map<String, List<String>>) {
        if (entries.isEmpty()) return
        synchronized(guardianUidsCache) {
            entries.forEach { (childKey, uids) ->
                if (childKey.isNotBlank()) {
                    guardianUidsCache[childKey] = uids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                }
            }
        }
    }

    fun removeGuardianFromChildCache(childKey: String, guardianUid: String) {
        if (childKey.isBlank() || guardianUid.isBlank()) return
        synchronized(guardianUidsCache) {
            val prev = guardianUidsCache[childKey] ?: emptyList()
            guardianUidsCache[childKey] = prev.filterNot { it == guardianUid }
        }
    }

    fun clearChildGuardianCache(childKey: String) {
        if (childKey.isBlank()) return
        synchronized(guardianUidsCache) {
            guardianUidsCache[childKey] = emptyList()
        }
    }

    fun snapshotCachedGuardianUids(): Map<String, List<String>> =
        synchronized(guardianUidsCache) {
            LinkedHashMap(guardianUidsCache)
        }

    fun enqueue(
        orgId: String,
        viewers: BuiltBusViewers,
        trigger: BusViewerTrigger,
        forceWrite: Boolean = false
    ) {
        if (orgId.isBlank() || viewers.busKey.isBlank()) return
        scope.launch {
            val cacheKey = "$orgId::${viewers.busKey}"
            mutex.withLock {
                if (!forceWrite && lastPublishedHashByKey[cacheKey] == viewers.viewerHash) {
                    recordTriggerLocked(
                        viewers = viewers,
                        trigger = trigger,
                        outcome = "SKIPPED_UNCHANGED",
                        publishedAtMs = null
                    )
                    return@withLock
                }
                pendingByKey[cacheKey] = PendingEntry(orgId, viewers, trigger, forceWrite)
                scheduleFlushLocked()
            }
        }
    }

    fun enqueueIfPermitted(
        orgId: String,
        schoolDocId: String,
        accessProfile: MemberAccessProfile?,
        viewers: BuiltBusViewers,
        trigger: BusViewerTrigger,
        forceWrite: Boolean = false
    ): Boolean {
        if (!DriverBridgeAccessPolicy.canWriteBusSummary(accessProfile, schoolDocId)) {
            return false
        }
        enqueue(orgId, viewers, trigger, forceWrite)
        return true
    }

    /**
     * Immediate non-debounced write (used for guardian unlink, student LEFT/archive/erasure,
     * and manual sync). Skips network write when hash is unchanged unless [forceWrite] is true.
     */
    suspend fun publishImmediate(
        orgId: String,
        viewers: BuiltBusViewers,
        trigger: BusViewerTrigger,
        forceWrite: Boolean = false
    ): Result<Boolean> {
        if (orgId.isBlank() || viewers.busKey.isBlank()) {
            return Result.failure(IllegalArgumentException("orgId and busKey are required"))
        }
        val validation = BusViewerLocalSchemaValidator.validate(orgId, viewers.busKey, viewers.payload)
        if (!validation.valid) {
            return Result.failure(IllegalArgumentException(validation.failureReasonEn))
        }
        val cacheKey = "$orgId::${viewers.busKey}"
        if (!forceWrite) {
            val same = mutex.withLock { lastPublishedHashByKey[cacheKey] == viewers.viewerHash }
            if (same) {
                mutex.withLock {
                    pendingByKey.remove(cacheKey)
                    recordTriggerLocked(
                        viewers = viewers,
                        trigger = trigger,
                        outcome = "SKIPPED_UNCHANGED",
                        publishedAtMs = null
                    )
                }
                return Result.success(false)
            }
        }
        val res = writer.writeBatch(orgId, listOf(viewers))
        return res.fold(
            onSuccess = {
                val now = nowProvider()
                mutex.withLock {
                    lastPublishedHashByKey[cacheKey] = viewers.viewerHash
                    pendingByKey.remove(cacheKey)
                    failedRetryQueue.remove(cacheKey)
                    recordTriggerLocked(
                        viewers = viewers,
                        trigger = trigger,
                        outcome = "WRITTEN_IMMEDIATE",
                        publishedAtMs = now
                    )
                }
                Result.success(true)
            },
            onFailure = { e ->
                mutex.withLock {
                    failedRetryQueue[cacheKey] = PendingEntry(orgId, viewers, trigger, forceWrite)
                    recordTriggerLocked(
                        viewers = viewers,
                        trigger = trigger,
                        outcome = "FAILED_QUEUED",
                        publishedAtMs = null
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
                BusViewerLocalSchemaValidator.validate(orgId, entry.viewers.busKey, entry.viewers.payload).valid
            }
            if (validEntries.isEmpty()) continue
            val toWrite = validEntries.filter { entry ->
                val cacheKey = "$orgId::${entry.viewers.busKey}"
                entry.forceWrite || mutex.withLock { lastPublishedHashByKey[cacheKey] != entry.viewers.viewerHash }
            }
            if (toWrite.isEmpty()) continue

            val res = writer.writeBatch(orgId, toWrite.map { it.viewers })
            res.onSuccess { count ->
                val now = nowProvider()
                mutex.withLock {
                    toWrite.forEach { entry ->
                        val cacheKey = "$orgId::${entry.viewers.busKey}"
                        lastPublishedHashByKey[cacheKey] = entry.viewers.viewerHash
                        recordTriggerLocked(
                            viewers = entry.viewers,
                            trigger = entry.trigger,
                            outcome = "WRITTEN",
                            publishedAtMs = now
                        )
                    }
                }
                totalWritten += count
            }.onFailure {
                mutex.withLock {
                    toWrite.forEach { entry ->
                        val cacheKey = "$orgId::${entry.viewers.busKey}"
                        failedRetryQueue[cacheKey] = entry
                        recordTriggerLocked(
                            viewers = entry.viewers,
                            trigger = entry.trigger,
                            outcome = "FAILED_QUEUED",
                            publishedAtMs = null
                        )
                    }
                }
                onQuietFailure("Live bus viewer list queued — will retry when online.")
            }
        }
        return totalWritten
    }

    fun recordObservedRemoteState(
        busKey: String,
        guardianCount: Int,
        truncated: Boolean,
        updatedAtMs: Long,
        documentBytes: Int
    ) {
        if (busKey.isBlank()) return
        scope.launch {
            mutex.withLock {
                val curMap = _viewerDiagnostics.value
                val prev = curMap[busKey] ?: BusViewerPublishDiagnostics(busKey = busKey)
                val updated = prev.copy(
                    guardianCount = guardianCount.coerceAtLeast(0),
                    totalUniqueGuardians = maxOf(prev.totalUniqueGuardians, guardianCount.coerceAtLeast(0)),
                    truncated = truncated,
                    lastPublishedAtMs = updatedAtMs.takeIf { it > 0L } ?: prev.lastPublishedAtMs,
                    lastDocumentBytes = documentBytes.takeIf { it > 0 } ?: prev.lastDocumentBytes
                )
                _viewerDiagnostics.value = curMap + (busKey to updated)
            }
        }
    }

    fun clearCache() {
        synchronized(guardianUidsCache) {
            guardianUidsCache.clear()
        }
        scope.launch {
            mutex.withLock {
                debounceJob?.cancel()
                debounceJob = null
                pendingByKey.clear()
                lastPublishedHashByKey.clear()
                failedRetryQueue.clear()
                _viewerDiagnostics.value = emptyMap()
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
        viewers: BuiltBusViewers,
        trigger: BusViewerTrigger,
        outcome: String,
        publishedAtMs: Long?
    ) {
        val curMap = _viewerDiagnostics.value
        val prev = curMap[viewers.busKey] ?: BusViewerPublishDiagnostics(busKey = viewers.busKey)
        val event = BusViewerTriggerEvent(
            trigger = trigger,
            outcome = outcome,
            timestampMs = nowProvider(),
            guardianCount = viewers.guardianUids.size,
            truncated = viewers.truncated,
            documentBytes = viewers.estimatedBytes
        )
        val updatedEvents = (listOf(event) + prev.recentTriggers).take(MAX_RECENT_TRIGGERS)
        val updated = prev.copy(
            guardianCount = viewers.guardianUids.size,
            totalUniqueGuardians = viewers.totalUniqueGuardians,
            truncated = viewers.truncated,
            lastPublishedAtMs = publishedAtMs ?: prev.lastPublishedAtMs,
            lastDocumentBytes = viewers.estimatedBytes,
            recentTriggers = updatedEvents
        )
        _viewerDiagnostics.value = curMap + (viewers.busKey to updated)
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS: Long = 1_500L
        const val MAX_RECENT_TRIGGERS: Int = 10
    }
}
