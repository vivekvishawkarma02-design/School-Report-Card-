package com.example.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalMotionConfig
import kotlinx.coroutines.delay

/**
 * Shared design tokens for the School Report Card UI foundation.
 *
 * All spacing, corner radii, elevations, typography scales, semantic status colors,
 * and motion timings are centralized here so screens stay visually consistent across
 * light/dark themes, narrow 320 dp devices, and up to 2.0x system font scale.
 */
object DesignTokens {

    object Spacing {
        val xs: Dp = 4.dp
        val sm: Dp = 8.dp
        val md: Dp = 12.dp
        val lg: Dp = 16.dp
        val xl: Dp = 24.dp
        val xxl: Dp = 32.dp
        val xxxl: Dp = 48.dp

        val screenHorizontal: Dp = 16.dp
        val adjacentButtonGap: Dp = 8.dp
        val minTouchTarget: Dp = 48.dp
    }

    object Radius {
        val card: Dp = 16.dp
        val button: Dp = 14.dp
        val chip: Dp = 999.dp
        val sheet: Dp = 28.dp
        val dialog: Dp = 28.dp
        val floatingActionBar: Dp = 20.dp
    }

    object Elevation {
        val flat: Dp = 0.dp
        val card: Dp = 1.dp
        val sheet: Dp = 3.dp
        val floatingActionBar: Dp = 6.dp
        val dialog: Dp = 6.dp
    }

    object Type {
        val title: TextUnit = 28.sp
        val name: TextUnit = 22.sp
        val subtitle: TextUnit = 18.sp
        val body: TextUnit = 16.sp
        val label: TextUnit = 14.sp
        val caption: TextUnit = 12.sp

        const val HINDI_LINE_HEIGHT_MULTIPLIER: Float = 1.4f
        const val LATIN_LINE_HEIGHT_MULTIPLIER: Float = 1.3f

        /**
         * Returns [base] with a generous line height for Devanagari matras (1.4x)
         * when [isHindi] is true, while keeping all dimensions in scalable `sp` units
         * so system font scaling up to 2.0x never clips ascenders/descenders.
         */
        fun scaledTextStyle(base: TextStyle, isHindi: Boolean): TextStyle {
            val fontSizeSp = if (base.fontSize != TextUnit.Unspecified) base.fontSize.value else body.value
            val multiplier = if (isHindi) HINDI_LINE_HEIGHT_MULTIPLIER else LATIN_LINE_HEIGHT_MULTIPLIER
            val targetLineHeight = (fontSizeSp * multiplier).sp
            val currentLineHeight = base.lineHeight
            val resolvedLineHeight = if (
                currentLineHeight == TextUnit.Unspecified ||
                currentLineHeight.value < targetLineHeight.value
            ) {
                targetLineHeight
            } else {
                currentLineHeight
            }
            return base.copy(lineHeight = resolvedLineHeight)
        }
    }

    object Motion {
        const val MICRO_MS: Int = 120
        const val STANDARD_MS: Int = 250
        const val SCREEN_MS: Int = 300
        const val SUCCESS_CHECK_MS: Int = 400
        const val COUNT_UP_MS: Int = 600
        const val SHIMMER_MS: Int = 1200
        const val STAGGER_STEP_MS: Int = 40
        const val STAGGER_MAX_ITEMS: Int = 8
        const val PRESS_SCALE: Float = 0.97f
        val screenSlideDp: Dp = 24.dp

        val standardEasing: Easing = FastOutSlowInEasing
        val enterEasing: Easing = LinearOutSlowInEasing
        val exitEasing: Easing = FastOutLinearInEasing
    }
}

/**
 * Semantic status tone shared across chips, banners, badges, and inline alerts.
 */
enum class StatusTone {
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
    NEUTRAL
}

/**
 * High-contrast color triple (>= 4.5:1 WCAG AA contrast between [content] and [container],
 * and between [onSolid] and [solid]) for a given [StatusTone].
 */
@Immutable
data class SemanticToneColors(
    val container: Color,
    val content: Color,
    val border: Color,
    val solid: Color,
    val onSolid: Color
)

/**
 * Evaluates whether decorative animations (stagger, shimmer, slide) should run given
 * system reduce-motion and low-RAM device flags.
 */
object MotionPolicy {
    fun shouldAnimateStagger(
        reduceMotion: Boolean,
        isLowRamDevice: Boolean,
        index: Int
    ): Boolean = !reduceMotion && !isLowRamDevice && index in 0 until DesignTokens.Motion.STAGGER_MAX_ITEMS

    fun staggerDelayMs(
        reduceMotion: Boolean,
        isLowRamDevice: Boolean,
        index: Int
    ): Int = if (shouldAnimateStagger(reduceMotion, isLowRamDevice, index)) {
        index * DesignTokens.Motion.STAGGER_STEP_MS
    } else {
        0
    }

    fun shouldAnimateShimmer(
        reduceMotion: Boolean,
        isLowRamDevice: Boolean
    ): Boolean = !reduceMotion && !isLowRamDevice
}

val LocalHapticsEnabled = staticCompositionLocalOf { true }
val LocalIsLowRamDevice = staticCompositionLocalOf { false }

