package com.example.ui.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.calmPressFeedback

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
    val FloatingCornerRadius: Dp = 28.dp
    val FloatingHorizontalMarginCompact: Dp = 12.dp
    val FloatingHorizontalMarginRegular: Dp = 16.dp
    val FloatingBottomMargin: Dp = 10.dp
    val FloatingTopMargin: Dp = 4.dp
    val FloatingTotalReservedSpace: Dp = 84.dp
    const val TranslucentPillAlpha: Float = 0.84f
    const val SLIDING_PILL_DURATION_MS: Int = 280

    fun resolveHorizontalMargin(containerWidthDp: Dp): Dp =
        if (containerWidthDp < 360.dp) FloatingHorizontalMarginCompact else FloatingHorizontalMarginRegular
}

/**
 * Host layout that overlays a floating [GlassBottomBar] at the bottom of a [Box] while automatically
 * providing [LocalFloatingBottomBarClearance] to [content] so lists and bottom-pinned bars stay above the pill.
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
        GlassBottomBarDefaults.FloatingTotalReservedSpace + bottomInsetDp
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
                val scrimBase = MaterialTheme.colorScheme.background
                // Soft vertical fade scrim (non-touch-intercepting) behind the floating pill
                // so scrolling text fades cleanly without overlapping the ad card above.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(GlassBottomBarDefaults.FloatingTotalReservedSpace + bottomInsetDp)
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.42f to scrimBase.copy(alpha = 0.72f),
                                1.0f to scrimBase.copy(alpha = 0.96f)
                            )
                        )
                        .testTag("floating_bottom_bar_scrim")
                )
                GlassBottomBar(
                    items = items,
                    selectedId = selectedId,
                    onSelect = onSelect,
                    floating = floating,
                    applyNavigationBarInsets = applyNavigationBarInsets,
                    isImeVisibleOverride = imeVisible,
                    interactionBlocked = interactionBlocked,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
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
    val fontScale = LocalDensity.current.fontScale
    val shouldApplyTopInsets = (applyStatusBarInsets || LocalEnforceStatusBarTopInsetsInGlassTopBar.current) &&
        !LocalStatusBarTopInsetConsumed.current
    val topBarInsetsModifier = if (shouldApplyTopInsets) {
        Modifier.windowInsetsPadding(statusBarAndCutoutTopInsets())
    } else {
        Modifier
    }

    GlassSurface(
        shape = RectangleShape,
        intensity = GlassIntensity.Prominent,
        modifier = modifier.fillMaxWidth()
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
                                maxLines = 1,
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
    val motion = LocalMotionConfig.current
    val glassCapability = GlassCapability.current()
    val layoutDirection = LocalLayoutDirection.current
    val fontScale = density.fontScale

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

    val barShape = if (floating) {
        RoundedCornerShape(GlassBottomBarDefaults.FloatingCornerRadius)
    } else {
        RoundedCornerShape(topStart = radii.lg, topEnd = radii.lg)
    }

    val useSolidFallback = !glassCapability.liquidGlassEnabled || glassCapability.isLowRamDevice
    // No hardware shadow on the translucent pill: Android's shadow caster dithers a noisy halo
    // through translucent fills. Clean separation comes from the 1dp hairline border + fade scrim.
    val pillElevation = 0.dp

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
    val resolvedPillTint = if (useSolidFallback) {
        colors.solidSurface
    } else {
        colors.solidSurface.copy(alpha = resolvedPillOpacity)
    }

    GlassSurface(
        shape = barShape,
        intensity = GlassIntensity.Prominent,
        tintOverride = resolvedPillTint,
        borderOverride = BorderStroke(
            width = 1.dp,
            color = if (useSolidFallback) colors.solidBorder else colors.glassBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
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
            val isTightMultiTab = isCompactTabs && (maxWidth < 340.dp || fontScale >= 1.25f)
            val rowHorizontalPad = if (isCompactTabs) 4.dp else spacing.sm
            val itemGap = if (isCompactTabs) 2.dp else spacing.xs
            val itemHorizontalPad = when {
                isTightMultiTab -> 1.dp
                isCompactTabs -> 2.dp
                else -> spacing.xs
            }

            val innerWidth = (maxWidth - rowHorizontalPad * 2).coerceAtLeast(0.dp)
            val totalGapWidth = itemGap * (items.size - 1).coerceAtLeast(0)
            val slotWidth = ((innerWidth - totalGapWidth) / items.size.coerceAtLeast(1)).coerceAtLeast(0.dp)
            val indicatorWidth = (slotWidth - if (isCompactTabs) 4.dp else 8.dp).coerceIn(32.dp, 68.dp)

            val textMeasurer = rememberTextMeasurer()
            val baseLabelStyle = MaterialTheme.typography.labelSmall
            val availableLabelWidthPx = with(density) {
                (slotWidth - itemHorizontalPad * 2).coerceAtLeast(0.dp).toPx()
            }.toInt() - 2
            val uniformLabelFontSizeSp = remember(items, availableLabelWidthPx, fontScale, baseLabelStyle) {
                if (availableLabelWidthPx <= 0) {
                    10.5f
                } else {
                    val candidates = listOf(11.0f, 10.5f, 10.0f, 9.5f, 9.0f, 8.5f, 8.0f, 7.5f, 7.0f, 6.5f, 6.0f, 5.5f)
                    candidates.firstOrNull { spCandidate ->
                        items.all { item ->
                            val measured = textMeasurer.measure(
                                text = item.label,
                                style = baseLabelStyle.copy(
                                    fontSize = spCandidate.sp,
                                    lineHeight = (spCandidate + 2f).sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.sp
                                ),
                                softWrap = false,
                                maxLines = 1,
                                constraints = Constraints(
                                    minWidth = availableLabelWidthPx,
                                    maxWidth = availableLabelWidthPx
                                )
                            )
                            !measured.didOverflowWidth &&
                                !measured.isLineEllipsized(0) &&
                                measured.getLineRight(0) <= availableLabelWidthPx.toFloat()
                        }
                    } ?: 5.5f
                }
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
                        durationMillis = GlassBottomBarDefaults.SLIDING_PILL_DURATION_MS,
                        easing = FastOutSlowInEasing
                    ),
                    label = "glass_bottom_bar_indicator_x"
                )
            }

            val indicatorColor = MaterialTheme.colorScheme.primaryContainer

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(
                        min = GlassBottomBarDefaults.BarMinHeight,
                        max = GlassBottomBarDefaults.BarMaxHeight
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset {
                            IntOffset(
                                x = animatedIndicatorXState.value.roundToPx(),
                                y = 6.dp.roundToPx()
                            )
                        }
                        .width(indicatorWidth)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(indicatorColor)
                        .testTag("glass_bottom_bar_indicator")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = GlassBottomBarDefaults.BarMinHeight,
                            max = GlassBottomBarDefaults.BarMaxHeight
                        )
                        .padding(horizontal = rowHorizontalPad, vertical = 4.dp)
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(itemGap)
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = item.id == selectedId
                        val interactionSource = remember { MutableInteractionSource() }
                        val positionText = if (resolvedIsHindi) {
                            stringResource(R.string.bottom_nav_tab_position_hi, index + 1, items.size)
                        } else {
                            stringResource(R.string.bottom_nav_tab_position_en, index + 1, items.size)
                        }
                        val badgeText = if (item.badgeCount > 99) "99+" else item.badgeCount.toString()
                        val badgeAnnouncement = if (item.badgeCount > 0) {
                            val raw = if (resolvedIsHindi) {
                                stringResource(R.string.bottom_nav_badge_unread_hi, badgeText)
                            } else {
                                stringResource(R.string.bottom_nav_badge_unread_en, badgeText)
                            }
                            ", $raw"
                        } else {
                            ""
                        }
                        val fullTitle = item.contentDescription.ifBlank { item.label }
                        val fullA11yDescription = "$fullTitle, $positionText$badgeAnnouncement"

                        val labelFontSizeSp = uniformLabelFontSizeSp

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
                                    indication = androidx.compose.material3.ripple(),
                                    onClick = {
                                        if (!isInteractionBlocked) {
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
                                        tint = if (selected) colors.primaryAccent else colors.textSecondary,
                                        modifier = Modifier.size(if (selected) 24.dp else 20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                style = baseLabelStyle.copy(
                                    fontSize = TextUnit(labelFontSizeSp, TextUnitType.Sp),
                                    lineHeight = TextUnit(labelFontSizeSp + 2f, TextUnitType.Sp),
                                    letterSpacing = 0.sp
                                ),
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) colors.primaryAccent else colors.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
