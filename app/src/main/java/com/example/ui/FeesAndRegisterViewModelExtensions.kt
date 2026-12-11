package com.example.ui

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.StableDocId
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.CustomFeeChargeDraft
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeMessageSentLog
import com.example.domain.FeeMessageTemplates
import com.example.domain.FeeMessageType
import com.example.domain.FeePaymentDraftComputation
import com.example.domain.FeePolicyConfig
import com.example.domain.FeePolicyEngine
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.FeeSiblingGroupEngine
import com.example.domain.FeeStructureConfig
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.PaymentMode
import com.example.domain.ReceiptPolicySnapshot
import com.example.domain.SchoolNoticeRecord
import com.example.domain.SignatureDocumentType
import com.example.domain.StudentDueCellBreakdown
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentRegisterStatus
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.domain.WhatsAppPrivacySanitizer
import com.example.util.AdmissionFormPdfBundle
import com.example.util.ConcessionReportPdfBundle
import com.example.util.DayCollectionPdfBundle
import com.example.util.DuesListPdfBundle
import com.example.util.FeeAndStudentPdfGenerator
import com.example.util.FeeReceiptPdfBundle
import com.example.util.OptionalSalesPdfBundle
import com.example.util.PdfExportHelper
import com.example.util.StudentDuesSlipPdfBundle
import com.example.util.StudentIdCardsPdfBundle
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

// =============================================================================
// PART A: STUDENT REGISTER ACTIONS & PDFS
// =============================================================================

fun SchoolViewModel.changeStudentClassAndSection(
    student: StudentEntity,
    newClassName: String,
    newSection: String,
    newRollNo: Int,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val rec = activeSchoolRecord(student.schoolId) ?: run {
        onResult(false, "School not found.")
        return
    }
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, rec.docId) && !state.canEditStudentRegister) {
        onResult(false, "You do not have permission to edit the Student Register for ${rec.name}.")
        return
    }
    val cleanCls = newClassName.trim()
    val cleanSec = newSection.trim().uppercase().ifBlank { "A" }
    if (cleanCls.isBlank()) {
        onResult(false, "Please select a valid class.")
        return
    }
    val clsEntity = state.classesForSchool(student.schoolId).firstOrNull {
        it.name.equals(cleanCls, ignoreCase = true)
    }
    val updated = student.copy(
        classId = clsEntity?.id ?: student.classId,
        className = clsEntity?.name ?: cleanCls,
        section = cleanSec,
        rollNo = newRollNo.coerceAtLeast(1)
    )
    saveStudent(updated) { ok, err ->
        if (ok) {
            emitMessage("Moved ${student.name} to ${updated.className}-$cleanSec (Roll ${updated.rollNo})")
        }
        onResult(ok, err)
    }
}

fun SchoolViewModel.changeStudentRegisterStatus(
    student: StudentEntity,
    newStatus: StudentRegisterStatus,
    leftDateIso: String,
    leftReason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (newStatus == StudentRegisterStatus.LEFT) {
        executeAtomicStudentLeave(
            student = student,
            leftDateIso = leftDateIso.trim(),
            leftReason = leftReason.trim(),
            issueTc = false
        ) { ok, err, _ ->
            onResult(ok, err)
        }
    } else {
        readmitLeftStudent(
            student = student,
            targetSession = student.session.ifBlank { uiState.value.filter.session },
            targetClassName = student.className,
            targetSection = student.section,
            reason = leftReason.trim().ifBlank { "Re-admitted via Student Register" },
            onResult = onResult
        )
    }
}

fun SchoolViewModel.linkStudentsAsSiblings(
    primaryStudent: StudentEntity,
    siblingStudentIds: List<Long>,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val rec = activeSchoolRecord(primaryStudent.schoolId) ?: run {
        onResult(false, "School not found.")
        return
    }
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, rec.docId) && !state.canEditStudentRegister) {
        onResult(false, "You do not have permission to link siblings.")
        return
    }
    val targetIds = (siblingStudentIds + primaryStudent.id).distinct()
    val (groupId, allTargets) = FeeSiblingGroupEngine.computeLinkUpdates(
        allSchoolStudents = state.allStudents.filter { it.schoolId == primaryStudent.schoolId },
        targetStudentIds = targetIds
    )
    if (allTargets.size < 2 || groupId.isBlank()) {
        onResult(false, "Select at least one sibling to link with ${primaryStudent.name}.")
        return
    }

    viewModelScope.launch {
        var allOk = true
        var firstErr: String? = null
        for (st in allTargets) {
            val stRec = activeSchoolRecord(st.schoolId) ?: rec
            val existingDocId = studentDocIdByLongId[st.id]?.first
            val clsDocId = stRec.classes.firstOrNull {
                it.name.equals(st.className.trim(), ignoreCase = true)
            }?.id.orEmpty()
            val res = academicRepo.saveStudent(
                orgId = orgId,
                schoolDocId = stRec.docId,
                existingDocId = existingDocId,
                student = st,
                classDocId = clsDocId
            )
            if (res.isFailure) {
                allOk = false
                firstErr = friendlyFirestoreErrorMessage(res.exceptionOrNull() ?: Exception(), "Failed to link sibling.")
            }
        }
        if (allOk) {
            val updatedById = allTargets.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { updatedById[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = allTargets,
                schoolDocId = rec.docId,
                trigger = com.example.domain.ChildSummaryTrigger.FEES,
                stateOverride = patchedState
            )
            emitMessage("Linked ${allTargets.size} siblings under family group $groupId")
            onResult(true, null)
        } else {
            onResult(false, firstErr)
        }
    }
}

