package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.RewardedLadderEngine
import com.example.ui.design.DesignTokens
import com.example.ui.design.DialogActionRowTransparentKey
import com.example.ui.design.DialogSingleSurfaceKey
import com.example.ui.design.ModalDialogBackdropLayout
import com.example.ui.design.PrimaryButton
import com.example.ui.theme.AppTheme

/**
 * Single-entry post-ad opt-in dialog ("Watch a video to go ad-free").
 *
 * Rendered as a calm single-surface M3 dialog (28 dp corners, 24 dp padding, 24 dp horizontal
 * margins on phones, uniform 40% dim backdrop, transparent right-aligned action row). Displays
 * remaining ad-free time (when active) as a single short line inside this dialog ONLY.
 */
@Composable
fun QuickRewardOptInPanel(
    quickMinutes: Int,
    isHindi: Boolean,
    isLoading: Boolean = false,
    bottomClearance: Dp = 20.dp,
    remainingAdFreeMs: Long = 0L,
    onWatchVideo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedClearance = bottomClearance
    val colors = AppTheme.colors
    val safeMinutes = RewardedLadderEngine.clampQuickRewardMinutes(quickMinutes)
    val remainingLine = remember(remainingAdFreeMs, isHindi) {
        if (remainingAdFreeMs <= 0L) {
            ""
        } else {
            val formatted = RewardedLadderEngine.formatRemainingTime(remainingAdFreeMs, isHindi)
            p10Label(
                isHindi,
                "अभी $formatted विज्ञापन-रहित",
                "$formatted ad-free left"
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ModalDialogBackdropLayout(onDismissRequest = onDismiss) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.dialog),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxHeight)
                    .pointerInput(Unit) {}
                    .semantics {
                        this[DialogSingleSurfaceKey] = true
                    }
                    .testTag("quick_reward_opt_in_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "विज्ञापन-रहित करने के लिए वीडियो देखें",
                                "Watch a video to go ad-free"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {}
                                .testTag("quick_reward_opt_in_title")
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("quick_reward_opt_in_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = p10Label(isHindi, "बंद करें", "Close"),
                                tint = colors.textSecondary
                            )
                        }
                    }

                    Text(
                        text = p10Label(
                            isHindi,
                            "1 वीडियो = $safeMinutes मिनट विज्ञापन-रहित। पूरा वीडियो देखने पर समय तुरंत लागू हो जाएगा।",
                            "1 video = $safeMinutes min ad-free. Finish the short video to activate immediately."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )

                    if (remainingLine.isNotEmpty()) {
                        Text(
                            text = remainingLine,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("quick_reward_remaining_line")
                        )
                    }

                    // Transparent plain action row directly on the single dialog surface (Item B).
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .semantics {
                                this[DialogActionRowTransparentKey] = true
                            }
                            .testTag("quick_reward_dialog_action_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_reward_opt_in_dismiss_button")
                        ) {
                            Text(
                                text = p10Label(isHindi, "अभी नहीं", "Not now"),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        PrimaryButton(
                            text = if (isLoading) {
                                p10Label(isHindi, "लोड हो रहा है...", "Loading...")
                            } else {
                                p10Label(isHindi, "वीडियो देखें", "Watch video")
                            },
                            onClick = onWatchVideo,
                            enabled = !isLoading,
                            isHindi = isHindi,
                            modifier = Modifier.testTag("quick_reward_opt_in_watch_button")
                        )
                    }
                }
            }
        }
    }
}
