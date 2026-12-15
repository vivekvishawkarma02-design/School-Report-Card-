package com.example.ui.designsystem

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Legacy marker kept for callers/tests; when false, the scrollable viewport extends underneath
 * any transparent bottom bar/ad overlay and uses [rememberScrollBottomPadding] clearance.
 */
val LocalBottomOverlayConsumedByHost = staticCompositionLocalOf { false }

/**
 * Exact extra vertical clearance occupied by the visible bottom banner ad + its 8.dp gap above the
 * floating bottom bar (or `0.dp` when no ad is shown), supplied by [com.example.ui.WorkspaceShellScaffold].
 */
val LocalBottomAdClearance = compositionLocalOf { 0.dp }

/**
 * Shared scroll-clearance constants so scrollable screens terminate cleanly right above any
 * bottom overlay (ad card, floating bottom bar, or system navigation bar) with an intentional gap.
 */
object ScrollClearanceDefaults {
    val BreathingGap: Dp = 16.dp
    val FabExtraClearance: Dp = 72.dp
}

/**
 * Pure computation of bottom content padding for scrollable containers inside the shell or
 * standalone screens: `(visible ad height + gap) + (floating bar height or nav inset) + 16.dp`.
 */
fun computeScrollBottomPadding(
    floatingBarClearance: Dp,
    navBarBottomInset: Dp,
    bottomOverlayConsumedByHost: Boolean = false,
    inEdgeToEdgeShell: Boolean = false,
    extraOverlayHeight: Dp = 0.dp,
    breathingGap: Dp = ScrollClearanceDefaults.BreathingGap,
    visibleAdOverlayHeight: Dp = 0.dp
): Dp {
    val baseClearance = when {
        bottomOverlayConsumedByHost -> 0.dp
        floatingBarClearance > 0.dp -> floatingBarClearance
        inEdgeToEdgeShell -> navBarBottomInset
        else -> 0.dp
    }
    return (baseClearance + visibleAdOverlayHeight.coerceAtLeast(0.dp) + extraOverlayHeight + breathingGap)
        .coerceAtLeast(0.dp)
}

/**
 * Remembers and computes exact bottom content padding for a scrollable list/column from the
 * active [LocalFloatingBottomBarClearance], [LocalBottomAdClearance], [LocalBottomOverlayConsumedByHost],
 * [LocalInEdgeToEdgeShell], and system navigation/gesture insets.
 */
@Composable
fun rememberScrollBottomPadding(
    extraOverlayHeight: Dp = 0.dp,
    breathingGap: Dp = ScrollClearanceDefaults.BreathingGap
): Dp {
    val density = LocalDensity.current
    val floatingBarClearance = LocalFloatingBottomBarClearance.current
    val bottomOverlayConsumedByHost = LocalBottomOverlayConsumedByHost.current
    val visibleAdClearance = LocalBottomAdClearance.current
    val inEdgeToEdgeShell = LocalInEdgeToEdgeShell.current
    val navBarBottomInset = with(density) {
        WindowInsets.navigationBars
            .only(WindowInsetsSides.Bottom)
            .union(WindowInsets.systemGestures.only(WindowInsetsSides.Bottom))
            .getBottom(this)
            .toDp()
    }
    return computeScrollBottomPadding(
        floatingBarClearance = floatingBarClearance,
        navBarBottomInset = navBarBottomInset,
        bottomOverlayConsumedByHost = bottomOverlayConsumedByHost,
        inEdgeToEdgeShell = inEdgeToEdgeShell,
        extraOverlayHeight = extraOverlayHeight,
        breathingGap = breathingGap,
        visibleAdOverlayHeight = visibleAdClearance
    )
}