fun SchoolViewModel.unlinkStudentFromSiblings(
    student: StudentEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val rec = activeSchoolRecord(student.schoolId) ?: run {
        onResult(false, "School not found.")
        return
    }
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, rec.docId) && !state.canEditStudentRegister) {
        onResult(false, "You do not have permission to update sibling links.")
        return
    }
    val updates = FeeSiblingGroupEngine.computeUnlinkUpdates(
        allSchoolStudents = state.allStudents.filter { it.schoolId == student.schoolId },
        studentIdToUnlink = student.id
    )
    if (updates.isEmpty()) {
        saveStudent(student.copy(siblingGroupId = ""), onResult)
        return
    }
    viewModelScope.launch {
        var allOk = true
        var firstErr: String? = null
        for (st in updates) {
            val stRec = activeSchoolRecord(st.schoolId) ?: rec
            val existingDocId = studentDocIdByLongId[st.id]?.first
            val clsDocId = stRec.classes.firstOrNull {
                it.name.equals(st.className.trim(), ignoreCase = true)
            }?.id.orEmpty()
            val res = academicRepo.saveStudent(
                orgId = orgId,
                schoolDocId = stRec.docId,
                existingDocId = existingDocId,
                student = st,
                classDocId = clsDocId
            )
            if (res.isFailure) {
                allOk = false
                firstErr = friendlyFirestoreErrorMessage(res.exceptionOrNull() ?: Exception(), "Failed to unlink sibling.")
            }
        }
        if (allOk) {
            val updatedById = updates.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { updatedById[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updates,
                schoolDocId = rec.docId,
                trigger = com.example.domain.ChildSummaryTrigger.FEES,
                stateOverride = patchedState
            )
            onResult(true, null)
        } else {
            onResult(false, firstErr)
        }
    }
}

fun SchoolViewModel.generateStudentAdmissionFormPdf(
    student: StudentEntity,
    printSignaturesOverride: Boolean? = null
) {
    val docDate = student.admissionDate.trim().takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
        ?: LeaveSubDateUtils.todayIso()
    launchSignedDocumentPdfJob(
        requiredModules = arrayOf(ModuleKey.SIGNATURE),
        title = "Admission Form • ${student.name}",
        sizeLabel = "A4 Portrait",
        onTogglePrintSignatures = { enabled ->
            generateStudentAdmissionFormPdf(student, printSignaturesOverride = enabled)
        },
        resolveSignatureSummary = { state ->
            val school = state.schoolById(student.schoolId) ?: state.activeSchool
            val schoolDocId = state.schoolDocIdByLongId[school.id].orEmpty().ifBlank { state.activeSchoolDocId }
            state.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.ADMISSION_FORM,
                documentDateIso = docDate,
                schoolDocId = schoolDocId,
                className = student.className,
                section = student.section,
                printEnabledOverride = printSignaturesOverride,
                decodeBitmaps = false
            )
        }
    ) { state ->
        val school = state.schoolById(student.schoolId) ?: state.activeSchool
        val schoolDocId = state.schoolDocIdByLongId[school.id].orEmpty().ifBlank { state.activeSchoolDocId }
        val siblingsSummary = if (student.siblingGroupId.isNotBlank()) {
            state.allStudents.filter {
                it.id != student.id &&
                    it.schoolId == student.schoolId &&
                    it.siblingGroupId.equals(student.siblingGroupId, ignoreCase = true)
            }.joinToString(", ") { "${it.name} (${it.className}-${it.section})" }
        } else {
            ""
        }
        val resolvedSigs = state.resolveDocumentSignaturesForPrint(
            documentType = SignatureDocumentType.ADMISSION_FORM,
            documentDateIso = docDate,
            schoolDocId = schoolDocId,
            className = student.className,
            section = student.section,
            printEnabledOverride = printSignaturesOverride,
            decodeBitmaps = true
        )
        val bundle = AdmissionFormPdfBundle(
            school = school,
            session = student.session,
            student = student,
            siblingNamesSummary = siblingsSummary,
            signatures = resolvedSigs
        )
        FeeAndStudentPdfGenerator.generateAdmissionFormPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateStudentIdCardsPdf(
    students: List<StudentEntity>,
    scopeLabel: String = "Selected Students",
    printSignaturesOverride: Boolean? = null
) {
    val currentState = uiState.value
    if (!currentState.isOwner) {
        emitMessage(
            if (currentState.phase10HindiLabels) "केवल स्कूल ओनर आईडी कार्ड पीडीएफ बना या प्रिंट कर सकते हैं।"
            else "Only the School Owner can generate or print ID cards."
        )
        return
    }
    if (students.isEmpty()) {
        emitMessage("No students selected for ID cards.")
        return
    }
    val today = LeaveSubDateUtils.todayIso()
    launchSignedDocumentPdfJob(
        requiredModules = arrayOf(ModuleKey.SIGNATURE),
        title = "Student ID Cards • $scopeLabel (${students.size})",
        sizeLabel = "CR80 / A4 Sheet",
        onTogglePrintSignatures = { enabled ->
            generateStudentIdCardsPdf(students, scopeLabel, printSignaturesOverride = enabled)
        },
        resolveSignatureSummary = { state ->
            val school = state.schoolById(students.first().schoolId) ?: state.activeSchool
            val schoolDocId = state.schoolDocIdByLongId[school.id].orEmpty().ifBlank { state.activeSchoolDocId }
            state.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.ID_CARD,
                documentDateIso = today,
                schoolDocId = schoolDocId,
                printEnabledOverride = printSignaturesOverride,
                decodeBitmaps = false
            )
        }
    ) { state ->
        val school = state.schoolById(students.first().schoolId) ?: state.activeSchool
        val schoolDocId = state.schoolDocIdByLongId[school.id].orEmpty().ifBlank { state.activeSchoolDocId }
        val schoolKey = schoolDocId.ifBlank { school.id.toString() }
        val savedSettings = offlinePrefs.getIdCardPrintSettings(schoolKey)
        val resolvedSigs = state.resolveDocumentSignaturesForPrint(
            documentType = SignatureDocumentType.ID_CARD,
            documentDateIso = today,
            schoolDocId = schoolDocId,
            printEnabledOverride = printSignaturesOverride,
            decodeBitmaps = true
        )
        val bundle = StudentIdCardsPdfBundle(
            school = school,
            session = state.filter.session,
            students = students,
            signatures = resolvedSigs,
            settings = savedSettings
        )
        FeeAndStudentPdfGenerator.generateStudentIdCardsPdf(appContext, bundle)
    }
}

// =============================================================================
// PART B: FEE STRUCTURE & STUDENT FEE OVERRIDES
// =============================================================================

