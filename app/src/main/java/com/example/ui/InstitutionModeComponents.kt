package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.InstitutionEnvironment
import com.example.domain.InstitutionEnvironmentResolver
import kotlinx.coroutines.launch
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme

@Composable
internal fun rememberActiveInstitutionEnvironment(
    uiState: SchoolUiState,
    refreshNonce: Int = 0
): InstitutionEnvironment {
    val context = LocalContext.current
    val depthPrefs = remember(context) { AcademicDepthPrefsStore(context) }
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
        val localOverride = depthPrefs.getInstitutionEnvironmentOverride(
            orgId = uiState.activeOrgId,
            schoolDocId = uiState.activeSchoolDocId
        ) ?: OfflinePrefsStore(context).loadOrgEnvironmentPref(uiState.activeOrgId)
        val cloudOverride = InstitutionEnvironment.fromWire(cloudSchool?.institutionEnvironment)
        InstitutionEnvironmentResolver.resolve(localOverride ?: cloudOverride, templateKeys)
    }
}

/**
 * Shared Environment Switcher & Grouping Hub for School (K-12) vs Coaching / Academy mode.
 * Stores explicit overrides locally via [AcademicDepthPrefsStore] and infers coaching templates
 * automatically from classGroup `templateKey` prefixes ("coaching_*") without requiring extra
 * Firestore document fields.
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
    val context = LocalContext.current
    val colors = AppTheme.colors
    val depthPrefs = remember(context) { AcademicDepthPrefsStore(context) }
    val liveSyncRepo = remember { SuiteLiveSyncRepository() }
    val coroutineScope = rememberCoroutineScope()
    var refreshNonce by remember { mutableIntStateOf(0) }
    val currentEnv = rememberActiveInstitutionEnvironment(uiState, refreshNonce)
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
                        text = if (isHindi) {
                            "${currentEnv.labelHi} और ${terms.groupSectionLabelHi}"
                        } else {
                            "${currentEnv.labelEn} · ${terms.groupSectionLabelEn}"
                        },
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
                        text = "${schoolClasses.size} ${if (isHindi) terms.unitPluralHi else terms.unitPluralEn}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InstitutionEnvironment.entries.forEach { mode ->
                    val selected = currentEnv == mode
                    GlassChip(
                        label = if (isHindi) mode.labelHi else mode.labelEn,
                        selected = selected,
                        leadingIcon = if (selected) Icons.Default.Check else null,
                        onClick = {
                            depthPrefs.setInstitutionEnvironmentOverride(
                                orgId = uiState.activeOrgId,
                                schoolDocId = uiState.activeSchoolDocId,
                                environment = mode
                            )
                            refreshNonce++
                            coroutineScope.launch {
                                liveSyncRepo.syncSchoolInstitutionEnvironment(
                                    orgId = uiState.activeOrgId,
                                    schoolDocId = uiState.activeSchoolDocId,
                                    environmentWire = mode.wireValue
                                )
                            }
                        },
                        modifier = Modifier.testTag("institution_mode_chip_${mode.wireValue}")
                    )
                }
            }

            AnimatedContent(
                targetState = currentEnv,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "institution_mode_grouping"
            ) { env ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when (env) {
                            InstitutionEnvironment.COACHING -> if (isHindi) {
                                "बैच, टेस्ट सीरीज़, फ़ैकल्टी स्लॉट और छात्र ग्रुपिंग एक जगह देखें।"
                            } else {
                                "Organised by coaching tracks, morning/evening batches, and test-series performance."
                            }
                            InstitutionEnvironment.ACADEMY -> if (isHindi) {
                                "प्रोग्राम, सेमेस्टर डिवीज़न, प्रैक्टिकल लैब और शैक्षणिक मूल्यांकन सक्रिय हैं।"
                            } else {
                                "Academic wings, semesters, practical assessments, and modular schedules active."
                            }
                            InstitutionEnvironment.SCHOOL -> if (isHindi) {
                                "K-12 कक्षाएँ, सेक्शन, हाउस/क्लब और वार्षिक रिपोर्ट कार्ड वर्कफ़्लो सक्रिय है।"
                            } else {
                                "K-12 workspace active with class groups, sections, houses/clubs, and report cards."
                            }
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
                                Surface(
                                    shape = RoundedCornerShape(AppTheme.radii.md),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text(
                                            text = summary.groupName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isHindi) {
                                                "${summary.unitNames.size} ${terms.unitPluralHi} · ${summary.studentCount} छात्र"
                                            } else {
                                                "${summary.unitNames.size} ${terms.unitPluralEn.lowercase()} · ${summary.studentCount} enrolled"
                                            },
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
                            label = if (isHindi) terms.unitPluralHi else terms.unitPluralEn,
                            selected = false,
                            leadingIcon = Icons.Default.Groups,
                            onClick = onOpenStudents
                        )
                        GlassChip(
                            label = if (isHindi) terms.assessmentLabelHi else terms.assessmentLabelEn,
                            selected = false,
                            leadingIcon = Icons.Default.Quiz,
                            onClick = onOpenMarksOrTests
                        )
                        GlassChip(
                            label = if (isHindi) "फ़ीस व रसीद" else "Fee Plans",
                            selected = false,
                            leadingIcon = Icons.Default.Payments,
                            onClick = onOpenFees
                        )
                        GlassChip(
                            label = if (isHindi) "${terms.campusSingularHi} सेटअप" else "${terms.campusSingularEn} Setup",
                            selected = false,
                            leadingIcon = when (env) {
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
}
