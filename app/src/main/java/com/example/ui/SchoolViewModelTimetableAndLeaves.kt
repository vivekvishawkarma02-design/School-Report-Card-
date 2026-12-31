package com.example.ui
import com.example.domain.i18n.suiteUiStr

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.domain.AppModule
import com.example.domain.AutoGenerateConfig
import com.example.domain.AutoGenerateEngine
import com.example.domain.AutoGenerateProgress
import com.example.domain.AutoGenerateResult
import com.example.domain.DayOfWeekCode
import com.example.domain.LeaveReason
import com.example.domain.LeaveStatus
import com.example.domain.LocalPendingLeaveSubEdit
import com.example.domain.LocalPendingTimetableEdit
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SubstituteCandidate
import com.example.domain.SubstitutionNeedItem
import com.example.domain.SubstitutionRecord
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import com.example.domain.TimetableRoomClashEngine
import com.example.util.ClassTimetablePrintBundle
import com.example.util.MasterClassSectionRow
import com.example.util.MasterTimetablePrintBundle
import com.example.util.PdfExportHelper
import com.example.util.SubstitutionPdfGenerator
import com.example.util.SubstitutionSlipPrintBundle
import com.example.util.TeacherTimetablePrintBundle
import com.example.util.TimetablePdfGenerator
import com.example.util.TimetablePrintOrientation
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// -------------------------------------------------------------------------
// PHASE 5: TIMETABLE MANUAL EDITING, COPY, LOCK/CLEAR & OFFLINE PDF EXPORT
// -------------------------------------------------------------------------
fun SchoolViewModel.saveTimetableCell(
    schoolDocId: String,
    className: String,
    section: String,
    day: DayOfWeekCode,
    slotId: String,
    subjectName: String,
    teacherId: String,
    locked: Boolean,
    onSaved: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "समय-सारणी में आपको केवल देखने का अधिकार है।", "You have view-only access to Timetable."))
        onSaved(false, p10Label(hi, "केवल देखने का अधिकार।", "View-only access."))
        return
    }
    val session = state.filter.session
    val cleanSection = section.trim().uppercase().ifBlank { "A" }
    val cellId = TimetableEngine.makeCellDocId(schoolDocId, session, className, cleanSection, day, slotId)
    val existingCell = state.timetableCells.firstOrNull { it.id == cellId }
    if (existingCell?.locked == true && locked) {
        // Allow saving if only content changed AFTER unlocking, block accidental overwrite if still locked & content differs
        val contentChanged = !existingCell.subjectName.equals(subjectName.trim(), ignoreCase = true) ||
            existingCell.teacherId != teacherId
        if (contentChanged) {
            val msg = p10Label(hi, "यह सेल लॉक है। विषय या शिक्षक बदलने के लिए पहले अनलॉक करें।", "This cell is locked. Unlock it first to change the subject or teacher.")
            emitMessage(msg)
            onSaved(false, msg)
            return
        }
    }
    val teacher = state.availableTimetableTeachers().firstOrNull { it.id == teacherId }
    val teacherName = teacher?.name.orEmpty()
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    val nowMs = System.currentTimeMillis()

    val candidate = TimetableCell(
        id = cellId,
        schoolId = schoolDocId,
        session = session,
        className = className.trim(),
        section = cleanSection,
        day = day,
        slotId = slotId,
        subjectName = subjectName.trim(),
        teacherId = teacherId.trim(),
        teacherName = teacherName,
        locked = locked,
        updatedByUid = currentUserId,
        updatedByName = editorName,
        clientEditedAtMs = nowMs
    )

    val validation = TimetableEngine.validateCellPlacement(
        candidate = candidate,
        existingCellsInSession = state.activeSessionTimetableCells,
        teachers = state.teachers,
        periodStructuresBySchool = state.effectivePeriodStructuresBySchool,
        classAssignments = state.classAssignments,
        subjectRules = state.subjectRules,
        schoolNamesById = state.schoolNamesByDocId,
        allowReplaceSameCellId = true,
        aliasSet = state.aliasSetForSchool(schoolDocId)
    )
    if (!validation.canSave) {
        val errMsg = validation.hardConflicts.first().message
        emitMessage(errMsg)
        onSaved(false, errMsg)
        return
    }

    offlinePrefs.upsertPendingTimetableEdit(
        uid = currentUserId,
        edit = LocalPendingTimetableEdit(
            orgId = orgId,
            cellId = cellId,
            schoolId = schoolDocId,
            session = session,
            className = candidate.className,
            section = cleanSection,
            dayWire = day.wireValue,
            slotId = slotId,
            localSubjectName = candidate.subjectName,
            localTeacherId = candidate.teacherId,
            localTeacherName = candidate.teacherName,
            localLocked = locked,
            wasCleared = false,
            clientEditedAtMs = nowMs
        )
    )

    timetableRepo.saveCell(
        orgId = orgId,
        cell = candidate,
        existsInCloud = existingCell != null,
        editorName = editorName,
        clientEditedAtMs = nowMs
    ).onSuccess {
        // Ensure school period layout is mirrored for view-only Timetable users
        val struct = state.periodStructuresBySchool[schoolDocId]
        if (struct != null && schoolDocId !in state.timetableLayoutsBySchool) {
            timetableRepo.mirrorSchoolLayoutNonBlocking(orgId, struct, existsInLayoutCollection = false)
        }
        val patchedCells = state.timetableCells.filterNot { it.id == candidate.id } + candidate
        scheduleChildSummarySyncForClass(
            schoolDocId = schoolDocId,
            session = session,
            className = candidate.className,
            section = cleanSection,
            trigger = com.example.domain.ChildSummaryTrigger.TIMETABLE,
            stateOverride = state.copy(timetableCells = patchedCells)
        )
        if (validation.softWarnings.isNotEmpty()) {
            emitMessage(p10Fmt(hi, "{1} के लिए {0} सेव हुआ ({2} हल्की चेतावनियाँ)।", "Saved {0} for {1} ({2} soft warning(s))", candidate.subjectName, candidate.classSectionLabel, validation.softWarnings.size))
        } else {
            emitMessage(p10Fmt(hi, "{1} के लिए {0} सेव हुआ।", "Saved {0} for {1}", candidate.subjectName, candidate.classSectionLabel))
        }
        onSaved(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "समय-सारणी सेल सेव नहीं हो सका।", "Could not save timetable cell."))
        emitMessage(msg)
        onSaved(false, msg)
    }
}

