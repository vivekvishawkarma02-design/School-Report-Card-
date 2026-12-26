package com.example.data.cloud

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Key identifying a unique shared Firestore collection/query listener.
 *
 * Listeners are keyed by:
 * - [orgId]: the active organisation ID (switching orgs immediately closes previous org listeners).
 * - [collectionPath]: canonical Firestore collection path (e.g., `"organisations/{orgId}/feeReceipts"`
 *   or `"organisations/{orgId}/schools/{schoolId}/students"`).
 * - [queryKey]: canonical descriptor of any `.whereEqualTo(...)` / `.orderBy(...)` / `.limit(...)` clauses
 *   (defaults to `"ALL"` for unfiltered collection listeners).
 * - [includeMetadataChanges]: whether `MetadataChanges.INCLUDE` is enabled on the underlying snapshot listener.
 */
data class SharedListenerKey(
    val orgId: String,
    val collectionPath: String,
    val queryKey: String = "ALL",
    val includeMetadataChanges: Boolean = true
)

/**
 * Debug-only Firestore Read Meter (Step 4).
 *
 * Counts how many snapshot documents (`snapshot.size()`, not `documentChanges`) were delivered
 * per collection during the current session and logs a summary line with tag `"ReadMeter"`
 * every 30 seconds.
 *
 * Strictly gated by [BuildConfig.DEBUG]: in release builds, every method is a zero-overhead no-op.
 */
object ReadMeter {
    private const val TAG = "ReadMeter"
    private const val LOG_INTERVAL_MS = 30_000L

    private val docsPerCollection = ConcurrentHashMap<String, AtomicLong>()
    private val snapshotsPerCollection = ConcurrentHashMap<String, AtomicLong>()
    private val oneShotDocsPerCollection = ConcurrentHashMap<String, AtomicLong>()
    private val oneShotCallsPerCollection = ConcurrentHashMap<String, AtomicLong>()
    private val periodicLoggerStarted = AtomicBoolean(false)
    private var loggerScope: CoroutineScope? = null

    fun recordSnapshot(collectionPath: String, documentCount: Int, queryKey: String = "ALL") {
        if (!BuildConfig.DEBUG) return
        val baseLabel = normalizeCollectionLabel(collectionPath)
        val label = if (queryKey.isNotBlank() && queryKey != "ALL") {
            "$baseLabel[$queryKey]"
        } else {
            baseLabel
        }
        docsPerCollection.getOrPut(label) { AtomicLong(0L) }.addAndGet(documentCount.coerceAtLeast(0).toLong())
        snapshotsPerCollection.getOrPut(label) { AtomicLong(0L) }.incrementAndGet()
        ensurePeriodicLoggerRunning()
    }

    fun recordOneShotGet(collectionPath: String, documentCount: Int, queryKey: String = "ALL") {
        val baseLabel = normalizeCollectionLabel(collectionPath)
        val label = if (queryKey.isNotBlank() && queryKey != "ALL") {
            "$baseLabel[$queryKey]"
        } else {
            baseLabel
        }
        oneShotDocsPerCollection.getOrPut(label) { AtomicLong(0L) }.addAndGet(documentCount.coerceAtLeast(0).toLong())
        oneShotCallsPerCollection.getOrPut(label) { AtomicLong(0L) }.incrementAndGet()
        if (BuildConfig.DEBUG) {
            ensurePeriodicLoggerRunning()
        }
    }

    fun snapshotCountsForDebug(): Map<String, Long> {
        if (!BuildConfig.DEBUG) return emptyMap()
        return docsPerCollection.entries.associate { (k, v) -> k to v.get() }
    }

    fun oneShotCountsForDebug(): Map<String, Long> {
        return oneShotDocsPerCollection.entries.associate { (k, v) -> k to v.get() }
    }

    fun oneShotCallCounts(): Map<String, Long> {
        return oneShotCallsPerCollection.entries.associate { (k, v) -> k to v.get() }
    }

