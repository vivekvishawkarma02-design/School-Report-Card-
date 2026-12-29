package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.RepairApplyRowResult
import com.example.domain.RepairPlan
import com.example.domain.RepairUndoEntry
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt

/**
 * TASK D6-2 (Part 2) — Owner-only Settings card: "promotion के बाद parent-link मरम्मत".
 *
 * Visibility invariant:
 *   Rendered ONLY when `uiState.isOwner && PromotionContinuityFlags.isCarryParentLinksActive()`.
 * Privacy invariant:
 *   Student names appear strictly on screen inside the Owner's device UI and are NEVER logged.
 */
@Composable
fun PromotionParentRepairCard(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    hi: Boolean,
    modifier: Modifier = Modifier
) {
    if (!uiState.isOwner || !PromotionContinuityFlags.isCarryParentLinksActive() || viewModel == null) {
        return
    }

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    var isBusy by remember { mutableStateOf(false) }
    var currentPlan by remember { mutableStateOf<RepairPlan?>(null) }
    var lastResults by remember { mutableStateOf<List<RepairApplyRowResult>>(emptyList()) }
    var lastUndoEntries by remember { mutableStateOf<List<RepairUndoEntry>>(emptyList()) }
    var confirmApplyOpen by remember { mutableStateOf(false) }
    var confirmUndoOpen by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    GlassCard(
        intensity = GlassIntensity.Regular,
        modifier = modifier
            .fillMaxWidth()
            .testTag("d62_parent_repair_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Text(
                    text = p10Label(
                        hi,
                        "प्रमोशन के बाद अभिभावक-लिंक मरम्मत — स्वामी",
                        "Post-Promotion Parent-Link Repair (Owner)"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = p10Label(
                    hi,
                    "केवल पुष्ट promotionRecords प्रमाण से जोड़े मिलाए जाते हैं (नाम/रोल से कोई अनुमान नहीं)। एक बार में अधिकतम 200 जोड़े।",
                    "Matches strictly from verified promotionRecords evidence (zero guessing by name or roll). Max 200 pairs per run."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (!statusError.isNullOrBlank()) {
                Text(
                    text = statusError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount
                )
            }

            val plan = currentPlan
            if (plan != null) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = suiteUiFmt(hi, "प्रमाणित जोड़े: {0} • तैयार: {1} • पहले से ठीक: {2}", "Evidence pairs: {0} • Ready: {1} • Already repaired: {2}", plan.totalEvidencePairs, plan.readyToRepairItems.size, plan.alreadyRepairedCount),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = suiteUiFmt(hi, "अटके अभिभावक लिंक: {0} • संदिग्ध (मैन्युअल समीक्षा): {1} • बिना प्रमाण: {2}", "Stuck parent links: {0} • Ambiguous (manual review): {1} • No evidence: {2}", plan.stuckParentsCount, plan.ambiguousCount, plan.noEvidenceCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    if (plan.truncatedGuardianPairsCount > 0) {
                        Text(
                            text = suiteUiFmt(hi, "{0} जोड़ों में 4 से अधिक अभिभावक हैं — केवल पहले 4 आगे बढ़ेंगे।", "{0} pair(s) have >4 guardians — only first 4 distinct UIDs will be carried.", plan.truncatedGuardianPairsCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.negativeAmount
                        )
                    }
                    if (plan.capExceededCount > 0) {
                        Text(
                            text = suiteUiFmt(hi, "{0} जोड़े 200 की सीमा से अधिक हैं; उन्हें अगली बार चलाएँ।", "{0} pair(s) exceed the 200-pair cap; re-run after applying this batch.", plan.capExceededCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            if (lastResults.isNotEmpty()) {
                val okCount = lastResults.count { it.success }
                val failCount = lastResults.size - okCount
                Text(
                    text = suiteUiFmt(hi, "अंतिम परिणाम: {0} सफल, {1} विफल", "Last run results: {0} succeeded, {1} failed", okCount, failCount),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (failCount > 0) colors.negativeAmount else colors.textPrimary
                )
                lastResults.take(25).forEach { row ->
                    val statusText = if (row.success) {
                        p10Label(hi, "सफल", "OK")
                    } else {
                        suiteUiFmt(hi, "विफल ({0})", "Failed ({0})", row.errorCode)
                    }
                    Text(
                        text = "• ${row.screenDisplayName.ifBlank { row.newChildKey }} — $statusText",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (row.success) colors.textSecondary else colors.negativeAmount
                    )
                }
                if (lastResults.size > 25) {
                    Text(
                        text = suiteUiFmt(hi, "… और {0} अन्य परिणाम", "… and {0} more result(s)", lastResults.size - 25),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            AdaptiveActionRow(
                actions = buildList {
                    add(
                        AdaptiveActionItem(
                            id = "d62_repair_dry_run",
                            label = p10Label(hi, "ड्राई-रन जाँचें", "Run Dry-Run"),
                            icon = Icons.Default.Build,
                            variant = GlassButtonVariant.Secondary,
                            enabled = !isBusy,
                            testTag = "d62_repair_dry_run_btn",
                            onClick = {
                                isBusy = true
                                statusError = null
                                viewModel.runParentRepairDryRun { res ->
                                    isBusy = false
                                    res.onSuccess { currentPlan = it }
                                        .onFailure { statusError = it.message }
                                }
                            }
                        )
                    )
                    if (plan != null && plan.readyToRepairItems.isNotEmpty()) {
                        add(
                            AdaptiveActionItem(
                                id = "d62_repair_apply",
                                label = suiteUiFmt(hi, "मरम्मत लागू करें ({0})", "Apply Repair ({0})", plan.readyToRepairItems.size),
                                variant = GlassButtonVariant.Primary,
                                enabled = !isBusy,
                                testTag = "d62_repair_apply_btn",
                                onClick = { confirmApplyOpen = true }
                            )
                        )
                    }
                    if (lastUndoEntries.isNotEmpty()) {
                        add(
                            AdaptiveActionItem(
                                id = "d62_repair_undo",
                                label = suiteUiFmt(hi, "अंतिम रन वापस लें ({0})", "Undo Last Run ({0})", lastUndoEntries.size),
                                variant = GlassButtonVariant.Secondary,
                                enabled = !isBusy,
                                testTag = "d62_repair_undo_btn",
                                onClick = { confirmUndoOpen = true }
                            )
                        )
                    }
                }
            )
        }
    }

    val planToApply = currentPlan
    if (confirmApplyOpen && planToApply != null) {
        GlassDialog(
            onDismissRequest = { confirmApplyOpen = false },
            title = p10Label(hi, "मरम्मत की पुष्टि करें", "Confirm Parent-Link Repair"),
            subtitle = suiteUiFmt(hi, "{0} जोड़ों में नया कार्ड लिखकर पुराना कार्ड सुरक्षित रूप से अलग किया जाएगा।", "{0} pair(s) will be carried forward and detached atomically.", planToApply.readyToRepairItems.size),
            confirmLabel = p10Label(hi, "लागू करें", "Apply"),
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            confirmTestTag = "d62_repair_confirm_apply",
            onConfirm = {
                confirmApplyOpen = false
                isBusy = true
                statusError = null
                viewModel.applyParentRepairPlan(planToApply) { res ->
                    isBusy = false
                    res.onSuccess { exec ->
                        lastResults = exec.rowResults
                        lastUndoEntries = exec.undoEntries
                        currentPlan = null
                    }.onFailure {
                        statusError = it.message
                    }
                }
            }
        )
    }

    if (confirmUndoOpen && lastUndoEntries.isNotEmpty()) {
        GlassDialog(
            onDismissRequest = { confirmUndoOpen = false },
            title = p10Label(hi, "अंतिम मरम्मत वापस लें?", "Undo Last Repair Run?"),
            subtitle = suiteUiFmt(hi, "{0} जोड़ों को पिछली स्थिति में बहाल किया जाएगा।", "{0} pair(s) will be restored to their previous guardian links.", lastUndoEntries.size),
            confirmLabel = p10Label(hi, "वापस लें", "Undo"),
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            isDestructiveConfirm = true,
            confirmTestTag = "d62_repair_confirm_undo",
            onConfirm = {
                confirmUndoOpen = false
                val snapshot = lastUndoEntries
                isBusy = true
                statusError = null
                viewModel.undoLastParentRepairRun(snapshot) { res ->
                    isBusy = false
                    res.onSuccess {
                        lastUndoEntries = emptyList()
                    }.onFailure {
                        statusError = it.message
                    }
                }
            }
        )
    }
}