fun SchoolViewModel.saveFeeStructure(
    updatedStructure: FeeStructureConfig,
    keepPastUnpaidDuesAtOldRates: Boolean,
    monthsToPreserveOldRates: List<String> = emptyList(),
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = updatedStructure.schoolId.ifBlank { state.activeSchoolDocId }
    if (schoolDocId.isBlank()) {
        onResult(false, "No active school selected.")
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, "You do not have permission to edit the fee structure.")
        return
    }
    val oldStructure = state.feeStructureForSchool(schoolDocId, updatedStructure.session)
    val existsInCloud = state.feeStructures.any {
        it.schoolId == schoolDocId && it.session.equals(updatedStructure.session, ignoreCase = true)
    }

    val finalStructure = FeeCollectionEngine.applyStructureChangeWithPastDueChoice(
        previousStructure = oldStructure,
        updatedStructure = updatedStructure.copy(
            id = FeeStructureConfig.makeDocId(schoolDocId, updatedStructure.session),
            schoolId = schoolDocId
        ),
        classNames = state.activeSchoolClassNames,
        keepPastUnpaidDuesUnchanged = keepPastUnpaidDuesAtOldRates,
        monthsToPreserveOldRates = monthsToPreserveOldRates.ifEmpty { oldStructure.monthOrder }
    )

    viewModelScope.launch {
        val auditNote = if (keepPastUnpaidDuesAtOldRates) {
            "Kept past unpaid months at old rates"
        } else {
            "Updated unpaid dues to new rates"
        }
        val res = feesRepo.saveFeeStructure(
            orgId = orgId,
            config = finalStructure,
            existsInCloud = existsInCloud,
            auditNote = auditNote
        )
        res.onSuccess {
            val patchedState = uiState.value.copy(
                feeStructures = uiState.value.feeStructures.filterNot { it.id == finalStructure.id } + finalStructure
            )
            scheduleChildSummarySyncForSchool(
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.FEES,
                stateOverride = patchedState
            )
            emitMessage("Saved Fee Structure for ${updatedStructure.session}")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to save fee structure."))
        }
    }
}

fun SchoolViewModel.saveStudentFeeOverride(
    student: StudentEntity,
    headType: FeeHeadType,
    monthCode: String,
    overrideAmountRs: Int,
    remark: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    val studentDocId = state.studentDocIdFor(student.id)
    if (schoolDocId.isBlank() || studentDocId.isBlank()) {
        onResult(false, "Student record is not synced yet.")
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, "You do not have permission to override student fees.")
        return
    }
    if (overrideAmountRs < 0) {
        onResult(false, "Override amount cannot be negative.")
        return
    }
    if (remark.trim().isBlank()) {
        onResult(false, "A remark is required for a student fee override.")
        return
    }
    val existing = state.feeOverrideForStudent(studentDocId, schoolDocId, student.session)
    val cellKey = "${monthCode.trim().uppercase(Locale.US).ifBlank { "ALL" }}|${headType.key}"
    val updatedCells = (existing?.cellOverrides ?: emptyMap()).toMutableMap().apply {
        put(cellKey, overrideAmountRs)
    }
    val docId = StudentFeeOverride.makeDocId(schoolDocId, student.session, studentDocId)
    val record = StudentFeeOverride(
        id = docId,
        schoolId = schoolDocId,
        session = student.session,
        studentId = studentDocId,
        studentName = student.name,
        cellOverrides = updatedCells,
        remark = remark.trim()
    )
    viewModelScope.launch {
        feesRepo.saveStudentFeeOverride(orgId, record, existsInCloud = existing != null)
            .onSuccess {
                val patchedState = uiState.value.copy(
                    studentFeeOverrides = uiState.value.studentFeeOverrides.filterNot { it.id == record.id } + record
                )
                scheduleChildSummarySyncForStudent(
                    student = student,
                    studentDocId = studentDocId,
                    schoolDocId = schoolDocId,
                    trigger = com.example.domain.ChildSummaryTrigger.FEES,
                    stateOverride = patchedState
                )
                emitMessage("Saved fee override for ${student.name}")
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(false, friendlyFirestoreErrorMessage(err, "Unable to save fee override."))
            }
    }
}

fun SchoolViewModel.deleteStudentFeeOverride(
    overrideRecord: StudentFeeOverride,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, overrideRecord.schoolId) && !state.canEditFees) {
        onResult(false, "You do not have permission to remove fee overrides.")
        return
    }
    viewModelScope.launch {
        feesRepo.deleteStudentFeeOverride(
            orgId = orgId,
            schoolId = overrideRecord.schoolId,
            session = overrideRecord.session,
            studentDocId = overrideRecord.studentId,
            studentName = overrideRecord.studentName
        ).onSuccess {
            val patchedState = uiState.value.copy(
                studentFeeOverrides = uiState.value.studentFeeOverrides.filterNot { it.id == overrideRecord.id }
            )
            scheduleChildSummarySyncForStudentDocId(
                studentDocId = overrideRecord.studentId,
                schoolDocId = overrideRecord.schoolId,
                trigger = com.example.domain.ChildSummaryTrigger.FEES,
                stateOverride = patchedState
            )
            emitMessage("Removed fee override for ${overrideRecord.studentName}")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to remove fee override."))
        }
    }
}

