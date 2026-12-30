package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.InstitutionEnvironment
import com.example.domain.InstitutionEnvironmentResolver
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

@Composable
internal fun rememberActiveInstitutionEnvironment(
    uiState: SchoolUiState,
    refreshNonce: Int = 0
): InstitutionEnvironment {
    val context = LocalContext.current
    val activeSchoolId = uiState.activeSchool.id
    val templateKeys = remember(uiState.classGroups, activeSchoolId) {
        uiState.classGroups
            .filter { it.schoolId == activeSchoolId }
            .map { it.templateKey }
    }
    val cloudSchool = uiState.schoolRecordsByDocId[uiState.activeSchoolDocId]
    return remember(
        uiState.activeOrgId,
        uiState.activeSchoolDocId,
        cloudSchool?.institutionEnvironment,
        templateKeys,
        refreshNonce
    ) {
        val cloudOverride = InstitutionEnvironment.fromWire(cloudSchool?.institutionEnvironment)
        val hasStandardSchoolKeys = templateKeys.any { key ->
            key.equals("PRE_PRIMARY", ignoreCase = true) ||
                key.equals("PRIMARY", ignoreCase = true) ||
                key.equals("MIDDLE", ignoreCase = true) ||
                key.startsWith("k12_", ignoreCase = true)
        }
        val orgCreationPref = OfflinePrefsStore(context).loadOrgEnvironmentPref(uiState.activeOrgId)
        val effectiveOverride = when {
            cloudOverride == InstitutionEnvironment.SCHOOL -> InstitutionEnvironment.SCHOOL
            cloudOverride != null -> {
                if (cloudOverride == InstitutionEnvironment.COACHING && orgCreationPref == InstitutionEnvironment.ACADEMY) {
                    InstitutionEnvironment.ACADEMY
                } else {
                    cloudOverride
                }
            }
            hasStandardSchoolKeys -> null
            else -> orgCreationPref
        }
        InstitutionEnvironmentResolver.resolve(effectiveOverride, templateKeys)
    }
}

