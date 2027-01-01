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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "स्कूल नहीं मिला।", "School not found."))
        return
    }
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, rec.docId) && !state.canEditStudentRegister) {
        onResult(false, p10Fmt(uiState.value.phase10HindiLabels, "आपको {0} का छात्र रजिस्टर संपादित करने की अनुमति नहीं है।", "You do not have permission to edit the Student Register for {0}.", rec.name))
        return
    }
    val cleanCls = newClassName.trim()
    val cleanSec = newSection.trim().uppercase().ifBlank { "A" }
    if (cleanCls.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कृपया मान्य कक्षा चुनें।", "Please select a valid class."))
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
            emitMessage(
                p10Fmt(
                    uiState.value.phase10HindiLabels,
                    "{0} को कक्षा {1}-{2} (रोल {3}) में भेजा गया।",
                    "Moved {0} to {1}-{2} (Roll {3})",
                    student.name,
                    updated.className,
                    cleanSec,
                    updated.rollNo
                )
            )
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "स्कूल नहीं मिला।", "School not found."))
        return
    }
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, rec.docId) && !state.canEditStudentRegister) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको भाई-बहन लिंक करने की अनुमति नहीं है।", "You do not have permission to link siblings."))
        return
    }
    val targetIds = (siblingStudentIds + primaryStudent.id).distinct()
    val (groupId, allTargets) = FeeSiblingGroupEngine.computeLinkUpdates(
        allSchoolStudents = state.allStudents.filter { it.schoolId == primaryStudent.schoolId },
        targetStudentIds = targetIds
    )
    if (allTargets.size < 2 || groupId.isBlank()) {
        onResult(false, p10Fmt(uiState.value.phase10HindiLabels, "{0} के साथ लिंक करने के लिए कम से कम एक भाई-बहन चुनें।", "Select at least one sibling to link with {0}.", primaryStudent.name))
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
                firstErr = friendlyFirestoreErrorMessage(res.exceptionOrNull() ?: Exception(), p10Label(uiState.value.phase10HindiLabels, "भाई-बहन लिंक नहीं हो सके।", "Failed to link sibling."))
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
            emitMessage(
                p10Fmt(
                    uiState.value.phase10HindiLabels,
                    "{0} भाई-बहनों को परिवार समूह {1} से जोड़ा गया।",
                    "Linked {0} siblings under family group {1}",
                    allTargets.size,
                    groupId
                )
            )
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "स्कूल नहीं मिला।", "School not found."))
        return
    }
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, rec.docId) && !state.canEditStudentRegister) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको भाई-बहन लिंक अपडेट करने की अनुमति नहीं है।", "You do not have permission to update sibling links."))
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
                firstErr = friendlyFirestoreErrorMessage(res.exceptionOrNull() ?: Exception(), p10Label(uiState.value.phase10HindiLabels, "भाई-बहन लिंक हटाया नहीं जा सका।", "Failed to unlink sibling."))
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
    val hi = currentState.phase10HindiLabels
    if (!currentState.isOwner) {
        emitMessage(p10Label(hi, "केवल स्कूल ओनर आईडी कार्ड पीडीएफ बना या प्रिंट कर सकते हैं।", "Only the School Owner can generate or print ID cards."))
        return
    }
    if (students.isEmpty()) {
        emitMessage(p10Label(hi, "आईडी कार्ड के लिए कोई छात्र नहीं चुना गया।", "No students selected for ID cards."))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कोई सक्रिय स्कूल चयनित नहीं है।", "No active school selected."))
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको शुल्क संरचना संपादित करने की अनुमति नहीं है।", "You do not have permission to edit the fee structure."))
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
            emitMessage(
                p10Fmt(
                    uiState.value.phase10HindiLabels,
                    "सत्र {0} की शुल्क संरचना सेव हो गई।",
                    "Saved Fee Structure for {0}",
                    updatedStructure.session
                )
            )
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "शुल्क संरचना सहेजी नहीं जा सकी।", "Unable to save fee structure.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "छात्र रिकॉर्ड अभी सिंक नहीं हुआ है।", "Student record is not synced yet."))
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको छात्र शुल्क ओवरराइड करने की अनुमति नहीं है।", "You do not have permission to override student fees."))
        return
    }
    if (overrideAmountRs < 0) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "ओवरराइड राशि ऋणात्मक नहीं हो सकती।", "Override amount cannot be negative."))
        return
    }
    if (remark.trim().isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "छात्र शुल्क ओवरराइड के लिए टिप्पणी आवश्यक है।", "A remark is required for a student fee override."))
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
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} के लिए शुल्क बदलाव सेव हो गया।", "Saved fee override for {0}", student.name))
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(false, friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "शुल्क बदलाव सेव नहीं हो सका।", "Unable to save fee override.")))
            }
    }
}

