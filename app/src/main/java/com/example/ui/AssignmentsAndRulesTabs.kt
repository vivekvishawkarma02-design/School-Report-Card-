package com.example.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.domain.AssignmentWarning
import com.example.domain.AssignmentWarningType
import com.example.domain.ClassSectionAssignment
import com.example.domain.DefaultSchoolTemplate
import com.example.domain.TeacherSetupValidator
import com.example.domain.PreferredTimeOfDay
import com.example.domain.SubjectRule
import com.example.domain.SubjectTeacherAssignment
import com.example.domain.TeacherProfile
import com.example.domain.TeacherWorkloadSummary
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme

// =============================================================================
// TAB 3: CLASS-SUBJECT-TEACHER ASSIGNMENTS & CLASS TEACHER
// =============================================================================
@Composable
fun ClassAssignmentsTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    canEdit: Boolean,
    allWarnings: List<AssignmentWarning>,
    workloadsByTeacherId: Map<String, TeacherWorkloadSummary>,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val activeSchoolDocId = uiState.activeSchoolDocId
    val isHindi = uiState.phase10HindiLabels
    val classes = uiState.activeSchoolClassNames
    var selectedClass by remember(activeSchoolDocId, classes) {
        mutableStateOf(uiState.effectiveClassName.ifBlank { classes.firstOrNull().orEmpty() })
    }
    val sections = remember(uiState.availableSections, uiState.classAssignments, activeSchoolDocId, selectedClass) {
        val fromAssign = uiState.classAssignments
            .filter { it.schoolId == activeSchoolDocId && it.className.equals(selectedClass, ignoreCase = true) }
            .map { it.section }
        (DefaultSchoolTemplate.defaultSections + uiState.availableSections + fromAssign).distinct().sorted()
    }
    var selectedSection by remember(activeSchoolDocId, selectedClass) {
        mutableStateOf(uiState.filter.section.ifBlank { "A" })
    }

    val subjectsForClass = remember(activeSchoolDocId, selectedClass, uiState.subjects, uiState.schoolClasses, uiState.classGroups) {
        if (selectedClass.isBlank()) emptyList() else uiState.subjectsForClass(selectedClass, uiState.activeSchool.id)
    }

    val savedAssignment = remember(activeSchoolDocId, selectedClass, selectedSection, uiState.classAssignments) {
        val docId = TeachersAndSetupRepository.makeAssignmentDocId(activeSchoolDocId, selectedClass, selectedSection)
        uiState.classAssignments.firstOrNull {
            it.id == docId || (
                it.schoolId == activeSchoolDocId &&
                    it.className.equals(selectedClass, ignoreCase = true) &&
                    it.section.equals(selectedSection, ignoreCase = true)
                )
        }
    }

    var classTeacherId by remember(savedAssignment, activeSchoolDocId, selectedClass, selectedSection) {
        mutableStateOf(savedAssignment?.classTeacherId.orEmpty())
    }
    val draftBySubject = remember(savedAssignment, subjectsForClass, activeSchoolDocId, selectedClass, selectedSection) {
        mutableStateMapOf<String, Pair<String, Int>>().apply {
            val savedMap = savedAssignment?.subjectAssignments?.associateBy { it.subjectName.lowercase() }.orEmpty()
            subjectsForClass.forEach { sub ->
                val found = savedMap[sub.lowercase()]
                put(sub, (found?.teacherId.orEmpty()) to (found?.periodsPerWeek ?: 0))
            }
        }
    }
    var hasUnsavedEdits by remember(savedAssignment, activeSchoolDocId, selectedClass, selectedSection) {
        mutableStateOf(false)
    }

    val liveDraftAssignment = remember(
        activeSchoolDocId,
        selectedClass,
        selectedSection,
        classTeacherId,
        draftBySubject.toMap(),
        subjectsForClass,
        savedAssignment
    ) {
        ClassSectionAssignment(
            id = savedAssignment?.id ?: TeachersAndSetupRepository.makeAssignmentDocId(activeSchoolDocId, selectedClass, selectedSection),
            schoolId = activeSchoolDocId,
            className = selectedClass,
            section = selectedSection,
            classTeacherId = classTeacherId,
            subjectAssignments = subjectsForClass.map { sub ->
                val (tid, pds) = draftBySubject[sub] ?: ("" to 0)
                SubjectTeacherAssignment(subjectName = sub, teacherId = tid, periodsPerWeek = pds)
            }
        )
    }

    val liveWarningsForClass = remember(
        liveDraftAssignment,
        uiState.teachers,
        uiState.periodStructuresBySchool,
        uiState.classAssignments,
        uiState.schools,
        uiState.schoolDocIdByLongId
    ) {
        val mergedAssignments = uiState.classAssignments
            .filterNot { it.id == liveDraftAssignment.id } + liveDraftAssignment
        val allLive = TeacherSetupValidator.evaluateAllWarnings(
            teachers = uiState.teachers,
            periodStructuresBySchool = uiState.periodStructuresBySchool,
            assignments = mergedAssignments,
            schoolNamesById = uiState.schoolNamesByDocId
        )
        val key = "${liveDraftAssignment.schoolId}|${liveDraftAssignment.className}|${liveDraftAssignment.section}"
        val assignedTeacherIds = (liveDraftAssignment.subjectAssignments.mapNotNull { it.teacherId.takeIf { id -> id.isNotBlank() } } +
            listOfNotNull(liveDraftAssignment.classTeacherId.takeIf { it.isNotBlank() })).toSet()
        allLive.filter { w ->
            w.classSectionKey == key || (w.teacherId != null && w.teacherId in assignedTeacherIds)
        }.distinctBy { "${it.type}_${it.message}" }
    }

    val schoolStructure = uiState.periodStructureForSchool(activeSchoolDocId)
    val availablePeriodsPerWeek = schoolStructure.totalTeachingPeriodsPerWeek()
    val totalAssigned = liveDraftAssignment.totalAssignedPeriods

    val orderedTeachers = remember(uiState.teachers, activeSchoolDocId) {
        uiState.teachers.sortedWith(
            compareByDescending<TeacherProfile> { it.active }
                .thenByDescending { activeSchoolDocId in it.schoolIds }
                .thenBy { it.name.lowercase() }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = scrollBottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(intensity = GlassIntensity.Prominent) {
                    AdaptiveTitleText(
                        text = p10Fmt(
                            isHindi,
                            "{0} — कक्षा असाइनमेंट",
                            "{0} — Class Assignments",
                            com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool)
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.primaryAccent,
                        maxLines = 2
                    )

                    val noClassesLabel = p10Label(isHindi, "कोई कक्षा नहीं", "No classes")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1.4f)) {
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "कक्षा", "Class"),
                                selectedValue = selectedClass.ifBlank { noClassesLabel },
                                options = classes.ifEmpty { listOf(noClassesLabel) },
                                onSelect = { chosen ->
                                    if (chosen in classes) selectedClass = chosen
                                },
                                testTag = "assign_class_picker"
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "सेक्शन", "Section"),
                                selectedValue = selectedSection,
                                options = sections,
                                onSelect = { selectedSection = it },
                                testTag = "assign_section_picker"
                            )
                        }
                    }

                    val notAssignedLabel = p10Label(isHindi, "असाइन नहीं", "Not assigned")
                    val otherSchoolLabel = p10Label(isHindi, "अन्य स्कूल", "other school")
                    val inactiveLabel = p10Label(isHindi, "निष्क्रिय", "inactive")
                    val ctOptions = listOf(notAssignedLabel) + orderedTeachers.map { t ->
                        val suffix = buildList {
                            if (activeSchoolDocId !in t.schoolIds) add(otherSchoolLabel)
                            if (!t.active) add(inactiveLabel)
                        }.joinToString(", ")
                        if (suffix.isNotEmpty()) "${t.name} ($suffix)" else t.name
                    }
                    val selectedCtLabel = if (classTeacherId.isBlank()) {
                        notAssignedLabel
                    } else {
                        val idx = orderedTeachers.indexOfFirst { it.id == classTeacherId }
                        if (idx >= 0) ctOptions[idx + 1] else notAssignedLabel
                    }

                    if (canEdit) {
                        CompactDropdownSelector(
                            label = p10Fmt(isHindi, "कक्षा शिक्षक ({0}-{1})", "Class Teacher ({0}-{1})", selectedClass.ifBlank { "-" }, selectedSection),
                            selectedValue = selectedCtLabel,
                            options = ctOptions,
                            onSelect = { chosen ->
                                val idx = ctOptions.indexOf(chosen)
                                classTeacherId = if (idx <= 0) "" else orderedTeachers[idx - 1].id
                                hasUnsavedEdits = true
                            },
                            testTag = "assign_class_teacher_picker"
                        )
                    } else {
                        Text(
                            text = p10Fmt(isHindi, "कक्षा शिक्षक: {0}", "Class Teacher: {0}", selectedCtLabel),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }

                    val matched = totalAssigned == availablePeriodsPerWeek
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Regular,
                        tintOverride = if (matched) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                        borderOverride = BorderStroke(
                            1.dp,
                            if (matched) colors.positiveAmount.copy(alpha = 0.4f) else colors.warningMoneyDue.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("assign_period_budget_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (matched) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = if (matched) colors.positiveAmount else colors.warningMoneyDue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = p10Fmt(
                                    isHindi,
                                    "असाइन किए गए: {0} / {1} स्कूल पीरियड स्लॉट/सप्ताह",
                                    "Assigned: {0} / {1} school period slots/week",
                                    totalAssigned,
                                    availablePeriodsPerWeek
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (matched) colors.positiveAmount else colors.warningMoneyDue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (liveWarningsForClass.isNotEmpty()) {
                item {
                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        tintOverride = colors.warningMoneyDueContainer,
                        borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("assign_warnings_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = colors.warningMoneyDue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = p10Fmt(
                                    isHindi,
                                    "चेतावनियाँ ({0}) — गैर-अवरोधक",
                                    "Warnings ({0}) — Non-blocking",
                                    liveWarningsForClass.size
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.warningMoneyDue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        liveWarningsForClass.forEach { w ->
                            Text(
                                text = "• ${w.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            if (subjectsForClass.isEmpty()) {
                item {
                    EmptyState(
                        icon = AppIcons.Academics,
                        title = p10Label(uiState.phase10HindiLabels, "कोई विषय सेट नहीं", "No subjects configured"),
                        message = p10Label(uiState.phase10HindiLabels, "स्कूल व कक्षा समूह में जाकर इस समूह के विषय जोड़ें।", "Add subjects for this class group under Schools & Class Groups.")
                    )
                }
            } else {
                items(subjectsForClass, key = { "sub_assign_$it" }) { subjectName ->
                    val (assignedTid, periodsPerWeek) = draftBySubject[subjectName] ?: ("" to 0)
                    val assignedTeacher = orderedTeachers.firstOrNull { it.id == assignedTid }
                    val subjectMismatch = assignedTeacher != null && periodsPerWeek > 0 &&
                        assignedTeacher.subjects.none { it.equals(subjectName, ignoreCase = true) }

                    SubjectAssignmentRowCard(
                        subjectName = subjectName,
                        assignedTeacher = assignedTeacher,
                        periodsPerWeek = periodsPerWeek,
                        orderedTeachers = orderedTeachers,
                        activeSchoolDocId = activeSchoolDocId,
                        workloadsByTeacherId = workloadsByTeacherId,
                        subjectMismatch = subjectMismatch,
                        canEdit = canEdit,
                        isHindi = isHindi,
                        onTeacherSelected = { newTid ->
                            val nextPeriods = if (newTid.isNotBlank() && periodsPerWeek == 0) 5 else periodsPerWeek
                            draftBySubject[subjectName] = newTid to nextPeriods
                            hasUnsavedEdits = true
                        },
                        onPeriodsChanged = { newPeriods ->
                            draftBySubject[subjectName] = assignedTid to newPeriods
                            hasUnsavedEdits = true
                        }
                    )
                }
            }
        }

        if (canEdit && selectedClass.isNotBlank()) {
            StickyGlassActionBar(
                summaryText = p10Fmt(isHindi, "{0}-{1} पीरियड", "{0}-{1} Periods", selectedClass, selectedSection),
                summaryValue = p10Fmt(isHindi, "{0} / {1} सप्ताह", "{0} / {1} wk", totalAssigned, availablePeriodsPerWeek),
                applyNavigationBarInsets = false
            ) {
                GlassButton(
                    text = if (hasUnsavedEdits || savedAssignment == null) {
                        p10Fmt(isHindi, "असाइनमेंट सहेजें ({0}-{1})", "Save Assignments ({0}-{1})", selectedClass, selectedSection)
                    } else {
                        p10Fmt(isHindi, "असाइनमेंट सहेजे गए ({0}-{1})", "Assignments Saved ({0}-{1})", selectedClass, selectedSection)
                    },
                    onClick = {
                        viewModel.saveClassAssignment(liveDraftAssignment) { ok, _ ->
                            if (ok) hasUnsavedEdits = false
                        }
                    },
                    enabled = hasUnsavedEdits || savedAssignment == null,
                    leadingIcon = Icons.Default.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_class_assignments_button")
                )
            }
        }
    }
}

@Composable
private fun SubjectAssignmentRowCard(
    subjectName: String,
    assignedTeacher: TeacherProfile?,
    periodsPerWeek: Int,
    orderedTeachers: List<TeacherProfile>,
    activeSchoolDocId: String,
    workloadsByTeacherId: Map<String, TeacherWorkloadSummary>,
    subjectMismatch: Boolean,
    canEdit: Boolean,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi",
    onTeacherSelected: (String) -> Unit,
    onPeriodsChanged: (Int) -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale

    val sortedForSubject = remember(orderedTeachers, subjectName) {
        orderedTeachers.sortedWith(
            compareByDescending<TeacherProfile> { it.active }
                .thenByDescending { t -> t.subjects.any { it.equals(subjectName, ignoreCase = true) } }
                .thenByDescending { activeSchoolDocId in it.schoolIds }
                .thenBy { it.name.lowercase() }
        )
    }

    val unassignedLabel = p10Label(isHindi, "असाइन नहीं", "Unassigned")
    val options = remember(sortedForSubject, workloadsByTeacherId, subjectName, unassignedLabel) {
        listOf(unassignedLabel) + sortedForSubject.map { t ->
            val load = workloadsByTeacherId[t.id]
            val loadStr = if (load != null) "${load.totalPeriodsPerWeek}/${load.weeklyPeriodLimit}" else "0/${t.maxPeriodsPerDay * 6}"
            val teaches = t.subjects.any { it.equals(subjectName, ignoreCase = true) }
            val tag = if (teaches) "✓" else "!"
            "${t.name} [$tag • $loadStr]"
        }
    }
    val selectedLabel = if (assignedTeacher == null) {
        unassignedLabel
    } else {
        val idx = sortedForSubject.indexOfFirst { it.id == assignedTeacher.id }
        if (idx >= 0) options[idx + 1] else assignedTeacher.name
    }

    GlassCard(
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(12.dp),
        borderOverride = if (subjectMismatch) BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.65f)) else null
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)

            @Composable
            fun StepperControls() {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { if (periodsPerWeek > 0) onPeriodsChanged(periodsPerWeek - 1) },
                        enabled = canEdit && periodsPerWeek > 0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("assign_minus_${subjectName}")
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = p10Fmt(
                                isHindi,
                                "{0} के पीरियड घटाएँ",
                                "Decrease periods for {0}",
                                subjectName
                            )
                        )
                    }
                    GlassSurface(
                        shape = RoundedCornerShape(radii.sm),
                        intensity = GlassIntensity.Subtle
                    ) {
                        Text(
                            text = p10Fmt(
                                isHindi,
                                "{0}/सप्ताह",
                                "{0}/wk",
                                periodsPerWeek
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = { if (periodsPerWeek < 30) onPeriodsChanged(periodsPerWeek + 1) },
                        enabled = canEdit && periodsPerWeek < 30,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("assign_plus_${subjectName}")
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = p10Fmt(
                                isHindi,
                                "{0} के पीरियड बढ़ाएँ",
                                "Increase periods for {0}",
                                subjectName
                            )
                        )
                    }
                }
            }

            if (isTight) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AdaptiveTitleText(
                        text = subjectName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2
                    )
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        StepperControls()
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AdaptiveTitleText(
                        text = subjectName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    StepperControls()
                }
            }
        }

        if (canEdit) {
            CompactDropdownSelector(
                label = p10Label(isHindi, "शिक्षक (✓ = विषय सूची में)", "Teacher (✓ = in subject list)"),
                selectedValue = selectedLabel,
                options = options,
                onSelect = { chosen ->
                    val idx = options.indexOf(chosen)
                    onTeacherSelected(if (idx <= 0) "" else sortedForSubject[idx - 1].id)
                },
                testTag = "assign_teacher_${subjectName}"
            )
        } else {
            Text(
                text = p10Fmt(isHindi, "शिक्षक: {0}", "Teacher: {0}", assignedTeacher?.name ?: unassignedLabel),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        if (subjectMismatch) {
            Text(
                text = p10Fmt(
                    isHindi,
                    "नोट: '{0}', {1} के पढ़ाने योग्य विषयों में सूचीबद्ध नहीं है।",
                    "Note: '{0}' is not listed in {1}'s teachable subjects.",
                    subjectName,
                    assignedTeacher?.name.orEmpty()
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.warningMoneyDue
            )
        }
    }
}