fun SchoolViewModel.saveFeePolicy(
    updatedPolicy: FeePolicyConfig,
    auditNote: String = "",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = updatedPolicy.schoolId.ifBlank { state.activeSchoolDocId }
    if (schoolDocId.isBlank()) {
        onResult(false, "No active school selected.")
        return
    }
    if (!state.canEditFeePolicyForSchool(schoolDocId)) {
        val msg = if (state.phase10HindiLabels) {
            "फ़ीस नियम बदलने की अनुमति नहीं है।"
        } else {
            "You do not have permission to edit fee rules."
        }
        feedbackController.showError(msg)
        onResult(false, msg)
        return
    }
    val existing = state.feePolicies.firstOrNull {
        it.schoolId == schoolDocId || it.id == FeePolicyConfig.docId(schoolDocId)
    }
    val issues = FeePolicyEngine.validatePolicy(updatedPolicy)
    val firstBlocking = issues.firstOrNull { it.isBlocking }
    if (firstBlocking != null) {
        val msg = if (state.phase10HindiLabels) firstBlocking.messageHi else firstBlocking.messageEn
        feedbackController.showError(msg)
        onResult(false, msg)
        return
    }
    val nextRevision = if (existing == null) {
        updatedPolicy.policyRevision.coerceAtLeast(1)
    } else {
        (maxOf(existing.policyRevision, updatedPolicy.policyRevision) + 1).coerceAtMost(100_000)
    }
    val normalizedPolicy = updatedPolicy.copy(
        id = FeePolicyConfig.docId(schoolDocId),
        schoolId = schoolDocId,
        policyRevision = nextRevision
    )
    val canWriteFeeAuditLog = FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) || state.canEditFees
    viewModelScope.launch {
        feesRepo.saveFeePolicy(
            orgId = orgId,
            policy = normalizedPolicy,
            sessionForAudit = state.filter.session,
            existsInCloud = existing != null,
            canWriteFeeAuditLog = canWriteFeeAuditLog,
            auditNote = auditNote.trim()
        ).onSuccess {
            val patchedState = uiState.value.copy(
                feePolicies = uiState.value.feePolicies.filterNot {
                    it.id == normalizedPolicy.id || it.schoolId == normalizedPolicy.schoolId
                } + normalizedPolicy
            )
            scheduleChildSummarySyncForSchool(
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.FEES,
                stateOverride = patchedState
            )
            emitMessage(
                if (state.phase10HindiLabels) "फ़ीस नियम सहेजे गए (संस्करण $nextRevision)"
                else "Saved Fee Rules (Revision $nextRevision)"
            )
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Unable to save fee rules.")
            feedbackController.showError(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.saveStudentPolicyAssignments(
    student: StudentEntity,
    concessionTypeId: String?,
    installmentPlanId: String?,
    remark: String = "",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    val studentDocId = state.studentDocIdFor(student.id)
    if (schoolDocId.isBlank() || studentDocId.isBlank()) {
        onResult(false, "Student record is not synced yet.")
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, "You do not have permission to update student fee assignments.")
        return
    }
    val existing = state.feeOverrideForStudent(studentDocId, schoolDocId, student.session)
    val nextConcessionId = concessionTypeId?.trim() ?: existing?.concessionTypeId.orEmpty()
    val nextInstallmentId = installmentPlanId?.trim() ?: existing?.installmentPlanId.orEmpty()
    val effectiveRemark = remark.trim()
        .ifBlank { existing?.remark?.trim().orEmpty() }
        .ifBlank {
            if (state.phase10HindiLabels) "छात्र फ़ीस नियम असाइनमेंट"
            else "Student fee rule assignment"
        }
    val docId = StudentFeeOverride.makeDocId(schoolDocId, student.session, studentDocId)
    val record = (existing ?: StudentFeeOverride(
        id = docId,
        schoolId = schoolDocId,
        session = student.session,
        studentId = studentDocId,
        studentName = student.name
    )).copy(
        id = docId,
        schoolId = schoolDocId,
        session = student.session,
        studentId = studentDocId,
        studentName = student.name,
        remark = effectiveRemark,
        concessionTypeId = nextConcessionId,
        installmentPlanId = nextInstallmentId
    )
    viewModelScope.launch {
        feesRepo.saveStudentFeeOverride(orgId, record, existsInCloud = existing != null)
            .onSuccess {
                val patchedState = uiState.value.copy(
                    studentFeeOverrides = uiState.value.studentFeeOverrides.filterNot { it.id == record.id } + record
                )
                scheduleChildSummarySyncForStudent(
                    student = student,
                    studentDocId = studentDocId,
                    schoolDocId = schoolDocId,
                    trigger = com.example.domain.ChildSummaryTrigger.FEES,
                    stateOverride = patchedState
                )
                emitMessage(
                    if (state.phase10HindiLabels) "${student.name} के फ़ीस नियम सहेजे गए"
                    else "Updated fee rules for ${student.name}"
                )
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(false, friendlyFirestoreErrorMessage(err, "Unable to update student fee assignments."))
            }
    }
}

fun SchoolViewModel.saveFeeMessageTemplates(
    schoolDocId: String,
    session: String,
    templates: FeeMessageTemplates,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    saveOwnerWhatsAppTemplates(
        schoolDocId = schoolDocId,
        session = session,
        templates = templates,
        onResult = onResult
    )
}

fun SchoolViewModel.saveOwnerWhatsAppTemplates(
    schoolDocId: String,
    session: String,
    templates: FeeMessageTemplates,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.isOwner) {
        val msg = if (state.phase10HindiLabels) {
            "संदेश टेम्पलेट केवल स्कूल स्वामी (Owner) ही बदल सकते हैं।"
        } else {
            "Only the School Owner can edit message templates."
        }
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val struct = state.feeStructureForSchool(schoolDocId, session)
    val sanitizedTemplates = FeeMessageTemplates(
        feeDueTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.feeDueTemplate.trim()),
        feeReceiptTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.feeReceiptTemplate.trim()),
        generalTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.generalTemplate.trim()),
        transportDueTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.transportDueTemplate.trim()),
        absentNoteTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.absentNoteTemplate.trim()),
        resultReadyTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.resultReadyTemplate.trim()),
        diaryNoteTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.diaryNoteTemplate.trim()),
        birthdayTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.birthdayTemplate.trim()),
        enquiryTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.enquiryTemplate.trim()),
        ptmTemplate = WhatsAppPrivacySanitizer.sanitizeOutgoingText(templates.ptmTemplate.trim())
    )
    saveFeeStructure(
        updatedStructure = struct.copy(messageTemplates = sanitizedTemplates),
        keepPastUnpaidDuesAtOldRates = false,
        onResult = { ok, err ->
            if (ok) {
                emitMessage(
                    if (state.phase10HindiLabels) "व्हाट्सएप संदेश टेम्पलेट सहेजे गए" else "Saved WhatsApp message templates"
                )
            } else if (!err.isNullOrBlank()) {
                emitMessage(err)
            }
            onResult(ok, err)
        }
    )
}

// =============================================================================
// PART C: COLLECT FEES, RECEIPT ISSUANCE, CANCELLATION & A5 PDFS
// =============================================================================