fun SchoolViewModel.toggleTimetableCellLock(cell: TimetableCell) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "समय-सारणी में आपको केवल देखने का अधिकार है।", "You have view-only access to Timetable."))
        return
    }
    val newLocked = !cell.locked
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    val nowMs = System.currentTimeMillis()
    offlinePrefs.upsertPendingTimetableEdit(
        uid = currentUserId,
        edit = LocalPendingTimetableEdit(
            orgId = orgId,
            cellId = cell.id,
            schoolId = cell.schoolId,
            session = cell.session,
            className = cell.className,
            section = cell.section,
            dayWire = cell.day.wireValue,
            slotId = cell.slotId,
            localSubjectName = cell.subjectName,
            localTeacherId = cell.teacherId,
            localTeacherName = cell.teacherName,
            localLocked = newLocked,
            wasCleared = false,
            clientEditedAtMs = nowMs
        )
    )
    timetableRepo.toggleCellLock(orgId, cell, newLocked, editorName, nowMs)
        .onSuccess { emitMessage(if (newLocked) p10Label(hi, "सेल लॉक किया गया।", "Cell locked") else p10Label(hi, "सेल अनलॉक किया गया।", "Cell unlocked")) }
        .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, p10Label(hi, "लॉक स्थिति अपडेट नहीं हो सकी।", "Could not update lock."))) }
}

fun SchoolViewModel.clearTimetableCell(cell: TimetableCell, onCleared: () -> Unit = {}) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "समय-सारणी में आपको केवल देखने का अधिकार है।", "You have view-only access to Timetable."))
        return
    }
    if (cell.locked) {
        emitMessage(p10Label(hi, "साफ़ करने से पहले इस सेल को अनलॉक करें।", "Unlock this cell first before clearing it."))
        return
    }
    offlinePrefs.upsertPendingTimetableEdit(
        uid = currentUserId,
        edit = LocalPendingTimetableEdit(
            orgId = orgId,
            cellId = cell.id,
            schoolId = cell.schoolId,
            session = cell.session,
            className = cell.className,
            section = cell.section,
            dayWire = cell.day.wireValue,
            slotId = cell.slotId,
            localSubjectName = "",
            localTeacherId = "",
            localTeacherName = "",
            localLocked = false,
            wasCleared = true,
            clientEditedAtMs = System.currentTimeMillis()
        )
    )
    timetableRepo.clearCell(orgId, cell)
        .onSuccess {
            val patchedCells = state.timetableCells.filterNot { it.id == cell.id }
            scheduleChildSummarySyncForClass(
                schoolDocId = cell.schoolId,
                session = cell.session,
                className = cell.className,
                section = cell.section,
                trigger = com.example.domain.ChildSummaryTrigger.TIMETABLE,
                stateOverride = state.copy(timetableCells = patchedCells)
            )
            emitMessage(p10Fmt(hi, "{0} {1} साफ़ किया गया।", "Cleared {0} {1}", cell.classSectionLabel, cell.day.shortLabel))
            onCleared()
        }
        .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, p10Label(hi, "सेल साफ़ नहीं हो सका।", "Could not clear cell."))) }
}

fun SchoolViewModel.copyTimetableCellToDays(
    sourceSchoolDocId: String,
    className: String,
    section: String,
    rowIndex: Int,
    subjectName: String,
    teacherId: String,
    targetDays: Collection<DayOfWeekCode>,
    onCompleted: (Int, List<String>) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "समय-सारणी में आपको केवल देखने का अधिकार है।", "You have view-only access to Timetable."))
        return
    }
    val structure = state.periodStructureForSchool(sourceSchoolDocId)
    val gridRows = TimetableEngine.buildGridRows(structure)
    val targetRow = gridRows.getOrNull(rowIndex)
    if (targetRow == null || !targetRow.isEditablePeriodRow) {
        emitMessage(p10Label(hi, "कॉपी करने के लिए अमान्य पीरियड पंक्ति।", "Invalid period row for copying."))
        return
    }
    val session = state.filter.session
    val cleanSection = section.trim().uppercase().ifBlank { "A" }
    val teacher = state.availableTimetableTeachers().firstOrNull { it.id == teacherId }
    val teacherName = teacher?.name.orEmpty()
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()

    val workingCells = state.activeSessionTimetableCells.toMutableList()
    var copiedCount = 0
    val blockedReasons = mutableListOf<String>()

    for (day in targetDays.distinct().sortedBy { it.sortOrder }) {
        val targetSlot = targetRow.slotByDay[day]
        if (targetSlot == null || !targetSlot.type.countsAsTeachingPeriod) {
            blockedReasons.add("${day.shortLabel}: no matching teaching period slot.")
            continue
        }
        val cellId = TimetableEngine.makeCellDocId(sourceSchoolDocId, session, className, cleanSection, day, targetSlot.id)
        val existing = workingCells.firstOrNull { it.id == cellId }
        if (existing?.locked == true) {
            blockedReasons.add("${day.shortLabel}: target cell is locked.")
            continue
        }
        val nowMs = System.currentTimeMillis()
        val candidate = TimetableCell(
            id = cellId,
            schoolId = sourceSchoolDocId,
            session = session,
            className = className.trim(),
            section = cleanSection,
            day = day,
            slotId = targetSlot.id,
            subjectName = subjectName.trim(),
            teacherId = teacherId.trim(),
            teacherName = teacherName,
            locked = false,
            updatedByUid = currentUserId,
            updatedByName = editorName,
            clientEditedAtMs = nowMs
        )
        val check = TimetableEngine.validateCellPlacement(
            candidate = candidate,
            existingCellsInSession = workingCells,
            teachers = state.teachers,
            periodStructuresBySchool = state.effectivePeriodStructuresBySchool,
            classAssignments = state.classAssignments,
            subjectRules = state.subjectRules,
            schoolNamesById = state.schoolNamesByDocId,
            allowReplaceSameCellId = true
        )
        if (!check.canSave) {
            blockedReasons.add("${day.shortLabel}: ${check.hardConflicts.first().message}")
            continue
        }
        offlinePrefs.upsertPendingTimetableEdit(
            uid = currentUserId,
            edit = LocalPendingTimetableEdit(
                orgId = orgId,
                cellId = cellId,
                schoolId = sourceSchoolDocId,
                session = session,
                className = candidate.className,
                section = cleanSection,
                dayWire = day.wireValue,
                slotId = targetSlot.id,
                localSubjectName = candidate.subjectName,
                localTeacherId = candidate.teacherId,
                localTeacherName = candidate.teacherName,
                localLocked = false,
                wasCleared = false,
                clientEditedAtMs = nowMs
            )
        )
        val res = timetableRepo.saveCell(orgId, candidate, existsInCloud = existing != null, editorName = editorName, clientEditedAtMs = nowMs)
        if (res.isSuccess) {
            workingCells.removeAll { it.id == cellId }
            workingCells.add(candidate)
            copiedCount++
        } else {
            blockedReasons.add("${day.shortLabel}: could not save.")
        }
    }

    if (copiedCount > 0) {
        val patchedCells = state.timetableCells.filterNot { c -> workingCells.any { it.id == c.id } } + workingCells
        scheduleChildSummarySyncForClass(
            schoolDocId = sourceSchoolDocId,
            session = session,
            className = className,
            section = cleanSection,
            trigger = com.example.domain.ChildSummaryTrigger.TIMETABLE,
            stateOverride = state.copy(timetableCells = patchedCells)
        )
    }

    val summary = if (blockedReasons.isNotEmpty()) {
        p10Fmt(hi, "{0} दिन में कॉपी किया गया • {1} छोड़े गए", "Copied to {0} day(s) • {1} skipped", copiedCount, blockedReasons.size)
    } else {
        p10Fmt(hi, "{0} दिन में कॉपी किया गया।", "Copied to {0} day(s)", copiedCount)
    }
    emitMessage(summary)
    onCompleted(copiedCount, blockedReasons)
}

