package com.example.ui
import com.example.domain.i18n.suiteUiStr

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudOrgSettings
import com.example.domain.BackupExportDataset
import com.example.domain.BackupExportScope
import com.example.domain.BackupExportZipEngine
import com.example.domain.BackupExportZipResult
import com.example.domain.BulkImportExecutionReport
import com.example.domain.BulkImportPreviewRow
import com.example.domain.BulkImportProgressState
import com.example.domain.BulkStudentImportEngine
import com.example.domain.CalendarHoliday
import com.example.domain.ImportRowAction
import com.example.domain.NewSessionDataGuardSummary
import com.example.domain.OrgAccessEvaluator
import com.example.domain.ParsedTabularFile
import com.example.domain.PromotionEngine
import com.example.domain.PromotionRecord
import com.example.domain.SessionBackupAccessEvaluator
import com.example.domain.SessionCopyOptions
import com.example.domain.SessionTransitionEngine
import com.example.domain.SessionTransitionRecord
import com.example.domain.StudentPromotionDraft
import com.example.domain.UndoEligibilityResult
import com.example.util.PromotionRegisterPdfBundle
import com.example.util.SessionPromotionAndImportPdfGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// =============================================================================
// SESSION PROMOTION, BULK STUDENT IMPORT (CSV/XLSX), & BACKUP ZIP EXPORT
// VIEWMODEL EXTENSIONS
// =============================================================================

fun SchoolViewModel.effectiveClassOrderForActiveSchool(): List<String> {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val schoolClasses = state.schoolClasses.filter { it.schoolId == state.activeSchool.id }
    val saved = state.schoolClassOrders.firstOrNull { it.schoolId == schoolDocId }
    return SessionTransitionEngine.effectiveClassOrder(schoolClasses, saved)
}

