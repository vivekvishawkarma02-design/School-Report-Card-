package com.example.data.cloud

import com.example.domain.AppModule
import com.example.domain.DayOfWeekCode
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.TeacherAccessScope
import com.example.domain.TeacherAttendanceRecord
import com.example.domain.TeacherProfile
import com.example.domain.TeacherSetupValidator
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

data class CloudTeacherAttendanceSnapshot(
    val ownTeacherScope: TeacherAccessScope? = null,
    val allTeacherScopes: Map<String, TeacherAccessScope> = emptyMap(),
    val ownLinkedTeacherProfile: TeacherProfile? = null,
    val teacherAttendanceRecords: List<TeacherAttendanceRecord> = emptyList(),
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

private data class TeacherAttendanceSlice<T>(
    val value: T,
    val pendingCount: Int = 0,
    val isFromCache: Boolean = false
)

/**
 * Teacher Scope & Attendance Offline-First Repository:
 * - `organisations/{orgId}/teacherScopes/{memberUid}`: Server-trusted mirror of teacher
 *   assignments for linked teacher members, enforced directly in Firestore rules AND UI.
 * - `organisations/{orgId}/teacherAttendance/{attId}`: Optional daily teacher attendance sheet
 *   controlled by `Timetable: view and edit`.
 * - Also observes the signed-in teacher's own `teachers` doc (when `linkedMemberUid == uid`)
 *   so Teachers without `teachers: view` still get their full "My Day" home.
 */
class TeacherAttendanceAndScopeRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    @Volatile
    private var lastRetryAction: (() -> Unit)? = null

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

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
            _syncError.value = formatTaggedSyncError(e, "Failed to sync teacher attendance changes.", opType, path)
            if (retryAction != null) {
                lastRetryAction = retryAction
            }
        }
    }

    fun clearSyncError() {
        _syncError.value = null
        lastRetryAction = null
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
    // 1. REAL-TIME OBSERVERS (Strictly scoped to member permissions)
    // =========================================================================
    fun observeTeacherAttendanceData(
        orgId: String,
        member: MemberAccessProfile,
        currentUid: String,
        includeTeacherAttendance: Boolean = true,
        currentMonthYearMonth: String = CollectionQueryLimits.currentYearMonth()
    ): Flow<CloudTeacherAttendanceSnapshot> {
        if (!OrgAccessEvaluator.isActive(member) || currentUid.isBlank()) {
            return flowOf(CloudTeacherAttendanceSnapshot())
        }
        val orgRef = db.collection("organisations").document(orgId)

        val ownScopeFlow: Flow<TeacherAttendanceSlice<TeacherAccessScope?>> = orgRef
            .collection("teacherScopes")
            .document(currentUid)
            .snapshots(MetadataChanges.INCLUDE)
            .map { doc ->
                val scope = if (doc.exists()) TeacherAccessScope.fromMap(doc.id, doc.data) else null
                TeacherAttendanceSlice(
                    value = scope,
                    pendingCount = if (doc.metadata.hasPendingWrites()) 1 else 0,
                    isFromCache = doc.metadata.isFromCache()
                )
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, "organisations/$orgId/teacherScopes/$currentUid")
                emit(TeacherAttendanceSlice(null, 0, false))
            }

        val canListAllScopes = OrgAccessEvaluator.isOwner(member) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.TEACHERS) ||
            (member.role != com.example.domain.OrgRole.TEACHER &&
                (OrgAccessEvaluator.canViewModule(member, AppModule.MARKS) ||
                    OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS)))

        val allScopesFlow: Flow<TeacherAttendanceSlice<Map<String, TeacherAccessScope>>> = if (canListAllScopes) {
            SharedCollectionListeners
                .observeOrgCollection(db, orgId, "teacherScopes")
                .map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val mapped = snap.documents
                        .mapNotNull { TeacherAccessScope.fromMap(it.id, it.data) }
                        .associateBy { it.uid }
                    TeacherAttendanceSlice(
                        value = mapped,
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }
                .catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/teacherScopes")
                    emit(TeacherAttendanceSlice(emptyMap(), 0, false))
                }
        } else {
            flowOf(TeacherAttendanceSlice(emptyMap(), 0, false))
        }

        val canReadAllTeachers = OrgAccessEvaluator.canViewModule(member, AppModule.TEACHERS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.EXAMS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.RESULT_ANALYSIS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CLASS_DIARY) ||
            OrgAccessEvaluator.canEditModule(member, AppModule.TIMETABLE) ||
            com.example.domain.SalaryAccessEvaluator.canViewSalary(member)

        val canReadOwnTeacher = canReadAllTeachers ||
            OrgAccessEvaluator.canViewModule(member, AppModule.TIMETABLE) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.MARKS)

        val ownTeacherFlow: Flow<TeacherAttendanceSlice<TeacherProfile?>> = if (canReadAllTeachers) {
            SharedCollectionListeners.observeOrgCollection(db, orgId, "teachers")
                .map { snap ->
                    val doc = snap.documents.firstOrNull {
                        it.getString("linkedMemberUid").orEmpty().trim() == currentUid
                    }
                    TeacherAttendanceSlice(
                        value = doc?.let { parseTeacherDoc(it) },
                        pendingCount = if (doc?.metadata?.hasPendingWrites() == true) 1 else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }
                .catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/teachers")
                    emit(TeacherAttendanceSlice(null, 0, false))
                }
        } else if (canReadOwnTeacher) {
            SharedCollectionListeners.observeQuery(
                orgId = orgId,
                collectionPath = "organisations/$orgId/teachers",
                queryKey = "linkedMemberUid=$currentUid"
            ) {
                orgRef.collection("teachers").whereEqualTo("linkedMemberUid", currentUid)
            }.map { snap ->
                val doc = snap.documents.firstOrNull()
                TeacherAttendanceSlice(
                    value = doc?.let { parseTeacherDoc(it) },
                    pendingCount = if (snap.metadata.hasPendingWrites()) 1 else 0,
                    isFromCache = snap.metadata.isFromCache()
                )
            }.catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/teachers")
                emit(TeacherAttendanceSlice(null, 0, false))
            }
        } else {
            flowOf(TeacherAttendanceSlice(null, 0, false))
        }

        val canReadAttendance = OrgAccessEvaluator.canViewModule(member, AppModule.TIMETABLE)
        val monthRange = CollectionQueryLimits.monthDateRangeFor(currentMonthYearMonth)
        val attendanceFlow: Flow<TeacherAttendanceSlice<List<TeacherAttendanceRecord>>> =
            if (canReadAttendance && includeTeacherAttendance) {
                SharedCollectionListeners.observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/teacherAttendance",
                    queryKey = "month=${monthRange.yearMonth}",
                    includeMetadataChanges = true
                ) {
                    orgRef.collection("teacherAttendance")
                        .whereGreaterThanOrEqualTo("date", monthRange.startDateIso)
                        .whereLessThanOrEqualTo("date", monthRange.endDateIso)
                }.map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val items = snap.documents.mapNotNull { doc ->
                        TeacherAttendanceRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                    }
                    TeacherAttendanceSlice(
                        value = items,
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }.catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/teacherAttendance")
                    emit(TeacherAttendanceSlice(emptyList(), 0, false))
                }
            } else {
                flowOf(TeacherAttendanceSlice(emptyList(), 0, false))
            }

        return combine(ownScopeFlow, allScopesFlow, ownTeacherFlow, attendanceFlow) { own, all, tchr, att ->
            CloudTeacherAttendanceSnapshot(
                ownTeacherScope = own.value,
                allTeacherScopes = all.value,
                ownLinkedTeacherProfile = tchr.value,
                teacherAttendanceRecords = att.value,
                pendingWriteCount = own.pendingCount + all.pendingCount + att.pendingCount,
                isFromCache = own.isFromCache && att.isFromCache
            )
        }
    }

    suspend fun fetchTeacherAttendanceForMonth(
        orgId: String,
        member: MemberAccessProfile,
        yearMonth: String
    ): Result<List<TeacherAttendanceRecord>> {
        val canRead = OrgAccessEvaluator.canViewModule(member, AppModule.TIMETABLE) ||
            com.example.domain.SalaryAccessEvaluator.canViewSalary(member)
        if (!canRead || !CollectionQueryLimits.isValidYearMonth(yearMonth)) {
            return Result.success(emptyList())
        }
        val range = CollectionQueryLimits.monthDateRangeFor(yearMonth)
        val path = "organisations/$orgId/teacherAttendance"
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection("teacherAttendance")
                .whereGreaterThanOrEqualTo("date", range.startDateIso)
                .whereLessThanOrEqualTo("date", range.endDateIso)
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size())
            val items = snap.documents.mapNotNull { doc ->
                TeacherAttendanceRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 2. SYNC TEACHER ACCESS SCOPES (Admin / Teachers-Editor ONLY, Offline-First)
    // =========================================================================
    fun syncTeacherScopes(
        orgId: String,
        scopesByUid: Map<String, TeacherAccessScope>,
        removedUids: Set<String> = emptySet()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "organisations/$orgId/teacherScopes"
        return try {
            val col = db.collection("organisations").document(orgId).collection("teacherScopes")
            val writes = scopesByUid.entries.toList()
            val deletes = removedUids.toList()

            writes.chunked(350).forEach { chunk ->
                val batch = db.batch()
                for ((memberUid, scope) in chunk) {
                    if (memberUid.isBlank()) continue
                    batch.set(
                        col.document(memberUid),
                        scope.toFirestoreMap(
                            actorUid = uid,
                            updatedAtValue = FieldValue.serverTimestamp()
                        )
                    )
                }
                val task = batch.commit()
                attachSyncListeners(task, OperationType.WRITE, path)
            }

            deletes.chunked(350).forEach { chunk ->
                val batch = db.batch()
                for (memberUid in chunk) {
                    if (memberUid.isBlank()) continue
                    batch.delete(col.document(memberUid))
                }
                val task = batch.commit()
                attachSyncListeners(task, OperationType.DELETE, path)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 3. TEACHER ATTENDANCE CRUD (Timetable: Edit, Offline-First)
    // =========================================================================
    fun saveTeacherAttendance(
        orgId: String,
        record: TeacherAttendanceRecord,
        existsInCloud: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val editorName = orgRepo.currentEditorName().take(120)
        val docId = record.id.takeIf { it.isNotBlank() }
            ?: TeacherAttendanceRecord.makeDocId(record.date, record.schoolId, record.teacherId)
        val path = "organisations/$orgId/teacherAttendance/$docId"
        val nowMs = System.currentTimeMillis()
        return try {
            val ref = db.collection("organisations").document(orgId)
                .collection("teacherAttendance").document(docId)

            val runWrite = {
                if (existsInCloud) {
                    val updateMap = mapOf(
                        "teacherName" to record.teacherName.trim().take(120),
                        "status" to record.status.wireValue,
                        "note" to record.note.trim().take(240),
                        "linkedLeaveId" to record.linkedLeaveId.trim().take(120),
                        "updatedByUid" to uid,
                        "updatedByName" to editorName,
                        "clientEditedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    ref.update(updateMap)
                } else {
                    val createMap = record.toFirestoreMap(
                        actorUid = uid,
                        actorName = editorName,
                        editedAtMs = nowMs,
                        createdAtValue = FieldValue.serverTimestamp(),
                        updatedAtValue = FieldValue.serverTimestamp()
                    )
                    ref.set(createMap)
                }
            }
            val task = runWrite()
            attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "TEACHER_ATTENDANCE_SAVED",
                targetType = "teacherAttendance",
                targetId = docId,
                summary = "${record.teacherName} marked ${record.status.label} on ${record.date}",
                schoolId = record.schoolId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun parseTeacherDoc(doc: DocumentSnapshot): TeacherProfile {
        val rawSubjects = (doc.get("subjects") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val rawSchools = (doc.get("schoolIds") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val rawOff = (doc.get("weeklyOffDays") as? List<*>)
            ?.mapNotNull { DayOfWeekCode.fromRaw(it as? String) }
            ?: emptyList()
        return TeacherProfile(
            id = doc.id,
            name = doc.getString("name").orEmpty(),
            mobile = doc.getString("mobile").orEmpty(),
            email = doc.getString("email").orEmpty(),
            photoBase64 = doc.getString("photoBase64").orEmpty(),
            subjects = rawSubjects,
            schoolIds = rawSchools,
            maxPeriodsPerDay = ((doc.get("maxPeriodsPerDay") as? Number)?.toInt() ?: TeacherSetupValidator.DEFAULT_MAX_PERIODS_PER_DAY)
                .coerceIn(1, 20),
            maxConsecutivePeriods = ((doc.get("maxConsecutivePeriods") as? Number)?.toInt() ?: TeacherSetupValidator.DEFAULT_MAX_CONSECUTIVE_PERIODS)
                .coerceIn(1, 20),
            weeklyOffDays = rawOff.sortedBy { it.sortOrder },
            active = doc.getBoolean("active") ?: true,
            linkedMemberUid = doc.getString("linkedMemberUid").orEmpty()
        )
    }
}