// --- Timetable Offline PDF & Batch ZIP Export ---
fun SchoolViewModel.clearTimetablePdfPreview() {
    _timetablePdfState.value.previewPages.forEach { if (!it.isRecycled) it.recycle() }
    _timetablePdfState.value = TimetablePdfPreviewState()
}

private fun SchoolViewModel.buildClassPrintBundle(
    state: SchoolUiState,
    schoolDocId: String,
    className: String,
    section: String
): ClassTimetablePrintBundle? {
    val schoolLongId = state.schoolDocIdByLongId.entries.firstOrNull { it.value == schoolDocId }?.key ?: state.activeSchool.id
    val school = state.schools.firstOrNull { it.id == schoolLongId } ?: state.activeSchool
    val session = state.filter.session
    val cleanSec = section.trim().uppercase().ifBlank { "A" }
    val aliases = state.aliasSetForSchool(schoolDocId)
    val assignment = state.classAssignments.firstOrNull {
        it.schoolId == schoolDocId &&
            aliases.classesMatch(it.className, className) &&
            aliases.sectionsMatch(it.section, cleanSec, className)
    }
    val classTeacherName = assignment?.classTeacherId?.takeIf { it.isNotBlank() }?.let { ctId ->
        state.availableTimetableTeachers().firstOrNull { it.id == ctId }?.name.orEmpty()
    }.orEmpty()
    val cells = state.activeSessionTimetableCells.filter {
        it.schoolId == schoolDocId &&
            aliases.classesMatch(it.className, className) &&
            aliases.sectionsMatch(it.section, cleanSec, className)
    }
    val subjects = state.subjectsForClass(className, school.id)
    val progress = TimetableEngine.buildClassSubjectProgress(
        schoolId = schoolDocId,
        session = session,
        className = className,
        section = cleanSec,
        classSubjects = subjects,
        cellsInSession = state.activeSessionTimetableCells,
        classAssignments = state.classAssignments,
        aliasSet = aliases
    )
    return ClassTimetablePrintBundle(
        school = school,
        session = session,
        className = className,
        section = cleanSec,
        classTeacherName = classTeacherName,
        periodStructure = state.periodStructureForSchool(schoolDocId),
        cells = cells,
        subjectProgress = progress
    )
}

fun SchoolViewModel.generateClassTimetablePdf(
    schoolDocId: String,
    className: String,
    section: String,
    orientation: TimetablePrintOrientation
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val bundle = buildClassPrintBundle(state, schoolDocId, className, section) ?: return
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Class $className-$section Timetable",
        statusLabel = p10Fmt(hi, "A4 {0} बन रही है…", "Generating A4 {0}…", orientation.label),
        isLandscape = orientation == TimetablePrintOrientation.LANDSCAPE
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = TimetablePdfGenerator.generateClassTimetablePdf(appContext, listOf(bundle), orientation)
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = p10Fmt(hi, "तैयार ({0} पृष्ठ)", "Ready ({0} page)", totalPages),
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "PDF नहीं बन सकी।", "Failed to generate PDF")
            )
        }
    }
}

