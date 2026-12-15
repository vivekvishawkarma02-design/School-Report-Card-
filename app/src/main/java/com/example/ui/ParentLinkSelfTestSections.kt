package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.AppCheckDiagnosticState
import com.example.data.cloud.AppCheckStatus
import com.example.data.cloud.ChildSummaryChildDiagnostics
import com.example.domain.ChildParentLinkState
import com.example.domain.ParentLinkCardStateResolver
import com.example.domain.ParentLinkSelfTestStatus
import com.example.domain.ParentLinkSelfTestStepResult
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelfTestStepRowCard(
    stepResult: ParentLinkSelfTestStepResult,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val stepCode = stepResult.step.code

    val statusColor = when (stepResult.status) {
        ParentLinkSelfTestStatus.PASSED -> MaterialTheme.colorScheme.primary
        ParentLinkSelfTestStatus.FAILED -> MaterialTheme.colorScheme.error
        ParentLinkSelfTestStatus.RUNNING -> MaterialTheme.colorScheme.tertiary
        ParentLinkSelfTestStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        ParentLinkSelfTestStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val statusLabel = when (stepResult.status) {
        ParentLinkSelfTestStatus.PASSED -> p10Label(isHindi, "सफल (PASS)", "PASS")
        ParentLinkSelfTestStatus.FAILED -> p10Label(isHindi, "विफल (FAIL)", "FAIL")
        ParentLinkSelfTestStatus.RUNNING -> p10Label(isHindi, "चल रहा है…", "RUNNING")
        ParentLinkSelfTestStatus.SKIPPED -> p10Label(isHindi, "छोड़ा गया (SKIP)", "SKIPPED")
        ParentLinkSelfTestStatus.PENDING -> p10Label(isHindi, "प्रतीक्षित", "PENDING")
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_link_self_test_step_$stepCode")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = when (stepResult.status) {
                        ParentLinkSelfTestStatus.PASSED -> Icons.Default.CheckCircle
                        ParentLinkSelfTestStatus.FAILED -> Icons.Default.ErrorOutline
                        ParentLinkSelfTestStatus.SKIPPED -> Icons.Default.RemoveCircleOutline
                        ParentLinkSelfTestStatus.RUNNING -> Icons.Default.PlayArrow
                        ParentLinkSelfTestStatus.PENDING -> Icons.Default.RemoveCircleOutline
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = statusLabel,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stepResult.step.title(isHindi),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppTheme.radii.sm))
                        .background(statusColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("parent_link_self_test_step_status_$stepCode")
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }

            // Operation & masked path line
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${stepResult.firestoreOp} • ${stepResult.maskedPath}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stepResult.readsUsed > 0 || stepResult.writesUsed > 0) {
                    Text(
                        text = "(R:${stepResult.readsUsed} / W:${stepResult.writesUsed})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val detailText = stepResult.detail(isHindi)
            if (detailText.isNotBlank()) {
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (stepResult.status == ParentLinkSelfTestStatus.FAILED) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppTheme.radii.sm))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                        .padding(spacing.sm)
                        .testTag("parent_link_self_test_step_error_$stepCode"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "त्रुटि कोड (Exception Code): ${stepResult.errorCode.ifBlank { "ERROR" }}",
                            "Exception Code: ${stepResult.errorCode.ifBlank { "ERROR" }}"
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "ऑपरेशन व पथ: ${stepResult.firestoreOp} ${stepResult.maskedPath}",
                            "Operation & Path: ${stepResult.firestoreOp} ${stepResult.maskedPath}"
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (stepResult.errorMessage.isNotBlank()) {
                        Text(
                            text = stepResult.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    val hintText = stepResult.hint(isHindi)
                    if (hintText.isNotBlank()) {
                        Text(
                            text = p10Label(isHindi, "सुझाव: $hintText", "Hint: $hintText"),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParentSummaryHealthCard(
    studentName: String,
    maskedChildKey: String,
    diagnostics: ChildSummaryChildDiagnostics?,
    linkState: ChildParentLinkState?,
    estimatedSnapshotBytes: Int,
    estimatedSnapshotTruncated: Boolean,
    estimatedHasCurriculum: Boolean,
    estimatedHasLibrary: Boolean,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val lastPublishedMs = maxOf(
        diagnostics?.lastPublishedAtMs ?: 0L,
        linkState?.publishedAtMs ?: 0L,
        linkState?.updatedAtMs ?: 0L
    )
    val docBytes = when {
        (diagnostics?.lastDocumentBytes ?: 0) > 0 -> diagnostics!!.lastDocumentBytes
        (linkState?.estimatedBytes ?: 0) > 0 -> linkState!!.estimatedBytes
        else -> estimatedSnapshotBytes
    }
    val isEstimatedOnly = (diagnostics?.lastDocumentBytes ?: 0) <= 0 && (linkState?.estimatedBytes ?: 0) <= 0 && docBytes > 0
    val truncatedFlag = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.lastTruncated
        linkState != null && linkState.summaryExists -> linkState.truncated
        else -> estimatedSnapshotTruncated
    }
    val hasCurriculumBlock = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.hasCurriculumBlock
        linkState != null && linkState.summaryExists -> linkState.hasCurriculumBlock
        else -> estimatedHasCurriculum
    }
    val hasLibraryBlock = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.hasLibraryBlock
        linkState != null && linkState.summaryExists -> linkState.hasLibraryBlock
        else -> estimatedHasLibrary
    }
    val recentTriggers = diagnostics?.recentTriggers.orEmpty().take(10)

    val lastPublishedLabel = if (lastPublishedMs > 0L) {
        ParentLinkCardStateResolver.formatLastSyncedLabel(lastPublishedMs, isHindi)
    } else {
        p10Label(isHindi, "अभी प्रकाशित नहीं", "Not published yet")
    }
    val docSizeKbText = if (docBytes > 0) {
        val kb = String.format(Locale.US, "%.1f", docBytes / 1024.0)
        val suffix = if (isEstimatedOnly) p10Label(isHindi, " (अनुमानित)", " (est.)") else ""
        "$kb KB ($docBytes B)$suffix"
    } else {
        p10Label(isHindi, "0.0 KB (उपलब्ध नहीं)", "0.0 KB (not built)")
    }
    val truncatedLabel = if (truncatedFlag) {
        p10Label(isHindi, "हाँ (सीमा के कारण छोटा किया गया)", "Yes (trimmed to fit budget)")
    } else {
        p10Label(isHindi, "नहीं", "No")
    }
    val curriculumPresenceLabel = if (hasCurriculumBlock) {
        p10Label(isHindi, "मौजूद", "Present")
    } else {
        p10Label(isHindi, "नहीं (कोई योजना नहीं)", "Absent")
    }
    val libraryPresenceLabel = if (hasLibraryBlock) {
        p10Label(isHindi, "मौजूद", "Present")
    } else {
        p10Label(isHindi, "नहीं (कोई सक्रिय पुस्तक/जुर्माना नहीं)", "Absent")
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_link_summary_health_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.DataUsage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "सारांश स्वास्थ्य • $studentName ($maskedChildKey)",
                        "Summary Health • $studentName ($maskedChildKey)"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "अंतिम प्रकाशन: $lastPublishedLabel",
                        "Last published: $lastPublishedLabel"
                    ),
                    modifier = Modifier.testTag("parent_link_summary_health_published")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "दस्तावेज़ आकार: $docSizeKbText",
                        "Doc size: $docSizeKbText"
                    ),
                    highlight = true,
                    modifier = Modifier.testTag("parent_link_summary_health_size")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "छोटा किया गया (Truncated): $truncatedLabel",
                        "Truncated: $truncatedLabel"
                    ),
                    modifier = Modifier.testTag("parent_link_summary_health_truncated")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "पाठ्यक्रम ब्लॉक (Curriculum): $curriculumPresenceLabel",
                        "Curriculum block: $curriculumPresenceLabel"
                    ),
                    highlight = hasCurriculumBlock,
                    modifier = Modifier.testTag("parent_link_summary_health_curriculum")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "पुस्तकालय ब्लॉक (Library): $libraryPresenceLabel",
                        "Library block: $libraryPresenceLabel"
                    ),
                    highlight = hasLibraryBlock,
                    modifier = Modifier.testTag("parent_link_summary_health_library")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("parent_link_summary_health_triggers"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "हालिया ट्रिगर (अंतिम 10):",
                        "Recent triggers fired (last 10):"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (recentTriggers.isEmpty()) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "इस सत्र में अभी कोई री-पब्लिश ट्रिगर दर्ज नहीं हुआ है।",
                            "No republish triggers recorded in this session yet."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recentTriggers.forEachIndexed { idx, ev ->
                        val timeText = remember(ev.timestampMs) {
                            SimpleDateFormat("HH:mm:ss", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
                            }.format(Date(ev.timestampMs))
                        }
                        val outcomeLabel = formatTriggerOutcome(ev.outcome, isHindi)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppTheme.radii.sm))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("parent_link_summary_trigger_row_$idx"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${ev.trigger.label(isHindi)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$outcomeLabel • $timeText",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatTriggerOutcome(outcome: String, isHindi: Boolean): String = when (outcome.uppercase(Locale.US)) {
    "WRITTEN" -> p10Label(isHindi, "अपडेटेड", "WRITTEN")
    "UNCHANGED" -> p10Label(isHindi, "अपरिवर्तित", "UNCHANGED")
    "SYNCED" -> p10Label(isHindi, "सिंक", "SYNCED")
    "LEFT" -> p10Label(isHindi, "छोड़ा (LEFT)", "LEFT")
    "ARCHIVED" -> p10Label(isHindi, "संग्रहीत", "ARCHIVED")
    "UNLINKED" -> p10Label(isHindi, "अनलिंक", "UNLINKED")
    "RETRY_QUEUED" -> p10Label(isHindi, "पुनः प्रयास", "RETRY")
    else -> outcome
}

@Composable
internal fun DiagnosticMetaPill(
    text: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = if (highlight) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = if (highlight) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(AppTheme.radii.sm))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            color = fg
        )
    }
}

@Composable
internal fun AppCheckReadinessStatusCard(
    appCheckState: AppCheckDiagnosticState,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val (badgeLabel, badgeContainer, badgeContent) = when (appCheckState.status) {
        AppCheckStatus.ON -> Triple(
            "ON",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        AppCheckStatus.ERROR -> Triple(
            "ERROR",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        AppCheckStatus.OFF -> Triple(
            "OFF",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_link_self_test_app_check_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = p10Label(isHindi, "Firebase App Check स्थिति", "Firebase App Check status"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppTheme.radii.sm))
                        .background(badgeContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeContent,
                        modifier = Modifier.testTag("parent_link_self_test_app_check_badge")
                    )
                }
            }
            Text(
                text = p10Label(
                    isHindi,
                    "Remote Config (app_check_enabled): ${appCheckState.remoteFlagEnabled} • प्रदाता: ${appCheckState.providerLabel} (${appCheckState.buildModeLabel})",
                    "Remote Config (app_check_enabled): ${appCheckState.remoteFlagEnabled} • Provider: ${appCheckState.providerLabel} (${appCheckState.buildModeLabel})"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = appCheckState.detailMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
