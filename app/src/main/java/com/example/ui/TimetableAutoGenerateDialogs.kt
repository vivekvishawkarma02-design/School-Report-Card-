package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AutoGenerateConfig
import com.example.domain.AutoGenerateProgress
import com.example.domain.AutoGenerateResult
import com.example.domain.AutoGenerateScopeMode
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoGenerateConfigDialog(
    schoolDocId: String,
    schoolName: String,
    selectedClassName: String,
    selectedSection: String,
    session: String,
    lockedCellsCount: Int,
    onStart: (AutoGenerateConfig) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    var scopeMode by remember { mutableStateOf(AutoGenerateScopeMode.WHOLE_SCHOOL) }
    var keepUnlocked by remember { mutableStateOf(false) }
    var timeLimitSeconds by remember { mutableIntStateOf(20) }
    var seedText by remember { mutableStateOf(Random.nextLong(100_000L, 999_999L).toString()) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "समय-सारणी स्वतः बनाएँ", "Auto-Generate Timetable"),
        subtitle = p10Fmt(isHindi, "{0} • सत्र {1}", "{0} • Session {1}", schoolName, session),
        icon = Icons.Default.AutoAwesome,
        confirmLabel = p10Label(isHindi, "बनाएँ", "Generate"),
        onConfirm = {
            val parsedSeed = seedText.toLongOrNull() ?: System.currentTimeMillis()
            onStart(
                AutoGenerateConfig(
                    scopeMode = scopeMode,
                    schoolId = schoolDocId,
                    className = selectedClassName,
                    section = selectedSection,
                    session = session,
                    keepExistingUnlockedCells = keepUnlocked,
                    timeLimitSeconds = timeLimitSeconds,
                    seed = parsedSeed
                )
            )
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmTestTag = "autogen_start_button",
        dismissTestTag = "autogen_cancel_config_button"
    ) {
        Text(
            text = p10Label(isHindi, "दायरा चुनें", "Generate scope"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(
                label = p10Label(isHindi, "पूरा स्कूल (सभी कक्षाएँ)", "Whole school (all classes)"),
                selected = scopeMode == AutoGenerateScopeMode.WHOLE_SCHOOL,
                onClick = { scopeMode = AutoGenerateScopeMode.WHOLE_SCHOOL },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("autogen_scope_school")
            )
            if (selectedClassName.isNotBlank()) {
                GlassChip(
                    label = p10Fmt(isHindi, "केवल कक्षा {0}-{1}", "Only Class {0}-{1}", selectedClassName, selectedSection),
                    selected = scopeMode == AutoGenerateScopeMode.SINGLE_CLASS_SECTION,
                    onClick = { scopeMode = AutoGenerateScopeMode.SINGLE_CLASS_SECTION },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("autogen_scope_class")
                )
            }
        }

        GlassSurface(
            shape = RoundedCornerShape(radii.md),
            intensity = GlassIntensity.Subtle,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { keepUnlocked = !keepUnlocked }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = keepUnlocked,
                    onCheckedChange = { keepUnlocked = it },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("autogen_keep_unlocked_checkbox")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(isHindi, "पहले से भरे अनलॉक सेल सुरक्षित रखें", "Keep already-filled unlocked cells"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = p10Fmt(isHindi, "लॉक किए गए सेल (स्कूल में {0}) हमेशा अपरिवर्तित रहते हैं।", "Locked cells ({0} in school) are ALWAYS kept untouched.", lockedCellsCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Text(
            text = p10Label(isHindi, "खोज समय सीमा", "Search time limit"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(10, 20, 30, 60).forEach { sec ->
                GlassChip(
                    label = "${sec}s",
                    selected = timeLimitSeconds == sec,
                    onClick = { timeLimitSeconds = sec },
                    modifier = Modifier.testTag("autogen_time_$sec")
                )
            }
        }

        GlassTextField(
            value = seedText,
            onValueChange = { raw -> seedText = raw.filter { it.isDigit() || it == '-' }.take(14) },
            label = p10Label(isHindi, "निर्धारित सीड", "Deterministic seed"),
            supportingText = p10Label(isHindi, "समान सीड से समान समय-सारणी बनती है", "Same seed gives the same schedule"),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            trailingIcon = {
                IconButton(
                    onClick = { seedText = Random.nextLong(100_000L, 999_999L).toString() },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("autogen_random_seed_btn")
                ) {
                    Icon(Icons.Default.Casino, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "नया रैंडम सीड बनाएँ", "Generate new random seed"))
                }
            },
            modifier = Modifier.testTag("autogen_seed_input")
        )

        Text(
            text = p10Label(
                isHindi,
                "कठोर नियम (अंतर-स्कूल समय, शिक्षक सीमा, अवकाश दिन, निष्क्रिय शिक्षक) कभी नहीं तोड़े जाते। लागू करने के बाद आप 1 टैप में पूर्ववत कर सकते हैं।",
                "Hard rules (cross-school real clock times, teacher limits, off-days, inactive teachers) are never broken. You can Undo in 1 tap after applying."
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
fun AutoGenerateProgressDialog(
    progress: AutoGenerateProgress,
    onCancel: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = { /* User must tap Cancel */ },
        title = p10Label(isHindi, "समय-सारणी बन रही है…", "Generating Timetable…"),
        icon = Icons.Default.AutoAwesome,
        confirmLabel = p10Label(isHindi, "खोज रद्द करें", "Cancel Search"),
        onConfirm = onCancel,
        dismissLabel = null,
        onDismiss = null,
        isDestructiveConfirm = false,
        confirmTestTag = "autogen_stop_button"
    ) {
        if (progress.totalDemandCount > 0) {
            val fraction = (progress.placedCount.toFloat() / progress.totalDemandCount.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = progress.statusText.ifBlank { p10Label(isHindi, "मान्य स्लॉट संयोजन खोजे जा रहे हैं…", "Searching valid slot assignments…") },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
        Text(
            text = p10Fmt(isHindi, "प्रयास #{0} • {1} व्यतीत", "Pass #{0} • {1} elapsed", progress.restartAttempt, (progress.elapsedMs / 1000.0).let { "%.1fs".format(it) }),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

@Composable
fun AutoGenerateResultDialog(
    result: AutoGenerateResult,
    onApply: () -> Unit,
    onRegenerateNewSeed: (AutoGenerateConfig) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val unplacedTotal = result.unplacedItems.sumOf { it.missingPeriods }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (unplacedTotal == 0) p10Label(isHindi, "समय-सारणी तैयार", "Timetable Generated") else p10Fmt(isHindi, "आंशिक परिणाम ({0} शेष)", "Partial Result ({0} Unplaced)", unplacedTotal),
        icon = if (unplacedTotal == 0) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
        confirmLabel = p10Label(isHindi, "समय-सारणी में लागू करें", "Apply to Timetable"),
        onConfirm = onApply,
        dismissLabel = p10Label(isHindi, "हटाएँ", "Discard"),
        onDismiss = onDismiss,
        confirmTestTag = "autogen_apply_button",
        dismissTestTag = "autogen_discard_button"
    ) {
        GlassSurface(
            shape = RoundedCornerShape(radii.md),
            intensity = GlassIntensity.Regular,
            tintOverride = if (unplacedTotal == 0) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
            borderOverride = BorderStroke(
                1.dp,
                if (unplacedTotal == 0) colors.positiveAmount.copy(alpha = 0.4f) else colors.warningMoneyDue.copy(alpha = 0.45f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = p10Fmt(isHindi, "{1} में से {0} पीरियड रखे गए", "Placed {0} of {1} periods", result.totalPlacedPeriods, result.totalRequestedPeriods),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = p10Fmt(isHindi, "नए/अपडेटेड सेल: {0} • सुरक्षित रखे गए: {1}", "New/updated cells: {0} • Kept locked/filled: {1}", result.newlyPlacedPeriods, result.untouchedLockedOrKeptCells.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
                Text(
                    text = p10Fmt(isHindi, "सीड: {0} • {1} प्रयास ({2} ms) • सॉफ्ट स्कोर: {3}", "Seed: {0} • {1} pass(es) in {2} ms • Soft penalty: {3}", result.config.seed, result.restartsCompleted, result.elapsedMs, result.softPenaltyScore),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        if (result.unplacedItems.isNotEmpty()) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
            Text(
                text = p10Fmt(isHindi, "अनिर्धारित पीरियड रिपोर्ट ({0})", "Unplaced Periods Report ({0} item(s))", result.unplacedItems.size),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.negativeAmount
            )
            result.unplacedItems.forEach { item ->
                GlassCard(
                    intensity = GlassIntensity.Subtle,
                    borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = p10Fmt(isHindi, "{0}-{1} • {2} (शेष {3}/{4})", "{0}-{1} • {2} (Missing {3}/{4})", item.className, item.section, item.subjectName, item.missingPeriods, item.requestedPeriods),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = p10Fmt(isHindi, "शिक्षक: {0}", "Teacher: {0}", item.teacherName),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = item.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount
                    )
                }
            }
        }

        GlassButton(
            text = p10Label(isHindi, "फिर से बनाएँ (नया सीड)", "Regenerate (New Seed)"),
            onClick = {
                val freshSeed = Random.nextLong(100_000L, 9_999_999L)
                onRegenerateNewSeed(result.config.copy(seed = freshSeed))
            },
            variant = GlassButtonVariant.Secondary,
            leadingIcon = Icons.Default.Refresh,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("autogen_regenerate_button")
        )
    }
}
