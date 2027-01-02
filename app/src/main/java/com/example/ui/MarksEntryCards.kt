package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StudentEntity
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AcademicGradingEngine
import com.example.domain.AcademicGradingStructureConfig
import com.example.domain.AppModule
import com.example.domain.ExamPublishLockEngine
import com.example.domain.ExamType
import com.example.domain.MarkComponent
import com.example.domain.MarkValidationResult
import com.example.domain.ReportCalculations
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.OfflineBanner
import com.example.ui.design.SkeletonList
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

@Composable
internal fun MarksSubjectOrStudentPicker(
    entryMode: MarksEntryMode,
    subjects: List<String>,
    selectedSubject: String,
    onSubjectSelected: (String) -> Unit,
    students: List<StudentEntity>,
    selectedStudent: StudentEntity?,
    onStudentSelected: (Long) -> Unit,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (entryMode == MarksEntryMode.CLASS_GRID) {
        CompactDropdownSelector(
            label = suiteUiFmt(isHindi, "विषय ({0})", "Subject ({0})", subjects.size),
            selectedValue = selectedSubject.ifEmpty { "-" },
            options = subjects,
            onSelect = onSubjectSelected,
            modifier = modifier,
            testTag = "marks_subject_picker"
        )
    } else {
        val rollPrefix = p10Label(isHindi, "रोल ", "R")
        val noStudentsLabel = p10Label(isHindi, "कोई छात्र नहीं", "No students")
        val stOptions = students.map { "$rollPrefix${it.rollNo} • ${it.name}" }
        val currentLabel = selectedStudent?.let { "$rollPrefix${it.rollNo} • ${it.name}" } ?: noStudentsLabel
        CompactDropdownSelector(
            label = p10Label(isHindi, "छात्र", "Student"),
            selectedValue = currentLabel,
            options = stOptions.ifEmpty { listOf(noStudentsLabel) },
            onSelect = { chosen ->
                val idx = stOptions.indexOf(chosen)
                if (idx in students.indices) onStudentSelected(students[idx].id)
            },
            modifier = modifier,
            testTag = "marks_student_picker"
        )
    }
}

