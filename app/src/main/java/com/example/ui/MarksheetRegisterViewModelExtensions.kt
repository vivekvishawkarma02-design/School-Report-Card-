package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MarksheetRegisterAccessEvaluator
import com.example.domain.MarksheetRegisterEngine
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.MarksheetStaleRuleEngine
import com.example.domain.ReportType
import com.example.domain.SignatureDocumentType
import com.example.util.MarksheetRegisterPdfGenerator
import com.example.util.MarksheetRegisterSummaryPdfBundle
import com.example.util.MarksheetReprintPdfBundle
import com.example.util.PdfExportHelper
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.example.domain.i18n.suiteUiFmt

fun SchoolUiState.driftedMarksheetRecordIds(): Set<String> {
    if (marksheetRegisters.isEmpty()) return emptySet()
    val studentByDocId = studentDocIdByLongId.entries.associate { (longId, docId) -> docId to longId }
    val allStuByDoc = allStudents.associateBy { studentDocIdByLongId[it.id] ?: "stu_${it.id}" }
    val drifted = HashSet<String>()
    marksheetRegisters.forEach { rec ->
        if (!rec.isIssued) return@forEach
        val st = allStuByDoc[rec.studentId] ?: return@forEach
        val longId = studentByDocId[rec.studentId] ?: st.id
        val subjects = subjectsForClass(st.className, st.schoolId)
        val liveMarks = marksMapForStudent(longId)
        if (MarksheetRegisterEngine.hasMarksChangedSinceIssue(rec, subjects, liveMarks)) {
            drifted.add(rec.id)
        }
    }
    return drifted
}

fun SchoolUiState.latestIssuedMarksheetForStudent(
    student: StudentEntity,
    reportType: ReportType? = null
): MarksheetRegisterRecord? {
    val stDocId = studentDocIdFor(student.id)
    val schDocId = schoolDocIdByLongId[student.schoolId] ?: activeSchoolDocId
    return marksheetRegisters
        .asSequence()
        .filter { rec ->
            (rec.studentId == stDocId || (rec.studentAdmNo.isNotBlank() && rec.studentAdmNo == student.admNo)) &&
                rec.schoolId == schDocId &&
                rec.session.equals(student.session, ignoreCase = true) &&
                (reportType == null || rec.examScopeKey.equals(reportType.name, ignoreCase = true))
        }
        .sortedByDescending { it.issuedAtMs }
        .firstOrNull()
}

fun SchoolViewModel.issueMarksheetForStudent(
    student: StudentEntity,
    reportType: ReportType,
    onSuccess: (MarksheetRegisterRecord) -> Unit = {}
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    val accessProfile = state.accessProfile
    if (accessProfile == null || !MarksheetRegisterAccessEvaluator.canIssueOrManage(accessProfile)) {
        feedbackController.showError(
            p10Label(isHindi, "केवल स्वामी ही आधिकारिक मार्कशीट जारी कर सकते हैं।", "Only the Owner can issue official marksheets.")
        )
        return
    }
    val schDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    val stuDocId = state.studentDocIdFor(student.id)
    if (schDocId.isBlank() || stuDocId.isBlank()) {
        feedbackController.showError(
            p10Label(isHindi, "छात्र या विद्यालय रिकॉर्ड अभी तैयार नहीं है।", "Student or school record not ready yet.")
        )
        return
    }

    val subjects = state.subjectsForClass(student.className, student.schoolId)
    val marks = state.marksMapForStudent(student.id)
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val draft = MarksheetRegisterEngine.createDraftRecord(
        schoolDocId = schDocId,
        studentDocId = stuDocId,
        student = student,
        subjects = subjects,
        marksBySubjectAndKey = marks,
        reportType = reportType,
        passPercent = state.settings.passPercent,
        issuedByUid = currentUserId,
        issuedByName = actorName
    )

    viewModelScope.launch {
        feedbackController.withLoading(p10Label(isHindi, "मार्कशीट जारी हो रही है…", "Issuing official marksheet…")) {
            marksheetRepo.issueMarksheetTransaction(
                orgId = orgId,
                member = accessProfile,
                draftRecord = draft,
                actorName = actorName
            ).onSuccess { issued ->
                if (AcademicDepthFlags.isMarksheetStaleBadgeEnabled()) {
                    val depthPrefs = AcademicDepthPrefsStore(offlinePrefs.appContext)
                    val gradingCfg = offlinePrefs.loadAcademicGradingStructure(orgId, issued.schoolId)
                    val digest = MarksheetStaleRuleEngine.computeCombinedRulesDigest(state.settings.passPercent, gradingCfg)
                    depthPrefs.saveMarksheetRulesDigest(orgId, issued.schoolId, issued.id, digest)
                }
                feedbackController.showSuccess(
                    suiteUiFmt(isHindi, "{1} के लिए {0} जारी हुई", "Issued {0} for {1}", issued.serial, issued.studentName)
                )
                onSuccess(issued)
            }.onFailure { err ->
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "मार्कशीट जारी नहीं हो सकी।", "Failed to issue marksheet.")))
            }
        }
    }
}

