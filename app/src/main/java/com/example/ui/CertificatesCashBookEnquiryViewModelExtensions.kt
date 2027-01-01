package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.AdmissionEnquiryEngine
import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.CashBookDayClosingRecord
import com.example.domain.CashBookDaySummary
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookMonthSummary
import com.example.domain.CashBookSettingsConfig
import com.example.domain.CertificateEngine
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.EnquirySettingsConfig
import com.example.domain.EnquiryStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.PaymentMode
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SignatureDocumentType
import com.example.ui.design.formatIndianRupees
import com.example.util.CashBookCategoryExpensePdfBundle
import com.example.util.CashBookDayBookPdfBundle
import com.example.util.CashBookMonthSummaryPdfBundle
import com.example.util.CertificatePdfBundle
import com.example.util.CertificatesAndCashBookPdfGenerator
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch

// =============================================================================
// VIEWMODEL EXTENSIONS: CERTIFICATES, CASH BOOK, ADMISSION ENQUIRY
// =============================================================================

fun SchoolViewModel.toggleHindiLabels() {
    val next = !_phase10HindiLabels.value
    _phase10HindiLabels.value = next
    offlinePrefs.setHindiLabelsEnabled(next)
}

fun SchoolViewModel.setHindiLabels(useHindi: Boolean) {
    _phase10HindiLabels.value = useHindi
    offlinePrefs.setHindiLabelsEnabled(useHindi)
}

fun SchoolViewModel.setFirstTimeGuideSkipped(skipped: Boolean) {
    _firstTimeGuideSkipped.value = skipped
    offlinePrefs.setFirstTimeGuideSkipped(currentUserId, orgId, skipped)
}

// =============================================================================
// 1. CERTIFICATES ACTIONS
// =============================================================================