    fun totalOneShotCalls(): Int =
        oneShotCallsPerCollection.values.sumOf { it.get() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    fun resetForDebug() {
        docsPerCollection.clear()
        snapshotsPerCollection.clear()
        oneShotDocsPerCollection.clear()
        oneShotCallsPerCollection.clear()
    }

    fun logSummaryNow(reason: String = "") {
        if (!BuildConfig.DEBUG) return
        val prefix = if (reason.isBlank()) "" else "[$reason] "
        try {
            Log.d(TAG, "$prefix${buildSummaryLine()}")
        } catch (_: Throwable) {
            // Ignore Logcat stubs in local JVM unit tests
        }
    }

    internal fun buildSummaryLine(activeListeners: Int = SharedCollectionListeners.activeListenerCount()): String {
        if (!BuildConfig.DEBUG) return ""
        val allCollections = (docsPerCollection.keys + oneShotDocsPerCollection.keys).toSet()
        val entries = allCollections
            .map { col ->
                val liveDocs = docsPerCollection[col]?.get() ?: 0L
                val snaps = snapshotsPerCollection[col]?.get() ?: 0L
                val getDocs = oneShotDocsPerCollection[col]?.get() ?: 0L
                val gets = oneShotCallsPerCollection[col]?.get() ?: 0L
                CollectionMeterRow(col, liveDocs, snaps, getDocs, gets)
            }
            .sortedByDescending { it.totalDocs }
        val totalLiveDocs = entries.sumOf { it.liveDocs }
        val totalOneShotDocs = entries.sumOf { it.oneShotDocs }
        val totalDocs = totalLiveDocs + totalOneShotDocs
        val totalSnaps = entries.sumOf { it.snapshots }
        val totalGets = entries.sumOf { it.oneShotCalls }
        val breakdown = if (entries.isEmpty()) {
            "none"
        } else {
            entries.joinToString(", ") { row ->
                if (row.oneShotCalls > 0L) {
                    "${row.collection}=${row.totalDocs} docs (${row.snapshots}x live, ${row.oneShotCalls}x get)"
                } else {
                    "${row.collection}=${row.liveDocs} docs (${row.snapshots}x)"
                }
            }
        }
        return "Session snapshot reads: activeListeners=$activeListeners, totalDocs=$totalDocs (live=$totalLiveDocs, get=$totalOneShotDocs), totalSnapshots=$totalSnaps, totalGets=$totalGets | [$breakdown]"
    }

    private data class CollectionMeterRow(
        val collection: String,
        val liveDocs: Long,
        val snapshots: Long,
        val oneShotDocs: Long,
        val oneShotCalls: Long
    ) {
        val totalDocs: Long get() = liveDocs + oneShotDocs
    }

    private fun ensurePeriodicLoggerRunning() {
        if (!BuildConfig.DEBUG) return
        if (periodicLoggerStarted.compareAndSet(false, true)) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            loggerScope = scope
            scope.launch {
                while (isActive) {
                    delay(LOG_INTERVAL_MS)
                    if (docsPerCollection.isNotEmpty() || oneShotDocsPerCollection.isNotEmpty()) {
                        try {
                            Log.d(TAG, buildSummaryLine())
                        } catch (_: Throwable) {
                            // Ignore Logcat stubs in local JVM unit tests
                        }
                    }
                }
            }
        }
    }

    private fun normalizeCollectionLabel(collectionPath: String): String {
        val segments = collectionPath.trim('/').split('/').filter { it.isNotBlank() }
        return when {
            segments.size >= 5 && segments[0] == "organisations" && segments[2] == "schools" ->
                "schools/{schoolId}/${segments.drop(4).joinToString("/")}"
            segments.size >= 3 && segments[0] == "organisations" ->
                segments.drop(2).joinToString("/")
            else -> collectionPath
        }
    }
}

/**
 * Reusable, reference-counted shared listener cache keyed on [SharedListenerKey]:
 * `(orgId, collectionPath, queryKey, includeMetadataChanges)`.
 *
 * - Uses `shareIn(entryScope, SharingStarted.WhileSubscribed(stopTimeoutMillis, replayExpirationMillis = 0L), replay = 1)`
 *   so multiple subscribers to the same collection/query attach only ONE upstream Firestore listener,
 *   new subscribers immediately receive the latest cached snapshot (`replay = 1`), and the upstream
 *   listener detaches [stopTimeoutMillis] (default 5,000 ms) after the last subscriber unsubscribes.
 * - Switching `orgId` or calling [clearAll] / [clearOrg] cancels old listener scopes and evicts
 *   cached flows so previous org/user/school data never leaks to new subscribers.
 */