fun SchoolViewModel.cancelIssuedMarksheet(
    record: MarksheetRegisterRecord,
    reason: String,
    onSuccess: (MarksheetRegisterRecord) -> Unit = {}
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    val accessProfile = state.accessProfile
    if (accessProfile == null || !MarksheetRegisterAccessEvaluator.canIssueOrManage(accessProfile)) {
        feedbackController.showError(
            p10Label(isHindi, "केवल स्वामी ही मार्कशीट रद्द कर सकते हैं।", "Only the Owner can cancel marksheets.")
        )
        return
    }
    val cleanReason = reason.trim()
    if (cleanReason.isEmpty()) {
        feedbackController.showError(
            p10Label(isHindi, "कृपया रद्द करने का कारण लिखें।", "Please enter a cancel reason.")
        )
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"

    viewModelScope.launch {
        feedbackController.withLoading("Cancelling ${record.serial}…") {
            marksheetRepo.cancelMarksheet(
                orgId = orgId,
                member = accessProfile,
                record = record,
                reason = cleanReason,
                actorName = actorName
            ).onSuccess { cancelled ->
                feedbackController.showSuccess(
                    suiteUiFmt(isHindi, "{0} रद्द की गई", "Cancelled {0}", cancelled.serial)
                )
                onSuccess(cancelled)
            }.onFailure { err ->
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "मार्कशीट रद्द नहीं हो सकी।", "Failed to cancel marksheet.")))
            }
        }
    }
}

fun SchoolViewModel.reissueIssuedMarksheet(
    oldRecord: MarksheetRegisterRecord,
    cancelReasonIfActive: String = "Re-issued with updated serial",
    onSuccess: (MarksheetRegisterRecord) -> Unit = {}
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    val accessProfile = state.accessProfile
    if (accessProfile == null || !MarksheetRegisterAccessEvaluator.canIssueOrManage(accessProfile)) {
        feedbackController.showError(
            p10Label(isHindi, "केवल स्वामी ही मार्कशीट दोबारा जारी कर सकते हैं।", "Only the Owner can re-issue marksheets.")
        )
        return
    }
    MarksheetRegisterEngine.validateReissueTarget(oldRecord)?.let { (errEn, errHi) ->
        feedbackController.showError(p10Label(isHindi, errHi, errEn))
        return
    }

    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val matchingStudent = state.allStudents.firstOrNull { st ->
        state.studentDocIdFor(st.id) == oldRecord.studentId
    }
    val reportType = oldRecord.resolvedReportType()

    val freshDraft = if (matchingStudent != null) {
        val subjects = state.subjectsForClass(matchingStudent.className, matchingStudent.schoolId)
        val marks = state.marksMapForStudent(matchingStudent.id)
        MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = oldRecord.schoolId,
            studentDocId = oldRecord.studentId,
            student = matchingStudent,
            subjects = subjects,
            marksBySubjectAndKey = marks,
            reportType = reportType,
            passPercent = state.settings.passPercent,
            issuedByUid = currentUserId,
            issuedByName = actorName,
            replacesSerial = oldRecord.serial
        )
    } else {
        oldRecord.copy(
            id = "",
            serial = "",
            sequenceNo = 1,
            issuedAtMs = System.currentTimeMillis(),
            issuedByUid = currentUserId,
            issuedByName = actorName,
            cancelReason = "",
            cancelledAtMs = 0L,
            cancelledByUid = "",
            cancelledByName = "",
            replacedBySerial = "",
            replacesSerial = oldRecord.serial,
            reprintCount = 0,
            lastReprintedAtMs = 0L
        )
    }

    viewModelScope.launch {
        feedbackController.withLoading(p10Label(isHindi, "दोबारा जारी हो रही है…", "Re-issuing marksheet…")) {
            marksheetRepo.reissueMarksheetTransaction(
                orgId = orgId,
                member = accessProfile,
                oldRecord = oldRecord,
                freshDraftRecord = freshDraft,
                cancelReasonIfActive = cancelReasonIfActive,
                actorName = actorName
            ).onSuccess { issued ->
                if (AcademicDepthFlags.isMarksheetStaleBadgeEnabled()) {
                    val depthPrefs = AcademicDepthPrefsStore(offlinePrefs.appContext)
                    val gradingCfg = offlinePrefs.loadAcademicGradingStructure(orgId, issued.schoolId)
                    val digest = MarksheetStaleRuleEngine.computeCombinedRulesDigest(state.settings.passPercent, gradingCfg)
                    depthPrefs.saveMarksheetRulesDigest(orgId, issued.schoolId, issued.id, digest)
                }
                feedbackController.showSuccess(
                    suiteUiFmt(isHindi, "नई सीरियल {0} जारी हुई", "Re-issued {0} (replaces {1})", issued.serial, oldRecord.serial)
                )
                onSuccess(issued)
            }.onFailure { err ->
                feedbackController.showError(friendlyFirestoreErrorMessage(err, p10Label(uiState.value.phase10HindiLabels, "मार्कशीट पुनः जारी नहीं हो सकी।", "Failed to re-issue marksheet.")))
            }
        }
    }
}