fun SchoolViewModel.issueSchoolCertificate(
    student: StudentEntity,
    certificateType: CertificateType,
    issueDateIso: String,
    reasonForLeaving: String,
    lastAttendanceDateIso: String,
    conduct: String,
    promotionStatus: String,
    feeDuesStatus: String,
    remarks: String,
    reissuedFromCert: SchoolCertificateRecord? = null,
    proceedWithDuesReason: String = "",
    onResult: (Boolean, String?, SchoolCertificateRecord?) -> Unit = { _, _, _ -> }
) {
    // M7: Issuing a TC MUST execute the ONE atomic "Leave School" step (Owner-only).
    if (certificateType == CertificateType.TC) {
        val computedDues = computeStudentLeavingDues(student)
        executeAtomicStudentLeave(
            student = student,
            leftDateIso = issueDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
            leftReason = reasonForLeaving.trim(),
            issueTc = true,
            lastAttendanceDateIso = lastAttendanceDateIso.trim().ifBlank { issueDateIso.trim() },
            conduct = conduct,
            promotionStatus = promotionStatus,
            remarks = remarks,
            duesSummary = computedDues,
            ownerSelectedTcDuesWording = feeDuesStatus,
            proceedWithDuesReason = proceedWithDuesReason,
            reissuedFromCert = reissuedFromCert
        ) { ok, err, execRes ->
            onResult(ok, err, execRes?.plan?.tcRecord)
        }
        return
    }

    // Bonafide & Character certificates NEVER remove or mark a student as Left.
    val state = uiState.value
    val rec = activeSchoolRecord(student.schoolId) ?: activeSchoolRecord() ?: run {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "स्कूल नहीं मिला।", "School not found."), null)
        return
    }
    if (!OfficeOpsAccessEvaluator.canEditCertificates(state.accessProfile, rec.docId) && !state.canEditCertificates) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "केवल देखने की अनुमति: प्रमाण-पत्र केवल संपादन अनुमति वाले सदस्य जारी कर सकते हैं।", "View-only access: only members with Certificates Edit access can issue certificates."), null)
        return
    }
    val session = student.session.ifBlank { state.filter.session }
    val nodeCode = state.deviceNodeCode.ifBlank { offlinePrefs.getOrCreateDeviceNodeCode(currentUserId) }
    val studentDocId = state.studentDocIdFor(student.id).ifBlank { student.admNo }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Office Staff"
    val (certNo, seqNo) = CertificateEngine.generateNextCertificateNumber(
        schoolId = rec.docId,
        session = session,
        certificateType = certificateType,
        deviceNodeCode = nodeCode,
        existingCertificates = state.schoolCertificates
    )
    val docId = SchoolCertificateRecord.makeDocId(rec.docId, session, certNo)
    val nowMs = System.currentTimeMillis()
    val cleanRemarks = com.example.domain.StudentLifecycle.scrubSensitiveIdNumbers(remarks).trim()
    val record = SchoolCertificateRecord(
        id = docId,
        schoolId = rec.docId,
        session = session,
        certificateType = certificateType,
        certificateNumber = certNo,
        deviceNodeCode = nodeCode,
        sequenceNo = seqNo,
        issueDateIso = issueDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
        studentId = studentDocId,
        studentName = student.name,
        studentAdmNo = student.admNo,
        fatherName = student.fatherName,
        motherName = student.motherName,
        dob = student.dob,
        className = student.className,
        section = student.section,
        rollNo = student.rollNo,
        admissionDate = student.admissionDate,
        address = student.address,
        reasonForLeaving = "",
        lastAttendanceDateIso = lastAttendanceDateIso.trim(),
        conduct = conduct.trim().ifBlank { "Good" },
        promotionStatus = promotionStatus.trim(),
        feeDuesStatus = feeDuesStatus.trim(),
        remarks = cleanRemarks,
        status = CertificateStatus.ISSUED,
        issuedByUid = currentUserId,
        issuedByName = actorName,
        issuedAtMs = nowMs,
        reissuedFromCertId = reissuedFromCert?.id.orEmpty(),
        reissuedFromCertNumber = reissuedFromCert?.certificateNumber.orEmpty()
    )
    viewModelScope.launch {
        officeOpsRepo.issueCertificate(orgId, record)
            .onSuccess { saved ->
                val hi = uiState.value.phase10HindiLabels
                feedbackController.showSuccess(p10Fmt(hi, "{2} के लिए {0} {1} जारी किया गया।", "Issued {0} {1} for {2}", certificateType.shortLabel, certNo, student.name))
                onResult(true, null, saved)
            }
            .onFailure { err ->
                val hi = uiState.value.phase10HindiLabels
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "प्रमाण-पत्र जारी नहीं हो सका।", "Unable to issue certificate."))
                feedbackController.showError(msg)
                onResult(false, msg, null)
            }
    }
}