fun SchoolViewModel.issueFeeReceipt(
    student: StudentEntity,
    draft: FeePaymentDraftComputation,
    concessionMode: ConcessionMode,
    concessionScope: ConcessionScope,
    concessionTargetLineId: String,
    concessionInputValue: Double,
    concessionRemark: String,
    concessionGivenByName: String,
    concessionApprovedByAdminUid: String,
    concessionApprovedByAdminName: String,
    paymentMode: PaymentMode,
    note: String,
    customChargesToCatalogue: List<CustomFeeChargeDraft> = emptyList(),
    paymentDateIso: String = LeaveSubDateUtils.todayIso(),
    policySnapshot: ReceiptPolicySnapshot? = null,
    onResult: (Boolean, String?, FeeReceiptRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    val studentDocId = state.studentDocIdFor(student.id)
    if (schoolDocId.isBlank() || studentDocId.isBlank()) {
        onResult(false, "Student record is not ready.", null)
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, "View-only access: only members with Edit access to Fees can collect fees.", null)
        return
    }
    val tcIndex = com.example.domain.StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    if (!com.example.domain.StudentLifecycle.isActive(student, studentDocId = studentDocId, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
        val msg = if (state.phase10HindiLabels) {
            "${student.name} विद्यालय छोड़ चुके हैं (Left / TC)। पुरानी रसीदें देखी जा सकती हैं, पर नया शुल्क दर्ज नहीं किया जा सकता।"
        } else {
            "${student.name} has left school (Left / TC issued). Past receipts remain readable, but new fee collection is blocked."
        }
        feedbackController.showError(msg)
        onResult(false, msg, null)
        return
    }
    if (draft.validationError != null) {
        onResult(false, draft.validationError, null)
        return
    }
    if (draft.requiresAdminApprovalForConcession) {
        val isCurrentUserAdmin = state.isAdmin
        val hasAdminApproval = isCurrentUserAdmin || concessionApprovedByAdminUid.isNotBlank()
        if (!hasAdminApproval) {
            onResult(
                false,
                "Concession (${String.format(Locale.US, "%.1f", draft.effectiveConcessionPercent)}%) exceeds the limit and requires Owner approval.",
                null
            )
            return
        }
    }

    val uid = state.currentMember?.uid ?: currentUserId
    val uname = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Fee Clerk"
    val deviceNode = offlinePrefs.getOrCreateDeviceNodeCode(currentUserId)
    val existingReceiptsForSchoolSession = state.feeReceiptsForSchoolSession(schoolDocId, student.session)
    val maxObservedSeq = FeeCollectionEngine.maxObservedSequenceForNode(deviceNode, existingReceiptsForSchoolSession)
    val nextSeq = offlinePrefs.reserveNextReceiptSequence(
        orgId = orgId,
        schoolId = schoolDocId,
        session = student.session,
        deviceNodeCode = deviceNode,
        existingReceiptsMaxSeq = maxObservedSeq
    )
    val receiptNumber = FeeCollectionEngine.formatReceiptNumber(student.session, deviceNode, nextSeq)
    val receiptId = FeeReceiptRecord.makeDocId(schoolDocId, student.session, receiptNumber)

    val effectiveAdminUid = if (draft.requiresAdminApprovalForConcession) {
        concessionApprovedByAdminUid.ifBlank { if (state.isAdmin) uid else "" }
    } else {
        concessionApprovedByAdminUid
    }
    val effectiveAdminName = if (draft.requiresAdminApprovalForConcession) {
        concessionApprovedByAdminName.ifBlank { if (state.isAdmin) uname else "" }
    } else {
        concessionApprovedByAdminName
    }

    val receipt = FeeReceiptRecord(
        id = receiptId,
        schoolId = schoolDocId,
        session = student.session,
        receiptNumber = receiptNumber,
        deviceNodeCode = deviceNode,
        sequenceNo = nextSeq,
        receiptDateIso = paymentDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
        studentId = studentDocId,
        studentName = student.name,
        studentAdmNo = student.admNo,
        fatherName = student.fatherName.ifBlank { student.motherName },
        className = student.className,
        section = student.section.uppercase().ifBlank { "A" },
        rollNo = student.rollNo.coerceAtLeast(1),
        lineItems = draft.allocatedLines,
        totalBeforeConcession = draft.totalBeforeConcession,
        concessionMode = concessionMode,
        concessionScope = concessionScope,
        concessionTargetLineId = concessionTargetLineId,
        concessionInputValue = concessionInputValue,
        concessionAmount = draft.concessionAmount,
        concessionRemark = concessionRemark.trim(),
        concessionGivenByUid = if (draft.concessionAmount > 0) uid else "",
        concessionGivenByName = if (draft.concessionAmount > 0) concessionGivenByName.ifBlank { uname } else "",
        concessionApprovedByAdminUid = effectiveAdminUid,
        concessionApprovedByAdminName = effectiveAdminName,
        netPayableAmount = draft.netPayableAmount,
        amountPaid = draft.amountPaid,
        balanceDueOnReceipt = draft.balanceDueAfterPayment,
        paymentMode = paymentMode,
        paymentNote = note.trim(),
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = uid,
        receivedByName = uname,
        issuedAtMs = System.currentTimeMillis(),
        policySnapshot = policySnapshot
    )

    val newCatalogueItems = customChargesToCatalogue
        .filter { it.addToCatalogue && it.name.isNotBlank() && it.amount > 0 }
        .map { cc ->
            OptionalFeeCatalogueItem(
                id = "cat_${StableDocId.sanitizeSegment(cc.name).lowercase(Locale.US)}_${UUID.randomUUID().toString().take(4)}",
                name = cc.name.trim(),
                price = cc.amount
            )
        }
    val currentStructure = state.feeStructureForSchool(schoolDocId, student.session)
    val structureExistsInCloud = state.feeStructures.any {
        it.schoolId == schoolDocId && it.session.equals(student.session, ignoreCase = true)
    }

    viewModelScope.launch {
        val res = feesRepo.issueFeeReceipt(
            orgId = orgId,
            receipt = receipt,
            newCatalogueItemsToSave = newCatalogueItems,
            existingStructure = currentStructure,
            structureExistsInCloud = structureExistsInCloud
        )
        res.onSuccess { finalized ->
            val patchedState = uiState.value.copy(
                feeReceipts = uiState.value.feeReceipts.filterNot { it.id == finalized.id } + finalized
            )
            scheduleChildSummarySyncForStudent(
                student = student,
                studentDocId = studentDocId,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.FEES,
                stateOverride = patchedState
            )
            emitMessage("Issued Receipt ${finalized.receiptNumber} (Rs. ${finalized.amountPaid})")
            onResult(true, null, finalized)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to issue fee receipt."), null)
        }
    }
}

fun SchoolViewModel.cancelFeeReceipt(
    receipt: FeeReceiptRecord,
    cancelReason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, receipt.schoolId) && !state.canEditFees) {
        onResult(false, "View-only access: you do not have permission to cancel fee receipts.")
        return
    }
    if (receipt.isCancelled) {
        onResult(false, "Receipt ${receipt.receiptNumber} is already cancelled.")
        return
    }
    if (cancelReason.trim().isBlank()) {
        onResult(false, "A cancellation reason is mandatory.")
        return
    }

    viewModelScope.launch {
        feesRepo.cancelFeeReceipt(
            orgId = orgId,
            receipt = receipt,
            cancelReason = cancelReason.trim()
        ).onSuccess {
            val patchedState = uiState.value.copy(
                feeReceipts = uiState.value.feeReceipts.map { r ->
                    if (r.id == receipt.id) r.copy(status = com.example.domain.FeeReceiptStatus.CANCELLED) else r
                }
            )
            scheduleChildSummarySyncForStudentDocId(
                studentDocId = receipt.studentId,
                schoolDocId = receipt.schoolId,
                trigger = com.example.domain.ChildSummaryTrigger.FEES,
                stateOverride = patchedState
            )
            emitMessage("Cancelled Receipt ${receipt.receiptNumber}. Cells are due again.")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to cancel receipt."))
        }
    }
}

