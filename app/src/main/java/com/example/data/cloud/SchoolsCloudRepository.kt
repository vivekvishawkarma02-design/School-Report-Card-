package com.example.data.cloud

import com.example.data.SchoolSettingsEntity
import com.example.data.SchoolTemplateSource
import com.example.domain.AppModule
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.RenameAliasRecord
import com.example.domain.SchoolAcademicBundleForPending
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

internal class SchoolsCloudRepository(
    private val sync: AcademicSyncContext,
    private val studentsAndMarks: StudentsAndMarksCloudRepository
) {
    fun observeAllowedSchools(orgId: String, member: MemberAccessProfile): Flow<CloudSchoolsSnapshot> {
        if (!OrgAccessEvaluator.isActive(member)) return flowOf(CloudSchoolsSnapshot())
        val orgSchoolsRef = sync.db.collection("organisations").document(orgId).collection("schools")
        return if (OrgAccessEvaluator.isOwner(member) || member.allSchools) {
            orgSchoolsRef
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val pendingDocs = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pendingDocs > 0
                    val count = if (hasPending) pendingDocs.coerceAtLeast(1) else 0
                    if (!hasPending && !snap.metadata.isFromCache()) {
                        sync.markSyncedNow()
                    }
                    CloudSchoolsSnapshot(
                        schools = snap.documents.mapNotNull { parseSchool(it) }.sortedBy { it.name.lowercase() },
                        hasPendingWrites = hasPending,
                        pendingWriteCount = count,
                        isFromCache = snap.metadata.isFromCache()
                    )
                }
        } else {
            val allowedIds = member.allowedSchoolIds.distinct().filter { it.isNotBlank() }
            if (allowedIds.isEmpty()) {
                flowOf(CloudSchoolsSnapshot())
            } else {
                val docFlows = allowedIds.map { schoolId ->
                    orgSchoolsRef.document(schoolId)
                        .snapshots(MetadataChanges.INCLUDE)
                        .map { doc ->
                            Triple(
                                if (doc.exists()) parseSchool(doc) else null,
                                doc.metadata.hasPendingWrites(),
                                doc.metadata.isFromCache()
                            )
                        }
                        .catch { e ->
                            if (e is CancellationException) throw e
                            handleFirestoreError(e, OperationType.GET, "organisations/$orgId/schools/$schoolId")
                            emit(Triple(null, false, false))
                        }
                }
                combine(docFlows) { triples ->
                    val pendingCount = triples.count { it.second }
                    CloudSchoolsSnapshot(
                        schools = triples.mapNotNull { it.first }.sortedBy { it.name.lowercase() },
                        hasPendingWrites = pendingCount > 0,
                        pendingWriteCount = pendingCount,
                        isFromCache = triples.all { it.third }
                    )
                }
            }
        }
    }

    /**
     * Phase 7: Observes students + marks across all allowed schools for the Pending Marks List
     * and Admin Home pending summary tile (offline-first from Firestore local cache).
     */
    fun observeMultiSchoolPendingBundles(
        orgId: String,
        schools: List<CloudSchoolRecord>,
        member: MemberAccessProfile,
        activeSession: String = ""
    ): Flow<List<SchoolAcademicBundleForPending>> {
        val canReadMarks = OrgAccessEvaluator.canViewModule(member, AppModule.MARKS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS)
        if (!OrgAccessEvaluator.isActive(member) || !canReadMarks || schools.isEmpty()) {
            return flowOf(emptyList())
        }
        val allowedSchools = schools.filter { OrgAccessEvaluator.canAccessSchool(member, it.docId) }
        if (allowedSchools.isEmpty()) return flowOf(emptyList())

        val cleanSession = activeSession.trim()
        val sessionQueryKey = CollectionQueryLimits.resolveStudentSessionQueryKey(
            boundedV2Enabled = FirestoreScaleFlags.isBoundedV2Enabled(),
            activeSession = cleanSession
        )
        val schoolFlows = allowedSchools.map { school ->
            val stableSchoolId = StableDocId.toLong(school.docId)
            val subjectsByClass = buildSubjectsByClassMap(school)

            val rawStFlow = if (sessionQueryKey != "ALL") {
                SharedCollectionListeners.observeQuery(
                    orgId = orgId,
                    collectionPath = "organisations/$orgId/schools/${school.docId}/students",
                    queryKey = sessionQueryKey,
                    includeMetadataChanges = true
                ) {
                    sync.db.collection("organisations").document(orgId)
                        .collection("schools").document(school.docId)
                        .collection("students")
                        .whereEqualTo("session", cleanSession)
                }
            } else {
                SharedCollectionListeners.observeSchoolCollection(
                    db = sync.db,
                    orgId = orgId,
                    schoolId = school.docId,
                    collectionName = "students"
                )
            }
            val stFlow = rawStFlow.map { snap ->
                snap.documents.map { studentsAndMarks.parseStudent(it, school.docId, stableSchoolId).entity }
            }.catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/schools/${school.docId}/students")
                emit(emptyList())
            }
            val mkFlow = SharedCollectionListeners.observeSchoolCollection(
                db = sync.db,
                orgId = orgId,
                schoolId = school.docId,
                collectionName = "marks"
            ).map { snap ->
                snap.documents.map { studentsAndMarks.parseMark(it, school.docId).entity }
            }.catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/schools/${school.docId}/marks")
                emit(emptyList())
            }
            combine(stFlow, mkFlow) { students, marks ->
                SchoolAcademicBundleForPending(
                    schoolDocId = school.docId,
                    schoolName = school.name,
                    students = students,
                    marks = marks,
                    subjectsByClass = subjectsByClass
                )
            }
        }
        return combine(schoolFlows) { arr -> arr.toList() }
    }

    private fun buildSubjectsByClassMap(school: CloudSchoolRecord): Map<String, List<String>> {
        val groupSubjects = school.classGroups.associate { it.id to it.subjects }
        val result = linkedMapOf<String, List<String>>()
        for (cls in school.classes) {
            result[cls.name] = groupSubjects[cls.classGroupId].orEmpty()
        }
        return result
    }

    // =========================================================================
    // 2. SCHOOLS, CLASS GROUPS, CLASSES & SUBJECTS CRUD (Offline-First Enqueue)
    // =========================================================================
    fun createSchool(
        orgId: String,
        name: String,
        address: String,
        mobile: String,
        email: String,
        logoBase64: String,
        active: Boolean,
        templateSource: SchoolTemplateSource,
        existingSchools: List<CloudSchoolRecord>
    ): Result<String> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("School name is required."))
        val schoolDocId = "sch_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "organisations/$orgId/schools/$schoolDocId"
        return try {
            sync.requireUid()
            val (groups, classes) = when (templateSource) {
                is SchoolTemplateSource.CopyFromSchool -> {
                    val source = existingSchools.firstOrNull { it.stableId == templateSource.sourceSchoolId }
                    if (source != null) {
                        source.classGroups to source.classes
                    } else {
                        OrgCloudRepository.buildDefaultTemplateStructures()
                    }
                }
                SchoolTemplateSource.DefaultTemplate -> OrgCloudRepository.buildDefaultTemplateStructures()
                SchoolTemplateSource.K12Template -> OrgCloudRepository.buildK12TemplateStructures()
                SchoolTemplateSource.AcademyTemplate -> OrgCloudRepository.buildAcademyTemplateStructures()
                SchoolTemplateSource.CoachingTemplate -> OrgCloudRepository.buildCoachingTemplateStructures()
            }
            val initialEnv = when (templateSource) {
                SchoolTemplateSource.CoachingTemplate,
                SchoolTemplateSource.AcademyTemplate -> "coaching"
                is SchoolTemplateSource.CopyFromSchool -> {
                    val source = existingSchools.firstOrNull { it.stableId == templateSource.sourceSchoolId }
                    val sourceEnv = source?.institutionEnvironment?.trim()?.lowercase()
                    val hasCoachingKeys = groups.any {
                        it.templateKey.startsWith("academy_", ignoreCase = true) ||
                            it.templateKey.startsWith("coaching_", ignoreCase = true)
                    }
                    if (sourceEnv == "coaching" || hasCoachingKeys) "coaching" else "school"
                }
                else -> "school"
            }
            val payload = mapOf(
                "schoolKey" to schoolDocId,
                "name" to cleanName.take(120),
                "address" to address.trim().take(300),
                "mobile" to mobile.trim().take(40),
                "email" to email.trim().take(160),
                "logoBase64" to logoBase64.take(215_000),
                "active" to active,
                "classGroups" to groups.map { it.toMap() },
                "classes" to classes.map { it.toMap() },
                "institutionEnvironment" to initialEnv,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
            val task = ref.set(payload)
            sync.attachSyncListeners(task, OperationType.CREATE, path) { ref.set(payload) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "SCHOOL_CREATED",
                targetType = "school",
                targetId = schoolDocId,
                summary = "Created school '$cleanName'",
                schoolId = schoolDocId
            )
            Result.success(schoolDocId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun updateSchoolRecord(orgId: String, record: CloudSchoolRecord): Result<Unit> {
        val path = "organisations/$orgId/schools/${record.docId}"
        return try {
            sync.requireUid()
            val payload = linkedMapOf<String, Any>(
                "name" to record.name.trim().take(120),
                "address" to record.address.trim().take(300),
                "mobile" to record.mobile.trim().take(40),
                "email" to record.email.trim().take(160),
                "logoBase64" to record.logoBase64.take(215_000),
                "active" to record.active,
                "classGroups" to record.classGroups.map { it.toMap() },
                "classes" to record.classes.map { it.toMap() },
                "updatedAt" to FieldValue.serverTimestamp()
            ).apply {
                val env = record.institutionEnvironment.trim().lowercase()
                if (env == "school" || env == "coaching") {
                    put("institutionEnvironment", env)
                }
            }
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(record.docId)
            val task = ref.update(payload)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "SCHOOL_UPDATED",
                targetType = "school",
                targetId = record.docId,
                summary = "Updated school '${record.name.trim()}'",
                schoolId = record.docId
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
     * Task N5: Owner/Admin-only safe rename write that updates classes/classGroups alongside
     * the append-only `renameAliases` history on the school document.
     */
    fun saveSchoolRenameWithAlias(
        orgId: String,
        schoolDocId: String,
        schoolName: String,
        updatedGroups: List<CloudClassGroupItem>,
        updatedClasses: List<CloudSchoolClassItem>,
        updatedAliases: List<RenameAliasRecord>,
        auditAction: String,
        auditSummary: String
    ): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId"
        return try {
            sync.requireUid()
            val payload = mapOf(
                "classGroups" to updatedGroups.map { it.toMap() },
                "classes" to updatedClasses.map { it.toMap() },
                "renameAliases" to updatedAliases.takeLast(200).map { it.toMap() },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
            val task = ref.update(payload)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = auditAction,
                targetType = "school",
                targetId = schoolDocId,
                summary = "$auditSummary ($schoolName)".take(300),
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
     * Phase 7: Per-school optional report-card switches (OFF by default) & open exams for teacher marks entry.
     */
    fun updateSchoolReportCardLinks(
        orgId: String,
        schoolDocId: String,
        schoolName: String,
        printClassTeacherNameOnReports: Boolean,
        checkReportCardsReadyBeforeBatch: Boolean,
        openExamsForTeachers: List<String>
    ): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId"
        return try {
            sync.requireUid()
            val cleanOpen = openExamsForTeachers
                .map { it.trim().uppercase() }
                .filter { it in TeacherWorkloadAccessEvaluator.ALL_EXAM_KEYS }
                .distinct()
            val payload = mapOf(
                "printClassTeacherNameOnReports" to printClassTeacherNameOnReports,
                "checkReportCardsReadyBeforeBatch" to checkReportCardsReadyBeforeBatch,
                "openExamsForTeachers" to cleanOpen,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
            val task = ref.update(payload)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "SCHOOL_REPORT_LINKS_UPDATED",
                targetType = "school",
                targetId = schoolDocId,
                summary = "Updated report links for '$schoolName' (Class teacher sign=${printClassTeacherNameOnReports}, Ready check=${checkReportCardsReadyBeforeBatch}, Open exams=${cleanOpen.joinToString(",")})",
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
     * Phase 7: Keeps `classTeacherNamesBySection` on the school document synced whenever Phase 4
     * class assignments change, so Reports can optionally print Class Teacher's name even if the
     * user generating report cards does not have `teachers: view`.
     */
    fun updateSchoolClassTeacherNames(
        orgId: String,
        schoolDocId: String,
        namesBySection: Map<String, String>
    ): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId"
        return try {
            sync.requireUid()
            val cleanMap = namesBySection.entries
                .take(120)
                .associate { (k, v) -> k.take(60) to v.trim().take(120) }
            val payload = mapOf(
                "classTeacherNamesBySection" to cleanMap,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
            val task = ref.update(payload)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Phase 8: Updates per-school Student Attendance settings:
     * - `autoFillReportAttendance`: OFF by default; when ON, report cards auto-fill attendance from daily sheets.
     * - `classTeacherAttendanceEditDaysBack`: default 7 (0..365); Admins are always unlimited.
     */
    fun updateSchoolAttendanceSettings(
        orgId: String,
        schoolDocId: String,
        schoolName: String,
        autoFillReportAttendance: Boolean,
        classTeacherAttendanceEditDaysBack: Int
    ): Result<Unit> {
        val path = "organisations/$orgId/schools/$schoolDocId"
        return try {
            sync.requireUid()
            val clampedDays = classTeacherAttendanceEditDaysBack.coerceIn(0, 365)
            val payload = mapOf(
                "autoFillReportAttendance" to autoFillReportAttendance,
                "classTeacherAttendanceEditDaysBack" to clampedDays.toLong(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
            val task = ref.update(payload)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "SCHOOL_ATTENDANCE_SETTINGS_UPDATED",
                targetType = "school",
                targetId = schoolDocId,
                summary = "Updated student attendance settings for '$schoolName' (autoFillReportAttendance=$autoFillReportAttendance, classTeacherDaysBack=$clampedDays)",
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

    fun deleteSchool(orgId: String, record: CloudSchoolRecord, studentCount: Int): Result<Unit> {
        if (studentCount > 0) {
            return Result.failure(IllegalStateException("Cannot delete '${record.name}' while it still has $studentCount student(s)."))
        }
        val path = "organisations/$orgId/schools/${record.docId}"
        return try {
            sync.requireUid()
            val ref = sync.db.collection("organisations").document(orgId)
                .collection("schools").document(record.docId)
            val task = ref.delete()
            sync.attachSyncListeners(task, OperationType.DELETE, path) { ref.delete() }
            sync.orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "SCHOOL_DELETED",
                targetType = "school",
                targetId = record.docId,
                summary = "Deleted empty school '${record.name}'"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun updateOrgSettings(orgId: String, settings: SchoolSettingsEntity): Result<Unit> {
        val path = "organisations/$orgId"
        return try {
            sync.requireUid()
            val payload = mapOf(
                "settings" to CloudOrgSettings.fromEntity(settings).toMap(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ref = sync.db.collection("organisations").document(orgId)
            val task = ref.update(payload)
            sync.attachSyncListeners(task, OperationType.UPDATE, path) { ref.update(payload) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun parseSchool(doc: DocumentSnapshot): CloudSchoolRecord? {
        val name = doc.getString("name").orEmpty()
        if (name.isBlank()) return null
        val groups = (doc.get("classGroups") as? List<*>)
            ?.mapNotNull { CloudClassGroupItem.fromMap(it as? Map<*, *>) }
            ?.sortedBy { it.sortOrder }
            ?: emptyList()
        val classes = (doc.get("classes") as? List<*>)
            ?.mapNotNull { CloudSchoolClassItem.fromMap(it as? Map<*, *>) }
            ?.sortedBy { it.sortOrder }
            ?: emptyList()
        val rawOpenExams = doc.get("openExamsForTeachers") as? List<*>
        val parsedOpenExams = if (rawOpenExams == null) {
            TeacherWorkloadAccessEvaluator.ALL_EXAM_KEYS
        } else {
            rawOpenExams.mapNotNull { (it as? String)?.trim()?.uppercase() }
                .filter { it in TeacherWorkloadAccessEvaluator.ALL_EXAM_KEYS }
                .distinct()
        }
        val rawCtMap = doc.get("classTeacherNamesBySection") as? Map<*, *>
        val parsedCtMap = rawCtMap?.entries
            ?.mapNotNull { (k, v) ->
                val ks = (k as? String)?.trim().orEmpty()
                val vs = (v as? String)?.trim().orEmpty()
                if (ks.isNotEmpty() && vs.isNotEmpty()) ks to vs else null
            }
            ?.toMap()
            .orEmpty()
        val parsedAliases = (doc.get("renameAliases") as? List<*>)
            ?.mapNotNull { RenameAliasRecord.fromMap(it) }
            ?: emptyList()
        return CloudSchoolRecord(
            docId = doc.id,
            stableId = StableDocId.toLong(doc.id),
            name = name,
            address = doc.getString("address").orEmpty(),
            mobile = doc.getString("mobile").orEmpty(),
            email = doc.getString("email").orEmpty(),
            logoBase64 = doc.getString("logoBase64").orEmpty(),
            active = doc.getBoolean("active") ?: true,
            classGroups = groups,
            classes = classes,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            printClassTeacherNameOnReports = doc.getBoolean("printClassTeacherNameOnReports") ?: false,
            checkReportCardsReadyBeforeBatch = doc.getBoolean("checkReportCardsReadyBeforeBatch") ?: false,
            openExamsForTeachers = parsedOpenExams,
            classTeacherNamesBySection = parsedCtMap,
            autoFillReportAttendance = doc.getBoolean("autoFillReportAttendance") ?: false,
            classTeacherAttendanceEditDaysBack = (doc.getLong("classTeacherAttendanceEditDaysBack") ?: 7L).toInt().coerceIn(0, 365),
            renameAliases = parsedAliases,
            institutionEnvironment = doc.getString("institutionEnvironment").orEmpty().trim()
        )
    }
}
