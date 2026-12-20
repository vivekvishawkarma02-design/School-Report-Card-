package com.example.data.cloud

import android.util.Log
import com.example.BuildConfig
import com.example.domain.BuiltChildSummary
import com.example.domain.ChildSummaryLocalSchemaValidator
import com.example.domain.ChildSummaryTrigger
import com.example.domain.MemberAccessProfile
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.ParentLinkErrorMapper
import com.example.domain.ParentLinkOperation
import com.example.domain.TeacherAccessScope
import com.example.util.OperationType
import com.example.util.wrapFirestoreOperationError
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Firestore Write Meter complementing [ReadMeter].
 * Tracks writes, hash-skipped writes, and failed/queued writes per logical collection.
 * Logcat output remains strictly debug-only.
 */
object WriteMeter {
    private const val TAG = "WriteMeter"

    private val writesPerCollection = ConcurrentHashMap<String, AtomicLong>()
    private val skippedPerCollection = ConcurrentHashMap<String, AtomicLong>()
    private val failuresPerCollection = ConcurrentHashMap<String, AtomicLong>()

    fun recordWrite(collectionLabel: String, count: Int = 1) {
        if (count <= 0) return
        writesPerCollection.getOrPut(collectionLabel) { AtomicLong(0L) }.addAndGet(count.toLong())
    }

    fun recordSkippedUnchanged(collectionLabel: String, count: Int = 1) {
        if (count <= 0) return
        skippedPerCollection.getOrPut(collectionLabel) { AtomicLong(0L) }.addAndGet(count.toLong())
    }

    fun recordFailure(collectionLabel: String, count: Int = 1) {
        if (count <= 0) return
        failuresPerCollection.getOrPut(collectionLabel) { AtomicLong(0L) }.addAndGet(count.toLong())
    }

    fun writeCountsForDebug(): Map<String, Long> =
        writesPerCollection.entries.associate { (k, v) -> k to v.get() }

    fun skippedCountsForDebug(): Map<String, Long> =
        skippedPerCollection.entries.associate { (k, v) -> k to v.get() }

    fun failureCountsForDebug(): Map<String, Long> =
        failuresPerCollection.entries.associate { (k, v) -> k to v.get() }

    fun totalWrites(): Int =
        writesPerCollection.values.sumOf { it.get() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    fun resetForDebug() {
        writesPerCollection.clear()
        skippedPerCollection.clear()
        failuresPerCollection.clear()
    }

    fun buildSummaryLine(): String {
        val keys = (writesPerCollection.keys + skippedPerCollection.keys + failuresPerCollection.keys).sorted()
        if (keys.isEmpty()) return "WriteMeter: none"
        return keys.joinToString(", ") { k ->
            val w = writesPerCollection[k]?.get() ?: 0L
            val s = skippedPerCollection[k]?.get() ?: 0L
            val f = failuresPerCollection[k]?.get() ?: 0L
            "$k(written=$w, skipped=$s, failed=$f)"
        }
    }

    fun logSummaryNow(reason: String = "") {
        if (!BuildConfig.DEBUG) return
        runCatching {
            val prefix = if (reason.isBlank()) "" else "[$reason] "
            Log.d(TAG, "$prefix${buildSummaryLine()}")
        }
    }
}

data class ExistingSummaryMeta(
    val exists: Boolean,
    val summaryHash: String = ""
)

/**
 * Abstraction over Firestore `WriteBatch` commits so [ChildSummaryPublisher] is 100% unit-testable
 * without Android or a live Firebase network connection.
 */
interface ChildSummaryBatchWriter {
    suspend fun readExistingMeta(orgId: String, childKey: String): ExistingSummaryMeta
    suspend fun commitBatch(orgId: String, items: List<SummaryWriteOp>)
}

data class SummaryWriteOp(
    val summary: BuiltChildSummary,
    val mergePreservingGuardians: Boolean
)

class FirestoreChildSummaryBatchWriter(
    private val dbProvider: () -> FirebaseFirestore
) : ChildSummaryBatchWriter {

    override suspend fun readExistingMeta(orgId: String, childKey: String): ExistingSummaryMeta {
        val colPath = "organisations/$orgId/childSummaries"
        val docPath = "$colPath/$childKey"
        return try {
            val snap = dbProvider()
                .collection("organisations")
                .document(orgId)
                .collection("childSummaries")
                .document(childKey)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            ExistingSummaryMeta(
                exists = snap.exists(),
                summaryHash = snap.getString("summaryHash").orEmpty()
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.GET_SUMMARY, docPath, t)
            throw wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.GET,
                path = docPath
            )
        }
    }

