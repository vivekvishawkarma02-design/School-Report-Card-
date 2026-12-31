package com.example.ui.designsystem

import androidx.compose.animation.animateColorAsState
import com.example.domain.RegionalLanguageRegistry
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.design.LocalHapticsEnabled
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.ThemeNavStyle
import com.example.ui.theme.architectureCardDecoration
import com.example.ui.theme.architectureTopBarDecoration
import com.example.ui.theme.calmPressFeedback
import com.example.ui.theme.navBarShapeForArchitecture
import com.example.ui.theme.navIndicatorShapeForArchitecture

/**
 * Semantics key exposing whether [GlassBottomBar] is currently rendered in floating pill mode.
 */
val GlassBottomBarFloatingKey = SemanticsPropertyKey<Boolean>("GlassBottomBarFloating")

/**
 * Semantics key exposing the resolved pill surface opacity (0.96f in glass mode, 1.0f in solid fallback).
 */
val GlassBottomBarOpacityKey = SemanticsPropertyKey<Float>("GlassBottomBarOpacity")

/**
 * Extra bottom clearance provided when [GlassBottomBar] is floating as an overlay inside a [Box]
 * so scrollable lists, sticky footers, totals bars, FABs, and banner ads never hide behind the pill.
 */
val LocalFloatingBottomBarClearance = staticCompositionLocalOf { 0.dp }

/**
 * Exact distance from the bottom of the overlay host to the top edge of the floating [GlassBottomBar]
 * pill (measured pill height + bottom margin + navigation bar inset), so bottom-anchored cards like
 * the adaptive ad banner can maintain an exact 4dp gap above the pill across all font scales.
 */
val LocalFloatingBottomBarTopFromBottom = compositionLocalOf { 0.dp }

/**
 * Optional deterministic override for soft-keyboard (IME) visibility in unit/Robolectric tests.
 */
val LocalImeVisibleOverride = staticCompositionLocalOf<Boolean?> { null }

/**
 * True when an ancestor top header (such as [SchoolSwitcherBar]) has already padded for status bar
 * and display cutout insets, preventing child [GlassTopBar]s from double-padding.
 */
val LocalStatusBarTopInsetConsumed = compositionLocalOf { false }

/**
 * True inside the edge-to-edge shell so sub-screen [GlassTopBar]s extend into the status bar
 * even if a screen calls `GlassTopBar(applyStatusBarInsets = false)`.
 */
val LocalEnforceStatusBarTopInsetsInGlassTopBar = compositionLocalOf { false }

/**
 * True inside the main edge-to-edge workspace shell so shared bottom bars/overlays pad cleanly for
 * system navigation bars when no floating bottom bar is present.
 */
val LocalInEdgeToEdgeShell = compositionLocalOf { false }

/**
 * Shared dimension and timing constants for the floating [GlassBottomBar] (Task N6F-2).
 */
object GlassBottomBarDefaults {
    val BarMinHeight: Dp = 64.dp
    val BarMaxHeight: Dp = 72.dp
    val FloatingCornerRadius: Dp = 24.dp
    val FloatingHorizontalMarginCompact: Dp = 12.dp
    val FloatingHorizontalMarginRegular: Dp = 16.dp
    val FloatingBottomMargin: Dp = 10.dp
    val FloatingTopMargin: Dp = 4.dp
    val FloatingShadowElevation: Dp = 6.dp
    val FloatingTotalReservedSpace: Dp = 84.dp
    const val TranslucentPillAlpha: Float = 0.88f
    const val SLIDING_PILL_DURATION_MS: Int = 250

    fun resolveHorizontalMargin(containerWidthDp: Dp): Dp =
        if (containerWidthDp < 360.dp) FloatingHorizontalMarginCompact else FloatingHorizontalMarginRegular
}

/**
 * Host layout that overlays a floating [GlassBottomBar] at the bottom of a [Box] while automatically
 * providing [LocalFloatingBottomBarClearance] to [content] so lists and bottom-pinned bars stay above the pill.
 * The surrounding area around the floating bar stays 100% transparent with zero gradient scrims.
 */
