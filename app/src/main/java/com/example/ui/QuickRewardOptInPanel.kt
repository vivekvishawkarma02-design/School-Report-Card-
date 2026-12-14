package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.RewardedLadderEngine
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme

/**
 * M15 non-blocking post-interstitial opt-in panel.
 *
 * Shown at most once after a normal interstitial close on FREE plans when no ad-free window,
 * cap, offline state, or modal/PDF/IME blocker is active. Both actions are equally prominent and
 * all dismissal paths (Watch video, No thanks, X, Back, outside tap) work identically and cleanly.
 */
@Composable
fun QuickRewardOptInPanel(
    quickMinutes: Int,
    isHindi: Boolean,
    isLoading: Boolean = false,
    bottomClearance: Dp = 20.dp,
    onWatchVideo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val safeMinutes = RewardedLadderEngine.clampQuickRewardMinutes(quickMinutes)

    BackHandler(enabled = true) {
        onDismiss()
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        // Soft scrim enabling outside-tap dismissal without blocking navigation permanently.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .testTag("quick_reward_opt_in_scrim")
        )

        GlassCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = bottomClearance
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("quick_reward_opt_in_panel"),
            shape = RoundedCornerShape(AppTheme.radii.lg),
            intensity = GlassIntensity.Prominent,
            tintOverride = colors.solidSurface,
            borderOverride = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayCircleOutline,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )

                Text(
                    text = p10Label(
                        isHindi,
                        "$safeMinutes मिनट का विज्ञापन-रहित समय लें?",
                        "Want $safeMinutes min ad-free?"
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {}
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
                    "वैकल्पिक: 1 छोटा वीडियो पूरा देखें और $safeMinutes मिनट तक बिना बैनर व बिना ब्रेक-विज्ञापन काम करें। बीच में बंद करने पर समय नहीं मिलेगा।",
                    "Optional: finish 1 short video for $safeMinutes minutes without banners or break ads. Closing early grants nothing."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackButtons = maxWidth < 300.dp
                val watchLabel = if (isLoading) {
                    p10Label(isHindi, "लोड हो रहा है...", "Loading...")
                } else {
                    p10Label(isHindi, "वीडियो देखें", "Watch video")
                }
                val noThanksLabel = p10Label(isHindi, "अभी नहीं", "No thanks")

                if (stackButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassButton(
                            text = watchLabel,
                            onClick = onWatchVideo,
                            enabled = !isLoading,
                            variant = GlassButtonVariant.Primary,
                            leadingIcon = if (isLoading) null else Icons.Default.PlayCircleOutline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("quick_reward_opt_in_watch_button")
                        )
                        GlassButton(
                            text = noThanksLabel,
                            onClick = onDismiss,
                            enabled = true,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("quick_reward_opt_in_dismiss_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassButton(
                            text = noThanksLabel,
                            onClick = onDismiss,
                            enabled = true,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_reward_opt_in_dismiss_button")
                        )
                        GlassButton(
                            text = watchLabel,
                            onClick = onWatchVideo,
                            enabled = !isLoading,
                            variant = GlassButtonVariant.Primary,
                            leadingIcon = if (isLoading) null else Icons.Default.PlayCircleOutline,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_reward_opt_in_watch_button")
                        )
                    }
                }
            }
        }
    }
}
