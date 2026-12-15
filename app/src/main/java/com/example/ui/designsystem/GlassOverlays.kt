package com.example.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.design.ConfigureModalDialogWindow
import com.example.ui.design.DesignTokens
import com.example.ui.design.dialogActionRowTransparent
import com.example.ui.design.dialogSingleSurface
import com.example.ui.design.invokeModalAction
import com.example.ui.theme.AppTheme

/**
 * Scrollable modal bottom sheet with inset-bounded maxHeight
 * (`screenHeight - statusBar - navBar - 32.dp`), fixed top title row, scrollable body extending
 * cleanly behind a transparent bottom footer (no filled strip or elevation band), thin 1 dp top
 * divider ONLY when scrolled and not at end, and navigation-bar + IME + 16 dp bottom clearance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val containerColor = if (glass.glassEnabled) colors.glassTintElevated else colors.solidSurface

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(
            topStart = DesignTokens.Radius.sheet,
            topEnd = DesignTokens.Radius.sheet
        ),
        containerColor = containerColor,
        contentColor = colors.textPrimary,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        modifier = modifier.statusBarAndCutoutTopHorizontalPadding()
    ) {
        val density = LocalDensity.current
        val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
        val statusTopDp = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val bottomInsets = WindowInsets.navigationBars
            .only(WindowInsetsSides.Bottom)
            .union(WindowInsets.systemGestures.only(WindowInsetsSides.Bottom))
        val navBottomDp = with(density) { bottomInsets.getBottom(this).toDp() }
        val maxSheetHeight = (screenHeightDp - statusTopDp - navBottomDp - 32.dp).coerceAtLeast(240.dp)
        val scrollState = rememberScrollState()
        var footerHeightPx by remember { mutableIntStateOf(0) }
        val footerClearanceDp = if (footer != null) {
            if (footerHeightPx > 0) with(density) { footerHeightPx.toDp() } + DesignTokens.Spacing.md
            else 96.dp
        } else {
            DesignTokens.Spacing.lg
        }
        val showBottomDivider = scrollState.value > 0 && scrollState.canScrollForward

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
        ) {
            if (!title.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = DesignTokens.Spacing.lg,
                            end = DesignTokens.Spacing.sm,
                            top = DesignTokens.Spacing.xs,
                            bottom = DesignTokens.Spacing.sm
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("glass_sheet_title")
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
                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .testTag("glass_sheet_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close sheet",
                            tint = colors.textSecondary
                        )
                    }
                }
            }

            if (scrollState.value > 0) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.solidBorder,
                    modifier = Modifier.testTag("glass_sheet_scroll_divider")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(
                            start = DesignTokens.Spacing.lg,
                            end = DesignTokens.Spacing.lg,
                            top = DesignTokens.Spacing.sm,
                            bottom = footerClearanceDp
                        ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                    content = content
                )

                if (footer != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .onSizeChanged { footerHeightPx = it.height }
                            .semantics { dialogActionRowTransparent = true }
                            .testTag("glass_sheet_action_row")
                    ) {
                        if (showBottomDivider) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.testTag("glass_sheet_bottom_divider")
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = DesignTokens.Spacing.lg,
                                    end = DesignTokens.Spacing.lg,
                                    top = DesignTokens.Spacing.sm,
                                    bottom = DesignTokens.Spacing.lg
                                ),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm),
                            content = footer
                        )
                    }
                }
            }
        }
    }
}

/**
 * Single-surface scrollable dialog (28 dp radius, 24 dp padding, max width 560 dp, 24 dp horizontal
 * margins on phones, standard 36% black dim backdrop).
 * Action buttons sit directly on the dialog's single surface in a plain right-aligned row with
 * zero nested card, elevation island, or tinted strip.
 */
@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    dismissLabel: String? = "Cancel",
    onDismiss: (() -> Unit)? = onDismissRequest,
    confirmEnabled: Boolean = true,
    isDestructiveConfirm: Boolean = false,
    confirmTestTag: String = "glass_dialog_confirm",
    dismissTestTag: String = "glass_dialog_dismiss",
    dismissOnConfirm: Boolean = false,
    dismissBeforeAction: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val fontScale = LocalDensity.current.fontScale
    val dismissAction = onDismiss
    val hasDismiss = !dismissLabel.isNullOrBlank() && dismissAction != null
    val handleConfirmAction: () -> Unit = {
        invokeModalAction(
            action = onConfirm,
            dismiss = dismissAction ?: onDismissRequest,
            autoDismiss = dismissOnConfirm,
            dismissBeforeAction = dismissBeforeAction
        )
    }
    val dialogSurfaceColor = if (glass.glassEnabled) colors.glassTintElevated else colors.solidSurface

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ConfigureModalDialogWindow()
        val scrollState = rememberScrollState()
        val showBottomDivider = scrollState.value > 0 && scrollState.canScrollForward

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = DesignTokens.Spacing.xl, vertical = DesignTokens.Spacing.lg),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.dialog),
                color = dialogSurfaceColor,
                tonalElevation = DesignTokens.Elevation.dialog,
                shadowElevation = DesignTokens.Elevation.dialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxHeight)
                    .semantics { dialogSingleSurface = true }
                    .testTag("glass_dialog_surface")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DesignTokens.Spacing.xl,
                                end = DesignTokens.Spacing.xl,
                                top = DesignTokens.Spacing.xl,
                                bottom = DesignTokens.Spacing.md
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isDestructiveConfirm) colors.negativeAmount else colors.primaryAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 3,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("glass_dialog_title")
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
                    }

                    if (scrollState.value > 0) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = colors.solidBorder,
                            modifier = Modifier.testTag("glass_dialog_scroll_divider")
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = DesignTokens.Spacing.xl),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        content = content
                    )

                    Spacer(Modifier.height(DesignTokens.Spacing.lg))

                    if (showBottomDivider) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.testTag("glass_dialog_bottom_scroll_divider")
                        )
                    }

                    // Plain right-aligned action row directly on the single dialog surface
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DesignTokens.Spacing.xl,
                                end = DesignTokens.Spacing.xl,
                                top = if (showBottomDivider) DesignTokens.Spacing.md else 0.dp,
                                bottom = DesignTokens.Spacing.xl
                            )
                            .semantics { dialogActionRowTransparent = true }
                            .testTag("glass_dialog_action_row")
                    ) {
                        val stackButtons = hasDismiss && (maxWidth < 220.dp || (fontScale >= 1.6f && maxWidth < 340.dp))
                        if (stackButtons) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                horizontalAlignment = Alignment.End
                            ) {
                                GlassButton(
                                    text = confirmLabel,
                                    onClick = handleConfirmAction,
                                    enabled = confirmEnabled,
                                    isDestructive = isDestructiveConfirm,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag(confirmTestTag)
                                )
                                TextButton(
                                    onClick = { dismissAction?.invoke() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag(dismissTestTag)
                                ) {
                                    Text(
                                        text = dismissLabel.orEmpty(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(
                                    DesignTokens.Spacing.sm,
                                    Alignment.End
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasDismiss) {
                                    TextButton(
                                        onClick = { dismissAction?.invoke() },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag(dismissTestTag)
                                    ) {
                                        Text(
                                            text = dismissLabel.orEmpty(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                GlassButton(
                                    text = confirmLabel,
                                    onClick = handleConfirmAction,
                                    enabled = confirmEnabled,
                                    isDestructive = isDestructiveConfirm,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag(confirmTestTag)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