@Composable
internal fun ClassMarkStudentCard(
    student: StudentEntity,
    subjectName: String,
    components: List<MarkComponent>,
    maxSum: Int,
    uiState: SchoolUiState,
    gradingConfig: AcademicGradingStructureConfig? = null,
    examLocked: Boolean = false,
    cellErrors: Map<String, String>,
    invalidDrafts: Map<String, String>,
    onSaveCell: (MarkComponent, String) -> Unit,
    onOpenStudentProfile: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val stMarks = uiState.marksMapForStudent(student.id)
    val rowTotal = components.sumOf { comp ->
        ReportCalculations.numericMarkValue(stMarks[subjectName to comp.key])
    }
    val rowAny = components.any { comp ->
        !stMarks[subjectName to comp.key].isNullOrBlank()
    }
    val rowPct = ReportCalculations.calculatePercentage(rowTotal, maxSum.toDouble())
    val effectivePass = if (gradingConfig != null && gradingConfig.enabled) {
        AcademicGradingEngine.effectivePassPercent(
            gradingConfig,
            uiState.classGroupKeyForClass(student.className, student.schoolId),
            uiState.settings.passPercent
        )
    } else uiState.settings.passPercent
    val rowGrade = if (rowAny) ReportCalculations.evaluateGrade(rowPct, effectivePass, gradingConfig).grade else "-"

    InfoCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onOpenStudentProfile)
                    .testTag("marks_open_profile_${student.id}")
            ) {
                Surface(
                    shape = RoundedCornerShape(DesignTokens.Radius.button),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "#${student.rollNo}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                StudentNameWithStatus(
                    student = student,
                    studentDocId = uiState.studentDocIdFor(student.id),
                    certificates = uiState.schoolCertificates,
                    schoolDocId = uiState.activeSchoolDocId,
                    isHindi = uiState.phase10HindiLabels,
                    nameStyle = MaterialTheme.typography.titleSmall,
                    nameMaxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
            StatusChip(
                label = if (rowAny) "${ReportCalculations.formatNumber(rowTotal)}/$maxSum ($rowGrade)" else "—/$maxSum",
                tone = if (rowAny && rowGrade == "E") StatusTone.ERROR else StatusTone.NEUTRAL,
                isHindi = uiState.phase10HindiLabels
            )
        }

        MarkCellsAdaptiveRow(
            components = components,
            cellKeyFor = { "${student.id}_${subjectName}_${it.key}" },
            storedValueFor = { stMarks[subjectName to it.key].orEmpty() },
            readOnlyFor = { examLocked || !uiState.canEditMarkFor(student, subjectName, it.key) },
            testTagFor = { "mark_cell_${student.id}_${it.key}" },
            invalidDrafts = invalidDrafts,
            cellErrors = cellErrors,
            isHindi = uiState.phase10HindiLabels,
            onCommit = onSaveCell
        )

        val rowErrors = components.mapNotNull { comp ->
            val k = "${student.id}_${subjectName}_${comp.key}"
            cellErrors[k]?.let { "${comp.shortLabel}: $it" }
        }
        if (rowErrors.isNotEmpty()) {
            Text(
                text = rowErrors.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun SingleStudentSubjectCard(
    student: StudentEntity,
    subject: String,
    stMarks: Map<Pair<String, String>, String>,
    components: List<MarkComponent>,
    maxPerSub: Int,
    uiState: SchoolUiState,
    gradingConfig: AcademicGradingStructureConfig? = null,
    examLocked: Boolean = false,
    cellErrors: Map<String, String>,
    invalidDrafts: Map<String, String>,
    onSaveCell: (MarkComponent, String) -> Unit
) {
    val colors = AppTheme.colors
    val subTotal = components.sumOf { comp ->
        ReportCalculations.numericMarkValue(stMarks[subject to comp.key])
    }
    val subAny = components.any { !stMarks[subject to it.key].isNullOrBlank() }
    val effectivePass = if (gradingConfig != null && gradingConfig.enabled) {
        AcademicGradingEngine.effectivePassPercent(
            gradingConfig,
            uiState.classGroupKeyForClass(student.className, student.schoolId),
            uiState.settings.passPercent
        )
    } else uiState.settings.passPercent
    val subGrade = if (subAny) {
        ReportCalculations.evaluateGrade(
            ReportCalculations.calculatePercentage(subTotal, maxPerSub.toDouble()),
            effectivePass,
            gradingConfig
        ).grade
    } else "-"

    InfoCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = subject,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            StatusChip(
                label = if (subAny) "${ReportCalculations.formatNumber(subTotal)}/$maxPerSub ($subGrade)" else "—/$maxPerSub",
                tone = if (subAny && subGrade == "E") StatusTone.ERROR else StatusTone.INFO,
                isHindi = uiState.phase10HindiLabels
            )
        }

        MarkCellsAdaptiveRow(
            components = components,
            cellKeyFor = { "${student.id}_${subject}_${it.key}" },
            storedValueFor = { stMarks[subject to it.key].orEmpty() },
            readOnlyFor = { examLocked || !uiState.canEditMarkFor(student, subject, it.key) },
            testTagFor = { "solo_cell_${subject}_${it.key}" },
            invalidDrafts = invalidDrafts,
            cellErrors = cellErrors,
            isHindi = uiState.phase10HindiLabels,
            onCommit = onSaveCell
        )

        val rowErrors = components.mapNotNull { comp ->
            val k = "${student.id}_${subject}_${comp.key}"
            cellErrors[k]?.let { "${comp.shortLabel}: $it" }
        }
        if (rowErrors.isNotEmpty()) {
            Text(
                text = rowErrors.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun MarkCellsAdaptiveRow(
    components: List<MarkComponent>,
    cellKeyFor: (MarkComponent) -> String,
    storedValueFor: (MarkComponent) -> String,
    readOnlyFor: (MarkComponent) -> Boolean,
    testTagFor: (MarkComponent) -> String,
    invalidDrafts: Map<String, String>,
    cellErrors: Map<String, String>,
    isHindi: Boolean,
    onCommit: (MarkComponent, String) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tightGrid = (maxWidth < 340.dp || fontScale > 1.25f) && components.size > 2
        if (tightGrid) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                components.chunked(2).forEach { chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chunk.forEach { comp ->
                            val key = cellKeyFor(comp)
                            MarkInputCell(
                                label = "${comp.shortLabel} (${comp.maxMarks})",
                                storedValue = storedValueFor(comp),
                                invalidDraft = invalidDrafts[key],
                                errorText = cellErrors[key],
                                readOnly = readOnlyFor(comp),
                                isHindi = isHindi,
                                onCommit = { text -> onCommit(comp, text) },
                                modifier = Modifier.weight(1f),
                                testTag = testTagFor(comp)
                            )
                        }
                        if (chunk.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                components.forEach { comp ->
                    val key = cellKeyFor(comp)
                    MarkInputCell(
                        label = "${comp.shortLabel} (${comp.maxMarks})",
                        storedValue = storedValueFor(comp),
                        invalidDraft = invalidDrafts[key],
                        errorText = cellErrors[key],
                        readOnly = readOnlyFor(comp),
                        isHindi = isHindi,
                        onCommit = { text -> onCommit(comp, text) },
                        modifier = Modifier.weight(1f),
                        testTag = testTagFor(comp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun MarkInputCell(
    label: String,
    storedValue: String,
    invalidDraft: String?,
    errorText: String?,
    readOnly: Boolean = false,
    isHindi: Boolean = false,
    onCommit: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val focusManager = LocalFocusManager.current
    var text by remember(storedValue, invalidDraft) { mutableStateOf(invalidDraft ?: storedValue) }
    var isFocused by remember { mutableStateOf(false) }

    val isAbsent = text.trim().equals("AB", ignoreCase = true)
    val hasError = errorText != null

    val borderColor = when {
        hasError -> colors.negativeAmount
        isAbsent -> colors.warningMoneyDue
        isFocused && !readOnly -> colors.primaryAccent
        else -> colors.solidBorder
    }
    val bgColor = when {
        hasError -> colors.negativeAmountContainer
        isAbsent -> colors.warningMoneyDueContainer
        readOnly -> colors.solidSubtleSurface.copy(alpha = 0.65f)
        else -> colors.solidSubtleSurface
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Surface(
            shape = RoundedCornerShape(radii.md),
            color = bgColor,
            border = BorderStroke(if ((isFocused && !readOnly) || hasError) 1.5.dp else 1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { updated ->
                        if (!readOnly) {
                            text = updated.take(6)
                            onCommit(text)
                        }
                    },
                    readOnly = readOnly,
                    enabled = !readOnly,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = when {
                            hasError -> colors.onDangerContainer
                            isAbsent -> colors.onWarningContainer
                            else -> colors.textPrimary
                        }
                    ),
                    cursorBrush = SolidColor(colors.primaryAccent),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            if (!readOnly) onCommit(text)
                            focusManager.moveFocus(FocusDirection.Next)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                        .onFocusChanged { state ->
                            if (isFocused && !state.isFocused && !readOnly) {
                                onCommit(text)
                            }
                            isFocused = state.isFocused
                        }
                )
                if (text.isEmpty()) {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary.copy(alpha = 0.55f)
                    )
                }
            }
        }

        if (!readOnly) {
            val abContentDesc = if (isAbsent) {
                suiteUiFmt(isHindi, "{0} का अनुपस्थित चिह्न हटाएँ", "Clear absent mark for {0}", label)
            } else {
                suiteUiFmt(isHindi, "{0} को अनुपस्थित चिह्नित करें", "Mark absent for {0}", label)
            }
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = if (isAbsent) colors.warningMoneyDue else colors.solidSubtleSurface,
                border = BorderStroke(1.dp, if (isAbsent) colors.warningMoneyDue else colors.solidBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = abContentDesc }
                    .clickable {
                        val nextVal = if (isAbsent) "" else "AB"
                        text = nextVal
                        onCommit(nextVal)
                    }
                    .testTag("${testTag}_ab")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "AB",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = if (isAbsent) colors.onWarningMoneyDue else colors.textSecondary
                    )
                }
            }
        }
    }
}