fun SchoolViewModel.cancelSchoolCertificate(
    cert: SchoolCertificateRecord,
    cancelReason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    // M7: Cancelling a TC is Owner-only and atomically restores the student to ACTIVE.
    if (cert.certificateType == CertificateType.TC) {
        cancelTcAndRestoreStudent(cert, cancelReason) { ok, err, _ ->
            onResult(ok, err)
        }
        return
    }
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!OfficeOpsAccessEvaluator.canEditCertificates(state.accessProfile, cert.schoolId) && !state.canEditCertificates) {
        onResult(false, p10Label(hi, "प्रमाण-पत्र रद्द करने की अनुमति नहीं है।", "You do not have permission to cancel certificates."))
        return
    }
    val err = CertificateEngine.buildCancelUpdateValidation(cert, cancelReason)
    if (err != null) {
        onResult(false, err)
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Office Staff"
    viewModelScope.launch {
        officeOpsRepo.cancelCertificate(orgId, cert.id, actorName, cancelReason.trim())
            .onSuccess {
                feedbackController.showSuccess(p10Fmt(hi, "{0} रद्द किया गया।", "Cancelled {0}", cert.certificateNumber))
                onResult(true, null)
            }
            .onFailure { e ->
                val msg = friendlyFirestoreErrorMessage(e, p10Label(hi, "प्रमाण-पत्र रद्द नहीं हो सका।", "Unable to cancel certificate."))
                feedbackController.showError(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.markStudentLeftAfterTc(
    student: StudentEntity,
    leftDateIso: String,
    leftReason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    executeAtomicStudentLeave(
        student = student,
        leftDateIso = leftDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
        leftReason = leftReason.trim().ifBlank { "Transfer Certificate issued" },
        issueTc = false
    ) { ok, err, _ ->
        onResult(ok, err)
    }
}

fun SchoolViewModel.generateCertificateA4Pdf(
    cert: SchoolCertificateRecord,
    printSignaturesOverride: Boolean? = null
) {
    val sigDocType = if (cert.certificateType == CertificateType.TC) {
        SignatureDocumentType.TRANSFER_CERTIFICATE
    } else {
        SignatureDocumentType.CERTIFICATE_GENERAL
    }
    val docDate = cert.issueDateIso.ifBlank { LeaveSubDateUtils.todayIso() }
    launchSignedDocumentPdfJob(
        requiredModules = arrayOf(ModuleKey.SIGNATURE),
        title = "${cert.certificateType.englishTitle} • ${cert.certificateNumber}",
        sizeLabel = "A4 Portrait",
        onTogglePrintSignatures = { enabled ->
            generateCertificateA4Pdf(cert, printSignaturesOverride = enabled)
        },
        resolveSignatureSummary = { state ->
            val schoolDocId = cert.schoolId.ifBlank { state.activeSchoolDocId }
            state.resolveDocumentSignaturesForPrint(
                documentType = sigDocType,
                documentDateIso = docDate,
                schoolDocId = schoolDocId,
                className = cert.className,
                section = cert.section,
                printEnabledOverride = printSignaturesOverride,
                decodeBitmaps = false
            )
        }
    ) { state ->
        val schoolDocId = cert.schoolId.ifBlank { state.activeSchoolDocId }
        val schoolLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
        val school = state.schoolById(schoolLongId) ?: state.activeSchool
        val resolvedSigs = state.resolveDocumentSignaturesForPrint(
            documentType = sigDocType,
            documentDateIso = docDate,
            schoolDocId = schoolDocId,
            className = cert.className,
            section = cert.section,
            printEnabledOverride = printSignaturesOverride,
            decodeBitmaps = true
        )
        val bundle = CertificatePdfBundle(
            school = school,
            certificate = cert,
            signatures = resolvedSigs
        )
        CertificatesAndCashBookPdfGenerator.generateCertificatePdf(appContext, bundle)
    }
}

// =============================================================================
// 2. CASH BOOK ACTIONS
// =============================================================================

fun SchoolViewModel.saveCashBookSettings(
    expenseCategories: List<String>,
    otherIncomeCategories: List<String>,
    expenseApprovalLimitRs: Int,
    defaultOpeningBalanceRs: Int,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, schoolDocId) && !state.canEditCashBook) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको रोकड़ बही सेटिंग्स बदलने की अनुमति नहीं है।", "You do not have permission to edit Cash Book settings."))
        return
    }
    val existing = state.cashBookSettingsList.firstOrNull { it.schoolId == schoolDocId }
    val effectiveLimit = if (state.isAdmin) {
        expenseApprovalLimitRs.coerceIn(0, 10_000_000)
    } else {
        existing?.expenseApprovalLimitRs ?: CashBookSettingsConfig.DEFAULT_APPROVAL_LIMIT_RS
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val config = CashBookSettingsConfig(
        id = existing?.id ?: CashBookSettingsConfig.makeDocId(schoolDocId),
        schoolId = schoolDocId,
        expenseCategories = expenseCategories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .ifEmpty { CashBookSettingsConfig.DEFAULT_EXPENSE_CATEGORIES },
        otherIncomeCategories = otherIncomeCategories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .ifEmpty { CashBookSettingsConfig.DEFAULT_OTHER_INCOME_CATEGORIES },
        expenseApprovalLimitRs = effectiveLimit,
        defaultOpeningBalanceRs = defaultOpeningBalanceRs
    )
    viewModelScope.launch {
        officeOpsRepo.saveCashBookSettings(orgId, config, actorName, existsInCloud = existing != null)
            .onSuccess {
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "रोकड़ बही सेटिंग्स सहेजी नहीं जा सकीं।", "Unable to save Cash Book settings.")))
            }
    }
}