fun SchoolViewModel.deleteStudentFeeOverride(
    overrideRecord: StudentFeeOverride,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, overrideRecord.schoolId) && !state.canEditFees) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको शुल्क ओवरराइड हटाने की अनुमति नहीं है।", "You do not have permission to remove fee overrides."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} का शुल्क बदलाव हटाया गया।", "Removed fee override for {0}", overrideRecord.studentName))
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "शुल्क बदलाव हटाया नहीं जा सका।", "Unable to remove fee override.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कोई सक्रिय स्कूल चयनित नहीं है।", "No active school selected."))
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
        val msg = p10Label(state.phase10HindiLabels, firstBlocking.messageHi, firstBlocking.messageEn)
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
                p10Fmt(
                    state.phase10HindiLabels,
                    "फ़ीस नियम सहेजे गए (संस्करण {0})",
                    "Saved Fee Rules (Revision {0})",
                    nextRevision
                )
            )
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(
                err,
                p10Label(state.phase10HindiLabels, "फ़ीस नियम सहेजे नहीं जा सके।", "Unable to save fee rules.")
            )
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
        onResult(false, p10Label(state.phase10HindiLabels, "छात्र रिकॉर्ड अभी सिंक नहीं हुआ है।", "Student record is not synced yet."))
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, p10Label(state.phase10HindiLabels, "छात्र फ़ीस नियम अपडेट करने की अनुमति नहीं है।", "You do not have permission to update student fee assignments."))
        return
    }
    val existing = state.feeOverrideForStudent(studentDocId, schoolDocId, student.session)
    val nextConcessionId = concessionTypeId?.trim() ?: existing?.concessionTypeId.orEmpty()
    val nextInstallmentId = installmentPlanId?.trim() ?: existing?.installmentPlanId.orEmpty()
    val effectiveRemark = remark.trim()
        .ifBlank { existing?.remark?.trim().orEmpty() }
        .ifBlank {
            p10Label(state.phase10HindiLabels, "छात्र फ़ीस नियम असाइनमेंट", "Student fee rule assignment")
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
                    p10Fmt(
                        state.phase10HindiLabels,
                        "{0} के फ़ीस नियम सहेजे गए",
                        "Updated fee rules for {0}",
                        student.name
                    )
                )
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(
                    false,
                    friendlyFirestoreErrorMessage(
                        err,
                        p10Label(state.phase10HindiLabels, "छात्र फ़ीस नियम अपडेट नहीं हो सके।", "Unable to update student fee assignments.")
                    )
                )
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
        val msg = p10Label(
            state.phase10HindiLabels,
            "संदेश टेम्पलेट केवल स्कूल स्वामी ही बदल सकते हैं।",
            "Only the School Owner can edit message templates."
        )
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
                    p10Label(state.phase10HindiLabels, "व्हाट्सएप संदेश टेम्पलेट सहेजे गए", "Saved WhatsApp message templates")
                )
            } else if (!err.isNullOrBlank()) {
                emitMessage(err)
            }
            onResult(ok, err)
        }
    )
}


internal fun SchoolViewModel.launchDocumentPdfJob(
    title: String,
    sizeLabel: String,
    supportsSignatureToggle: Boolean = false,
    printSignaturesEnabled: Boolean = true,
    signatureSummaryLine: String = "",
    onTogglePrintSignatures: ((Boolean) -> Unit)? = null,
    isLandscape: Boolean = false,
    generator: () -> File
) {
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = "Generating $sizeLabel PDF…",
        isLandscape = isLandscape,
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