    override suspend fun commitBatch(orgId: String, items: List<SummaryWriteOp>) {
        if (items.isEmpty()) return
        val firstDocPath = "organisations/$orgId/childSummaries/${items.first().summary.childKey}"
        try {
            val db = dbProvider()
            val col = db.collection("organisations").document(orgId).collection("childSummaries")
            val batch = db.batch()
            for (op in items) {
                val docRef = col.document(op.summary.childKey)
                if (op.mergePreservingGuardians) {
                    val mergeMap = buildPreservingGuardiansMergePayload(op.summary.payload)
                    batch.set(docRef, mergeMap, SetOptions.mergeFields(MERGE_CONTENT_FIELD_NAMES))
                } else {
                    batch.set(docRef, op.summary.payload)
                }
            }
            batch.commit().await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.BOOTSTRAP_SUMMARY, firstDocPath, t)
            throw wrapFirestoreOperationError(
                exception = t,
                operationType = OperationType.WRITE,
                path = firstDocPath
            )
        }
    }

    companion object {
        private val DELETABLE_OPTIONAL_TOP_LEVEL_KEYS = listOf(
            "photoUrl",
            "nextEvent",
            "transport",
            "curriculum",
            "library",
            "timetable",
            "calendar"
        )
        private val EXTRA_OPTIONAL_MERGED_KEYS = listOf("publishedAtMs")

        /**
         * Top-level fields written during a summary content update while keeping `guardianUids`
         * and `lastLinkCode` untouched on the server.
         */
        val MERGE_CONTENT_FIELD_NAMES: List<String> =
            (ChildSummaryLocalSchemaValidator.REQUIRED_TOP_LEVEL_KEYS - "guardianUids" +
                DELETABLE_OPTIONAL_TOP_LEVEL_KEYS + EXTRA_OPTIONAL_MERGED_KEYS)
                .toList()

        fun buildPreservingGuardiansMergePayload(payload: Map<String, Any>): Map<String, Any> {
            val map = LinkedHashMap<String, Any>()
            for ((k, v) in payload) {
                if (k != "guardianUids" &&
                    k != "lastLinkCode" &&
                    k != "studentRootId" &&
                    k != "promotedFromChildKey" &&
                    k != "promotedToChildKey"
                ) {
                    map[k] = v
                }
            }
            for (optKey in DELETABLE_OPTIONAL_TOP_LEVEL_KEYS) {
                if (optKey !in map) {
                    map[optKey] = FieldValue.delete()
                }
            }
            return map
        }
    }
}