fun SchoolViewModel.reprintIssuedMarksheetPdf(record: MarksheetRegisterRecord) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    val accessProfile = state.accessProfile
    if (accessProfile == null || !MarksheetRegisterAccessEvaluator.canViewRegister(accessProfile)) {
        feedbackController.showError(p10Label(isHindi, "मार्कशीट देखने या पुनः प्रिंट करने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can view or reprint marksheets."))
        return
    }
    viewModelScope.launch {
        val loadingLabel = p10Label(isHindi, "स्नैपशॉट मार्कशीट PDF तैयार हो रही है…", "Preparing snapshot marksheet PDF…")
        _timetablePdfState.value = TimetablePdfPreviewState(
            isGenerating = true,
            title = "${record.serial} — ${record.studentName}",
            statusLabel = loadingLabel,
            isLandscape = false
        )
        feedbackController.showLoading(loadingLabel)
        try {
            val updatedRecord = marksheetRepo.recordReprint(orgId, accessProfile, record)
                .getOrElse { record }
            val result = withModuleDemandAndReady(ModuleKey.SIGNATURE) {
                val freshState = uiState.value
                val school = freshState.schoolRecordsByDocId[record.schoolId]?.toSchoolEntity()
                    ?: freshState.activeSchool
                val schCloud = freshState.schoolRecordsByDocId[record.schoolId]
                val ctName = if (schCloud?.printClassTeacherNameOnReports == true) {
                    freshState.classTeacherNameForSection(record.schoolId, record.className, record.section)
                } else ""
                val sigs = freshState.resolveDocumentSignaturesForPrint(
                    documentType = SignatureDocumentType.REPORT_CARD,
                    documentDateIso = LeaveSubDateUtils.todayIso(),
                    schoolDocId = record.schoolId,
                    className = record.className,
                    section = record.section,
                    decodeBitmaps = true
                )
                withContext(Dispatchers.IO) {
                    val file = MarksheetRegisterPdfGenerator.generateReprintPdf(
                        appContext,
                        MarksheetReprintPdfBundle(
                            school = school,
                            record = updatedRecord,
                            classTeacherName = ctName,
                            signatures = sigs
                        )
                    )
                    val pages = PdfExportHelper.countPdfPages(file)
                    val bitmaps = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 4)
                    Triple(file, pages, bitmaps)
                }
            }
            _timetablePdfState.value = TimetablePdfPreviewState(
                isGenerating = false,
                title = "${updatedRecord.serial} — ${updatedRecord.studentName}",
                generatedFile = result.first,
                totalPages = result.second,
                previewPages = result.third,
                isLandscape = false
            )
            feedbackController.showSuccess(p10Fmt(isHindi, "स्नैपशॉट PDF तैयार ({0})", "Snapshot PDF ready ({0})", updatedRecord.serial))
        } catch (e: Exception) {
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = e.message ?: p10Label(isHindi, "PDF त्रुटि", "PDF error")
            )
            feedbackController.showError(friendlyFirestoreErrorMessage(e, p10Label(isHindi, "मार्कशीट PDF नहीं बन सकी।", "Failed to render marksheet PDF.")))
        } finally {
            feedbackController.hideLoading()
        }
    }
}