fun SchoolViewModel.addCashBookEntry(
    dateIso: String,
    entryType: CashBookEntryType,
    category: String,
    amount: Int,
    paymentMode: PaymentMode,
    note: String,
    billPhotoBase64: String,
    approvedByAdminUid: String = "",
    approvedByAdminName: String = "",
    approvalNote: String = "",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, schoolDocId) && !state.canEditCashBook) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "केवल देखने की अनुमति: केवल रोकड़ बही संपादक प्रविष्टि जोड़ सकते हैं।", "View-only access: only Cash Book editors can add entries."))
        return
    }
    val settings = state.cashBookSettingsForSchool(schoolDocId)
    val err = CashBookEngine.validateNewOrEditedEntry(
        entryType = entryType,
        category = category,
        amount = amount,
        member = state.accessProfile,
        approvalLimitRs = settings.expenseApprovalLimitRs,
        approvedByAdminUid = approvedByAdminUid
    )
    if (err != null) {
        onResult(false, err)
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val nowMs = System.currentTimeMillis()
    val entry = CashBookEntryRecord(
        id = "",
        schoolId = schoolDocId,
        dateIso = dateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
        entryType = entryType,
        category = category.trim(),
        amount = amount,
        paymentMode = paymentMode,
        note = note.trim(),
        billPhotoBase64 = billPhotoBase64,
        approvedByAdminUid = approvedByAdminUid.trim(),
        approvedByAdminName = approvedByAdminName.trim(),
        approvalNote = approvalNote.trim(),
        createdByUid = currentUserId,
        createdByName = actorName,
        createdAtMs = nowMs,
        updatedByUid = currentUserId,
        updatedByName = actorName,
        clientEditedAtMs = nowMs
    )
    viewModelScope.launch {
        officeOpsRepo.addCashBookEntry(orgId, entry)
            .onSuccess {
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "प्रविष्टि सहेजी नहीं जा सकी।", "Unable to save entry.")))
            }
    }
}

fun SchoolViewModel.editCashBookEntry(
    original: CashBookEntryRecord,
    newCategory: String,
    newAmount: Int,
    newPaymentMode: PaymentMode,
    newNote: String,
    newBillPhotoBase64: String,
    editReason: String,
    approvedByAdminUid: String = original.approvedByAdminUid,
    approvedByAdminName: String = original.approvedByAdminName,
    approvalNote: String = original.approvalNote,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, original.schoolId) && !state.canEditCashBook) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको रोकड़ बही प्रविष्टियाँ संपादित करने की अनुमति नहीं है।", "You do not have permission to edit Cash Book entries."))
        return
    }
    if (original.isCancelled) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "रद्द की गई प्रविष्टियाँ संपादित नहीं की जा सकतीं।", "Cancelled entries cannot be edited."))
        return
    }
    val settings = state.cashBookSettingsForSchool(original.schoolId)
    val err = CashBookEngine.validateNewOrEditedEntry(
        entryType = original.entryType,
        category = newCategory,
        amount = newAmount,
        member = state.accessProfile,
        approvalLimitRs = settings.expenseApprovalLimitRs,
        approvedByAdminUid = approvedByAdminUid,
        editReason = editReason
    )
    if (err != null) {
        onResult(false, err)
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    viewModelScope.launch {
        officeOpsRepo.editCashBookEntry(
            orgId = orgId,
            original = original,
            newCategory = newCategory,
            newAmount = newAmount,
            newPaymentMode = newPaymentMode,
            newNote = newNote,
            newBillPhotoBase64 = newBillPhotoBase64,
            editReason = editReason,
            editorName = actorName,
            approvedByAdminUid = approvedByAdminUid,
            approvedByAdminName = approvedByAdminName,
            approvalNote = approvalNote
        ).onSuccess {
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "प्रविष्टि संपादित नहीं हो सकी।", "Unable to edit entry.")))
        }
    }
}

