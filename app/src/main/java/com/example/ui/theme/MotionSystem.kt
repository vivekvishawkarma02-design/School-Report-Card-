package com.example.ui.theme

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Calm animation tokens & system reduce-motion integration.
 *
 * - Screen transitions: 240 ms gentle fade + subtle horizontal slide
 * - Tab indicator slide: 240 ms
 * - Press feedback: 120 ms
 * - Summary header count-up: 280 ms (plays once)
 * - List item fade/slide-in: plays once for the first 8 items only (stagger 24 ms <= 30 ms)
 * - Respects system "remove animations" / reduce motion (returns 0 ms / no transitions when enabled)
 */
@Immutable
data class MotionConfig(
    val reduceMotion: Boolean = false,
    val isLowRamDevice: Boolean = false
) {
    fun screenTransitionDurationMs(): Int = if (reduceMotion) 0 else SCREEN_TRANSITION_MS
    fun tabIndicatorDurationMs(): Int = if (reduceMotion) 0 else TAB_INDICATOR_MS
    fun pressFeedbackDurationMs(): Int = if (reduceMotion) 0 else PRESS_FEEDBACK_MS
    fun listItemEnterDurationMs(): Int = if (reduceMotion) 0 else LIST_ITEM_ENTER_MS
    fun summaryCountUpDurationMs(): Int = if (reduceMotion) 0 else SUMMARY_COUNT_UP_MS
    fun collapseExpandDurationMs(): Int = if (reduceMotion) 0 else COLLAPSE_EXPAND_MS
    fun collapseFadeDurationMs(): Int = if (reduceMotion) 0 else COLLAPSE_FADE_MS
    fun shouldAnimateListItem(index: Int): Boolean =
        !reduceMotion && !isLowRamDevice && index in 0 until LIST_ENTER_MAX_ITEMS
    fun listItemStaggerDelayMs(index: Int): Int =
        if (shouldAnimateListItem(index)) index * LIST_ENTER_STAGGER_MS else 0
    fun durationOrZero(normalMs: Int): Int = if (reduceMotion) 0 else normalMs.coerceAtLeast(0)
    val shouldAnimateShimmer: Boolean get() = !reduceMotion && !isLowRamDevice

    companion object {
        const val SCREEN_TRANSITION_MS = 240
        const val TAB_INDICATOR_MS = 240
        const val PRESS_FEEDBACK_MS = 120
        const val LIST_ITEM_ENTER_MS = 220
        const val LIST_ENTER_STAGGER_MS = 24
        const val LIST_ENTER_MAX_ITEMS = 8
        const val SUMMARY_COUNT_UP_MS = 280
        const val COLLAPSE_EXPAND_MS = 220
        const val COLLAPSE_FADE_MS = 180
        const val SHIMMER_CYCLE_MS = 1200
        const val UI_M1_SCREEN_TRANSITION_MS = 300
    }
}

val LocalMotionConfig = staticCompositionLocalOf { MotionConfig() }

object MotionPreferences {
    /**
     * Pure evaluator so unit tests can verify reduce-motion logic deterministically.
     */
    fun isReduceMotionActive(
        animatorDurationScale: Float,
        animatorsEnabled: Boolean = true
    ): Boolean = !animatorsEnabled || animatorDurationScale <= 0f

    /**
     * Single helper reading the Android system "Remove animations" / animator scale setting.
     */
    fun isReduceMotionEnabled(context: Context): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)

        val animatorsEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
        } else {
            true
        }

        return isReduceMotionActive(
            animatorDurationScale = scale,
            animatorsEnabled = animatorsEnabled
        )
    }

    fun resolveMotionConfig(context: Context): MotionConfig =
        MotionConfig(
            reduceMotion = isReduceMotionEnabled(context),
            isLowRamDevice = DeviceCapabilityDetector.inspectDevice(context).isLowRamDevice
        )
}

@Composable
fun rememberMotionConfig(
    overrideReduceMotion: Boolean? = null,
    isLowRamDevice: Boolean = false
): MotionConfig {
    val context = LocalContext.current
    val systemReduced = remember(context) { MotionPreferences.isReduceMotionEnabled(context) }
    val reduce = overrideReduceMotion ?: systemReduced
    return remember(reduce, isLowRamDevice) {
        MotionConfig(reduceMotion = reduce, isLowRamDevice = isLowRamDevice)
    }
}