fun SchoolViewModel.generateFeeReceiptPdfPreview(
    receipt: FeeReceiptRecord,
    printSignaturesOverride: Boolean? = null
) {
    val docDate = receipt.receiptDateIso.ifBlank { LeaveSubDateUtils.todayIso() }
    launchSignedDocumentPdfJob(
        requiredModules = arrayOf(ModuleKey.SIGNATURE),
        title = "Fee Receipt • ${receipt.receiptNumber}",
        sizeLabel = "A5 Portrait",
        onTogglePrintSignatures = { enabled ->
            generateFeeReceiptPdfPreview(receipt, printSignaturesOverride = enabled)
        },
        resolveSignatureSummary = { state ->
            val schoolDocId = receipt.schoolId.ifBlank { state.activeSchoolDocId }
            state.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.FEE_RECEIPT,
                documentDateIso = docDate,
                schoolDocId = schoolDocId,
                className = receipt.className,
                section = receipt.section,
                printEnabledOverride = printSignaturesOverride,
                decodeBitmaps = false
            )
        }
    ) { state ->
        val schoolDocId = receipt.schoolId.ifBlank { state.activeSchoolDocId }
        val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
        val resolvedSigs = state.resolveDocumentSignaturesForPrint(
            documentType = SignatureDocumentType.FEE_RECEIPT,
            documentDateIso = docDate,
            schoolDocId = schoolDocId,
            className = receipt.className,
            section = receipt.section,
            printEnabledOverride = printSignaturesOverride,
            decodeBitmaps = true
        )
        val bundle = FeeReceiptPdfBundle(
            school = school,
            receipt = receipt,
            signatures = resolvedSigs
        )
        FeeAndStudentPdfGenerator.generateFeeReceiptPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateStudentDuesSlipPdfPreview(student: StudentEntity) {
    val state = uiState.value
    val school = state.schoolById(student.schoolId) ?: state.activeSchool
    val account = state.computeStudentFeeAccount(student)
    val breakdowns = account.allCells
        .filter { it.remainingDue > 0 }
        .map { cell ->
            StudentDueCellBreakdown(
                monthCode = cell.monthCode,
                headType = cell.headType,
                label = cell.label,
                dueAmount = cell.remainingDue
            )
        }
    val uname = state.currentMember?.name?.ifBlank { state.currentMember.email }.orEmpty()
    val bundle = StudentDuesSlipPdfBundle(
        school = school,
        session = student.session,
        slipDateIso = LeaveSubDateUtils.todayIso(),
        student = student,
        dueBreakdowns = breakdowns,
        totalDueAmount = account.totalRemainingDue,
        preparedByName = uname
    )
    launchDocumentPdfJob(
        title = "Dues Slip • ${student.name}",
        sizeLabel = "A5 Portrait"
    ) {
        FeeAndStudentPdfGenerator.generateStudentDuesSlipPdf(appContext, bundle)
    }
}

// =============================================================================
// PART D & PART D2: REPORTS, CSV EXPORT, SEND QUEUE & NOTICES
// =============================================================================

fun SchoolViewModel.generateDayCollectionRegisterPdfPreview(
    schoolDocId: String,
    startDateIso: String,
    endDateIso: String
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val summary = FeeReportsAndQueueEngine.buildDayCollectionRegister(
        receipts = state.feeReceipts,
        schoolId = schoolDocId,
        session = state.filter.session,
        startDateIso = startDateIso,
        endDateIso = endDateIso
    )
    val bundle = DayCollectionPdfBundle(
        school = school,
        session = state.filter.session,
        summary = summary
    )
    launchDocumentPdfJob(
        title = "Day Collection • $startDateIso to $endDateIso",
        sizeLabel = "A4 Portrait"
    ) {
        FeeAndStudentPdfGenerator.generateDayCollectionPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateDuesListPdfPreview(
    schoolDocId: String,
    classNameFilter: String?,
    sectionFilter: String?,
    monthCodeFilter: String?,
    headTypeFilter: FeeHeadType?
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val struct = state.feeStructureForSchool(schoolDocId, state.filter.session)
    val studentsWithDocIds = state.allStudents
        .filter { it.schoolId == schLongId && it.session.equals(state.filter.session, ignoreCase = true) }
        .mapNotNull { st ->
            val docId = state.studentDocIdFor(st.id)
            if (docId.isBlank()) null else docId to st
        }
    val overridesMap = state.studentFeeOverrides
        .filter { it.schoolId == schoolDocId && it.session.equals(state.filter.session, ignoreCase = true) }
        .associateBy { it.studentId }

    val policy = state.feePolicyForSchool(schoolDocId)
    val calendar = state.calendarForSchool(schoolDocId, state.filter.session)
    val todayIso = LeaveSubDateUtils.todayIso()
    val rows = FeeReportsAndQueueEngine.buildDuesList(
        studentsWithDocIds = studentsWithDocIds,
        schoolDocId = schoolDocId,
        schoolName = school.name,
        structure = struct,
        overridesByStudentDocId = overridesMap,
        receipts = state.feeReceipts,
        classNameFilter = classNameFilter,
        sectionFilter = sectionFilter,
        monthFilter = monthCodeFilter,
        feeHeadFilter = headTypeFilter,
        policy = policy,
        todayIso = todayIso,
        schoolCalendar = calendar
    )
    val filterTitle = buildList {
        if (!classNameFilter.isNullOrBlank()) add("Class $classNameFilter") else add("All Classes")
        if (!sectionFilter.isNullOrBlank()) add("Sec $sectionFilter")
        if (!monthCodeFilter.isNullOrBlank()) add("Month $monthCodeFilter")
        if (headTypeFilter != null) add(headTypeFilter.label)
    }.joinToString(" • ")

    val bundle = DuesListPdfBundle(
        school = school,
        session = state.filter.session,
        filterTitle = filterTitle,
        asOfDateIso = LeaveSubDateUtils.todayIso(),
        rows = rows
    )
    launchDocumentPdfJob(
        title = "Fee Dues List • $filterTitle",
        sizeLabel = "A4 Portrait"
    ) {
        FeeAndStudentPdfGenerator.generateDuesListPdf(appContext, bundle)
    }
}

fun SchoolViewModel.exportDuesListCsvToUri(
    destinationUri: Uri,
    schoolDocId: String,
    classNameFilter: String?,
    sectionFilter: String?,
    monthCodeFilter: String?,
    headTypeFilter: FeeHeadType?
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val struct = state.feeStructureForSchool(schoolDocId, state.filter.session)
    val studentsWithDocIds = state.allStudents
        .filter { it.schoolId == schLongId && it.session.equals(state.filter.session, ignoreCase = true) }
        .mapNotNull { st ->
            val docId = state.studentDocIdFor(st.id)
            if (docId.isBlank()) null else docId to st
        }
    val overridesMap = state.studentFeeOverrides
        .filter { it.schoolId == schoolDocId && it.session.equals(state.filter.session, ignoreCase = true) }
        .associateBy { it.studentId }

    val policy = state.feePolicyForSchool(schoolDocId)
    val calendar = state.calendarForSchool(schoolDocId, state.filter.session)
    val todayIso = LeaveSubDateUtils.todayIso()
    val rows = FeeReportsAndQueueEngine.buildDuesList(
        studentsWithDocIds = studentsWithDocIds,
        schoolDocId = schoolDocId,
        schoolName = school.name,
        structure = struct,
        overridesByStudentDocId = overridesMap,
        receipts = state.feeReceipts,
        classNameFilter = classNameFilter,
        sectionFilter = sectionFilter,
        monthFilter = monthCodeFilter,
        feeHeadFilter = headTypeFilter,
        policy = policy,
        todayIso = todayIso,
        schoolCalendar = calendar
    )
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            val csv = FeeReportsAndQueueEngine.buildDuesListCsv(rows, state.filter.session)
            PdfExportHelper.writeTextToUri(appContext, csv, destinationUri)
        }
        emitMessage(if (ok) "Exported Dues List CSV (${rows.size} student(s))" else "Failed to export Dues List CSV")
    }
}

fun SchoolViewModel.generateConcessionReportPdfPreview(
    schoolDocId: String,
    startDateIso: String? = null,
    endDateIso: String? = null
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val rows = FeeReportsAndQueueEngine.buildConcessionReport(
        receipts = state.feeReceipts,
        schoolId = schoolDocId,
        session = state.filter.session,
        startDateIso = startDateIso,
        endDateIso = endDateIso
    )
    val bundle = ConcessionReportPdfBundle(
        school = school,
        session = state.filter.session,
        filterTitle = "All Concessions",
        rows = rows
    )
    launchDocumentPdfJob(
        title = "Concession Report • ${school.name}",
        sizeLabel = "A4 Portrait"
    ) {
        FeeAndStudentPdfGenerator.generateConcessionReportPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateOptionalSalesReportPdfPreview(
    schoolDocId: String,
    startDateIso: String? = null,
    endDateIso: String? = null
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val rows = FeeReportsAndQueueEngine.buildOptionalItemSalesReport(
        receipts = state.feeReceipts,
        schoolId = schoolDocId,
        session = state.filter.session,
        startDateIso = startDateIso,
        endDateIso = endDateIso
    )
    val bundle = OptionalSalesPdfBundle(
        school = school,
        session = state.filter.session,
        filterTitle = "Optional-Item & Custom Sales",
        rows = rows
    )
    launchDocumentPdfJob(
        title = "Optional-Item Sales • ${school.name}",
        sizeLabel = "A4 Portrait"
    ) {
        FeeAndStudentPdfGenerator.generateOptionalSalesPdf(appContext, bundle)
    }
}

fun SchoolViewModel.markFeeQueueMessageSent(
    schoolDocId: String,
    studentDocId: String,
    studentName: String,
    className: String,
    section: String,
    guardianName: String,
    guardianMobileE164: String,
    messageType: FeeMessageType,
    contextKey: String,
    messageText: String,
    channel: String = "WHATSAPP",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, "You do not have permission to mark messages as sent.")
        return
    }
    val uid = state.currentMember?.uid ?: currentUserId
    val uname = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val cleanStudentName = studentName.trim().ifBlank { "Student" }.take(120)
    val maskedMobile = WhatsAppPhoneNormalizer.maskMobileForLog(guardianMobileE164).take(24)
    val sanitizedLogText = WhatsAppPrivacySanitizer.maskSensitiveForLog(messageText).ifBlank { "WhatsApp message" }.take(600)
    val cleanContext = contextKey.trim().ifBlank { "${messageType.wireValue}|${LeaveSubDateUtils.todayIso()}" }.take(80)
    val logId = FeeMessageSentLog.makeDeterministicId(
        schoolId = schoolDocId,
        session = state.filter.session,
        studentDocId = studentDocId,
        messageType = messageType,
        contextKey = cleanContext
    )
    val log = FeeMessageSentLog(
        id = logId,
        schoolId = schoolDocId,
        session = state.filter.session,
        studentId = studentDocId,
        studentName = cleanStudentName,
        className = className.trim().take(10),
        section = section.trim().take(10),
        guardianName = guardianName.trim().take(120),
        normalizedMobile = maskedMobile,
        messageType = messageType,
        contextKey = cleanContext,
        messageText = sanitizedLogText,
        channel = channel,
        sentByUid = uid,
        sentByName = uname.take(120),
        sentAtMs = System.currentTimeMillis()
    )
    viewModelScope.launch {
        feesRepo.markMessageSent(orgId, log)
            .onSuccess {
                emitMessage(
                    if (state.phase10HindiLabels) "$cleanStudentName के लिए भेजा गया दर्ज हुआ"
                    else "Marked sent for $cleanStudentName"
                )
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Unable to save sent log.")
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.logWhatsAppMessageSent(
    schoolDocId: String,
    studentDocId: String,
    studentName: String,
    className: String,
    section: String,
    guardianName: String,
    rawMobile: String,
    messageType: WhatsAppMessageType,
    contextDetail: String,
    messageText: String,
    channel: String = "WHATSAPP",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val targetSchoolDocId = schoolDocId.ifBlank { state.activeSchoolDocId }
    val cleanStudentName = studentName.trim().ifBlank { "Student" }.take(120)
    val contextKey = messageType.buildContextKey(contextDetail)
    val canPersistToFeeSentLogs = targetSchoolDocId.isNotBlank() &&
        studentDocId.isNotBlank() &&
        (FeeAccessEvaluator.canEditFees(state.accessProfile, targetSchoolDocId) || state.canEditFees)

    if (!canPersistToFeeSentLogs) {
        emitMessage(
            if (state.phase10HindiLabels) "$cleanStudentName के लिए व्हाट्सएप संदेश पूर्ण"
            else "WhatsApp send confirmed for $cleanStudentName"
        )
        onResult(true, null)
        return
    }
    markFeeQueueMessageSent(
        schoolDocId = targetSchoolDocId,
        studentDocId = studentDocId,
        studentName = cleanStudentName,
        className = className,
        section = section,
        guardianName = guardianName,
        guardianMobileE164 = rawMobile,
        messageType = messageType.wireFeeType,
        contextKey = contextKey,
        messageText = messageText,
        channel = channel,
        onResult = onResult
    )
}

fun SchoolViewModel.saveSchoolNotice(
    schoolDocId: String,
    title: String,
    bodyText: String,
    noticeDateIso: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) &&
        !FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, schoolDocId) &&
        !state.canEditFees
    ) {
        onResult(false, "You do not have permission to save notices.")
        return
    }
    viewModelScope.launch {
        feesRepo.saveSchoolNotice(
            orgId = orgId,
            schoolId = schoolDocId,
            title = title,
            bodyText = bodyText,
            noticeDateIso = noticeDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() }
        ).onSuccess { notice ->
            val patchedState = uiState.value.copy(
                schoolNotices = uiState.value.schoolNotices.filterNot { it.id == notice.id } + notice
            )
            scheduleChildSummarySyncForSchool(
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.NOTICE,
                stateOverride = patchedState
            )
            emitMessage("Saved notice '${notice.title}'")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to save notice."))
        }
    }
}