fun SchoolViewModel.cancelCashBookEntry(
    original: CashBookEntryRecord,
    cancelReason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, original.schoolId) && !state.canEditCashBook) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको रोकड़ बही प्रविष्टियाँ रद्द करने की अनुमति नहीं है।", "You do not have permission to cancel Cash Book entries."))
        return
    }
    if (original.isCancelled) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "प्रविष्टि पहले से रद्द है।", "Entry is already cancelled."))
        return
    }
    if (cancelReason.trim().isEmpty()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कृपया इस प्रविष्टि को रद्द करने का कारण लिखें।", "Please enter a reason to cancel this entry."))
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    viewModelScope.launch {
        officeOpsRepo.cancelCashBookEntry(orgId, original, cancelReason.trim(), actorName)
            .onSuccess {
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "प्रविष्टि रद्द नहीं हो सकी।", "Unable to cancel entry.")))
            }
    }
}

fun SchoolViewModel.saveCashBookDayClosing(
    dateIso: String,
    openingCashBalance: Int,
    countedCash: Int,
    note: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, schoolDocId) && !state.canEditCashBook) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको डे क्लोज़िंग सहेजने की अनुमति नहीं है।", "You do not have permission to save Day Closing."))
        return
    }
    val settings = state.cashBookSettingsForSchool(schoolDocId)
    val summary = CashBookEngine.computeDaySummary(
        schoolId = schoolDocId,
        dateIso = dateIso,
        feeReceipts = state.effectiveCashBookFeeReceipts,
        entries = state.cashBookEntries,
        dayClosings = state.cashBookDayClosings,
        settings = settings,
        openingBalanceOverride = openingCashBalance
    )
    val diff = CashBookEngine.computeDayClosingDifference(summary.expectedClosingCash, countedCash)
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val existing = state.cashBookDayClosings.firstOrNull { it.schoolId == schoolDocId && it.dateIso == dateIso }
    val rec = CashBookDayClosingRecord(
        id = existing?.id ?: CashBookDayClosingRecord.makeDocId(schoolDocId, dateIso),
        schoolId = schoolDocId,
        dateIso = dateIso,
        openingCashBalance = openingCashBalance,
        cashInTotal = summary.totalCashIn,
        cashOutTotal = summary.totalCashOut,
        expectedClosingCash = summary.expectedClosingCash,
        countedCash = countedCash,
        cashDifference = diff,
        nonCashInTotal = summary.nonCashInTotal,
        nonCashOutTotal = summary.nonCashOutTotal,
        note = note.trim(),
        closedByUid = currentUserId,
        closedByName = actorName,
        closedAtMs = System.currentTimeMillis()
    )
    viewModelScope.launch {
        officeOpsRepo.saveDayClosing(orgId, rec, existsInCloud = existing != null)
            .onSuccess {
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "डे क्लोज़िंग सहेजी नहीं जा सकी।", "Unable to save Day Closing.")))
            }
    }
}

