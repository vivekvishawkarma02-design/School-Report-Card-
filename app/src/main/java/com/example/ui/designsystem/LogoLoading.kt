package com.example.ui.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.design.DesignTokens
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalMotionConfig
import com.example.domain.i18n.suiteUiStr

/**
 * Semantics property exposing the active visual mode of [LogoLoadingMark] for automated tests:
 * - `"DETERMINATE"` when [progress] is supplied
 * - `"REDUCED_MOTION"` when system reduce-motion or low-RAM/solid fallback disables spin/scale
 * - `"ANIMATED"` when full GPU-accelerated breathing + sweeping ring motion is active
 */
val LogoLoadingModeKey = SemanticsPropertyKey<String>("LogoLoadingMode")

/**
 * Pure-Compose branded loading emblem built around the app's report-card icon
 * (`R.drawable.ic_launcher_foreground`) with:
 * - GPU-accelerated `graphicsLayer` breathing scale pulse (0.94f..1.0f, 1400ms cycle)
 * - Smooth sweeping `Canvas` progress ring (indeterminate sweep OR determinate `progress: 0f..1f`)
 * - Automatic pause whenever the hosting lifecycle moves below [Lifecycle.State.STARTED]
 * - Calm static/gentle-pulse fallback when `reduceMotion` is enabled or on low-RAM / solid mode
 * - Zero third-party animation dependencies (no Lottie)
 */
