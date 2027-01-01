package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.domain.AppModule
import com.example.domain.OrgAccessEvaluator
import com.example.domain.StudentInfoGroup
import com.example.domain.StudentInfoRecord
import com.example.domain.StudentInfoValidator
import com.example.util.friendlyFirestoreErrorMessage
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

private val inFlightStudentInfoDocIds = ConcurrentHashMap.newKeySet<String>()
private val inFlightSchoolBulkLoad = ConcurrentHashMap<String, Job>()

fun SchoolViewModel.loadStudentInfoIfNeeded(
    studentDocId: String,
    forceRefresh: Boolean = false
) {
    if (orgId.isBlank() || studentDocId.isBlank()) return
    val state = uiState.value
    if (!state.canViewStudentRegister && !state.canView(AppModule.STUDENTS)) return
    if (!forceRefresh && state.studentInfoByDocId.containsKey(studentDocId)) return
    if (!inFlightStudentInfoDocIds.add(studentDocId)) return

    _studentInfoLoadingDocIds.value = _studentInfoLoadingDocIds.value + studentDocId
    viewModelScope.launch {
        try {
            studentInfoRepo.getStudentInfo(orgId, studentDocId)
                .onSuccess { record ->
                    if (record != null) {
                        _studentInfoByDocId.value = _studentInfoByDocId.value + (studentDocId to record)
                    } else if (!_studentInfoByDocId.value.containsKey(studentDocId)) {
                        // Store empty placeholder linked to schoolId so UI knows lookup completed with zero writes
                        val schoolDocId = state.allStudents
                            .firstOrNull { state.studentDocIdFor(it.id) == studentDocId }
                            ?.let { state.schoolDocIdByLongId[it.schoolId].orEmpty() }
                            .orEmpty()
                            .ifBlank { state.activeSchoolDocId }
                        _studentInfoByDocId.value = _studentInfoByDocId.value + (
                            studentDocId to StudentInfoRecord(studentId = studentDocId, schoolId = schoolDocId)
                            )
                    }
                }
                .onFailure { err ->
                    feedbackController.showError(
                        friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "विस्तारित छात्र जानकारी लोड नहीं हो सकी।", "Unable to load extended student info."))
                    )
                }
        } finally {
            inFlightStudentInfoDocIds.remove(studentDocId)
            _studentInfoLoadingDocIds.value = _studentInfoLoadingDocIds.value - studentDocId
        }
    }
}

