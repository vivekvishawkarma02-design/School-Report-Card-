package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AppModule
import com.example.domain.DayOfWeekCode
import com.example.domain.PeriodSlot
import com.example.domain.TimetableCell
import com.example.domain.TimetableEngine
import androidx.compose.ui.graphics.RectangleShape
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiStr

private enum class TimetableTab(val label: String, val labelHi: String, val tag: String) {
    CLASS("Class", "कक्षा", "tt_tab_class"),
    TEACHER("Teacher", "शिक्षक", "tt_tab_teacher"),
    MASTER("Master", "मास्टर", "tt_tab_master"),
    FREE("Free", "खाली", "tt_tab_free"),
    LEAVE_SUBS("Leave & Subs", "अवकाश व प्रति.", "tt_tab_leave_subs")
}

internal data class CellEditTarget(
    val schoolDocId: String,
    val className: String,
    val section: String,
    val day: DayOfWeekCode,
    val slot: PeriodSlot,
    val rowIndex: Int,
    val existingCell: TimetableCell?
)

@Composable
fun TimetableScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit,
    initialTabIndex: Int? = null,
    initialSubsDate: String? = null,
    onInitialJumpConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale
    val canEdit = uiState.canEdit(AppModule.TIMETABLE)
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val autoGenProgress by viewModel.autoGenerateProgress.collectAsStateWithLifecycle()
    val autoGenResult by viewModel.autoGenerateResult.collectAsStateWithLifecycle()
    val adsUiState by viewModel.adsUiState.collectAsStateWithLifecycle()

    var activeTab by remember {
        mutableStateOf(
            TimetableTab.entries.getOrNull(initialTabIndex ?: 0) ?: TimetableTab.CLASS
        )
    }
    var pendingSubDate by remember { mutableStateOf(initialSubsDate) }

    LaunchedEffect(initialTabIndex, initialSubsDate) {
        if (initialTabIndex != null) {
            activeTab = TimetableTab.entries.getOrNull(initialTabIndex) ?: TimetableTab.CLASS
            if (!initialSubsDate.isNullOrBlank()) {
                pendingSubDate = initialSubsDate
            }
            onInitialJumpConsumed()
        }
    }

    val accessibleSchools = remember(uiState.activeSchools) { uiState.activeSchools }
    var selectedSchoolDocId by remember(uiState.activeSchoolDocId) {
        mutableStateOf(
            uiState.activeSchoolDocId.ifBlank {
                accessibleSchools.firstOrNull()?.let { uiState.schoolDocIdByLongId[it.id] }.orEmpty()
            }
        )
    }
    LaunchedEffect(accessibleSchools, uiState.schoolDocIdByLongId) {
        if (selectedSchoolDocId.isBlank() || accessibleSchools.none { uiState.schoolDocIdByLongId[it.id] == selectedSchoolDocId }) {
            selectedSchoolDocId = uiState.activeSchoolDocId.ifBlank {
                accessibleSchools.firstOrNull()?.let { uiState.schoolDocIdByLongId[it.id] }.orEmpty()
            }
        }
    }

    val selectedSchoolLongId = remember(selectedSchoolDocId, uiState.schoolDocIdByLongId) {
        uiState.schoolDocIdByLongId.entries.firstOrNull { it.value == selectedSchoolDocId }?.key
            ?: uiState.activeSchool.id
    }
    val classesInSchool = remember(selectedSchoolLongId, uiState.schoolClasses) {
        uiState.classesForSchool(selectedSchoolLongId)
    }
    var selectedClassName by remember(selectedSchoolDocId, classesInSchool) {
        mutableStateOf(
            classesInSchool.firstOrNull { it.name.equals(uiState.effectiveClassName, ignoreCase = true) }?.name
                ?: classesInSchool.firstOrNull()?.name.orEmpty()
        )
    }
    LaunchedEffect(classesInSchool) {
        if (classesInSchool.isNotEmpty() && classesInSchool.none { it.name.equals(selectedClassName, ignoreCase = true) }) {
            selectedClassName = classesInSchool.first().name
        }
    }

    val sectionsForClass = remember(selectedSchoolLongId, selectedClassName, uiState.allStudents, uiState.classAssignments, uiState.timetableCells) {
        uiState.sectionsForSchoolClass(selectedSchoolLongId, selectedClassName).ifEmpty { listOf("A") }
    }
    var selectedSection by remember(selectedSchoolDocId, selectedClassName) {
        mutableStateOf(
            sectionsForClass.firstOrNull { it.equals(uiState.filter.section, ignoreCase = true) }
                ?: sectionsForClass.firstOrNull()
                ?: "A"
        )
    }
    LaunchedEffect(sectionsForClass) {
        if (selectedSection !in sectionsForClass) {
            selectedSection = sectionsForClass.firstOrNull() ?: "A"
        }
    }

    val availableTeachers = remember(uiState.teachers, uiState.timetableCells) {
        uiState.availableTimetableTeachers()
    }
    var selectedTeacherId by remember(availableTeachers) {
        mutableStateOf(availableTeachers.firstOrNull()?.id.orEmpty())
    }
    LaunchedEffect(availableTeachers) {
        if (selectedTeacherId.isBlank() || availableTeachers.none { it.id == selectedTeacherId }) {
            selectedTeacherId = availableTeachers.firstOrNull()?.id.orEmpty()
        }
    }

    val allClashes = remember(
        uiState.activeSessionTimetableCells,
        uiState.teachers,
        uiState.effectivePeriodStructuresBySchool,
        uiState.schoolNamesByDocId
    ) {
        uiState.timetableClashes()
    }
    val clashCellIds = remember(allClashes) {
        allClashes.flatMap { it.involvedCellIds }.toSet()
    }

    var editingTarget by remember { mutableStateOf<CellEditTarget?>(null) }
    var showClashReportDialog by remember { mutableStateOf(false) }
    var showConflictNoticeDialog by remember { mutableStateOf(false) }
    var showPrintHubDialog by remember { mutableStateOf(false) }
    var showAutoGenerateConfigDialog by remember { mutableStateOf(false) }

    fun jumpToCell(cell: TimetableCell, openEditorImmediately: Boolean) {
        selectedSchoolDocId = cell.schoolId
        selectedClassName = cell.className
        selectedSection = cell.section
        activeTab = TimetableTab.CLASS
        if (openEditorImmediately) {
            val struct = uiState.periodStructureForSchool(cell.schoolId)
            val rows = TimetableEngine.buildGridRows(struct)
            val rowIdx = rows.indexOfFirst { row -> row.slotByDay[cell.day]?.id == cell.slotId }
            val resolvedSlot = if (rowIdx >= 0) {
                rows[rowIdx].slotByDay[cell.day]
            } else {
                TimetableEngine.resolveSlot(cell.schoolId, cell.day, cell.slotId, uiState.effectivePeriodStructuresBySchool)
            }
            if (resolvedSlot != null) {
                editingTarget = CellEditTarget(
                    schoolDocId = cell.schoolId,
                    className = cell.className,
                    section = cell.section,
                    day = cell.day,
                    slot = resolvedSlot,
                    rowIndex = rowIdx.coerceAtLeast(0),
                    existingCell = cell
                )
            }
        }
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTightHeader = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)

            Column(modifier = Modifier.fillMaxSize()) {
                val isHindi = uiState.phase10HindiLabels
                GlassTopBar(
                    title = suiteUiStr(isHindi, "समय-सारिणी", "Timetable"),
                    subtitle = com.example.domain.i18n.suiteUiFmt(
                        isHindi,
                        "सत्र {0} • {1}",
                        "Session {0} • {1}",
                        uiState.filter.session,
                        if (canEdit) suiteUiStr(isHindi, "संपादन मोड", "Edit mode") else suiteUiStr(isHindi, "केवल देखें", "View only")
                    ),
                    onNavigationClick = onBack,
                    backTestTag = "tt_back_button",
                    applyStatusBarInsets = false,
                    actions = {
                        if (!isTightHeader) {
                            ClashReportBadgePill(
                                clashCount = allClashes.size,
                                onClick = { showClashReportDialog = true },
                                modifier = Modifier.testTag("tt_clash_report_button")
                            )
                        }
                        IconButton(
                            onClick = { showPrintHubDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("tt_print_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Print,
                                contentDescription = p10Label(uiState.phase10HindiLabels, "समय-सारिणी PDF प्रिंट या निर्यात करें", "Print or export timetable PDF"),
                                tint = colors.primaryAccent
                            )
                        }
                    }
                )

                OfflineBanner(
                    isOffline = !uiState.isOnline,
                    isHindi = uiState.phase10HindiLabels,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )

                if (isTightHeader) {
                    GlassSurface(
                        shape = RectangleShape,
                        intensity = GlassIntensity.Regular,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = suiteUiStr(uiState.phase10HindiLabels, "टकराव जांच", "Conflict Check"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            ClashReportBadgePill(
                                clashCount = allClashes.size,
                                onClick = { showClashReportDialog = true },
                                modifier = Modifier.testTag("tt_clash_report_button")
                            )
                        }
                    }
                }

                if (uiState.timetableConflicts.isNotEmpty()) {
                    GlassSurface(
                        shape = RectangleShape,
                        intensity = GlassIntensity.Regular,
                        tintOverride = colors.warningMoneyDueContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tt_conflict_notice_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = p10Label(uiState.phase10HindiLabels, "सिंक ओवरराइट सूचना", "Sync overwrite notice"),
                                tint = colors.warningMoneyDue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = p10Fmt(
                                    uiState.phase10HindiLabels,
                                    "समय-सारिणी के कुछ बदलाव बदल दिए गए ({0})।",
                                    "Some timetable changes were replaced ({0}).",
                                    uiState.timetableConflicts.size
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            GlassButton(
                                text = p10Label(uiState.phase10HindiLabels, "विवरण", "Details"),
                                onClick = { showConflictNoticeDialog = true },
                                variant = GlassButtonVariant.Text,
                                modifier = Modifier.testTag("tt_conflict_view_button")
                            )
                            IconButton(
                                onClick = viewModel::dismissTimetableConflictBanner,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tt_conflict_dismiss_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = p10Label(uiState.phase10HindiLabels, "सूचना बंद करें", "Dismiss notice"),
                                    tint = colors.warningMoneyDue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                GlassScrollableTabStrip(
                    selectedTabIndex = activeTab.ordinal,
                    tabs = TimetableTab.entries.map { tab ->
                        val baseLabel = suiteUiStr(isHindi, tab.labelHi, tab.label)
                        val tabLabel = if (tab == TimetableTab.LEAVE_SUBS && canEdit && uiState.pendingLeaveRequestCount > 0) {
                            "$baseLabel (${uiState.pendingLeaveRequestCount})"
                        } else {
                            baseLabel
                        }
                        tabLabel to tab.tag
                    },
                    onSelectTab = { idx -> activeTab = TimetableTab.entries[idx] }
                )

                if (canEdit && (activeTab == TimetableTab.CLASS || activeTab == TimetableTab.MASTER)) {
                    val undoSnap = uiState.latestUndoSnapshotForSchool(selectedSchoolDocId)
                    GlassSurface(
                        shape = RectangleShape,
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val actionItems = buildList {
                            add(
                                AdaptiveActionItem(
                                    id = "autogen",
                                    label = suiteUiStr(isHindi, "स्वतः बनाएँ", "Auto-generate"),
                                    icon = Icons.Default.AutoAwesome,
                                    variant = GlassButtonVariant.Primary,
                                    testTag = "tt_autogen_button",
                                    onClick = { showAutoGenerateConfigDialog = true }
                                )
                            )
                            if (undoSnap != null) {
                                add(
                                    AdaptiveActionItem(
                                        id = "undo_autogen",
                                        label = suiteUiStr(isHindi, "पूर्ववत", "Undo"),
                                        icon = Icons.AutoMirrored.Filled.Undo,
                                        variant = GlassButtonVariant.Secondary,
                                        testTag = "tt_undo_autogen_button",
                                        onClick = { viewModel.undoAutoGenerate(selectedSchoolDocId) }
                                    )
                                )
                            }
                        }
                        AdaptiveActionRow(
                            actions = actionItems,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (activeTab) {
                        TimetableTab.CLASS -> {
                            ClassTimetableTab(
                                uiState = uiState,
                                canEdit = canEdit,
                                selectedSchoolDocId = selectedSchoolDocId,
                                onSelectSchoolDocId = { selectedSchoolDocId = it },
                                selectedClassName = selectedClassName,
                                onSelectClassName = { selectedClassName = it },
                                selectedSection = selectedSection,
                                onSelectSection = { selectedSection = it },
                                sectionsForClass = sectionsForClass,
                                clashCellIds = clashCellIds,
                                onCellClick = { target -> editingTarget = target }
                            )
                        }

                        TimetableTab.TEACHER -> {
                            TeacherTimetableTab(
                                uiState = uiState,
                                selectedTeacherId = selectedTeacherId,
                                onSelectTeacherId = { selectedTeacherId = it },
                                clashCellIds = clashCellIds,
                                onJumpToCell = { cell -> jumpToCell(cell, openEditorImmediately = canEdit) },
                                onPrintTeacher = {
                                    if (selectedTeacherId.isNotBlank()) {
                                        viewModel.generateTeacherTimetablePdf(selectedTeacherId)
                                    }
                                }
                            )
                        }

                        TimetableTab.MASTER -> {
                            MasterTimetableTab(
                                uiState = uiState,
                                selectedSchoolDocId = selectedSchoolDocId,
                                onSelectSchoolDocId = { selectedSchoolDocId = it },
                                clashCellIds = clashCellIds,
                                onJumpToClassSection = { cls, sec ->
                                    selectedClassName = cls
                                    selectedSection = sec
                                    activeTab = TimetableTab.CLASS
                                },
                                onJumpToCell = { cell -> jumpToCell(cell, openEditorImmediately = canEdit) },
                                onPrintMaster = {
                                    if (selectedSchoolDocId.isNotBlank()) {
                                        viewModel.generateMasterTimetablePdf(selectedSchoolDocId)
                                    }
                                }
                            )
                        }

                        TimetableTab.FREE -> {
                            FreePeriodsTab(
                                uiState = uiState,
                                selectedSchoolDocId = selectedSchoolDocId,
                                onSelectSchoolDocId = { selectedSchoolDocId = it }
                            )
                        }

                        TimetableTab.LEAVE_SUBS -> {
                            LeaveAndSubstitutionsTab(
                                uiState = uiState,
                                viewModel = viewModel,
                                canEdit = canEdit,
                                selectedSchoolDocId = selectedSchoolDocId,
                                onSelectSchoolDocId = { selectedSchoolDocId = it },
                                initialDateIso = pendingSubDate,
                                onInitialDateConsumed = { pendingSubDate = null }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAutoGenerateConfigDialog && canEdit) {
        val lockedCount = uiState.activeSessionTimetableCells.count {
            it.schoolId == selectedSchoolDocId && it.locked
        }
        AutoGenerateConfigDialog(
            schoolDocId = selectedSchoolDocId,
            schoolName = uiState.schoolNameByDocId(selectedSchoolDocId),
            selectedClassName = selectedClassName,
            selectedSection = selectedSection,
            session = uiState.filter.session,
            lockedCellsCount = lockedCount,
            onStart = { config ->
                showAutoGenerateConfigDialog = false
                viewModel.startAutoGenerate(config)
            },
            onDismiss = { showAutoGenerateConfigDialog = false }
        )
    }

    if (autoGenProgress.isRunning) {
        AutoGenerateProgressDialog(
            progress = autoGenProgress,
            onCancel = viewModel::cancelAutoGenerate
        )
    }

    autoGenResult?.let { result ->
        AutoGenerateResultDialog(
            result = result,
            onApply = { viewModel.applyAutoGenerateResult(result) },
            onRegenerateNewSeed = { newCfg -> viewModel.startAutoGenerate(newCfg) },
            onDismiss = viewModel::dismissAutoGenerateResult
        )
    }

    editingTarget?.let { target ->
        val freshCell = uiState.activeSessionTimetableCells.firstOrNull {
            it.schoolId == target.schoolDocId &&
                it.className.equals(target.className, ignoreCase = true) &&
                it.section.equals(target.section, ignoreCase = true) &&
                it.day == target.day &&
                it.slotId == target.slot.id
        }
        TimetableCellEditorDialog(
            uiState = uiState,
            target = target.copy(existingCell = freshCell),
            canEdit = canEdit,
            onSave = { subjectName, teacherId, locked ->
                viewModel.saveTimetableCell(
                    schoolDocId = target.schoolDocId,
                    className = target.className,
                    section = target.section,
                    day = target.day,
                    slotId = target.slot.id,
                    subjectName = subjectName,
                    teacherId = teacherId,
                    locked = locked
                ) { ok, _ ->
                    if (ok) editingTarget = null
                }
            },
            onToggleLock = { cell ->
                viewModel.toggleTimetableCellLock(cell)
            },
            onClear = { cell ->
                viewModel.clearTimetableCell(cell) {
                    editingTarget = null
                }
            },
            onCopyToDays = { subjectName, teacherId, targetDays, onDone ->
                viewModel.copyTimetableCellToDays(
                    sourceSchoolDocId = target.schoolDocId,
                    className = target.className,
                    section = target.section,
                    rowIndex = target.rowIndex,
                    subjectName = subjectName,
                    teacherId = teacherId,
                    targetDays = targetDays,
                    onCompleted = onDone
                )
            },
            onDismiss = { editingTarget = null }
        )
    }

    if (showClashReportDialog) {
        TimetableClashReportDialog(
            clashes = allClashes,
            canEdit = canEdit,
            onJumpToCell = { cell ->
                showClashReportDialog = false
                jumpToCell(cell, openEditorImmediately = canEdit)
            },
            onDismiss = { showClashReportDialog = false }
        )
    }

    if (showConflictNoticeDialog) {
        TimetableConflictNoticeDialog(
            conflicts = uiState.timetableConflicts,
            schoolNamesByDocId = uiState.schoolNamesByDocId,
            onDismiss = { showConflictNoticeDialog = false },
            onClearAll = {
                viewModel.dismissTimetableConflictBanner()
                showConflictNoticeDialog = false
            }
        )
    }

    if (showPrintHubDialog) {
        TimetablePrintHubDialog(
            schoolName = uiState.schoolNameByDocId(selectedSchoolDocId),
            className = selectedClassName,
            section = selectedSection,
            selectedTeacherName = availableTeachers.firstOrNull { it.id == selectedTeacherId }?.name.orEmpty(),
            hasSelectedTeacher = selectedTeacherId.isNotBlank(),
            onPrintClass = { orientation ->
                showPrintHubDialog = false
                viewModel.generateClassTimetablePdf(selectedSchoolDocId, selectedClassName, selectedSection, orientation)
            },
            onBatchAllClasses = { orientation, includeZip ->
                showPrintHubDialog = false
                viewModel.generateBatchAllClassesTimetable(selectedSchoolDocId, orientation, includeZip)
            },
            onPrintTeacher = {
                showPrintHubDialog = false
                if (selectedTeacherId.isNotBlank()) {
                    viewModel.generateTeacherTimetablePdf(selectedTeacherId)
                }
            },
            onBatchAllTeachers = { includeZip ->
                showPrintHubDialog = false
                viewModel.generateBatchAllTeachersTimetable(includeZip)
            },
            onPrintMaster = {
                showPrintHubDialog = false
                viewModel.generateMasterTimetablePdf(selectedSchoolDocId)
            },
            onDismiss = { showPrintHubDialog = false }
        )
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }
}

@Composable
private fun ClashReportBadgePill(
    clashCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    Surface(
        shape = RoundedCornerShape(radii.pill),
        color = if (clashCount > 0) colors.negativeAmountContainer else colors.positiveAmountContainer,
        border = BorderStroke(
            1.dp,
            if (clashCount > 0) colors.negativeAmount.copy(alpha = 0.55f) else colors.positiveAmount.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (clashCount > 0) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "टकराव रिपोर्ट", "Clash report"),
                tint = if (clashCount > 0) colors.negativeAmount else colors.positiveAmount,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (clashCount > 0) "$clashCount Clash${if (clashCount > 1) "es" else ""}" else "0 Clashes",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (clashCount > 0) colors.negativeAmount else colors.positiveAmount,
                maxLines = 1
            )
        }
    }
}