@Composable
fun LogoLoadingMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    progress: Float? = null,
    animate: Boolean = true,
    contentDescription: String? = null
) {
    val reduceMotion = LocalMotionConfig.current.reduceMotion
    val capability = GlassCapability.current()
    val isLowPowerFallback = capability.isLowRamDevice || !capability.liquidGlassEnabled
    val lifecycleOwner = LocalLifecycleOwner.current

    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val clampedProgress = progress?.coerceIn(0f, 1f)
    val shouldAnimate = animate && isLifecycleStarted && !reduceMotion
    val useFullMotion = shouldAnimate && !isLowPowerFallback

    val modeName = when {
        clampedProgress != null -> "DETERMINATE"
        reduceMotion || isLowPowerFallback || !animate -> "REDUCED_MOTION"
        else -> "ANIMATED"
    }

    val ringRotationDeg: Float
    val pulseScale: Float
    val pulseAlpha: Float

    if (useFullMotion) {
        val transition = rememberInfiniteTransition(label = "logo_loading_full")
        ringRotationDeg = transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = DesignTokens.Motion.SHIMMER_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "logo_ring_rotation"
        ).value
        pulseScale = transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = DesignTokens.Motion.COUNT_UP_MS, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "logo_pulse_scale"
        ).value
        pulseAlpha = 1f
    } else if (shouldAnimate && isLowPowerFallback) {
        val transition = rememberInfiniteTransition(label = "logo_loading_low_power")
        ringRotationDeg = 0f
        pulseScale = 1f
        pulseAlpha = transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = DesignTokens.Motion.SHIMMER_MS, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "logo_low_power_alpha"
        ).value
    } else {
        ringRotationDeg = 0f
        pulseScale = 1f
        pulseAlpha = 1f
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = primaryColor.copy(alpha = 0.18f)
    val badgeBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
    val strokeWidthDp = if (size <= 32.dp) 2.5.dp else 3.5.dp
    val innerLogoSize = (size * 0.72f).coerceAtLeast(16.dp)

    Box(
        modifier = modifier
            .size(size)
            .semantics {
                this[LogoLoadingModeKey] = modeName
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidthDp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

            // Full subtle ring track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )

            if (clampedProgress != null) {
                // Determinate arc from 12 o'clock
                drawArc(
                    color = primaryColor,
                    startAngle = -90f,
                    sweepAngle = (360f * clampedProgress).coerceAtLeast(8f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
            } else if (useFullMotion) {
                // Indeterminate sweeping accent arc + gentle shimmer trail
                drawArc(
                    color = secondaryColor.copy(alpha = 0.35f),
                    startAngle = ringRotationDeg - 40f,
                    sweepAngle = 48f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
                drawArc(
                    color = primaryColor,
                    startAngle = ringRotationDeg,
                    sweepAngle = 108f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
            } else {
                // Calm static / low-power partial ring
                drawArc(
                    color = primaryColor.copy(alpha = pulseAlpha),
                    startAngle = -90f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
            }
        }

        Box(
            modifier = Modifier
                .size(innerLogoSize)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                    alpha = pulseAlpha
                }
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Centered blocking loading card built around [LogoLoadingMark].
 * Supports indeterminate & determinate progress, 10s "taking longer..." escalation,
 * cancellable Cancel button (>= 48dp), AA contrast in light & dark, and polite live region.
 */
@Composable
fun LogoLoadingCard(
    message: String,
    isHindi: Boolean = false,
    progress: Float? = null,
    progressLabel: String? = null,
    isTakingLonger: Boolean = false,
    takingLongerText: String = suiteUiStr(isHindi, "इसमें सामान्य से थोड़ा ज़्यादा समय लग रहा है…", "This is taking a little longer than usual…"),
    cancelLabel: String = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val a11yPrefix = suiteUiStr(isHindi, "लोड हो रहा है", "Loading")
    val fullA11y = buildString {
        append(a11yPrefix)
        if (message.isNotBlank()) {
            append(": ")
            append(message)
        }
        if (!progressLabel.isNullOrBlank()) {
            append(", ")
            append(progressLabel)
        }
    }

    Surface(
        modifier = modifier
            .widthIn(min = 240.dp, max = 380.dp)
            .fillMaxWidth()
            .testTag("feedback_loading")
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = fullA11y
            },
        shape = RoundedCornerShape(DesignTokens.Radius.card),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = DesignTokens.Elevation.dialog,
        shadowElevation = DesignTokens.Elevation.dialog
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LogoLoadingMark(
                size = 64.dp,
                progress = progress,
                modifier = Modifier.testTag("logo_loading_mark")
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                softWrap = true
            )
            if (!progressLabel.isNullOrBlank()) {
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    softWrap = true,
                    modifier = Modifier.testTag("logo_loading_progress_label")
                )
            }
            if (isTakingLonger) {
                Text(
                    text = takingLongerText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    softWrap = true,
                    modifier = Modifier.testTag("logo_loading_taking_longer")
                )
            }
            if (onCancel != null) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = DesignTokens.Spacing.minTouchTarget,
                            minHeight = DesignTokens.Spacing.minTouchTarget
                        )
                        .testTag("logo_loading_cancel_button")
                ) {
                    Text(
                        text = cancelLabel,
                        softWrap = true
                    )
                }
            }
        }
    }
}

/**
 * Compact 24-32dp branded loading mark for inline buttons, cards, and refresh states.
 * Preserves parent button height (>= 48dp) without forcing vertical growth.
 */
@Composable
fun LogoLoadingInline(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    progress: Float? = null,
    isHindi: Boolean = false,
    contentDescription: String? = suiteUiStr(isHindi, "लोड हो रहा है", "Loading")
) {
    LogoLoadingMark(
        size = size,
        progress = progress,
        contentDescription = contentDescription,
        modifier = modifier.testTag("logo_loading_inline")
    )
}

/**
 * Full-screen branded loading view for initial workspace load or school switching.
 * Rendered strictly while real data is loading (zero artificial delay).
 */
@Composable
fun LogoLoadingFullScreen(
    message: String,
    isHindi: Boolean = false,
    progress: Float? = null,
    progressLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val a11yPrefix = suiteUiStr(isHindi, "लोड हो रहा है", "Loading")
    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("logo_loading_fullscreen")
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "$a11yPrefix: $message"
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 340.dp)
            ) {
                LogoLoadingMark(
                    size = 80.dp,
                    progress = progress,
                    modifier = Modifier.testTag("logo_loading_fullscreen_mark")
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    softWrap = true
                )
                if (!progressLabel.isNullOrBlank()) {
                    Text(
                        text = progressLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.primaryAccent,
                        textAlign = TextAlign.Center,
                        softWrap = true
                    )
                }
            }
        }
    }
}
