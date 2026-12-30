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
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("You have view-only access to Timetable.")
        onSaved(false, "View-only access.")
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
            val msg = "This cell is locked. Unlock it first to change the subject or teacher."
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
        val warnSuffix = if (validation.softWarnings.isNotEmpty()) {
            " (${validation.softWarnings.size} soft warning(s))"
        } else ""
        emitMessage("Saved ${candidate.subjectName} for ${candidate.classSectionLabel}$warnSuffix")
        onSaved(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Could not save timetable cell.")
        emitMessage(msg)
        onSaved(false, msg)
    }
}

fun SchoolViewModel.toggleTimetableCellLock(cell: TimetableCell) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("You have view-only access to Timetable.")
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
        .onSuccess { emitMessage(if (newLocked) "Cell locked" else "Cell unlocked") }
        .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Could not update lock.")) }
}

fun SchoolViewModel.clearTimetableCell(cell: TimetableCell, onCleared: () -> Unit = {}) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("You have view-only access to Timetable.")
        return
    }
    if (cell.locked) {
        emitMessage("Unlock this cell first before clearing it.")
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
            emitMessage("Cleared ${cell.classSectionLabel} ${cell.day.shortLabel}")
            onCleared()
        }
        .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Could not clear cell.")) }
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
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("You have view-only access to Timetable.")
        return
    }
    val structure = state.periodStructureForSchool(sourceSchoolDocId)
    val gridRows = TimetableEngine.buildGridRows(structure)
    val targetRow = gridRows.getOrNull(rowIndex)
    if (targetRow == null || !targetRow.isEditablePeriodRow) {
        emitMessage("Invalid period row for copying.")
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

    val summary = buildString {
        append("Copied to $copiedCount day(s)")
        if (blockedReasons.isNotEmpty()) append(" • ${blockedReasons.size} skipped")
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
    val bundle = buildClassPrintBundle(state, schoolDocId, className, section) ?: return
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Class $className-$section Timetable",
        statusLabel = "Generating A4 ${orientation.label}…",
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
                statusLabel = "Ready ($totalPages page)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate PDF"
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
    val schoolLongId = state.schoolDocIdByLongId.entries.firstOrNull { it.value == schoolDocId }?.key ?: state.activeSchool.id
    val classes = state.classesForSchool(schoolLongId)
    val bundles = classes.flatMap { cls ->
        state.sectionsForSchoolClass(schoolLongId, cls.name).mapNotNull { sec ->
            buildClassPrintBundle(state, schoolDocId, cls.name, sec)
        }
    }
    if (bundles.isEmpty()) {
        emitMessage("No classes found to export.")
        return
    }
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "All Classes (${bundles.size}) — ${state.schoolNameByDocId(schoolDocId)}",
        statusLabel = "Generating ${bundles.size} class timetable(s)…",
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
                statusLabel = "Ready ($totalPages page(s)${if (zipFile != null) " + ZIP" else ""})",
                generatedFile = pdfFile,
                generatedZipFile = zipFile,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Batch export failed"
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
    val bundle = buildTeacherPrintBundle(state, teacherId) ?: return
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Teacher Timetable — ${bundle.summary.teacherName}",
        statusLabel = "Generating A4 Landscape…",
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
                statusLabel = "Ready ($totalPages page)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Teacher PDF"
            )
        }
    }
}

fun SchoolViewModel.generateBatchAllTeachersTimetable(includeZip: Boolean) {
    val state = uiState.value
    val bundles = state.availableTimetableTeachers()
        .filter { it.active }
        .mapNotNull { buildTeacherPrintBundle(state, it.id) }
    if (bundles.isEmpty()) {
        emitMessage("No active teachers available to export.")
        return
    }
    clearTimetablePdfPreview()
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "All Teachers (${bundles.size}) — Timetables",
        statusLabel = "Generating ${bundles.size} teacher timetable(s)…",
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
                statusLabel = "Ready ($totalPages page(s)${if (zipFile != null) " + ZIP" else ""})",
                generatedFile = pdfFile,
                generatedZipFile = zipFile,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Batch teacher export failed"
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
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = "Master Timetable — ${school.name}",
        statusLabel = "Generating A4 Landscape Master Timetable…",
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
                statusLabel = "Ready ($totalPages page(s), A4 Landscape)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Master PDF"
            )
        }
    }
}

fun SchoolViewModel.saveTimetablePdfToUri(destinationUri: Uri) {
    val file = _timetablePdfState.value.generatedFile ?: return
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) { PdfExportHelper.copyFileToUri(appContext, file, destinationUri) }
        emitMessage(if (ok) "Timetable PDF saved successfully" else "Could not save timetable PDF")
    }
}

fun SchoolViewModel.saveTimetableZipToUri(destinationUri: Uri) {
    val file = _timetablePdfState.value.generatedZipFile ?: return
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) { PdfExportHelper.copyFileToUri(appContext, file, destinationUri) }
        emitMessage(if (ok) "Timetable ZIP saved successfully" else "Could not save timetable ZIP")
    }
}

