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
// TAB 4: TEACHER WORKLOAD OVERVIEW
// =============================================================================
@Composable
fun TeacherWorkloadTab(
    uiState: SchoolUiState,
    workloads: List<TeacherWorkloadSummary>,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val isHindi = uiState.phase10HindiLabels
    var searchQuery by remember { mutableStateOf("") }
    var filterWarningsOnly by remember { mutableStateOf(false) }

    val filtered = remember(workloads, searchQuery, filterWarningsOnly) {
        val q = searchQuery.trim()
        workloads.filter { w ->
            val warnOk = !filterWarningsOnly || w.warnings.isNotEmpty() || w.isOverLimit
            val queryOk = q.isEmpty() ||
                w.teacher.name.contains(q, ignoreCase = true) ||
                w.assignments.any {
                    it.subjectName.contains(q, ignoreCase = true) ||
                        it.schoolName.contains(q, ignoreCase = true) ||
                        it.className.contains(q, ignoreCase = true)
                }
            warnOk && queryOk
        }.sortedWith(
            compareByDescending<TeacherWorkloadSummary> { it.warnings.isNotEmpty() }
                .thenByDescending { it.totalPeriodsPerWeek }
                .thenBy { it.teacher.name.lowercase() }
        )
    }

    val totalWarnings = remember(workloads) { workloads.sumOf { it.warnings.size } }
    val overLimitCount = remember(workloads) { workloads.count { it.isOverLimit } }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = scrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(intensity = GlassIntensity.Prominent) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "शिक्षक साप्ताहिक कार्यभार (सभी स्कूल)", "Teacher Weekly Workload (All Schools)"),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primaryAccent,
                    maxLines = 2
                )
                Text(
                    text = p10Fmt(
                        isHindi,
                        "{0} शिक्षक • {1} सीमा से अधिक • {2} चेतावनी",
                        "{0} teacher(s) • {1} over limit • {2} warning(s)",
                        workloads.size,
                        overLimitCount,
                        totalWarnings
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                GlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = p10Label(isHindi, "शिक्षक, स्कूल, कक्षा या विषय खोजें", "Search teacher, school, class, or subject"),
                    leadingIcon = Icons.Default.Search,
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = p10Label(isHindi, "खोज साफ़ करें", "Clear search"))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.testTag("workload_search_input")
                )
                GlassChip(
                    label = p10Label(isHindi, "केवल चेतावनियाँ", "Warnings only"),
                    selected = filterWarningsOnly,
                    isWarning = true,
                    onClick = { filterWarningsOnly = !filterWarningsOnly },
                    modifier = Modifier.testTag("workload_filter_warnings")
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    icon = AppIcons.Teacher,
                    title = if (workloads.isEmpty()) {
                        p10Label(isHindi, "अभी कोई कार्यभार डेटा नहीं", "No workload data yet")
                    } else {
                        p10Label(isHindi, "कोई मिलान करने वाला शिक्षक नहीं", "No matching teachers")
                    },
                    message = if (workloads.isEmpty()) {
                        p10Label(isHindi, "साप्ताहिक कार्यभार देखने के लिए शिक्षक जोड़ें और विषय असाइन करें।", "Add teachers and assign subjects to see weekly workloads here.")
                    } else {
                        p10Label(isHindi, "खोज साफ़ करें या चेतावनी फ़िल्टर बंद करें।", "Try clearing your search or turning off the warnings filter.")
                    }
                )
            }
        } else {
            items(filtered, key = { "wl_${it.teacher.id}" }) { summary ->
                TeacherWorkloadCard(summary = summary, uiState = uiState)
            }
        }
    }
}

@Composable
private fun TeacherWorkloadCard(
    summary: TeacherWorkloadSummary,
    uiState: SchoolUiState
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val ratio = if (summary.weeklyPeriodLimit > 0) {
        (summary.totalPeriodsPerWeek.toFloat() / summary.weeklyPeriodLimit.toFloat()).coerceIn(0f, 1f)
    } else if (summary.totalPeriodsPerWeek > 0) 1f else 0f

    GlassCard(
        intensity = GlassIntensity.Regular,
        borderOverride = when {
            summary.isOverLimit -> BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.55f))
            summary.warnings.isNotEmpty() -> BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.55f))
            else -> null
        },
        modifier = Modifier.testTag("workload_card_${summary.teacher.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudentPhotoThumbnail(
                photoBase64 = summary.teacher.photoBase64,
                studentName = summary.teacher.name.ifBlank { "T" },
                size = 42.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = summary.teacher.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2
                )
                val schoolNames = summary.teacher.schoolIds.map { uiState.schoolNameByDocId(it) }.joinToString(", ")
                val isHindi = uiState.phase10HindiLabels
                Text(
                    text = schoolNames.ifBlank { p10Label(isHindi, "कोई स्कूल चुना नहीं गया", "No school selected") },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = if (summary.isOverLimit) colors.negativeAmountContainer else colors.positiveAmountContainer
            ) {
                Text(
                    text = p10Fmt(uiState.phase10HindiLabels, "{0} / {1} पीरियड/सप्ताह", "{0} / {1} pds/wk", summary.totalPeriodsPerWeek, summary.weeklyPeriodLimit),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (summary.isOverLimit) colors.negativeAmount else colors.positiveAmount,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(androidx.compose.foundation.shape.CircleShape),
            color = if (summary.isOverLimit) colors.negativeAmount else colors.primaryAccent,
            trackColor = colors.solidSubtleSurface
        )

        Text(
            text = p10Fmt(
                uiState.phase10HindiLabels,
                "सीमा: {0}/दिन × {1} कार्य दिवस • अधिकतम {2} लगातार",
                "Limit: {0}/day × {1} working day(s) • Max {2} consecutive",
                summary.teacher.maxPeriodsPerDay,
                summary.effectiveWorkingDaysCount,
                summary.teacher.maxConsecutivePeriods
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )

        if (summary.classTeacherOf.isNotEmpty()) {
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle
            ) {
                val ctText = summary.classTeacherOf.joinToString(", ") { "${it.second} (${it.first})" }
                Text(
                    text = p10Fmt(uiState.phase10HindiLabels, "कक्षा शिक्षक: {0}", "Class Teacher: {0}", ctText),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryAccent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (summary.warnings.isNotEmpty()) {
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                tintOverride = if (summary.isOverLimit) colors.negativeAmountContainer else colors.warningMoneyDueContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    summary.warnings.forEach { w ->
                        Text(
                            text = "⚠ ${w.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (w.type == AssignmentWarningType.TEACHER_OVER_WEEKLY_LIMIT) colors.negativeAmount else colors.warningMoneyDue
                        )
                    }
                }
            }
        }

        if (summary.assignments.isEmpty()) {
            Text(
                text = p10Label(uiState.phase10HindiLabels, "अभी कोई कक्षा-विषय पीरियड असाइन नहीं है।", "No class-subject periods assigned yet."),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.5f))
            summary.assignments.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.className}-${item.section} • ${item.subjectName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = item.schoolName,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = p10Fmt(uiState.phase10HindiLabels, "{0} / सप्ताह", "{0} / wk", item.periodsPerWeek),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent
                    )
                }
            }
        }
    }
}