fun SchoolViewModel.exportMarksheetRegisterSummaryPdf(
    records: List<MarksheetRegisterRecord>,
    filterSummary: String
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!MarksheetRegisterAccessEvaluator.canViewRegister(state.accessProfile)) {
        feedbackController.showError(p10Label(isHindi, "मार्कशीट रजिस्टर एक्सपोर्ट केवल संस्था स्वामी कर सकते हैं।", "Only the Owner can export the Marksheet Register."))
        return
    }
    if (records.isEmpty()) {
        feedbackController.showInfo(
            p10Label(isHindi, "वर्तमान फ़िल्टर में कोई रिकॉर्ड नहीं है।", "No records match the current filters.")
        )
        return
    }
    viewModelScope.launch {
        val genLabel = p10Label(isHindi, "रजिस्टर PDF बन रही है…", "Generating Register PDF…")
        _timetablePdfState.value = TimetablePdfPreviewState(
            isGenerating = true,
            title = p10Label(isHindi, "मार्कशीट रजिस्टर सारांश", "Marksheet Register Summary"),
            statusLabel = genLabel,
            isLandscape = false
        )
        feedbackController.showLoading(genLabel)
        try {
            val drifted = state.driftedMarksheetRecordIds()
            val result = withContext(Dispatchers.IO) {
                val file = MarksheetRegisterPdfGenerator.generateRegisterSummaryPdf(
                    appContext,
                    MarksheetRegisterSummaryPdfBundle(
                        school = state.activeSchool,
                        records = records,
                        driftedIds = drifted,
                        filterSummary = filterSummary
                    )
                )
                val pages = PdfExportHelper.countPdfPages(file)
                val bitmaps = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 15)
                Triple(file, pages, bitmaps)
            }
            _timetablePdfState.value = TimetablePdfPreviewState(
                isGenerating = false,
                title = "Marksheet Register (${records.size})",
                generatedFile = result.first,
                totalPages = result.second,
                previewPages = result.third,
                isLandscape = false
            )
            feedbackController.showSuccess(p10Fmt(isHindi, "रजिस्टर PDF तैयार ({0} पृष्ठ)", "Register PDF ready ({0} page(s))", result.second))
        } catch (e: Exception) {
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = e.message ?: p10Label(isHindi, "PDF त्रुटि", "PDF error")
            )
            feedbackController.showError(friendlyFirestoreErrorMessage(e, p10Label(isHindi, "रजिस्टर PDF एक्सपोर्ट नहीं हो सकी।", "Failed to export Register PDF.")))
        } finally {
            feedbackController.hideLoading()
        }
    }
}

fun SchoolViewModel.exportMarksheetRegisterCsvFile(
    records: List<MarksheetRegisterRecord>,
    onReady: (File) -> Unit
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!MarksheetRegisterAccessEvaluator.canViewRegister(state.accessProfile)) {
        feedbackController.showError(p10Label(isHindi, "मार्कशीट रजिस्टर एक्सपोर्ट केवल संस्था स्वामी कर सकते हैं।", "Only the Owner can export the Marksheet Register."))
        return
    }
    if (records.isEmpty()) {
        feedbackController.showInfo(
            p10Label(isHindi, "निर्यात करने के लिए कोई रिकॉर्ड नहीं है।", "No records to export.")
        )
        return
    }
    viewModelScope.launch {
        feedbackController.withLoading(p10Label(isHindi, "CSV एक्सपोर्ट हो रही है…", "Exporting CSV…")) {
            try {
                val drifted = state.driftedMarksheetRecordIds()
                val schoolNameMap = state.schoolRecordsByDocId.mapValues { it.value.name }
                val file = withContext(Dispatchers.IO) {
                    val csv = MarksheetRegisterEngine.buildRegisterCsv(
                        records = records,
                        schoolNameById = schoolNameMap,
                        driftedIds = drifted
                    )
                    val dir = File(appContext.cacheDir, "marksheet_register").apply { mkdirs() }
                    val out = File(dir, "Marksheet_Register_${System.currentTimeMillis()}.csv")
                    out.writeText("\uFEFF$csv", Charsets.UTF_8)
                    out
                }
                feedbackController.showSuccess(p10Fmt(isHindi, "CSV एक्सपोर्ट हुई ({0} रिकॉर्ड)", "CSV exported ({0} records)", records.size))
                onReady(file)
            } catch (e: Exception) {
                feedbackController.showError(friendlyFirestoreErrorMessage(e, p10Label(isHindi, "CSV एक्सपोर्ट विफल रहा।", "CSV export failed.")))
            }
        }
    }
}
