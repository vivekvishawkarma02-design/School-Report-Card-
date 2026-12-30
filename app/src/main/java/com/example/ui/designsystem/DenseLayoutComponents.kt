package com.example.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.design.DesignTokens
import com.example.ui.theme.AppTheme

/**
 * Dense summary metric descriptor shown below the primary key number in [KeyNumberSummaryCard].
 */
@Immutable
data class SummaryDetailMetric(
    val label: String,
    val value: String,
    val accentColor: Color? = null,
    val testTag: String? = null
)

/**
 * Card designed for dense finance, transport, stock, salary, attendance, timetable, and marks headers:
 * - Clear title row (icon + title + optional status badge + optional trailing action)
 * - Prominent key-number summary line (never alters formatted numbers)
 * - Smaller secondary details cleanly wrapped below via [FlowRow]
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyNumberSummaryCard(
    title: String,
    keyValue: String,
    modifier: Modifier = Modifier,
    keyLabel: String? = null,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    badgeText: String? = null,
    isWarning: Boolean = false,
    keyColor: Color? = null,
    keyValueTestTag: String? = null,
    details: List<SummaryDetailMetric> = emptyList(),
    trailingAction: (@Composable () -> Unit)? = null,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val resolvedKeyColor = keyColor ?: if (isWarning) colors.warningMoneyDue else colors.primaryAccent

    GlassCard(
        modifier = modifier,
        intensity = GlassIntensity.Prominent
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    if (leadingIcon != null) {
                        Surface(
                            shape = RoundedCornerShape(radii.sm),
                            color = if (isWarning) colors.warningMoneyDueContainer else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = leadingIcon,
                                    contentDescription = null,
                                    tint = if (isWarning) colors.warningMoneyDue else colors.primaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!badgeText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(radii.pill),
                            color = if (isWarning) colors.warningMoneyDueContainer else colors.secondaryContainer
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isWarning) colors.warningMoneyDue else colors.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                            )
                        }
                    }
                    if (!isTight && trailingAction != null) {
                        trailingAction()
                    }
                }

                if (isTight && trailingAction != null) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        trailingAction()
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!keyLabel.isNullOrBlank()) {
                        Text(
                            text = keyLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = keyValue,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = resolvedKeyColor,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (keyValueTestTag != null) Modifier.testTag(keyValueTestTag) else Modifier
                    )
                }

                if (details.isNotEmpty()) {
                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        details.forEach { item ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier
                            ) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.value,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = item.accentColor ?: colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (extraContent != null) {
                    extraContent()
                }
            }
        }
    }
}

/**
 * Collapsible glass section for long forms and advanced controls so dense screens stay calm and scannable.
 * Header enforces >= 48dp touch height and respects reduce-motion when expanding/collapsing.
 */
@Composable
fun CollapsibleGlassSection(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    badgeText: String? = null,
    initiallyExpanded: Boolean = false,
    expandedState: Boolean? = null,
    onToggleExpanded: ((Boolean) -> Unit)? = null,
    headerTestTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val motion = AppTheme.motion
    var internalExpanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val expanded = expandedState ?: internalExpanded
    val interactionSource = remember { MutableInteractionSource() }

    GlassCard(
        modifier = modifier,
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(radii.md))
                .clickable(
                    interactionSource = interactionSource,
                    indication = com.example.ui.theme.CalmFlatPressIndication,
                    role = Role.Button,
                    onClick = {
                        val next = !expanded
                        internalExpanded = next
                        onToggleExpanded?.invoke(next)
                    }
                )
                .then(if (headerTestTag != null) Modifier.testTag(headerTestTag) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(radii.pill),
                    color = colors.secondaryContainer
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = colors.primaryAccent
            )
        }

        val enterTransition = if (motion.reduceMotion) {
            androidx.compose.animation.EnterTransition.None
        } else {
            val fadeSpec = tween<Float>(
                durationMillis = motion.collapseFadeDurationMs(),
                easing = FastOutSlowInEasing
            )
            val sizeSpec = tween<androidx.compose.ui.unit.IntSize>(
                durationMillis = motion.collapseExpandDurationMs(),
                easing = FastOutSlowInEasing
            )
            fadeIn(fadeSpec) + expandVertically(sizeSpec)
        }
        val exitTransition = if (motion.reduceMotion) {
            androidx.compose.animation.ExitTransition.None
        } else {
            val fadeSpec = tween<Float>(
                durationMillis = motion.collapseFadeDurationMs(),
                easing = FastOutSlowInEasing
            )
            val sizeSpec = tween<androidx.compose.ui.unit.IntSize>(
                durationMillis = motion.collapseExpandDurationMs(),
                easing = FastOutSlowInEasing
            )
            fadeOut(fadeSpec) + shrinkVertically(sizeSpec)
        }

        AnimatedVisibility(
            visible = expanded,
            enter = enterTransition,
            exit = exitTransition
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                content = content
            )
        }
    }
}