/**
 * Calm NavHost screen transitions (fade + slight horizontal slide).
 * Returns [EnterTransition.None] / [ExitTransition.None] when reduce-motion is active.
 */
fun <T> appleSpringSpec(
    stiffness: Float = Spring.StiffnessMediumLow
) = spring<T>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = stiffness
)

fun calmScreenEnterTransition(motion: MotionConfig): EnterTransition {
    if (motion.reduceMotion) return EnterTransition.None
    val duration = motion.screenTransitionDurationMs()
    return fadeIn(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideInHorizontally(
        animationSpec = appleSpringSpec<IntOffset>(Spring.StiffnessMediumLow),
        initialOffsetX = { fullWidth -> (fullWidth * 0.05f).roundToInt() }
    )
}

fun calmScreenExitTransition(motion: MotionConfig): ExitTransition {
    if (motion.reduceMotion) return ExitTransition.None
    val duration = motion.screenTransitionDurationMs()
    return fadeOut(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideOutHorizontally(
        animationSpec = appleSpringSpec<IntOffset>(Spring.StiffnessMediumLow),
        targetOffsetX = { fullWidth -> -(fullWidth * 0.03f).roundToInt() }
    )
}

fun calmScreenPopEnterTransition(motion: MotionConfig): EnterTransition {
    if (motion.reduceMotion) return EnterTransition.None
    val duration = motion.screenTransitionDurationMs()
    return fadeIn(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideInHorizontally(
        animationSpec = appleSpringSpec<IntOffset>(Spring.StiffnessMediumLow),
        initialOffsetX = { fullWidth -> -(fullWidth * 0.05f).roundToInt() }
    )
}

fun calmScreenPopExitTransition(motion: MotionConfig): ExitTransition {
    if (motion.reduceMotion) return ExitTransition.None
    val duration = motion.screenTransitionDurationMs()
    return fadeOut(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideOutHorizontally(
        animationSpec = appleSpringSpec<IntOffset>(Spring.StiffnessMediumLow),
        targetOffsetX = { fullWidth -> (fullWidth * 0.05f).roundToInt() }
    )
}

/**
 * Standard UI-foundation NavHost transitions: fade + 24 dp horizontal slide (300 ms).
 * Degrades to a plain fade when reduced motion is enabled.
 */
fun appScreenEnterTransition(motion: MotionConfig, slidePx: Int): EnterTransition {
    if (motion.reduceMotion) {
        return fadeIn(animationSpec = tween(durationMillis = 120))
    }
    val duration = MotionConfig.UI_M1_SCREEN_TRANSITION_MS
    return fadeIn(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideInHorizontally(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        initialOffsetX = { slidePx }
    )
}

fun appScreenExitTransition(motion: MotionConfig, slidePx: Int): ExitTransition {
    if (motion.reduceMotion) {
        return fadeOut(animationSpec = tween(durationMillis = 120))
    }
    val duration = MotionConfig.UI_M1_SCREEN_TRANSITION_MS
    return fadeOut(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideOutHorizontally(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        targetOffsetX = { -slidePx }
    )
}

fun appScreenPopEnterTransition(motion: MotionConfig, slidePx: Int): EnterTransition {
    if (motion.reduceMotion) {
        return fadeIn(animationSpec = tween(durationMillis = 120))
    }
    val duration = MotionConfig.UI_M1_SCREEN_TRANSITION_MS
    return fadeIn(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideInHorizontally(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        initialOffsetX = { -slidePx }
    )
}

fun appScreenPopExitTransition(motion: MotionConfig, slidePx: Int): ExitTransition {
    if (motion.reduceMotion) {
        return fadeOut(animationSpec = tween(durationMillis = 120))
    }
    val duration = MotionConfig.UI_M1_SCREEN_TRANSITION_MS
    return fadeOut(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
    ) + slideOutHorizontally(
        animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing),
        targetOffsetX = { slidePx }
    )
}

/**
 * Calm press scale feedback (100–150 ms) that settles immediately when reduce-motion is on.
 * Reads animation progress solely during the graphicsLayer phase to avoid recomposition.
 */
fun Modifier.calmPressFeedback(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.98f
): Modifier = composed {
    val motion = LocalMotionConfig.current
    if (motion.reduceMotion || !enabled) {
        return@composed this
    }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "calm_press_scale"
    )
    graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Plays a gentle fade + subtle vertical rise once when an item first enters composition.
 * Only animates the first 8 items (`index in 0 until 8`) with a 24 ms stagger.
 * Uses a single [Animatable] read strictly inside [graphicsLayer] so scrolling and entrance
 * trigger zero per-frame recompositions.
 * Items at index >= 8 or when reduce-motion is enabled render immediately with zero motion.
 */
fun Modifier.calmEnterOnce(
    index: Int = 0
): Modifier = composed {
    val motion = LocalMotionConfig.current
    if (!motion.shouldAnimateListItem(index)) {
        return@composed this
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (motion.listItemStaggerDelayMs(index) > 0) {
            kotlinx.coroutines.delay(motion.listItemStaggerDelayMs(index).toLong())
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 12f
    }
}

/**
 * Counts up from 0 to [targetValue] once over ~280 ms when first entering composition.
 * Returns [targetValue] immediately when reduce-motion is enabled or once already played.
 */
@Composable
fun rememberCountUpOnce(
    targetValue: Int,
    key: Any = Unit
): Int {
    val motion = LocalMotionConfig.current
    if (motion.reduceMotion || motion.isLowRamDevice || targetValue <= 0) {
        return targetValue
    }
    var played by remember(key) { mutableStateOf(false) }
    val animatable = remember(key) { Animatable(0f) }

    LaunchedEffect(key, targetValue, motion.reduceMotion) {
        if (!played) {
            animatable.snapTo(0f)
            animatable.animateTo(
                targetValue = targetValue.toFloat(),
                animationSpec = tween(
                    durationMillis = motion.summaryCountUpDurationMs(),
                    easing = FastOutSlowInEasing
                )
            )
            played = true
        } else {
            animatable.snapTo(targetValue.toFloat())
        }
    }
    return if (played) targetValue else animatable.value.roundToInt()
}

/**
 * Summary header numeric text that plays a gentle one-time count-up when first shown.
 */
@Composable
fun AnimatedSummaryNumber(
    targetValue: Int,
    modifier: Modifier = Modifier,
    formatter: (Int) -> String = { it.toString() },
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = FontWeight.Bold,
    maxLines: Int = 1,
    key: Any = Unit
) {
    val displayValue = rememberCountUpOnce(targetValue = targetValue, key = key)
    Text(
        text = formatter(displayValue),
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = maxLines,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Flat, noise-free press/hover/focus overlay replacing Material 3's default [androidx.compose.material3.ripple]
 * shader, avoiding speckled noise artifacts on dark-blue and solid-filled chips/buttons on Android 12+.
 */
object CalmFlatPressIndication : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode {
        return CalmFlatPressIndicationNode(interactionSource)
    }

    override fun hashCode(): Int = -1
    override fun equals(other: Any?): Boolean = other === this

    private class CalmFlatPressIndicationNode(
        private val interactionSource: InteractionSource
    ) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

        private var isPressed = false
        private var isHovered = false
        private var isFocused = false

        override fun onAttach() {
            coroutineScope.launch {
                var pressCount = 0
                var hoverCount = 0
                var focusCount = 0
                interactionSource.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> pressCount++
                        is PressInteraction.Release, is PressInteraction.Cancel ->
                            pressCount = (pressCount - 1).coerceAtLeast(0)
                        is HoverInteraction.Enter -> hoverCount++
                        is HoverInteraction.Exit ->
                            hoverCount = (hoverCount - 1).coerceAtLeast(0)
                        is FocusInteraction.Focus -> focusCount++
                        is FocusInteraction.Unfocus ->
                            focusCount = (focusCount - 1).coerceAtLeast(0)
                    }
                    val pressedNow = pressCount > 0
                    val hoveredNow = hoverCount > 0
                    val focusedNow = focusCount > 0
                    if (isPressed != pressedNow || isHovered != hoveredNow || isFocused != focusedNow) {
                        isPressed = pressedNow
                        isHovered = hoveredNow
                        isFocused = focusedNow
                        invalidateDraw()
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            val alpha = when {
                isPressed -> 0.10f
                isFocused -> 0.08f
                isHovered -> 0.05f
                else -> 0f
            }
            if (alpha > 0f) {
                val overlayTint = currentValueOf(LocalContentColor)
                drawRect(color = overlayTint.copy(alpha = alpha))
            }
        }
    }
}