fun SchoolViewModel.generateBatchAllClassesTimetable(
    schoolDocId: String,
    orientation: TimetablePrintOrientation,
    includeZip: Boolean
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolLongId = state.schoolDocIdByLongId.entries.firstOrNull { it.value == schoolDocId }?.key ?: state.activeSchool.id
    val classes = state.classesForSchool(schoolLongId)
    val bundles = classes.flatMap { cls ->
        state.sectionsForSchoolClass(schoolLongId, cls.name).mapNotNull { sec ->
            buildClassPrintBundle(state, schoolDocId, cls.name, sec)
        }
    }
    if (bundles.isEmpty()) {
        emitMessage(p10Label(hi, "एक्सपोर्ट करने के लिए कोई कक्षा नहीं मिली।", "No classes found to export."))
        return
    }
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "All Classes (${bundles.size}) — ${state.schoolNameByDocId(schoolDocId)}",
        statusLabel = p10Fmt(hi, "{0} कक्षा समय-सारणी बन रही हैं…", "Generating {0} class timetable(s)…", bundles.size),
        progressTotal = bundles.size,
        isLandscape = orientation == TimetablePrintOrientation.LANDSCAPE
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val pdfFile = TimetablePdfGenerator.generateClassTimetablePdf(
                    context = appContext,
                    bundles = bundles,
                    orientation = orientation
                ) { cur, tot ->
                    _timetablePdfState.value = _timetablePdfState.value.copy(progressCurrent = cur, progressTotal = tot)
                }
                val zipFile = if (includeZip) {
                    TimetablePdfGenerator.generateBatchClassesZip(appContext, bundles, orientation)
                } else null
                val totalPages = PdfExportHelper.countPdfPages(pdfFile)
                val preview = PdfExportHelper.renderPdfPages(pdfFile, maxPagesToPreview = 12)
                listOf(pdfFile, zipFile, totalPages, preview)
            }
        }.onSuccess { res ->
            val pdfFile = res[0] as File
            val zipFile = res[1] as File?
            val totalPages = res[2] as Int
            @Suppress("UNCHECKED_CAST")
            val preview = res[3] as List<Bitmap>
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = if (zipFile != null) p10Fmt(hi, "तैयार ({0} पृष्ठ + ZIP)", "Ready ({0} page(s) + ZIP)", totalPages) else p10Fmt(hi, "तैयार ({0} पृष्ठ)", "Ready ({0} page(s))", totalPages),
                generatedFile = pdfFile,
                generatedZipFile = zipFile,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "बैच एक्सपोर्ट विफल रहा।", "Batch export failed")
            )
        }
    }
}

private fun SchoolViewModel.buildTeacherPrintBundle(
    state: SchoolUiState,
    teacherId: String
): TeacherTimetablePrintBundle? {
    val teacher = state.availableTimetableTeachers().firstOrNull { it.id == teacherId } ?: return null
    val summary = TimetableEngine.buildTeacherTimetable(
        teacherId = teacher.id,
        fallbackTeacherName = teacher.name,
        teacherProfile = state.teachers.firstOrNull { it.id == teacher.id },
        session = state.filter.session,
        cellsInSession = state.activeSessionTimetableCells,
        periodStructuresBySchool = state.effectivePeriodStructuresBySchool,
        schoolNamesById = state.schoolNamesByDocId
    )
    val primarySchoolDocId = teacher.schoolIds.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: state.activeSchoolDocId
    val primarySchoolLongId = state.schoolDocIdByLongId.entries.firstOrNull { it.value == primarySchoolDocId }?.key
        ?: state.activeSchool.id
    val primarySchool = state.schools.firstOrNull { it.id == primarySchoolLongId } ?: state.activeSchool
    return TeacherTimetablePrintBundle(
        primarySchool = primarySchool,
        session = state.filter.session,
        summary = summary,
        periodStructureForRows = state.periodStructureForSchool(primarySchoolDocId)
    )
}

fun SchoolViewModel.generateTeacherTimetablePdf(teacherId: String) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val bundle = buildTeacherPrintBundle(state, teacherId) ?: return
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Teacher Timetable — ${bundle.summary.teacherName}",
        statusLabel = p10Label(hi, "A4 लैंडस्केप बन रही है…", "Generating A4 Landscape…"),
        isLandscape = true
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = TimetablePdfGenerator.generateTeacherTimetablePdf(appContext, listOf(bundle))
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 6)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = p10Fmt(hi, "तैयार ({0} पृष्ठ)", "Ready ({0} page)", totalPages),
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "शिक्षक PDF नहीं बन सकी।", "Failed to generate Teacher PDF")
            )
        }
    }
}

fun SchoolViewModel.generateBatchAllTeachersTimetable(includeZip: Boolean) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val bundles = state.availableTimetableTeachers()
        .filter { it.active }
        .mapNotNull { buildTeacherPrintBundle(state, it.id) }
    if (bundles.isEmpty()) {
        emitMessage(p10Label(hi, "एक्सपोर्ट करने के लिए कोई सक्रिय शिक्षक नहीं है।", "No active teachers available to export."))
        return
    }
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "All Teachers (${bundles.size}) — Timetables",
        statusLabel = p10Fmt(hi, "{0} शिक्षक समय-सारणी बन रही हैं…", "Generating {0} teacher timetable(s)…", bundles.size),
        progressTotal = bundles.size,
        isLandscape = true
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val pdfFile = TimetablePdfGenerator.generateTeacherTimetablePdf(appContext, bundles) { cur, tot ->
                    _timetablePdfState.value = _timetablePdfState.value.copy(progressCurrent = cur, progressTotal = tot)
                }
                val zipFile = if (includeZip) {
                    TimetablePdfGenerator.generateBatchTeachersZip(appContext, bundles)
                } else null
                val totalPages = PdfExportHelper.countPdfPages(pdfFile)
                val preview = PdfExportHelper.renderPdfPages(pdfFile, maxPagesToPreview = 12)
                listOf(pdfFile, zipFile, totalPages, preview)
            }
        }.onSuccess { res ->
            val pdfFile = res[0] as File
            val zipFile = res[1] as File?
            val totalPages = res[2] as Int
            @Suppress("UNCHECKED_CAST")
            val preview = res[3] as List<Bitmap>
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = if (zipFile != null) p10Fmt(hi, "तैयार ({0} पृष्ठ + ZIP)", "Ready ({0} page(s) + ZIP)", totalPages) else p10Fmt(hi, "तैयार ({0} पृष्ठ)", "Ready ({0} page(s))", totalPages),
                generatedFile = pdfFile,
                generatedZipFile = zipFile,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "बैच शिक्षक एक्सपोर्ट विफल रहा।", "Batch teacher export failed")
            )
        }
    }
}

