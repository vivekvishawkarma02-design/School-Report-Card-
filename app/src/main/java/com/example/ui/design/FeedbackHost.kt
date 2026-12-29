package com.example.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.LocalMotionConfig
import com.example.domain.i18n.suiteUiStr

/**
 * Root-mounted overlay host rendering top banners (success/error/info) and bottom undo bar
 * above all screens, with TalkBack liveRegion announcements and settings-controlled haptics.
 */
@Composable
fun FeedbackHost(
    controller: FeedbackHostController,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    bottomBarClearance: Dp = 84.dp,
    content: @Composable () -> Unit
) {
    val message by controller.currentMessage.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val reduceMotion = LocalMotionConfig.current.reduceMotion

    LaunchedEffect(message?.id, hapticsEnabled) {
        val current = message ?: return@LaunchedEffect
        if (!hapticsEnabled) return@LaunchedEffect
        when (current.kind) {
            FeedbackKind.SUCCESS -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            FeedbackKind.ERROR -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            FeedbackKind.INFO, FeedbackKind.UNDO -> Unit
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        content()

        val topMessage = message?.takeIf { it.kind != FeedbackKind.UNDO }
        val undoMessage = message?.takeIf { it.kind == FeedbackKind.UNDO }

        AnimatedVisibility(
            visible = topMessage != null,
            enter = if (reduceMotion) {
                fadeIn(tween(DesignTokens.Motion.MICRO_MS))
            } else {
                fadeIn(tween(DesignTokens.Motion.STANDARD_MS)) + slideInVertically(
                    animationSpec = tween(DesignTokens.Motion.STANDARD_MS, easing = DesignTokens.Motion.enterEasing),
                    initialOffsetY = { -it }
                )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(DesignTokens.Motion.MICRO_MS))
            } else {
                fadeOut(tween(DesignTokens.Motion.MICRO_MS)) + slideOutVertically(
                    animationSpec = tween(DesignTokens.Motion.MICRO_MS, easing = DesignTokens.Motion.exitEasing),
                    targetOffsetY = { -it }
                )
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm)
        ) {
            topMessage?.let { active ->
                TopFeedbackBanner(
                    message = active,
                    isHindi = isHindi,
                    onDismiss = controller::dismiss
                )
            }
        }

        AnimatedVisibility(
            visible = undoMessage != null,
            enter = if (reduceMotion) {
                fadeIn(tween(DesignTokens.Motion.MICRO_MS))
            } else {
                fadeIn(tween(DesignTokens.Motion.STANDARD_MS)) + slideInVertically(
                    animationSpec = tween(DesignTokens.Motion.STANDARD_MS, easing = DesignTokens.Motion.enterEasing),
                    initialOffsetY = { it }
                )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(DesignTokens.Motion.MICRO_MS))
            } else {
                fadeOut(tween(DesignTokens.Motion.MICRO_MS)) + slideOutVertically(
                    animationSpec = tween(DesignTokens.Motion.MICRO_MS, easing = DesignTokens.Motion.exitEasing),
                    targetOffsetY = { it }
                )
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .imePadding()
                .padding(
                    start = DesignTokens.Spacing.lg,
                    end = DesignTokens.Spacing.lg,
                    bottom = bottomBarClearance
                )
        ) {
            undoMessage?.let { active ->
                BottomUndoBar(
                    message = active,
                    isHindi = isHindi,
                    onDismiss = controller::dismiss
                )
            }
        }
    }
}

@Composable
private fun TopFeedbackBanner(
    message: FeedbackMessage,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    val tone = when (message.kind) {
        FeedbackKind.SUCCESS -> StatusTone.SUCCESS
        FeedbackKind.ERROR -> StatusTone.ERROR
        FeedbackKind.INFO, FeedbackKind.UNDO -> StatusTone.INFO
    }
    val palette = semanticColorsFor(tone)
    val liveMode = if (message.kind == FeedbackKind.ERROR) {
        LiveRegionMode.Assertive
    } else {
        LiveRegionMode.Polite
    }

    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.card),
        color = palette.container,
        shadowElevation = DesignTokens.Elevation.floatingActionBar,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .semantics { liveRegion = liveMode }
            .testTag("feedback_host_banner_${message.kind.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
            ) {
                when (message.kind) {
                    FeedbackKind.SUCCESS -> AnimatedSuccessCheckIcon(
                        messageId = message.id,
                        tint = palette.content
                    )
                    FeedbackKind.ERROR -> Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = palette.content,
                        modifier = Modifier.size(22.dp)
                    )
                    FeedbackKind.INFO, FeedbackKind.UNDO -> Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = palette.content,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = message.text,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        isHindi = isHindi
                    ),
                    color = palette.content,
                    maxLines = 4,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(DesignTokens.Spacing.minTouchTarget)
                        .testTag("feedback_host_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = suiteUiStr(isHindi, "बंद करें", "Dismiss"),
                        tint = palette.content,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (message.kind == FeedbackKind.ERROR && message.onAction != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextActionButton(
                        text = message.actionLabel ?: suiteUiStr(isHindi, "पुनः प्रयास", "Retry"),
                        onClick = {
                            val action = message.onAction
                            onDismiss()
                            action.invoke()
                        },
                        isHindi = isHindi,
                        modifier = Modifier.testTag("feedback_host_retry_button")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomUndoBar(
    message: FeedbackMessage,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(DesignTokens.Radius.floatingActionBar),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = DesignTokens.Elevation.floatingActionBar,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("feedback_host_undo_bar")
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = message.text,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodyMedium,
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                maxLines = 3,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = DesignTokens.Spacing.sm)
            )
            TextActionButton(
                text = message.actionLabel ?: suiteUiStr(isHindi, "वापस लें", "Undo"),
                onClick = {
                    val action = message.onAction
                    onDismiss()
                    action?.invoke()
                },
                isHindi = isHindi,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .testTag("feedback_host_undo_button")
            )
        }
    }
}

@Composable
private fun AnimatedSuccessCheckIcon(
    messageId: Long,
    tint: Color
) {
    val reduceMotion = LocalMotionConfig.current.reduceMotion
    val progress = remember(messageId) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(messageId, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = DesignTokens.Motion.SUCCESS_CHECK_MS,
                    easing = DesignTokens.Motion.enterEasing
                )
            )
        }
    }

    Canvas(modifier = Modifier.size(22.dp)) {
        val strokeWidth = size.minDimension * 0.14f
        val p1 = Offset(size.width * 0.18f, size.height * 0.52f)
        val p2 = Offset(size.width * 0.42f, size.height * 0.76f)
        val p3 = Offset(size.width * 0.84f, size.height * 0.26f)
        val p = progress.value.coerceIn(0f, 1f)
        val firstLeg = (p / 0.45f).coerceIn(0f, 1f)
        val secondLeg = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)

        if (firstLeg > 0f) {
            val midEnd = Offset(
                x = p1.x + (p2.x - p1.x) * firstLeg,
                y = p1.y + (p2.y - p1.y) * firstLeg
            )
            drawLine(
                color = tint,
                start = p1,
                end = midEnd,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        if (secondLeg > 0f) {
            val finalEnd = Offset(
                x = p2.x + (p3.x - p2.x) * secondLeg,
                y = p2.y + (p3.y - p2.y) * secondLeg
            )
            drawLine(
                color = tint,
                start = p2,
                end = finalEnd,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
