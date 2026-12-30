package com.example.ui
import com.example.domain.i18n.suiteUiStr

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.RegionalLanguageRegistry
import com.example.domain.RegionalStringKey
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.LocalMotionConfig

/**
 * Vision Extension: Indian Regional Language Chip Selector (English is strict default).
 * Shown cleanly in Settings when `regional_languages_enabled` Remote Config flag is enabled.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegionalLanguagePickerSection(
    selectedCode: String,
    isHindiFallback: Boolean,
    onSelectLanguage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCode = RegionalLanguageRegistry.normalizeCode(selectedCode)
    val effectiveCode = if (activeCode == RegionalLanguageRegistry.DEFAULT_CODE && isHindiFallback) "hi" else activeCode

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Translate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = RegionalLanguageRegistry.resolve(RegionalStringKey.DISPLAY_LANGUAGE_TITLE, effectiveCode),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = RegionalLanguageRegistry.resolve(RegionalStringKey.DISPLAY_LANGUAGE_SUBTITLE, effectiveCode),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("settings_regional_language_grid")
        ) {
            RegionalLanguageRegistry.featuredLanguages.forEach { lang ->
                val selected = effectiveCode == lang.code
                GlassChip(
                    label = if (lang.code == "en") "English (Default)" else "${lang.nativeLabel} (${lang.englishName})",
                    selected = selected,
                    leadingIcon = if (selected) Icons.Default.Check else null,
                    onClick = { onSelectLanguage(lang.code) },
                    modifier = Modifier.testTag("settings_lang_chip_${lang.code}")
                )
            }
        }
    }
}

/**
 * Vision Extension: Settings card + modal offering an Apple-spring animated beginner walkthrough.
 */
@Composable
fun BeginnerGuideQuickEntryCard(
    languageCode: String,
    isHindi: Boolean,
    onOpenGuide: () -> Unit
) {
    val effectiveCode = RegionalLanguageRegistry.normalizeCode(
        if (languageCode == RegionalLanguageRegistry.DEFAULT_CODE && isHindi) "hi" else languageCode
    )
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_beginner_guide_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = RegionalLanguageRegistry.resolve(RegionalStringKey.BEGINNER_GUIDE_TITLE, effectiveCode),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = RegionalLanguageRegistry.resolve(RegionalStringKey.BEGINNER_GUIDE_SUBTITLE, effectiveCode),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GlassButton(
                text = RegionalLanguageRegistry.resolve(RegionalStringKey.BEGINNER_GUIDE_OPEN_BTN, effectiveCode),
                onClick = onOpenGuide,
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_open_beginner_guide_button")
            )
        }
    }
}

private data class GuideStepPair(
    val titleKey: RegionalStringKey,
    val descKey: RegionalStringKey
)

private val BEGINNER_GUIDE_STEPS = listOf(
    GuideStepPair(RegionalStringKey.STEP_1_SCHOOL_TITLE, RegionalStringKey.STEP_1_SCHOOL_DESC),
    GuideStepPair(RegionalStringKey.STEP_2_CLASSES_TITLE, RegionalStringKey.STEP_2_CLASSES_DESC),
    GuideStepPair(RegionalStringKey.STEP_3_FEES_TITLE, RegionalStringKey.STEP_3_FEES_DESC),
    GuideStepPair(RegionalStringKey.STEP_4_MARKS_TITLE, RegionalStringKey.STEP_4_MARKS_DESC),
    GuideStepPair(RegionalStringKey.STEP_5_DIARY_TITLE, RegionalStringKey.STEP_5_DIARY_DESC)
)

@Composable
fun BeginnerQuickGuideDialog(
    languageCode: String,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val motion = LocalMotionConfig.current
    val effectiveCode = RegionalLanguageRegistry.normalizeCode(
        if (languageCode == RegionalLanguageRegistry.DEFAULT_CODE && isHindi) "hi" else languageCode
    )
    var expandedIdx by remember { mutableIntStateOf(0) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = RegionalLanguageRegistry.resolve(RegionalStringKey.BEGINNER_GUIDE_TITLE, effectiveCode),
        subtitle = RegionalLanguageRegistry.resolve(RegionalStringKey.BEGINNER_GUIDE_SUBTITLE, effectiveCode),
        icon = Icons.Default.HelpOutline,
        confirmLabel = suiteUiStr(isHindi, "ठीक है", "Got It"),
        confirmTestTag = "beginner_guide_close_button",
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BEGINNER_GUIDE_STEPS.forEachIndexed { idx, step ->
                val isExpanded = expandedIdx == idx
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { expandedIdx = if (isExpanded) -1 else idx }
                        .animateContentSize(
                            animationSpec = if (motion.reduceMotion) {
                                snap()
                            } else {
                                spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            }
                        )
                        .testTag("beginner_guide_step_$idx"),
                    intensity = GlassIntensity.Subtle
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusChip(
                                    label = "${idx + 1}",
                                    tone = if (isExpanded) StatusTone.INFO else StatusTone.NEUTRAL,
                                    isHindi = isHindi
                                )
                                Text(
                                    text = RegionalLanguageRegistry.resolve(step.titleKey, effectiveCode),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null
                            )
                        }
                        if (isExpanded) {
                            Text(
                                text = RegionalLanguageRegistry.resolve(step.descKey, effectiveCode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