fun SchoolViewModel.generateMasterTimetablePdf(schoolDocId: String) {
    val state = uiState.value
    val schoolLongId = state.schoolDocIdByLongId.entries.firstOrNull { it.value == schoolDocId }?.key ?: state.activeSchool.id
    val school = state.schools.firstOrNull { it.id == schoolLongId } ?: state.activeSchool
    val groupsById = state.classGroupsForSchool(school.id).associateBy { it.id }
    val classes = state.classesForSchool(school.id)
    val teachersById = state.availableTimetableTeachers().associateBy { it.id }

    val rows = classes.flatMap { cls ->
        val grpName = groupsById[cls.classGroupId]?.name ?: "Classes"
        state.sectionsForSchoolClass(school.id, cls.name).map { sec ->
            val assignment = state.classAssignments.firstOrNull {
                it.schoolId == schoolDocId &&
                    it.className.equals(cls.name, ignoreCase = true) &&
                    it.section.equals(sec, ignoreCase = true)
            }
            val ctShort = assignment?.classTeacherId?.takeIf { it.isNotBlank() }?.let { id ->
                TimetableEngine.shortTeacherName(teachersById[id]?.name.orEmpty())
            }.orEmpty()
            val cellMap = state.activeSessionTimetableCells
                .filter {
                    it.schoolId == schoolDocId &&
                        it.className.equals(cls.name, ignoreCase = true) &&
                        it.section.equals(sec, ignoreCase = true)
                }
                .associateBy { it.day to it.slotId }
            MasterClassSectionRow(
                classGroupName = grpName,
                className = cls.name,
                section = sec,
                classTeacherShort = ctShort,
                cellsByDayAndSlot = cellMap
            )
        }
    }
    val clashSummaryNote = if (AcademicDepthFlags.isMasterTimetableClashEnabled()) {
        val roomMap = AcademicDepthPrefsStore(appContext).loadTimetableRoomAssignments(
            orgId = orgId,
            schoolDocId = schoolDocId,
            session = state.filter.session
        )
        val clashReport = TimetableRoomClashEngine.detectClashes(
            cells = state.activeSessionTimetableCells,
            schoolDocId = schoolDocId,
            session = state.filter.session,
            roomAssignments = roomMap
        )
        TimetableRoomClashEngine.formatFooterSummary(clashReport)
    } else {
        ""
    }
    val bundle = MasterTimetablePrintBundle(
        school = school,
        session = state.filter.session,
        periodStructure = state.periodStructureForSchool(schoolDocId),
        rows = rows,
        clashSummaryNote = clashSummaryNote
    )
    clearTimetablePdfPreview()
    val hi = state.phase10HindiLabels
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Master Timetable — ${school.name}",
        statusLabel = p10Label(hi, "A4 लैंडस्केप मास्टर समय-सारणी बन रही है…", "Generating A4 Landscape Master Timetable…"),
        isLandscape = true
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = TimetablePdfGenerator.generateMasterTimetablePdf(appContext, bundle)
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = p10Fmt(hi, "तैयार ({0} पृष्ठ, A4 लैंडस्केप)", "Ready ({0} page(s), A4 Landscape)", totalPages),
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "मास्टर PDF नहीं बन सकी।", "Failed to generate Master PDF")
            )
        }
    }
}

fun SchoolViewModel.saveTimetablePdfToUri(destinationUri: Uri) {
    val file = _timetablePdfState.value.generatedFile ?: return
    val hi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) { PdfExportHelper.copyFileToUri(appContext, file, destinationUri) }
        emitMessage(
            if (ok) p10Label(hi, "समय-सारणी PDF सुरक्षित सहेजी गई।", "Timetable PDF saved successfully")
            else p10Label(hi, "समय-सारणी PDF सहेजी नहीं जा सकी।", "Could not save timetable PDF")
        )
    }
}

fun SchoolViewModel.saveTimetableZipToUri(destinationUri: Uri) {
    val file = _timetablePdfState.value.generatedZipFile ?: return
    val hi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) { PdfExportHelper.copyFileToUri(appContext, file, destinationUri) }
        emitMessage(
            if (ok) p10Label(hi, "समय-सारणी ZIP सुरक्षित सहेजी गई।", "Timetable ZIP saved successfully")
            else p10Label(hi, "समय-सारणी ZIP सहेजी नहीं जा सकी।", "Could not save timetable ZIP")
        )
    }
}

// =========================================================================
// PHASE 6: AUTO-GENERATE TIMETABLE, TEACHER LEAVE & SUBSTITUTIONS
// =========================================================================
fun SchoolViewModel.startAutoGenerate(config: AutoGenerateConfig) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "ऑटो-जनरेट करने के लिए समय-सारणी संपादन अधिकार आवश्यक है।", "Timetable view & edit access is required to auto-generate."))
        return
    }
    if (config.schoolId.isBlank()) {
        emitMessage(p10Label(hi, "कृपया पहले एक स्कूल चुनें।", "Please select a school first."))
        return
    }
    autoGenerateJob?.cancel()
    autoGenerateCancelFlag.set(false)
    _autoGenerateResult.value = null
    _autoGenerateProgress.value = AutoGenerateProgress(
        isRunning = true,
        statusText = p10Label(hi, "नियम तैयार हो रहे हैं…", "Preparing constraints…"),
        placedCount = 0,
        totalDemandCount = 0,
        restartAttempt = 0
    )

    autoGenerateJob = viewModelScope.launch(Dispatchers.Default) {
        try {
            val res = AutoGenerateEngine.generateTimetable(
                config = config.copy(session = state.filter.session),
                existingCellsInSession = state.activeSessionTimetableCells,
                teachers = state.teachers,
                periodStructuresBySchool = state.effectivePeriodStructuresBySchool,
                classAssignments = state.classAssignments,
                subjectRules = state.subjectRules,
                onProgress = { progress ->
                    _autoGenerateProgress.value = progress
                },
                isCancelled = { autoGenerateCancelFlag.get() },
                aliasSet = state.aliasSetForSchool(config.schoolId)
            )
            _autoGenerateProgress.value = AutoGenerateProgress(isRunning = false)
            _autoGenerateResult.value = res
        } catch (e: CancellationException) {
            _autoGenerateProgress.value = AutoGenerateProgress(isRunning = false)
            throw e
        } catch (e: Exception) {
            _autoGenerateProgress.value = AutoGenerateProgress(isRunning = false)
            emitMessage(e.message ?: p10Label(hi, "ऑटो-जनरेट विफल रहा।", "Auto-generate failed."))
        }
    }
}

