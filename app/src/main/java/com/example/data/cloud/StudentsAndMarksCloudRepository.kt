package com.example.data.cloud

import com.example.data.CoScholasticEntity
import com.example.data.MarkEntity
import com.example.data.StudentEntity
import com.example.data.TermInfoEntity
import com.example.data.cloud.OrgAcademicRepository.StudentTransportPatch
import com.example.domain.AppModule
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.StudentLifecycle
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal class StudentsAndMarksCloudRepository(
    private val sync: AcademicSyncContext
) {
    private val markLogsLiveTailBySchool = ConcurrentHashMap<String, DocumentSnapshot>()
    private val markLogsPagedCursorBySchool = ConcurrentHashMap<String, DocumentSnapshot>()

    private fun schoolCursorKey(orgId: String, schoolDocId: String): String = "$orgId|$schoolDocId"

    fun observeSchoolAcademicData(
        orgId: String,
        schoolDocId: String,
        member: MemberAccessProfile,
        isClassTeacher: Boolean = false,
        includeCoScholasticAndTermInfo: Boolean = true,
        includeMarkEditLogs: Boolean = true,
        activeSession: String = ""
    ): Flow<CloudSchoolAcademicSnapshot> {
        if (!OrgAccessEvaluator.canAccessSchool(member, schoolDocId)) {
            return flowOf(CloudSchoolAcademicSnapshot())
        }
        val schoolRef = sync.db.collection("organisations").document(orgId)
            .collection("schools").document(schoolDocId)
        val stableSchoolId = StableDocId.toLong(schoolDocId)

        val canReadStudents = OrgAccessEvaluator.canViewModule(member, AppModule.STUDENTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.STUDENT_REGISTER) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.FEES) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CERTIFICATES) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.ENQUIRY) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.EXAMS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.TRANSPORT) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.MARKS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CO_SCHOLASTIC) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.SESSION_PROMOTION) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.RESULT_ANALYSIS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CLASS_DIARY) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.STUDENT_REMARKS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.GATE) ||
            isClassTeacher

        val canReadMarks = OrgAccessEvaluator.canViewModule(member, AppModule.MARKS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.SESSION_PROMOTION) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.RESULT_ANALYSIS)

        val canReadMarkLogs = OrgAccessEvaluator.isOwner(member) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.MARKS)

        val canReadCo = OrgAccessEvaluator.canViewModule(member, AppModule.CO_SCHOLASTIC) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS)

        val cleanSession = activeSession.trim()
        val sessionQueryKey = CollectionQueryLimits.resolveStudentSessionQueryKey(
            boundedV2Enabled = FirestoreScaleFlags.isBoundedV2Enabled(),
            activeSession = cleanSession
        )
        val studentsFlow: Flow<AcademicCollectionSlice<CloudStudentRecord>> = if (canReadStudents) {
            val baseStudentsFlow = if (sessionQueryKey != "ALL") {
                SharedCollectionListeners.observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/schools/$schoolDocId/students",
                    queryKey = sessionQueryKey,
                    includeMetadataChanges = true
                ) {
                    schoolRef.collection("students").whereEqualTo("session", cleanSession)
                }
            } else {
                SharedCollectionListeners.observeSchoolCollection(sync.db, orgId, schoolDocId, "students")
            }
            baseStudentsFlow.map { snap ->
                val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                AcademicCollectionSlice(
                    items = snap.documents.map { parseStudent(it, schoolDocId, stableSchoolId) },
                    pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                    isFromCache = snap.metadata.isFromCache()
                )
            }
        } else {
            flowOf(AcademicCollectionSlice(emptyList(), 0, false))
        }

        // Note: `marks` documents in Firestore v7 do not store a `session` field (`firestore.rules`
        // A7 strictly locks exact keys); scoping marks requires a separate schema/rules migration.
        val marksFlow: Flow<AcademicCollectionSlice<CloudMarkRecord>> = if (canReadMarks) {
            SharedCollectionListeners.observeSchoolCollection(sync.db, orgId, schoolDocId, "marks").map { snap ->
                val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                AcademicCollectionSlice(
                    items = snap.documents.map { parseMark(it, schoolDocId) },
                    pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                    isFromCache = snap.metadata.isFromCache()
                )
            }
        } else {
            flowOf(AcademicCollectionSlice(emptyList(), 0, false))
        }

        val coFlow: Flow<AcademicCollectionSlice<CloudCoScholasticRecord>> =
            if (canReadCo && includeCoScholasticAndTermInfo) {
                SharedCollectionListeners.observeSchoolCollection(sync.db, orgId, schoolDocId, "coScholastic").map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    AcademicCollectionSlice(
                        items = snap.documents.map { parseCoScholastic(it, schoolDocId) },
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }
            } else {
                flowOf(AcademicCollectionSlice(emptyList(), 0, false))
            }

        val canReadTermInfo = canReadCo ||
            OrgAccessEvaluator.canViewModule(member, AppModule.ATTENDANCE) ||
            isClassTeacher

        val termFlow: Flow<AcademicCollectionSlice<CloudTermInfoRecord>> =
            if (canReadTermInfo && includeCoScholasticAndTermInfo) {
                SharedCollectionListeners.observeSchoolCollection(sync.db, orgId, schoolDocId, "termInfo").map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    AcademicCollectionSlice(
                        items = snap.documents.map { parseTermInfo(it, schoolDocId) },
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }
            } else {
                flowOf(AcademicCollectionSlice(emptyList(), 0, false))
            }

        val markLogLimit = CollectionQueryLimits.MARK_EDIT_LOG_PAGE_SIZE
        val cursorKey = schoolCursorKey(orgId, schoolDocId)
        val markLogsFlow: Flow<AcademicCollectionSlice<CloudMarkEditLog>> =
            if (canReadMarkLogs && includeMarkEditLogs) {
                SharedCollectionListeners.observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/schools/$schoolDocId/markEditLogs",
                    queryKey = "latest_$markLogLimit",
                    includeMetadataChanges = true
                ) {
                    schoolRef.collection("markEditLogs")
                        .orderBy("clientEditedAtMs", Query.Direction.DESCENDING)
                        .limit(markLogLimit.toLong())
                }.map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val lastDoc = snap.documents.lastOrNull()
                    if (lastDoc != null) {
                        markLogsLiveTailBySchool[cursorKey] = lastDoc
                    } else {
                        markLogsLiveTailBySchool.remove(cursorKey)
                    }
                    val logs = snap.documents
                        .map { parseMarkEditLog(it, schoolDocId) }
                        .sortedByDescending { it.clientEditedAtMs.takeIf { ms -> ms > 0L } ?: (it.createdAt?.toDate()?.time ?: 0L) }
                    AcademicCollectionSlice(
                        items = logs,
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }
            } else {
                flowOf(AcademicCollectionSlice(emptyList(), 0, false))
            }

        return combine(studentsFlow, marksFlow, coFlow, termFlow, markLogsFlow) { st, mk, co, ti, logs ->
            val totalPending = st.pendingCount + mk.pendingCount + co.pendingCount + ti.pendingCount + logs.pendingCount
            val fromCache = st.isFromCache && mk.isFromCache
            if (totalPending == 0 && !fromCache) {
                sync.markSyncedNow()
            }
            CloudSchoolAcademicSnapshot(
                students = st.items,
                marks = mk.items,
                coScholastic = co.items,
                termInfos = ti.items,
                markEditLogs = logs.items,
                hasMoreMarkEditLogs = includeMarkEditLogs && logs.items.size >= markLogLimit,
                hasPendingWrites = totalPending > 0,
                pendingWriteCount = totalPending,
                isFromCache = fromCache
            )
        }
    }

    suspend fun fetchStudentsForSession(
        orgId: String,
        schoolDocId: String,
        session: String
    ): Result<List<CloudStudentRecord>> {
        val cleanSession = session.trim()
        if (orgId.isBlank() || schoolDocId.isBlank() || cleanSession.isEmpty()) {
            return Result.success(emptyList())
        }
        val path = "organisations/$orgId/schools/$schoolDocId/students"
        return try {
            val stableSchoolId = StableDocId.toLong(schoolDocId)
            val snap = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students")
                .whereEqualTo("session", cleanSession)
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size(), "session_$cleanSession")
            Result.success(snap.documents.map { parseStudent(it, schoolDocId, stableSchoolId) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchNextMarkEditLogsPage(
        orgId: String,
        schoolDocId: String,
        limit: Int = CollectionQueryLimits.MARK_EDIT_LOG_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<CloudMarkEditLog>> {
        val key = schoolCursorKey(orgId, schoolDocId)
        val cursor = markLogsPagedCursorBySchool[key] ?: markLogsLiveTailBySchool[key]
            ?: return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        val path = "organisations/$orgId/schools/$schoolDocId/markEditLogs"
        return try {
            val snap = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("markEditLogs")
                .orderBy("clientEditedAtMs", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(limit.toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size())
            val docs = snap.documents
            docs.lastOrNull()?.let { markLogsPagedCursorBySchool[key] = it }
            Result.success(
                CollectionQueryLimits.CursorPageResult(
                    items = docs.map { parseMarkEditLog(it, schoolDocId) },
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

    fun resetMarkEditLogsPagination(orgId: String? = null, schoolDocId: String? = null) {
        if (orgId.isNullOrBlank()) {
            markLogsLiveTailBySchool.clear()
            markLogsPagedCursorBySchool.clear()
        } else if (schoolDocId.isNullOrBlank()) {
            val prefix = "$orgId|"
            markLogsLiveTailBySchool.keys.removeIf { it.startsWith(prefix) }
            markLogsPagedCursorBySchool.keys.removeIf { it.startsWith(prefix) }
        } else {
            val key = schoolCursorKey(orgId, schoolDocId)
            markLogsLiveTailBySchool.remove(key)
            markLogsPagedCursorBySchool.remove(key)
        }
    }

    // =========================================================================
    // STUDENTS, MARKS (+ EDIT LOG), CO-SCHOLASTIC & TERM INFO (Offline-First!)
    // =========================================================================
    fun saveStudent(
        orgId: String,
        schoolDocId: String,
        existingDocId: String?,
        student: StudentEntity,
        classDocId: String
    ): Result<String> {
        val cleanName = student.name.trim()
        val cleanAdmNo = student.admNo.trim()
        if (cleanName.isEmpty() || cleanAdmNo.isEmpty()) {
            return Result.failure(IllegalArgumentException("Student name and Admission No. are required."))
        }
        val docId = existingDocId?.takeIf { it.isNotBlank() }
            ?: "stu_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "organisations/$orgId/schools/$schoolDocId/students/$docId"
        return try {
            sync.requireUid()
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students").document(docId)
            val normalizedStatus = StudentLifecycle.normalizeStatus(student.status)
            val preserveLeftFields = !StudentLifecycle.isActiveStatus(normalizedStatus)
            val keepTransportWindow = student.usesTransport ||
                (StudentLifecycle.isLeftStatus(normalizedStatus) && student.transportEndMonth.isNotBlank())
            val extendedFields = mapOf(
                "secondMobile" to student.secondMobile.trim().take(40),
                "admissionDate" to student.admissionDate.trim().take(40),
                "previousSchool" to student.previousSchool.trim().take(160),
                "siblingGroupId" to student.siblingGroupId.trim().take(80),
                "usesTransport" to student.usesTransport,
                "transportRouteId" to (if (student.usesTransport) student.transportRouteId.trim().take(128) else ""),
                "transportRouteName" to (if (student.usesTransport) student.transportRouteName.trim().take(120) else ""),
                "transportStopId" to (if (student.usesTransport) student.transportStopId.trim().take(60) else ""),
                "transportStopName" to (if (student.usesTransport) student.transportStopName.trim().take(80) else ""),
                "transportTripType" to (if (student.usesTransport) student.transportTripType.trim().uppercase().ifBlank { "BOTH_WAYS" }.take(20) else "BOTH_WAYS"),
                "transportMonthlyAmount" to (if (keepTransportWindow) student.transportMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
                "transportStartMonth" to (if (keepTransportWindow) student.transportStartMonth.trim().uppercase().take(10) else ""),
                "transportEndMonth" to (if (keepTransportWindow) student.transportEndMonth.trim().uppercase().take(10) else ""),
                "transportFeeOverridden" to (student.usesTransport && student.transportFeeOverridden),
                "transportOverrideRemark" to (if (student.usesTransport && student.transportFeeOverridden) student.transportOverrideRemark.trim().take(240) else ""),
                "transportPriorMonthlyAmount" to (if (keepTransportWindow) student.transportPriorMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
                "transportFeeEffectiveFromMonth" to (if (keepTransportWindow) student.transportFeeEffectiveFromMonth.trim().uppercase().take(10) else ""),
                "status" to normalizedStatus,
                "leftDate" to (if (preserveLeftFields) student.leftDate.trim().take(40) else ""),
                "leftReason" to (if (preserveLeftFields) StudentLifecycle.scrubSensitiveIdNumbers(student.leftReason).take(300) else ""),
                "leftTcNumber" to (if (preserveLeftFields) student.leftTcNumber.trim().take(60) else ""),
                "leftTcIssuedAtMs" to (if (preserveLeftFields) student.leftTcIssuedAtMs.coerceAtLeast(0L) else 0L),
                "leftBy" to (if (preserveLeftFields) student.leftBy.trim().take(128) else ""),
                "leavingInProgress" to (preserveLeftFields && student.leavingInProgress),
                "transportHistorySnapshot" to student.transportHistorySnapshot.trim().take(600),
                "leavingHistoryJson" to student.leavingHistoryJson.trim().take(1800)
            )
            if (existingDocId.isNullOrBlank()) {
                val payload = mapOf(
                    "schoolId" to schoolDocId,
                    "classId" to classDocId.take(128),
                    "session" to student.session.trim().take(30),
                    "admNo" to cleanAdmNo.take(60),
                    "name" to cleanName.take(120),
                    "fatherName" to student.fatherName.trim().take(120),
                    "motherName" to student.motherName.trim().take(120),
                    "dob" to student.dob.trim().take(40),
                    "mobile" to student.mobile.trim().take(40),
                    "address" to student.address.trim().take(300),
                    "photoBase64" to student.photoBase64.take(215_000),
                    "className" to student.className.trim().take(40),
                    "section" to student.section.trim().uppercase().ifBlank { "A" }.take(10),
                    "rollNo" to student.rollNo.coerceIn(1, 9999).toLong(),
                    "sample" to student.isSample,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ) + extendedFields
                val task = ref.set(payload)
                sync.attachSyncListeners(task, OperationType.CREATE, path) { ref.set(payload) }
            } else {
                val payload = mapOf(
                    "classId" to classDocId.take(128),
                    "session" to student.session.trim().take(30),
                    "admNo" to cleanAdmNo.take(60),
                    "name" to cleanName.take(120),
                    "fatherName" to student.fatherName.trim().take(120),
                    "motherName" to student.motherName.trim().take(120),
                    "dob" to student.dob.trim().take(40),
                    "mobile" to student.mobile.trim().take(40),
                    "address" to student.address.trim().take(300),
                    "photoBase64" to student.photoBase64.take(215_000),
                    "className" to student.className.trim().take(40),
                    "section" to student.section.trim().uppercase().ifBlank { "A" }.take(10),
                    "rollNo" to student.rollNo.coerceIn(1, 9999).toLong(),
                    "sample" to student.isSample,
                    "updatedAt" to FieldValue.serverTimestamp()
                ) + extendedFields
                val task = ref.update(payload)
                sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (existingDocId.isNullOrBlank()) "STUDENT_ADDED" else "STUDENT_UPDATED",
                targetType = "student",
                targetId = docId,
                summary = "${if (existingDocId.isNullOrBlank()) "Added" else "Updated"} student '$cleanName' (${student.className}-${student.section}, Roll ${student.rollNo})",
                schoolId = schoolDocId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun markStudentLeftFromCertificate(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        leftDateIso: String,
        leftReason: String
    ): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId/students/$studentDocId"
        return try {
            sync.requireUid()
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students").document(studentDocId)
            val updates = mapOf<String, Any>(
                "status" to StudentLifecycle.STATUS_LEFT,
                "leftDate" to leftDateIso.trim().take(40),
                "leftReason" to StudentLifecycle.scrubSensitiveIdNumbers(leftReason).take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val task = ref.update(updates)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(updates) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "STUDENT_MARKED_LEFT_TC",
                targetType = "student",
                targetId = studentDocId,
                summary = "Marked student '$studentName' as Left on $leftDateIso via Transfer Certificate",
                schoolId = schoolDocId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun buildStudentTransportUpdateMap(patch: StudentTransportPatch): Map<String, Any> {
        val active = patch.usesTransport
        val overridden = active && patch.transportFeeOverridden
        val cleanTrip = when (patch.transportTripType.trim().uppercase()) {
            "PICKUP_ONLY", "DROP_ONLY", "BOTH_WAYS" -> patch.transportTripType.trim().uppercase()
            else -> "BOTH_WAYS"
        }
        return mapOf(
            "usesTransport" to active,
            "transportRouteId" to (if (active) patch.transportRouteId.trim().take(128) else ""),
            "transportRouteName" to (if (active) patch.transportRouteName.trim().take(120) else ""),
            "transportStopId" to (if (active) patch.transportStopId.trim().take(60) else ""),
            "transportStopName" to (if (active) patch.transportStopName.trim().take(80) else ""),
            "transportTripType" to (if (active) cleanTrip else "BOTH_WAYS"),
            "transportMonthlyAmount" to (if (active) patch.transportMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
            "transportStartMonth" to (if (active) patch.transportStartMonth.trim().uppercase().take(10) else ""),
            "transportEndMonth" to (if (active) patch.transportEndMonth.trim().uppercase().take(10) else ""),
            "transportFeeOverridden" to overridden,
            "transportOverrideRemark" to (if (overridden) patch.transportOverrideRemark.trim().take(240) else ""),
            "transportPriorMonthlyAmount" to (if (active) patch.transportPriorMonthlyAmount.coerceIn(0, 500_000).toLong() else 0L),
            "transportFeeEffectiveFromMonth" to (if (active) patch.transportFeeEffectiveFromMonth.trim().uppercase().take(10) else ""),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun updateStudentTransportAssignment(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        usesTransport: Boolean,
        transportRouteId: String,
        transportRouteName: String,
        transportStopName: String,
        transportMonthlyAmount: Int,
        transportStopId: String = "",
        transportTripType: String = "BOTH_WAYS",
        transportStartMonth: String = "",
        transportEndMonth: String = "",
        transportFeeOverridden: Boolean = false,
        transportOverrideRemark: String = "",
        transportPriorMonthlyAmount: Int = 0,
        transportFeeEffectiveFromMonth: String = "",
        customAuditAction: String? = null,
        customAuditSummary: String? = null
    ): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId/students/$studentDocId"
        return try {
            sync.requireUid()
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students").document(studentDocId)
            val updates = buildStudentTransportUpdateMap(
                StudentTransportPatch(
                    studentDocId = studentDocId,
                    studentName = studentName,
                    usesTransport = usesTransport,
                    transportRouteId = transportRouteId,
                    transportRouteName = transportRouteName,
                    transportStopId = transportStopId,
                    transportStopName = transportStopName,
                    transportTripType = transportTripType,
                    transportMonthlyAmount = transportMonthlyAmount,
                    transportStartMonth = transportStartMonth,
                    transportEndMonth = transportEndMonth,
                    transportFeeOverridden = transportFeeOverridden,
                    transportOverrideRemark = transportOverrideRemark,
                    transportPriorMonthlyAmount = transportPriorMonthlyAmount,
                    transportFeeEffectiveFromMonth = transportFeeEffectiveFromMonth
                )
            )
            val task = ref.update(updates)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(updates) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = customAuditAction ?: if (usesTransport) "STUDENT_TRANSPORT_ASSIGNED" else "STUDENT_TRANSPORT_REMOVED",
                targetType = "student",
                targetId = studentDocId,
                summary = customAuditSummary ?: if (usesTransport) {
                    "Assigned '$studentName' to transport '$transportRouteName' (₹$transportMonthlyAmount/mo, $transportTripType)"
                } else {
                    "Removed '$studentName' from school transport"
                },
                schoolId = schoolDocId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun batchUpdateStudentTransportFields(
        orgId: String,
        schoolDocId: String,
        patches: List<StudentTransportPatch>,
        auditAction: String,
        auditSummary: String
    ): Result<Int> {
        if (patches.isEmpty()) return Result.success(0)
        val path = "organisations/$orgId/schools/$schoolDocId/students"
        return try {
            sync.requireUid()
            val studentsCol = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students")
            val chunks = patches.chunked(400)
            for (chunk in chunks) {
                val batch = sync.db.batch()
                for (patch in chunk) {
                    batch.update(studentsCol.document(patch.studentDocId), buildStudentTransportUpdateMap(patch))
                }
                val task = batch.commit()
                sync.attachSyncListeners(task, OperationType.UPDATE, path)
            }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = auditAction,
                targetType = "transportBatch",
                targetId = schoolDocId,
                summary = auditSummary,
                schoolId = schoolDocId
            )
            Result.success(patches.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun deleteStudent(orgId: String, schoolDocId: String, studentDocId: String, studentName: String): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId/students/$studentDocId"
        return try {
            sync.requireUid()
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students").document(studentDocId)
            val task = ref.delete()
            sync.attachSyncListeners(task, OperationType.DELETE, path) { ref.delete() }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "STUDENT_DELETED",
                targetType = "student",
                targetId = studentDocId,
                summary = "Deleted student '$studentName'",
                schoolId = schoolDocId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun archiveOrRestoreStudent(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        archive: Boolean,
        reason: String = "",
        archivedDateIso: String = ""
    ): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId/students/$studentDocId"
        return try {
            sync.requireUid()
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students").document(studentDocId)
            val updates = if (archive) {
                mapOf<String, Any>(
                    "status" to StudentLifecycle.STATUS_ARCHIVED,
                    "leftDate" to archivedDateIso.trim().take(40),
                    "leftReason" to StudentLifecycle.scrubSensitiveIdNumbers(reason).ifBlank { "Archived safely" }.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf<String, Any>(
                    "status" to StudentLifecycle.STATUS_ACTIVE,
                    "leftDate" to "",
                    "leftReason" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            val task = ref.update(updates)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(updates) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (archive) "STUDENT_ARCHIVED" else "STUDENT_RESTORED",
                targetType = "student",
                targetId = studentDocId,
                summary = if (archive) {
                    "Archived student '$studentName' (history & receipts preserved)"
                } else {
                    "Restored archived student '$studentName' to Active"
                },
                schoolId = schoolDocId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Offline-first mark write:
     * Enqueues the mark update + append-only `markEditLogs` entry atomically in a single
     * Firestore WriteBatch against the local cache (zero waiting for server response).
     */
    fun saveMark(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        className: String,
        subjectName: String,
        componentKey: String,
        oldValue: String,
        normalizedValue: String,
        existingMarkExists: Boolean,
        clientEditedAtMs: Long = System.currentTimeMillis()
    ): Result<String> {
        val uid = sync.currentUidOrNull() ?: return Result.failure(IllegalStateException("Not signed in"))
        val editorName = sync.orgRepo.currentEditorName().take(120)
        val markDocId = OrgAcademicRepository.makeMarkDocId(studentDocId, subjectName, componentKey)
        val path = "organisations/$orgId/schools/$schoolDocId/marks/$markDocId"
        return try {
            val schoolRef = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
            val markRef = schoolRef.collection("marks").document(markDocId)
            val logId = "mlog_${clientEditedAtMs}_${UUID.randomUUID().toString().take(6)}"
            val logRef = schoolRef.collection("markEditLogs").document(logId)

            val runWrite = {
                val batch = sync.db.batch()
                var changed = false
                if (normalizedValue.isBlank()) {
                    if (existingMarkExists) {
                        batch.delete(markRef)
                        changed = true
                    }
                } else if (existingMarkExists) {
                    batch.update(
                        markRef,
                        mapOf(
                            "className" to className.take(40),
                            "rawValue" to normalizedValue.take(16),
                            "updatedByUid" to uid,
                            "updatedByName" to editorName,
                            "clientEditedAtMs" to clientEditedAtMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    changed = true
                } else {
                    batch.set(
                        markRef,
                        mapOf(
                            "studentId" to studentDocId,
                            "schoolId" to schoolDocId,
                            "className" to className.take(40),
                            "subjectName" to subjectName.take(80),
                            "componentKey" to componentKey,
                            "rawValue" to normalizedValue.take(16),
                            "updatedByUid" to uid,
                            "updatedByName" to editorName,
                            "clientEditedAtMs" to clientEditedAtMs,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    changed = true
                }

                if (changed && oldValue.trim() != normalizedValue.trim()) {
                    batch.set(
                        logRef,
                        mapOf(
                            "markDocId" to markDocId,
                            "studentId" to studentDocId,
                            "studentName" to studentName.take(120),
                            "schoolId" to schoolDocId,
                            "className" to className.take(40),
                            "subjectName" to subjectName.take(80),
                            "componentKey" to componentKey,
                            "oldValue" to oldValue.trim().take(16),
                            "newValue" to normalizedValue.trim().take(16),
                            "editorUid" to uid,
                            "editorName" to editorName,
                            "clientEditedAtMs" to clientEditedAtMs,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (changed) {
                    batch.commit()
                } else null
            }

            runWrite()?.let { task ->
                sync.attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }
            }
            if (oldValue.trim() != normalizedValue.trim()) {
                sync.orgRepo.logAuditNonBlocking(
                    orgId = orgId,
                    action = "MARK_UPDATED",
                    targetType = "mark",
                    targetId = markDocId,
                    summary = "$studentName ($className) $subjectName [$componentKey]: '${oldValue.ifBlank { "blank" }}' -> '${normalizedValue.ifBlank { "cleared" }}'",
                    schoolId = schoolDocId
                )
            }
            Result.success(markDocId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun saveMarksBatch(
        orgId: String,
        schoolDocId: String,
        entries: List<MarkEntity>,
        studentInfoByLongId: Map<Long, Triple<String, String, String>>,
        existingMarksByDocId: Map<String, String>,
        onBatchItemEnqueued: (markDocId: String, studentDocId: String, studentName: String, className: String, subjectName: String, componentKey: String, newValue: String, editedAtMs: Long) -> Unit = { _, _, _, _, _, _, _, _ -> }
    ): Result<Int> {
        val uid = sync.currentUidOrNull() ?: return Result.failure(IllegalStateException("Not signed in"))
        val editorName = sync.orgRepo.currentEditorName().take(120)
        val path = "organisations/$orgId/schools/$schoolDocId/marks"
        val nowMs = System.currentTimeMillis()
        return try {
            val schoolRef = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
            val marksCol = schoolRef.collection("marks")
            val logsCol = schoolRef.collection("markEditLogs")
            var written = 0
            entries.chunked(150).forEach { chunk ->
                val batch = sync.db.batch()
                var chunkOps = 0
                chunk.forEachIndexed { idx, m ->
                    val (stuDocId, clsName, stuName) = studentInfoByLongId[m.studentId] ?: return@forEachIndexed
                    val markDocId = OrgAcademicRepository.makeMarkDocId(stuDocId, m.subjectName, m.componentKey)
                    val ref = marksCol.document(markDocId)
                    val exists = markDocId in existingMarksByDocId
                    val oldVal = existingMarksByDocId[markDocId].orEmpty()
                    val itemTs = nowMs + idx
                    var didWrite = false

                    if (m.rawValue.isBlank()) {
                        if (exists) {
                            batch.delete(ref)
                            didWrite = true
                        }
                    } else if (exists) {
                        batch.update(
                            ref,
                            mapOf(
                                "className" to clsName.take(40),
                                "rawValue" to m.rawValue.take(16),
                                "updatedByUid" to uid,
                                "updatedByName" to editorName,
                                "clientEditedAtMs" to itemTs,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        didWrite = true
                        written++
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "studentId" to stuDocId,
                                "schoolId" to schoolDocId,
                                "className" to clsName.take(40),
                                "subjectName" to m.subjectName.take(80),
                                "componentKey" to m.componentKey,
                                "rawValue" to m.rawValue.take(16),
                                "updatedByUid" to uid,
                                "updatedByName" to editorName,
                                "clientEditedAtMs" to itemTs,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        didWrite = true
                        written++
                    }

                    if (didWrite) {
                        chunkOps++
                        onBatchItemEnqueued(markDocId, stuDocId, stuName, clsName, m.subjectName, m.componentKey, m.rawValue, itemTs)
                        if (oldVal.trim() != m.rawValue.trim()) {
                            val logId = "mlog_${itemTs}_${UUID.randomUUID().toString().take(6)}"
                            batch.set(
                                logsCol.document(logId),
                                mapOf(
                                    "markDocId" to markDocId,
                                    "studentId" to stuDocId,
                                    "studentName" to stuName.take(120),
                                    "schoolId" to schoolDocId,
                                    "className" to clsName.take(40),
                                    "subjectName" to m.subjectName.take(80),
                                    "componentKey" to m.componentKey,
                                    "oldValue" to oldVal.trim().take(16),
                                    "newValue" to m.rawValue.trim().take(16),
                                    "editorUid" to uid,
                                    "editorName" to editorName,
                                    "clientEditedAtMs" to itemTs,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                            chunkOps++
                        }
                    }
                }
                if (chunkOps > 0) {
                    val task = batch.commit()
                    sync.attachSyncListeners(task, OperationType.WRITE, path)
                }
            }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "MARKS_BATCH_IMPORTED",
                targetType = "mark",
                targetId = schoolDocId,
                summary = "Saved $written mark(s) in batch CSV import",
                schoolId = schoolDocId
            )
            Result.success(written)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun saveCoScholastic(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        termNo: Int,
        areaCode: String,
        grade: String,
        exists: Boolean
    ): Result<Unit> {
        val uid = sync.currentUidOrNull() ?: return Result.failure(IllegalStateException("Not signed in"))
        val coDocId = OrgAcademicRepository.makeCoDocId(studentDocId, termNo, areaCode)
        val path = "organisations/$orgId/schools/$schoolDocId/coScholastic/$coDocId"
        return try {
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("coScholastic").document(coDocId)
            if (exists) {
                val payload = mapOf(
                    "grade" to grade.take(10),
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val task = ref.update(payload)
                sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            } else {
                val payload = mapOf(
                    "studentId" to studentDocId,
                    "schoolId" to schoolDocId,
                    "termNo" to termNo.coerceIn(1, 2).toLong(),
                    "areaCode" to areaCode.take(40),
                    "grade" to grade.take(10),
                    "updatedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val task = ref.set(payload)
                sync.attachSyncListeners(task, OperationType.CREATE, path) { ref.set(payload) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun saveTermInfo(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        info: TermInfoEntity,
        exists: Boolean,
        attendanceManualOverride: Boolean? = null
    ): Result<Unit> {
        val uid = sync.currentUidOrNull() ?: return Result.failure(IllegalStateException("Not signed in"))
        val tiDocId = OrgAcademicRepository.makeTermInfoDocId(studentDocId, info.termNo)
        val path = "organisations/$orgId/schools/$schoolDocId/termInfo/$tiDocId"
        return try {
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("termInfo").document(tiDocId)
            if (exists) {
                val payload = buildMap<String, Any> {
                    put("daysPresent", info.daysPresent.coerceIn(0, 366).toLong())
                    put("workingDays", info.workingDays.coerceIn(0, 366).toLong())
                    put("remarks", info.remarks.take(400))
                    put("promotedTo", info.promotedTo.take(60))
                    put("reportDate", info.reportDate.take(40))
                    if (attendanceManualOverride != null) {
                        put("attendanceManualOverride", attendanceManualOverride)
                    }
                    put("updatedByUid", uid)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                val task = ref.update(payload)
                sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            } else {
                val payload = buildMap<String, Any> {
                    put("studentId", studentDocId)
                    put("schoolId", schoolDocId)
                    put("termNo", info.termNo.coerceIn(1, 2).toLong())
                    put("daysPresent", info.daysPresent.coerceIn(0, 366).toLong())
                    put("workingDays", info.workingDays.coerceIn(0, 366).toLong())
                    put("remarks", info.remarks.take(400))
                    put("promotedTo", info.promotedTo.take(60))
                    put("reportDate", info.reportDate.take(40))
                    if (attendanceManualOverride != null) {
                        put("attendanceManualOverride", attendanceManualOverride)
                    }
                    put("updatedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                val task = ref.set(payload)
                sync.attachSyncListeners(task, OperationType.CREATE, path) { ref.set(payload) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun recalculateTermAttendanceBatch(
        orgId: String,
        schoolDocId: String,
        updates: List<TermAttendanceRecalcItem>
    ): Result<Int> {
        val uid = sync.currentUidOrNull() ?: return Result.failure(IllegalStateException("Not signed in"))
        if (updates.isEmpty()) return Result.success(0)
        val path = "organisations/$orgId/schools/$schoolDocId/termInfo"
        return try {
            val col = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("termInfo")
            var written = 0
            updates.chunked(200).forEach { chunk ->
                val batch = sync.db.batch()
                chunk.forEach { item ->
                    val tiDocId = OrgAcademicRepository.makeTermInfoDocId(item.studentDocId, item.termNo)
                    val ref = col.document(tiDocId)
                    if (item.existsInCloud) {
                        batch.update(
                            ref,
                            mapOf(
                                "daysPresent" to item.daysPresent.coerceIn(0, 366).toLong(),
                                "workingDays" to item.workingDays.coerceIn(0, 366).toLong(),
                                "attendanceManualOverride" to false,
                                "updatedByUid" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "studentId" to item.studentDocId,
                                "schoolId" to schoolDocId,
                                "termNo" to item.termNo.coerceIn(1, 2).toLong(),
                                "daysPresent" to item.daysPresent.coerceIn(0, 366).toLong(),
                                "workingDays" to item.workingDays.coerceIn(0, 366).toLong(),
                                "remarks" to item.existingRemarks.take(400),
                                "promotedTo" to item.existingPromotedTo.take(60),
                                "reportDate" to item.existingReportDate.take(40),
                                "attendanceManualOverride" to false,
                                "updatedByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    written++
                }
                val task = batch.commit()
                sync.attachSyncListeners(task, OperationType.WRITE, path)
            }
            Result.success(written)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // SNAPSHOT PARSERS (Safe numeric coercion & ESTIMATE timestamps)
    // =========================================================================
    internal fun parseStudent(doc: DocumentSnapshot, schoolDocId: String, stableSchoolId: Long): CloudStudentRecord {
        val classDocId = doc.getString("classId").orEmpty()
        val stableStudentId = StableDocId.toLong(doc.id)
        val stableClassId = if (classDocId.isNotBlank()) StableDocId.toLong("${schoolDocId}_cls_$classDocId") else 0L
        val parsedStatus = StudentLifecycle.normalizeStatus(doc.getString("status"))
        return CloudStudentRecord(
            docId = doc.id,
            schoolDocId = schoolDocId,
            entity = StudentEntity(
                id = stableStudentId,
                schoolId = stableSchoolId,
                classId = stableClassId,
                session = doc.getString("session").orEmpty().ifBlank { "2026-2027" },
                admNo = doc.getString("admNo").orEmpty(),
                name = doc.getString("name").orEmpty(),
                fatherName = doc.getString("fatherName").orEmpty(),
                motherName = doc.getString("motherName").orEmpty(),
                dob = doc.getString("dob").orEmpty(),
                mobile = doc.getString("mobile").orEmpty(),
                address = doc.getString("address").orEmpty(),
                photoBase64 = doc.getString("photoBase64").orEmpty(),
                className = doc.getString("className").orEmpty(),
                section = doc.getString("section").orEmpty().ifBlank { "A" },
                rollNo = (doc.getLong("rollNo") ?: 1L).toInt(),
                isSample = doc.getBoolean("sample") ?: false,
                secondMobile = doc.getString("secondMobile").orEmpty(),
                admissionDate = doc.getString("admissionDate").orEmpty(),
                previousSchool = doc.getString("previousSchool").orEmpty(),
                siblingGroupId = doc.getString("siblingGroupId").orEmpty(),
                usesTransport = doc.getBoolean("usesTransport") ?: false,
                transportRouteId = doc.getString("transportRouteId").orEmpty(),
                transportRouteName = doc.getString("transportRouteName").orEmpty(),
                transportStopId = doc.getString("transportStopId").orEmpty(),
                transportStopName = doc.getString("transportStopName").orEmpty(),
                transportTripType = doc.getString("transportTripType").orEmpty().ifBlank { "BOTH_WAYS" },
                transportMonthlyAmount = (doc.getLong("transportMonthlyAmount") ?: 0L).toInt().coerceAtLeast(0),
                transportStartMonth = doc.getString("transportStartMonth").orEmpty(),
                transportEndMonth = doc.getString("transportEndMonth").orEmpty(),
                transportFeeOverridden = doc.getBoolean("transportFeeOverridden") ?: false,
                transportOverrideRemark = doc.getString("transportOverrideRemark").orEmpty(),
                transportPriorMonthlyAmount = (doc.getLong("transportPriorMonthlyAmount") ?: 0L).toInt().coerceAtLeast(0),
                transportFeeEffectiveFromMonth = doc.getString("transportFeeEffectiveFromMonth").orEmpty(),
                status = parsedStatus,
                leftDate = doc.getString("leftDate").orEmpty(),
                leftReason = doc.getString("leftReason").orEmpty(),
                leftTcNumber = doc.getString("leftTcNumber").orEmpty(),
                leftTcIssuedAtMs = (doc.getLong("leftTcIssuedAtMs") ?: 0L).coerceAtLeast(0L),
                leftBy = doc.getString("leftBy").orEmpty(),
                leavingInProgress = doc.getBoolean("leavingInProgress") ?: false,
                transportHistorySnapshot = doc.getString("transportHistorySnapshot").orEmpty(),
                leavingHistoryJson = doc.getString("leavingHistoryJson").orEmpty()
            ),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    internal fun parseMark(doc: DocumentSnapshot, schoolDocId: String): CloudMarkRecord {
        val studentDocId = doc.getString("studentId").orEmpty()
        return CloudMarkRecord(
            docId = doc.id,
            schoolDocId = schoolDocId,
            studentDocId = studentDocId,
            className = doc.getString("className").orEmpty(),
            entity = MarkEntity(
                studentId = StableDocId.toLong(studentDocId),
                subjectName = doc.getString("subjectName").orEmpty(),
                componentKey = doc.getString("componentKey").orEmpty(),
                rawValue = doc.getString("rawValue").orEmpty()
            ),
            updatedByUid = doc.getString("updatedByUid").orEmpty(),
            updatedByName = doc.getString("updatedByName").orEmpty(),
            clientEditedAtMs = doc.getLong("clientEditedAtMs") ?: 0L,
            hasPendingWrites = doc.metadata.hasPendingWrites(),
            isFromCache = doc.metadata.isFromCache(),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun parseMarkEditLog(doc: DocumentSnapshot, schoolDocId: String): CloudMarkEditLog =
        CloudMarkEditLog(
            id = doc.id,
            markDocId = doc.getString("markDocId").orEmpty(),
            studentId = doc.getString("studentId").orEmpty(),
            studentName = doc.getString("studentName").orEmpty(),
            schoolId = doc.getString("schoolId").orEmpty().ifBlank { schoolDocId },
            className = doc.getString("className").orEmpty(),
            subjectName = doc.getString("subjectName").orEmpty(),
            componentKey = doc.getString("componentKey").orEmpty(),
            oldValue = doc.getString("oldValue").orEmpty(),
            newValue = doc.getString("newValue").orEmpty(),
            editorUid = doc.getString("editorUid").orEmpty(),
            editorName = doc.getString("editorName").orEmpty(),
            clientEditedAtMs = doc.getLong("clientEditedAtMs") ?: 0L,
            hasPendingWrites = doc.metadata.hasPendingWrites(),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )

    private fun parseCoScholastic(doc: DocumentSnapshot, schoolDocId: String): CloudCoScholasticRecord {
        val studentDocId = doc.getString("studentId").orEmpty()
        return CloudCoScholasticRecord(
            docId = doc.id,
            schoolDocId = schoolDocId,
            studentDocId = studentDocId,
            entity = CoScholasticEntity(
                studentId = StableDocId.toLong(studentDocId),
                termNo = (doc.getLong("termNo") ?: 1L).toInt(),
                areaCode = doc.getString("areaCode").orEmpty(),
                grade = doc.getString("grade").orEmpty()
            ),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun parseTermInfo(doc: DocumentSnapshot, schoolDocId: String): CloudTermInfoRecord {
        val studentDocId = doc.getString("studentId").orEmpty()
        return CloudTermInfoRecord(
            docId = doc.id,
            schoolDocId = schoolDocId,
            studentDocId = studentDocId,
            entity = TermInfoEntity(
                studentId = StableDocId.toLong(studentDocId),
                termNo = (doc.getLong("termNo") ?: 1L).toInt(),
                daysPresent = (doc.getLong("daysPresent") ?: 0L).toInt(),
                workingDays = (doc.getLong("workingDays") ?: 0L).toInt(),
                remarks = doc.getString("remarks").orEmpty(),
                promotedTo = doc.getString("promotedTo").orEmpty(),
                reportDate = doc.getString("reportDate").orEmpty()
            ),
            attendanceManualOverride = doc.getBoolean("attendanceManualOverride"),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }
}

private data class AcademicCollectionSlice<T>(
    val items: List<T>,
    val pendingCount: Int,
    val isFromCache: Boolean
)