fun SchoolViewModel.generateCashBookDayBookPdf(summary: CashBookDaySummary) {
    val school = uiState.value.activeSchool
    val bundle = CashBookDayBookPdfBundle(school = school, summary = summary)
    launchDocumentPdfJob(
        title = "Day Book • ${summary.dateIso}",
        sizeLabel = "A4 Portrait"
    ) {
        CertificatesAndCashBookPdfGenerator.generateCashBookDayBookPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateCashBookMonthSummaryPdf(summary: CashBookMonthSummary) {
    val school = uiState.value.activeSchool
    val bundle = CashBookMonthSummaryPdfBundle(school = school, summary = summary)
    launchDocumentPdfJob(
        title = "Month Cash Summary • ${summary.yearMonth}",
        sizeLabel = "A4 Portrait"
    ) {
        CertificatesAndCashBookPdfGenerator.generateCashBookMonthSummaryPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateCashBookCategoryExpensePdf(summary: CashBookMonthSummary) {
    val school = uiState.value.activeSchool
    val bundle = CashBookCategoryExpensePdfBundle(school = school, summary = summary)
    launchDocumentPdfJob(
        title = "Category Expenses • ${summary.yearMonth}",
        sizeLabel = "A4 Portrait"
    ) {
        CertificatesAndCashBookPdfGenerator.generateCashBookCategoryExpensePdf(appContext, bundle)
    }
}

// =============================================================================
// 3. ADMISSION ENQUIRY ACTIONS
// =============================================================================

fun SchoolViewModel.saveEnquirySettings(
    sources: List<String>,
    whatsappTemplate: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!OfficeOpsAccessEvaluator.canEditEnquiry(state.accessProfile, schoolDocId) && !state.canEditEnquiry) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको पूछताछ सेटिंग्स बदलने की अनुमति नहीं है।", "You do not have permission to edit Enquiry settings."))
        return
    }
    val existing = state.enquirySettingsList.firstOrNull { it.schoolId == schoolDocId }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val cfg = EnquirySettingsConfig(
        id = existing?.id ?: EnquirySettingsConfig.makeDocId(schoolDocId),
        schoolId = schoolDocId,
        sources = sources.map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { EnquirySettingsConfig.DEFAULT_SOURCES },
        whatsappTemplate = whatsappTemplate.trim().ifBlank { EnquirySettingsConfig.DEFAULT_WHATSAPP_TEMPLATE }
    )
    viewModelScope.launch {
        officeOpsRepo.saveEnquirySettings(orgId, cfg, actorName, existsInCloud = existing != null)
            .onSuccess {
                emitMessage(p10Label(uiState.value.phase10HindiLabels, "पूछताछ सेटिंग्स सेव हो गईं।", "Saved Enquiry settings"))
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "पूछताछ सेटिंग्स सहेजी नहीं जा सकीं।", "Unable to save Enquiry settings.")))
            }
    }
}

fun SchoolViewModel.saveAdmissionEnquiry(
    existing: AdmissionEnquiryRecord?,
    childName: String,
    classWanted: String,
    guardianName: String,
    mobile: String,
    source: String,
    notes: String,
    nextFollowUpDateIso: String,
    status: EnquiryStatus = existing?.status ?: EnquiryStatus.NEW,
    lostReason: String = existing?.lostReason.orEmpty(),
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = existing?.schoolId?.ifBlank { state.activeSchoolDocId } ?: state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!OfficeOpsAccessEvaluator.canEditEnquiry(state.accessProfile, schoolDocId) && !state.canEditEnquiry) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "केवल देखने की अनुमति: केवल पूछताछ संपादक पूछताछ सहेज सकते हैं।", "View-only access: only Enquiry editors can save enquiries."))
        return
    }
    if (childName.trim().isEmpty()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "बच्चे का नाम आवश्यक है।", "Child name is required."))
        return
    }
    if (guardianName.trim().isEmpty()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "अभिभावक का नाम आवश्यक है।", "Guardian name is required."))
        return
    }
    if (status == EnquiryStatus.LOST && lostReason.trim().isEmpty()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "पूछताछ को 'असफल/खोई हुई' चिह्नित करने के लिए कारण लिखें।", "Please enter a reason when marking enquiry as Lost."))
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val today = LeaveSubDateUtils.todayIso()
    val nowMs = System.currentTimeMillis()
    val rec = AdmissionEnquiryRecord(
        id = existing?.id.orEmpty(),
        schoolId = schoolDocId,
        session = existing?.session?.ifBlank { state.filter.session } ?: state.filter.session,
        childName = childName.trim(),
        classWanted = classWanted.trim(),
        guardianName = guardianName.trim(),
        mobile = mobile.trim(),
        source = source.trim().ifBlank { "Walk-in" },
        notes = notes.trim(),
        enquiryDateIso = existing?.enquiryDateIso?.ifBlank { today } ?: today,
        nextFollowUpDateIso = nextFollowUpDateIso.trim().ifBlank { today },
        status = status,
        lostReason = if (status == EnquiryStatus.LOST) lostReason.trim() else "",
        convertedStudentDocId = existing?.convertedStudentDocId.orEmpty(),
        convertedStudentAdmNo = existing?.convertedStudentAdmNo.orEmpty(),
        convertedAtMs = existing?.convertedAtMs ?: 0L,
        createdByUid = existing?.createdByUid.orEmpty().ifBlank { currentUserId },
        createdByName = existing?.createdByName.orEmpty().ifBlank { actorName },
        createdAtMs = existing?.createdAtMs?.takeIf { it > 0L } ?: nowMs,
        updatedByUid = currentUserId,
        updatedByName = actorName,
        clientEditedAtMs = nowMs
    )
    viewModelScope.launch {
        officeOpsRepo.saveEnquiry(orgId, rec, existsInCloud = existing != null)
            .onSuccess {
                emitMessage(if (existing == null) "Added enquiry for ${rec.childName}" else "Updated enquiry for ${rec.childName}")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "पूछताछ सहेजी नहीं जा सकी।", "Unable to save enquiry.")))
            }
    }
}

