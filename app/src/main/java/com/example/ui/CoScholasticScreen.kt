package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.TermInfoEntity
import com.example.domain.AttendanceSummary
import com.example.domain.CoScholasticArea
import com.example.domain.DefaultSchoolTemplate
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.ReportCalculations
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoScholasticScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale
    val isHindi = uiState.phase10HindiLabels

    var selectedTerm by remember { mutableIntStateOf(1) }
    val students = uiState.filteredStudents
    val student = uiState.selectedStudent
    val isTeacherRestricted = uiState.isTeacherRestricted
    val myClassTeacherSections = remember(
        uiState.activeSchoolDocId,
        uiState.ownTeacherScope,
        uiState.classAssignments,
        uiState.teachers
    ) {
        TeacherWorkloadAccessEvaluator.classTeacherSectionsForSchool(uiState.effectiveOwnTeacherScope, uiState.activeSchoolDocId)
    }
    val canEditCoScholastic = if (student != null) {
        uiState.canEditCoScholasticFor(student)
    } else {
        uiState.canEditCoScholasticForSection(uiState.effectiveClassName, uiState.filter.section)
    }

    var daysPresentText by remember { mutableStateOf("") }
    var workingDaysText by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }
    var promotedTo by remember { mutableStateOf("") }
    var reportDate by remember { mutableStateOf("") }
    var attendanceError by remember { mutableStateOf<String?>(null) }
    var confirmOverwriteManual by remember { mutableStateOf(false) }

    val existingInfo = student?.let { uiState.termInfoForStudent(it.id, selectedTerm) }
    val effectiveAtt = student?.let { uiState.effectiveTermAttendanceForStudent(it.id, selectedTerm) }

    LaunchedEffect(student?.id, selectedTerm, existingInfo, effectiveAtt) {
        val initPresent = if (uiState.activeSchoolAutoFillAttendance && effectiveAtt != null) {
            effectiveAtt.daysPresent
        } else {
            existingInfo?.daysPresent ?: 0
        }
        val initWorking = if (uiState.activeSchoolAutoFillAttendance && effectiveAtt != null) {
            effectiveAtt.workingDays
        } else {
            existingInfo?.workingDays ?: 0
        }
        daysPresentText = initPresent.takeIf { it > 0 }?.toString() ?: ""
        workingDaysText = initWorking.takeIf { it > 0 }?.toString() ?: ""
        remarks = existingInfo?.remarks ?: ""
        val suggestedNext = if (selectedTerm == 2 && student != null) {
            DefaultSchoolTemplate.suggestNextClassName(student.className, uiState.activeSchoolClassNames)
        } else ""
        promotedTo = existingInfo?.promotedTo?.ifBlank { suggestedNext } ?: suggestedNext
        reportDate = existingInfo?.reportDate ?: ""
        attendanceError = null
    }

    GlassBackdropCanvas(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "सह-शैक्षिक व उपस्थिति", "Co-Scholastic & Attendance"),
                subtitle = p10Label(isHindi, "A1–E व A–C ग्रेड स्वीकार्य • कला व अनुशासन अर्धवार्षिक पर्ची में जुड़ते हैं", "Accepts A1–E & A–C • Art & Discipline flow to Half-Yearly slip"),
                onNavigationClick = onBack,
                backTestTag = "coscholastic_back",
                applyStatusBarInsets = false
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = uiState.phase10HindiLabels,
                modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs)
            )

            val scrollBottomPadding = rememberScrollBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = spacing.md,
                    top = spacing.md,
                    end = spacing.md,
                    bottom = if (student != null && canEditCoScholastic) spacing.md else scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item {
                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "छात्र व टर्म चयन", "Student & Term Selection"),
                        subtitle = student?.let { p10Fmt(isHindi, "रोल {0} • {1} • टर्म-{2}", "Roll {0} • {1} • Term-{2}", it.rollNo, it.name, selectedTerm) } ?: p10Fmt(isHindi, "टर्म-{0}", "Term-{0}", selectedTerm),
                        initiallyExpanded = true
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            SessionClassSectionBar(
                                uiState = uiState,
                                onSessionSelected = viewModel::selectSession,
                                onClassSelected = viewModel::selectClass,
                                onSectionSelected = viewModel::selectSection
                            )

                            val stOptions = students.map { p10Fmt(isHindi, "रोल {0} • {1}", "Roll {0} • {1}", it.rollNo, it.name) }
                            val currentLabel = student?.let { p10Fmt(isHindi, "रोल {0} • {1}", "Roll {0} • {1}", it.rollNo, it.name) } ?: p10Label(isHindi, "कोई छात्र नहीं", "No students")
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "छात्र", "Student"),
                                selectedValue = currentLabel,
                                options = stOptions.ifEmpty { listOf(p10Label(isHindi, "कोई छात्र नहीं", "No students")) },
                                onSelect = { chosen ->
                                    val idx = stOptions.indexOf(chosen)
                                    if (idx in students.indices) viewModel.selectStudent(students[idx].id)
                                }
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(1 to p10Label(isHindi, "टर्म-I (अर्धवार्षिक)", "Term-I (Half-Yearly)"), 2 to p10Label(isHindi, "टर्म-II (वार्षिक)", "Term-II (Annual)")).forEach { (termNo, label) ->
                                    GlassChip(
                                        label = label,
                                        selected = selectedTerm == termNo,
                                        onClick = { selectedTerm = termNo },
                                        modifier = Modifier.testTag("term_chip_$termNo")
                                    )
                                }
                            }

                            if (isTeacherRestricted) {
                                GlassSurface(
                                    shape = RoundedCornerShape(radii.md),
                                    intensity = GlassIntensity.Subtle,
                                    tintOverride = if (canEditCoScholastic) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                                    borderOverride = BorderStroke(
                                        1.dp,
                                        if (canEditCoScholastic) colors.positiveAmount.copy(alpha = 0.4f)
                                        else colors.warningMoneyDue.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("coscholastic_teacher_scope_banner")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (canEditCoScholastic) {
                                                p10Fmt(isHindi, "कक्षा शिक्षक पहुँच: आप कक्षा {0}-{1} के सह-शैक्षिक ग्रेड, उपस्थिति, टिप्पणी व पदोन्नति संपादित कर सकते हैं।", "Class Teacher access: You can edit Co-Scholastic grades, attendance, remarks, and promotion for Class {0}-{1}.", uiState.effectiveClassName, uiState.filter.section)
                                            } else {
                                                p10Fmt(isHindi, "केवल देखने हेतु: केवल कक्षा {0}-{1} के नियुक्त कक्षा शिक्षक (या स्वामी) ही इन्हें संपादित कर सकते हैं।", "View-only: Only the assigned Class Teacher of Class {0}-{1} (or Owner) can edit co-scholastic grades, attendance, remarks, and promoted-to.", uiState.effectiveClassName, uiState.filter.section)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (canEditCoScholastic) colors.positiveAmount else colors.textPrimary
                                        )
                                        if (myClassTeacherSections.isNotEmpty() && !canEditCoScholastic) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                myClassTeacherSections.forEach { (cls, sec) ->
                                                    GlassChip(
                                                        label = p10Fmt(isHindi, "मेरा सेक्शन: {0}-{1}", "Jump to my section: {0}-{1}", cls, sec),
                                                        selected = false,
                                                        onClick = {
                                                            viewModel.selectClass(cls)
                                                            viewModel.selectSection(sec)
                                                        },
                                                        modifier = Modifier.testTag("coscholastic_jump_ct_${cls}_$sec")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (student == null) {
                    item {
                        EmptyState(
                            icon = Icons.Default.FactCheck,
                            title = p10Label(uiState.phase10HindiLabels, "कोई छात्र चयनित नहीं", "No student selected"),
                            message = p10Label(uiState.phase10HindiLabels, "पहले इस कक्षा और सेक्शन में छात्र जोड़ें।", "Add students in this class and section first.")
                        )
                    }
                } else {
                    val coMap = uiState.coScholasticMapForStudent(student.id, selectedTerm)
                    val otherTermNo = if (selectedTerm == 1) 2 else 1
                    val otherTermEff = uiState.effectiveTermAttendanceForStudent(student.id, otherTermNo)
                    val curPresent = daysPresentText.toIntOrNull() ?: 0
                    val curWorking = workingDaysText.toIntOrNull() ?: 0
                    val liveAttendance = if (selectedTerm == 1) {
                        AttendanceSummary(curPresent, curWorking, otherTermEff.daysPresent, otherTermEff.workingDays)
                    } else {
                        AttendanceSummary(otherTermEff.daysPresent, otherTermEff.workingDays, curPresent, curWorking)
                    }

                    item {
                        GlassCard(intensity = GlassIntensity.Regular) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = p10Fmt(isHindi, "सह-शैक्षिक क्षेत्र (टर्म-{0})", "Co-Scholastic Areas (Term-{0})", selectedTerm),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.primaryAccent
                                )
                                Text(
                                    text = p10Label(isHindi, "ग्रेड पर टैप करें (A1–E या A–C)। हटाने के लिए दोबारा टैप करें।", "Tap a grade (A1, A2, B1, B2, C1, C2, D, E, A, B, or C). Tap again to clear."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )

                                CoScholasticArea.entries.forEachIndexed { idx, area ->
                                    val selectedGrade = coMap[area.code].orEmpty()
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = area.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (selectedGrade.isNotEmpty()) {
                                                Surface(
                                                    shape = RoundedCornerShape(radii.sm),
                                                    color = colors.primaryAccent.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = selectedGrade,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.primaryAccent,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }

                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            CoScholasticArea.validGrades.forEach { grade ->
                                                val isSelected = selectedGrade == grade
                                                GlassChip(
                                                    label = grade,
                                                    selected = isSelected,
                                                    enabled = canEditCoScholastic,
                                                    onClick = {
                                                        viewModel.saveCoScholasticGrade(
                                                            studentId = student.id,
                                                            termNo = selectedTerm,
                                                            areaCode = area.code,
                                                            grade = if (isSelected) "" else grade
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("co_${area.code}_$grade")
                                                )
                                            }
                                        }
                                    }
                                    if (idx < CoScholasticArea.entries.lastIndex) {
                                        HorizontalDivider(color = colors.solidBorder)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        GlassCard(intensity = GlassIntensity.Regular) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = p10Fmt(isHindi, "उपस्थिति व टर्म-{0} विवरण", "Attendance & Term-{0} Details", selectedTerm),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.primaryAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (uiState.activeSchoolAutoFillAttendance && effectiveAtt != null) {
                                        StatusChip(
                                            text = if (effectiveAtt.isManual) p10Label(isHindi, "मैनुअल", "Manual") else p10Label(isHindi, "दैनिक से स्वतः", "Auto from Daily"),
                                            tone = if (effectiveAtt.isManual) StatusMessageTone.WARNING else StatusMessageTone.SUCCESS,
                                            cornerRadius = radii.sm,
                                            modifier = Modifier.testTag("coscholastic_attendance_source_badge")
                                        )
                                    }
                                }

                                if (canEditCoScholastic && uiState.canAccessStudentAttendance) {
                                    val dailyComp = uiState.computeStudentTermAttendance(student.id, selectedTerm)
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                                        if (tight) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = p10Fmt(isHindi, "दैनिक उपस्थिति योग: {0} / {1}", "Daily attendance total: {0} / {1}", dailyComp.formattedRawDaysPresent(), dailyComp.totalWorkingDays),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary
                                                )
                                                GlassButton(
                                                    text = p10Label(isHindi, "पुनः गणना", "Recalculate"),
                                                    onClick = {
                                                        if (effectiveAtt?.isManual == true) {
                                                            confirmOverwriteManual = true
                                                        } else {
                                                            viewModel.recalculateStudentTermAttendance(student.id, selectedTerm)
                                                        }
                                                    },
                                                    variant = GlassButtonVariant.Secondary,
                                                    leadingIcon = Icons.Default.Refresh,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("coscholastic_recalc_attendance_button")
                                                )
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = p10Fmt(isHindi, "दैनिक उपस्थिति योग: {0} / {1}", "Daily attendance total: {0} / {1}", dailyComp.formattedRawDaysPresent(), dailyComp.totalWorkingDays),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                GlassButton(
                                                    text = p10Label(isHindi, "पुनः गणना", "Recalculate"),
                                                    onClick = {
                                                        if (effectiveAtt?.isManual == true) {
                                                            confirmOverwriteManual = true
                                                        } else {
                                                            viewModel.recalculateStudentTermAttendance(student.id, selectedTerm)
                                                        }
                                                    },
                                                    variant = GlassButtonVariant.Text,
                                                    leadingIcon = Icons.Default.Refresh,
                                                    modifier = Modifier.testTag("coscholastic_recalc_attendance_button")
                                                )
                                            }
                                        }
                                    }
                                }

                                GlassSurface(
                                    shape = RoundedCornerShape(radii.md),
                                    intensity = GlassIntensity.Subtle,
                                    tintOverride = colors.primaryAccent.copy(alpha = 0.12f),
                                    borderOverride = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.28f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AttendancePill(p10Label(isHindi, "टर्म-I", "Term-I"), liveAttendance.formatCompactTerm1())
                                        AttendancePill(p10Label(isHindi, "टर्म-II", "Term-II"), liveAttendance.formatCompactTerm2())
                                        AttendancePill(p10Label(isHindi, "कुल योग", "Grand Total"), liveAttendance.formatCompactGrandTotal(), highlight = true)
                                    }
                                }

                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                                    if (tight) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            GlassTextField(
                                                value = daysPresentText,
                                                onValueChange = {
                                                    daysPresentText = it.filter { ch -> ch.isDigit() }
                                                    attendanceError = ReportCalculations.validateAttendance(
                                                        daysPresentText.toIntOrNull() ?: 0,
                                                        workingDaysText.toIntOrNull() ?: 0
                                                    )
                                                },
                                                label = p10Label(isHindi, "उपस्थित दिन", "Days Present"),
                                                readOnly = !canEditCoScholastic,
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                isError = attendanceError != null,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("days_present_input")
                                            )
                                            GlassTextField(
                                                value = workingDaysText,
                                                onValueChange = {
                                                    workingDaysText = it.filter { ch -> ch.isDigit() }
                                                    attendanceError = ReportCalculations.validateAttendance(
                                                        daysPresentText.toIntOrNull() ?: 0,
                                                        workingDaysText.toIntOrNull() ?: 0
                                                    )
                                                },
                                                label = p10Label(isHindi, "कार्य दिवस", "Working Days"),
                                                readOnly = !canEditCoScholastic,
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                isError = attendanceError != null,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("working_days_input")
                                            )
                                        }
                                    } else {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                GlassTextField(
                                                    value = daysPresentText,
                                                    onValueChange = {
                                                        daysPresentText = it.filter { ch -> ch.isDigit() }
                                                        attendanceError = ReportCalculations.validateAttendance(
                                                            daysPresentText.toIntOrNull() ?: 0,
                                                            workingDaysText.toIntOrNull() ?: 0
                                                        )
                                                    },
                                                    label = p10Label(isHindi, "उपस्थित दिन", "Days Present"),
                                                    readOnly = !canEditCoScholastic,
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    isError = attendanceError != null,
                                                    modifier = Modifier.testTag("days_present_input")
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                GlassTextField(
                                                    value = workingDaysText,
                                                    onValueChange = {
                                                        workingDaysText = it.filter { ch -> ch.isDigit() }
                                                        attendanceError = ReportCalculations.validateAttendance(
                                                            daysPresentText.toIntOrNull() ?: 0,
                                                            workingDaysText.toIntOrNull() ?: 0
                                                        )
                                                    },
                                                    label = p10Label(isHindi, "कार्य दिवस", "Working Days"),
                                                    readOnly = !canEditCoScholastic,
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    isError = attendanceError != null,
                                                    modifier = Modifier.testTag("working_days_input")
                                                )
                                            }
                                        }
                                    }
                                }

                                attendanceError?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.negativeAmount,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (canEditCoScholastic) androidx.compose.runtime.key(student?.id, selectedTerm) {
                                    com.example.voice.VoiceInput(isHindi) { remarks = com.example.voice.appendDictation(remarks, it) }
                                }
                                GlassTextField(
                                    value = remarks,
                                    onValueChange = { remarks = it },
                                    readOnly = !canEditCoScholastic,
                                    label = p10Label(isHindi, "कक्षा शिक्षक की टिप्पणी", "Class Teacher's Remarks"),
                                    maxLines = 3,
                                    singleLine = false,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = promotedTo,
                                            onValueChange = { promotedTo = it },
                                            readOnly = !canEditCoScholastic,
                                            label = p10Label(isHindi, "पदोन्नत कक्षा", "Promoted to Class"),
                                            singleLine = true
                                        )
                                    }
                                    if (canEditCoScholastic) {
                                        GlassButton(
                                            text = p10Label(isHindi, "सुझाव", "Suggest"),
                                            onClick = {
                                                promotedTo = DefaultSchoolTemplate.suggestNextClassName(
                                                    student.className,
                                                    uiState.activeSchoolClassNames
                                                )
                                            },
                                            variant = GlassButtonVariant.Text
                                        )
                                    }
                                }

                                GlassTextField(
                                    value = reportDate,
                                    onValueChange = { reportDate = it },
                                    readOnly = !canEditCoScholastic,
                                    label = p10Label(isHindi, "तिथि (dd/mm/yy, उदा. 25/03/27)", "Date (dd/mm/yy, e.g. 25/03/27)"),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (student != null && canEditCoScholastic) {
                StickyGlassActionBar(
                    summaryText = p10Fmt(uiState.phase10HindiLabels, "चयनित: रोल {0}", "Selected: Roll {0}", student.rollNo),
                    summaryValue = p10Fmt(uiState.phase10HindiLabels, "टर्म-{0}", "Term-{0}", selectedTerm),
                    applyNavigationBarInsets = false
                ) {
                    GlassButton(
                        text = p10Fmt(uiState.phase10HindiLabels, "टर्म-{0} विवरण सेव करें", "Save Term-{0} Details", selectedTerm),
                        onClick = {
                            val p = daysPresentText.toIntOrNull() ?: 0
                            val w = workingDaysText.toIntOrNull() ?: 0
                            val err = ReportCalculations.validateAttendance(p, w)
                            if (err != null) {
                                attendanceError = err
                            } else {
                                viewModel.saveTermInfo(
                                    TermInfoEntity(
                                        studentId = student.id,
                                        termNo = selectedTerm,
                                        daysPresent = p,
                                        workingDays = w,
                                        remarks = remarks.trim(),
                                        promotedTo = promotedTo.trim(),
                                        reportDate = reportDate.trim()
                                    )
                                )
                            }
                        },
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.Save,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_term_info_button")
                    )
                }
            }
        }
    }

    if (confirmOverwriteManual && student != null) {
        GlassDialog(
            onDismissRequest = { confirmOverwriteManual = false },
            title = p10Label(uiState.phase10HindiLabels, "मैनुअल उपस्थिति बदलें?", "Overwrite Manual Attendance?"),
            confirmLabel = p10Label(uiState.phase10HindiLabels, "बदलें", "Overwrite"),
            onConfirm = {
                confirmOverwriteManual = false
                viewModel.recalculateStudentTermAttendance(student.id, selectedTerm)
            },
            dismissLabel = p10Label(uiState.phase10HindiLabels, "रद्द", "Cancel"),
            onDismiss = { confirmOverwriteManual = false }
        ) {
            Text(
                text = p10Fmt(
                    uiState.phase10HindiLabels,
                    "{0} के टर्म-{1} की उपस्थिति मैनुअल दर्ज है। क्या इसे दैनिक उपस्थिति योग से बदल दें?",
                    "{0} has a manually entered Term-{1} attendance value. Replace it with the calculated daily attendance total?",
                    student.name,
                    selectedTerm
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun AttendancePill(label: String, value: String, highlight: Boolean = false) {
    val colors = AppTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) colors.primaryAccent else colors.textPrimary
        )
    }
}