fun SchoolViewModel.deleteSchoolNotice(
    noticeId: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val existingNotice = uiState.value.schoolNotices.firstOrNull { it.id == noticeId }
    val targetSchoolDocId = existingNotice?.schoolId?.ifBlank { uiState.value.activeSchoolDocId }
        ?: uiState.value.activeSchoolDocId
    viewModelScope.launch {
        feesRepo.deleteSchoolNotice(orgId, noticeId)
            .onSuccess {
                if (targetSchoolDocId.isNotBlank()) {
                    val patchedState = uiState.value.copy(
                        schoolNotices = uiState.value.schoolNotices.filterNot { it.id == noticeId }
                    )
                    scheduleChildSummarySyncForSchool(
                        schoolDocId = targetSchoolDocId,
                        trigger = com.example.domain.ChildSummaryTrigger.NOTICE,
                        stateOverride = patchedState
                    )
                }
                emitMessage("Deleted notice")
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(false, friendlyFirestoreErrorMessage(err, "Unable to delete notice."))
            }
    }
}

internal fun SchoolViewModel.launchDocumentPdfJob(
    title: String,
    sizeLabel: String,
    supportsSignatureToggle: Boolean = false,
    printSignaturesEnabled: Boolean = true,
    signatureSummaryLine: String = "",
    onTogglePrintSignatures: ((Boolean) -> Unit)? = null,
    generator: () -> File
) {
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = "Generating $sizeLabel PDF…",
        isLandscape = false,
        supportsSignatureToggle = supportsSignatureToggle,
        printSignaturesEnabled = printSignaturesEnabled,
        signatureSummaryLine = signatureSummaryLine,
        onTogglePrintSignatures = onTogglePrintSignatures
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = generator()
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = "Ready ($totalPages page(s), $sizeLabel)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview,
                supportsSignatureToggle = supportsSignatureToggle,
                printSignaturesEnabled = printSignaturesEnabled,
                signatureSummaryLine = signatureSummaryLine,
                onTogglePrintSignatures = onTogglePrintSignatures
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate PDF"
            )
        }
    }
}