fun SchoolViewModel.saveClassOrderForActiveSchool(
    orderedNames: List<String>,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (!SessionBackupAccessEvaluator.canEditSessionPromotion(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "सत्र और पदोन्नति सेटिंग संपादित करने की अनुमति नहीं है।", "You do not have permission to edit Session & Promotion settings.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val res = sessionBackupRepo.saveSchoolClassOrder(
        orgId = orgId,
        schoolId = schoolDocId,
        orderedClassNames = orderedNames,
        actorName = actorName
    )
    res.onSuccess {
        val msg = p10Label(hi, "कक्षा पदोन्नति क्रम सेव हो गया।", "Class promotion order saved.")
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: p10Label(hi, "कक्षा क्रम सेव नहीं हो सका।", "Could not save class order.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.buildPromotionDraftsForActiveSchool(
    fromSession: String,
    classOrder: List<String> = effectiveClassOrderForActiveSchool()
): List<StudentPromotionDraft> {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) return emptyList()

    val schoolId = state.activeSchool.id
    val studentsInSession = state.allStudents
        .filter { it.schoolId == schoolId && it.session.equals(fromSession, ignoreCase = true) }
        .map { st ->
            val docId = state.studentDocIdByLongId[st.id] ?: "stu_${st.id}"
            docId to st
        }

    val subjectsByClass = state.schoolClasses
        .filter { it.schoolId == schoolId }
        .associate { cls ->
            val subs = state.subjects
                .filter { it.classGroupId == cls.classGroupId }
                .sortedBy { it.sortOrder }
                .map { it.name }
            cls.name to subs
        }

    val marksByStudentId = state.allMarks.groupBy { it.studentId }
    val oldFeeStructure = state.effectivePhase14FeeStructures.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(fromSession, ignoreCase = true)
    }
    val oldOverrides = state.effectivePhase14FeeOverrides
        .filter { it.schoolId == schoolDocId && it.session.equals(fromSession, ignoreCase = true) }
        .associateBy { it.studentId }
    val oldReceipts = state.effectivePhase14FeeReceipts
        .filter { it.schoolId == schoolDocId && it.session.equals(fromSession, ignoreCase = true) }
        .groupBy { it.studentId }

    return PromotionEngine.buildPromotionDraftsForSchool(
        schoolDocId = schoolDocId,
        fromSession = fromSession,
        studentsInFromSession = studentsInSession,
        subjectsByClassName = subjectsByClass,
        marksByStudentId = marksByStudentId,
        passPercent = state.settings.passPercent,
        classOrder = classOrder,
        oldFeeStructure = oldFeeStructure,
        oldFeeOverridesByStudentDocId = oldOverrides,
        oldReceiptsByStudentDocId = oldReceipts
    )
}

fun SchoolViewModel.applyNewSessionAndPromotion(
    fromSession: String,
    toSession: String,
    startDateIso: String,
    endDateIso: String,
    copyOptions: SessionCopyOptions,
    drafts: List<StudentPromotionDraft>,
    editedHolidays: List<CalendarHoliday>?,
    startFromBatchIndex: Int = 0,
    onResult: (Result<SessionTransitionRecord>) -> Unit
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    val schoolRecord = activeSchoolRecord(state.activeSchool.id)
    if (schoolDocId.isBlank() || schoolRecord == null) {
        val msg = p10Label(hi, "कृपया पहले एक सक्रिय स्कूल चुनें।", "Please select an active school first.")
        val err = IllegalStateException(msg)
        emitMessage(msg)
        onResult(Result.failure(err))
        return
    }
    if (!SessionBackupAccessEvaluator.canEditSessionPromotion(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "सत्र और पदोन्नति के लिए संपादन अनुमति नहीं है।", "You do not have edit access for Session and Promotion.")
        val err = SecurityException(msg)
        emitMessage(msg)
        onResult(Result.failure(err))
        return
    }
    val validationError = SessionTransitionEngine.validateSessionNameAndDates(fromSession, toSession, startDateIso, endDateIso)
    if (validationError != null) {
        emitMessage(validationError)
        onResult(Result.failure(IllegalArgumentException(validationError)))
        return
    }

    val actorUid = currentUserId
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val nowMs = System.currentTimeMillis()
    val classIdByName = state.schoolClasses
        .filter { it.schoolId == state.activeSchool.id }
        .associate { it.name to it.id }
    val classDocIdByName = schoolRecord.classes.associate { it.name to it.id }

    val planResult = PromotionEngine.buildPromotionBatches(
        drafts = drafts,
        schoolId = schoolDocId,
        schoolStableId = state.activeSchool.id,
        fromSession = fromSession,
        toSession = toSession,
        classIdByClassName = classIdByName,
        confirmedByUid = actorUid,
        confirmedByName = actorName,
        confirmedAtMs = nowMs,
        batchSize = 25
    )

    val plan = planResult.getOrElse { err ->
        emitMessage(err.message ?: p10Label(hi, "अभी पदोन्नति लागू नहीं की जा सकती।", "Cannot apply promotion yet."))
        onResult(Result.failure(err))
        return
    }

    val oldFeeStruct = state.effectivePhase14FeeStructures.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(fromSession, ignoreCase = true)
    }
    val copiedFeeStruct = if (copyOptions.copyFeeStructure) {
        SessionTransitionEngine.copyFeeStructureForNewSession(
            oldStructure = oldFeeStruct,
            schoolId = schoolDocId,
            toSession = toSession,
            classNames = schoolRecord.classes.map { it.name }
        )
    } else null

    val oldCal = state.effectivePhase14SchoolCalendars.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(fromSession, ignoreCase = true)
    }
    val copiedCal = if (copyOptions.copySchoolCalendar) {
        SessionTransitionEngine.copySchoolCalendarForNewSession(
            oldCalendar = oldCal,
            schoolId = schoolDocId,
            toSession = toSession,
            startDateIso = startDateIso,
            endDateIso = endDateIso,
            editedHolidays = editedHolidays
        )
    } else null

    val currentCloudSettings = state.activeOrg?.settings ?: CloudOrgSettings.fromEntity(state.settings)
    val applyResult = sessionBackupRepo.applySessionStartAndPromotionBatched(
        orgId = orgId,
        schoolId = schoolDocId,
        fromSession = fromSession,
        toSession = toSession,
        startDateIso = startDateIso,
        endDateIso = endDateIso,
        copyOptions = copyOptions,
        plan = plan,
        copiedFeeStructure = copiedFeeStruct,
        copiedCalendar = copiedCal,
        classDocIdByClassName = classDocIdByName,
        currentSettings = currentCloudSettings,
        actorName = actorName,
        startFromBatchIndex = startFromBatchIndex
    )

    applyResult.onSuccess { rec ->
        _filter.value = _filter.value.copy(session = toSession, selectedStudentId = null)
        scheduleBusSummarySyncForSchool(
            schoolDocId = schoolDocId,
            trigger = com.example.domain.BusSummaryTrigger.STUDENT_PROFILE_EDIT
        )
        if (com.example.data.cloud.PromotionContinuityFlags.isV2Enabled()) {
            val oldDocIds = plan.chunks.flatMap { chunk ->
                chunk.items.map { it.oldStudentDocId }
            }
            applyPromotionBusViewerCacheCleanup(
                publisher = busViewerPublisher,
                oldChildKeys = oldDocIds,
                v2Enabled = true
            )
            scheduleBusViewersSyncForSchool(
                schoolDocId = schoolDocId,
                trigger = com.example.domain.BusViewerTrigger.STUDENT_LEFT_OR_ARCHIVE
            )
        }
        if (com.example.data.cloud.PromotionContinuityFlags.isCarryParentLinksActive()) {
            val continuityRows = plan.chunks.flatMap { chunk ->
                chunk.items.map { item ->
                    com.example.domain.PromotionContinuityInputRow(
                        oldChildKey = item.oldStudentDocId,
                        newChildKey = item.newStudentDocId,
                        decision = item.promotionRecord.decision,
                        toClassName = item.student.className,
                        toSection = item.student.section,
                        toRollNo = item.student.rollNo,
                        childName = item.student.name,
                        schoolDisplayName = state.activeSchool.name
                    )
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                val carryRes = com.example.data.cloud.PromotionContinuityRepository()
                    .carryParentLinksForPromotion(
                        orgId = orgId,
                        schoolId = schoolDocId,
                        rows = continuityRows
                    )
                carryRes.onSuccess { summary ->
                    if (!summary.skippedFlagOff && (summary.carriedCount > 0 || summary.detachedCount > 0)) {
                        scheduleBusViewersSyncForSchool(
                            schoolDocId = schoolDocId,
                            trigger = com.example.domain.BusViewerTrigger.STUDENT_TRANSPORT_CHANGE,
                            forceLookup = true
                        )
                        emitMessage(
                            p10Fmt(
                                uiState.value.phase10HindiLabels,
                                "अभिभावक लिंक स्थानांतरित: {0}, पुराने कार्ड अलग किए: {1}।",
                                "Parent links carried: {0}, old cards detached: {1}.",
                                summary.carriedCount,
                                summary.detachedCount
                            )
                        )
                    }
                }.onFailure { err ->
                    emitMessage(
                        p10Fmt(
                            uiState.value.phase10HindiLabels,
                            "पदोन्नति सेव हो गई; अभिभावक लिंक स्थानांतरण सुरक्षित रूप से पुनः प्रयास किया जा सकता है ({0})।",
                            "Promotion saved; parent link carry can be retried safely ({0}).",
                            err.message ?: p10Label(uiState.value.phase10HindiLabels, "त्रुटि", "error")
                        )
                    )
                }
            }
        }
        if (com.example.data.cloud.PromotionContinuityFlags.isCarryAuxActive()) {
            val auxRows = plan.chunks.flatMap { chunk ->
                chunk.items.map { item ->
                    com.example.domain.AuxCarryInputRow(
                        oldStudentDocId = item.oldStudentDocId,
                        newStudentDocId = item.newStudentDocId,
                        decision = item.promotionRecord.decision,
                        newStudentName = item.student.name,
                        newAdmNo = item.student.admNo,
                        newClassName = item.student.className,
                        newSection = item.student.section
                    )
                }
            }
            launchAuxCarryAfterPromotion(
                schoolDocId = schoolDocId,
                fromSession = fromSession,
                toSession = toSession,
                rows = auxRows,
                copyConcessionsAndInstallments = copyOptions.copyConcessionsAndInstallments,
                actorName = actorName
            )
        }
        emitMessage(
            p10Fmt(
                hi,
                "सत्र {0} शुरू हुआ! {1} पदोन्नत, {2} रोके गए, {3} पूर्व-छात्र।",
                "Session {0} started! {1} promoted, {2} detained, {3} alumni.",
                toSession,
                rec.promotedCount + rec.gracePromotedCount,
                rec.detainedCount,
                rec.passedOutCount
            )
        )
    }.onFailure { err ->
        emitMessage(err.message ?: p10Label(hi, "नया सत्र लागू नहीं हो सका।", "Failed to apply new session."))
    }
    onResult(applyResult)
}

