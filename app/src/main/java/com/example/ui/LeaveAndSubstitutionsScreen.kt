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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DayOfWeekCode
import com.example.domain.LeaveReason
import com.example.domain.LeaveStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PeriodSlot
import com.example.domain.SubstituteCandidate
import com.example.domain.SubstitutionEngine
import com.example.domain.SubstitutionNeedItem
import com.example.domain.SubstitutionRecord
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TeacherSetupValidator
import com.example.domain.TeacherSubstitutionWorkloadSummary
import com.example.domain.WhatsAppMessageType
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

private enum class LeaveSubMode(val label: String, val tag: String) {
    SUBSTITUTIONS("Substitutions", "p6_mode_subs"),
    LEAVES("Teacher Leave", "p6_mode_leaves"),
    WORKLOAD("Workload", "p6_mode_workload")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeaveAndSubstitutionsTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    canEdit: Boolean,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit,
    initialDateIso: String? = null,
    onInitialDateConsumed: () -> Unit = {}
) {
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var mode by remember { mutableStateOf(LeaveSubMode.SUBSTITUTIONS) }
    var selectedDate by remember { mutableStateOf(initialDateIso?.takeIf { it.isNotBlank() } ?: LeaveSubDateUtils.todayIsoDate()) }
    LaunchedEffect(initialDateIso) {
        if (!initialDateIso.isNullOrBlank()) {
            selectedDate = initialDateIso
            mode = LeaveSubMode.SUBSTITUTIONS
            onInitialDateConsumed()
        }
    }
    var filterAllSchools by remember { mutableStateOf(true) }
    var showDateInputDialog by remember { mutableStateOf(false) }
    var editingLeaveDialog by remember { mutableStateOf<Pair<TeacherLeaveRecord?, Boolean>?>(null) }
    var manualPickerTarget by remember { mutableStateOf<SubstitutionNeedItem?>(null) }
    var showConflictDetailDialog by remember { mutableStateOf(false) }

    val ownLinkedTeacher = remember(uiState.teachers, uiState.ownLinkedTeacher, uiState.currentMember) {
        uiState.resolveOwnLinkedTeacher()
    }
    val effectiveTeachers = remember(uiState.teachers, uiState.ownLinkedTeacher, uiState.timetableCells) {
        val base = uiState.availableTimetableTeachers()
        if (ownLinkedTeacher != null && base.none { it.id == ownLinkedTeacher.id }) {
            (base + ownLinkedTeacher).sortedBy { it.name.lowercase() }
        } else {
            base
        }
    }

    val entityLookup = rememberEntityLookup(uiState)

    val dailyNeeds = remember(
        selectedDate,
        uiState.filter.session,
        filterAllSchools,
        selectedSchoolDocId,
        effectiveTeachers,
        uiState.teacherLeaves,
        uiState.activeSessionTimetableCells,
        uiState.substitutions,
        uiState.effectivePeriodStructuresBySchool,
        uiState.classAssignments,
        uiState.schoolNamesByDocId,
        entityLookup
    ) {
        SubstitutionEngine.computeDailySubstitutionNeeds(
            date = selectedDate,
            session = uiState.filter.session,
            schoolIdFilter = if (filterAllSchools) "" else selectedSchoolDocId,
            teachers = effectiveTeachers,
            leaves = uiState.teacherLeaves,
            timetableCellsInSession = uiState.activeSessionTimetableCells,
            substitutions = uiState.substitutions,
            periodStructuresBySchool = uiState.effectivePeriodStructuresBySchool,
            classAssignments = uiState.classAssignments,
            schoolNamesById = uiState.schoolNamesByDocId
        ).map { need ->
            val resolvedAbsent = entityLookup.resolveTeacher(
                teacherId = need.absentTeacherId,
                storedName = need.absentTeacherName
            ).displayNameWithStatus
            val resolvedExistingSub = need.existingSubstitution?.let { sub ->
                val resolvedSubTeacher = entityLookup.resolveTeacher(
                    teacherId = sub.substituteTeacherId,
                    storedName = sub.substituteTeacherName
                ).displayNameWithStatus
                sub.copy(
                    absentTeacherName = resolvedAbsent,
                    substituteTeacherName = resolvedSubTeacher
                )
            }
            need.copy(
                absentTeacherName = resolvedAbsent,
                existingSubstitution = resolvedExistingSub
            )
        }
    }

    val workloads = remember(
        selectedDate,
        uiState.filter.session,
        effectiveTeachers,
        uiState.activeSessionTimetableCells,
        uiState.substitutions
    ) {
        SubstitutionEngine.computeTeacherWorkloadsWithSubstitutions(
            referenceDate = selectedDate,
            session = uiState.filter.session,
            teachers = effectiveTeachers,
            timetableCellsInSession = uiState.activeSessionTimetableCells,
            substitutionsInSession = uiState.substitutions
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Conflict notice banner
        if (uiState.leaveSubConflicts.isNotEmpty()) {
            GlassSurface(
                intensity = GlassIntensity.Prominent,
                tintOverride = colors.warningMoneyDueContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("p6_conflict_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = p10Label(uiState.phase10HindiLabels, "अवकाश या प्रतिस्थापन टकराव", "Leave or substitution conflict"),
                        tint = colors.warningMoneyDue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = p10Fmt(
                            uiState.phase10HindiLabels,
                            "कुछ अवकाश/प्रतिस्थापन बदलाव नए बदलावों से बदल दिए गए ({0})।",
                            "Some leave/substitution edits were replaced by newer ones ({0}).",
                            uiState.leaveSubConflicts.size
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onWarningContainer,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = p10Label(uiState.phase10HindiLabels, "विवरण", "Details"),
                        onClick = { showConflictDetailDialog = true },
                        variant = GlassButtonVariant.Text
                    )
                    IconButton(
                        onClick = viewModel::dismissLeaveSubConflictBanner,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = p10Label(uiState.phase10HindiLabels, "टकराव बैनर बंद करें", "Dismiss conflict banner"),
                            tint = colors.onWarningContainer
                        )
                    }
                }
            }
        }

        // Sub-mode switcher chips
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.lg, vertical = spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            val pendingCount = uiState.pendingLeaveRequestCount
            LeaveSubMode.entries.forEach { m ->
                val label = if (m == LeaveSubMode.LEAVES && pendingCount > 0 && canEdit) {
                    "${m.label} ($pendingCount)"
                } else {
                    m.label
                }
                GlassChip(
                    label = label,
                    selected = mode == m,
                    onClick = { mode = m },
                    modifier = Modifier.testTag(m.tag)
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (mode) {
                LeaveSubMode.SUBSTITUTIONS -> {
                    DailySubstitutionsView(
                        uiState = uiState,
                        canEdit = canEdit,
                        selectedDate = selectedDate,
                        onDateChange = { selectedDate = it },
                        onOpenDateDialog = { showDateInputDialog = true },
                        filterAllSchools = filterAllSchools,
                        onToggleAllSchools = { filterAllSchools = it },
                        selectedSchoolDocId = selectedSchoolDocId,
                        onSelectSchoolDocId = onSelectSchoolDocId,
                        dailyNeeds = dailyNeeds,
                        onQuickAssign = { item, cand -> viewModel.assignSubstitution(item, cand) },
                        onOpenManualPicker = { manualPickerTarget = it },
                        onClearSub = { viewModel.clearSubstitution(it) },
                        onPrintSlip = {
                            val targetSchool = if (filterAllSchools) {
                                dailyNeeds.firstOrNull()?.schoolId ?: selectedSchoolDocId
                            } else {
                                selectedSchoolDocId
                            }
                            viewModel.generateSubstitutionSlipPdf(
                                schoolDocId = targetSchool,
                                date = selectedDate,
                                items = dailyNeeds
                            )
                        },
                        onShareText = {
                            val schoolLabel = if (filterAllSchools) {
                                com.example.ui.designsystem.SchoolIdentityLabels.organisationDisplayName(uiState.activeOrg, uiState.phase10HindiLabels)
                            } else {
                                uiState.schoolNameByDocId(selectedSchoolDocId)
                            }
                            val shareBody = SubstitutionEngine.buildDailySubstitutionShareText(
                                schoolName = schoolLabel,
                                date = selectedDate,
                                items = dailyNeeds
                            )
                            waController.share(
                                WhatsAppShareRequest(
                                    schoolDocId = selectedSchoolDocId.ifBlank { uiState.activeSchoolDocId },
                                    studentName = "Substitution Slip — $selectedDate",
                                    messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                    contextDetail = "sub_$selectedDate",
                                    initialMessage = shareBody,
                                    allowDirectShareWithoutPhone = true,
                                    promptSentConfirmation = false
                                )
                            )
                        }
                    )
                }

                LeaveSubMode.LEAVES -> {
                    TeacherLeavesView(
                        uiState = uiState,
                        canEdit = canEdit,
                        ownLinkedTeacher = ownLinkedTeacher,
                        onAddLeave = { isSelf -> editingLeaveDialog = (null to isSelf) },
                        onEditLeave = { lv -> editingLeaveDialog = (lv to (!canEdit)) },
                        onApprove = { viewModel.approveOrRejectLeave(it, approve = true) },
                        onReject = { viewModel.approveOrRejectLeave(it, approve = false) },
                        onCancelLeave = { viewModel.cancelTeacherLeave(it) }
                    )
                }

                LeaveSubMode.WORKLOAD -> {
                    WorkloadWithSubsView(
                        referenceDate = selectedDate,
                        workloads = workloads
                    )
                }
            }
        }
    }

    // Manual ISO Date Dialog
    if (showDateInputDialog) {
        var input by remember(selectedDate) { mutableStateOf(selectedDate) }
        val isValid = LeaveSubDateUtils.isValidIsoDate(input)
        GlassDialog(
            onDismissRequest = { showDateInputDialog = false },
            title = p10Label(uiState.phase10HindiLabels, "तारीख चुनें", "Pick Date"),
            confirmLabel = p10Label(uiState.phase10HindiLabels, "लागू करें", "Apply"),
            onConfirm = {
                if (isValid) {
                    selectedDate = input
                    showDateInputDialog = false
                }
            },
            confirmEnabled = isValid,
            dismissLabel = p10Label(uiState.phase10HindiLabels, "रद्द", "Cancel")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                GlassTextField(
                    value = input,
                    onValueChange = { input = it.trim().take(10) },
                    label = p10Label(uiState.phase10HindiLabels, "तारीख", "Date"),
                    placeholder = LeaveSubDateUtils.todayIso(),
                    singleLine = true,
                    isError = !isValid,
                    supportingText = if (!isValid) {
                        p10Label(uiState.phase10HindiLabels, "सही तारीख दर्ज करें, जैसे 2026-11-23", "Enter a valid date, e.g. 2026-11-23")
                    } else LeaveSubDateUtils.formatDisplayDate(input),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("p6_date_input")
                )
            }
        }
    }

    // Add / Edit / Self-Request Leave Dialog
    editingLeaveDialog?.let { (existing, isSelfRequest) ->
        TeacherLeaveEditorDialog(
            existing = existing,
            isSelfRequest = isSelfRequest,
            ownLinkedTeacher = ownLinkedTeacher,
            allTeachers = effectiveTeachers,
            sampleSlots = uiState.periodStructureForSchool(selectedSchoolDocId)
                .slotsFor(LeaveSubDateUtils.dayOfWeekForDate(selectedDate) ?: DayOfWeekCode.MON)
                .filter { it.type.countsAsTeachingPeriod }
                .ifEmpty {
                    uiState.periodStructureForSchool(selectedSchoolDocId)
                        .slotsFor(DayOfWeekCode.MON)
                        .filter { it.type.countsAsTeachingPeriod }
                },
            defaultDate = selectedDate,
            onSave = { teacherId, teacherName, start, end, reason, note, halfDay, slotIds ->
                viewModel.saveTeacherLeave(
                    existingLeave = existing,
                    teacherId = teacherId,
                    teacherName = teacherName,
                    startDate = start,
                    endDate = end,
                    reasonType = reason,
                    reasonNote = note,
                    halfDay = halfDay,
                    halfDaySlotIds = slotIds,
                    isSelfRequest = isSelfRequest
                )
                editingLeaveDialog = null
            },
            onDismiss = { editingLeaveDialog = null }
        )
    }

    // Full Substitute Picker
    manualPickerTarget?.let { item ->
        SubstitutePickerDialog(
            item = item,
            onSelectCandidate = { cand ->
                viewModel.assignSubstitution(item, cand)
                manualPickerTarget = null
            },
            onDismiss = { manualPickerTarget = null }
        )
    }

    if (showConflictDetailDialog) {
        GlassDialog(
            onDismissRequest = { showConflictDetailDialog = false },
            title = p10Label(uiState.phase10HindiLabels, "एक साथ हुए अवकाश/प्रतिस्थापन बदलाव", "Concurrent Leave / Substitution Updates"),
            icon = Icons.Filled.WarningAmber,
            confirmLabel = p10Label(uiState.phase10HindiLabels, "बंद करें", "Close"),
            onConfirm = { showConflictDetailDialog = false }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                uiState.leaveSubConflicts.forEach { c ->
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        Text(c.targetSummary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text(p10Fmt(uiState.phase10HindiLabels, "आपका ऑफ़लाइन संपादन: {0}", "Your offline edit: {0}", c.yourSummary), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        Text(p10Fmt(uiState.phase10HindiLabels, "{0} द्वारा बदला गया: {1}", "Replaced by {0}: {1}", c.winnerName, c.winningSummary), style = MaterialTheme.typography.bodySmall, color = colors.warningMoneyDue)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DailySubstitutionsView(
    uiState: SchoolUiState,
    canEdit: Boolean,
    selectedDate: String,
    onDateChange: (String) -> Unit,
    onOpenDateDialog: () -> Unit,
    filterAllSchools: Boolean,
    onToggleAllSchools: (Boolean) -> Unit,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit,
    dailyNeeds: List<SubstitutionNeedItem>,
    onQuickAssign: (SubstitutionNeedItem, SubstituteCandidate) -> Unit,
    onOpenManualPicker: (SubstitutionNeedItem) -> Unit,
    onClearSub: (SubstitutionRecord) -> Unit,
    onPrintSlip: () -> Unit,
    onShareText: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val needsSubCount = dailyNeeds.count { it.needsSubstitute }
    val assignedCount = dailyNeeds.count { !it.needsSubstitute }

    val bottomPadding = rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.xs,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            GlassCard(intensity = GlassIntensity.Regular) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    IconButton(
                        onClick = { onDateChange(LeaveSubDateUtils.addDays(selectedDate, -1)) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("p6_prev_day_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "पिछला दिन", "Previous day"),
                            tint = colors.primaryAccent
                        )
                    }
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        tintOverride = colors.secondaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("p6_date_picker_btn")
                            .clickable { onOpenDateDialog() }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.sm, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AdaptiveTitleText(
                                text = LeaveSubDateUtils.formatDisplayDate(selectedDate),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSecondaryContainer,
                                maxLines = 1
                            )
                            Text(
                                text = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "तारीख चुनने के लिए टैप करें", "Tap to pick date"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDateChange(LeaveSubDateUtils.addDays(selectedDate, 1)) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("p6_next_day_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "अगला दिन", "Next day"),
                            tint = colors.primaryAccent
                        )
                    }
                }

                // School scope filter chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "सभी स्कूल", "All schools"),
                        selected = filterAllSchools,
                        onClick = { onToggleAllSchools(true) }
                    )
                    uiState.activeSchools.forEach { school ->
                        val docId = uiState.schoolDocIdByLongId[school.id].orEmpty()
                        if (docId.isNotBlank()) {
                            GlassChip(
                                label = school.name,
                                selected = !filterAllSchools && selectedSchoolDocId == docId,
                                onClick = {
                                    onToggleAllSchools(false)
                                    onSelectSchoolDocId(docId)
                                }
                            )
                        }
                    }
                }

                // Action row
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    val btnHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
                    GlassButton(
                        text = p10Label(btnHi, "आज", "Today"),
                        onClick = { onDateChange(LeaveSubDateUtils.todayIsoDate()) },
                        variant = GlassButtonVariant.Secondary
                    )
                    GlassButton(
                        text = p10Label(btnHi, "पर्ची PDF", "Slip PDF"),
                        onClick = onPrintSlip,
                        leadingIcon = Icons.Filled.Print,
                        variant = GlassButtonVariant.Primary,
                        modifier = Modifier.testTag("p6_print_slip_btn")
                    )
                    GlassButton(
                        text = p10Label(btnHi, "साझा करें", "Share"),
                        onClick = onShareText,
                        leadingIcon = Icons.Filled.Share,
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier.testTag("p6_share_text_btn")
                    )
                }

                // Summary status pills
                val subHi = uiState.phase10HindiLabels
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Surface(
                        shape = RoundedCornerShape(radii.sm),
                        color = if (needsSubCount > 0) colors.negativeAmountContainer else colors.positiveAmountContainer
                    ) {
                        Text(
                            text = p10Fmt(subHi, "प्रति. आवश्यक: {0}", "Needs Sub: {0}", needsSubCount),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (needsSubCount > 0) colors.negativeAmount else colors.positiveAmount,
                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(radii.sm),
                        color = colors.positiveAmountContainer
                    ) {
                        Text(
                            text = p10Fmt(subHi, "नियुक्त: {0}", "Assigned: {0}", assignedCount),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.positiveAmount,
                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (dailyNeeds.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.CheckCircle,
                    title = p10Fmt(uiState.phase10HindiLabels, "{0} को कोई शिक्षक अनुपस्थित नहीं", "No teacher absences on {0}", LeaveSubDateUtils.formatDisplayDate(selectedDate)),
                    message = p10Label(
                        uiState.phase10HindiLabels,
                        "प्रभावित पीरियड और सुझाए गए प्रतिस्थापन देखने के लिए 'शिक्षक अवकाश' टैब में अनुपस्थिति दर्ज करें।",
                        "Mark a teacher absent in the 'Teacher Leave' tab to view affected periods and suggested substitutes."
                    )
                )
            }
        } else {
            items(
                items = dailyNeeds,
                key = { "${it.schoolId}_${it.className}_${it.section}_${it.slotId}" }
            ) { item ->
                SubstitutionNeedCard(
                    item = item,
                    canEdit = canEdit,
                    onQuickAssign = { cand -> onQuickAssign(item, cand) },
                    onOpenManualPicker = { onOpenManualPicker(item) },
                    onClearSub = { item.existingSubstitution?.let(onClearSub) }
                )
            }
        }
    }
}

@Composable
private fun SubstitutionNeedCard(
    item: SubstitutionNeedItem,
    canEdit: Boolean,
    onQuickAssign: (SubstituteCandidate) -> Unit,
    onOpenManualPicker: () -> Unit,
    onClearSub: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val timeRange = "${TeacherSetupValidator.formatMinutes(item.startMinutes)}–${TeacherSetupValidator.formatMinutes(item.endMinutes)}"
    val borderColor = when {
        item.needsSubstitute -> colors.negativeAmount.copy(alpha = 0.6f)
        item.existingSubstitution?.overrideUsed == true -> colors.warningMoneyDue
        else -> colors.positiveAmount.copy(alpha = 0.55f)
    }

    GlassCard(
        intensity = GlassIntensity.Regular,
        borderOverride = BorderStroke(1.2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("p6_sub_card_${item.slotId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val nHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
                AdaptiveTitleText(
                    text = p10Fmt(nHi, "{0} ({1}) • कक्षा {2}-{3}", "{0} ({1}) • Class {2}-{3}", item.slotLabel, timeRange, item.className, item.section),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2
                )
                Text(
                    text = "${item.subjectName} • ${item.schoolName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Text(
                    text = p10Fmt(nHi, "अनुपस्थित: {0} ({1})", "Absent: {0} ({1})", item.absentTeacherName, item.leaveReason.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount
                )
            }
            Surface(
                shape = RoundedCornerShape(radii.md),
                color = when {
                    item.needsSubstitute -> colors.negativeAmountContainer
                    item.existingSubstitution?.overrideUsed == true -> colors.warningMoneyDueContainer
                    else -> colors.positiveAmountContainer
                }
            ) {
                val badgeHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
                Text(
                    text = when {
                        item.needsSubstitute -> p10Label(badgeHi, "प्रति. आवश्यक", "Needs Sub")
                        item.existingSubstitution?.overrideUsed == true -> p10Label(badgeHi, "ओवरराइड", "Override")
                        else -> p10Label(badgeHi, "नियुक्त", "Covered")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        item.needsSubstitute -> colors.onDangerContainer
                        item.existingSubstitution?.overrideUsed == true -> colors.onWarningContainer
                        else -> colors.onSuccessContainer
                    },
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                )
            }
        }

        if (item.assignedSubstituteAlsoAbsent || item.assignedSubstituteInactive) {
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                tintOverride = colors.negativeAmountContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = colors.negativeAmount, modifier = Modifier.size(18.dp))
                    Text(
                        text = item.statusNotice,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onDangerContainer
                    )
                }
            }
        } else if (item.existingSubstitution != null) {
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                tintOverride = if (item.existingSubstitution.overrideUsed) colors.warningMoneyDueContainer else colors.positiveAmountContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val sHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
                        Text(
                            text = p10Fmt(sHi, "प्रतिस्थापक: {0}", "Substitute: {0}", item.existingSubstitution.substituteTeacherName),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (item.existingSubstitution.overrideUsed) colors.onWarningContainer else colors.onSuccessContainer
                        )
                        if (item.existingSubstitution.overrideUsed) {
                            Text(
                                text = p10Fmt(sHi, "ओवरराइड: {0}", "OVERRIDE: {0}", item.existingSubstitution.overrideReason.ifBlank { p10Label(sHi, "मैनुअल नियुक्ति", "Manual assignment") }),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onWarningContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (canEdit) {
                        IconButton(
                            onClick = onClearSub,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("p6_clear_sub_${item.slotId}")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "प्रतिस्थापन हटाएँ", "Clear substitution"), tint = colors.negativeAmount)
                        }
                    }
                }
            }
        }

        if (canEdit) {
            if (item.recommendedCandidates.isNotEmpty() && item.needsSubstitute) {
                Text(
                    text = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "शीर्ष सुझाए गए प्रतिस्थापक (1-टैप नियुक्ति):", "Top suggested substitutes (1-tap assign):"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primaryAccent
                )
                item.recommendedCandidates.take(3).forEachIndexed { idx, cand ->
                    GlassSurface(
                        shape = RoundedCornerShape(radii.sm),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.sm, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${cand.teacher.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = cand.reasonBadges.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            GlassButton(
                                text = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "नियुक्त करें", "Assign"),
                                onClick = { onQuickAssign(cand) },
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier.testTag("p6_quick_assign_${item.slotId}_$idx")
                            )
                        }
                    }
                }
            }

            val cardHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
            GlassButton(
                text = if (item.needsSubstitute) {
                    p10Fmt(cardHi, "सभी शिक्षकों में से चुनें ({0} रिक्त, {1} ओवरराइड)", "Choose from all teachers ({0} free, {1} override)", item.recommendedCandidates.size, item.manualOverrideCandidates.size)
                } else {
                    p10Label(cardHi, "प्रतिस्थापन बदलें", "Change substitute")
                },
                onClick = onOpenManualPicker,
                leadingIcon = Icons.Filled.SwapHoriz,
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("p6_manual_pick_${item.slotId}")
            )
        }
    }
}

