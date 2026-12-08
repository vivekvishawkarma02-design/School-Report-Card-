package com.example.ui.designsystem

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Set to `true` by [com.example.ui.WorkspaceShellScaffold] when the shared bottom ad banner slot
 * sits below the scrollable `Box(Modifier.weight(1f))` viewport and already reserves clearance for
 * the floating bottom bar + banner gap. Prevents inner screens from double-counting clearance.
 */
val LocalBottomOverlayConsumedByHost = staticCompositionLocalOf { false }

/**
 * Shared scroll-clearance constants so scrollable screens terminate cleanly right above any
 * bottom overlay (ad card, floating bottom bar, or system navigation bar) with an intentional gap.
 */
object ScrollClearanceDefaults {
    val BreathingGap: Dp = 12.dp
    val FabExtraClearance: Dp = 72.dp
}

/**
 * Pure computation of bottom content padding for scrollable containers inside the shell or
 * standalone screens.
 *
 * Rules:
 * - If the host shell already consumed bottom overlay height (e.g. hub screen with active banner
 *   sitting below `Box(Modifier.weight(1f))`), return only [extraOverlayHeight] + [breathingGap].
 * - Otherwise, if a floating bottom bar overlays the viewport ([floatingBarClearance] > 0.dp),
 *   return [floatingBarClearance] + [extraOverlayHeight] + [breathingGap].
 * - Otherwise, if rendered inside the edge-to-edge shell ([inEdgeToEdgeShell]), pad for
 *   [navBarBottomInset] + [extraOverlayHeight] + [breathingGap].
 * - Otherwise return [extraOverlayHeight] + [breathingGap].
 */
fun computeScrollBottomPadding(
    floatingBarClearance: Dp,
    navBarBottomInset: Dp,
    bottomOverlayConsumedByHost: Boolean,
    inEdgeToEdgeShell: Boolean,
    extraOverlayHeight: Dp = 0.dp,
    breathingGap: Dp = ScrollClearanceDefaults.BreathingGap
): Dp {
    val baseClearance = when {
        bottomOverlayConsumedByHost -> 0.dp
        floatingBarClearance > 0.dp -> floatingBarClearance
        inEdgeToEdgeShell -> navBarBottomInset
        else -> 0.dp
    }
    return (baseClearance + extraOverlayHeight + breathingGap).coerceAtLeast(0.dp)
}

/**
 * Remembers and computes exact bottom content padding for a scrollable list/column from the
 * active [LocalFloatingBottomBarClearance], [LocalBottomOverlayConsumedByHost],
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
        breathingGap = breathingGap
    )
}