fun SchoolViewModel.evaluateUndoForTransition(transition: SessionTransitionRecord): UndoEligibilityResult {
    val state = uiState.value
    val isOwner = SessionBackupAccessEvaluator.canUndoSessionStart(state.accessProfile)
    val createdSet = transition.createdStudentDocIds.toSet()

    val studentsInNewSession = state.allStudents.filter {
        it.schoolId == state.activeSchool.id && it.session.equals(transition.toSession, ignoreCase = true)
    }
    val newSessionStudentIds = studentsInNewSession.map { it.id }.toSet()
    val marksCount = state.allMarks.count { it.studentId in newSessionStudentIds }
    val attCount = state.studentAttendanceSheets.count {
        it.schoolId == transition.schoolId && it.session.equals(transition.toSession, ignoreCase = true)
    }
    val receiptsCount = state.effectivePhase14FeeReceipts.count {
        it.schoolId == transition.schoolId && it.session.equals(transition.toSession, ignoreCase = true)
    }
    val manualStudentsCount = studentsInNewSession.count { st ->
        val docId = state.studentDocIdByLongId[st.id].orEmpty()
        docId.isNotBlank() && docId !in createdSet
    }
    val certsCount = state.schoolCertificates.count {
        it.schoolId == transition.schoolId && it.session.equals(transition.toSession, ignoreCase = true)
    }

    val guard = NewSessionDataGuardSummary(
        marksEnteredCount = marksCount,
        attendanceSheetsCount = attCount,
        feeReceiptsCount = receiptsCount,
        manuallyAddedStudentsCount = manualStudentsCount,
        certificatesCount = certsCount
    )
    return SessionTransitionEngine.evaluateUndoEligibility(
        transition = transition,
        nowMs = System.currentTimeMillis(),
        isOwner = isOwner,
        guardSummary = guard
    )
}

