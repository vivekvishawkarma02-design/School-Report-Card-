package com.example.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * True when an enclosing host (such as [OrganisationWorkspace] or [SchoolReportCardApp])
 * has already mounted [StatusBarScrim], preventing nested screens from drawing a duplicate scrim.
 */
val LocalStatusBarScrimMounted = compositionLocalOf { false }

/**
 * Semantics keys exposing [StatusBarScrim] geometry and opacity for deterministic UI tests.
 */
val StatusBarScrimHeightDpKey = SemanticsPropertyKey<Float>("StatusBarScrimHeightDp")
val StatusBarScrimSolidHeightDpKey = SemanticsPropertyKey<Float>("StatusBarScrimSolidHeightDp")
val StatusBarScrimFadeHeightDpKey = SemanticsPropertyKey<Float>("StatusBarScrimFadeHeightDp")
val StatusBarScrimTopAlphaKey = SemanticsPropertyKey<Float>("StatusBarScrimTopAlpha")

/**
 * Single shared top + horizontal status-bar & display-cutout insets used across every top bar,
 * hub header, inner screen header, and full-screen dialog so no title or action ever sits under
 * the system status bar or camera cutout.
 */
@Composable
fun statusBarAndCutoutTopInsets(): WindowInsets =
    WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/**
 * Current top inset height (in [Dp]) covering both the status bar and any top display cutout.
 */
@Composable
fun statusBarAndCutoutTopInsetDp(): Dp {
    val density = LocalDensity.current
    val insets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)
    return with(density) { insets.getTop(this).toDp() }
}

/**
 * Modifier applying the shared status-bar + display-cutout top & horizontal inset padding.
 */
fun Modifier.statusBarAndCutoutTopHorizontalPadding(): Modifier = composed {
    this.windowInsetsPadding(statusBarAndCutoutTopInsets())
}

/**
 * Non-interactive status-bar protection scrim sitting directly above scrolling content and below
 * the transparent system status-bar icons so scrolled text NEVER bleeds behind or beside the
 * clock/notification icons.
 *
 * - Light & dark theme aware via `MaterialTheme.colorScheme.background`.
 * - Solid opaque (`alpha = 1.0f`) for the full status-bar / display-cutout top inset height,
 *   followed by a smooth [extraFadeHeight] (~20.dp) vertical fade to [Color.Transparent].
 * - Zero pointer/click handlers: all taps and gestures pass through unobstructed.
 */
@Composable
fun StatusBarScrim(
    modifier: Modifier = Modifier,
    extraFadeHeight: Dp = 20.dp,
    topAlpha: Float = 1.0f,
    topInsetOverride: Dp? = null
) {
    val topInset = (topInsetOverride ?: statusBarAndCutoutTopInsetDp()).coerceAtLeast(0.dp)
    val safeFade = extraFadeHeight.coerceAtLeast(0.dp)
    val totalHeight = topInset + safeFade
    val baseColor = MaterialTheme.colorScheme.background
    val clampedAlpha = topAlpha.coerceIn(0f, 1.0f)

    val solidStop = if (totalHeight > 0.dp && topInset > 0.dp) {
        (topInset.value / totalHeight.value).coerceIn(0f, 1f)
    } else {
        0f
    }
    val midFadeStop = (solidStop + (1f - solidStop) * 0.48f).coerceIn(solidStop, 1f)

    val scrimBrush = if (solidStop > 0f) {
        Brush.verticalGradient(
            0.0f to baseColor.copy(alpha = clampedAlpha),
            solidStop to baseColor.copy(alpha = clampedAlpha),
            midFadeStop to baseColor.copy(alpha = clampedAlpha * 0.52f),
            1.0f to Color.Transparent
        )
    } else {
        Brush.verticalGradient(
            0.0f to baseColor.copy(alpha = clampedAlpha),
            0.52f to baseColor.copy(alpha = clampedAlpha * 0.52f),
            1.0f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .background(brush = scrimBrush)
            .semantics {
                this[StatusBarScrimHeightDpKey] = totalHeight.value
                this[StatusBarScrimSolidHeightDpKey] = topInset.value
                this[StatusBarScrimFadeHeightDpKey] = safeFade.value
                this[StatusBarScrimTopAlphaKey] = clampedAlpha
            }
            .testTag("status_bar_top_scrim")
    )
}

/**
 * Wraps [content] with a single shared [StatusBarScrim] overlaid at the top edge and marks
 * [LocalStatusBarScrimMounted] so nested composables never duplicate the scrim.
 */
@Composable
fun StatusBarScrimHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val alreadyMounted = LocalStatusBarScrimMounted.current
    if (alreadyMounted) {
        Box(modifier = modifier.fillMaxSize(), content = content)
        return
    }
    CompositionLocalProvider(LocalStatusBarScrimMounted provides true) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
            StatusBarScrim(
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
