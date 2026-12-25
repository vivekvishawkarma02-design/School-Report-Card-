package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentInd
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.EntityLookup
import com.example.domain.ExamCategoryType
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.ExamScheduleEngine
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamSeatingRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SeatingAllocationMode
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.ProgressRing
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SectionHeader
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme
import com.example.util.AdmitCardStudentItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamInvigilatorDutiesTab(
    exam: ExamScheduleRecord,
    duties: List<ExamInvigilatorDutyRecord>,
    entityLookup: EntityLookup,
    canEdit: Boolean,
    isHindi: Boolean,
    onAutoAssign: () -> Unit,
    onChangeDutyTeacher: (ExamInvigilatorDutyRecord) -> Unit,
    onPrintDutyList: () -> Unit
) {
    val colors = AppTheme.colors
    var groupByTeacher by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(DesignTokens.Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "तिथि व कक्ष अनुसार", "By Date & Room"),
                        selected = !groupByTeacher,
                        onClick = { groupByTeacher = false }
                    )
                    GlassChip(
                        label = p10Label(
                            isHindi,
                            "शिक्षक अनुसार (${duties.map { it.teacherId }.distinct().size})",
                            "By Teacher (${duties.map { it.teacherId }.distinct().size})"
                        ),
                        selected = groupByTeacher,
                        onClick = { groupByTeacher = true }
                    )
                }
            }

            if (duties.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.AssignmentInd,
                        title = p10Label(isHindi, "कोई ड्यूटी आवंटित नहीं", "No invigilator duties assigned"),
                        message = p10Label(
                            isHindi,
                            "नीचे 'ऑटो ड्यूटी लगाएँ' दबाएँ — छुट्टी पर रहने वाले शिक्षक अपने आप छूट जाएँगे।",
                            "Tap Auto-Assign below to balance duties while automatically avoiding teachers on leave."
                        ),
                        isHindi = isHindi
                    )
                }
            } else if (!groupByTeacher) {
                items(duties, key = { it.id }) { duty ->
                    val resolvedTeacher = entityLookup.resolveTeacher(
                        teacherId = duty.teacherId,
                        storedName = duty.teacherName,
                        teacherUid = duty.teacherUid
                    )
                    InfoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                            ) {
                                Text(
                                    text = "${AppDateFormatter.formatDisplayDate(duty.dateIso, isHindi)} • ${duty.startTime}-${duty.endTime} • ${duty.roomName}",
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        isHindi = isHindi
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                                ) {
                                    Text(
                                        text = resolvedTeacher.displayNameWithStatus,
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            isHindi = isHindi
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (duty.assignedManually) {
                                        StatusChip(
                                            label = p10Label(isHindi, "मैनुअल", "Manual"),
                                            tone = StatusTone.INFO,
                                            isHindi = isHindi
                                        )
                                    }
                                }
                            }
                            if (canEdit) {
                                TextActionButton(
                                    text = p10Label(isHindi, "बदलें", "Change"),
                                    onClick = { onChangeDutyTeacher(duty) },
                                    leadingIcon = Icons.Default.SwapHoriz,
                                    isHindi = isHindi
                                )
                            }
                        }
                    }
                }
            } else {
                val grouped = duties.groupBy {
                    entityLookup.resolveTeacher(
                        teacherId = it.teacherId,
                        storedName = it.teacherName,
                        teacherUid = it.teacherUid
                    ).displayNameWithStatus
                }.entries.sortedBy { it.key }
                items(grouped, key = { it.key }) { (teacherName, list) ->
                    InfoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = teacherName,
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    isHindi = isHindi
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            StatusChip(
                                label = p10Label(isHindi, "${list.size} ड्यूटी", "${list.size} duties"),
                                tone = StatusTone.INFO,
                                isHindi = isHindi
                            )
                        }
                        list.forEach { d ->
                            Text(
                                text = "• ${AppDateFormatter.formatDisplayDate(d.dateIso, isHindi)} (${d.startTime}-${d.endTime}) — ${d.roomName}",
                                style = DesignTokens.Type.scaledTextStyle(
                                    MaterialTheme.typography.bodySmall,
                                    isHindi = isHindi
                                ),
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        StickyGlassActionBar(applyNavigationBarInsets = false) {
            AdaptiveActionRow(
                actions = buildList {
                    if (canEdit) {
                        add(
                            AdaptiveActionItem(
                                id = "auto_assign",
                                label = p10Label(isHindi, "ऑटो ड्यूटी लगाएँ", "Auto-Assign"),
                                icon = Icons.Default.AssignmentInd,
                                variant = GlassButtonVariant.Primary,
                                onClick = onAutoAssign,
                                testTag = "exams_auto_assign_duties_button"
                            )
                        )
                    }
                    add(
                        AdaptiveActionItem(
                            id = "print_duties",
                            label = p10Label(isHindi, "ड्यूटी सूची PDF", "Duty List PDF"),
                            icon = Icons.Default.PictureAsPdf,
                            variant = GlassButtonVariant.Secondary,
                            enabled = duties.isNotEmpty(),
                            onClick = onPrintDutyList,
                            testTag = "exams_print_duties_button"
                        )
                    )
                },
                collapseToOverflowWhenTight = false,
                testTagPrefix = "exams_duties_bar"
            )
        }
    }
}

@Composable
internal fun ExamAdmitCardsTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    exam: ExamScheduleRecord,
    seating: ExamSeatingRecord?,
    entityLookup: EntityLookup,
    classNames: List<String>,
    canEdit: Boolean,
    isHindi: Boolean
) {
    val classesAvailable = remember(classNames, exam.entries) {
        (classNames + exam.entries.map { it.className }).distinct()
    }
    var selectedClass by remember(classesAvailable) { mutableStateOf(classesAvailable.firstOrNull().orEmpty()) }
    var thresholdText by remember(exam.id, exam.withholdAdmitCardAboveDuesRs) {
        mutableStateOf(if (exam.withholdAdmitCardAboveDuesRs > 0) exam.withholdAdmitCardAboveDuesRs.toString() else "")
    }

    val schoolLongId = uiState.schoolRecordsByDocId[exam.schoolId]?.stableId ?: uiState.activeSchool.id
    val classStudents = remember(uiState.allStudents, schoolLongId, selectedClass) {
        uiState.allStudents
            .filter {
                it.schoolId == schoolLongId &&
                    com.example.domain.StudentLifecycle.isActive(it) &&
                    it.className.equals(selectedClass, ignoreCase = true)
            }
            .map { st -> uiState.studentDocIdFor(st.id).ifBlank { st.admNo } to st }
    }
    val duesMap = remember(
        uiState.effectivePhase11FeeReceipts,
        uiState.effectivePhase11FeeStructures,
        uiState.effectivePhase11FeeOverrides,
        exam.schoolId,
        exam.session,
        classStudents
    ) {
        viewModel.computeStudentFeeDuesMapForSchool(exam.schoolId, exam.session)
    }
    val eligibilities = remember(exam, classStudents, duesMap, seating) {
        ExamScheduleEngine.evaluateAdmitCardEligibility(exam, classStudents, duesMap, seating)
    }
    val classEntries = remember(exam.entries, selectedClass) {
        exam.entries.filter { it.className.equals(selectedClass, ignoreCase = true) }
    }
    val printable = remember(eligibilities) { eligibilities.filter { it.canPrint } }
    val readyFraction = if (eligibilities.isNotEmpty()) printable.size.toFloat() / eligibilities.size.toFloat() else 0f

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(DesignTokens.Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            item {
                InfoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
                    ) {
                        ProgressRing(
                            progress = readyFraction,
                            label = "${printable.size}/${eligibilities.size}",
                            subLabel = p10Label(isHindi, "तैयार", "Ready"),
                            tone = if (printable.size == eligibilities.size && eligibilities.isNotEmpty()) StatusTone.SUCCESS else StatusTone.INFO,
                            isHindi = isHindi,
                            size = 72.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                        ) {
                            SectionHeader(
                                title = p10Label(isHindi, "फीस बकाया चेतावनी (वैकल्पिक)", "Fee Dues Withhold Warning (Optional)"),
                                isHindi = isHindi
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    GlassTextField(
                                        value = thresholdText,
                                        onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() } },
                                        label = p10Label(isHindi, "बकाया सीमा ₹ (0 = बंद)", "Withhold above ₹ (0 = Off)"),
                                        singleLine = true,
                                        enabled = canEdit,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                    )
                                }
                                if (canEdit) {
                                    SecondaryButton(
                                        text = p10Label(isHindi, "सेट", "Apply"),
                                        onClick = {
                                            viewModel.updateExamDuesWithholdThreshold(
                                                exam,
                                                thresholdText.toIntOrNull() ?: 0
                                            )
                                        },
                                        isHindi = isHindi
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                    ) {
                        classesAvailable.forEach { cls ->
                            GlassChip(
                                label = "Class $cls",
                                selected = selectedClass == cls,
                                onClick = { selectedClass = cls }
                            )
                        }
                    }
                }
            }

            if (eligibilities.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Default.Badge,
                        title = p10Label(isHindi, "कोई पात्र छात्र नहीं", "No eligible students"),
                        message = p10Label(
                            isHindi,
                            "कक्षा $selectedClass में कोई सक्रिय छात्र नहीं मिला।",
                            "No active students found in Class $selectedClass."
                        ),
                        isHindi = isHindi
                    )
                }
            } else {
                items(eligibilities, key = { it.studentDocId }) { el ->
                    val withheldActive = el.isWithheldByDues && !el.isOverriddenByAdmin
                    val errorColors = semanticColorsFor(StatusTone.ERROR)
                    val resolvedClass = entityLookup.resolveClassForStudent(el.student)
                    val seatTxt = el.seat?.let { "${it.roomName} • Seat #${it.seatNumber}" }
                        ?: p10Label(isHindi, "कक्ष शेष", "Room TBA")

                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.card),
                        color = if (withheldActive) errorColors.container else MaterialTheme.colorScheme.surface,
                        tonalElevation = DesignTokens.Elevation.card,
                        shadowElevation = DesignTokens.Elevation.card,
                        border = BorderStroke(
                            1.dp,
                            if (withheldActive) errorColors.border else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignTokens.Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                            ) {
                                Text(
                                    text = "${el.student.name} (Roll ${el.student.rollNo} • ${resolvedClass.classSectionLabel})",
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        isHindi = isHindi
                                    ),
                                    color = if (withheldActive) errorColors.content else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$seatTxt • ${p10Label(isHindi, "शुल्क बकाया", "Fee Due")}: ${formatIndianRupees(el.totalFeeDueRs)}",
                                    style = DesignTokens.Type.scaledTextStyle(
                                        MaterialTheme.typography.bodySmall,
                                        isHindi = isHindi
                                    ),
                                    color = if (withheldActive) errorColors.content else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (el.isWithheldByDues) {
                                    StatusChip(
                                        label = if (el.isOverriddenByAdmin) {
                                            p10Label(isHindi, "स्वामी अनुमति द्वारा स्वीकृत", "Allowed via Override")
                                        } else {
                                            p10Label(
                                                isHindi,
                                                "बकाया ${formatIndianRupees(el.totalFeeDueRs)} > ${formatIndianRupees(exam.withholdAdmitCardAboveDuesRs)}",
                                                "Dues ${formatIndianRupees(el.totalFeeDueRs)} > ${formatIndianRupees(exam.withholdAdmitCardAboveDuesRs)}"
                                            )
                                        },
                                        tone = if (el.isOverriddenByAdmin) StatusTone.SUCCESS else StatusTone.ERROR,
                                        isHindi = isHindi
                                    )
                                }
                            }
                            if (el.isWithheldByDues && uiState.isAdmin) {
                                SecondaryButton(
                                    text = if (el.isOverriddenByAdmin) {
                                        p10Label(isHindi, "वापस लें", "Revoke")
                                    } else {
                                        p10Label(isHindi, "छूट दें", "Override")
                                    },
                                    onClick = { viewModel.toggleAdmitCardDuesOverride(exam, el.studentDocId) },
                                    isHindi = isHindi
                                )
                            }
                        }
                    }
                }
            }
        }

        StickyGlassActionBar(
            summaryText = p10Label(isHindi, "कक्षा $selectedClass तैयार", "Class $selectedClass Ready"),
            summaryValue = "${printable.size}/${eligibilities.size}",
            applyNavigationBarInsets = false
        ) {
            com.example.ui.design.PrimaryButton(
                text = p10Label(
                    isHindi,
                    "कक्षा $selectedClass प्रवेश पत्र PDF (${printable.size}/${eligibilities.size})",
                    "Print Class $selectedClass Admit Cards (${printable.size}/${eligibilities.size})"
                ),
                onClick = {
                    val items = printable.map { el ->
                        AdmitCardStudentItem(
                            student = el.student,
                            seat = el.seat,
                            entries = classEntries
                        )
                    }
                    viewModel.generateClassAdmitCardsPdf(exam, selectedClass, items)
                },
                enabled = printable.isNotEmpty(),
                leadingIcon = Icons.Default.Badge,
                isHindi = isHindi,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("exams_print_admit_cards_button")
            )
        }
    }
}