internal fun SchoolViewModel.launchSignedDocumentPdfJob(
    requiredModules: Array<ModuleKey>,
    title: String,
    sizeLabel: String,
    onTogglePrintSignatures: ((Boolean) -> Unit)? = null,
    resolveSignatureSummary: (SchoolUiState) -> com.example.domain.ResolvedDocumentSignatures,
    generator: (SchoolUiState) -> File
) {
    val initialState = uiState.value
    val initialSigSummary = resolveSignatureSummary(initialState)
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = "Generating $sizeLabel PDF…",
        isLandscape = false,
        supportsSignatureToggle = true,
        printSignaturesEnabled = initialSigSummary.printEnabled,
        signatureSummaryLine = initialSigSummary.summaryLine(initialState.phase10HindiLabels),
        onTogglePrintSignatures = onTogglePrintSignatures
    )
    viewModelScope.launch {
        withModuleDemandAndReady(*requiredModules) {
            val freshState = uiState.value
            val sigSummary = resolveSignatureSummary(freshState)
            val summaryLine = sigSummary.summaryLine(freshState.phase10HindiLabels)
            _timetablePdfState.value = _timetablePdfState.value.copy(
                printSignaturesEnabled = sigSummary.printEnabled,
                signatureSummaryLine = summaryLine
            )
            runCatching {
                withContext(Dispatchers.IO) {
                    val file = generator(freshState)
                    val totalPages = PdfExportHelper.countPdfPages(file)
                    val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                    Triple(file, totalPages, preview)
                }
            }.onSuccess { (file, totalPages, preview) ->
                _timetablePdfState.value = _timetablePdfState.value.copy(
                    isGenerating = false,
                    statusLabel = "Ready ($totalPages page(s), $sizeLabel)",
                    generatedFile = file,
                    totalPages = totalPages,
                    previewPages = preview,
                    supportsSignatureToggle = true,
                    printSignaturesEnabled = sigSummary.printEnabled,
                    signatureSummaryLine = summaryLine,
                    onTogglePrintSignatures = onTogglePrintSignatures
                )
            }.onFailure { err ->
                _timetablePdfState.value = _timetablePdfState.value.copy(
                    isGenerating = false,
                    error = err.message ?: "Failed to generate PDF"
                )
            }
        }
    }
}
