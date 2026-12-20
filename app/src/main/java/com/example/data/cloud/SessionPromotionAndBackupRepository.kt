package com.example.data.cloud

import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.BackupExportLogRecord
import com.example.domain.BackupExportScope
import com.example.domain.BulkImportExecutionReport
import com.example.domain.BulkImportLogRecord
import com.example.domain.BulkImportPartialFailureException
import com.example.domain.BulkImportPreviewRow
import com.example.domain.BulkImportProgressState
import com.example.domain.BulkStudentImportEngine
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.ImportRowAction
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.PromotionBatchPlan
import com.example.domain.PromotionRecord
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolClassOrderConfig
import com.example.domain.SessionBackupAccessEvaluator
import com.example.domain.SessionCopyOptions
import com.example.domain.SessionTransitionEngine
import com.example.domain.SessionTransitionRecord
import com.example.domain.SessionTransitionStatus
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentInfoValidator
import com.example.domain.StudentLifecycle
import com.example.util.OperationType
import com.example.util.formatTaggedSyncError
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.handleFirestoreError
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class CloudSessionBackupSnapshot(
    val schoolClassOrders: List<SchoolClassOrderConfig> = emptyList(),
    val sessionTransitions: List<SessionTransitionRecord> = emptyList(),
    val promotionRecords: List<PromotionRecord> = emptyList(),
    val bulkImportLogs: List<BulkImportLogRecord> = emptyList(),
    val backupExportLogs: List<BackupExportLogRecord> = emptyList(),
    val hasMoreBulkImportLogs: Boolean = false,
    val hasMoreBackupExportLogs: Boolean = false,
    // Shared fallback slices for delegated sessionPromotion users without Fees/Attendance modules
    val sharedFeeStructures: List<FeeStructureConfig> = emptyList(),
    val sharedFeeOverrides: List<StudentFeeOverride> = emptyList(),
    val sharedFeeReceipts: List<FeeReceiptRecord> = emptyList(),
    val sharedSchoolCalendars: List<SchoolCalendarConfig> = emptyList(),
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

private data class SessionBackupSlice<T>(
    val value: T,
    val pendingCount: Int = 0,
    val isFromCache: Boolean = false,
    val hasMore: Boolean = false
)

private data class SessionBackupCoreBundle(
    val classOrders: SessionBackupSlice<List<SchoolClassOrderConfig>> = SessionBackupSlice(emptyList()),
    val transitions: SessionBackupSlice<List<SessionTransitionRecord>> = SessionBackupSlice(emptyList()),
    val promotionRecords: SessionBackupSlice<List<PromotionRecord>> = SessionBackupSlice(emptyList()),
    val bulkImportLogs: SessionBackupSlice<List<BulkImportLogRecord>> = SessionBackupSlice(emptyList()),
    val backupExportLogs: SessionBackupSlice<List<BackupExportLogRecord>> = SessionBackupSlice(emptyList())
)

private data class SessionBackupSharedBundle(
    val feeStructures: SessionBackupSlice<List<FeeStructureConfig>> = SessionBackupSlice(emptyList()),
    val feeOverrides: SessionBackupSlice<List<StudentFeeOverride>> = SessionBackupSlice(emptyList()),
    val feeReceipts: SessionBackupSlice<List<FeeReceiptRecord>> = SessionBackupSlice(emptyList()),
    val calendars: SessionBackupSlice<List<SchoolCalendarConfig>> = SessionBackupSlice(emptyList())
)

/**
 * Offline-First Session Promotion, Bulk Student Import & Backup Repository:
 * - `schoolClassOrders`
 * - `sessionTransitions`
 * - `promotionRecords`
 * - `bulkImportLogs` (Owner ONLY)
 * - `backupExportLogs` (Owner ONLY)
 *
 * All writes enqueue immediately against Firestore's local cache with deterministic document IDs,
 * chunked atomic WriteBatch commits, resume/rollback support, and Owner-only 7-day Undo.
 */
class SessionPromotionAndBackupRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    @Volatile
    private var lastRetryAction: (() -> Unit)? = null

    private val bulkImportLiveTailByOrg = ConcurrentHashMap<String, DocumentSnapshot>()
    private val bulkImportPagedCursorByOrg = ConcurrentHashMap<String, DocumentSnapshot>()
    private val backupExportLiveTailByOrg = ConcurrentHashMap<String, DocumentSnapshot>()
    private val backupExportPagedCursorByOrg = ConcurrentHashMap<String, DocumentSnapshot>()

    private fun orgDoc(orgId: String) = db.collection("organisations").document(orgId)

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in first.")

    private fun attachSyncListeners(
        task: Task<Void>,
        opType: OperationType,
        path: String,
        retryAction: (() -> Unit)? = null
    ) {
        task.addOnSuccessListener {
            if (_syncError.value != null) {
                _syncError.value = null
                lastRetryAction = null
            }
        }.addOnFailureListener { e ->
            handleFirestoreError(e, opType, path)
            _syncError.value = formatTaggedSyncError(e, "Failed to sync Session/Import/Backup changes.", opType, path)
            if (retryAction != null) lastRetryAction = retryAction
        }
    }

    fun clearSyncError() {
        _syncError.value = null
    }

    fun retrySync(): Boolean {
        val act = lastRetryAction ?: return false
        _syncError.value = null
        act.invoke()
        return true
    }

    private fun filterSchoolScopedDocs(
        docs: List<DocumentSnapshot>,
        member: MemberAccessProfile
    ): List<DocumentSnapshot> {
        if (OrgAccessEvaluator.isOwner(member) || member.allSchools) return docs
        val allowed = member.allowedSchoolIds.toSet()
        return docs.filter { doc ->
            val schoolId = doc.getString("schoolId").orEmpty()
            schoolId.isEmpty() || schoolId in allowed
        }
    }

    fun observeSessionBackupData(
        orgId: String,
        member: MemberAccessProfile?
    ): Flow<CloudSessionBackupSnapshot> {
        if (orgId.isBlank() || member == null || !OrgAccessEvaluator.isActive(member)) {
            return flowOf(CloudSessionBackupSnapshot())
        }

        val canViewSessionPromo = SessionBackupAccessEvaluator.canViewSessionPromotion(member)
        val canViewPromHistory = canViewSessionPromo ||
            OrgAccessEvaluator.canViewModule(member, AppModule.STUDENTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.STUDENT_REGISTER)
        val canViewAdminLogs = SessionBackupAccessEvaluator.canUseBulkStudentImport(member)

        val classOrdersFlow: Flow<SessionBackupSlice<List<SchoolClassOrderConfig>>> = if (!canViewSessionPromo) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            orgDoc(orgId).collection("schoolClassOrders")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SessionBackupSlice(
                        value = docs.mapNotNull { d -> SchoolClassOrderConfig.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) },
                        pendingCount = docs.count { it.metadata.hasPendingWrites() },
                        isFromCache = snap.metadata.isFromCache
                    )
                }
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(SessionBackupSlice(emptyList()))
                }
        }

        val transitionsFlow: Flow<SessionBackupSlice<List<SessionTransitionRecord>>> = if (!canViewSessionPromo) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            orgDoc(orgId).collection("sessionTransitions")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SessionBackupSlice(
                        value = docs.mapNotNull { d -> SessionTransitionRecord.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) }
                            .sortedByDescending { it.appliedAtMs },
                        pendingCount = docs.count { it.metadata.hasPendingWrites() },
                        isFromCache = snap.metadata.isFromCache
                    )
                }
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(SessionBackupSlice(emptyList()))
                }
        }

        val promotionsFlow: Flow<SessionBackupSlice<List<PromotionRecord>>> = if (!canViewPromHistory) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            orgDoc(orgId).collection("promotionRecords")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SessionBackupSlice(
                        value = docs.mapNotNull { d -> PromotionRecord.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) }
                            .sortedWith(compareByDescending<PromotionRecord> { it.confirmedAtMs }.thenBy { it.studentName.lowercase(Locale.US) }),
                        pendingCount = docs.count { it.metadata.hasPendingWrites() },
                        isFromCache = snap.metadata.isFromCache
                    )
                }
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(SessionBackupSlice(emptyList()))
                }
        }

        val importSpec = CollectionQueryLimits.BULK_IMPORT_LOG_SPEC
        val importLogsFlow: Flow<SessionBackupSlice<List<BulkImportLogRecord>>> = if (!canViewAdminLogs) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            SharedCollectionListeners
                .observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/bulkImportLogs",
                    queryKey = importSpec.queryKey,
                    includeMetadataChanges = true
                ) {
                    orgDoc(orgId).collection("bulkImportLogs")
                        .orderBy(importSpec.orderByField, Query.Direction.DESCENDING)
                        .limit(importSpec.limit.toLong())
                }
                .map { snap ->
                    val lastDoc = snap.documents.lastOrNull()
                    if (lastDoc != null) {
                        bulkImportLiveTailByOrg[orgId] = lastDoc
                    } else {
                        bulkImportLiveTailByOrg.remove(orgId)
                    }
                    SessionBackupSlice(
                        value = snap.documents.mapNotNull { d -> BulkImportLogRecord.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) }
                            .sortedByDescending { it.importedAtMs },
                        pendingCount = snap.documents.count { it.metadata.hasPendingWrites() },
                        isFromCache = snap.metadata.isFromCache,
                        hasMore = snap.documents.size >= importSpec.limit
                    )
                }
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(SessionBackupSlice(emptyList()))
                }
        }

        val backupSpec = CollectionQueryLimits.BACKUP_EXPORT_LOG_SPEC
        val backupLogsFlow: Flow<SessionBackupSlice<List<BackupExportLogRecord>>> = if (!canViewAdminLogs) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            SharedCollectionListeners
                .observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/backupExportLogs",
                    queryKey = backupSpec.queryKey,
                    includeMetadataChanges = true
                ) {
                    orgDoc(orgId).collection("backupExportLogs")
                        .orderBy(backupSpec.orderByField, Query.Direction.DESCENDING)
                        .limit(backupSpec.limit.toLong())
                }
                .map { snap ->
                    val lastDoc = snap.documents.lastOrNull()
                    if (lastDoc != null) {
                        backupExportLiveTailByOrg[orgId] = lastDoc
                    } else {
                        backupExportLiveTailByOrg.remove(orgId)
                    }
                    SessionBackupSlice(
                        value = snap.documents.mapNotNull { d -> BackupExportLogRecord.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) }
                            .sortedByDescending { it.exportedAtMs },
                        pendingCount = snap.documents.count { it.metadata.hasPendingWrites() },
                        isFromCache = snap.metadata.isFromCache,
                        hasMore = snap.documents.size >= backupSpec.limit
                    )
                }
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(SessionBackupSlice(emptyList()))
                }
        }

        val coreFlow = combine(
            classOrdersFlow,
            transitionsFlow,
            promotionsFlow,
            importLogsFlow,
            backupLogsFlow
        ) { orders, transitions, proms, imports, backups ->
            SessionBackupCoreBundle(orders, transitions, proms, imports, backups)
        }

        // Only attach fallback fee/calendar listeners if user has sessionPromotion WITHOUT fees/attendance
        val needSharedFees = canViewSessionPromo && !OrgAccessEvaluator.canViewModule(member, AppModule.FEES)
        val needSharedCalendars = canViewSessionPromo && !OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE)

        val sharedFeeStructuresFlow: Flow<SessionBackupSlice<List<FeeStructureConfig>>> = if (!needSharedFees) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            SharedCollectionListeners.observeOrgCollection(db, orgId, "feeStructures")
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SessionBackupSlice(docs.mapNotNull { d -> FeeStructureConfig.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) })
                }
                .catch { e -> if (e is CancellationException) throw e; emit(SessionBackupSlice(emptyList())) }
        }

        val sharedFeeOverridesFlow: Flow<SessionBackupSlice<List<StudentFeeOverride>>> = if (!needSharedFees) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            SharedCollectionListeners.observeOrgCollection(db, orgId, "studentFeeOverrides")
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SessionBackupSlice(docs.mapNotNull { d -> StudentFeeOverride.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) })
                }
                .catch { e -> if (e is CancellationException) throw e; emit(SessionBackupSlice(emptyList())) }
        }

        val sharedFeeReceiptsFlow: Flow<SessionBackupSlice<List<FeeReceiptRecord>>> = if (!needSharedFees) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            SharedCollectionListeners.observeOrgCollection(db, orgId, "feeReceipts")
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SessionBackupSlice(docs.mapNotNull { d -> FeeReceiptRecord.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) })
                }
                .catch { e -> if (e is CancellationException) throw e; emit(SessionBackupSlice(emptyList())) }
        }

        val sharedCalendarsFlow: Flow<SessionBackupSlice<List<SchoolCalendarConfig>>> = if (!needSharedCalendars) {
            flowOf(SessionBackupSlice(emptyList()))
        } else {
            SharedCollectionListeners.observeOrgCollection(db, orgId, "schoolCalendars")
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SessionBackupSlice(docs.mapNotNull { d -> SchoolCalendarConfig.fromMap(d.id, d.data, d.metadata.hasPendingWrites()) })
                }
                .catch { e -> if (e is CancellationException) throw e; emit(SessionBackupSlice(emptyList())) }
        }

        val sharedFlow = combine(
            sharedFeeStructuresFlow,
            sharedFeeOverridesFlow,
            sharedFeeReceiptsFlow,
            sharedCalendarsFlow
        ) { structs, overrides, receipts, cals ->
            SessionBackupSharedBundle(structs, overrides, receipts, cals)
        }

        return combine(coreFlow, sharedFlow) { core, shared ->
            CloudSessionBackupSnapshot(
                schoolClassOrders = core.classOrders.value,
                sessionTransitions = core.transitions.value,
                promotionRecords = core.promotionRecords.value,
                bulkImportLogs = core.bulkImportLogs.value,
                backupExportLogs = core.backupExportLogs.value,
                hasMoreBulkImportLogs = canViewAdminLogs && core.bulkImportLogs.hasMore,
                hasMoreBackupExportLogs = canViewAdminLogs && core.backupExportLogs.hasMore,
                sharedFeeStructures = shared.feeStructures.value,
                sharedFeeOverrides = shared.feeOverrides.value,
                sharedFeeReceipts = shared.feeReceipts.value,
                sharedSchoolCalendars = shared.calendars.value,
                pendingWriteCount = core.classOrders.pendingCount +
                    core.transitions.pendingCount +
                    core.promotionRecords.pendingCount +
                    core.bulkImportLogs.pendingCount +
                    core.backupExportLogs.pendingCount,
                isFromCache = core.transitions.isFromCache
            )
        }
    }

    suspend fun fetchNextBulkImportLogsPage(
        orgId: String,
        member: MemberAccessProfile,
        limit: Int = CollectionQueryLimits.BULK_IMPORT_LOG_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<BulkImportLogRecord>> {
        if (!SessionBackupAccessEvaluator.canUseBulkStudentImport(member)) {
            return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        }
        val cursor = bulkImportPagedCursorByOrg[orgId] ?: bulkImportLiveTailByOrg[orgId]
            ?: return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        val path = "organisations/$orgId/bulkImportLogs"
        val spec = CollectionQueryLimits.BULK_IMPORT_LOG_SPEC
        return try {
            val snap = orgDoc(orgId).collection("bulkImportLogs")
                .orderBy(spec.orderByField, Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(limit.toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size(), spec.queryKey)
            val docs = snap.documents
            docs.lastOrNull()?.let { bulkImportPagedCursorByOrg[orgId] = it }
            val items = docs.mapNotNull { d ->
                BulkImportLogRecord.fromMap(d.id, d.data, d.metadata.hasPendingWrites())
            }.sortedByDescending { it.importedAtMs }
            Result.success(
                CollectionQueryLimits.CursorPageResult(
                    items = items,
                    hasMore = docs.size >= limit
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun fetchNextBackupExportLogsPage(
        orgId: String,
        member: MemberAccessProfile,
        limit: Int = CollectionQueryLimits.BACKUP_EXPORT_LOG_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<BackupExportLogRecord>> {
        if (!SessionBackupAccessEvaluator.canUseBulkStudentImport(member)) {
            return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        }
        val cursor = backupExportPagedCursorByOrg[orgId] ?: backupExportLiveTailByOrg[orgId]
            ?: return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        val path = "organisations/$orgId/backupExportLogs"
        val spec = CollectionQueryLimits.BACKUP_EXPORT_LOG_SPEC
        return try {
            val snap = orgDoc(orgId).collection("backupExportLogs")
                .orderBy(spec.orderByField, Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(limit.toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size(), spec.queryKey)
            val docs = snap.documents
            docs.lastOrNull()?.let { backupExportPagedCursorByOrg[orgId] = it }
            val items = docs.mapNotNull { d ->
                BackupExportLogRecord.fromMap(d.id, d.data, d.metadata.hasPendingWrites())
            }.sortedByDescending { it.exportedAtMs }
            Result.success(
                CollectionQueryLimits.CursorPageResult(
                    items = items,
                    hasMore = docs.size >= limit
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun resetHistoryLogPagination(orgId: String? = null) {
        if (orgId.isNullOrBlank()) {
            bulkImportLiveTailByOrg.clear()
            bulkImportPagedCursorByOrg.clear()
            backupExportLiveTailByOrg.clear()
            backupExportPagedCursorByOrg.clear()
        } else {
            bulkImportLiveTailByOrg.remove(orgId)
            bulkImportPagedCursorByOrg.remove(orgId)
            backupExportLiveTailByOrg.remove(orgId)
            backupExportPagedCursorByOrg.remove(orgId)
        }
    }

    // =========================================================================
    // 1. SAVE CLASS ORDER PER SCHOOL
    // =========================================================================
    fun saveSchoolClassOrder(
        orgId: String,
        schoolId: String,
        orderedClassNames: List<String>,
        actorName: String
    ): Result<Unit> {
        val cleanList = orderedClassNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanList.isEmpty()) return Result.failure(IllegalArgumentException("Class order cannot be empty."))
        return try {
            val uid = requireUid()
            val cfg = SchoolClassOrderConfig(
                schoolId = schoolId,
                orderedClassNames = cleanList,
                updatedByUid = uid,
                updatedByName = actorName,
                clientEditedAtMs = System.currentTimeMillis()
            )
            val ref = orgDoc(orgId).collection("schoolClassOrders").document(schoolId)
            val payload = cfg.toFirestoreMap(uid, actorName, cfg.clientEditedAtMs, FieldValue.serverTimestamp())
            val task = ref.set(payload)
            attachSyncListeners(task, OperationType.WRITE, "organisations/$orgId/schoolClassOrders/$schoolId") {
                ref.set(payload)
            }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "CLASS_ORDER_UPDATED",
                targetType = "sessionTransition",
                targetId = schoolId,
                summary = "Updated class promotion order (${cleanList.joinToString(" -> ").take(180)})",
                schoolId = schoolId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =========================================================================
    // 2. BATCHED SESSION START & PROMOTION (RESUME-SAFE + ROLLBACK-SAFE)
    // =========================================================================
    fun applySessionStartAndPromotionBatched(
        orgId: String,
        schoolId: String,
        fromSession: String,
        toSession: String,
        startDateIso: String,
        endDateIso: String,
        copyOptions: SessionCopyOptions,
        plan: PromotionBatchPlan,
        copiedFeeStructure: FeeStructureConfig?,
        copiedCalendar: SchoolCalendarConfig?,
        classDocIdByClassName: Map<String, String>,
        currentSettings: CloudOrgSettings,
        actorName: String,
        startFromBatchIndex: Int = 0
    ): Result<SessionTransitionRecord> {
        return try {
            val uid = requireUid()
            val nowMs = System.currentTimeMillis()
            val transitionRef = orgDoc(orgId).collection("sessionTransitions").document(plan.transitionId)

            val createdFeeStructId = if (copyOptions.copyFeeStructure && copiedFeeStructure != null) copiedFeeStructure.id else ""
            val createdCalId = if (copyOptions.copySchoolCalendar && copiedCalendar != null) copiedCalendar.id else ""

            val baseTransition = SessionTransitionRecord(
                id = plan.transitionId,
                schoolId = schoolId,
                fromSession = fromSession,
                toSession = toSession,
                startDateIso = startDateIso,
                endDateIso = endDateIso,
                status = SessionTransitionStatus.IN_PROGRESS,
                copyOptions = copyOptions,
                totalStudentsEvaluated = plan.totalStudentsEvaluated,
                promotedCount = plan.promotedCount,
                gracePromotedCount = plan.gracePromotedCount,
                detainedCount = plan.detainedCount,
                leftCount = plan.leftCount,
                passedOutCount = plan.passedOutCount,
                totalDuesCarriedForwardRs = plan.totalDuesCarriedForwardRs,
                totalBatches = plan.chunks.size,
                completedBatches = startFromBatchIndex.coerceIn(0, plan.chunks.size),
                createdStudentDocIds = plan.createdStudentDocIds,
                createdFeeOverrideDocIds = plan.createdFeeOverrideDocIds,
                createdPromotionRecordIds = plan.createdPromotionRecordIds,
                createdFeeStructureDocId = createdFeeStructId,
                createdCalendarDocId = createdCalId,
                previousCurrentSession = currentSettings.currentSession,
                previousSessionsCsv = currentSettings.sessionsCsv,
                appliedByUid = uid,
                appliedByName = actorName.ifBlank { "Owner" },
                appliedAtMs = nowMs,
                undoExpiresAtMs = nowMs + SessionTransitionEngine.UNDO_WINDOW_MS
            )

            // Batch 0: write IN_PROGRESS marker + copied FeeStructure + copied SchoolCalendar
            if (startFromBatchIndex == 0) {
                val initBatch = db.batch()
                initBatch.set(transitionRef, baseTransition.toFirestoreMap(FieldValue.serverTimestamp()))
                if (copyOptions.copyFeeStructure && copiedFeeStructure != null) {
                    val fRef = orgDoc(orgId).collection("feeStructures").document(copiedFeeStructure.id)
                    val fPayload = copiedFeeStructure.toFirestoreMap(uid, actorName, nowMs) +
                        mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    initBatch.set(fRef, fPayload)
                }
                if (copyOptions.copySchoolCalendar && copiedCalendar != null) {
                    val cRef = orgDoc(orgId).collection("schoolCalendars").document(copiedCalendar.id)
                    val cPayload = copiedCalendar.toFirestoreMap(
                        actorUid = uid,
                        createdAtValue = FieldValue.serverTimestamp(),
                        updatedAtValue = FieldValue.serverTimestamp()
                    )
                    initBatch.set(cRef, cPayload)
                }
                val t0 = initBatch.commit()
                attachSyncListeners(t0, OperationType.WRITE, "organisations/$orgId/sessionTransitions/${plan.transitionId}")
            }

            // Chunked student + carry-forward override + promotion record batches (<= ~75 ops per batch)
            val studentsCol = orgDoc(orgId).collection("schools").document(schoolId).collection("students")
            val overridesCol = orgDoc(orgId).collection("studentFeeOverrides")
            val promsCol = orgDoc(orgId).collection("promotionRecords")

            for (chunk in plan.chunks) {
                if (chunk.batchIndex < startFromBatchIndex) continue
                val batch = db.batch()
                for (item in chunk.items) {
                    val classDocId = classDocIdByClassName[item.student.className]
                        ?: classDocIdByClassName.entries.firstOrNull { it.key.equals(item.student.className, ignoreCase = true) }?.value
                        ?: ""
                    val stuPayload = buildStudentCreatePayload(
                        schoolDocId = schoolId,
                        classDocId = classDocId,
                        student = item.student,
                        oldStudentDocId = item.oldStudentDocId
                    )
                    batch.set(studentsCol.document(item.newStudentDocId), stuPayload)

                    val ov = item.carriedForwardOverride
                    if (ov != null) {
                        val ovPayload = ov.toFirestoreMap(uid, actorName, nowMs) +
                            mapOf(
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        batch.set(overridesCol.document(ov.id), ovPayload)
                    }

                    batch.set(
                        promsCol.document(item.promotionRecord.id),
                        item.promotionRecord.toFirestoreMap(FieldValue.serverTimestamp())
                    )
                }
                for (nonMoved in chunk.nonMovedPromotionRecords) {
                    batch.set(
                        promsCol.document(nonMoved.id),
                        nonMoved.toFirestoreMap(FieldValue.serverTimestamp())
                    )
                }
                val progressRec = baseTransition.copy(completedBatches = chunk.batchIndex + 1)
                batch.set(transitionRef, progressRec.toFirestoreMap(FieldValue.serverTimestamp()))
                val tChunk = batch.commit()
                attachSyncListeners(
                    tChunk,
                    OperationType.WRITE,
                    "organisations/$orgId/sessionTransitions/${plan.transitionId}/batch_${chunk.batchIndex}"
                )
            }

            // Final batch: update org settings (currentSession + sessionsCsv) and mark transition COMPLETED
            val finalBatch = db.batch()
            val updatedSessionsCsv = SessionTransitionEngine.appendSessionToCsv(currentSettings.sessionsCsv, toSession)
            val updatedSettings = currentSettings.copy(
                currentSession = toSession,
                sessionsCsv = updatedSessionsCsv
            )
            finalBatch.update(
                orgDoc(orgId),
                mapOf(
                    "settings" to updatedSettings.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val completedRecord = baseTransition.copy(
                status = SessionTransitionStatus.COMPLETED,
                completedBatches = plan.chunks.size
            )
            finalBatch.set(transitionRef, completedRecord.toFirestoreMap(FieldValue.serverTimestamp()))
            val tFinal = finalBatch.commit()
            attachSyncListeners(tFinal, OperationType.WRITE, "organisations/$orgId/sessionTransitions/${plan.transitionId}/complete")

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "SESSION_STARTED_AND_PROMOTED",
                targetType = "sessionTransition",
                targetId = plan.transitionId,
                summary = "Started $toSession from $fromSession: ${plan.promotedCount} promoted, ${plan.gracePromotedCount} grace, ${plan.detainedCount} detained, ${plan.passedOutCount} alumni, Rs.${plan.totalDuesCarriedForwardRs} dues C/F",
                schoolId = schoolId
            )
            Result.success(completedRecord)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =========================================================================
    // 3. OWNER-ONLY 7-DAY UNDO OR IN-PROGRESS ROLLBACK
    // =========================================================================
    fun undoOrRollbackTransition(
        orgId: String,
        transition: SessionTransitionRecord,
        isOwnerUndo: Boolean,
        currentSettings: CloudOrgSettings,
        actorName: String
    ): Result<Unit> {
        return try {
            val uid = requireUid()
            val nowMs = System.currentTimeMillis()
            val studentsCol = orgDoc(orgId).collection("schools").document(transition.schoolId).collection("students")
            val overridesCol = orgDoc(orgId).collection("studentFeeOverrides")
            val promsCol = orgDoc(orgId).collection("promotionRecords")

            // Delete only the documents created by this session transition in safe chunks (<= 150 ops/batch)
            val deleteRefs = buildList {
                transition.createdStudentDocIds.forEach { id ->
                    if (id.isNotBlank()) add(studentsCol.document(id))
                }
                transition.createdFeeOverrideDocIds.forEach { id ->
                    if (id.isNotBlank()) add(overridesCol.document(id))
                }
                transition.createdPromotionRecordIds.forEach { id ->
                    if (id.isNotBlank()) add(promsCol.document(id))
                }
                if (transition.createdFeeStructureDocId.isNotBlank()) {
                    add(orgDoc(orgId).collection("feeStructures").document(transition.createdFeeStructureDocId))
                }
                if (transition.createdCalendarDocId.isNotBlank()) {
                    add(orgDoc(orgId).collection("schoolCalendars").document(transition.createdCalendarDocId))
                }
            }

            deleteRefs.chunked(150).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                val task = batch.commit()
                attachSyncListeners(task, OperationType.DELETE, "organisations/$orgId/sessionTransitions/${transition.id}/undo")
            }

            // Restore previous session & update transition status
            val finalBatch = db.batch()
            val restoredSession = transition.previousCurrentSession.ifBlank { transition.fromSession }
            val restoredCsv = transition.previousSessionsCsv.ifBlank { currentSettings.sessionsCsv }
            val restoredSettings = currentSettings.copy(
                currentSession = restoredSession,
                sessionsCsv = restoredCsv
            )
            finalBatch.update(
                orgDoc(orgId),
                mapOf(
                    "settings" to restoredSettings.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val updatedTransition = transition.copy(
                status = if (isOwnerUndo) SessionTransitionStatus.UNDONE else SessionTransitionStatus.ROLLED_BACK,
                undoneByUid = uid,
                undoneByName = actorName.ifBlank { "Owner" },
                undoneAtMs = nowMs
            )
            finalBatch.set(
                orgDoc(orgId).collection("sessionTransitions").document(transition.id),
                updatedTransition.toFirestoreMap(FieldValue.serverTimestamp())
            )
            val tFinal = finalBatch.commit()
            attachSyncListeners(tFinal, OperationType.UPDATE, "organisations/$orgId/sessionTransitions/${transition.id}")

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (isOwnerUndo) "SESSION_START_UNDONE" else "SESSION_START_ROLLED_BACK",
                targetType = "sessionTransition",
                targetId = transition.id,
                summary = "${if (isOwnerUndo) "Undid" else "Rolled back"} session ${transition.toSession} and restored ${restoredSession}",
                schoolId = transition.schoolId
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =========================================================================
    // 4. BULK STUDENT IMPORT (Owner ONLY, Chunk-200 Batches <= 400 ops)
    // =========================================================================
    suspend fun commitBulkStudentImport(
        orgId: String,
        schoolId: String,
        schoolStableId: Long,
        schoolName: String,
        session: String,
        fileName: String,
        previewRows: List<BulkImportPreviewRow>,
        existingStudentsByDocId: Map<String, StudentEntity>,
        classDocIdByClassName: Map<String, String>,
        updateMatchingEnabled: Boolean,
        actorName: String,
        onlyRowNumbers: Set<Int>? = null,
        overwriteExistingNonEmpty: Boolean = false,
        cachedStudentInfoByDocId: Map<String, StudentInfoRecord> = emptyMap(),
        allStudentInfoLoadedForSchool: Boolean = false,
        onProgress: suspend (BulkImportProgressState) -> Unit = {}
    ): Result<BulkImportExecutionReport> {
        return try {
            val uid = requireUid()
            val nowMs = System.currentTimeMillis()
            val studentsCol = orgDoc(orgId).collection("schools").document(schoolId).collection("students")

            // Track next roll numbers per (class, section) for rows with blank rollNo
            val maxRollByClassSec = mutableMapOf<String, Int>()
            existingStudentsByDocId.values
                .filter { it.session.equals(session, ignoreCase = true) }
                .forEach { st ->
                    val key = "${st.className.lowercase(Locale.US)}|${st.section.uppercase(Locale.US)}"
                    maxRollByClassSec[key] = maxOf(maxRollByClassSec[key] ?: 0, st.rollNo)
                }

            val actionable = previewRows.filter {
                (it.action == ImportRowAction.ADD || it.action == ImportRowAction.UPDATE) &&
                    (onlyRowNumbers == null || it.rowNumber in onlyRowNumbers)
            }
            val existingInfoMap: MutableMap<String, StudentInfoRecord> = if (actionable.any { it.values.hasAnyStudentInfoValues() }) {
                if (allStudentInfoLoadedForSchool) {
                    cachedStudentInfoByDocId.filterValues { it.schoolId == schoolId }.toMutableMap()
                } else {
                    val infoRepo = StudentInfoCloudRepository(orgRepo, auth)
                    val loaded = mutableMapOf<String, StudentInfoRecord>()
                    var cursor: DocumentSnapshot? = null
                    var hasMore = true
                    var pageGuard = 0
                    while (hasMore) {
                        val page = infoRepo.fetchStudentInfoPage(
                            orgId = orgId,
                            schoolDocId = schoolId,
                            cursor = cursor
                        ).getOrElse { emptyList<StudentInfoRecord>().let { StudentInfoPage(it, null, false) } }
                        page.records.forEach { rec -> loaded[rec.studentId] = rec }
                        cursor = page.lastSnapshot
                        hasMore = page.hasMore && cursor != null
                        pageGuard++
                        if (pageGuard > 250) break
                    }
                    loaded
                }
            } else {
                mutableMapOf()
            }

            fun pickField(existingVal: String?, incomingVal: String): String {
                val ex = existingVal.orEmpty().trim()
                val inc = incomingVal.trim()
                return if (overwriteExistingNonEmpty) {
                    inc.ifBlank { ex }
                } else {
                    ex.ifBlank { inc }
                }
            }

            // 200 students x up to 2 writes (student + studentInfo) = max 400 WriteBatch ops (< 500 cap)
            val chunks = actionable.chunked(200)
            val totalRowsToCommit = actionable.size
            onProgress(
                BulkImportProgressState(
                    completedRows = 0,
                    totalRows = totalRowsToCommit,
                    currentBatch = if (chunks.isEmpty()) 0 else 1,
                    totalBatches = chunks.size
                )
            )

            val savedRowNumbers = linkedSetOf<Int>()
            val failedRowNumbers = linkedSetOf<Int>()
            var failedChunkCount = 0
            var lastChunkError: Throwable? = null
            val chunkErrorMessages = mutableListOf<String>()

            chunks.forEachIndexed { chunkIdx, chunk ->
                val batch = db.batch()
                val pendingInfoForChunk = mutableListOf<StudentInfoRecord>()
                for (row in chunk) {
                    val v = row.values
                    val classDocId = classDocIdByClassName[v.className]
                        ?: classDocIdByClassName.entries.firstOrNull { it.key.equals(v.className, ignoreCase = true) }?.value
                        ?: ""
                    val secKey = "${v.className.lowercase(Locale.US)}|${v.section.uppercase(Locale.US)}"
                    val parsedRoll = v.rollNo.toIntOrNull()?.takeIf { it in 1..9999 }
                    val resolvedRoll = parsedRoll ?: ((maxRollByClassSec[secKey] ?: 0) + 1)
                    maxRollByClassSec[secKey] = maxOf(maxRollByClassSec[secKey] ?: 0, resolvedRoll)

                    val resolvedAdmNo = v.admNo.trim().ifBlank {
                        BulkStudentImportEngine.buildDeterministicFallbackAdmNo(session, row)
                    }
                    val mobileToStore = row.normalizedMobile.ifBlank { v.mobile.trim() }
                    val secMobileToStore = row.normalizedSecondMobile.ifBlank { v.secondMobile.trim() }

                    val targetStudentDocId: String
                    if (row.action == ImportRowAction.UPDATE && !row.matchedExistingDocId.isNullOrBlank()) {
                        targetStudentDocId = row.matchedExistingDocId
                        val existing = existingStudentsByDocId[targetStudentDocId]
                        val useExistingTransport = !overwriteExistingNonEmpty && existing != null &&
                            (existing.usesTransport || existing.transportMonthlyAmount > 0)
                        val resolvedUsesTransport = if (useExistingTransport) existing!!.usesTransport else v.usesTransport
                        val resolvedTransportAmt = when {
                            useExistingTransport -> existing!!.transportMonthlyAmount
                            !v.usesTransport -> 0
                            !overwriteExistingNonEmpty && (existing?.transportMonthlyAmount ?: 0) > 0 -> existing!!.transportMonthlyAmount
                            else -> v.transportAmount
                        }
                        val resolvedTransportRoute = if (resolvedUsesTransport) {
                            pickField(existing?.transportRouteName, v.transportRoute)
                        } else {
                            ""
                        }
                        val merged = (existing ?: StudentEntity(
                            schoolId = schoolStableId,
                            session = session,
                            admNo = resolvedAdmNo,
                            name = v.name,
                            fatherName = v.fatherName,
                            motherName = v.motherName,
                            dob = v.dob,
                            mobile = mobileToStore,
                            address = v.address,
                            className = v.className,
                            section = v.section,
                            rollNo = resolvedRoll
                        )).copy(
                            name = pickField(existing?.name, v.name),
                            className = pickField(existing?.className, v.className),
                            section = pickField(existing?.section, v.section).ifBlank { "A" },
                            rollNo = if (overwriteExistingNonEmpty) {
                                parsedRoll ?: (existing?.rollNo ?: resolvedRoll)
                            } else {
                                existing?.rollNo?.takeIf { it > 0 } ?: (parsedRoll ?: resolvedRoll)
                            },
                            fatherName = pickField(existing?.fatherName, v.fatherName),
                            motherName = pickField(existing?.motherName, v.motherName),
                            dob = pickField(existing?.dob, v.dob),
                            mobile = pickField(existing?.mobile, mobileToStore),
                            secondMobile = pickField(existing?.secondMobile, secMobileToStore),
                            address = pickField(existing?.address, v.address),
                            admissionDate = pickField(existing?.admissionDate, v.admissionDate),
                            previousSchool = pickField(existing?.previousSchool, v.previousSchool),
                            usesTransport = resolvedUsesTransport,
                            transportMonthlyAmount = resolvedTransportAmt,
                            transportRouteName = resolvedTransportRoute
                        )
                        batch.update(
                            studentsCol.document(targetStudentDocId),
                            buildStudentUpdatePayload(classDocId = classDocId, student = merged)
                        )
                    } else {
                        targetStudentDocId = BulkStudentImportEngine.buildDeterministicStudentDocId(
                            schoolId = schoolId,
                            session = session,
                            resolvedAdmNo = resolvedAdmNo,
                            row = row
                        )
                        val existing = existingStudentsByDocId[targetStudentDocId]
                        if (existing != null) {
                            val merged = existing.copy(
                                name = pickField(existing.name, v.name),
                                className = pickField(existing.className, v.className),
                                section = pickField(existing.section, v.section).ifBlank { "A" },
                                rollNo = if (overwriteExistingNonEmpty) (parsedRoll ?: existing.rollNo) else existing.rollNo.takeIf { it > 0 } ?: resolvedRoll,
                                fatherName = pickField(existing.fatherName, v.fatherName),
                                motherName = pickField(existing.motherName, v.motherName),
                                dob = pickField(existing.dob, v.dob),
                                mobile = pickField(existing.mobile, mobileToStore),
                                secondMobile = pickField(existing.secondMobile, secMobileToStore),
                                address = pickField(existing.address, v.address),
                                admissionDate = pickField(existing.admissionDate, v.admissionDate),
                                previousSchool = pickField(existing.previousSchool, v.previousSchool),
                                usesTransport = if (overwriteExistingNonEmpty) v.usesTransport else (existing.usesTransport || v.usesTransport),
                                transportRouteName = pickField(existing.transportRouteName, if (v.usesTransport) v.transportRoute else ""),
                                transportMonthlyAmount = if (overwriteExistingNonEmpty) {
                                    if (v.usesTransport) v.transportAmount else 0
                                } else {
                                    existing.transportMonthlyAmount.takeIf { it > 0 } ?: if (v.usesTransport) v.transportAmount else 0
                                }
                            )
                            batch.update(
                                studentsCol.document(targetStudentDocId),
                                buildStudentUpdatePayload(classDocId = classDocId, student = merged)
                            )
                        } else {
                            val entity = StudentEntity(
                                schoolId = schoolStableId,
                                session = session,
                                admNo = resolvedAdmNo,
                                name = v.name.trim(),
                                fatherName = v.fatherName.trim(),
                                motherName = v.motherName.trim(),
                                dob = v.dob.trim(),
                                mobile = mobileToStore,
                                secondMobile = secMobileToStore,
                                address = v.address.trim(),
                                className = v.className.trim(),
                                section = v.section.ifBlank { "A" },
                                rollNo = resolvedRoll,
                                admissionDate = v.admissionDate.trim(),
                                previousSchool = v.previousSchool.trim(),
                                usesTransport = v.usesTransport,
                                transportRouteName = if (v.usesTransport) v.transportRoute.trim() else "",
                                transportMonthlyAmount = if (v.usesTransport) v.transportAmount else 0,
                                status = "ACTIVE"
                            )
                            batch.set(
                                studentsCol.document(targetStudentDocId),
                                buildStudentCreatePayload(schoolDocId = schoolId, classDocId = classDocId, student = entity)
                            )
                        }
                    }

                    if (v.hasAnyStudentInfoValues()) {
                        val incomingInfo = v.toStudentInfoRecord(
                            studentId = targetStudentDocId,
                            schoolId = schoolId
                        )
                        val existingInfo = existingInfoMap[targetStudentDocId]
                        val mergedInfo = mergeStudentInfoRecordForImport(
                            existing = existingInfo,
                            incoming = incomingInfo,
                            overwriteExistingNonEmpty = overwriteExistingNonEmpty
                        )
                        StudentInfoCloudRepository.writeUpsertInBatch(
                            batch = batch,
                            db = db,
                            orgId = orgId,
                            record = mergedInfo,
                            uid = uid,
                            nowMs = nowMs,
                            existsInFirestore = existingInfo != null
                        )
                        pendingInfoForChunk += mergedInfo
                    }
                }

                try {
                    batch.commit().await()
                    chunk.forEach { savedRowNumbers += it.rowNumber }
                    pendingInfoForChunk.forEach { savedInfo -> existingInfoMap[savedInfo.studentId] = savedInfo }
                    if (_syncError.value != null) {
                        _syncError.value = null
                        lastRetryAction = null
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    lastChunkError = e
                    failedChunkCount++
                    chunk.forEach { failedRowNumbers += it.rowNumber }
                    val path = "organisations/$orgId/schools/$schoolId/students/bulkImport_batch_$chunkIdx"
                    handleFirestoreError(e, OperationType.WRITE, path)
                    chunkErrorMessages += friendlyFirestoreErrorMessage(e, "Batch ${chunkIdx + 1} failed.")
                }

                onProgress(
                    BulkImportProgressState(
                        completedRows = savedRowNumbers.size + failedRowNumbers.size,
                        totalRows = totalRowsToCommit,
                        currentBatch = chunkIdx + 1,
                        totalBatches = chunks.size
                    )
                )
            }

            val addedSavedCount = actionable.count { it.action == ImportRowAction.ADD && it.rowNumber in savedRowNumbers }
            val updatedSavedCount = actionable.count { it.action == ImportRowAction.UPDATE && it.rowNumber in savedRowNumbers }
            val skippedCount = previewRows.count { it.action == ImportRowAction.SKIP }
            val errorCount = previewRows.count { it.action == ImportRowAction.ERROR }
            val combinedError = chunkErrorMessages.distinct().joinToString("; ").ifBlank { null }

            val report = BulkImportExecutionReport(
                schoolName = schoolName,
                session = session,
                fileName = fileName,
                totalRows = previewRows.size,
                addedCount = addedSavedCount,
                updatedCount = updatedSavedCount,
                skippedCount = skippedCount,
                errorCount = errorCount,
                updateMatchingEnabled = updateMatchingEnabled,
                actorName = actorName.ifBlank { "Owner" },
                importedAtMs = nowMs,
                rows = previewRows,
                savedRowNumbers = savedRowNumbers,
                failedRowNumbers = failedRowNumbers,
                failedChunkCount = failedChunkCount,
                chunkErrorMessage = combinedError
            )

            if (savedRowNumbers.isEmpty() && failedRowNumbers.isNotEmpty()) {
                return Result.failure(
                    BulkImportPartialFailureException(
                        message = combinedError ?: "Bulk student import failed.",
                        report = report,
                        cause = lastChunkError
                    )
                )
            }

            val logId = "imp_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val logRec = BulkImportLogRecord(
                id = logId,
                schoolId = schoolId,
                session = session,
                fileName = fileName,
                totalRows = previewRows.size,
                addedCount = addedSavedCount,
                updatedCount = updatedSavedCount,
                skippedCount = skippedCount,
                errorCount = errorCount,
                updateMatchingEnabled = updateMatchingEnabled,
                actorUid = uid,
                actorName = actorName.ifBlank { "Owner" },
                importedAtMs = nowMs
            )
            val logRef = orgDoc(orgId).collection("bulkImportLogs").document(logId)
            val logPayload = logRec.toFirestoreMap(FieldValue.serverTimestamp())
            attachSyncListeners(logRef.set(logPayload), OperationType.CREATE, "organisations/$orgId/bulkImportLogs/$logId")

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "BULK_STUDENT_IMPORT",
                targetType = "bulkImport",
                targetId = logId,
                summary = "Imported $fileName ($session): $addedSavedCount added, $updatedSavedCount updated, $skippedCount skipped, $errorCount errors${if (failedRowNumbers.isNotEmpty()) ", ${failedRowNumbers.size} failed" else ""}",
                schoolId = schoolId
            )

            Result.success(report)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mergeStudentInfoRecordForImport(
        existing: StudentInfoRecord?,
        incoming: StudentInfoRecord,
        overwriteExistingNonEmpty: Boolean
    ): StudentInfoRecord {
        if (existing == null) return StudentInfoValidator.normalizedCopy(incoming)
        fun pick(oldV: String, newV: String): String {
            val o = oldV.trim()
            val n = newV.trim()
            return if (overwriteExistingNonEmpty) n.ifBlank { o } else o.ifBlank { n }
        }
        return StudentInfoValidator.normalizedCopy(
            existing.copy(
                studentId = incoming.studentId,
                schoolId = incoming.schoolId,
                pen = pick(existing.pen, incoming.pen),
                apaarId = pick(existing.apaarId, incoming.apaarId),
                aadhaarLast4 = StudentInfoValidator.sanitizeAadhaarLast4(pick(existing.aadhaarLast4, incoming.aadhaarLast4)),
                aadhaarOnFile = existing.aadhaarOnFile || incoming.aadhaarOnFile,
                birthRegNo = pick(existing.birthRegNo, incoming.birthRegNo),
                gender = pick(existing.gender, incoming.gender),
                bloodGroup = pick(existing.bloodGroup, incoming.bloodGroup),
                nationality = pick(existing.nationality, incoming.nationality),
                motherTongue = pick(existing.motherTongue, incoming.motherTongue),
                socialCategory = pick(existing.socialCategory, incoming.socialCategory),
                minorityGroup = pick(existing.minorityGroup, incoming.minorityGroup),
                religion = pick(existing.religion, incoming.religion),
                bplCard = if (overwriteExistingNonEmpty) (incoming.bplCard || existing.bplCard) else (existing.bplCard || incoming.bplCard),
                bplNumber = pick(existing.bplNumber, incoming.bplNumber),
                ewsEligible = if (overwriteExistingNonEmpty) (incoming.ewsEligible || existing.ewsEligible) else (existing.ewsEligible || incoming.ewsEligible),
                cwsn = if (overwriteExistingNonEmpty) (incoming.cwsn || existing.cwsn) else (existing.cwsn || incoming.cwsn),
                disabilityType = pick(existing.disabilityType, incoming.disabilityType),
                freeTextbook = existing.freeTextbook || incoming.freeTextbook,
                freeUniform = existing.freeUniform || incoming.freeUniform,
                freeTransportFacility = existing.freeTransportFacility || incoming.freeTransportFacility,
                scholarshipType = pick(existing.scholarshipType, incoming.scholarshipType),
                guardianName = pick(existing.guardianName, incoming.guardianName),
                guardianRelation = pick(existing.guardianRelation, incoming.guardianRelation),
                parentEmail = pick(existing.parentEmail, incoming.parentEmail),
                fatherQualification = pick(existing.fatherQualification, incoming.fatherQualification),
                fatherOccupation = pick(existing.fatherOccupation, incoming.fatherOccupation),
                motherQualification = pick(existing.motherQualification, incoming.motherQualification),
                motherOccupation = pick(existing.motherOccupation, incoming.motherOccupation),
                annualFamilyIncome = if (overwriteExistingNonEmpty) {
                    if (incoming.annualFamilyIncome > 0L) incoming.annualFamilyIncome else existing.annualFamilyIncome
                } else {
                    if (existing.annualFamilyIncome > 0L) existing.annualFamilyIncome else incoming.annualFamilyIncome
                },
                bankAccountHolder = pick(existing.bankAccountHolder, incoming.bankAccountHolder),
                bankName = pick(existing.bankName, incoming.bankName),
                bankAccountNumber = pick(existing.bankAccountNumber, incoming.bankAccountNumber),
                bankIfsc = pick(existing.bankIfsc, incoming.bankIfsc),
                villageOrWard = pick(existing.villageOrWard, incoming.villageOrWard),
                blockOrTaluka = pick(existing.blockOrTaluka, incoming.blockOrTaluka),
                district = pick(existing.district, incoming.district),
                stateName = pick(existing.stateName, incoming.stateName),
                pincode = pick(existing.pincode, incoming.pincode),
                habitation = pick(existing.habitation, incoming.habitation),
                permanentAddress = pick(existing.permanentAddress, incoming.permanentAddress),
                previousClass = pick(existing.previousClass, incoming.previousClass),
                previousResult = pick(existing.previousResult, incoming.previousResult),
                previousPercentage = pick(existing.previousPercentage, incoming.previousPercentage),
                previousAttendanceDays = if (existing.previousAttendanceDays > 0) existing.previousAttendanceDays else incoming.previousAttendanceDays,
                tcNumber = pick(existing.tcNumber, incoming.tcNumber),
                tcDate = pick(existing.tcDate, incoming.tcDate),
                mediumOfInstruction = pick(existing.mediumOfInstruction, incoming.mediumOfInstruction),
                streamName = pick(existing.streamName, incoming.streamName)
            )
        )
    }

    // =========================================================================
    // 5. RECORD BACKUP EXPORT & UPDATE lastBackupEpochMs (Owner ONLY)
    // =========================================================================
    fun recordBackupExport(
        orgId: String,
        scope: BackupExportScope,
        schoolId: String,
        fileName: String,
        includedSalaryCsv: Boolean,
        studentCount: Int,
        receiptCount: Int,
        actorName: String,
        actorRole: String,
        currentSettings: CloudOrgSettings,
        exportedAtMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        return try {
            val uid = requireUid()
            val logId = "bkp_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val logRec = BackupExportLogRecord(
                id = logId,
                scope = scope,
                schoolId = schoolId,
                fileName = fileName,
                includedSalaryCsv = includedSalaryCsv,
                studentCount = studentCount,
                receiptCount = receiptCount,
                actorUid = uid,
                actorName = actorName.ifBlank { "Owner" },
                actorRole = "OWNER",
                exportedAtMs = exportedAtMs
            )

            val batch = db.batch()
            batch.set(
                orgDoc(orgId).collection("backupExportLogs").document(logId),
                logRec.toFirestoreMap(FieldValue.serverTimestamp())
            )
            val updatedSettings = currentSettings.copy(lastBackupEpochMs = exportedAtMs)
            batch.update(
                orgDoc(orgId),
                mapOf(
                    "settings" to updatedSettings.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            attachSyncListeners(batch.commit(), OperationType.WRITE, "organisations/$orgId/backupExportLogs/$logId")

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "BACKUP_ZIP_EXPORTED",
                targetType = "backupExport",
                targetId = logId,
                summary = "Exported ${scope.labelEn} backup ($fileName): $studentCount students, $receiptCount receipts${if (includedSalaryCsv) " (incl. salary)" else ""}",
                schoolId = schoolId.ifBlank { null }
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildStudentCreatePayload(
        schoolDocId: String,
        classDocId: String,
        student: StudentEntity,
        oldStudentDocId: String = ""
    ): Map<String, Any> {
        val normalizedStatus = if (StudentLifecycle.isLeftStatus(student.status)) {
            StudentLifecycle.STATUS_LEFT
        } else {
            StudentLifecycle.STATUS_ACTIVE
        }
        val isLeft = StudentLifecycle.isLeftStatus(normalizedStatus)
        val base = linkedMapOf<String, Any>(
            "schoolId" to schoolDocId,
            "classId" to classDocId.take(128),
            "session" to student.session.trim().take(30),
            "admNo" to student.admNo.trim().ifBlank { "ADM" }.take(60),
            "name" to student.name.trim().take(120),
            "fatherName" to student.fatherName.trim().take(120),
            "motherName" to student.motherName.trim().take(120),
            "dob" to student.dob.trim().take(40),
            "mobile" to student.mobile.trim().take(40),
            "secondMobile" to student.secondMobile.trim().take(40),
            "address" to student.address.trim().take(300),
            "photoBase64" to student.photoBase64.take(215_000),
            "className" to student.className.trim().take(40),
            "section" to student.section.trim().uppercase(Locale.US).ifBlank { "A" }.take(10),
            "rollNo" to student.rollNo.coerceIn(1, 9999).toLong(),
            "admissionDate" to student.admissionDate.trim().take(40),
            "previousSchool" to student.previousSchool.trim().take(160),
            "siblingGroupId" to student.siblingGroupId.trim().take(80),
            "usesTransport" to student.usesTransport,
            "transportRouteId" to (if (student.usesTransport) student.transportRouteId.trim().take(128) else ""),
            "transportRouteName" to (if (student.usesTransport) student.transportRouteName.trim().take(120) else ""),
            "transportStopId" to (if (student.usesTransport) student.transportStopId.trim().take(60) else ""),
            "transportStopName" to (if (student.usesTransport) student.transportStopName.trim().take(80) else ""),
            "transportTripType" to (if (student.usesTransport) student.transportTripType.trim().uppercase().ifBlank { "BOTH_WAYS" }.take(20) else "BOTH_WAYS"),
            "transportMonthlyAmount" to (if (student.usesTransport) student.transportMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
            "transportStartMonth" to (if (student.usesTransport) student.transportStartMonth.trim().uppercase().take(10) else ""),
            "transportEndMonth" to (if (student.usesTransport) student.transportEndMonth.trim().uppercase().take(10) else ""),
            "transportFeeOverridden" to (student.usesTransport && student.transportFeeOverridden),
            "transportOverrideRemark" to (if (student.usesTransport && student.transportFeeOverridden) student.transportOverrideRemark.trim().take(240) else ""),
            "transportPriorMonthlyAmount" to (if (student.usesTransport) student.transportPriorMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
            "transportFeeEffectiveFromMonth" to (if (student.usesTransport) student.transportFeeEffectiveFromMonth.trim().uppercase().take(10) else ""),
            "status" to normalizedStatus,
            "leftDate" to (if (isLeft) student.leftDate.trim().take(40) else ""),
            "leftReason" to (if (isLeft) StudentLifecycle.scrubSensitiveIdNumbers(student.leftReason).take(300) else ""),
            "sample" to student.isSample,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (PromotionContinuityFlags.isV2Enabled() && oldStudentDocId.isNotBlank()) {
            base["studentRootId"] = com.example.domain.PromotionContinuityPlanner.resolveStudentRootId(
                existingOldRootId = null,
                oldChildKey = oldStudentDocId
            )
        }
        return base
    }

    private fun buildStudentUpdatePayload(
        classDocId: String,
        student: StudentEntity
    ): Map<String, Any> {
        val normalizedStatus = if (StudentLifecycle.isLeftStatus(student.status)) {
            StudentLifecycle.STATUS_LEFT
        } else {
            StudentLifecycle.STATUS_ACTIVE
        }
        val isLeft = StudentLifecycle.isLeftStatus(normalizedStatus)
        return mapOf(
            "classId" to classDocId.take(128),
            "session" to student.session.trim().take(30),
            "admNo" to student.admNo.trim().ifBlank { "ADM" }.take(60),
            "name" to student.name.trim().take(120),
            "fatherName" to student.fatherName.trim().take(120),
            "motherName" to student.motherName.trim().take(120),
            "dob" to student.dob.trim().take(40),
            "mobile" to student.mobile.trim().take(40),
            "secondMobile" to student.secondMobile.trim().take(40),
            "address" to student.address.trim().take(300),
            "photoBase64" to student.photoBase64.take(215_000),
            "className" to student.className.trim().take(40),
            "section" to student.section.trim().uppercase(Locale.US).ifBlank { "A" }.take(10),
            "rollNo" to student.rollNo.coerceIn(1, 9999).toLong(),
            "admissionDate" to student.admissionDate.trim().take(40),
            "previousSchool" to student.previousSchool.trim().take(160),
            "siblingGroupId" to student.siblingGroupId.trim().take(80),
            "usesTransport" to student.usesTransport,
            "transportRouteId" to (if (student.usesTransport) student.transportRouteId.trim().take(128) else ""),
            "transportRouteName" to (if (student.usesTransport) student.transportRouteName.trim().take(120) else ""),
            "transportStopId" to (if (student.usesTransport) student.transportStopId.trim().take(60) else ""),
            "transportStopName" to (if (student.usesTransport) student.transportStopName.trim().take(80) else ""),
            "transportTripType" to (if (student.usesTransport) student.transportTripType.trim().uppercase().ifBlank { "BOTH_WAYS" }.take(20) else "BOTH_WAYS"),
            "transportMonthlyAmount" to (if (student.usesTransport) student.transportMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
            "transportStartMonth" to (if (student.usesTransport) student.transportStartMonth.trim().uppercase().take(10) else ""),
            "transportEndMonth" to (if (student.usesTransport) student.transportEndMonth.trim().uppercase().take(10) else ""),
            "transportFeeOverridden" to (student.usesTransport && student.transportFeeOverridden),
            "transportOverrideRemark" to (if (student.usesTransport && student.transportFeeOverridden) student.transportOverrideRemark.trim().take(240) else ""),
            "transportPriorMonthlyAmount" to (if (student.usesTransport) student.transportPriorMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
            "transportFeeEffectiveFromMonth" to (if (student.usesTransport) student.transportFeeEffectiveFromMonth.trim().uppercase().take(10) else ""),
            "status" to normalizedStatus,
            "leftDate" to (if (isLeft) student.leftDate.trim().take(40) else ""),
            "leftReason" to (if (isLeft) StudentLifecycle.scrubSensitiveIdNumbers(student.leftReason).take(300) else ""),
            "sample" to student.isSample,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}