/**
 * Transparent compact bottom action bar keeping primary actions reachable above the system
 * navigation bar and IME without painting an opaque card island, tint fill, or shadow band.
 */
@Composable
fun StickyGlassActionBar(
    modifier: Modifier = Modifier,
    summaryText: String? = null,
    summaryValue: String? = null,
    applyNavigationBarInsets: Boolean = false,
    showTopDivider: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val floatingClearance = LocalFloatingBottomBarClearance.current
    val inEdgeToEdgeShell = LocalInEdgeToEdgeShell.current
    val needsNavBottomInset = floatingClearance == 0.dp && (applyNavigationBarInsets || inEdgeToEdgeShell)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .then(
                if (needsNavBottomInset) {
                    Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                } else {
                    Modifier
                }
            )
            .padding(
                bottom = if (floatingClearance > 0.dp) {
                    floatingClearance + DesignTokens.Spacing.xs
                } else {
                    DesignTokens.Spacing.sm
                }
            )
            .semantics {
                glassLiquidEnabled = false
                glassBlurActive = false
            }
            .testTag("sticky_glass_action_bar")
    ) {
        if (showTopDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            if (!summaryText.isNullOrBlank() || !summaryValue.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)
                ) {
                    if (!summaryText.isNullOrBlank()) {
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!summaryValue.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(DesignTokens.Radius.chip),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            tonalElevation = 0.dp
                        ) {
                            Text(
                                text = summaryValue,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            content()
        }
    }
}

/**
 * Consistent transparent scrollable tab bar for multi-tab screens:
 * no solid tinted band behind the tabs, crisp selected underline, single-line labels with
 * ellipsis, >= 48dp touch height per tab, and a subtle non-gradient end chevron hint when
 * additional tabs extend off-screen.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun GlassScrollableTabStrip(
    selectedTabIndex: Int,
    tabs: List<Pair<String, String?>>,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tabs.isEmpty()) return
    val colors = AppTheme.colors
    val safeIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex)
    val showMoreHint = tabs.size >= 3 && safeIndex < tabs.lastIndex

    Box(modifier = modifier.fillMaxWidth()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = safeIndex,
            edgePadding = AppTheme.spacing.md,
            containerColor = Color.Transparent,
            contentColor = colors.primaryAccent,
            modifier = if (showMoreHint) Modifier.padding(end = 18.dp) else Modifier,
            divider = {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            }
        ) {
            tabs.forEachIndexed { idx, (label, tag) ->
                val selected = idx == safeIndex
                Tab(
                    selected = selected,
                    onClick = { onSelectTab(idx) },
                    selectedContentColor = colors.primaryAccent,
                    unselectedContentColor = colors.textSecondary,
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(if (!tag.isNullOrBlank()) Modifier.testTag(tag) else Modifier)
                )
            }
        }
        if (showMoreHint) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp)
                    .size(16.dp)
                    .testTag("tab_strip_more_hint")
            )
        }
    }
}