fun SchoolViewModel.cancelAutoGenerate() {
    autoGenerateCancelFlag.set(true)
    autoGenerateJob?.cancel()
    _autoGenerateProgress.value = AutoGenerateProgress(isRunning = false)
    emitMessage(p10Label(uiState.value.phase10HindiLabels, "ऑटो-जनरेट रद्द किया गया।", "Auto-generate cancelled."))
}

fun SchoolViewModel.dismissAutoGenerateResult() {
    _autoGenerateResult.value = null
}

fun SchoolViewModel.applyAutoGenerateResult(result: AutoGenerateResult) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "समय-सारणी संपादन अधिकार आवश्यक है।", "Timetable view & edit access is required."))
        return
    }
    val existingIds = state.timetableCells.map { it.id }.toSet()
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    leavesSubsRepo.commitAutoGeneratedCells(
        orgId = orgId,
        generatedCells = result.generatedCells,
        cellsToDeleteIds = result.cellsToDeleteIds,
        existingCellIdsInCloud = existingIds,
        undoSnapshot = result.undoSnapshot,
        editorName = editorName
    ).onSuccess {
        _autoGenerateResult.value = null
        val deletedIds = result.cellsToDeleteIds.toSet()
        val genIds = result.generatedCells.map { it.id }.toSet()
        val patchedCells = state.timetableCells.filterNot { it.id in deletedIds || it.id in genIds } + result.generatedCells
        val patchedState = state.copy(timetableCells = patchedCells)
        val affectedSchoolIds = (result.generatedCells.map { it.schoolId } + listOf(result.undoSnapshot.schoolId))
            .filter { it.isNotBlank() }
            .distinct()
        for (sid in affectedSchoolIds) {
            scheduleChildSummarySyncForSchool(
                schoolDocId = sid,
                trigger = com.example.domain.ChildSummaryTrigger.TIMETABLE,
                stateOverride = patchedState
            )
        }
        val unplacedCount = result.unplacedItems.sumOf { it.missingPeriods }
        if (unplacedCount > 0) {
            emitMessage(p10Fmt(hi, "ऑटो-जनरेटेड समय-सारणी लागू: {0} सेल लिखे गए ({1} शेष)। पूर्ववत उपलब्ध है।", "Applied auto-generated timetable: {0} cells written ({1} unplaced). Undo is available.", result.newlyPlacedPeriods, unplacedCount))
        } else {
            emitMessage(p10Fmt(hi, "ऑटो-जनरेटेड समय-सारणी लागू: {0} सेल लिखे गए। पूर्ववत उपलब्ध है।", "Applied auto-generated timetable: {0} cells written. Undo is available.", result.newlyPlacedPeriods))
        }
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "तैयार समय-सारणी लागू नहीं हो सकी।", "Failed to apply generated timetable.")))
    }
}

fun SchoolViewModel.undoAutoGenerate(schoolDocId: String) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "पूर्ववत करने के लिए समय-सारणी संपादन अधिकार आवश्यक है।", "Timetable view & edit access is required to undo."))
        return
    }
    val snapshot = state.latestUndoSnapshotForSchool(schoolDocId)
    if (snapshot == null) {
        emitMessage(p10Label(hi, "इस स्कूल के लिए कोई ऑटो-जनरेट पूर्ववत स्नैपशॉट उपलब्ध नहीं है।", "No auto-generate undo snapshot available for this school."))
        return
    }
    val currentIds = state.timetableCells.map { it.id }.toSet()
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    leavesSubsRepo.restoreUndoSnapshot(
        orgId = orgId,
        snapshot = snapshot,
        currentCellIdsInCloud = currentIds,
        editorName = editorName
    ).onSuccess {
        val patchedCells = state.timetableCells.filterNot {
            it.schoolId == schoolDocId && it.session.equals(snapshot.session, ignoreCase = true)
        } + snapshot.previousCells
        scheduleChildSummarySyncForSchool(
            schoolDocId = schoolDocId,
            trigger = com.example.domain.ChildSummaryTrigger.TIMETABLE,
            stateOverride = state.copy(timetableCells = patchedCells)
        )
        emitMessage(p10Fmt(hi, "पिछली समय-सारणी बहाल की गई ({0} सेल बहाल)।", "Restored previous timetable ({0} cells restored).", snapshot.previousCells.size))
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "ऑटो-जनरेट पूर्ववत नहीं हो सका।", "Failed to undo auto-generate.")))
    }
}