@Composable
fun FloatingBottomBarOverlayBox(
    items: List<GlassBottomBarItem>,
    selectedId: String,
    onSelect: (GlassBottomBarItem) -> Unit,
    modifier: Modifier = Modifier,
    showBottomBar: Boolean = true,
    floating: Boolean = true,
    applyNavigationBarInsets: Boolean = true,
    isImeVisibleOverride: Boolean? = null,
    interactionBlocked: Boolean = false,
    bottomBarTestTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeVisible = isImeVisibleOverride
        ?: LocalImeVisibleOverride.current
        ?: (imeBottomPx > 0)
    val barVisible = showBottomBar && items.isNotEmpty() && !imeVisible
    val bottomSafeInsets = WindowInsets.navigationBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.systemGestures.only(WindowInsetsSides.Bottom))
    val bottomInsetDp = if (applyNavigationBarInsets) {
        with(density) { bottomSafeInsets.getBottom(this).toDp() }
    } else {
        0.dp
    }
    var measuredPillHeightPx by remember { mutableIntStateOf(0) }
    val measuredPillHeightDp = if (measuredPillHeightPx > 0) {
        with(density) { measuredPillHeightPx.toDp() }
    } else {
        GlassBottomBarDefaults.BarMaxHeight
    }
    val clearance = if (barVisible) {
        maxOf(
            GlassBottomBarDefaults.FloatingTotalReservedSpace,
            measuredPillHeightDp + GlassBottomBarDefaults.FloatingBottomMargin + GlassBottomBarDefaults.FloatingTopMargin
        ) + bottomInsetDp
    } else {
        0.dp
    }
    val pillTopFromBottom = if (barVisible) {
        measuredPillHeightDp + GlassBottomBarDefaults.FloatingBottomMargin + bottomInsetDp
    } else {
        0.dp
    }

    CompositionLocalProvider(
        LocalFloatingBottomBarClearance provides clearance,
        LocalFloatingBottomBarTopFromBottom provides pillTopFromBottom
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
            if (barVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .testTag("floating_bottom_bar_transparent_host")
                ) {
                    GlassBottomBar(
                        items = items,
                        selectedId = selectedId,
                        onSelect = onSelect,
                        floating = floating,
                        applyNavigationBarInsets = applyNavigationBarInsets,
                        isImeVisibleOverride = imeVisible,
                        interactionBlocked = interactionBlocked,
                        modifier = Modifier
                            .onSizeChanged { size ->
                                if (size.height != measuredPillHeightPx) {
                                    measuredPillHeightPx = size.height
                                }
                            }
                            .then(
                                if (bottomBarTestTag != null) Modifier.testTag(bottomBarTestTag)
                                else Modifier
                            )
                    )
                }
            }
        }
    }
}

/**
 * Top app bar using the liquid-glass surface treatment with status-bar inset support,
 * wrapping/ellipsizing title (long-press reveals full title if truncated), responsive
 * action stacking on narrow/large-font screens, and >= 48dp touch targets.
 */
