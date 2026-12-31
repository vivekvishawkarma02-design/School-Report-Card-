package com.example.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmPressFeedback

enum class AppWindowWidthClass {
    Compact,
    Medium,
    Expanded
}

object AdaptiveContainerWidths {
    val FormMaxWidth: Dp = 600.dp
    val WorkspaceContentMaxWidth: Dp = 920.dp
    val DashboardMaxWidth: Dp = 960.dp
    val TabletTwoColumnMinWidth: Dp = 640.dp
}

@Composable
fun rememberAppWindowWidthClass(): AppWindowWidthClass =
    AdaptiveLayoutRules.windowWidthClassFor(LocalConfiguration.current.screenWidthDp.dp)

/**
 * Width / fontScale thresholds for responsive headers and action rows across the app.
 */
object AdaptiveLayoutRules {
    val NARROW_WIDTH_THRESHOLD: Dp = 360.dp
    val TABLET_WIDTH_THRESHOLD: Dp = 600.dp
    val EXPANDED_WIDTH_THRESHOLD: Dp = 840.dp
    val TABLET_CONTENT_MAX_WIDTH: Dp = 840.dp
    val TABLET_FORM_MAX_WIDTH: Dp = 640.dp
    val TABLET_BOTTOM_BAR_MAX_WIDTH: Dp = 680.dp
    val TABLET_MEDIUM_BREAKPOINT: Dp = 600.dp
    val TABLET_EXPANDED_BREAKPOINT: Dp = 840.dp
    const val LARGE_FONT_SCALE_THRESHOLD: Float = 1.15f

    fun isTightLayout(maxWidth: Dp, fontScale: Float): Boolean =
        maxWidth < NARROW_WIDTH_THRESHOLD || fontScale > LARGE_FONT_SCALE_THRESHOLD

    fun isTabletWidth(maxWidth: Dp): Boolean =
        maxWidth >= TABLET_WIDTH_THRESHOLD

    fun isExpandedWidth(maxWidth: Dp): Boolean =
        maxWidth >= EXPANDED_WIDTH_THRESHOLD

    fun maxColumnsForWidth(maxWidth: Dp, fontScale: Float): Int =
        if (maxWidth >= TABLET_WIDTH_THRESHOLD && fontScale < 1.6f) 2 else 1

    fun windowWidthClassFor(widthDp: Dp): AppWindowWidthClass = when {
        widthDp >= TABLET_EXPANDED_BREAKPOINT -> AppWindowWidthClass.Expanded
        widthDp >= TABLET_MEDIUM_BREAKPOINT -> AppWindowWidthClass.Medium
        else -> AppWindowWidthClass.Compact
    }

    fun shouldUseTwoColumns(maxWidth: Dp, fontScale: Float): Boolean =
        maxWidth >= AdaptiveContainerWidths.TabletTwoColumnMinWidth && fontScale < 1.6f
}

/**
 * Visual mode chosen by [AdaptiveLabel] for the available horizontal space.
 */
enum class AdaptiveLabelMode {
    FullText,
    ShortText,
    IconOnly
}

/**
 * Semantics property exposed by [AdaptiveLabel] so Robolectric tests can verify mode switching.
 */
val AdaptiveLabelModeKey = SemanticsPropertyKey<String>("AdaptiveLabelMode")

/**
 * Layout mode chosen by [AdaptiveActionRow] for the available horizontal space and font scale.
 */
enum class AdaptiveActionLayoutMode {
    Inline,
    Wrapped,
    Overflow
}

/**
 * Semantics property exposed by [AdaptiveActionRow] so Robolectric tests can verify responsive layout.
 */
val AdaptiveActionLayoutKey = SemanticsPropertyKey<String>("AdaptiveActionLayout")

/**
 * Consistent Material Filled icon catalog across the shell and feature screens.
 */
