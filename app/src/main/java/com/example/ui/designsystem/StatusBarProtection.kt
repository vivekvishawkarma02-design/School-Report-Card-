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
 * Semantics keys exposing [StatusBarScrim] height and peak alpha for deterministic UI tests.
 */
val StatusBarScrimHeightDpKey = SemanticsPropertyKey<Float>("StatusBarScrimHeightDp")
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
 * Non-interactive soft vertical gradient scrim sitting directly above scrolling content and below
 * the transparent status-bar icons (N6F-3 compliant — never a hard solid band).
 *
 * - Light & dark theme aware via `MaterialTheme.colorScheme.background`.
 * - Height = status-bar / display-cutout top inset + [extraFadeHeight] (~16dp soft fade).
 * - Zero pointer/click handlers: all taps and gestures pass through unobstructed.
 */
@Composable
fun StatusBarScrim(
    modifier: Modifier = Modifier,
    extraFadeHeight: Dp = 16.dp,
    topAlpha: Float = 0.85f
) {
    val topInset = statusBarAndCutoutTopInsetDp()
    val totalHeight = topInset + extraFadeHeight
    val baseColor = MaterialTheme.colorScheme.background
    val clampedAlpha = topAlpha.coerceIn(0f, 0.92f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .background(
                brush = Brush.verticalGradient(
                    0.0f to baseColor.copy(alpha = clampedAlpha),
                    0.62f to baseColor.copy(alpha = clampedAlpha * 0.52f),
                    1.0f to Color.Transparent
                )
            )
            .semantics {
                this[StatusBarScrimHeightDpKey] = totalHeight.value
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
