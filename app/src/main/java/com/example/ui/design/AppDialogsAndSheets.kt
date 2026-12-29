package com.example.ui.design

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.util.Log
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.BuildConfig
import com.example.domain.i18n.suiteUiStr

val DialogActionRowTransparentKey = SemanticsPropertyKey<Boolean>("DialogActionRowTransparent")
val DialogSingleSurfaceKey = SemanticsPropertyKey<Boolean>("DialogSingleSurface")
val ModalBackdropScrimAlphaKey = SemanticsPropertyKey<Float>("ModalBackdropScrimAlpha")

var SemanticsPropertyReceiver.dialogActionRowTransparent by DialogActionRowTransparentKey
var SemanticsPropertyReceiver.dialogSingleSurface by DialogSingleSurfaceKey
var SemanticsPropertyReceiver.modalBackdropScrimAlpha by ModalBackdropScrimAlphaKey

internal const val MODAL_SCRIM_ALPHA = 0.40f

internal val LocalInsideModalVerticalScroll = compositionLocalOf { false }

/**
 * Debug-only invariant guard that logs and notifies test hooks if a nested vertical scroller
 * or unbounded height measurement occurs inside a modal body. Never throws or crashes in release.
 */
internal object ModalScrollInvariantGuard {
    @Volatile
    var violationCountForTest: Int = 0

    @Volatile
    var lastViolationMessageForTest: String? = null

    @Volatile
    var onViolationForTest: ((String) -> Unit)? = null

    fun resetForTest() {
        violationCountForTest = 0
        lastViolationMessageForTest = null
    }

    fun reportViolation(modalTag: String, reason: String) {
        if (!BuildConfig.DEBUG) return
        val message = "Modal nested-scroll invariant triggered in [$modalTag]: $reason"
        violationCountForTest += 1
        lastViolationMessageForTest = message
        Log.e("ModalScrollGuard", message)
        onViolationForTest?.invoke(message)
    }
}

@Composable
internal fun rememberModalChildVerticalScrollGuard(modalTag: String): NestedScrollConnection {
    return remember(modalTag) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (kotlin.math.abs(available.y) > 0.5f) {
                    ModalScrollInvariantGuard.reportViolation(
                        modalTag = modalTag,
                        reason = "child vertical scrollable dispatched pre-scroll (dy=${available.y})"
                    )
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (kotlin.math.abs(consumed.y) > 0.5f) {
                    ModalScrollInvariantGuard.reportViolation(
                        modalTag = modalTag,
                        reason = "child vertical scrollable consumed scroll (dy=${consumed.y})"
                    )
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (kotlin.math.abs(available.y) > 1f) {
                    ModalScrollInvariantGuard.reportViolation(
                        modalTag = modalTag,
                        reason = "child vertical scrollable dispatched fling (vy=${available.y})"
                    )
                }
                return Velocity.Zero
            }
        }
    }
}

/**
 * Invokes a modal action safely: executes [action] FIRST and calls [dismiss] AFTER when
 * [autoDismiss] is enabled, so callers that read modal state inside [action] never observe
 * cleared/null state. Only dismisses before [action] if [dismissBeforeAction] is explicitly true.
 */
internal fun invokeModalAction(
    action: () -> Unit,
    dismiss: () -> Unit,
    autoDismiss: Boolean = false,
    dismissBeforeAction: Boolean = false
) {
    if (autoDismiss && dismissBeforeAction) {
        dismiss()
        action()
    } else {
        action()
        if (autoDismiss) dismiss()
    }
}

@Composable
internal fun ConfigureModalDialogWindow() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attrs = window.attributes
            attrs.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
}

/**
 * Full-bleed edge-to-edge modal backdrop scrim (40% black covering status bar, display cutout,
 * and navigation bar) with centered inset-padded container (`24.dp` horizontal margins on phones).
 */
@Composable
internal fun ModalDialogBackdropLayout(
    onDismissRequest: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    horizontalPadding: Dp = DesignTokens.Spacing.xl,
    verticalPadding: Dp = DesignTokens.Spacing.lg,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    ConfigureModalDialogWindow()
    val scrimInteraction = remember { MutableInteractionSource() }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = MODAL_SCRIM_ALPHA))
                .semantics { modalBackdropScrimAlpha = MODAL_SCRIM_ALPHA }
                .testTag("dialog_scrim")
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    enabled = dismissOnClickOutside,
                    onClick = onDismissRequest
                )
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