fun SchoolViewModel.undoSessionStartAsOwner(
    transition: SessionTransitionRecord,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val eligibility = evaluateUndoForTransition(transition)
    if (!eligibility.allowed) {
        val reason = p10Label(hi, eligibility.reasonHi, eligibility.reasonEn)
        emitMessage(reason)
        onResult(false, reason)
        return
    }
    val currentSettings = state.activeOrg?.settings ?: CloudOrgSettings.fromEntity(state.settings)
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val undoAction: () -> Unit = {
        val res = sessionBackupRepo.undoOrRollbackTransition(
            orgId = orgId,
            transition = transition,
            isOwnerUndo = true,
            currentSettings = currentSettings,
            actorName = actorName
        )
        res.onSuccess {
            val restored = transition.previousCurrentSession.ifBlank { transition.fromSession }
            _filter.value = _filter.value.copy(session = restored, selectedStudentId = null)
            val msg = p10Fmt(hi, "सत्र {0} वापस लिया गया। {1} पुनर्स्थापित हुआ।", "Session {0} undone. Restored {1}.", transition.toSession, restored)
            emitMessage(msg)
            onResult(true, msg)
        }.onFailure { err ->
            val msg = err.message ?: p10Label(hi, "सत्र प्रारंभ वापस नहीं लिया जा सका।", "Could not undo session start.")
            emitMessage(msg)
            onResult(false, msg)
        }
    }
    if (com.example.data.cloud.PromotionContinuityFlags.isCarryParentLinksActive() ||
        com.example.data.cloud.PromotionContinuityFlags.isCarryAuxActive()
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (com.example.data.cloud.PromotionContinuityFlags.isCarryParentLinksActive()) {
                com.example.data.cloud.PromotionContinuityRepository()
                    .undoCarriedLinksForTransition(
                        orgId = orgId,
                        schoolId = transition.schoolId,
                        transitionId = transition.id
                    )
            }
            if (com.example.data.cloud.PromotionContinuityFlags.isCarryAuxActive()) {
                undoAuxCarrySuspend(transition = transition, actorName = actorName)
            }
            withContext(Dispatchers.Main) { undoAction() }
        }
    } else {
        undoAction()
    }
}