object AppIcons {
    val Today: ImageVector = Icons.Filled.Home
    val Students: ImageVector = Icons.Filled.People
    val Register: ImageVector = Icons.Filled.Groups
    val Academics: ImageVector = Icons.AutoMirrored.Filled.MenuBook
    val Fees: ImageVector = Icons.Filled.CurrencyRupee
    val CashBook: ImageVector = Icons.Filled.AccountBalanceWallet
    val Transport: ImageVector = Icons.Filled.DirectionsBus
    val Attendance: ImageVector = Icons.AutoMirrored.Filled.FactCheck
    val Analysis: ImageVector = Icons.Filled.Assessment
    val Student: ImageVector = Icons.Filled.Person
    val Teacher: ImageVector = Icons.Filled.Badge
    val Schools: ImageVector = Icons.Filled.School
    val Organisation: ImageVector = Icons.Filled.Domain
    val Members: ImageVector = Icons.Filled.Group
    val Settings: ImageVector = Icons.Filled.Settings
    val Timetable: ImageVector = Icons.Filled.Schedule
    val Exams: ImageVector = Icons.AutoMirrored.Filled.Assignment
    val Diary: ImageVector = Icons.Filled.EventNote
    val Birthdays: ImageVector = Icons.Filled.Cake
    val Gate: ImageVector = Icons.Filled.Security
    val Salary: ImageVector = Icons.Filled.Payments
    val Stock: ImageVector = Icons.Filled.Inventory2
    val Backup: ImageVector = Icons.Filled.CloudUpload
    val Enquiry: ImageVector = Icons.Filled.PersonAdd
    val Certificates: ImageVector = Icons.Filled.WorkspacePremium
    val Promotion: ImageVector = Icons.AutoMirrored.Filled.TrendingUp
    val BulkImport: ImageVector = Icons.Filled.UploadFile
}

/**
 * Title text that enforces `maxLines = 2` + `TextOverflow.Ellipsis` and lets the user long-press
 * to read the full untruncated text whenever ellipsis occurs (or when [alwaysRevealOnLongPress] is set).
 */
@Composable
fun AdaptiveTitleText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = AppTheme.colors.textPrimary,
    fontWeight: FontWeight? = FontWeight.Bold,
    maxLines: Int = 2,
    alwaysRevealOnLongPress: Boolean = false,
    dialogSubtitle: String? = null
) {
    var isEllipsized by remember(text) { mutableStateOf(false) }
    var showFullTextDialog by remember(text) { mutableStateOf(false) }

    val longPressModifier = if (isEllipsized || alwaysRevealOnLongPress) {
        Modifier.pointerInput(text, isEllipsized, alwaysRevealOnLongPress) {
            detectTapGestures(
                onLongPress = {
                    if (isEllipsized || alwaysRevealOnLongPress) {
                        showFullTextDialog = true
                    }
                }
            )
        }
    } else {
        Modifier
    }

    Text(
        text = text,
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = maxLines,
        softWrap = true,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layoutResult ->
            isEllipsized = layoutResult.hasVisualOverflow
        },
        modifier = modifier.then(longPressModifier)
    )

    if (showFullTextDialog) {
        val isHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
        GlassDialog(
            onDismissRequest = { showFullTextDialog = false },
            title = com.example.domain.i18n.suiteUiStr(isHi, "पूरा टेक्स्ट", "Full Text"),
            subtitle = dialogSubtitle,
            confirmLabel = com.example.domain.i18n.suiteUiStr(isHi, "बंद करें", "Close"),
            onConfirm = { showFullTextDialog = false },
            dismissLabel = null,
            onDismiss = null
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.testTag("adaptive_full_text_content")
            )
        }
    }
}