// =========================================================================
// PHASE 6: AUTO-GENERATE TIMETABLE, TEACHER LEAVE & SUBSTITUTIONS
// =========================================================================
fun SchoolViewModel.startAutoGenerate(config: AutoGenerateConfig) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable view & edit access is required to auto-generate.")
        return
    }
    if (config.schoolId.isBlank()) {
        emitMessage("Please select a school first.")
        return
    }
    autoGenerateJob?.cancel()
    autoGenerateCancelFlag.set(false)
    _autoGenerateResult.value = null
    _autoGenerateProgress.value = AutoGenerateProgress(
        isRunning = true,
        statusText = "Preparing constraints…",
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
            emitMessage(e.message ?: "Auto-generate failed.")
        }
    }
}

fun SchoolViewModel.cancelAutoGenerate() {
    autoGenerateCancelFlag.set(true)
    autoGenerateJob?.cancel()
    _autoGenerateProgress.value = AutoGenerateProgress(isRunning = false)
    emitMessage("Auto-generate cancelled.")
}

fun SchoolViewModel.dismissAutoGenerateResult() {
    _autoGenerateResult.value = null
}

fun SchoolViewModel.applyAutoGenerateResult(result: AutoGenerateResult) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable view & edit access is required.")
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
        val unplacedNote = if (result.unplacedItems.isNotEmpty()) {
            " (${result.unplacedItems.sumOf { it.missingPeriods }} unplaced)"
        } else ""
        emitMessage("Applied auto-generated timetable: ${result.newlyPlacedPeriods} cells written$unplacedNote. Undo is available.")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Failed to apply generated timetable."))
    }
}

fun SchoolViewModel.undoAutoGenerate(schoolDocId: String) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable view & edit access is required to undo.")
        return
    }
    val snapshot = state.latestUndoSnapshotForSchool(schoolDocId)
    if (snapshot == null) {
        emitMessage("No auto-generate undo snapshot available for this school.")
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
        emitMessage("Restored previous timetable (${snapshot.previousCells.size} cells restored).")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Failed to undo auto-generate."))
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
    val canEdit = state.canEdit(AppModule.TIMETABLE)
    val canView = state.canView(AppModule.TIMETABLE)
    if (!canView) {
        emitMessage("Timetable access is required.")
        return
    }
    if (!canEdit && !isSelfRequest) {
        emitMessage("Only Timetable editors can mark leave for other teachers.")
        return
    }
    if (!LeaveSubDateUtils.isValidIsoDate(startDate) || !LeaveSubDateUtils.isValidIsoDate(endDate)) {
        val isHi = state.phase10HindiLabels
        emitMessage(suiteUiStr(isHi, "कृपया मान्य प्रारंभ और समाप्ति तिथि चुनें।", "Please select valid start and end dates."))
        return
    }
    if (endDate < startDate) {
        val isHi = state.phase10HindiLabels
        emitMessage(suiteUiStr(isHi, "समाप्ति तिथि, प्रारंभ तिथि से पहले नहीं हो सकती।", "End date cannot be before start date."))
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
                existingLeave != null -> "Leave updated for $teacherName."
                status == LeaveStatus.PENDING -> "Leave request submitted for approval."
                else -> "Leave recorded for $teacherName."
            }
        )
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Could not save leave."))
    }
}

fun SchoolViewModel.approveOrRejectLeave(leave: TeacherLeaveRecord, approve: Boolean) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable view & edit access is required to approve or reject leave.")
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
        emitMessage(if (approve) "Approved leave for ${leave.teacherName}." else "Rejected leave for ${leave.teacherName}.")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Failed to update leave status."))
    }
}

fun SchoolViewModel.cancelTeacherLeave(leave: TeacherLeaveRecord) {
    val state = uiState.value
    val canEdit = state.canEdit(AppModule.TIMETABLE)
    val isOwnPending = leave.requestedByUid == currentUserId && leave.status == LeaveStatus.PENDING
    if (!canEdit && !isOwnPending) {
        emitMessage("You cannot cancel this leave.")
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
        emitMessage("Leave cancelled for ${leave.teacherName}.")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Failed to cancel leave."))
    }
}

fun SchoolViewModel.assignSubstitution(item: SubstitutionNeedItem, candidate: SubstituteCandidate) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable view & edit access is required to assign substitutions.")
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
        val tag = if (candidate.overrideRequired) " (Override)" else ""
        emitMessage("Assigned ${candidate.teacher.name}$tag for ${item.className}-${item.section} (${item.slotLabel}).")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Failed to assign substitute."))
    }
}

fun SchoolViewModel.clearSubstitution(record: SubstitutionRecord) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TIMETABLE)) {
        emitMessage("Timetable view & edit access is required.")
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
        emitMessage("Cleared substitution for ${record.className}-${record.section} (${record.slotLabel}).")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Failed to clear substitution."))
    }
}

fun SchoolViewModel.generateSubstitutionSlipPdf(
    schoolDocId: String,
    date: String,
    items: List<SubstitutionNeedItem>
) {
    val state = uiState.value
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
        statusLabel = "Generating A4 Portrait Substitution Slip…",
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
                statusLabel = "Ready ($totalPages page(s), A4 Portrait)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Substitution Slip PDF"
            )
        }
    }
}