fun SchoolViewModel.saveTeacherLeave(
    existingLeave: TeacherLeaveRecord?,
    teacherId: String,
    teacherName: String,
    startDate: String,
    endDate: String,
    reasonType: LeaveReason,
    reasonNote: String,
    halfDay: Boolean,
    halfDaySlotIds: List<String>,
    isSelfRequest: Boolean
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val canEdit = state.canEdit(AppModule.TIMETABLE)
    val canView = state.canView(AppModule.TIMETABLE)
    if (!canView) {
        emitMessage(p10Label(hi, "समय-सारणी पहुँच आवश्यक है।", "Timetable access is required."))
        return
    }
    if (!canEdit && !isSelfRequest) {
        emitMessage(p10Label(hi, "केवल समय-सारणी संपादक अन्य शिक्षकों का अवकाश दर्ज कर सकते हैं।", "Only Timetable editors can mark leave for other teachers."))
        return
    }
    if (!LeaveSubDateUtils.isValidIsoDate(startDate) || !LeaveSubDateUtils.isValidIsoDate(endDate)) {
        emitMessage(p10Label(hi, "कृपया मान्य प्रारंभ और समाप्ति तिथि चुनें।", "Please select valid start and end dates."))
        return
    }
    if (endDate < startDate) {
        emitMessage(p10Label(hi, "समाप्ति तिथि, प्रारंभ तिथि से पहले नहीं हो सकती।", "End date cannot be before start date."))
        return
    }
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    val nowMs = System.currentTimeMillis()
    val status = when {
        existingLeave != null -> existingLeave.status
        isSelfRequest && !canEdit -> LeaveStatus.PENDING
        else -> LeaveStatus.APPROVED
    }
    val leave = TeacherLeaveRecord(
        id = existingLeave?.id.orEmpty(),
        teacherId = teacherId,
        teacherName = teacherName,
        startDate = startDate.trim(),
        endDate = endDate.trim(),
        reasonType = reasonType,
        reasonNote = reasonNote.trim(),
        halfDay = halfDay,
        halfDaySlotIds = if (halfDay) halfDaySlotIds else emptyList(),
        status = status,
        requestedByUid = existingLeave?.requestedByUid?.ifBlank { currentUserId } ?: currentUserId,
        requestedByName = existingLeave?.requestedByName?.ifBlank { editorName } ?: editorName,
        approvedByUid = if (status == LeaveStatus.APPROVED) (existingLeave?.approvedByUid?.ifBlank { currentUserId } ?: currentUserId) else "",
        approvedByName = if (status == LeaveStatus.APPROVED) (existingLeave?.approvedByName?.ifBlank { editorName } ?: editorName) else "",
        approvedAtMs = if (status == LeaveStatus.APPROVED) (existingLeave?.approvedAtMs?.takeIf { it > 0L } ?: nowMs) else 0L
    )
    val auditAction = when {
        existingLeave != null -> "LEAVE_UPDATED"
        status == LeaveStatus.PENDING -> "LEAVE_REQUESTED"
        else -> "LEAVE_RECORDED"
    }
    leavesSubsRepo.saveTeacherLeave(
        orgId = orgId,
        leave = leave,
        existsInCloud = existingLeave != null,
        editorName = editorName,
        auditAction = auditAction,
        clientEditedAtMs = nowMs
    ).onSuccess { docId ->
        offlinePrefs.upsertPendingLeaveSubEdit(
            uid = currentUserId,
            orgId = orgId,
            edit = LocalPendingLeaveSubEdit(
                kind = "LEAVE",
                docId = docId,
                targetSummary = "Leave: $teacherName ($startDate..$endDate)",
                localValueSummary = "${leave.status.label} ($startDate..$endDate)",
                wasDeleted = false,
                clientEditedAtMs = nowMs
            )
        )
        emitMessage(
            when {
                existingLeave != null -> p10Fmt(hi, "{0} का अवकाश अपडेट किया गया।", "Leave updated for {0}.", teacherName)
                status == LeaveStatus.PENDING -> p10Label(hi, "अवकाश अनुरोध स्वीकृति के लिए भेजा गया।", "Leave request submitted for approval.")
                else -> p10Fmt(hi, "{0} का अवकाश दर्ज किया गया।", "Leave recorded for {0}.", teacherName)
            }
        )
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "अवकाश सेव नहीं हो सका।", "Could not save leave.")))
    }
}

fun SchoolViewModel.approveOrRejectLeave(leave: TeacherLeaveRecord, approve: Boolean) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "अवकाश स्वीकृत या अस्वीकार करने के लिए समय-सारणी संपादन अधिकार आवश्यक है।", "Timetable view & edit access is required to approve or reject leave."))
        return
    }
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    val nowMs = System.currentTimeMillis()
    val updated = leave.copy(
        status = if (approve) LeaveStatus.APPROVED else LeaveStatus.REJECTED,
        approvedByUid = currentUserId,
        approvedByName = editorName,
        approvedAtMs = nowMs
    )
    leavesSubsRepo.saveTeacherLeave(
        orgId = orgId,
        leave = updated,
        existsInCloud = true,
        editorName = editorName,
        auditAction = if (approve) "LEAVE_APPROVED" else "LEAVE_REJECTED",
        clientEditedAtMs = nowMs
    ).onSuccess { docId ->
        offlinePrefs.upsertPendingLeaveSubEdit(
            uid = currentUserId,
            orgId = orgId,
            edit = LocalPendingLeaveSubEdit(
                kind = "LEAVE",
                docId = docId,
                targetSummary = "Leave: ${leave.teacherName} (${leave.startDate}..${leave.endDate})",
                localValueSummary = "${updated.status.label} (${leave.startDate}..${leave.endDate})",
                wasDeleted = false,
                clientEditedAtMs = nowMs
            )
        )
        emitMessage(
            if (approve) p10Fmt(hi, "{0} का अवकाश स्वीकृत किया गया।", "Approved leave for {0}.", leave.teacherName)
            else p10Fmt(hi, "{0} का अवकाश अस्वीकार किया गया।", "Rejected leave for {0}.", leave.teacherName)
        )
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "अवकाश स्थिति अपडेट नहीं हो सकी।", "Failed to update leave status.")))
    }
}

fun SchoolViewModel.cancelTeacherLeave(leave: TeacherLeaveRecord) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val canEdit = state.canEdit(AppModule.TIMETABLE)
    val isOwnPending = leave.requestedByUid == currentUserId && leave.status == LeaveStatus.PENDING
    if (!canEdit && !isOwnPending) {
        emitMessage(p10Label(hi, "आप यह अवकाश रद्द नहीं कर सकते।", "You cannot cancel this leave."))
        return
    }
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    val nowMs = System.currentTimeMillis()
    val updated = leave.copy(
        status = LeaveStatus.CANCELLED,
        approvedByUid = if (canEdit) leave.approvedByUid else "",
        approvedByName = if (canEdit) leave.approvedByName else "",
        approvedAtMs = if (canEdit) leave.approvedAtMs else 0L
    )
    leavesSubsRepo.saveTeacherLeave(
        orgId = orgId,
        leave = updated,
        existsInCloud = true,
        editorName = editorName,
        auditAction = "LEAVE_CANCELLED",
        clientEditedAtMs = nowMs
    ).onSuccess { docId ->
        offlinePrefs.upsertPendingLeaveSubEdit(
            uid = currentUserId,
            orgId = orgId,
            edit = LocalPendingLeaveSubEdit(
                kind = "LEAVE",
                docId = docId,
                targetSummary = "Leave: ${leave.teacherName} (${leave.startDate}..${leave.endDate})",
                localValueSummary = "${updated.status.label} (${leave.startDate}..${leave.endDate})",
                wasDeleted = false,
                clientEditedAtMs = nowMs
            )
        )
        emitMessage(p10Fmt(hi, "{0} का अवकाश रद्द किया गया।", "Leave cancelled for {0}.", leave.teacherName))
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "अवकाश रद्द नहीं हो सका।", "Failed to cancel leave.")))
    }
}