class SharedListenerCache<T>(
    private val parentScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val stopTimeoutMillis: Long = 5_000L,
    private val onSnapshotSize: ((collectionPath: String, size: Int) -> Unit)? = null,
    private val onSnapshotKeySize: ((key: SharedListenerKey, size: Int) -> Unit)? = null
) {
    private class Entry<T>(
        val key: SharedListenerKey,
        val job: Job,
        val flow: Flow<T>
    )

    private val lock = Any()
    private val entries = ConcurrentHashMap<SharedListenerKey, Entry<T>>()
    @Volatile
    private var activeOrgId: String? = null

    fun getOrCreate(
        key: SharedListenerKey,
        sizeExtractor: ((T) -> Int)? = null,
        upstreamFactory: (SharedListenerKey) -> Flow<T>
    ): Flow<T> {
        synchronized(lock) {
            if (key.orgId.isNotBlank()) {
                val previousOrg = activeOrgId
                if (previousOrg != null && previousOrg != key.orgId) {
                    clearOrgLocked(previousOrg)
                }
                activeOrgId = key.orgId
            }

            entries[key]?.let { existing ->
                if (existing.job.isActive) {
                    return existing.flow
                } else {
                    entries.remove(key)
                }
            }

            val entryJob = SupervisorJob(parentScope.coroutineContext[Job])
            val entryScope = CoroutineScope(parentScope.coroutineContext + entryJob)

            val sharedResultFlow = upstreamFactory(key)
                .onEach { value ->
                    if (sizeExtractor != null) {
                        val size = sizeExtractor(value)
                        onSnapshotSize?.invoke(key.collectionPath, size)
                        onSnapshotKeySize?.invoke(key, size)
                    }
                }
                .map<T, Result<T>> { Result.success(it) }
                .catch { e ->
                    synchronized(lock) {
                        entries.remove(key)
                    }
                    emit(Result.failure(e))
                }
                .shareIn(
                    scope = entryScope,
                    started = SharingStarted.WhileSubscribed(
                        stopTimeoutMillis = stopTimeoutMillis,
                        replayExpirationMillis = 0L
                    ),
                    replay = 1
                )

            val unwrappedFlow: Flow<T> = sharedResultFlow.map { result -> result.getOrThrow() }
            val newEntry = Entry(key = key, job = entryJob, flow = unwrappedFlow)
            entries[key] = newEntry
            return unwrappedFlow
        }
    }

    fun clearOrg(orgId: String) {
        synchronized(lock) {
            clearOrgLocked(orgId)
        }
    }

    private fun clearOrgLocked(orgId: String) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (item.key.orgId == orgId) {
                item.value.job.cancel()
                iterator.remove()
            }
        }
        if (activeOrgId == orgId) {
            activeOrgId = null
        }
    }

    fun clearAll() {
        synchronized(lock) {
            entries.values.forEach { it.job.cancel() }
            entries.clear()
            activeOrgId = null
        }
    }

    fun activeKeyCount(): Int = synchronized(lock) { entries.size }
}

/**
 * Production singleton managing shared Firestore `QuerySnapshot` listeners across all repositories.
 */
object SharedCollectionListeners {
    private val cache = SharedListenerCache<QuerySnapshot>(
        parentScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        stopTimeoutMillis = 5_000L,
        onSnapshotKeySize = { key, size ->
            if (BuildConfig.DEBUG) {
                ReadMeter.recordSnapshot(key.collectionPath, size, key.queryKey)
            }
        }
    )

