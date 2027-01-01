package com.example.ui
import com.example.domain.i18n.suiteUiStr

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.StableDocId
import com.example.data.cloud.SuiteHardeningFlags
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.CustomFeeChargeDraft
import com.example.domain.DocumentVerifyEngine
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeMessageSentLog
import com.example.domain.FeeMessageType
import com.example.domain.FeePaymentDraftComputation
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.PaymentMode
import com.example.domain.ReceiptPolicySnapshot
import com.example.domain.SignatureDocumentType
import com.example.domain.StudentDueCellBreakdown
import com.example.domain.SuiteHardeningRuntime
import com.example.domain.VerifyDocType
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.domain.WhatsAppPrivacySanitizer
import com.example.ui.design.formatIndianRupees
import com.example.util.ConcessionReportPdfBundle
import com.example.util.DayCollectionPdfBundle
import com.example.util.DuesListPdfBundle
import com.example.util.FeeAndStudentPdfGenerator
import com.example.util.FeeReceiptPdfBundle
import com.example.util.OfficialCircularPdfBundle
import com.example.util.OfficialCircularPdfGenerator
import com.example.util.OptionalSalesPdfBundle
import com.example.util.PdfExportHelper
import com.example.util.StudentDuesSlipPdfBundle
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "छात्र रिकॉर्ड तैयार नहीं है।", "Student record is not ready."), null)
        return
    }
    if (!FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId) && !state.canEditFees) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "केवल देखने की अनुमति: शुल्क केवल संपादन अनुमति वाले सदस्य ले सकते हैं।", "View-only access: only members with Edit access to Fees can collect fees."), null)
        return
    }
    val tcIndex = com.example.domain.StudentLifecycle.buildTcIssuedIndex(state.schoolCertificates)
    if (!com.example.domain.StudentLifecycle.isActive(student, studentDocId = studentDocId, tcIndex = tcIndex, schoolDocId = schoolDocId)) {
        val msg = if (state.phase10HindiLabels) {
            "${student.name} विद्यालय छोड़ चुके हैं। पुरानी रसीदें देखी जा सकती हैं, पर नया शुल्क दर्ज नहीं किया जा सकता।"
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
    val feeActionKey = "fee_collect_$studentDocId"
    val useFeeGuard = SuiteHardeningFlags.isEnabled()
    if (useFeeGuard && !SuiteHardeningRuntime.actionGuard.tryAcquire(feeActionKey)) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "प्रविष्टि पहले से चल रही है। कृपया प्रतीक्षा करें।", "Submission already in progress. Please wait."), null)
        return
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
            if (useFeeGuard) SuiteHardeningRuntime.actionGuard.markFinished(feeActionKey)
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
            onResult(true, null, finalized)
        }.onFailure { err ->
            if (useFeeGuard) SuiteHardeningRuntime.actionGuard.releaseImmediately(feeActionKey)
            onResult(false, friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "शुल्क रसीद जारी नहीं हो सकी।", "Unable to issue fee receipt.")), null)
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "केवल देखने की अनुमति: आपको शुल्क रसीद रद्द करने की अनुमति नहीं है।", "View-only access: you do not have permission to cancel fee receipts."))
        return
    }
    if (receipt.isCancelled) {
        onResult(false, p10Fmt(uiState.value.phase10HindiLabels, "रसीद {0} पहले से रद्द है।", "Receipt {0} is already cancelled.", receipt.receiptNumber))
        return
    }
    if (cancelReason.trim().isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "रद्द करने का कारण अनिवार्य है।", "A cancellation reason is mandatory."))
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
            emitMessage(
                p10Fmt(
                    uiState.value.phase10HindiLabels,
                    "रसीद {0} रद्द हुई। शुल्क फिर से बकाया हैं।",
                    "Cancelled Receipt {0}. Cells are due again.",
                    receipt.receiptNumber
                )
            )
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "रसीद रद्द नहीं हो सकी।", "Unable to cancel receipt.")))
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
        val rcpVerifyCode = DocumentVerifyEngine.computeVerifyCode(
            orgId = state.activeOrg?.id.orEmpty(),
            schoolDocId = schoolDocId,
            docType = VerifyDocType.FEE_RECEIPT,
            referenceNumber = receipt.receiptNumber,
            admNo = receipt.studentAdmNo,
            amountRupees = receipt.amountPaid
        )
        val bundle = FeeReceiptPdfBundle(
            school = school,
            receipt = receipt,
            signatures = resolvedSigs,
            verifyCode = rcpVerifyCode
        )
        FeeAndStudentPdfGenerator.generateFeeReceiptPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateStudentDuesSlipPdfPreview(student: StudentEntity) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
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
    val orgId = state.activeOrg?.id.orEmpty()
    val upiCfg = if (com.example.data.cloud.LaunchSuiteFeatureFlags.isUpiSlipQrEnabled()) {
        offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId).takeIf { it.isValidForQr }
    } else {
        null
    }
    val slipDate = LeaveSubDateUtils.todayIso()
    val duesVerifyCode = DocumentVerifyEngine.computeVerifyCode(
        orgId = orgId,
        schoolDocId = schoolDocId,
        docType = VerifyDocType.DUES_SLIP,
        referenceNumber = "${student.session}-${student.admNo}",
        admNo = student.admNo,
        amountRupees = account.totalRemainingDue
    )
    val bundle = StudentDuesSlipPdfBundle(
        school = school,
        session = student.session,
        slipDateIso = slipDate,
        student = student,
        dueBreakdowns = breakdowns,
        totalDueAmount = account.totalRemainingDue,
        preparedByName = uname,
        upiConfig = upiCfg,
        verifyCode = duesVerifyCode
    )
    launchDocumentPdfJob(
        title = "Dues Slip • ${student.name}",
        sizeLabel = "A5 Portrait"
    ) {
        FeeAndStudentPdfGenerator.generateStudentDuesSlipPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateOfficialCircularPdfPreview(
    schoolDocId: String,
    title: String,
    body: String,
    noticeDateIso: String,
    meetingUrl: String = "",
    printSignaturesOverride: Boolean? = null
) {
    val docDate = noticeDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() }
    val isHi = uiState.value.phase10HindiLabels
    launchSignedDocumentPdfJob(
        requiredModules = arrayOf(ModuleKey.SIGNATURE),
        title = title.trim().ifBlank { suiteUiStr(isHi, "विद्यालय सूचना", "School Circular") },
        sizeLabel = "A4 Portrait",
        onTogglePrintSignatures = { enabled ->
            generateOfficialCircularPdfPreview(
                schoolDocId = schoolDocId,
                title = title,
                body = body,
                noticeDateIso = noticeDateIso,
                meetingUrl = meetingUrl,
                printSignaturesOverride = enabled
            )
        },
        resolveSignatureSummary = { currentState ->
            currentState.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.CERTIFICATE_GENERAL,
                documentDateIso = docDate,
                schoolDocId = schoolDocId,
                className = "",
                section = "",
                printEnabledOverride = printSignaturesOverride,
                decodeBitmaps = false
            )
        }
    ) { currentState ->
        val school = currentState.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: currentState.activeSchool
        val resolvedSigs = currentState.resolveDocumentSignaturesForPrint(
            documentType = SignatureDocumentType.CERTIFICATE_GENERAL,
            documentDateIso = docDate,
            schoolDocId = schoolDocId,
            className = "",
            section = "",
            printEnabledOverride = printSignaturesOverride,
            decodeBitmaps = true
        )
        OfficialCircularPdfGenerator.generate(
            context = appContext,
            bundle = OfficialCircularPdfBundle(
                school = school,
                title = title,
                body = body,
                noticeDateIso = docDate,
                meetingUrl = meetingUrl,
                isHindi = currentState.phase10HindiLabels,
                signatures = resolvedSigs
            )
        )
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको संदेश को भेजा गया चिह्नित करने की अनुमति नहीं है।", "You do not have permission to mark messages as sent."))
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
                    p10Fmt(
                        state.phase10HindiLabels,
                        "{0} के लिए भेजा गया दर्ज हुआ",
                        "Marked sent for {0}",
                        cleanStudentName
                    )
                )
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(
                    err,
                    p10Label(state.phase10HindiLabels, "संदेश लॉग सहेजा नहीं जा सका।", "Unable to save sent log.")
                )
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
            p10Fmt(
                state.phase10HindiLabels,
                "{0} के लिए व्हाट्सएप संदेश पूर्ण",
                "WhatsApp send confirmed for {0}",
                cleanStudentName
            )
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको सूचनाएँ सहेजने की अनुमति नहीं है।", "You do not have permission to save notices."))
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
            emitMessage(
                p10Fmt(
                    uiState.value.phase10HindiLabels,
                    "सूचना '{0}' सेव हो गई।",
                    "Saved notice '{0}'",
                    notice.title
                )
            )
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "सूचना सहेजी नहीं जा सकी।", "Unable to save notice.")))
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
                emitMessage(p10Label(uiState.value.phase10HindiLabels, "सूचना हटाई गई।", "Deleted notice"))
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(false, friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "सूचना हटाई नहीं जा सकी।", "Unable to delete notice.")))
            }
    }
}