fun SchoolViewModel.rollbackIncompleteTransition(
    transition: SessionTransitionRecord,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!SessionBackupAccessEvaluator.canEditSessionPromotion(state.accessProfile, transition.schoolId)) {
        val msg = p10Label(hi, "इस सत्र प्रारंभ को रोलबैक करने की अनुमति नहीं है।", "You do not have permission to roll back this session start.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val currentSettings = state.activeOrg?.settings ?: CloudOrgSettings.fromEntity(state.settings)
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val rollbackAction: () -> Unit = {
        val res = sessionBackupRepo.undoOrRollbackTransition(
            orgId = orgId,
            transition = transition,
            isOwnerUndo = false,
            currentSettings = currentSettings,
            actorName = actorName
        )
        res.onSuccess {
            val msg = p10Label(hi, "अधूरा सत्र प्रारंभ सफलतापूर्वक रोलबैक हुआ।", "Incomplete session start rolled back cleanly.")
            emitMessage(msg)
            onResult(true, msg)
        }.onFailure { err ->
            val msg = err.message ?: p10Label(hi, "रोलबैक विफल रहा।", "Rollback failed.")
            emitMessage(msg)
            onResult(false, msg)
        }
    }
    if (com.example.data.cloud.PromotionContinuityFlags.isCarryParentLinksActive() ||
        com.example.data.cloud.PromotionContinuityFlags.isCarryAuxActive()
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (com.example.data.cloud.PromotionContinuityFlags.isCarryParentLinksActive()) {
                com.example.data.cloud.PromotionContinuityRepository()
                    .undoCarriedLinksForTransition(
                        orgId = orgId,
                        schoolId = transition.schoolId,
                        transitionId = transition.id
                    )
            }
            if (com.example.data.cloud.PromotionContinuityFlags.isCarryAuxActive()) {
                undoAuxCarrySuspend(transition = transition, actorName = actorName)
            }
            withContext(Dispatchers.Main) { rollbackAction() }
        }
    } else {
        rollbackAction()
    }
}

fun SchoolViewModel.generatePromotionRegisterPdfFile(
    fromSession: String,
    toSession: String,
    className: String,
    records: List<PromotionRecord>,
    onResult: (Result<File>) -> Unit
) {
    val state = uiState.value
    val school = state.activeSchool
    val confirmer = records.firstOrNull()?.confirmedByName?.ifBlank { state.currentMember?.name.orEmpty() }
        ?: state.currentMember?.name.orEmpty()
    val confirmedAt = records.maxOfOrNull { it.confirmedAtMs } ?: System.currentTimeMillis()
    viewModelScope.launch {
        val res = feedbackController.withLoading(p10Label(state.phase10HindiLabels, "पदोन्नति रजिस्टर PDF बन रही है…", "Generating Promotion Register PDF…")) {
            withContext(Dispatchers.IO) {
                runCatching {
                    SessionPromotionAndImportPdfGenerator.generatePromotionRegisterPdf(
                        context = appContext,
                        bundle = PromotionRegisterPdfBundle(
                            school = school,
                            fromSession = fromSession,
                            toSession = toSession,
                            className = className,
                            records = records,
                            confirmedByName = confirmer,
                            confirmedAtMs = confirmedAt
                        )
                    )
                }
            }
        }
        onResult(res)
    }
}

// =============================================================================
// BULK STUDENT IMPORT (CSV & XLSX) — Owner ONLY
// =============================================================================

fun SchoolViewModel.parseStudentImportFileUri(
    uri: Uri,
    displayName: String,
    onResult: (Result<ParsedTabularFile>) -> Unit
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!SessionBackupAccessEvaluator.canUseBulkStudentImport(state.accessProfile)) {
        val msg = suiteUiStr(isHi, "बल्क छात्र इम्पोर्ट केवल संस्था स्वामी के लिए है।", "Only the Owner can use Bulk Student Import.")
        feedbackController.showError(msg)
        onResult(Result.failure(SecurityException(msg)))
        return
    }
    viewModelScope.launch {
        val loadingMsg = suiteUiStr(isHi, "इम्पोर्ट फ़ाइल पढ़ी जा रही है…", "Reading student import file…")
        val res = feedbackController.withLoading(loadingMsg) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val lower = displayName.lowercase(Locale.US)
                    val mime = appContext.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()
                    val isXlsx = lower.endsWith(".xlsx") || mime.contains("spreadsheetml")
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        if (isXlsx) {
                            BulkStudentImportEngine.parseXlsxStream(stream, displayName).getOrThrow()
                        } else {
                            val bytes = stream.readBytes()
                            BulkStudentImportEngine.parseCsvBytes(bytes, displayName).getOrThrow()
                        }
                    } ?: throw IllegalArgumentException("Could not open the selected file.")
                }
            }
        }
        res.onFailure { err ->
            feedbackController.showError(err.message ?: suiteUiStr(isHi, "फ़ाइल पढ़ी नहीं जा सकी।", "Could not read file."))
        }
        onResult(res)
    }
}