@Composable
internal fun SubstitutePickerDialog(
    item: SubstitutionNeedItem,
    onSelectCandidate: (SubstituteCandidate) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Fmt(isHindi, "प्रतिस्थापन चुनें — {0}-{1} ({2})", "Select Substitute — {0}-{1} ({2})", item.className, item.section, item.slotLabel),
        icon = Icons.Filled.SwapHoriz,
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                text = p10Fmt(isHindi, "{0} • अनुपस्थित: {1}", "{0} • Absent: {1}", item.subjectName, item.absentTeacherName),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            Text(
                text = p10Label(isHindi, "अनुशंसित (रिक्त व सीमा के भीतर)", "Recommended (Free & Within Limits)"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.positiveAmount
            )
            if (item.recommendedCandidates.isEmpty()) {
                Text(
                    text = p10Label(isHindi, "इस स्लॉट के लिए दैनिक सीमा में कोई रिक्त शिक्षक नहीं है।", "No free teachers within daily limits for this slot."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                item.recommendedCandidates.forEach { cand ->
                    GlassCard(
                        intensity = GlassIntensity.Subtle,
                        borderOverride = BorderStroke(1.dp, colors.positiveAmount.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCandidate(cand) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cand.teacher.name, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Text(
                                    text = cand.reasonBadges.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(Icons.Filled.PersonAdd, contentDescription = p10Fmt(isHindi, "{0} को नियुक्त करें", "Assign {0}", cand.teacher.name), tint = colors.positiveAmount)
                        }
                    }
                }
            }

            if (item.manualOverrideCandidates.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = colors.solidBorder.copy(alpha = 0.5f))
                Text(
                    text = p10Label(isHindi, "मैनुअल ओवरराइड (व्यस्त / सीमा से अधिक / अवकाश / अनुपस्थित)", "Manual Override (Busy / Over Limit / Off-Day / Absent)"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.negativeAmount
                )
                item.manualOverrideCandidates.forEach { cand ->
                    GlassCard(
                        intensity = GlassIntensity.Subtle,
                        tintOverride = colors.warningMoneyDueContainer,
                        borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCandidate(cand) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    Text(cand.teacher.name, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Surface(shape = RoundedCornerShape(radii.xs), color = colors.negativeAmountContainer) {
                                        Text(
                                            text = p10Label(isHindi, "ओवरराइड", "OVERRIDE"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.negativeAmount,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = cand.overrideWarningReason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.negativeAmount
                                )
                            }
                            Icon(Icons.Filled.WarningAmber, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "ओवरराइड के साथ असाइन करें", "Assign with override"), tint = colors.negativeAmount)
                        }
                    }
                }
            }
        }
    }
}