@Composable
fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: ImageVector? = Icons.AutoMirrored.Filled.ArrowBack,
    navigationContentDescription: String = "Back",
    onNavigationClick: (() -> Unit)? = null,
    applyStatusBarInsets: Boolean = true,
    backTestTag: String = "glass_top_bar_nav_button",
    titleTestTag: String = "glass_top_bar_title",
    adaptiveActions: List<AdaptiveActionItem> = emptyList(),
    collapseActionsToOverflowWhenTight: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    val glass = AppTheme.glass
    val fontScale = LocalDensity.current.fontScale
    val shouldApplyTopInsets = (applyStatusBarInsets || LocalEnforceStatusBarTopInsetsInGlassTopBar.current) &&
        !LocalStatusBarTopInsetConsumed.current
    val topBarInsetsModifier = if (shouldApplyTopInsets) {
        Modifier.windowInsetsPadding(statusBarAndCutoutTopInsets())
    } else {
        Modifier
    }
    val topBarTint = if (arch.supportsLiquidGlass && glass.glassEnabled) {
        palette.navBg.copy(alpha = 0.97f)
    } else {
        palette.navBg
    }

    GlassSurface(
        shape = RectangleShape,
        intensity = GlassIntensity.Prominent,
        tintOverride = topBarTint,
        borderOverride = BorderStroke(0.dp, androidx.compose.ui.graphics.Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .architectureTopBarDecoration(arch, palette)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(topBarInsetsModifier)
        ) {
            val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
            val isPhoneWidth = maxWidth < 600.dp
            val hasLongSingleAction = adaptiveActions.size == 1 && adaptiveActions.first().label.length > 12
            // Never squeeze >= 2 labelled actions onto the title row on phones; move them to the
            // dedicated responsive action row below (max 2 visible + More overflow).
            val stackAdaptiveActions = adaptiveActions.isNotEmpty() && (
                isTight ||
                    (isPhoneWidth && (adaptiveActions.size >= 2 || hasLongSingleAction)) ||
                    adaptiveActions.size > 3
                )
            val maxVisibleInTopBarRow = if (isTight) 1 else 2
            val shouldOverflowTopBarActions = collapseActionsToOverflowWhenTight ||
                adaptiveActions.size > maxVisibleInTopBarRow

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.sm, vertical = spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    if (onNavigationClick != null && navigationIcon != null) {
                        IconButton(
                            onClick = onNavigationClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag(backTestTag)
                        ) {
                            Icon(
                                imageVector = navigationIcon,
                                contentDescription = navigationContentDescription,
                                tint = colors.primaryAccent
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(spacing.sm))
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = spacing.xs)
                    ) {
                        AdaptiveTitleText(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(titleTestTag)
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (!stackAdaptiveActions && adaptiveActions.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            adaptiveActions.forEach { action ->
                                GlassButton(
                                    text = action.label,
                                    onClick = action.onClick,
                                    variant = action.variant,
                                    enabled = action.enabled,
                                    isDestructive = action.isDestructive,
                                    leadingIcon = action.icon,
                                    modifier = Modifier.then(
                                        if (action.testTag != null) Modifier.testTag(action.testTag)
                                        else Modifier
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        content = actions
                    )
                }

                if (stackAdaptiveActions) {
                    AdaptiveActionRow(
                        actions = adaptiveActions,
                        collapseToOverflowWhenTight = shouldOverflowTopBarActions,
                        maxInlineWhenTight = 1,
                        maxInlineVisible = maxVisibleInTopBarRow,
                        testTagPrefix = "top_bar_action",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.xs)
                            .padding(bottom = spacing.xs)
                    )
                }
            }
        }
    }
}

/**
 * Navigation item descriptor for [GlassBottomBar].
 */
@Immutable
data class GlassBottomBarItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val contentDescription: String = label,
    val badgeCount: Int = 0,
    val testTag: String? = null
)

/**
 * Floating (or edge-attached when [floating] = false) bottom navigation pill with:
 * - 12–16dp horizontal margins and ~10dp bottom offset above navigation-bar & system-gesture insets
 * - 4-corner pill shape ([GlassBottomBarDefaults.FloatingCornerRadius]) with liquid glass on capable
 *   devices ([GlassCapability]) and zero-blur solid surface on low-RAM / older phones
 * - Smooth overshoot-free sliding pill indicator (~280 ms, instant when reduce-motion is on, RTL-aware)
 * - Selected icon size/fill + label weight emphasis (not relying on color alone)
 * - Auto-hide when soft keyboard (IME) is open so the bar never rides over the keyboard
 * - Click blocking while a blocking loading card or modal dialog is active in [LocalFeedbackController]
 * - TalkBack [Role.Tab], selected state, full title, and "M में से N" / "M of N" position announcement
 */
