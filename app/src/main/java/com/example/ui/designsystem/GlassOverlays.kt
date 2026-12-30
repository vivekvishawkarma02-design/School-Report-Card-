package com.example.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.ui.design.DesignTokens
import com.example.ui.design.LocalInsideModalVerticalScroll
import com.example.ui.design.MODAL_SCRIM_ALPHA
import com.example.ui.design.ModalDialogBackdropLayout
import com.example.ui.design.ModalScrollInvariantGuard
import com.example.ui.design.dialogActionRowTransparent
import com.example.ui.design.dialogSingleSurface
import com.example.ui.design.invokeModalAction
import com.example.ui.design.rememberModalChildVerticalScrollGuard
import com.example.ui.theme.AppTheme

/**
 * Scrollable modal bottom sheet with 40% black scrim, inset-bounded maxHeight
 * (`screenHeight - statusBar - navBar - 32.dp`), fixed top title row, AT MOST ONE vertical
 * scroller ([content] or [lazyContent]) extending behind a transparent bottom footer, and
 * navigation-bar + IME + 16 dp bottom clearance.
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
    lazyContent: (LazyListScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {}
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
        scrimColor = Color.Black.copy(alpha = MODAL_SCRIM_ALPHA),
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
        val lazyListState = rememberLazyListState()
        val childScrollGuard = rememberModalChildVerticalScrollGuard("GlassSheet:${title ?: ""}")
        var footerHeightPx by remember { mutableIntStateOf(0) }
        val footerClearanceDp = if (footer != null) {
            if (footerHeightPx > 0) with(density) { footerHeightPx.toDp() } + DesignTokens.Spacing.md
            else 96.dp
        } else {
            DesignTokens.Spacing.lg
        }
        val isScrolledPastTop = if (lazyContent != null) {
            lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0
        } else {
            scrollState.value > 0
        }
        val showBottomDivider = if (lazyContent != null) {
            isScrolledPastTop && lazyListState.canScrollForward
        } else {
            scrollState.value > 0 && scrollState.canScrollForward
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .testTag("glass_sheet_surface")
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
                            contentDescription = com.example.domain.i18n.suiteUiStr(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "शीट बंद करें", "Close sheet"),
                            tint = colors.textSecondary
                        )
                    }
                }
            }

            if (isScrolledPastTop) {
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
                CompositionLocalProvider(LocalInsideModalVerticalScroll provides true) {
                    if (lazyContent != null) {
                        LazyColumn(
                            state = lazyListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("glass_sheet_body"),
                            contentPadding = PaddingValues(
                                start = DesignTokens.Spacing.lg,
                                end = DesignTokens.Spacing.lg,
                                top = DesignTokens.Spacing.sm,
                                bottom = footerClearanceDp
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.md),
                            content = lazyContent
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .testTag("glass_sheet_body")
                                .padding(
                                    start = DesignTokens.Spacing.lg,
                                    end = DesignTokens.Spacing.lg,
                                    top = DesignTokens.Spacing.sm,
                                    bottom = footerClearanceDp
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .nestedScroll(childScrollGuard),
                                verticalArrangement = Arrangement.spacedBy(spacing.md),
                                content = content
                            )
                        }
                    }
                }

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
 * margins on phones, uniform 40% black full-bleed dim backdrop).
 * Supplies at most ONE vertical scroller ([content] or [lazyContent]).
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
    lazyContent: (LazyListScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    if (LocalInsideModalVerticalScroll.current) {
        ModalScrollInvariantGuard.reportViolation("GlassDialog", "nested GlassDialog opened inside an active modal scroller")
    }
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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val scrollState = rememberScrollState()
        val lazyListState = rememberLazyListState()
        val childScrollGuard = rememberModalChildVerticalScrollGuard("GlassDialog:$title")
        val isScrolledPastTop = if (lazyContent != null) {
            lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0
        } else {
            scrollState.value > 0
        }
        val showBottomDivider = if (lazyContent != null) {
            isScrolledPastTop && lazyListState.canScrollForward
        } else {
            scrollState.value > 0 && scrollState.canScrollForward
        }

        ModalDialogBackdropLayout(onDismissRequest = onDismissRequest) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.dialog),
                color = dialogSurfaceColor,
                tonalElevation = DesignTokens.Elevation.dialog,
                shadowElevation = DesignTokens.Elevation.dialog,
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxHeight)
                    .pointerInput(Unit) {}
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

                    if (isScrolledPastTop) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = colors.solidBorder,
                            modifier = Modifier.testTag("glass_dialog_scroll_divider")
                        )
                    }

                    CompositionLocalProvider(LocalInsideModalVerticalScroll provides true) {
                        if (lazyContent != null) {
                            LazyColumn(
                                state = lazyListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false),
                                contentPadding = PaddingValues(
                                    start = DesignTokens.Spacing.xl,
                                    end = DesignTokens.Spacing.xl,
                                    top = DesignTokens.Spacing.xs,
                                    bottom = DesignTokens.Spacing.xs
                                ),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                                content = lazyContent
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(scrollState)
                                    .padding(
                                        start = DesignTokens.Spacing.xl,
                                        end = DesignTokens.Spacing.xl,
                                        top = DesignTokens.Spacing.xs,
                                        bottom = DesignTokens.Spacing.xs
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .nestedScroll(childScrollGuard),
                                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                                    content = content
                                )
                            }
                        }
                    }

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
                                    onClick = { dismissAction() },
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
                                        onClick = { dismissAction() },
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