/**
 * Adaptive label component that fits cleanly inside constrained widths without clipping or
 * single-character line breaks:
 * 1. Renders [icon] + [fullText] on a single line when it fits.
 * 2. Falls back to [icon] + [shortText] when [shortText] is provided and fits.
 * 3. Switches to icon-only with full [contentDescription] and long-press full-label reveal
 *    when horizontal space is too small for text.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdaptiveLabel(
    fullText: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    shortText: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    isSelected: Boolean = false,
    contentColor: Color = AppTheme.colors.textPrimary,
    containerColor: Color? = null,
    border: BorderStroke? = null,
    style: TextStyle = MaterialTheme.typography.labelLarge
) {
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val interactionSource = remember { MutableInteractionSource() }
    var showFullLabelDialog by remember(fullText) { mutableStateOf(false) }

    val resolvedTextStyle = if (style == LocalTextStyle.current) {
        MaterialTheme.typography.labelLarge
    } else {
        style
    }

    val resolvedContainer = containerColor ?: when {
        isSelected -> MaterialTheme.colorScheme.primary
        glass.glassEnabled -> colors.glassTintSubtle
        else -> colors.solidSurface
    }
    val resolvedContent = if (isSelected && containerColor == null) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        contentColor
    }
    val resolvedBorder = border ?: when {
        isSelected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        glass.glassEnabled -> BorderStroke(1.dp, colors.glassSubtleBorder)
        else -> BorderStroke(1.dp, colors.solidBorder)
    }

    BoxWithConstraints(modifier = modifier) {
        val horizontalPaddingPx = with(density) { (spacing.md * 2).toPx() }
        val iconAndGapPx = with(density) { (18.dp + spacing.xs).toPx() }
        val availableWidthPx = with(density) { maxWidth.toPx() }

        val fontSizeSp = if (resolvedTextStyle.fontSize.isSp) resolvedTextStyle.fontSize.value else 14f
        val fullTextWidthPx = remember(fullText, resolvedTextStyle, density.fontScale, density.density) {
            val measured = textMeasurer.measure(
                text = fullText,
                style = resolvedTextStyle,
                maxLines = 1,
                softWrap = false
            ).size.width.toFloat()
            val floor = with(density) { (fullText.length * fontSizeSp * 0.42f).sp.toPx() }
            maxOf(measured, floor)
        }
        val shortTextWidthPx = remember(shortText, resolvedTextStyle, density.fontScale, density.density) {
            shortText?.let {
                val measured = textMeasurer.measure(
                    text = it,
                    style = resolvedTextStyle,
                    maxLines = 1,
                    softWrap = false
                ).size.width.toFloat()
                val floor = with(density) { (it.length * fontSizeSp * 0.42f).sp.toPx() }
                maxOf(measured, floor)
            }
        }

        val mode = when {
            availableWidthPx >= fullTextWidthPx + iconAndGapPx + horizontalPaddingPx ->
                AdaptiveLabelMode.FullText
            !shortText.isNullOrBlank() && shortTextWidthPx != null &&
                availableWidthPx >= shortTextWidthPx + iconAndGapPx + horizontalPaddingPx ->
                AdaptiveLabelMode.ShortText
            else -> AdaptiveLabelMode.IconOnly
        }

        val activeLabel = when (mode) {
            AdaptiveLabelMode.FullText -> fullText
            AdaptiveLabelMode.ShortText -> shortText ?: fullText
            AdaptiveLabelMode.IconOnly -> null
        }

        val interactiveModifier = if (onClick != null) {
            Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .calmPressFeedback(interactionSource = interactionSource, enabled = enabled)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = com.example.ui.theme.CalmFlatPressIndication,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = { showFullLabelDialog = true }
                )
        } else {
            Modifier.pointerInput(fullText, mode) {
                detectTapGestures(
                    onLongPress = {
                        if (mode != AdaptiveLabelMode.FullText) {
                            showFullLabelDialog = true
                        }
                    }
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(radii.pill),
            color = resolvedContainer,
            border = resolvedBorder,
            modifier = Modifier
                .semantics(mergeDescendants = true) {
                    this[AdaptiveLabelModeKey] = mode.name
                    if (mode != AdaptiveLabelMode.FullText) {
                        contentDescription = fullText
                    }
                }
                .then(interactiveModifier)
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = if (onClick != null) 48.dp else 36.dp)
                    .padding(
                        horizontal = if (mode == AdaptiveLabelMode.IconOnly) spacing.sm else spacing.md,
                        vertical = spacing.xs
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.CenterHorizontally)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (mode == AdaptiveLabelMode.IconOnly) fullText else null,
                    tint = if (enabled) resolvedContent else resolvedContent.copy(alpha = 0.45f),
                    modifier = Modifier.size(18.dp)
                )
                if (activeLabel != null) {
                    Text(
                        text = activeLabel,
                        style = resolvedTextStyle,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled) resolvedContent else resolvedContent.copy(alpha = 0.45f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showFullLabelDialog) {
        val isHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
        GlassDialog(
            onDismissRequest = { showFullLabelDialog = false },
            title = fullText,
            confirmLabel = com.example.domain.i18n.suiteUiStr(isHi, "बंद करें", "Close"),
            onConfirm = { showFullLabelDialog = false },
            dismissLabel = null,
            onDismiss = null
        ) {
            Text(
                text = fullText,
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.testTag("adaptive_label_full_text")
            )
        }
    }
}

/**
 * Action descriptor for [AdaptiveActionRow] and [GlassTopBar].
 */