/**
 * Resolves accessible light/dark semantic colors for [tone].
 * Never hardcodes school branding — relies on MaterialTheme for neutral/brand surfaces.
 */
@Composable
fun semanticColorsFor(tone: StatusTone, isDark: Boolean = isDarkSurface()): SemanticToneColors {
    val scheme = MaterialTheme.colorScheme
    return when (tone) {
        StatusTone.SUCCESS -> if (isDark) {
            SemanticToneColors(
                container = Color(0xFF0E3824),
                content = Color(0xFF9DF0BE),
                border = Color(0xFF28754E),
                solid = Color(0xFF1F7A4D),
                onSolid = Color(0xFFFFFFFF)
            )
        } else {
            SemanticToneColors(
                container = Color(0xFFE6F6EC),
                content = Color(0xFF0B5D35),
                border = Color(0xFF8FD0AC),
                solid = Color(0xFF146C43),
                onSolid = Color(0xFFFFFFFF)
            )
        }

        StatusTone.WARNING -> if (isDark) {
            SemanticToneColors(
                container = Color(0xFF3E2C08),
                content = Color(0xFFFFD88A),
                border = Color(0xFF8C6316),
                solid = Color(0xFF8F5F00),
                onSolid = Color(0xFFFFFFFF)
            )
        } else {
            SemanticToneColors(
                container = Color(0xFFFFF4DC),
                content = Color(0xFF7A4A00),
                border = Color(0xFFE8C27A),
                solid = Color(0xFF8A5300),
                onSolid = Color(0xFFFFFFFF)
            )
        }

        StatusTone.ERROR -> if (isDark) {
            SemanticToneColors(
                container = Color(0xFF47171B),
                content = Color(0xFFFFB4AB),
                border = Color(0xFF9E3C42),
                solid = Color(0xFFB3261E),
                onSolid = Color(0xFFFFFFFF)
            )
        } else {
            SemanticToneColors(
                container = Color(0xFFFDECEC),
                content = Color(0xFF9E1C22),
                border = Color(0xFFE5A4A8),
                solid = Color(0xFFB3261E),
                onSolid = Color(0xFFFFFFFF)
            )
        }

        StatusTone.INFO -> if (isDark) {
            SemanticToneColors(
                container = Color(0xFF102E4A),
                content = Color(0xFFAAD4FF),
                border = Color(0xFF2E6396),
                solid = Color(0xFF165B9E),
                onSolid = Color(0xFFFFFFFF)
            )
        } else {
            SemanticToneColors(
                container = Color(0xFFE8F2FC),
                content = Color(0xFF0C4A86),
                border = Color(0xFF9CC2EA),
                solid = Color(0xFF0E5396),
                onSolid = Color(0xFFFFFFFF)
            )
        }

        StatusTone.NEUTRAL -> SemanticToneColors(
            container = scheme.surfaceVariant,
            content = scheme.onSurfaceVariant,
            border = scheme.outlineVariant,
            solid = scheme.primary,
            onSolid = scheme.onPrimary
        )
    }
}

@Composable
private fun isDarkSurface(): Boolean {
    val bg = MaterialTheme.colorScheme.background
    val luminance = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
    return luminance < 0.5f
}

/**
 * Stagger-in modifier for the first 8 items on first appearance (40 ms apart).
 * Automatically skipped when reduce-motion is enabled or on low-RAM devices.
 */
fun Modifier.staggerEnterOnce(
    index: Int,
    key: Any = index
): Modifier = composed {
    val motion = LocalMotionConfig.current
    val isLowRam = LocalIsLowRamDevice.current || motion.isLowRamDevice
    val shouldRun = MotionPolicy.shouldAnimateStagger(
        reduceMotion = motion.reduceMotion,
        isLowRamDevice = isLowRam,
        index = index
    )
    var hasAnimated by remember(key) { mutableStateOf(!shouldRun) }
    val alpha = remember(key) { Animatable(if (hasAnimated) 1f else 0f) }
    val translateY = remember(key) { Animatable(if (hasAnimated) 0f else 18f) }

    LaunchedEffect(key, shouldRun) {
        if (!hasAnimated && shouldRun) {
            val waitMs = MotionPolicy.staggerDelayMs(
                reduceMotion = motion.reduceMotion,
                isLowRamDevice = isLowRam,
                index = index
            )
            if (waitMs > 0) delay(waitMs.toLong())
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = DesignTokens.Motion.STANDARD_MS,
                    easing = DesignTokens.Motion.enterEasing
                )
            )
            hasAnimated = true
        } else {
            alpha.snapTo(1f)
            translateY.snapTo(0f)
            hasAnimated = true
        }
    }

    LaunchedEffect(key, shouldRun) {
        if (!hasAnimated && shouldRun) {
            val waitMs = MotionPolicy.staggerDelayMs(
                reduceMotion = motion.reduceMotion,
                isLowRamDevice = isLowRam,
                index = index
            )
            if (waitMs > 0) delay(waitMs.toLong())
            translateY.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = DesignTokens.Motion.STANDARD_MS,
                    easing = DesignTokens.Motion.enterEasing
                )
            )
        }
    }

    this.graphicsLayer {
        this.alpha = alpha.value
        this.translationY = translateY.value
    }
}