fun SchoolViewModel.convertEnquiryToStudent(
    enquiry: AdmissionEnquiryRecord,
    admNo: String,
    className: String,
    section: String,
    rollNo: Int,
    admissionDateIso: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val rec = activeSchoolRecord(state.activeSchool.id) ?: run {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!OfficeOpsAccessEvaluator.canEditEnquiry(state.accessProfile, rec.docId) && !state.canEditEnquiry) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "आपको पूछताछ को प्रवेश में बदलने की अनुमति नहीं है।", "You do not have permission to convert enquiries."))
        return
    }
    val limitCheck = checkCanAddNewStudentsForPlan(1)
    if (!limitCheck.allowed) {
        val blockedMsg = formatStudentLimitBlockedMessage(limitCheck, state.phase10HindiLabels)
        feedbackController.showError(blockedMsg)
        onResult(false, blockedMsg)
        return
    }
    val cleanAdmNo = admNo.trim()
    if (cleanAdmNo.isEmpty()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "प्रवेश संख्या आवश्यक है।", "Admission No. is required."))
        return
    }
    val session = enquiry.session.ifBlank { state.filter.session }
    val dup = state.allStudents.any {
        it.schoolId == rec.stableId &&
            it.session.equals(session, ignoreCase = true) &&
            it.admNo.equals(cleanAdmNo, ignoreCase = true)
    }
    if (dup) {
        onResult(false, p10Fmt(uiState.value.phase10HindiLabels, "प्रवेश संख्या '{0}' इस सत्र में पहले से मौजूद है।", "Admission No. '{0}' already exists in this session.", cleanAdmNo))
        return
    }
    val clsEntity = state.classesForSchool(rec.stableId).firstOrNull {
        it.name.equals(className.trim(), ignoreCase = true)
    }
    val clsDocId = rec.classes.firstOrNull { it.name.equals(className.trim(), ignoreCase = true) }?.id.orEmpty()
    val student = AdmissionEnquiryEngine.buildStudentFromEnquiry(
        enquiry = enquiry.copy(classWanted = className.trim()),
        schoolLongId = rec.stableId,
        classId = clsEntity?.id ?: 0L,
        session = session,
        admNo = cleanAdmNo,
        section = section,
        rollNo = rollNo,
        admissionDateIso = admissionDateIso.ifBlank { LeaveSubDateUtils.todayIso() }
    )
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    viewModelScope.launch {
        val stuRes = academicRepo.saveStudent(
            orgId = orgId,
            schoolDocId = rec.docId,
            existingDocId = null,
            student = student,
            classDocId = clsDocId
        )
        stuRes.onSuccess { newStudentDocId ->
            officeOpsRepo.markEnquiryConverted(
                orgId = orgId,
                enquiryId = enquiry.id,
                studentDocId = newStudentDocId,
                studentAdmNo = cleanAdmNo,
                actorName = actorName
            ).onSuccess {
                emitMessage(
                    p10Fmt(
                        uiState.value.phase10HindiLabels,
                        "{0} को छात्र रजिस्टर ({1}) में प्रवेश दिया गया!",
                        "Converted {0} to Student ({1}) in Student Register!",
                        enquiry.childName,
                        cleanAdmNo
                    )
                )
                onResult(true, null)
            }.onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "छात्र बन गया, पर पूछताछ लिंक अपडेट नहीं हुआ।", "Student created, but failed to update enquiry link.")))
            }
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "पूछताछ से छात्र नहीं बनाया जा सका।", "Unable to create student from enquiry.")))
        }
    }
}