/**
 * Auto-Selected Environment Summary & Grouping Hub for School (K-12) vs Academic Institute vs Coaching mode.
 * Resolves automatically from the organisation/campus setup without manual dashboard mode-switcher buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstitutionModeAndBatchCard(
    uiState: SchoolUiState,
    isHindi: Boolean,
    onOpenStructureSetup: () -> Unit = {},
    onOpenMarksOrTests: () -> Unit = {},
    onOpenFees: () -> Unit = {},
    onOpenStudents: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val currentEnv = rememberActiveInstitutionEnvironment(uiState)
    val terms = remember(currentEnv) { InstitutionEnvironmentResolver.terminology(currentEnv) }

    val activeSchoolId = uiState.activeSchool.id
    val schoolGroups = remember(uiState.classGroups, activeSchoolId) {
        uiState.classGroups.filter { it.schoolId == activeSchoolId }.sortedBy { it.sortOrder }
    }
    val schoolClasses = remember(uiState.schoolClasses, activeSchoolId) {
        uiState.schoolClasses.filter { it.schoolId == activeSchoolId }.sortedBy { it.sortOrder }
    }
    val schoolStudents = remember(uiState.allStudents, activeSchoolId) {
        uiState.allStudents.filter { it.schoolId == activeSchoolId }
    }
    val summaries = remember(schoolGroups, schoolClasses, schoolStudents) {
        val groupedUnits = schoolGroups.map { grp ->
            val unitNames = schoolClasses.filter { it.classGroupId == grp.id }.map { it.name }
            grp.name to unitNames
        }
        InstitutionEnvironmentResolver.buildBatchGroupSummaries(
            groupNameToUnits = groupedUnits,
            studentUnitNames = schoolStudents.map { it.className }
        )
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("institution_mode_batch_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when (currentEnv) {
                            InstitutionEnvironment.COACHING -> Icons.Default.AutoAwesome
                            InstitutionEnvironment.ACADEMY -> Icons.Default.MenuBook
                            InstitutionEnvironment.SCHOOL -> Icons.Default.School
                        },
                        contentDescription = null,
                        tint = colors.primaryAccent
                    )
                    AdaptiveTitleText(
                        text = suiteUiFmt(
                            isHindi,
                            "{0} और {1}",
                            "{0} · {1}",
                            suiteUiStr(isHindi, currentEnv.labelHi, currentEnv.labelEn),
                            suiteUiStr(isHindi, terms.groupSectionLabelHi, terms.groupSectionLabelEn)
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primaryAccent
                    )
                }
                Surface(
                    shape = RoundedCornerShape(AppTheme.radii.pill),
                    color = colors.primaryAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.30f))
                ) {
                    Text(
                        text = "${schoolClasses.size} ${suiteUiStr(isHindi, terms.unitPluralHi, terms.unitPluralEn)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = when (currentEnv) {
                        InstitutionEnvironment.COACHING -> suiteUiStr(isHindi, "बैच, टेस्ट सीरीज़, फ़ैकल्टी स्लॉट और छात्र ग्रुपिंग एक जगह देखें।", "Organised by coaching tracks, morning/evening batches, and test-series performance.")
                        InstitutionEnvironment.ACADEMY -> suiteUiStr(isHindi, "प्रोग्राम, सेमेस्टर डिवीज़न, प्रैक्टिकल लैब और शैक्षणिक मूल्यांकन सक्रिय हैं।", "Academic wings, semesters, practical assessments, and modular schedules active.")
                        InstitutionEnvironment.SCHOOL -> suiteUiStr(isHindi, "K-12 कक्षाएँ, सेक्शन, हाउस/क्लब और वार्षिक रिपोर्ट कार्ड वर्कफ़्लो सक्रिय है।", "K-12 workspace active with class groups, sections, houses/clubs, and report cards.")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                if (summaries.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        summaries.take(4).forEach { summary ->
                            GlassSurface(
                                shape = RoundedCornerShape(AppTheme.radii.md),
                                intensity = GlassIntensity.Subtle
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(
                                        text = localizeDefaultGroupName(summary.groupName, isHindi),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = suiteUiFmt(
                                            isHindi,
                                            "{0} {1} · {2} छात्र",
                                            "{0} {1} · {2} enrolled",
                                            summary.unitNames.size,
                                            suiteUiStr(isHindi, terms.unitPluralHi, terms.unitPluralEn.lowercase()),
                                            summary.studentCount
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(
                        label = suiteUiStr(isHindi, terms.unitPluralHi, terms.unitPluralEn),
                        selected = false,
                        leadingIcon = Icons.Default.Groups,
                        onClick = onOpenStudents
                    )
                    GlassChip(
                        label = suiteUiStr(isHindi, terms.assessmentLabelHi, terms.assessmentLabelEn),
                        selected = false,
                        leadingIcon = Icons.Default.Quiz,
                        onClick = onOpenMarksOrTests
                    )
                    GlassChip(
                        label = suiteUiStr(isHindi, "फ़ीस व रसीद", "Fee Plans"),
                        selected = false,
                        leadingIcon = Icons.Default.Payments,
                        onClick = onOpenFees
                    )
                    GlassChip(
                        label = suiteUiFmt(
                            isHindi,
                            "{0} सेटअप",
                            "{0} Setup",
                            suiteUiStr(isHindi, terms.campusSingularHi, terms.campusSingularEn)
                        ),
                        selected = false,
                        leadingIcon = when (currentEnv) {
                            InstitutionEnvironment.COACHING -> Icons.Default.MenuBook
                            InstitutionEnvironment.ACADEMY -> Icons.Default.AutoAwesome
                            InstitutionEnvironment.SCHOOL -> Icons.Default.AccountBalance
                        },
                        onClick = onOpenStructureSetup
                    )
                }
            }
        }
    }
}
