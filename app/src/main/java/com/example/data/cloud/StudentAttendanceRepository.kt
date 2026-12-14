package com.example.data.cloud

import com.example.domain.AppModule
import com.example.domain.AttendanceConflictNotice
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.SchoolCalendarConfig
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.StudentAttendanceChangeItem
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceSheet
import com.example.domain.TeacherAccessScope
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class CloudStudentAttendanceSnapshot(
    val schoolCalendars: List<SchoolCalendarConfig> = emptyList(),
    val studentAttendanceSheets: List<StudentAttendanceSheet> = emptyList(),
    val attendanceEditLogs: List<StudentAttendanceEditLog> = emptyList(),
    val hasMoreEditLogs: Boolean = false,
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

private data class StudentAttendanceSlice<T>(
    val value: T,
    val pendingCount: Int = 0,
    val isFromCache: Boolean = false
)

private data class LocalAttendanceEditTracker(
    val docId: String,
    val sectionLabel: String,
    val date: String,
    val localEditedAtMs: Long
)

/**
 * Offline-First Student Attendance Repository:
 * - `organisations/{orgId}/schoolCalendars/{calId}`: per-school + session working days,
 *   holidays, declared off days, half working days, working day exceptions, and Term-I/Term-II dates.
 * - `organisations/{orgId}/studentAttendance/{sattId}`: deterministic one-doc-per-section-per-date
 *   holding all students' statuses (`P`, `A`, `L`, `Lt`, `H`) and reasons. Syncs offline with
 *   latest-edit-wins conflict notices.
 * - `organisations/{orgId}/studentAttendanceEditLogs/{logId}`: append-only edit history
 *   recording who, when, and exact student status diffs for post-day / subsequent edits.
 */
class StudentAttendanceRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val _conflictNotices = MutableStateFlow<List<AttendanceConflictNotice>>(emptyList())
    val conflictNotices: StateFlow<List<AttendanceConflictNotice>> = _conflictNotices.asStateFlow()

    private val recentLocalEdits = ConcurrentHashMap<String, LocalAttendanceEditTracker>()
    private val editLogLiveTailByOrg = ConcurrentHashMap<String, DocumentSnapshot>()
    private val editLogPagedCursorByOrg = ConcurrentHashMap<String, DocumentSnapshot>()

    @Volatile
    private var lastRetryAction: (() -> Unit)? = null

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
            _syncError.value = formatTaggedSyncError(e, "Failed to sync student attendance changes.", opType, path)
            if (retryAction != null) lastRetryAction = retryAction
        }
    }

    fun clearSyncError() {
        _syncError.value = null
        lastRetryAction = null
    }

    fun dismissConflictNotice(noticeId: String) {
        _conflictNotices.value = _conflictNotices.value.filterNot { it.id == noticeId }
    }

    fun clearConflictNotices() {
        _conflictNotices.value = emptyList()
    }

    fun retrySync(): Boolean {
        val retry = lastRetryAction ?: return false
        _syncError.value = null
        lastRetryAction = null
        return try {
            retry()
            true
        } catch (e: Exception) {
            _syncError.value = friendlyFirestoreErrorMessage(e, "Retry failed.")
            false
        }
    }

    // =========================================================================
    // 1. REAL-TIME OBSERVERS (Strictly scoped to member permissions + CT scope)
    // =========================================================================
    fun observeStudentAttendanceData(
        orgId: String,
        member: MemberAccessProfile,
        teacherScope: TeacherAccessScope?,
        currentUid: String,
        includeEditLogs: Boolean = true,
        currentMonthYearMonth: String = CollectionQueryLimits.currentYearMonth()
    ): Flow<CloudStudentAttendanceSnapshot> {
        if (!OrgAccessEvaluator.isActive(member) || currentUid.isBlank()) {
            return flowOf(CloudStudentAttendanceSnapshot())
        }
        val canAccessAttendance = StudentAttendanceAccessEvaluator.canAccessStudentAttendanceModule(member, teacherScope)
        val canReadForReportsOrCo = OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CO_SCHOLASTIC)

        if (!canAccessAttendance && !canReadForReportsOrCo) {
            return flowOf(CloudStudentAttendanceSnapshot())
        }

        val orgRef = db.collection("organisations").document(orgId)

        val calendarsFlow: Flow<StudentAttendanceSlice<List<SchoolCalendarConfig>>> = SharedCollectionListeners
            .observeOrgCollection(db, orgId, "schoolCalendars")
            .map { snap ->
                val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                val items = snap.documents.mapNotNull { doc ->
                    SchoolCalendarConfig.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                }.filter { cal -> OrgAccessEvaluator.canAccessSchool(member, cal.schoolId) }
                StudentAttendanceSlice(
                    value = items,
                    pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                    isFromCache = snap.metadata.isFromCache()
                )
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/schoolCalendars")
                emit(StudentAttendanceSlice(emptyList(), 0, false))
            }

        val hasBroadRead = OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE) || canReadForReportsOrCo
        val ownSections: List<Triple<String, String, String>> = teacherScope?.classTeacherSections
            ?.mapNotNull { key ->
                val parts = key.split("|")
                if (parts.size == 3) Triple(parts[0], parts[1], parts[2]) else null
            }
            ?.filter { (sch, _, _) -> OrgAccessEvaluator.canAccessSchool(member, sch) }
            .orEmpty()

        val monthRange = CollectionQueryLimits.monthDateRangeFor(currentMonthYearMonth)
        val sheetsFlow: Flow<StudentAttendanceSlice<List<StudentAttendanceSheet>>> = if (hasBroadRead) {
            SharedCollectionListeners.observeQuery(
                orgId = orgId,
                collectionPath = "organisations/$orgId/studentAttendance",
                queryKey = "month=${monthRange.yearMonth}",
                includeMetadataChanges = true
            ) {
                orgRef.collection("studentAttendance")
                    .whereGreaterThanOrEqualTo("date", monthRange.startDateIso)
                    .whereLessThanOrEqualTo("date", monthRange.endDateIso)
            }.map { snap ->
                val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                val items = snap.documents.mapNotNull { doc ->
                    StudentAttendanceSheet.fromMap(
                        docId = doc.id,
                        data = doc.data,
                        hasPendingWrites = doc.metadata.hasPendingWrites(),
                        isFromCache = doc.metadata.isFromCache()
                    )
                }.filter { sheet -> OrgAccessEvaluator.canAccessSchool(member, sheet.schoolId) }

                processSheetConflicts(items, snap.metadata.hasPendingWrites(), currentUid)
                StudentAttendanceSlice(
                    value = items,
                    pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                    isFromCache = snap.metadata.isFromCache()
                )
            }.catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/studentAttendance")
                emit(StudentAttendanceSlice(emptyList(), 0, false))
            }
        } else if (ownSections.isNotEmpty()) {
            val sectionFlows = ownSections.map { (schId, clsName, sec) ->
                SharedCollectionListeners.observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/studentAttendance",
                    queryKey = "section=$schId|$clsName|$sec",
                    includeMetadataChanges = true
                ) {
                    orgRef.collection("studentAttendance")
                        .whereEqualTo("schoolId", schId)
                        .whereEqualTo("className", clsName)
                        .whereEqualTo("section", sec)
                }.map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val items = snap.documents.mapNotNull { doc ->
                        StudentAttendanceSheet.fromMap(
                            docId = doc.id,
                            data = doc.data,
                            hasPendingWrites = doc.metadata.hasPendingWrites(),
                            isFromCache = doc.metadata.isFromCache()
                        )
                    }
                    processSheetConflicts(items, snap.metadata.hasPendingWrites(), currentUid)
                    StudentAttendanceSlice(
                        value = items,
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }.catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/studentAttendance")
                    emit(StudentAttendanceSlice(emptyList(), 0, false))
                }
            }
            combine(sectionFlows) { slices ->
                StudentAttendanceSlice(
                    value = slices.flatMap { it.value }.distinctBy { it.id },
                    pendingCount = slices.sumOf { it.pendingCount },
                    isFromCache = slices.all { it.isFromCache }
                )
            }
        } else {
            flowOf(StudentAttendanceSlice(emptyList(), 0, false))
        }

        val editLogLimit = CollectionQueryLimits.STUDENT_ATTENDANCE_EDIT_LOG_PAGE_SIZE
        val isBroadEditLogRead = OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE)
        val logsFlow: Flow<StudentAttendanceSlice<List<StudentAttendanceEditLog>>> =
            if (!canAccessAttendance || !includeEditLogs) {
                flowOf(StudentAttendanceSlice(emptyList(), 0, false))
            } else if (isBroadEditLogRead) {
                SharedCollectionListeners.observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/studentAttendanceEditLogs",
                    queryKey = "latest_$editLogLimit",
                    includeMetadataChanges = true
                ) {
                    orgRef.collection("studentAttendanceEditLogs")
                        .orderBy("clientEditedAtMs", Query.Direction.DESCENDING)
                        .limit(editLogLimit.toLong())
                }.map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val lastDoc = snap.documents.lastOrNull()
                    if (lastDoc != null) {
                        editLogLiveTailByOrg[orgId] = lastDoc
                    } else {
                        editLogLiveTailByOrg.remove(orgId)
                    }
                    val items = snap.documents.mapNotNull { doc ->
                        StudentAttendanceEditLog.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                    }.filter { log -> OrgAccessEvaluator.canAccessSchool(member, log.schoolId) }
                        .sortedByDescending { it.clientEditedAtMs }
                    StudentAttendanceSlice(
                        value = items,
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }.catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/studentAttendanceEditLogs")
                    emit(StudentAttendanceSlice(emptyList(), 0, false))
                }
            } else if (ownSections.isNotEmpty()) {
                val logFlows = ownSections.map { (schId, clsName, sec) ->
                    SharedCollectionListeners.observeQuery(
                        orgId = orgId,
                        collectionPath = "organisations/$orgId/studentAttendanceEditLogs",
                        queryKey = "section=$schId|$clsName|$sec",
                        includeMetadataChanges = true
                    ) {
                        orgRef.collection("studentAttendanceEditLogs")
                            .whereEqualTo("schoolId", schId)
                            .whereEqualTo("className", clsName)
                            .whereEqualTo("section", sec)
                    }.map { snap ->
                        val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                        val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                        val items = snap.documents.mapNotNull { doc ->
                            StudentAttendanceEditLog.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                        }
                        StudentAttendanceSlice(
                            value = items,
                            pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                            isFromCache = snap.metadata.isFromCache()
                        )
                    }.catch { e ->
                        if (e is CancellationException) throw e
                        handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/studentAttendanceEditLogs")
                        emit(StudentAttendanceSlice(emptyList(), 0, false))
                    }
                }
                combine(logFlows) { slices ->
                    StudentAttendanceSlice(
                        value = slices.flatMap { it.value }.distinctBy { it.id }.sortedByDescending { it.clientEditedAtMs },
                        pendingCount = slices.sumOf { it.pendingCount },
                        isFromCache = slices.all { it.isFromCache }
                    )
                }
            } else {
                flowOf(StudentAttendanceSlice(emptyList(), 0, false))
            }

        return combine(calendarsFlow, sheetsFlow, logsFlow) { cals, sheets, logs ->
            CloudStudentAttendanceSnapshot(
                schoolCalendars = cals.value,
                studentAttendanceSheets = sheets.value,
                attendanceEditLogs = logs.value,
                hasMoreEditLogs = includeEditLogs && isBroadEditLogRead && logs.value.size >= editLogLimit,
                pendingWriteCount = cals.pendingCount + sheets.pendingCount + logs.pendingCount,
                isFromCache = cals.isFromCache && sheets.isFromCache
            )
        }
    }

    suspend fun fetchStudentAttendanceForMonth(
        orgId: String,
        member: MemberAccessProfile,
        yearMonth: String
    ): Result<List<StudentAttendanceSheet>> {
        val hasBroadRead = OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CO_SCHOLASTIC)
        if (!hasBroadRead || !CollectionQueryLimits.isValidYearMonth(yearMonth)) {
            return Result.success(emptyList())
        }
        val range = CollectionQueryLimits.monthDateRangeFor(yearMonth)
        val path = "organisations/$orgId/studentAttendance"
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection("studentAttendance")
                .whereGreaterThanOrEqualTo("date", range.startDateIso)
                .whereLessThanOrEqualTo("date", range.endDateIso)
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size())
            val items = snap.documents.mapNotNull { doc ->
                StudentAttendanceSheet.fromMap(
                    docId = doc.id,
                    data = doc.data,
                    hasPendingWrites = doc.metadata.hasPendingWrites(),
                    isFromCache = doc.metadata.isFromCache()
                )
            }.filter { sheet -> OrgAccessEvaluator.canAccessSchool(member, sheet.schoolId) }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAllStudentAttendanceForSession(
        orgId: String,
        member: MemberAccessProfile,
        session: String
    ): Result<List<StudentAttendanceSheet>> {
        val hasBroadRead = OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CO_SCHOLASTIC)
        val cleanSession = session.trim()
        if (!hasBroadRead || cleanSession.isBlank()) {
            return Result.success(emptyList())
        }
        val path = "organisations/$orgId/studentAttendance"
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection("studentAttendance")
                .whereEqualTo("session", cleanSession)
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size())
            val items = snap.documents.mapNotNull { doc ->
                StudentAttendanceSheet.fromMap(
                    docId = doc.id,
                    data = doc.data,
                    hasPendingWrites = doc.metadata.hasPendingWrites(),
                    isFromCache = doc.metadata.isFromCache()
                )
            }.filter { sheet -> OrgAccessEvaluator.canAccessSchool(member, sheet.schoolId) }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun fetchNextAttendanceEditLogsPage(
        orgId: String,
        member: MemberAccessProfile,
        limit: Int = CollectionQueryLimits.STUDENT_ATTENDANCE_EDIT_LOG_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<StudentAttendanceEditLog>> {
        if (!OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE)) {
            return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        }
        val cursor = editLogPagedCursorByOrg[orgId] ?: editLogLiveTailByOrg[orgId]
            ?: return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        val path = "organisations/$orgId/studentAttendanceEditLogs"
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection("studentAttendanceEditLogs")
                .orderBy("clientEditedAtMs", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(limit.toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size())
            val docs = snap.documents
            docs.lastOrNull()?.let { editLogPagedCursorByOrg[orgId] = it }
            val items = docs.mapNotNull { doc ->
                StudentAttendanceEditLog.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
            }.filter { log -> OrgAccessEvaluator.canAccessSchool(member, log.schoolId) }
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

    fun resetEditLogPagination(orgId: String? = null) {
        if (orgId.isNullOrBlank()) {
            editLogLiveTailByOrg.clear()
            editLogPagedCursorByOrg.clear()
        } else {
            editLogLiveTailByOrg.remove(orgId)
            editLogPagedCursorByOrg.remove(orgId)
        }
    }

    private fun processSheetConflicts(
        items: List<StudentAttendanceSheet>,
        hasPendingWrites: Boolean,
        currentUid: String
    ) {
        if (hasPendingWrites) return
        for (sheet in items) {
            val tracked = recentLocalEdits[sheet.id] ?: continue
            if (sheet.updatedByUid.isNotBlank() &&
                sheet.updatedByUid != currentUid &&
                sheet.clientEditedAtMs != tracked.localEditedAtMs
            ) {
                recentLocalEdits.remove(sheet.id)
                val noticeId = "att_conf_${sheet.id}_${sheet.clientEditedAtMs}"
                if (_conflictNotices.value.none { it.id == noticeId }) {
                    _conflictNotices.value = (_conflictNotices.value + AttendanceConflictNotice(
                        id = noticeId,
                        sectionLabel = tracked.sectionLabel,
                        date = tracked.date,
                        winningEditorName = sheet.updatedByName.ifBlank { "Another user" },
                        detectedAtMs = System.currentTimeMillis()
                    )).takeLast(10)
                }
            } else if (sheet.updatedByUid == currentUid && sheet.clientEditedAtMs >= tracked.localEditedAtMs) {
                recentLocalEdits.remove(sheet.id)
            }
        }
    }

    // =========================================================================
    // 2. SAVE SCHOOL CALENDAR (OFFLINE-FIRST)
    // =========================================================================
    fun saveSchoolCalendar(
        orgId: String,
        calendar: SchoolCalendarConfig,
        existsInCloud: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docId = calendar.id.takeIf { it.isNotBlank() }
            ?: SchoolCalendarConfig.makeDocId(calendar.schoolId, calendar.session)
        val path = "organisations/$orgId/schoolCalendars/$docId"
        return try {
            val ref = db.collection("organisations").document(orgId)
                .collection("schoolCalendars").document(docId)

            val runWrite = {
                if (existsInCloud) {
                    ref.update(
                        mapOf(
                            "workingDays" to calendar.workingDays.sortedBy { it.sortOrder }.map { it.wireValue },
                            "holidays" to calendar.holidays.take(120).map { it.toMap() },
                            "halfWorkingDays" to calendar.halfWorkingDays.take(60).map { it.toMap() },
                            "workingDayExceptions" to calendar.workingDayExceptions.take(60).map { it.toMap() },
                            "term1StartDate" to calendar.term1StartDate.trim().take(16),
                            "term1EndDate" to calendar.term1EndDate.trim().take(16),
                            "term2StartDate" to calendar.term2StartDate.trim().take(16),
                            "term2EndDate" to calendar.term2EndDate.trim().take(16),
                            "updatedByUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    ref.set(
                        calendar.toFirestoreMap(
                            actorUid = uid,
                            createdAtValue = FieldValue.serverTimestamp(),
                            updatedAtValue = FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            val task = runWrite()
            attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "SCHOOL_CALENDAR_SAVED",
                targetType = "schoolCalendar",
                targetId = docId,
                summary = "Updated calendar for session ${calendar.session} (${calendar.holidays.size} holiday(s), Term-I ${calendar.term1StartDate}..${calendar.term1EndDate})",
                schoolId = calendar.schoolId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 3. SAVE DAILY STUDENT ATTENDANCE SHEET + OPTIONAL EDIT LOG (OFFLINE-FIRST)
    // =========================================================================
    fun saveStudentAttendanceSheet(
        orgId: String,
        sheet: StudentAttendanceSheet,
        existsInCloud: Boolean,
        writeEditLog: Boolean,
        changes: List<StudentAttendanceChangeItem>,
        clientEditedAtMs: Long = System.currentTimeMillis()
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val editorName = orgRepo.currentEditorName().take(120)
        val docId = sheet.id.takeIf { it.isNotBlank() }
            ?: StudentAttendanceSheet.makeDocId(sheet.schoolId, sheet.session, sheet.className, sheet.section, sheet.date)
        val path = "organisations/$orgId/studentAttendance/$docId"
        val normalized = sheet.copy(id = docId).withRecomputedCounts()

        return try {
            val orgRef = db.collection("organisations").document(orgId)
            val sheetRef = orgRef.collection("studentAttendance").document(docId)
            val logId = "sattlog_${clientEditedAtMs}_${UUID.randomUUID().toString().take(6)}"
            val logRef = orgRef.collection("studentAttendanceEditLogs").document(logId)

            recentLocalEdits[docId] = LocalAttendanceEditTracker(
                docId = docId,
                sectionLabel = "Class ${normalized.className}-${normalized.section}",
                date = normalized.date,
                localEditedAtMs = clientEditedAtMs
            )

            val runWrite = {
                val batch = db.batch()
                if (existsInCloud) {
                    batch.update(
                        sheetRef,
                        mapOf(
                            "entries" to normalized.entries.mapValues { (_, v) -> v.toMap() },
                            "presentCount" to normalized.presentCount.toLong(),
                            "absentCount" to normalized.absentCount.toLong(),
                            "leaveCount" to normalized.leaveCount.toLong(),
                            "lateCount" to normalized.lateCount.toLong(),
                            "halfDayCount" to normalized.halfDayCount.toLong(),
                            "totalStudents" to normalized.totalStudents.toLong(),
                            "updatedByUid" to uid,
                            "updatedByName" to editorName,
                            "clientEditedAtMs" to clientEditedAtMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        sheetRef,
                        normalized.toFirestoreMap(
                            actorUid = uid,
                            actorName = editorName,
                            editedAtMs = clientEditedAtMs,
                            createdAtValue = FieldValue.serverTimestamp(),
                            updatedAtValue = FieldValue.serverTimestamp()
                        )
                    )
                }

                if (writeEditLog && changes.isNotEmpty()) {
                    val editLog = StudentAttendanceEditLog(
                        id = logId,
                        attendanceDocId = docId,
                        schoolId = normalized.schoolId,
                        session = normalized.session,
                        className = normalized.className,
                        section = normalized.section,
                        date = normalized.date,
                        editorUid = uid,
                        editorName = editorName,
                        summary = StudentAttendanceEngine.formatEditChangesSummary(changes),
                        changes = changes,
                        clientEditedAtMs = clientEditedAtMs
                    )
                    batch.set(logRef, editLog.toFirestoreMap(FieldValue.serverTimestamp()))
                }
                batch.commit()
            }

            val task = runWrite()
            attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (existsInCloud) "STUDENT_ATTENDANCE_UPDATED" else "STUDENT_ATTENDANCE_TAKEN",
                targetType = "studentAttendance",
                targetId = docId,
                summary = "Class ${normalized.className}-${normalized.section} (${normalized.date}): P=${normalized.presentCount + normalized.lateCount}, A=${normalized.absentCount}, L=${normalized.leaveCount}, H=${normalized.halfDayCount}",
                schoolId = normalized.schoolId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