@Composable
internal fun CreateExamDialog(
    session: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (ExamCategoryType, String) -> Unit
) {
    var selectedType by remember { mutableStateOf(ExamCategoryType.UT_I) }
    var customTitle by remember { mutableStateOf(ExamCategoryType.UT_I.englishLabel) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "नई परीक्षा बनाएँ ($session)", "Create Exam ($session)"),
        confirmLabel = p10Label(isHindi, "बनाएँ", "Create"),
        onConfirm = { onSave(selectedType, customTitle) },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExamCategoryType.entries.forEach { t ->
                    GlassChip(
                        label = t.englishLabel,
                        selected = selectedType == t,
                        onClick = {
                            selectedType = t
                            customTitle = if (t != ExamCategoryType.CUSTOM) t.englishLabel else ""
                        }
                    )
                }
            }
            GlassTextField(
                value = customTitle,
                onValueChange = { customTitle = it },
                label = p10Label(isHindi, "परीक्षा का नाम", "Exam Title"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun AddExamPaperDialog(
    exam: ExamScheduleRecord,
    classNames: List<String>,
    uiState: SchoolUiState,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Int, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale
    var selectedClass by remember { mutableStateOf(classNames.firstOrNull().orEmpty()) }
    var subjectName by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var startTime by remember { mutableStateOf("09:00") }
    var endTime by remember { mutableStateOf("12:00") }
    var maxMarks by remember { mutableStateOf("100") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val quickSubjects = remember(uiState.subjects, uiState.activeSchool.id) {
        uiState.subjects.map { it.name }.distinct().take(12)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "परीक्षा पेपर जोड़ें", "Add Exam Paper"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = {
            onSave(selectedClass, subjectName, dateIso, startTime, endTime, maxMarks.toIntOrNull() ?: 100) {
                errorText = it
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                classNames.forEach { cls ->
                    GlassChip(
                        label = "Class $cls",
                        selected = selectedClass == cls,
                        onClick = { selectedClass = cls }
                    )
                }
            }
            GlassTextField(
                value = subjectName,
                onValueChange = { subjectName = it; errorText = null },
                label = p10Label(isHindi, "विषय", "Subject"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (quickSubjects.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickSubjects.forEach { s ->
                        GlassChip(
                            label = s,
                            selected = subjectName.equals(s, ignoreCase = true),
                            onClick = { subjectName = s; errorText = null }
                        )
                    }
                }
            }
            val incompleteChapters = remember(
                selectedClass,
                subjectName,
                uiState.curriculumPlansBySchool,
                uiState.activeSchoolDocId,
                uiState.filter.session
            ) {
                uiState.incompleteChaptersForExam(selectedClass, subjectName)
            }
            if (incompleteChapters != null) {
                val hintColors = semanticColorsFor(
                    if (incompleteChapters > 0) StatusTone.WARNING else StatusTone.SUCCESS
                )
                Surface(
                    color = hintColors.container,
                    border = BorderStroke(1.dp, hintColors.border),
                    shape = RoundedCornerShape(radii.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_paper_curriculum_hint")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = hintColors.content,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "अभी पूर्ण न हुए अध्याय: $incompleteChapters (केवल जानकारी हेतु)",
                                "Chapters not completed yet: $incompleteChapters (info only)"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = hintColors.content
                        )
                    }
                }
            }
            GlassTextField(
                value = dateIso,
                onValueChange = { dateIso = it; errorText = null },
                label = p10Label(isHindi, "तिथि", "Date"),
                placeholder = LeaveSubDateUtils.todayIso(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                if (tight) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassTextField(
                            value = startTime,
                            onValueChange = { startTime = it; errorText = null },
                            label = "Start (HH:mm)",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GlassTextField(
                            value = endTime,
                            onValueChange = { endTime = it; errorText = null },
                            label = "End (HH:mm)",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = startTime,
                                onValueChange = { startTime = it; errorText = null },
                                label = "Start (HH:mm)",
                                singleLine = true
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GlassTextField(
                                value = endTime,
                                onValueChange = { endTime = it; errorText = null },
                                label = "End (HH:mm)",
                                singleLine = true
                            )
                        }
                    }
                }
            }
            GlassTextField(
                value = maxMarks,
                onValueChange = { maxMarks = it.filter { ch -> ch.isDigit() } },
                label = "Max Marks",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            val errMsg = errorText
            if (errMsg != null) {
                val errorColors = semanticColorsFor(StatusTone.ERROR)
                Surface(
                    color = errorColors.container,
                    border = BorderStroke(1.dp, errorColors.border),
                    shape = RoundedCornerShape(radii.sm)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = errorColors.content,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(errMsg, style = MaterialTheme.typography.bodySmall, color = errorColors.content)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExamRoomDialog(
    existing: ExamRoomRecord?,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Int, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    var name by remember { mutableStateOf(existing?.roomName.orEmpty()) }
    var cap by remember { mutableStateOf((existing?.capacity ?: 30).toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) p10Label(isHindi, "नया परीक्षा कक्ष", "Add Exam Room") else p10Label(isHindi, "कक्ष संपादित करें", "Edit Exam Room"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = { onSave(name, cap.toIntOrNull() ?: 0) { errorText = it } },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it; errorText = null },
                label = p10Label(isHindi, "कक्ष का नाम (जैसे Room 101)", "Room Name (e.g. Room 101)"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextField(
                value = cap,
                onValueChange = { cap = it.filter { ch -> ch.isDigit() }; errorText = null },
                label = p10Label(isHindi, "सीट क्षमता", "Seat Capacity"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            errorText?.let { errMsg ->
                Text(errMsg, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun AllocateSeatingDialog(
    exam: ExamScheduleRecord,
    classNames: List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<String>, SeatingAllocationMode) -> Unit
) {
    val colors = AppTheme.colors
    var mode by remember { mutableStateOf(SeatingAllocationMode.BY_ROLL_NUMBER) }
    val selected = remember {
        mutableStateListOf<String>().apply {
            val fromExam = exam.entries.map { it.className }.distinct()
            addAll(fromExam.ifEmpty { classNames })
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "ऑटो सीटिंग आवंटन", "Auto-Allocate Seating"),
        confirmLabel = p10Label(isHindi, "सीटिंग बनाएँ", "Allocate"),
        onConfirm = { onConfirm(selected.toList(), mode) },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                p10Label(isHindi, "बैठने का तरीका चुनें:", "Choose seating mode:"),
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            SeatingAllocationMode.entries.forEach { m ->
                GlassChip(
                    label = if (isHindi) m.hindiLabel else m.englishLabel,
                    selected = mode == m,
                    onClick = { mode = m },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            HorizontalDivider(color = colors.solidBorder)
            Text(
                p10Label(isHindi, "शामिल कक्षाएँ:", "Include classes:"),
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                classNames.forEach { cls ->
                    val isSel = cls in selected
                    GlassChip(
                        label = "Class $cls",
                        selected = isSel,
                        onClick = {
                            if (isSel) selected.remove(cls) else selected.add(cls)
                        }
                    )
                }
            }
        }
    }
}