// =============================================================================
// TAB 5: OPTIONAL SUBJECT RULES (Per Subject in Active School)
// =============================================================================
@Composable
fun SubjectRulesTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    canEdit: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val activeSchoolDocId = uiState.activeSchoolDocId
    val schoolRulesByLower = remember(uiState.subjectRules, activeSchoolDocId) {
        uiState.subjectRules
            .filter { it.schoolId == activeSchoolDocId }
            .associateBy { it.subjectName.lowercase() }
    }
    val subjectsList = remember(uiState.subjects, uiState.activeSchool.id, schoolRulesByLower) {
        (uiState.configuredSubjectsForSchool(uiState.activeSchool.id) + schoolRulesByLower.values.map { it.subjectName })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = scrollBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(intensity = GlassIntensity.Prominent) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = colors.primaryAccent)
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = p10Fmt(
                                uiState.phase10HindiLabels,
                                "वैकल्पिक विषय नियम — {0}",
                                "Optional Subject Rules — {0}",
                                com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool)
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                        Text(
                            text = p10Label(
                                uiState.phase10HindiLabels,
                                "ये प्राथमिकताएँ टाइमटेबल शेड्यूलिंग और ऑटो-जनरेशन का मार्गदर्शन करती हैं।",
                                "These preferences guide timetable scheduling and auto-generation."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        if (subjectsList.isEmpty()) {
            item {
                EmptyState(
                    icon = AppIcons.Academics,
                    title = p10Label(uiState.phase10HindiLabels, "कोई विषय सेट नहीं", "No subjects configured"),
                    message = p10Fmt(
                        uiState.phase10HindiLabels,
                        "{0} में अभी कोई विषय सेट नहीं है।",
                        "No subjects configured in {0} yet.",
                        com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool)
                    )
                )
            }
        } else {
            items(subjectsList, key = { "srule_${activeSchoolDocId}_$it" }) { subjectName ->
                val rule = schoolRulesByLower[subjectName.lowercase()] ?: SubjectRule(
                    id = TeachersAndSetupRepository.makeSubjectRuleDocId(activeSchoolDocId, subjectName),
                    schoolId = activeSchoolDocId,
                    subjectName = subjectName
                )
                SubjectRuleCard(
                    rule = rule,
                    canEdit = canEdit,
                    isHindi = uiState.phase10HindiLabels,
                    onUpdateRule = { updated -> viewModel.saveSubjectRule(updated) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectRuleCard(
    rule: SubjectRule,
    canEdit: Boolean,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi",
    onUpdateRule: (SubjectRule) -> Unit
) {
    val colors = AppTheme.colors
    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = Modifier.testTag("subject_rule_card_${rule.subjectName}")
    ) {
        AdaptiveTitleText(
            text = rule.subjectName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.primaryAccent,
            maxLines = 2
        )

        Text(
            text = p10Label(isHindi, "दिन का पसंदीदा समय", "Preferred Time of Day"),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreferredTimeOfDay.entries.forEach { pref ->
                GlassChip(
                    label = pref.label,
                    selected = rule.preferredTimeOfDay == pref,
                    enabled = canEdit || rule.preferredTimeOfDay == pref,
                    onClick = {
                        if (canEdit && rule.preferredTimeOfDay != pref) {
                            onUpdateRule(rule.copy(preferredTimeOfDay = pref))
                        }
                    }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                p10Label(isHindi, "डबल पीरियड हो सकता है", "Can be a double period"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = rule.allowDoublePeriod,
                enabled = canEdit,
                onCheckedChange = { onUpdateRule(rule.copy(allowDoublePeriod = it)) },
                modifier = Modifier.testTag("rule_double_${rule.subjectName}")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                p10Label(isHindi, "दिन में अधिकतम एक बार", "Maximum once per day"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = rule.maxOncePerDay,
                enabled = canEdit,
                onCheckedChange = { onUpdateRule(rule.copy(maxOncePerDay = it)) },
                modifier = Modifier.testTag("rule_once_day_${rule.subjectName}")
            )
        }
    }
}