@Immutable
data class AdaptiveActionItem(
    val id: String,
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val variant: GlassButtonVariant = GlassButtonVariant.Secondary,
    val enabled: Boolean = true,
    val isDestructive: Boolean = false,
    val testTag: String? = null
)

/**
 * Responsive row of actions that stays inline on normal/wide screens, and wraps cleanly via
 * [FlowRow] or collapses secondary items into an overflow menu on narrow screens (< 360dp)
 * or large font scales (> 1.15x). Never squeezes sibling titles or clips buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdaptiveActionRow(
    actions: List<AdaptiveActionItem>,
    modifier: Modifier = Modifier,
    collapseToOverflowWhenTight: Boolean = false,
    maxInlineWhenTight: Int = 1,
    maxInlineVisible: Int = Int.MAX_VALUE,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    testTagPrefix: String = "adaptive_action"
) {
    if (actions.isEmpty()) return
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
        val effectiveMaxInline = if (isTight) {
            minOf(maxInlineWhenTight, maxInlineVisible)
        } else {
            maxInlineVisible
        }
        val layoutMode = when {
            collapseToOverflowWhenTight && actions.size > effectiveMaxInline ->
                AdaptiveActionLayoutMode.Overflow
            !isTight -> AdaptiveActionLayoutMode.Inline
            else -> AdaptiveActionLayoutMode.Wrapped
        }

        val semanticsModifier = Modifier.semantics {
            this[AdaptiveActionLayoutKey] = layoutMode.name
        }

        when (layoutMode) {
            AdaptiveActionLayoutMode.Inline -> {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(semanticsModifier),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm, horizontalAlignment),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    actions.forEach { action ->
                        GlassButton(
                            text = action.label,
                            onClick = action.onClick,
                            variant = action.variant,
                            enabled = action.enabled,
                            isDestructive = action.isDestructive,
                            leadingIcon = action.icon,
                            modifier = Modifier.then(
                                if (action.testTag != null) Modifier.testTag(action.testTag)
                                else Modifier.testTag("${testTagPrefix}_${action.id}")
                            )
                        )
                    }
                }
            }

            AdaptiveActionLayoutMode.Wrapped -> {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(semanticsModifier),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm, horizontalAlignment),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    actions.forEach { action ->
                        GlassButton(
                            text = action.label,
                            onClick = action.onClick,
                            variant = action.variant,
                            enabled = action.enabled,
                            isDestructive = action.isDestructive,
                            leadingIcon = action.icon,
                            modifier = Modifier
                                .widthIn(max = this@BoxWithConstraints.maxWidth)
                                .then(
                                    if (action.testTag != null) Modifier.testTag(action.testTag)
                                    else Modifier.testTag("${testTagPrefix}_${action.id}")
                                )
                        )
                    }
                }
            }

            AdaptiveActionLayoutMode.Overflow -> {
                val visibleActions = actions.take(effectiveMaxInline.coerceAtLeast(0))
                val overflowActions = actions.drop(visibleActions.size)
                var overflowExpanded by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(semanticsModifier),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs, horizontalAlignment),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    visibleActions.forEach { action ->
                        GlassButton(
                            text = action.label,
                            onClick = action.onClick,
                            variant = action.variant,
                            enabled = action.enabled,
                            isDestructive = action.isDestructive,
                            leadingIcon = action.icon,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .then(
                                    if (action.testTag != null) Modifier.testTag(action.testTag)
                                    else Modifier.testTag("${testTagPrefix}_${action.id}")
                                )
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { overflowExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("${testTagPrefix}_overflow_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = com.example.domain.i18n.suiteUiStr(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "अन्य विकल्प", "More actions"),
                                tint = colors.primaryAccent
                            )
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false }
                        ) {
                            overflowActions.forEach { action ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = action.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (action.isDestructive) colors.negativeAmount else colors.textPrimary
                                        )
                                    },
                                    leadingIcon = action.icon?.let { iconVector ->
                                        {
                                            Icon(
                                                imageVector = iconVector,
                                                contentDescription = null,
                                                tint = if (action.isDestructive) colors.negativeAmount else colors.primaryAccent
                                            )
                                        }
                                    },
                                    enabled = action.enabled,
                                    onClick = {
                                        overflowExpanded = false
                                        action.onClick()
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .then(
                                            if (action.testTag != null) Modifier.testTag(action.testTag)
                                            else Modifier.testTag("${testTagPrefix}_overflow_${action.id}")
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