data class ParentSyncProgress(
    val isRunning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val written: Int = 0,
    val skippedUnchanged: Int = 0,
    val failed: Int = 0,
    val isCancelled: Boolean = false,
    val isCompleted: Boolean = false,
    val resumeIndex: Int = 0,
    val lastError: String? = null
) {
    val fraction: Float
        get() = if (total <= 0) 0f else (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    val canResume: Boolean
        get() = !isRunning && isCancelled && resumeIndex in 1 until total
}

data class PublishFlushResult(
    val written: Int = 0,
    val skippedUnchanged: Int = 0,
    val failed: Int = 0
)

data class ChildSummaryTriggerEvent(
    val trigger: ChildSummaryTrigger,
    val timestampMs: Long,
    val outcome: String = "QUEUED"
)

data class ChildSummaryChildDiagnostics(
    val childKey: String,
    val lastPublishedAtMs: Long = 0L,
    val lastDocumentBytes: Int = 0,
    val lastTruncated: Boolean = false,
    val hasCurriculumBlock: Boolean = false,
    val hasLibraryBlock: Boolean = false,
    val hasTimetableBlock: Boolean = false,
    val hasCalendarBlock: Boolean = false,
    val recentTriggers: List<ChildSummaryTriggerEvent> = emptyList()
)

/**
 * Cost-safe, debounced, batched publisher for `organisations/{orgId}/childSummaries/{childKey}`.
 *
 * Guarantees:
 * - Debounces burst edits (default 600 ms) and coalesces duplicate updates for the same child.
 * - Batches writes in chunks of at most [MAX_BATCH_OPS] (400) operations per `WriteBatch`.
 * - Skips writes when `summaryHash` matches the last published hash (in-memory or on Firestore).
 * - Preserves `guardianUids` on existing docs via merge writes.
 * - Queues failed writes for quiet background retry without crashing or blocking the UI.
 * - Supports determinate, cancellable, resumable manual full sync for Owner/Admin.
 * - Records privacy-safe per-child diagnostics (last published time, doc size, truncated flag, last 10 triggers).
 */
class ChildSummaryPublisher(
    private val writer: ChildSummaryBatchWriter,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
    private val maxBatchOps: Int = MAX_BATCH_OPS,
    private val onQuietFailure: (String) -> Unit = {}
) {
    private val mutex = Mutex()
    private val pendingByKey = LinkedHashMap<String, PendingSummaryEntry>()
    private val retryQueue = LinkedHashMap<String, PendingSummaryEntry>()
    private val lastPublishedHash = ConcurrentHashMap<String, String>()
    private val knownDocExists = ConcurrentHashMap<String, Boolean>()
    private val diagnosticsByChildKey = ConcurrentHashMap<String, ChildSummaryChildDiagnostics>()

    private var debounceJob: Job? = null
    private var retryJob: Job? = null
    private var manualSyncJob: Job? = null
    private val calendarDebounceJobs = ConcurrentHashMap<String, Job>()
    private val lastDailyCalendarRefreshBySchool = ConcurrentHashMap<String, String>()

    private val _syncProgress = MutableStateFlow(ParentSyncProgress())
    val syncProgress: StateFlow<ParentSyncProgress> = _syncProgress.asStateFlow()

    private val _childDiagnostics = MutableStateFlow<Map<String, ChildSummaryChildDiagnostics>>(emptyMap())
    val childDiagnostics: StateFlow<Map<String, ChildSummaryChildDiagnostics>> = _childDiagnostics.asStateFlow()

    init {
        registerInstance(this)
    }

    private data class PendingSummaryEntry(
        val orgId: String,
        val summary: BuiltChildSummary,
        val forceWrite: Boolean,
        val trigger: ChildSummaryTrigger? = null
    )

    private fun cacheKey(orgId: String, childKey: String): String = "$orgId::$childKey"

    fun recordExternalTrigger(
        childKey: String,
        trigger: ChildSummaryTrigger,
        outcome: String = "SYNCED",
        publishedAtMs: Long = 0L,
        documentBytes: Int = 0,
        truncated: Boolean? = null,
        hasCurriculumBlock: Boolean? = null,
        hasLibraryBlock: Boolean? = null,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        if (childKey.isBlank()) return
        val prev = diagnosticsByChildKey[childKey] ?: ChildSummaryChildDiagnostics(childKey = childKey)
        val updatedEvents = (listOf(ChildSummaryTriggerEvent(trigger, timestampMs, outcome)) + prev.recentTriggers)
            .take(MAX_RECENT_TRIGGERS_PER_CHILD)
        val next = prev.copy(
            lastPublishedAtMs = if (publishedAtMs > 0L) publishedAtMs else prev.lastPublishedAtMs,
            lastDocumentBytes = if (documentBytes > 0) documentBytes else prev.lastDocumentBytes,
            lastTruncated = truncated ?: prev.lastTruncated,
            hasCurriculumBlock = hasCurriculumBlock ?: prev.hasCurriculumBlock,
            hasLibraryBlock = hasLibraryBlock ?: prev.hasLibraryBlock,
            recentTriggers = updatedEvents
        )
        diagnosticsByChildKey[childKey] = next
        _childDiagnostics.value = HashMap(diagnosticsByChildKey)
    }

    fun getChildDiagnostics(childKey: String): ChildSummaryChildDiagnostics? = diagnosticsByChildKey[childKey]

    private fun emitDiagnosticsSnapshot() {
        _childDiagnostics.value = HashMap(diagnosticsByChildKey)
    }

    private fun recordPublishedSummaryStats(
        summary: BuiltChildSummary,
        trigger: ChildSummaryTrigger?,
        outcome: String,
        emitSnapshot: Boolean = true
    ) {
        val childKey = summary.childKey
        if (childKey.isBlank()) return
        val publishedMs = (summary.payload["publishedAtMs"] as? Number)?.toLong()
            ?: (summary.payload["updatedAtMs"] as? Number)?.toLong()
            ?: System.currentTimeMillis()
        val prev = diagnosticsByChildKey[childKey] ?: ChildSummaryChildDiagnostics(childKey = childKey)
        val nextTriggers = if (trigger != null) {
            (listOf(ChildSummaryTriggerEvent(trigger, System.currentTimeMillis(), outcome)) + prev.recentTriggers)
                .take(MAX_RECENT_TRIGGERS_PER_CHILD)
        } else {
            prev.recentTriggers
        }
        val hasCurriculum = (summary.payload["curriculum"] as? List<*>)?.isNotEmpty() == true
        val hasLibrary = summary.payload["library"] is Map<*, *>
        val hasTimetable = summary.payload["timetable"] is Map<*, *>
        val hasCalendar = (summary.payload["calendar"] as? List<*>)?.isNotEmpty() == true
        val next = prev.copy(
            lastPublishedAtMs = if (outcome == "WRITTEN") publishedMs else prev.lastPublishedAtMs,
            lastDocumentBytes = summary.estimatedBytes,
            lastTruncated = summary.truncated,
            hasCurriculumBlock = hasCurriculum,
            hasLibraryBlock = hasLibrary,
            hasTimetableBlock = hasTimetable,
            hasCalendarBlock = hasCalendar,
            recentTriggers = nextTriggers
        )
        diagnosticsByChildKey[childKey] = next
        if (emitSnapshot) {
            emitDiagnosticsSnapshot()
        }
    }

    /**
     * Checks role permission before enqueuing summaries for debounced publishing.
     * Returns `true` if accepted (permitted), `false` if blocked by role policy.
     */
    fun enqueueIfPermitted(
        orgId: String,
        summaries: List<BuiltChildSummary>,
        trigger: ChildSummaryTrigger,
        actorProfile: MemberAccessProfile?,
        schoolDocId: String,
        className: String = "",
        section: String = "",
        teacherScope: TeacherAccessScope? = null,
        forceWrite: Boolean = false
    ): Boolean {
        if (orgId.isBlank() || summaries.isEmpty()) return false
        val allowed = ParentBridgeAccessPolicy.canTriggerPublish(
            trigger = trigger,
            profile = actorProfile,
            schoolDocId = schoolDocId,
            className = className,
            section = section,
            teacherScope = teacherScope
        )
        if (!allowed) return false
        enqueue(orgId = orgId, summaries = summaries, forceWrite = forceWrite, trigger = trigger)
        return true
    }

    /**
     * Enqueues summaries for debounced, hash-deduplicated batched publishing.
     */
    fun enqueue(
        orgId: String,
        summaries: List<BuiltChildSummary>,
        forceWrite: Boolean = false,
        trigger: ChildSummaryTrigger? = null
    ) {
        if (orgId.isBlank() || summaries.isEmpty()) return
        scope.launch {
            mutex.withLock {
                for (summary in summaries) {
                    if (summary.childKey.isBlank()) continue
                    val key = cacheKey(orgId, summary.childKey)
                    val prev = pendingByKey[key]
                    pendingByKey[key] = PendingSummaryEntry(
                        orgId = orgId,
                        summary = summary,
                        forceWrite = forceWrite || (prev?.forceWrite == true),
                        trigger = trigger ?: prev?.trigger
                    )
                }
                debounceJob?.cancel()
                debounceJob = scope.launch {
                    if (debounceMs > 0L) delay(debounceMs)
                    flushPendingInternal()
                }
            }
        }
    }

    /**
     * M17: Coalesces rapid school-wide calendar / holiday / exam / PTM edits behind a 60-second
     * debounce per `(orgId, schoolDocId)` before building and publishing linked children in
     * hash-deduplicated batches of at most [MAX_BATCH_OPS] (400).
     *
     * Returns `true` if permitted and scheduled, `false` if blocked by role policy or blank IDs.
     */
    fun enqueueSchoolCalendarRepublish(
        orgId: String,
        schoolDocId: String,
        trigger: ChildSummaryTrigger = ChildSummaryTrigger.CALENDAR_EXAM,
        actorProfile: MemberAccessProfile?,
        debounceMs: Long = DEFAULT_CALENDAR_DEBOUNCE_MS,
        summariesProvider: () -> List<BuiltChildSummary>
    ): Boolean {
        if (orgId.isBlank() || schoolDocId.isBlank()) return false
        val allowed = ParentBridgeAccessPolicy.canTriggerPublish(
            trigger = trigger,
            profile = actorProfile,
            schoolDocId = schoolDocId
        )
        if (!allowed) return false
        val schoolKey = "$orgId::$schoolDocId"
        calendarDebounceJobs[schoolKey]?.cancel()
        calendarDebounceJobs[schoolKey] = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val summaries = runCatching { summariesProvider() }.getOrDefault(emptyList())
            if (summaries.isNotEmpty()) {
                enqueue(orgId = orgId, summaries = summaries, forceWrite = false, trigger = trigger)
            }
        }
        return true
    }

    /**
     * M17: Daily IST app-open refresh guard (max 1x per IST calendar day per `(orgId, schoolDocId)`).
     * Atomically marks today's date when eligible and returns `true` only once per day per school.
     */
    fun tryAcquireDailyCalendarRefresh(orgId: String, schoolDocId: String, todayIstIso: String): Boolean {
        if (orgId.isBlank() || schoolDocId.isBlank() || todayIstIso.length != 10) return false
        val key = "$orgId::$schoolDocId"
        val prev = lastDailyCalendarRefreshBySchool.put(key, todayIstIso)
        return prev != todayIstIso
    }

    /**
     * Immediately flushes all pending and retry-queued summaries (useful in tests and explicit hooks).
     */
    suspend fun flushNow(): PublishFlushResult {
        debounceJob?.cancel()
        return flushPendingInternal(includeRetries = true)
    }

    /**
     * Publishes a single summary immediately (used by M7 leaving hook and link-code creation bootstrap).
     */
    suspend fun publishImmediate(
        orgId: String,
        summary: BuiltChildSummary,
        forceWrite: Boolean = false,
        trigger: ChildSummaryTrigger = ChildSummaryTrigger.GUARDIAN_LINK
    ): Result<Boolean> {
        if (orgId.isBlank() || summary.childKey.isBlank()) return Result.success(false)
        return try {
            val key = cacheKey(orgId, summary.childKey)
            val resolved = resolveWriteOp(orgId, summary, forceWrite)
            if (resolved == null) {
                WriteMeter.recordSkippedUnchanged(COLLECTION_LABEL, 1)
                recordPublishedSummaryStats(summary, trigger, "UNCHANGED")
                return Result.success(false)
            }
            writer.commitBatch(orgId, listOf(resolved))
            lastPublishedHash[key] = summary.summaryHash
            knownDocExists[key] = true
            recordPublishedSummaryStats(summary, trigger, "WRITTEN")
            WriteMeter.recordWrite(COLLECTION_LABEL, 1)
            Result.success(true)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            WriteMeter.recordFailure(COLLECTION_LABEL, 1)
            recordPublishedSummaryStats(summary, trigger, "RETRY_QUEUED")
            queueForRetry(PendingSummaryEntry(orgId, summary, forceWrite, trigger))
            Result.failure(t)
        }
    }

    /**
     * Starts a cancellable, resumable, chunked manual sync for Owner/Admin.
     */
    fun startManualSync(
        orgId: String,
        summaries: List<BuiltChildSummary>,
        resumeFromLastIndex: Boolean = false,
        chunkSize: Int = MANUAL_SYNC_CHUNK_SIZE,
        onFinished: (ParentSyncProgress) -> Unit = {}
    ) {
        if (orgId.isBlank()) return
        manualSyncJob?.cancel()
        val total = summaries.size
        val startIdx = if (resumeFromLastIndex) {
            _syncProgress.value.resumeIndex.coerceIn(0, total)
        } else {
            0
        }
        val prevState = if (resumeFromLastIndex && startIdx > 0) _syncProgress.value else ParentSyncProgress()
        val safeChunkSize = chunkSize.coerceIn(1, maxBatchOps.coerceAtMost(MAX_BATCH_OPS))

        _syncProgress.value = ParentSyncProgress(
            isRunning = true,
            processed = startIdx,
            total = total,
            written = prevState.written,
            skippedUnchanged = prevState.skippedUnchanged,
            failed = prevState.failed,
            isCancelled = false,
            isCompleted = false,
            resumeIndex = startIdx
        )

        manualSyncJob = scope.launch {
            var processed = startIdx
            var written = prevState.written
            var skipped = prevState.skippedUnchanged
            var failed = prevState.failed
            var lastErr: String? = null

            try {
                var idx = startIdx
                while (idx < total) {
                    if (!isActive) break
                    val end = (idx + safeChunkSize).coerceAtMost(total)
                    val slice = summaries.subList(idx, end)
                    val opsToWrite = ArrayList<SummaryWriteOp>(slice.size)

                    for (summary in slice) {
                        if (!isActive) break
                        try {
                            val op = resolveWriteOp(orgId, summary, forceWrite = false)
                            if (op == null) {
                                skipped++
                                WriteMeter.recordSkippedUnchanged(COLLECTION_LABEL, 1)
                                recordPublishedSummaryStats(summary, ChildSummaryTrigger.MANUAL_SYNC, "UNCHANGED", emitSnapshot = false)
                            } else {
                                opsToWrite.add(op)
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            failed++
                            lastErr = t.message
                            WriteMeter.recordFailure(COLLECTION_LABEL, 1)
                            queueForRetry(PendingSummaryEntry(orgId, summary, forceWrite = false, trigger = ChildSummaryTrigger.MANUAL_SYNC))
                        }
                    }

                    if (opsToWrite.isNotEmpty() && isActive) {
                        for (batchChunk in opsToWrite.chunked(maxBatchOps.coerceAtMost(MAX_BATCH_OPS))) {
                            try {
                                writer.commitBatch(orgId, batchChunk)
                                for (op in batchChunk) {
                                    val k = cacheKey(orgId, op.summary.childKey)
                                    lastPublishedHash[k] = op.summary.summaryHash
                                    knownDocExists[k] = true
                                    recordPublishedSummaryStats(op.summary, ChildSummaryTrigger.MANUAL_SYNC, "WRITTEN", emitSnapshot = false)
                                }
                                written += batchChunk.size
                                WriteMeter.recordWrite(COLLECTION_LABEL, batchChunk.size)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                failed += batchChunk.size
                                lastErr = t.message
                                WriteMeter.recordFailure(COLLECTION_LABEL, batchChunk.size)
                                batchChunk.forEach { op ->
                                    queueForRetry(PendingSummaryEntry(orgId, op.summary, forceWrite = false))
                                }
                            }
                        }
                    }

                    emitDiagnosticsSnapshot()
                    processed = end
                    idx = end
                    _syncProgress.value = ParentSyncProgress(
                        isRunning = idx < total,
                        processed = processed,
                        total = total,
                        written = written,
                        skippedUnchanged = skipped,
                        failed = failed,
                        isCancelled = false,
                        isCompleted = idx >= total,
                        resumeIndex = if (idx >= total) 0 else idx,
                        lastError = lastErr
                    )
                }

                val finalState = ParentSyncProgress(
                    isRunning = false,
                    processed = processed,
                    total = total,
                    written = written,
                    skippedUnchanged = skipped,
                    failed = failed,
                    isCancelled = false,
                    isCompleted = true,
                    resumeIndex = 0,
                    lastError = lastErr
                )
                _syncProgress.value = finalState
                onFinished(finalState)
            } catch (_: CancellationException) {
                val cancelledState = ParentSyncProgress(
                    isRunning = false,
                    processed = processed,
                    total = total,
                    written = written,
                    skippedUnchanged = skipped,
                    failed = failed,
                    isCancelled = true,
                    isCompleted = false,
                    resumeIndex = processed,
                    lastError = lastErr
                )
                _syncProgress.value = cancelledState
                onFinished(cancelledState)
            }
        }
    }

    fun cancelManualSync() {
        manualSyncJob?.cancel()
    }

    fun pendingRetryCount(): Int = retryQueue.size

    fun markLocalHash(orgId: String, childKey: String, hash: String, exists: Boolean = true) {
        val key = cacheKey(orgId, childKey)
        if (hash.isNotBlank()) lastPublishedHash[key] = hash
        knownDocExists[key] = exists
    }

    fun clearSessionCaches() {
        calendarDebounceJobs.values.forEach { it.cancel() }
        calendarDebounceJobs.clear()
        lastDailyCalendarRefreshBySchool.clear()
        lastPublishedHash.clear()
        knownDocExists.clear()
        diagnosticsByChildKey.clear()
        _childDiagnostics.value = emptyMap()
    }

    // -------------------------------------------------------------------------
    // INTERNALS
    // -------------------------------------------------------------------------

    private suspend fun flushPendingInternal(includeRetries: Boolean = false): PublishFlushResult {
        val drained = mutex.withLock {
            val items = ArrayList<PendingSummaryEntry>(pendingByKey.size + if (includeRetries) retryQueue.size else 0)
            if (includeRetries && retryQueue.isNotEmpty()) {
                items.addAll(retryQueue.values)
                retryQueue.clear()
            }
            if (pendingByKey.isNotEmpty()) {
                items.addAll(pendingByKey.values)
                pendingByKey.clear()
            }
            items
        }
        if (drained.isEmpty()) return PublishFlushResult()

        // Deduplicate by orgId::childKey keeping the latest entry
        val dedup = LinkedHashMap<String, PendingSummaryEntry>()
        for (item in drained) {
            dedup[cacheKey(item.orgId, item.summary.childKey)] = item
        }

        var written = 0
        var skipped = 0
        var failed = 0
        var anyFailureMessage: String? = null

        val byOrg = dedup.values.groupBy { it.orgId }
        val safeMaxOps = maxBatchOps.coerceIn(1, MAX_BATCH_OPS)

        for ((orgId, orgEntries) in byOrg) {
            val opsToWrite = ArrayList<Pair<SummaryWriteOp, ChildSummaryTrigger?>>(orgEntries.size)
            for (entry in orgEntries) {
                try {
                    val op = resolveWriteOp(orgId, entry.summary, entry.forceWrite)
                    if (op == null) {
                        skipped++
                        WriteMeter.recordSkippedUnchanged(COLLECTION_LABEL, 1)
                        recordPublishedSummaryStats(entry.summary, entry.trigger, "UNCHANGED", emitSnapshot = false)
                    } else {
                        opsToWrite.add(op to entry.trigger)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    failed++
                    anyFailureMessage = t.message
                    WriteMeter.recordFailure(COLLECTION_LABEL, 1)
                    recordPublishedSummaryStats(entry.summary, entry.trigger, "RETRY_QUEUED", emitSnapshot = false)
                    queueForRetry(entry)
                }
            }

            for (chunk in opsToWrite.chunked(safeMaxOps)) {
                try {
                    writer.commitBatch(orgId, chunk.map { it.first })
                    for ((op, trig) in chunk) {
                        val key = cacheKey(orgId, op.summary.childKey)
                        lastPublishedHash[key] = op.summary.summaryHash
                        knownDocExists[key] = true
                        recordPublishedSummaryStats(op.summary, trig, "WRITTEN", emitSnapshot = false)
                    }
                    written += chunk.size
                    WriteMeter.recordWrite(COLLECTION_LABEL, chunk.size)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    failed += chunk.size
                    anyFailureMessage = t.message
                    WriteMeter.recordFailure(COLLECTION_LABEL, chunk.size)
                    chunk.forEach { (op, trig) ->
                        recordPublishedSummaryStats(op.summary, trig, "RETRY_QUEUED", emitSnapshot = false)
                        queueForRetry(PendingSummaryEntry(orgId, op.summary, forceWrite = false, trigger = trig))
                    }
                }
            }
        }

        emitDiagnosticsSnapshot()

        if (failed > 0) {
            scheduleQuietRetry()
            onQuietFailure(
                "Parent data sync queued for retry ($failed pending)${anyFailureMessage?.let { ": $it" }.orEmpty()}"
            )
        }

        return PublishFlushResult(written = written, skippedUnchanged = skipped, failed = failed)
    }

    private suspend fun resolveWriteOp(
        orgId: String,
        summary: BuiltChildSummary,
        forceWrite: Boolean
    ): SummaryWriteOp? {
        val key = cacheKey(orgId, summary.childKey)
        val cachedHash = lastPublishedHash[key]
        val cachedExists = knownDocExists[key]

        if (!forceWrite && cachedHash != null && cachedHash == summary.summaryHash && cachedExists == true) {
            return null
        }

        val existsOnServer: Boolean = if (cachedExists != null) {
            cachedExists
        } else {
            val meta = writer.readExistingMeta(orgId, summary.childKey)
            knownDocExists[key] = meta.exists
            if (meta.summaryHash.isNotBlank()) {
                lastPublishedHash[key] = meta.summaryHash
            }
            if (!forceWrite && meta.exists && meta.summaryHash == summary.summaryHash) {
                return null
            }
            meta.exists
        }

        return SummaryWriteOp(
            summary = summary,
            mergePreservingGuardians = existsOnServer
        )
    }

    private suspend fun queueForRetry(entry: PendingSummaryEntry) {
        mutex.withLock {
            if (retryQueue.size >= MAX_RETRY_QUEUE_SIZE) {
                val oldestKey = retryQueue.keys.firstOrNull()
                if (oldestKey != null) retryQueue.remove(oldestKey)
            }
            retryQueue[cacheKey(entry.orgId, entry.summary.childKey)] = entry
        }
    }

    private fun scheduleQuietRetry() {
        if (retryJob?.isActive == true) return
        retryJob = scope.launch {
            if (retryDelayMs > 0L) delay(retryDelayMs)
            val hasWork = mutex.withLock { retryQueue.isNotEmpty() }
            if (hasWork) {
                flushPendingInternal(includeRetries = true)
            }
        }
    }

    companion object {
        const val COLLECTION_LABEL = "childSummaries"
        const val MAX_BATCH_OPS = 400
        const val MANUAL_SYNC_CHUNK_SIZE = 25
        const val DEFAULT_DEBOUNCE_MS = 600L
        const val DEFAULT_CALENDAR_DEBOUNCE_MS = 60_000L
        const val DEFAULT_RETRY_DELAY_MS = 15_000L
        const val MAX_RETRY_QUEUE_SIZE = 500
        const val MAX_RECENT_TRIGGERS_PER_CHILD = 10

        private val activeInstances = java.util.Collections.synchronizedList(
            mutableListOf<java.lang.ref.WeakReference<ChildSummaryPublisher>>()
        )

        private fun registerInstance(instance: ChildSummaryPublisher) {
            synchronized(activeInstances) {
                activeInstances.removeAll { it.get() == null }
                activeInstances.add(java.lang.ref.WeakReference(instance))
            }
        }

        /**
         * Clears in-memory hash/existence/diagnostics caches across all live [ChildSummaryPublisher]
         * instances (called on org switch, sign-out, and SchoolViewModel.onCleared).
         */
        fun clearSessionCaches() {
            val live = synchronized(activeInstances) {
                activeInstances.removeAll { it.get() == null }
                activeInstances.mapNotNull { it.get() }
            }
            live.forEach { it.clearSessionCaches() }
        }
    }
}