    /**
     * Observes an unfiltered organisation-level subcollection `organisations/{orgId}/{collectionName}`
     * through the shared listener cache.
     */
    fun observeOrgCollection(
        db: FirebaseFirestore,
        orgId: String,
        collectionName: String,
        includeMetadataChanges: Boolean = true
    ): Flow<QuerySnapshot> {
        val collectionPath = "organisations/$orgId/$collectionName"
        return observeQuery(
            orgId = orgId,
            collectionPath = collectionPath,
            queryKey = "ALL",
            includeMetadataChanges = includeMetadataChanges
        ) {
            db.collection("organisations").document(orgId).collection(collectionName)
        }
    }

    /**
     * When [FirestoreScaleFlags.isBoundedV2Enabled] is true and [cutoffValue] is non-blank,
     * observes [collectionName] with a single-field range filter (`filterField >= cutoffValue`)
     * requiring zero composite indexes; otherwise delegates to [observeOrgCollection] (`ALL`).
     */
    fun observeOrgCollectionSinceOrAll(
        db: FirebaseFirestore,
        orgId: String,
        collectionName: String,
        filterField: String,
        cutoffValue: String,
        queryPrefix: String = "since",
        includeMetadataChanges: Boolean = true
    ): Flow<QuerySnapshot> {
        val cleanCutoff = cutoffValue.trim()
        val queryKey = CollectionQueryLimits.resolveRollingWindowQueryKey(
            boundedV2Enabled = FirestoreScaleFlags.isBoundedV2Enabled(),
            prefix = queryPrefix,
            cutoffValue = cleanCutoff
        )
        if (queryKey == "ALL") {
            return observeOrgCollection(db, orgId, collectionName, includeMetadataChanges)
        }
        val collectionPath = "organisations/$orgId/$collectionName"
        return observeQuery(
            orgId = orgId,
            collectionPath = collectionPath,
            queryKey = queryKey,
            includeMetadataChanges = includeMetadataChanges
        ) {
            db.collection("organisations").document(orgId)
                .collection(collectionName)
                .whereGreaterThanOrEqualTo(filterField, cleanCutoff)
        }
    }

    /**
     * Observes a school-level subcollection `organisations/{orgId}/schools/{schoolId}/{collectionName}`
     * through the shared listener cache.
     */
    fun observeSchoolCollection(
        db: FirebaseFirestore,
        orgId: String,
        schoolId: String,
        collectionName: String,
        includeMetadataChanges: Boolean = true
    ): Flow<QuerySnapshot> {
        val collectionPath = "organisations/$orgId/schools/$schoolId/$collectionName"
        return observeQuery(
            orgId = orgId,
            collectionPath = collectionPath,
            queryKey = "ALL",
            includeMetadataChanges = includeMetadataChanges
        ) {
            db.collection("organisations").document(orgId)
                .collection("schools").document(schoolId)
                .collection(collectionName)
        }
    }

    /**
     * Observes an arbitrary Firestore [Query] identified by `(orgId, collectionPath, queryKey)`
     * through the shared listener cache.
     */
    fun observeQuery(
        orgId: String,
        collectionPath: String,
        queryKey: String = "ALL",
        includeMetadataChanges: Boolean = true,
        queryProvider: () -> Query
    ): Flow<QuerySnapshot> {
        val key = SharedListenerKey(
            orgId = orgId,
            collectionPath = collectionPath,
            queryKey = queryKey,
            includeMetadataChanges = includeMetadataChanges
        )
        return cache.getOrCreate(
            key = key,
            sizeExtractor = { snap -> snap.size() }
        ) {
            val metadataChanges = if (includeMetadataChanges) {
                MetadataChanges.INCLUDE
            } else {
                MetadataChanges.EXCLUDE
            }
            queryProvider().snapshots(metadataChanges)
        }
    }

    /**
     * Returns the number of currently active/cached shared Firestore listener keys.
     */
    fun activeListenerCount(): Int = cache.activeKeyCount()

    /**
     * Closes and removes all cached listeners for a specific [orgId].
     */
    fun clearOrg(orgId: String) {
        cache.clearOrg(orgId)
    }

    /**
     * Closes and removes all cached listeners across all organisations (e.g. on sign-out or cache wipe).
     */
    fun clearAll() {
        cache.clearAll()
    }
}