fun SchoolViewModel.saveStudentInfoGroup(
    studentDocId: String,
    schoolDocId: String,
    draftRecord: StudentInfoRecord,
    group: StudentInfoGroup,
    onSaved: (StudentInfoRecord) -> Unit = {}
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEditStudentRegister && !state.canEdit(AppModule.STUDENTS)) {
        feedbackController.showError(p10Label(hi, "छात्र जानकारी संपादित करने की अनुमति नहीं है।", "You do not have permission to edit student information."))
        return
    }
    if (studentDocId.isBlank() || schoolDocId.isBlank()) {
        feedbackController.showError(p10Label(hi, "छात्र रिकॉर्ड में मान्य स्कूल संदर्भ उपलब्ध नहीं है।", "Student record is missing a valid school reference."))
        return
    }

    val normalized = StudentInfoValidator.normalizedCopy(
        draftRecord.copy(studentId = studentDocId, schoolId = schoolDocId)
    )
    val issues = StudentInfoValidator.validate(normalized)
        .filter { it.group == group }
    if (issues.isNotEmpty()) {
        val first = issues.first()
        feedbackController.showError(
            p10Label(state.phase10HindiLabels, first.messageHi, first.messageEn)
        )
        return
    }

    val previous = _studentInfoByDocId.value[studentDocId]
    val merged = mergeStudentInfoGroup(
        base = previous ?: StudentInfoRecord(studentId = studentDocId, schoolId = schoolDocId),
        incoming = normalized,
        group = group
    )

    viewModelScope.launch {
        val groupTitle = p10Label(state.phase10HindiLabels, group.titleHi, group.titleEn)
        feedbackController.showLoading(
            p10Fmt(state.phase10HindiLabels, "{0} सहेजा जा रहा है...", "Saving {0}...", groupTitle)
        )
        studentInfoRepo.saveStudentInfoGroup(
            orgId = orgId,
            schoolDocId = schoolDocId,
            record = merged,
            group = group
        ).onSuccess { saved ->
            feedbackController.hideLoading()
            _studentInfoByDocId.value = _studentInfoByDocId.value + (studentDocId to saved)
            val studentName = state.allStudents
                .firstOrNull { state.studentDocIdFor(it.id) == studentDocId }
                ?.name
                .orEmpty()
                .ifBlank { studentDocId }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "updateStudentInfo",
                targetType = "student",
                targetId = studentDocId,
                summary = "Updated ${group.titleEn} for $studentName",
                schoolId = schoolDocId
            )
            feedbackController.showSuccess(
                p10Fmt(state.phase10HindiLabels, "{0} सहेजा गया।", "{0} saved.", groupTitle)
            )
            onSaved(saved)
        }.onFailure { err ->
            feedbackController.hideLoading()
            feedbackController.showError(
                friendlyFirestoreErrorMessage(
                    err,
                    p10Fmt(state.phase10HindiLabels, "{0} सहेजा नहीं जा सका।", "Unable to save {0}.", groupTitle)
                )
            )
        }
    }
}

fun SchoolViewModel.ensureAllStudentInfoLoadedForSchool(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    forceRefresh: Boolean = false,
    onCompleted: (Boolean) -> Unit = {}
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) {
        onCompleted(true)
        return
    }
    val state = uiState.value
    if (!state.canViewStudentRegister && !state.canView(AppModule.STUDENTS)) {
        onCompleted(false)
        return
    }
    if (!forceRefresh && schoolDocId in _studentInfoLoadedSchools.value) {
        onCompleted(true)
        return
    }
    val key = "$orgId|$schoolDocId"
    if (inFlightSchoolBulkLoad[key]?.isActive == true) {
        return
    }

    val job = viewModelScope.launch {
        _isBulkLoadingStudentInfo.value = true
        try {
            var cursor: DocumentSnapshot? = null
            var hasMore = true
            val accumulated = mutableMapOf<String, StudentInfoRecord>()
            var pageCount = 0
            while (hasMore) {
                val res = studentInfoRepo.fetchStudentInfoPage(
                    orgId = orgId,
                    schoolDocId = schoolDocId,
                    cursor = cursor
                )
                val page = res.getOrElse { err ->
                    feedbackController.showError(
                        friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "स्कूल UDISE+ विवरण लोड नहीं हो सका।", "Unable to load school UDISE+ details."))
                    )
                    onCompleted(false)
                    return@launch
                }
                page.records.forEach { rec ->
                    accumulated[rec.studentId] = rec
                }
                cursor = page.lastSnapshot
                hasMore = page.hasMore && cursor != null
                pageCount += 1
                if (pageCount > 250) break // defensive guard (>12,500 records)
            }
            _studentInfoByDocId.value = _studentInfoByDocId.value + accumulated
            _studentInfoLoadedSchools.value = _studentInfoLoadedSchools.value + schoolDocId
            onCompleted(true)
        } catch (e: CancellationException) {
            onCompleted(false)
            throw e
        } finally {
            _isBulkLoadingStudentInfo.value = false
            inFlightSchoolBulkLoad.remove(key)
        }
    }
    inFlightSchoolBulkLoad[key] = job
}