@Composable
fun GlassBottomBar(
    items: List<GlassBottomBarItem>,
    selectedId: String,
    onSelect: (GlassBottomBarItem) -> Unit,
    modifier: Modifier = Modifier,
    applyNavigationBarInsets: Boolean = true,
    floating: Boolean = true,
    isHindi: Boolean? = null,
    isImeVisibleOverride: Boolean? = null,
    interactionBlocked: Boolean = false
) {
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isImeVisible = isImeVisibleOverride
        ?: LocalImeVisibleOverride.current
        ?: (imeBottomPx > 0)

    if (items.isEmpty() || isImeVisible) return

    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    val motion = LocalMotionConfig.current
    val glassCapability = GlassCapability.current()
    val layoutDirection = LocalLayoutDirection.current
    val fontScale = density.fontScale
    val haptics = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current

    val feedbackController = LocalFeedbackController.current
    val activeLoading by feedbackController.loadingState.collectAsStateWithLifecycle()
    val activeDialog by feedbackController.activeDialog.collectAsStateWithLifecycle()
    val isInteractionBlocked = interactionBlocked || activeLoading != null || activeDialog != null

    val resolvedIsHindi = isHindi ?: remember(items) {
        items.any { item -> item.label.any { ch -> ch in '\u0900'..'\u097F' } }
    }

    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val bottomSafeInsets = WindowInsets.navigationBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.systemGestures.only(WindowInsetsSides.Bottom))
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val bottomMargin = if (floating) GlassBottomBarDefaults.FloatingBottomMargin else 0.dp
    val topMargin = if (floating) GlassBottomBarDefaults.FloatingTopMargin else 0.dp

    val barShape = navBarShapeForArchitecture(arch, floating)

    val useSolidFallback = !glassCapability.liquidGlassEnabled || glassCapability.isLowRamDevice
    val pillElevation = if (floating && arch.offsetShadowDp == 0f) GlassBottomBarDefaults.FloatingShadowElevation else 0.dp

    var measuredContainerWidthPx by remember { mutableIntStateOf(0) }
    val containerWidthDp = if (measuredContainerWidthPx > 0) {
        with(density) { measuredContainerWidthPx.toDp() }
    } else {
        screenWidthDp
    }
    val resolvedHorizontalMargin = if (!floating) {
        0.dp
    } else {
        GlassBottomBarDefaults.resolveHorizontalMargin(containerWidthDp)
    }

    val resolvedPillOpacity = if (useSolidFallback) 1.0f else GlassBottomBarDefaults.TranslucentPillAlpha
    val resolvedPillTint = if (useSolidFallback || !arch.supportsLiquidGlass) {
        palette.navBg
    } else {
        palette.navBg.copy(alpha = resolvedPillOpacity)
    }
    val pillBorderColor = if (useSolidFallback || !arch.supportsLiquidGlass) {
        palette.border
    } else {
        palette.border.copy(alpha = 0.35f)
    }
    val transitionMs = if (motion.reduceMotion) 0 else GlassBottomBarDefaults.SLIDING_PILL_DURATION_MS

    val dockedBgModifier = if (!floating) {
        Modifier
            .background(palette.navBg)
            .drawBehind {
                drawLine(
                    color = palette.border.copy(alpha = 0.8f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .then(dockedBgModifier)
            .onSizeChanged { size ->
                if (size.width != measuredContainerWidthPx) {
                    measuredContainerWidthPx = size.width
                }
            }
            .then(
                if (applyNavigationBarInsets) Modifier.windowInsetsPadding(bottomSafeInsets)
                else Modifier
            )
            .padding(
                start = resolvedHorizontalMargin,
                end = resolvedHorizontalMargin,
                top = topMargin,
                bottom = bottomMargin
            )
    ) {
        GlassSurface(
            shape = barShape,
            intensity = GlassIntensity.Prominent,
            tintOverride = resolvedPillTint,
            borderOverride = BorderStroke(width = arch.borderWidthDp.dp, color = pillBorderColor),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = AdaptiveLayoutRules.TABLET_BOTTOM_BAR_MAX_WIDTH)
                .then(if (floating) Modifier.architectureCardDecoration(arch, palette) else Modifier)
                .then(
                    if (pillElevation > 0.dp) {
                        Modifier.shadow(elevation = pillElevation, shape = barShape, clip = false)
                    } else {
                        Modifier
                    }
                )
                .then(modifier)
                .semantics {
                    this[GlassBottomBarFloatingKey] = floating
                    this[GlassBottomBarOpacityKey] = resolvedPillOpacity
                }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactTabs = items.size >= 5
                val allowTwoLineLabels = fontScale >= 1.6f || maxWidth < 250.dp
                val rowHorizontalPad = if (isCompactTabs) 2.dp else spacing.sm
                val itemGap = if (isCompactTabs) 1.dp else spacing.xs
                val itemHorizontalPad = when {
                    isCompactTabs -> 0.dp
                    else -> spacing.xs
                }

                val innerWidth = (maxWidth - rowHorizontalPad * 2).coerceAtLeast(0.dp)
                val totalGapWidth = itemGap * (items.size - 1).coerceAtLeast(0)
                val slotWidth = ((innerWidth - totalGapWidth) / items.size.coerceAtLeast(1)).coerceAtLeast(0.dp)
                val indicatorWidth = (slotWidth - if (isCompactTabs) 4.dp else 8.dp).coerceIn(36.dp, 68.dp)
                val textMeasurer = rememberTextMeasurer()
                val baseLabelStyle = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp)
                val availableLabelWidthPx = with(density) {
                    ((slotWidth - itemHorizontalPad * 2).toPx().toInt() - 2).coerceAtLeast(1)
                }

                val visualSlotIndex = if (layoutDirection == LayoutDirection.Rtl) {
                    (items.lastIndex - selectedIndex).coerceAtLeast(0)
                } else {
                    selectedIndex
                }

                val targetIndicatorX = rowHorizontalPad +
                    (slotWidth + itemGap) * visualSlotIndex +
                    ((slotWidth - indicatorWidth) / 2f).coerceAtLeast(0.dp)

                val animatedIndicatorXState = if (motion.reduceMotion) {
                    rememberUpdatedState(targetIndicatorX)
                } else {
                    animateDpAsState(
                        targetValue = targetIndicatorX,
                        animationSpec = tween(
                            durationMillis = transitionMs,
                            easing = FastOutSlowInEasing
                        ),
                        label = "glass_bottom_bar_indicator_x"
                    )
                }

                val indicatorColor = palette.navIndicator
                val indicatorShape = navIndicatorShapeForArchitecture(arch)
                val isBottomUnderlineIndicator = arch.navStyle == ThemeNavStyle.LEDGER_DOCK ||
                    arch.navStyle == ThemeNavStyle.FOLIO_TABS_BAR
                val isTopNotchIndicator = arch.navStyle == ThemeNavStyle.SWISS_RULE_BAR ||
                    arch.navStyle == ThemeNavStyle.HORIZON_NOTCH_BAR
                val indicatorHeightDp = when {
                    isBottomUnderlineIndicator || isTopNotchIndicator -> 3.dp
                    arch.navStyle == ThemeNavStyle.COMIC_POP_DOCK -> 34.dp
                    else -> 32.dp
                }
                val indicatorAlign = when {
                    isBottomUnderlineIndicator -> AbsoluteAlignment.BottomLeft
                    else -> AbsoluteAlignment.TopLeft
                }
                val indicatorOffsetYDp = when {
                    isTopNotchIndicator || isBottomUnderlineIndicator -> 0.dp
                    else -> 6.dp
                }
                val indicatorBorderMod = when (arch.navStyle) {
                    ThemeNavStyle.COMIC_POP_DOCK -> Modifier.border(2.dp, palette.border, indicatorShape)
                    ThemeNavStyle.CYBER_HUD_BAR -> Modifier.border(1.25.dp, palette.accentStripe, indicatorShape)
                    else -> Modifier
                }
                val maxBarHeight = if (allowTwoLineLabels) {
                    Dp.Unspecified
                } else {
                    GlassBottomBarDefaults.BarMaxHeight
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = GlassBottomBarDefaults.BarMinHeight,
                            max = maxBarHeight
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .align(indicatorAlign)
                            .absoluteOffset {
                                IntOffset(
                                    x = animatedIndicatorXState.value.roundToPx(),
                                    y = indicatorOffsetYDp.roundToPx()
                                )
                            }
                            .width(indicatorWidth)
                            .height(indicatorHeightDp)
                            .clip(indicatorShape)
                            .background(if (isBottomUnderlineIndicator || isTopNotchIndicator) palette.primary else indicatorColor)
                            .then(indicatorBorderMod)
                            .testTag("glass_bottom_bar_indicator")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(
                                min = GlassBottomBarDefaults.BarMinHeight,
                                max = maxBarHeight
                            )
                            .padding(horizontal = rowHorizontalPad, vertical = 4.dp)
                            .selectableGroup(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(itemGap)
                    ) {
                        items.forEachIndexed { index, item ->
                            val selected = item.id == selectedId
                            val interactionSource = remember { MutableInteractionSource() }
                            val activeLang = RegionalLanguageRegistry.activeLanguageCode.value
                            val positionText = stringResource(
                                when {
                                    activeLang == RegionalLanguageRegistry.DEFAULT_CODE ->
                                        if (resolvedIsHindi) R.string.bottom_nav_tab_position_hi else R.string.bottom_nav_tab_position_en
                                    activeLang == "hi" -> R.string.bottom_nav_tab_position_hi
                                    else -> R.string.bottom_nav_tab_position
                                },
                                index + 1,
                                items.size
                            )
                            val badgeText = if (item.badgeCount > 99) "99+" else item.badgeCount.toString()
                            val badgeAnnouncement = if (item.badgeCount > 0) {
                                val raw = stringResource(
                                    when {
                                        activeLang == RegionalLanguageRegistry.DEFAULT_CODE ->
                                            if (resolvedIsHindi) R.string.bottom_nav_badge_unread_hi else R.string.bottom_nav_badge_unread_en
                                        activeLang == "hi" -> R.string.bottom_nav_badge_unread_hi
                                        else -> R.string.bottom_nav_badge_unread
                                    },
                                    badgeText
                                )
                                ", $raw"
                            } else {
                                ""
                            }
                            val fullTitle = item.contentDescription.ifBlank { item.label }
                            val fullA11yDescription = "$fullTitle, $positionText$badgeAnnouncement"

                            val animatedIconSize by animateDpAsState(
                                targetValue = if (selected) 26.dp else 24.dp,
                                animationSpec = tween(durationMillis = transitionMs, easing = FastOutSlowInEasing),
                                label = "bottom_bar_icon_size_${item.id}"
                            )
                            val animatedIconTint by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(durationMillis = transitionMs, easing = FastOutSlowInEasing),
                                label = "bottom_bar_icon_tint_${item.id}"
                            )
                            val animatedLabelColor by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(durationMillis = transitionMs, easing = FastOutSlowInEasing),
                                label = "bottom_bar_label_tint_${item.id}"
                            )
                            val animatedLabelAlpha by animateFloatAsState(
                                targetValue = if (selected) 1f else 0.88f,
                                animationSpec = tween(durationMillis = transitionMs, easing = FastOutSlowInEasing),
                                label = "bottom_bar_label_alpha_${item.id}"
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(radii.md))
                                    .calmPressFeedback(interactionSource = interactionSource)
                                    .selectable(
                                        selected = selected,
                                        enabled = true,
                                        role = Role.Tab,
                                        interactionSource = interactionSource,
                                        indication = com.example.ui.theme.CalmFlatPressIndication,
                                        onClick = {
                                            if (!isInteractionBlocked) {
                                                if (!selected && hapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onSelect(item)
                                            }
                                        }
                                    )
                                    .semantics {
                                        stateDescription = positionText
                                        contentDescription = fullA11yDescription
                                    }
                                    .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)
                                    .padding(horizontal = itemHorizontalPad, vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .padding(horizontal = if (isCompactTabs) 2.dp else spacing.xs),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (item.badgeCount > 0) {
                                                Badge {
                                                    Text(
                                                        text = badgeText,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.icon,
                                            contentDescription = null,
                                            tint = animatedIconTint,
                                            modifier = Modifier.size(animatedIconSize)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                val labelFontSizeSp = remember(
                                    item.label,
                                    availableLabelWidthPx,
                                    fontScale,
                                    density.density,
                                    resolvedIsHindi,
                                    allowTwoLineLabels,
                                    baseLabelStyle
                                ) {
                                    if (allowTwoLineLabels) {
                                        10f
                                    } else {
                                        val candidates = floatArrayOf(12f, 11f, 10f, 9.5f, 9f, 8.5f, 8f, 7.5f, 7f)
                                        var picked = 7f
                                        for (candidate in candidates) {
                                            val candidateLineHeight = if (resolvedIsHindi) {
                                                (candidate * 1.35f).sp
                                            } else {
                                                (candidate * 1.15f).sp
                                            }
                                            val measured = textMeasurer.measure(
                                                text = item.label,
                                                style = baseLabelStyle.copy(
                                                    fontSize = candidate.sp,
                                                    lineHeight = candidateLineHeight,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                                constraints = Constraints(maxWidth = availableLabelWidthPx)
                                            )
                                            if (!measured.hasVisualOverflow && !measured.didOverflowWidth) {
                                                picked = candidate
                                                break
                                            }
                                        }
                                        picked
                                    }
                                }
                                Text(
                                    text = item.label,
                                    style = baseLabelStyle.copy(
                                        fontSize = labelFontSizeSp.sp,
                                        lineHeight = if (resolvedIsHindi) {
                                            (labelFontSizeSp * 1.35f).sp
                                        } else {
                                            (labelFontSizeSp * 1.15f).sp
                                        }
                                    ),
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = animatedLabelColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = if (allowTwoLineLabels) 2 else 1,
                                    softWrap = allowTwoLineLabels,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer { alpha = animatedLabelAlpha }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
