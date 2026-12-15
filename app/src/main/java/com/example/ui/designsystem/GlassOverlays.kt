package com.example.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.design.ConfigureModalDialogWindow
import com.example.ui.design.DesignTokens
import com.example.ui.theme.AppTheme

/**
 * Scrollable modal bottom sheet with glass surface styling, inset-bounded maxHeight
 * (`screenHeight - statusBar - navBar - 32.dp`), fixed top title row, scrolled-only divider,
 * scrollable body, and raised rounded footer bar above navigation-bar & IME insets.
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .navigationBarsPadding()
                .imePadding()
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
                    color = colors.solidBorder,
                    modifier = Modifier.testTag("glass_sheet_scroll_divider")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
                content = content
            )

            if (footer != null) {
                Surface(
                    shape = RoundedCornerShape(DesignTokens.Radius.floatingActionBar),
                    color = colors.solidSurface,
                    shadowElevation = DesignTokens.Elevation.floatingActionBar,
                    tonalElevation = DesignTokens.Elevation.floatingActionBar,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DesignTokens.Spacing.lg)
                        .testTag("floating_action_bar")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        content = footer
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(DesignTokens.Spacing.lg))
            }
        }
    }
}

/**
 * Scrollable dialog built on [GlassSurface] with inset-capped maxHeight
 * (`screenHeight - statusBar - navBar - 32.dp`), 16 dp margins on all sides,
 * fixed non-scrolling top title row, scrolled-only divider, and a fixed raised rounded action bar.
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
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    val hasDismiss = !dismissLabel.isNullOrBlank() && onDismiss != null

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ConfigureModalDialogWindow()
        val scrollState = rememberScrollState()

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(DesignTokens.Spacing.lg),
            contentAlignment = Alignment.Center
        ) {
            GlassSurface(
                shape = RoundedCornerShape(DesignTokens.Radius.dialog),
                intensity = GlassIntensity.Prominent,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .heightIn(max = maxHeight)
                    .testTag("glass_dialog_surface")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Fixed TOP title row (non-scrolling)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DesignTokens.Spacing.lg,
                                end = DesignTokens.Spacing.lg,
                                top = DesignTokens.Spacing.md,
                                bottom = DesignTokens.Spacing.xs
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
                            color = colors.solidBorder,
                            modifier = Modifier.testTag("glass_dialog_scroll_divider")
                        )
                    }

                    // Scrollable middle body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        content = content
                    )

                    // Fixed bottom ACTION ROW as raised rounded bar (20dp radius, 6dp elevation, 16dp safe spacing)
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.floatingActionBar),
                        color = colors.solidSurface,
                        shadowElevation = DesignTokens.Elevation.floatingActionBar,
                        tonalElevation = DesignTokens.Elevation.floatingActionBar,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DesignTokens.Spacing.lg,
                                end = DesignTokens.Spacing.lg,
                                top = DesignTokens.Spacing.xs,
                                bottom = DesignTokens.Spacing.lg
                            )
                            .testTag("floating_action_bar")
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.xs)
                        ) {
                            val stackButtons = hasDismiss && (maxWidth < 200.dp || (fontScale >= 1.6f && maxWidth < 360.dp))
                            if (stackButtons) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap)
                                ) {
                                    GlassButton(
                                        text = confirmLabel,
                                        onClick = onConfirm,
                                        enabled = confirmEnabled,
                                        isDestructive = isDestructiveConfirm,
                                        variant = GlassButtonVariant.Primary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag(confirmTestTag)
                                    )
                                    GlassButton(
                                        text = dismissLabel.orEmpty(),
                                        onClick = onDismiss!!,
                                        variant = GlassButtonVariant.Secondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag(dismissTestTag)
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (hasDismiss) {
                                        GlassButton(
                                            text = dismissLabel.orEmpty(),
                                            onClick = onDismiss!!,
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag(dismissTestTag)
                                        )
                                    }
                                    GlassButton(
                                        text = confirmLabel,
                                        onClick = onConfirm,
                                        enabled = confirmEnabled,
                                        isDestructive = isDestructiveConfirm,
                                        variant = GlassButtonVariant.Primary,
                                        modifier = Modifier
                                            .weight(1f)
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
}

