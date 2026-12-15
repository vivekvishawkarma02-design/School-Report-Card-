package com.example.ui.design

import android.view.WindowManager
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

@Composable
internal fun ConfigureModalDialogWindow() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
}

/**
 * Centered Material 3 dialog with 28 dp corner radius, 6 dp elevation, inset-capped maxHeight
 * (`screenHeight - statusBar - navBar - 32.dp`) with 16 dp margins on all sides, fixed top title,
 * scroll divider shown only when scrolled, scrollable middle body, and a fixed raised
 * [FloatingActionBar] action row above navigation-bar & IME insets.
 */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    confirmLoading: Boolean = false,
    destructive: Boolean = false,
    isHindi: Boolean = false,
    confirmTestTag: String? = null,
    dismissTestTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ConfigureModalDialogWindow()
        val scrollState = rememberScrollState()

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(DesignTokens.Spacing.lg),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.dialog),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = DesignTokens.Elevation.dialog,
                shadowElevation = DesignTokens.Elevation.dialog,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .heightIn(max = maxHeight)
                    .testTag("app_dialog_surface")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Fixed TOP title row (non-scrolling)
                    Text(
                        text = title,
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = DesignTokens.Spacing.xl,
                                end = DesignTokens.Spacing.xl,
                                top = DesignTokens.Spacing.xl,
                                bottom = DesignTokens.Spacing.md
                            )
                            .testTag("app_dialog_title")
                    )

                    if (scrollState.value > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.testTag("app_dialog_scroll_divider")
                        )
                    }

                    // Scrollable middle body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(scrollState)
                            .padding(horizontal = DesignTokens.Spacing.xl, vertical = DesignTokens.Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
                        content = content
                    )

                    // Fixed bottom ACTION ROW as raised FloatingActionBar with 16dp safe spacing
                    FloatingActionBar(
                        primaryLabel = confirmLabel,
                        onPrimaryClick = onConfirm,
                        primaryEnabled = confirmEnabled,
                        primaryLoading = confirmLoading,
                        destructivePrimary = destructive,
                        secondaryLabel = dismissLabel,
                        onSecondaryClick = onDismiss ?: onDismissRequest,
                        isHindi = isHindi,
                        primaryTestTag = confirmTestTag,
                        secondaryTestTag = dismissTestTag,
                        applyWindowInsets = false,
                        outerPadding = DesignTokens.Spacing.lg
                    )
                }
            }
        }
    }
}

/**
 * Standard centered confirmation dialog with optional destructive red variant
 * and clear consequence sentence.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String? = null,
    destructive: Boolean = false,
    consequenceNote: String? = null,
    isHindi: Boolean = false,
    confirmTestTag: String? = null,
    dismissTestTag: String? = null
) {
    val resolvedDismiss = dismissLabel ?: if (isHindi) "रद्द करें" else "Cancel"
    val errorColors = semanticColorsFor(StatusTone.ERROR)

    AppDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        dismissLabel = resolvedDismiss,
        onDismiss = onDismiss,
        destructive = destructive,
        isHindi = isHindi,
        confirmTestTag = confirmTestTag,
        dismissTestTag = dismissTestTag,
        modifier = modifier
    ) {
        Text(
            text = message,
            style = DesignTokens.Type.scaledTextStyle(
                MaterialTheme.typography.bodyMedium,
                isHindi = isHindi
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!consequenceNote.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(DesignTokens.Radius.button),
                color = errorColors.container,
                border = BorderStroke(1.dp, errorColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = consequenceNote,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        isHindi = isHindi
                    ),
                    color = errorColors.content,
                    modifier = Modifier.padding(DesignTokens.Spacing.md)
                )
            }
        }
    }
}

/**
 * Standard bottom sheet with 28 dp top corner radius, visible drag handle,
 * inset-bounded maxHeight (`screenHeight - statusBar - navBar - 32.dp`), fixed non-scrolling
 * title row, scroll divider shown only when scrolled, scrollable middle body, and a fixed
 * raised [FloatingActionBar] (or raised rounded footer bar) above navigation-bar + IME insets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    isHindi: Boolean = false,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    primaryLabel: String? = null,
    onPrimaryClick: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
    primaryLoading: Boolean = false,
    primaryIcon: ImageVector? = null,
    destructivePrimary: Boolean = false,
    primaryTestTag: String? = null,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    secondaryEnabled: Boolean = true,
    secondaryIcon: ImageVector? = null,
    secondaryTestTag: String? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(
            topStart = DesignTokens.Radius.sheet,
            topEnd = DesignTokens.Radius.sheet
        ),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = DesignTokens.Elevation.sheet,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = DesignTokens.Spacing.md, bottom = DesignTokens.Spacing.sm),
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(DesignTokens.Radius.chip),
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(width = 36.dp, height = 4.dp)
                ) {}
            }
        },
        modifier = modifier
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
                .testTag("app_bottom_sheet_root")
        ) {
            if (!title.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = DesignTokens.Spacing.lg,
                            end = DesignTokens.Spacing.lg,
                            top = DesignTokens.Spacing.xs,
                            bottom = DesignTokens.Spacing.sm
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("app_bottom_sheet_title")
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = DesignTokens.Type.scaledTextStyle(
                                MaterialTheme.typography.bodySmall,
                                isHindi = isHindi
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (scrollState.value > 0) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    modifier = Modifier.testTag("app_bottom_sheet_scroll_divider")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
                content = content
            )

            when {
                !primaryLabel.isNullOrBlank() && onPrimaryClick != null -> {
                    FloatingActionBar(
                        primaryLabel = primaryLabel,
                        onPrimaryClick = onPrimaryClick,
                        primaryEnabled = primaryEnabled,
                        primaryLoading = primaryLoading,
                        primaryIcon = primaryIcon,
                        destructivePrimary = destructivePrimary,
                        secondaryLabel = secondaryLabel,
                        onSecondaryClick = onSecondaryClick,
                        secondaryEnabled = secondaryEnabled,
                        secondaryIcon = secondaryIcon,
                        isHindi = isHindi,
                        primaryTestTag = primaryTestTag,
                        secondaryTestTag = secondaryTestTag,
                        applyWindowInsets = false,
                        outerPadding = DesignTokens.Spacing.lg
                    )
                }
                footer != null -> {
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.floatingActionBar),
                        color = MaterialTheme.colorScheme.surface,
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
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                            content = footer
                        )
                    }
                }
                else -> {
                    Spacer(Modifier.height(DesignTokens.Spacing.lg))
                }
            }
        }
    }
}