fun SchoolViewModel.commitBulkStudentImportRows(
    session: String,
    fileName: String,
    previewRows: List<BulkImportPreviewRow>,
    updateMatchingEnabled: Boolean,
    onlyRowNumbers: Set<Int>? = null,
    overwriteExistingNonEmpty: Boolean = false,
    onProgress: (BulkImportProgressState) -> Unit = {},
    onResult: (Result<BulkImportExecutionReport>) -> Unit
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    val schoolRecord = activeSchoolRecord(state.activeSchool.id)
    if (schoolDocId.isBlank() || schoolRecord == null) {
        val msg = suiteUiStr(isHi, "कृपया पहले स्कूल चुनें।", "Please select a school first.")
        feedbackController.showError(msg)
        onResult(Result.failure(IllegalStateException(msg)))
        return
    }
    if (!SessionBackupAccessEvaluator.canUseBulkStudentImport(state.accessProfile)) {
        val msg = suiteUiStr(isHi, "बल्क छात्र इम्पोर्ट केवल संस्था स्वामी कर सकते हैं।", "Only the Owner can import students in bulk.")
        feedbackController.showError(msg)
        onResult(Result.failure(SecurityException(msg)))
        return
    }
    val targetRows = if (onlyRowNumbers == null) previewRows else previewRows.filter { it.rowNumber in onlyRowNumbers }
    val addCount = targetRows.count { it.action == ImportRowAction.ADD }
    val updateCount = targetRows.count { it.action == ImportRowAction.UPDATE }
    val importEval = evaluateBulkImportForPlan(addRowsCount = addCount, updateRowsCount = updateCount)
    if (!importEval.allowed) {
        val nextName = importEval.recommendedPlan.displayName(isHi)
        val msg = p10Fmt(
            isHi,
            "{0} पंक्तियाँ वर्तमान प्लान सीमा ({1}/{2}) से अधिक हैं। मौजूदा छात्रों का अपडेट चालू रहेगा; नए छात्र जोड़ने के लिए {3} प्लान चुनें।",
            "{0} row(s) exceed current plan limit ({1}/{2}). Existing student updates remain allowed; upgrade to {3} to add new rows.",
            importEval.rowsOverLimit,
            importEval.activeCount,
            importEval.currentLimit,
            nextName
        )
        feedbackController.showError(msg)
        onResult(Result.failure(IllegalStateException(msg)))
        return
    }
    val existingByDocId = state.allStudents
        .filter { it.schoolId == state.activeSchool.id }
        .associateBy { state.studentDocIdByLongId[it.id] ?: "stu_${it.id}" }
    val classDocIdByName = schoolRecord.classes.associate { it.name to it.id }
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val hadStudentInfoPayload = targetRows.any { it.values.hasAnyStudentInfoValues() }

    viewModelScope.launch {
        val res = sessionBackupRepo.commitBulkStudentImport(
            orgId = orgId,
            schoolId = schoolDocId,
            schoolStableId = state.activeSchool.id,
            schoolName = state.activeSchool.name,
            session = session,
            fileName = fileName,
            previewRows = previewRows,
            existingStudentsByDocId = existingByDocId,
            classDocIdByClassName = classDocIdByName,
            updateMatchingEnabled = updateMatchingEnabled,
            actorName = actorName,
            onlyRowNumbers = onlyRowNumbers,
            overwriteExistingNonEmpty = overwriteExistingNonEmpty,
            cachedStudentInfoByDocId = state.studentInfoByDocId,
            allStudentInfoLoadedForSchool = schoolDocId in state.studentInfoLoadedSchools,
            onProgress = { progress ->
                withContext(Dispatchers.Main.immediate) {
                    onProgress(progress)
                }
            }
        )
        res.onSuccess { rep ->
            if (rep.addedCount > 0 || rep.updatedCount > 0) {
                scheduleBusSummarySyncForSchool(
                    schoolDocId = schoolDocId,
                    trigger = com.example.domain.BusSummaryTrigger.STUDENT_PROFILE_EDIT
                )
            }
            if (hadStudentInfoPayload && (rep.addedCount > 0 || rep.updatedCount > 0)) {
                val wasSchoolLoaded = schoolDocId in _studentInfoLoadedSchools.value
                _studentInfoLoadedSchools.value = _studentInfoLoadedSchools.value - schoolDocId
                if (wasSchoolLoaded) {
                    ensureAllStudentInfoLoadedForSchool(schoolDocId, forceRefresh = true)
                }
            }
            if (rep.hasChunkFailures) {
                val msg = p10Fmt(
                    isHi,
                    "{0} छात्र सहेजे गए, पर {1} पंक्तियाँ विफल रहीं। केवल विफल पंक्तियाँ पुनः प्रयास करें।",
                    "Saved {0} row(s), but {1} row(s) failed. Use 'Retry failed rows only'.",
                    rep.addedCount + rep.updatedCount,
                    rep.failedRowNumbers.size
                )
                feedbackController.showError(msg)
            } else {
                val msg = p10Fmt(
                    isHi,
                    "इम्पोर्ट पूरा: {0} जोड़े, {1} अपडेट, {2} छोड़े गए।",
                    "Import complete: {0} added, {1} updated, {2} skipped.",
                    rep.addedCount,
                    rep.updatedCount,
                    rep.skippedCount
                )
                feedbackController.showSuccess(msg)
            }
        }.onFailure { err ->
            feedbackController.showError(
                err.message ?: suiteUiStr(isHi, "बल्क छात्र इम्पोर्ट विफल रहा।", "Bulk student import failed.")
            )
        }
        onResult(res)
    }
}