private fun mergeStudentInfoGroup(
    base: StudentInfoRecord,
    incoming: StudentInfoRecord,
    group: StudentInfoGroup
): StudentInfoRecord = when (group) {
    StudentInfoGroup.IDENTITY_IDS -> base.copy(
        studentId = incoming.studentId,
        schoolId = incoming.schoolId,
        pen = incoming.pen,
        apaarId = incoming.apaarId,
        aadhaarLast4 = incoming.aadhaarLast4,
        aadhaarOnFile = incoming.aadhaarOnFile,
        birthRegNo = incoming.birthRegNo,
        gender = incoming.gender,
        bloodGroup = incoming.bloodGroup,
        nationality = incoming.nationality,
        motherTongue = incoming.motherTongue
    )
    StudentInfoGroup.CATEGORY_FACILITIES -> base.copy(
        studentId = incoming.studentId,
        schoolId = incoming.schoolId,
        socialCategory = incoming.socialCategory,
        minorityGroup = incoming.minorityGroup,
        religion = incoming.religion,
        bplCard = incoming.bplCard,
        bplNumber = incoming.bplNumber,
        ewsEligible = incoming.ewsEligible,
        cwsn = incoming.cwsn,
        disabilityType = incoming.disabilityType,
        freeTextbook = incoming.freeTextbook,
        freeUniform = incoming.freeUniform,
        freeTransportFacility = incoming.freeTransportFacility,
        scholarshipType = incoming.scholarshipType
    )
    StudentInfoGroup.FAMILY_BANK -> base.copy(
        studentId = incoming.studentId,
        schoolId = incoming.schoolId,
        guardianName = incoming.guardianName,
        guardianRelation = incoming.guardianRelation,
        parentEmail = incoming.parentEmail,
        fatherQualification = incoming.fatherQualification,
        fatherOccupation = incoming.fatherOccupation,
        motherQualification = incoming.motherQualification,
        motherOccupation = incoming.motherOccupation,
        annualFamilyIncome = incoming.annualFamilyIncome,
        bankAccountHolder = incoming.bankAccountHolder,
        bankName = incoming.bankName,
        bankAccountNumber = incoming.bankAccountNumber,
        bankIfsc = incoming.bankIfsc
    )
    StudentInfoGroup.ADDRESS_LOCATION -> base.copy(
        studentId = incoming.studentId,
        schoolId = incoming.schoolId,
        villageOrWard = incoming.villageOrWard,
        blockOrTaluka = incoming.blockOrTaluka,
        district = incoming.district,
        stateName = incoming.stateName,
        pincode = incoming.pincode,
        habitation = incoming.habitation,
        permanentAddress = incoming.permanentAddress
    )
    StudentInfoGroup.PREVIOUS_ACADEMIC -> base.copy(
        studentId = incoming.studentId,
        schoolId = incoming.schoolId,
        previousClass = incoming.previousClass,
        previousResult = incoming.previousResult,
        previousPercentage = incoming.previousPercentage,
        previousAttendanceDays = incoming.previousAttendanceDays,
        tcNumber = incoming.tcNumber,
        tcDate = incoming.tcDate,
        mediumOfInstruction = incoming.mediumOfInstruction,
        streamName = incoming.streamName
    )
}

fun SchoolUiState.canEditStudentInfoForStudent(studentSchoolDocId: String = activeSchoolDocId): Boolean {
    if (activeOrg == null) return true
    if (!OrgAccessEvaluator.canAccessSchool(accessProfile, studentSchoolDocId)) return false
    return canEditStudentRegister || canEdit(AppModule.STUDENTS)
}

fun SchoolViewModel.recordUdiseExportAudit(
    schoolDocId: String,
    exportedCount: Int,
    includeAadhaarLast4: Boolean
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    orgRepo.logAuditNonBlocking(
        orgId = orgId,
        action = "UDISE_EXPORT",
        targetType = "backupExport",
        targetId = schoolDocId,
        summary = "Exported UDISE+ CSV ($exportedCount students, aadhaarLast4=$includeAadhaarLast4)",
        schoolId = schoolDocId
    )
}

