package com.example.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMotionConfig
import kotlinx.coroutines.delay
import com.example.domain.i18n.suiteUiStr

/**
 * Calm empty-state card with an icon, one clear sentence, and an optional next-step button.
 */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector = Icons.Default.Inbox,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    isHindi: Boolean = false
) {
    InfoCard(modifier = modifier.testTag("design_empty_state")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DesignTokens.Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        isHindi = isHindi
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = message,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodyMedium,
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                Spacer(Modifier.height(DesignTokens.Spacing.xs))
                PrimaryButton(
                    text = actionLabel,
                    onClick = onActionClick,
                    isHindi = isHindi,
                    modifier = Modifier.testTag("design_empty_state_action")
                )
            }
        }
    }
}

/**
 * Calm error state with plain-language message, Retry action, and collapsible technical
 * details under "More info" so technical codes stay out of the main message.
 */
@Composable
fun ErrorState(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    title: String? = null,
    technicalCode: String? = null,
    isHindi: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    val errorColors = semanticColorsFor(StatusTone.ERROR)

    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.card),
        color = errorColors.container,
        border = BorderStroke(1.dp, errorColors.border),
        modifier = modifier
            .fillMaxWidth()
            .testTag("design_error_state")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignTokens.Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = errorColors.content,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = title ?: suiteUiStr(isHindi, "कुछ गड़बड़ हो गई", "Something went wrong"),
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        isHindi = isHindi
                    ),
                    color = errorColors.content
                )
            }
            Text(
                text = message,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodyMedium,
                    isHindi = isHindi
                ),
                color = errorColors.content
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onRetry != null) {
                    PrimaryButton(
                        text = suiteUiStr(isHindi, "पुनः प्रयास करें", "Retry"),
                        onClick = onRetry,
                        leadingIcon = Icons.Default.Refresh,
                        isHindi = isHindi,
                        modifier = Modifier.testTag("design_error_retry_button")
                    )
                }
                if (!technicalCode.isNullOrBlank()) {
                    TextActionButton(
                        text = suiteUiStr(isHindi, "अधिक जानकारी", "More info"),
                        onClick = { expanded = !expanded },
                        leadingIcon = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        isHindi = isHindi,
                        modifier = Modifier.testTag("design_error_more_info_button")
                    )
                }
            }
            AnimatedVisibility(visible = expanded && !technicalCode.isNullOrBlank()) {
                Text(
                    text = technicalCode.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = errorColors.content.copy(alpha = 0.9f),
                    modifier = Modifier
                        .padding(top = DesignTokens.Spacing.xs)
                        .testTag("design_error_technical_code")
                )
            }
        }
    }
}

/**
 * Shimmer loading block (1200 ms cycle). Automatically falls back to a calm static
 * placeholder when reduced motion is active or on low-RAM devices.
 */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    height: Dp = 18.dp,
    cornerRadius: Dp = 8.dp
) {
    val motion = LocalMotionConfig.current
    val isLowRam = LocalIsLowRamDevice.current || motion.isLowRamDevice
    val animate = MotionPolicy.shouldAnimateShimmer(
        reduceMotion = motion.reduceMotion,
        isLowRamDevice = isLowRam
    )
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    val highlightColor = MaterialTheme.colorScheme.surface

    if (!animate) {
        Box(
            modifier = modifier
                .height(height)
                .clip(RoundedCornerShape(cornerRadius))
                .background(baseColor)
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = DesignTokens.Motion.SHIMMER_MS / 2,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_pulse"
    )
    val animatedColor = lerp(baseColor, highlightColor, pulse * 0.55f)
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(animatedColor)
    )
}

/**
 * Multi-card loading skeleton list for screens awaiting initial data.
 */
@Composable
fun SkeletonList(
    count: Int = 4,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("design_skeleton_list"),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        repeat(count.coerceIn(1, 10)) {
            InfoCard {
                SkeletonBlock(modifier = Modifier.fillMaxWidth(0.55f), height = 16.dp)
                SkeletonBlock(modifier = Modifier.fillMaxWidth(0.88f), height = 12.dp)
                SkeletonBlock(modifier = Modifier.fillMaxWidth(0.42f), height = 12.dp)
            }
        }
    }
}

/**
 * Persistent calm offline banner shown whenever the device loses network connectivity,
 * reassuring the user that last saved data remains visible.
 */
@Composable
fun OfflineBanner(
    isOffline: Boolean,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = isOffline) {
        val warning = semanticColorsFor(StatusTone.WARNING)
        val text = suiteUiStr(isHindi, "आप ऑफ़लाइन हैं — अंतिम सहेजा गया डेटा दिख रहा है।", "You are offline — last saved data is visible.")
        Surface(
            shape = RoundedCornerShape(DesignTokens.Radius.button),
            color = warning.container,
            border = BorderStroke(1.dp, warning.border),
            modifier = modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("design_offline_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = suiteUiStr(isHindi, "ऑफ़लाइन", "Offline"),
                    tint = warning.content,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = text,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        isHindi = isHindi
                    ),
                    color = warning.content
                )
            }
        }
    }
}

/**
 * Material 3 pull-to-refresh wrapper that shows a calm "Updated just now" / "अभी अपडेट हुआ"
 * caption briefly after each refresh completes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    var wasRefreshing by remember { mutableStateOf(false) }
    var showUpdatedCaption by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing) {
        if (wasRefreshing && !isRefreshing) {
            showUpdatedCaption = true
            delay(2500L)
            showUpdatedCaption = false
        }
        wasRefreshing = isRefreshing
    }

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(visible = showUpdatedCaption) {
            Text(
                text = suiteUiStr(isHindi, "अभी अपडेट हुआ", "Updated just now"),
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.labelSmall,
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = DesignTokens.Spacing.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("pull_to_refresh_updated_caption")
            )
        }
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = state,
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}