fun SchoolViewModel.generateBulkImportReportPdfFile(
    report: BulkImportExecutionReport,
    onResult: (Result<File>) -> Unit
) {
    val isHi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        val res = feedbackController.withLoading(suiteUiStr(isHi, "इम्पोर्ट रिपोर्ट PDF बन रही है…", "Generating Import Report PDF…")) {
            withContext(Dispatchers.IO) {
                runCatching { SessionPromotionAndImportPdfGenerator.generateBulkImportReportPdf(appContext, report) }
            }
        }
        onResult(res)
    }
}

fun SchoolViewModel.generateBulkImportErrorReportPdfFile(
    schoolName: String,
    session: String,
    fileName: String,
    previewRows: List<BulkImportPreviewRow>,
    onResult: (Result<File>) -> Unit
) {
    val isHi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        val res = feedbackController.withLoading(suiteUiStr(isHi, "त्रुटि रिपोर्ट PDF बन रही है…", "Generating Error Report PDF…")) {
            withContext(Dispatchers.IO) {
                runCatching {
                    SessionPromotionAndImportPdfGenerator.generateBulkImportErrorReportPdf(
                        context = appContext,
                        schoolName = schoolName,
                        session = session,
                        fileName = fileName,
                        previewRows = previewRows
                    )
                }
            }
        }
        onResult(res)
    }
}

// =============================================================================
// BACKUP & EXPORT ZIP (Owner ONLY; Salary CSV Owner ONLY)
// =============================================================================