/**
 * Centered single-surface Material 3 dialog (28 dp radius, 24 dp inner padding, 24 dp horizontal
 * margins on phones, max width 560 dp, uniform 40% black full-bleed dim backdrop).
 *
 * Supplies at most ONE vertical scroller for its body: pass either [content] (for a single
 * scrollable [Column]) or [lazyContent] (for a single [LazyColumn] between the pinned title
 * and action row) — never place a `LazyColumn` or `.verticalScroll` inside [content].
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
    dismissOnConfirm: Boolean = false,
    dismissBeforeAction: Boolean = false,
    lazyContent: (LazyListScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    if (LocalInsideModalVerticalScroll.current) {
        ModalScrollInvariantGuard.reportViolation("AppDialog", "nested AppDialog opened inside an active modal scroller")
    }
    val handleConfirmAction: () -> Unit = {
        invokeModalAction(
            action = onConfirm,
            dismiss = onDismiss ?: onDismissRequest,
            autoDismiss = dismissOnConfirm,
            dismissBeforeAction = dismissBeforeAction
        )
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val scrollState = rememberScrollState()
        val lazyListState = rememberLazyListState()
        val childScrollGuard = rememberModalChildVerticalScrollGuard("AppDialog:$title")
        val fontScale = LocalDensity.current.fontScale
        val hasDismiss = !dismissLabel.isNullOrBlank()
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
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = DesignTokens.Elevation.dialog,
                shadowElevation = DesignTokens.Elevation.dialog,
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxHeight)
                    .pointerInput(Unit) {}
                    .semantics { dialogSingleSurface = true }
                    .testTag("app_dialog_surface")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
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

                    if (isScrolledPastTop) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            modifier = Modifier.testTag("app_dialog_scroll_divider")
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
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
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
                                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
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
                            modifier = Modifier.testTag("app_dialog_bottom_scroll_divider")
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
                            .testTag("app_dialog_action_row")
                    ) {
                        val stackButtons = hasDismiss && (maxWidth < 220.dp || (fontScale >= 1.6f && maxWidth < 340.dp))
                        if (stackButtons) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                horizontalAlignment = Alignment.End
                            ) {
                                DialogConfirmActionButton(
                                    label = confirmLabel,
                                    onClick = handleConfirmAction,
                                    enabled = confirmEnabled,
                                    loading = confirmLoading,
                                    destructive = destructive,
                                    isHindi = isHindi,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (confirmTestTag != null) Modifier.testTag(confirmTestTag) else Modifier)
                                )
                                TextButton(
                                    onClick = onDismiss ?: onDismissRequest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                                        .then(if (dismissTestTag != null) Modifier.testTag(dismissTestTag) else Modifier)
                                ) {
                                    Text(
                                        text = dismissLabel.orEmpty(),
                                        style = DesignTokens.Type.scaledTextStyle(
                                            MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            isHindi = isHindi
                                        ),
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
                                        onClick = onDismiss ?: onDismissRequest,
                                        modifier = Modifier
                                            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                                            .then(if (dismissTestTag != null) Modifier.testTag(dismissTestTag) else Modifier)
                                    ) {
                                        Text(
                                            text = dismissLabel.orEmpty(),
                                            style = DesignTokens.Type.scaledTextStyle(
                                                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                isHindi = isHindi
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                DialogConfirmActionButton(
                                    label = confirmLabel,
                                    onClick = handleConfirmAction,
                                    enabled = confirmEnabled,
                                    loading = confirmLoading,
                                    destructive = destructive,
                                    isHindi = isHindi,
                                    modifier = Modifier
                                        .then(if (confirmTestTag != null) Modifier.testTag(confirmTestTag) else Modifier)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogConfirmActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    loading: Boolean,
    destructive: Boolean,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (destructive) {
        DestructiveButton(
            text = label,
            onClick = onClick,
            enabled = enabled,
            loading = loading,
            isHindi = isHindi,
            modifier = modifier
        )
    } else {
        PrimaryButton(
            text = label,
            onClick = onClick,
            enabled = enabled,
            loading = loading,
            isHindi = isHindi,
            modifier = modifier
        )
    }
}

/**
 * Standard centered single-surface confirmation dialog with optional destructive red variant
 * and clear consequence sentence (rendered inline without card-in-card nesting).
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
    dismissTestTag: String? = null,
    dismissOnConfirm: Boolean = false,
    dismissBeforeAction: Boolean = false
) {
    val resolvedDismiss = dismissLabel ?: suiteUiStr(isHindi, "रद्द करें", "Cancel")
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
        dismissOnConfirm = dismissOnConfirm,
        dismissBeforeAction = dismissBeforeAction,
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
            Text(
                text = consequenceNote,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    isHindi = isHindi
                ),
                color = errorColors.content
            )
        }
    }
}

/**
 * Standard bottom sheet with 28 dp top corner radius, visible drag handle, 40% black scrim,
 * inset-bounded maxHeight (`screenHeight - statusBar - navBar - 32.dp`), fixed non-scrolling
 * title row, and AT MOST ONE vertical scroller ([content] or [lazyContent]) that extends cleanly
 * under a transparent bottom action row.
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
    dismissOnPrimary: Boolean = false,
    dismissOnSecondary: Boolean = false,
    dismissBeforeAction: Boolean = false,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    lazyContent: (LazyListScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {}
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
        scrimColor = Color.Black.copy(alpha = MODAL_SCRIM_ALPHA),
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
        modifier = modifier.testTag("app_bottom_sheet_surface")
    ) {
        val density = LocalDensity.current
        val fontScale = density.fontScale
        val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
        val statusTopDp = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val bottomInsets = WindowInsets.navigationBars
            .only(WindowInsetsSides.Bottom)
            .union(WindowInsets.systemGestures.only(WindowInsetsSides.Bottom))
        val navBottomDp = with(density) { bottomInsets.getBottom(this).toDp() }
        val maxSheetHeight = (screenHeightDp - statusTopDp - navBottomDp - 32.dp).coerceAtLeast(240.dp)
        val scrollState = rememberScrollState()
        val lazyListState = rememberLazyListState()
        val childScrollGuard = rememberModalChildVerticalScrollGuard("AppBottomSheet:${title ?: ""}")
        val hasActionButtons = !primaryLabel.isNullOrBlank() && onPrimaryClick != null
        val hasFooterArea = hasActionButtons || footer != null
        var footerHeightPx by remember { mutableIntStateOf(0) }
        val footerClearanceDp = if (hasFooterArea) {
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

            if (isScrolledPastTop) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    modifier = Modifier.testTag("app_bottom_sheet_scroll_divider")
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
                                .testTag("app_bottom_sheet_body"),
                            contentPadding = PaddingValues(
                                start = DesignTokens.Spacing.lg,
                                end = DesignTokens.Spacing.lg,
                                top = DesignTokens.Spacing.sm,
                                bottom = footerClearanceDp
                            ),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
                            content = lazyContent
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .testTag("app_bottom_sheet_body")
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
                                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
                                content = content
                            )
                        }
                    }
                }

                if (hasFooterArea) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .onSizeChanged { footerHeightPx = it.height }
                            .semantics { dialogActionRowTransparent = true }
                            .testTag("app_bottom_sheet_action_row")
                    ) {
                        if (showBottomDivider) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.testTag("app_bottom_sheet_bottom_divider")
                            )
                        }
                        when {
                            hasActionButtons -> {
                                val primaryAction = onPrimaryClick
                                val secondaryAction = onSecondaryClick
                                val hasSecondary = !secondaryLabel.isNullOrBlank() && secondaryAction != null
                                val handlePrimaryClick: () -> Unit = {
                                    if (primaryAction != null) {
                                        invokeModalAction(
                                            action = primaryAction,
                                            dismiss = onDismissRequest,
                                            autoDismiss = dismissOnPrimary,
                                            dismissBeforeAction = dismissBeforeAction
                                        )
                                    }
                                }
                                val handleSecondaryClick: () -> Unit = {
                                    if (secondaryAction != null) {
                                        invokeModalAction(
                                            action = secondaryAction,
                                            dismiss = onDismissRequest,
                                            autoDismiss = dismissOnSecondary,
                                            dismissBeforeAction = dismissBeforeAction
                                        )
                                    }
                                }
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = DesignTokens.Spacing.lg,
                                            end = DesignTokens.Spacing.lg,
                                            top = DesignTokens.Spacing.sm,
                                            bottom = DesignTokens.Spacing.lg
                                        )
                                ) {
                                    val stackButtons = hasSecondary && (maxWidth < 260.dp || (fontScale >= 1.6f && maxWidth < 360.dp))
                                    if (stackButtons) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap)
                                        ) {
                                            DialogConfirmActionButton(
                                                label = primaryLabel.orEmpty(),
                                                onClick = handlePrimaryClick,
                                                enabled = primaryEnabled,
                                                loading = primaryLoading,
                                                destructive = destructivePrimary,
                                                isHindi = isHindi,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(if (primaryTestTag != null) Modifier.testTag(primaryTestTag) else Modifier)
                                            )
                                            SecondaryButton(
                                                text = secondaryLabel.orEmpty(),
                                                onClick = handleSecondaryClick,
                                                enabled = secondaryEnabled,
                                                leadingIcon = secondaryIcon,
                                                isHindi = isHindi,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(if (secondaryTestTag != null) Modifier.testTag(secondaryTestTag) else Modifier)
                                            )
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(
                                                DesignTokens.Spacing.adjacentButtonGap,
                                                Alignment.End
                                            ),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (hasSecondary) {
                                                SecondaryButton(
                                                    text = secondaryLabel.orEmpty(),
                                                    onClick = handleSecondaryClick,
                                                    enabled = secondaryEnabled,
                                                    leadingIcon = secondaryIcon,
                                                    isHindi = isHindi,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .then(if (secondaryTestTag != null) Modifier.testTag(secondaryTestTag) else Modifier)
                                                )
                                            }
                                            DialogConfirmActionButton(
                                                label = primaryLabel.orEmpty(),
                                                onClick = handlePrimaryClick,
                                                enabled = primaryEnabled,
                                                loading = primaryLoading,
                                                destructive = destructivePrimary,
                                                isHindi = isHindi,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .then(if (primaryTestTag != null) Modifier.testTag(primaryTestTag) else Modifier)
                                            )
                                        }
                                    }
                                }
                            }
                            footer != null -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = DesignTokens.Spacing.lg,
                                            end = DesignTokens.Spacing.lg,
                                            top = DesignTokens.Spacing.sm,
                                            bottom = DesignTokens.Spacing.lg
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                                    content = footer
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