fun SchoolViewModel.assignSubstitution(item: SubstitutionNeedItem, candidate: SubstituteCandidate) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "प्रतिस्थापन सौंपने के लिए समय-सारणी संपादन अधिकार आवश्यक है।", "Timetable view & edit access is required to assign substitutions."))
        return
    }
    val docId = SubstitutionRecord.makeSubstitutionDocId(
        date = item.date,
        schoolId = item.schoolId,
        className = item.className,
        section = item.section,
        slotId = item.slotId
    )
    val exists = state.substitutions.any { it.id == docId }
    val editorName = state.currentMember?.name?.ifBlank { orgRepo.currentUserName() } ?: orgRepo.currentUserName()
    val nowMs = System.currentTimeMillis()
    val record = SubstitutionRecord(
        id = docId,
        date = item.date,
        day = item.day,
        schoolId = item.schoolId,
        session = item.session,
        className = item.className,
        section = item.section,
        slotId = item.slotId,
        slotLabel = item.slotLabel,
        startMinutes = item.startMinutes,
        endMinutes = item.endMinutes,
        subjectName = item.subjectName,
        absentTeacherId = item.absentTeacherId,
        absentTeacherName = item.absentTeacherName,
        leaveId = item.leaveId,
        substituteTeacherId = candidate.teacher.id,
        substituteTeacherName = candidate.teacher.name,
        overrideUsed = candidate.overrideRequired,
        overrideReason = if (candidate.overrideRequired) candidate.overrideWarningReason else ""
    )
    leavesSubsRepo.saveSubstitution(
        orgId = orgId,
        record = record,
        existsInCloud = exists,
        editorName = editorName,
        clientEditedAtMs = nowMs
    ).onSuccess {
        offlinePrefs.upsertPendingLeaveSubEdit(
            uid = currentUserId,
            orgId = orgId,
            edit = LocalPendingLeaveSubEdit(
                kind = "SUB",
                docId = docId,
                targetSummary = "Sub: ${item.date} ${item.className}-${item.section} ${item.slotLabel}",
                localValueSummary = candidate.teacher.name,
                wasDeleted = false,
                clientEditedAtMs = nowMs
            )
        )
        if (candidate.overrideRequired) {
            emitMessage(p10Fmt(hi, "{1}-{2} ({3}) के लिए {0} को ओवरराइड सहित सौंपा गया।", "Assigned {0} (Override) for {1}-{2} ({3}).", candidate.teacher.name, item.className, item.section, item.slotLabel))
        } else {
            emitMessage(p10Fmt(hi, "{1}-{2} ({3}) के लिए {0} को सौंपा गया।", "Assigned {0} for {1}-{2} ({3}).", candidate.teacher.name, item.className, item.section, item.slotLabel))
        }
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "प्रतिस्थापन शिक्षक नहीं सौंपा जा सका।", "Failed to assign substitute.")))
    }
}

fun SchoolViewModel.clearSubstitution(record: SubstitutionRecord) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage(p10Label(hi, "समय-सारणी संपादन अधिकार आवश्यक है।", "Timetable view & edit access is required."))
        return
    }
    val nowMs = System.currentTimeMillis()
    leavesSubsRepo.deleteSubstitution(orgId, record).onSuccess {
        offlinePrefs.upsertPendingLeaveSubEdit(
            uid = currentUserId,
            orgId = orgId,
            edit = LocalPendingLeaveSubEdit(
                kind = "SUB",
                docId = record.id,
                targetSummary = "Sub: ${record.date} ${record.className}-${record.section} ${record.slotLabel}",
                localValueSummary = "(Cleared)",
                wasDeleted = true,
                clientEditedAtMs = nowMs
            )
        )
        emitMessage(p10Fmt(hi, "{0}-{1} ({2}) का प्रतिस्थापन हटाया गया।", "Cleared substitution for {0}-{1} ({2}).", record.className, record.section, record.slotLabel))
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "प्रतिस्थापन हटाया नहीं जा सका।", "Failed to clear substitution.")))
    }
}

fun SchoolViewModel.generateSubstitutionSlipPdf(
    schoolDocId: String,
    date: String,
    items: List<SubstitutionNeedItem>
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolLongId = state.schoolDocIdByLongId.entries.firstOrNull { it.value == schoolDocId }?.key
    val school = state.schools.firstOrNull { it.id == schoolLongId } ?: state.activeSchool
    val scopedItems = if (schoolDocId.isNotBlank()) items.filter { it.schoolId == schoolDocId } else items
    val bundle = SubstitutionSlipPrintBundle(
        school = school,
        session = state.filter.session,
        date = date,
        items = scopedItems
    )
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Substitution Slip — ${school.name} ($date)",
        statusLabel = p10Label(hi, "A4 पोर्ट्रेट प्रतिस्थापन पर्ची बन रही है…", "Generating A4 Portrait Substitution Slip…"),
        isLandscape = false
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = SubstitutionPdfGenerator.generateSubstitutionSlipPdf(appContext, bundle)
                val totalPages = PdfExportHelper.countPdfPages(file)
                val preview = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = p10Fmt(hi, "तैयार ({0} पृष्ठ, A4 पोर्ट्रेट)", "Ready ({0} page(s), A4 Portrait)", totalPages),
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: p10Label(hi, "प्रतिस्थापन पर्ची PDF नहीं बन सकी।", "Failed to generate Substitution Slip PDF")
            )
        }
    }
}