fun SchoolViewModel.buildBackupExportZip(
    scope: BackupExportScope,
    onResult: (Result<BackupExportZipResult>) -> Unit
) {
    val initialState = uiState.value
    val hi = initialState.phase10HindiLabels
    if (!SessionBackupAccessEvaluator.canUseBackupExport(initialState.accessProfile)) {
        val msg = p10Label(hi, "डेटा बैकअप केवल संस्था स्वामी एक्सपोर्ट कर सकते हैं।", "Only the Owner can export a data backup.")
        onResult(Result.failure(SecurityException(msg)))
        return
    }

    viewModelScope.launch {
        feedbackController.withLoading(p10Label(hi, "बैकअप ZIP बन रही है…", "Building Backup ZIP…")) {
            withModuleDemandAndReady(
                ModuleKey.SESSION_BACKUP,
                ModuleKey.CERTIFICATES,
                ModuleKey.SALARY,
                ModuleKey.CO_SCHOLASTIC_TERM,
                ModuleKey.MARKSHEET_REGISTER
            ) {
                awaitFullSessionStudentAttendanceLoaded(uiState.value.filter.session)
                val state = uiState.value
                val activeSchoolId = state.activeSchool.id
                val activeSchoolDocId = state.activeSchoolDocId
                val selectedSchools = if (scope == BackupExportScope.ORGANISATION) {
                    state.schools
                } else {
                    state.schools.filter { it.id == activeSchoolId }
                }
                val selectedSchoolIds = selectedSchools.map { it.id }.toSet()
                val selectedSchoolDocIds = selectedSchools.mapNotNull { state.schoolDocIdByLongId[it.id] }.toSet()

                val studentsPairs = state.allStudents
                    .filter { it.schoolId in selectedSchoolIds }
                    .map { st -> (state.studentDocIdByLongId[st.id] ?: "stu_${st.id}") to st }
                val selectedStudentLongIds = studentsPairs.map { it.second.id }.toSet()

                val includeSalary = SessionBackupAccessEvaluator.canIncludeSalaryInBackup(state.accessProfile)

                val dataset = BackupExportDataset(
                    orgName = state.activeOrg?.name ?: state.activeSchool.name,
                    scope = scope,
                    schools = selectedSchools,
                    schoolDocIdByStableId = state.schoolDocIdByLongId,
                    classGroups = state.classGroups.filter { it.schoolId in selectedSchoolIds },
                    schoolClasses = state.schoolClasses.filter { it.schoolId in selectedSchoolIds },
                    subjects = state.subjects.filter { it.schoolId in selectedSchoolIds },
                    students = studentsPairs,
                    marks = state.allMarks.filter { it.studentId in selectedStudentLongIds },
                    feeStructures = state.effectivePhase14FeeStructures.filter { it.schoolId in selectedSchoolDocIds },
                    feeOverrides = state.effectivePhase14FeeOverrides.filter { it.schoolId in selectedSchoolDocIds },
                    feeReceipts = state.effectivePhase14FeeReceipts.filter { it.schoolId in selectedSchoolDocIds },
                    attendanceSheets = state.studentAttendanceSheets.filter { it.schoolId in selectedSchoolDocIds },
                    teachers = state.effectivePhase12Teachers.filter { t ->
                        t.schoolIds.isEmpty() || t.schoolIds.any { it in selectedSchoolDocIds }
                    },
                    cashBookEntries = state.cashBookEntries.filter { it.schoolId in selectedSchoolDocIds },
                    certificates = state.schoolCertificates.filter { it.schoolId in selectedSchoolDocIds },
                    salaryMonthlyRecords = if (includeSalary) {
                        state.salaryMonthlyRecords.filter { it.schoolId in selectedSchoolDocIds }
                    } else emptyList(),
                    marksheetRegisters = state.marksheetRegisters.filter { it.schoolId in selectedSchoolDocIds },
                    curriculumPlans = selectedSchoolDocIds.flatMap { schId ->
                        curriculumRepo.fetchPlansForSchool(orgId, schId).getOrNull()
                            ?: state.curriculumPlansForSchool(schId)
                    },
                    libraryBooks = selectedSchoolDocIds.flatMap { schId ->
                        libraryRepo.fetchBooksForSchool(orgId, schId).getOrNull()
                            ?: state.libraryBooksForSchool(schId)
                    },
                    libraryLoans = selectedSchoolDocIds.flatMap { schId ->
                        libraryRepo.fetchLoansForSchool(orgId, schId).getOrNull()
                            ?: state.libraryLoansForSchool(schId)
                    },
                    driverLinks = selectedSchoolDocIds.flatMap { schId ->
                        driverLinkRepo.fetchBackupRecordsForSchool(orgId, schId).getOrDefault(emptyList())
                    },
                    activeSession = state.filter.session
                )

                val res = withContext(Dispatchers.IO) {
                    BackupExportZipEngine.buildBackupZip(
                        dataset = dataset,
                        actorMember = state.accessProfile
                    )
                }
                res.onSuccess { zipRes ->
                    val currentSettings = state.activeOrg?.settings ?: CloudOrgSettings.fromEntity(state.settings)
                    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
                    val actorRole = "OWNER"
                    sessionBackupRepo.recordBackupExport(
                        orgId = orgId,
                        scope = scope,
                        schoolId = if (scope == BackupExportScope.SCHOOL) activeSchoolDocId else "",
                        fileName = zipRes.fileName,
                        includedSalaryCsv = zipRes.includedSalaryCsv,
                        studentCount = zipRes.studentCount,
                        receiptCount = zipRes.receiptCount,
                        actorName = actorName,
                        actorRole = actorRole,
                        currentSettings = currentSettings
                    )
                }
                onResult(res)
            }
        }
    }
}
