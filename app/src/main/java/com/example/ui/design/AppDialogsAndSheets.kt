package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Centered Material 3 dialog with 28 dp corner radius, 6 dp elevation, scrollable body,
 * and a floating action row with generous margins and 8 dp spacing between buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xl),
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
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DesignTokens.Spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
                ) {
                    Text(
                        text = title,
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md),
                        content = content
                    )

                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = DesignTokens.Spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(
                            DesignTokens.Spacing.adjacentButtonGap,
                            Alignment.End
                        ),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                    ) {
                        if (!dismissLabel.isNullOrBlank()) {
                            TextActionButton(
                                text = dismissLabel,
                                onClick = onDismiss ?: onDismissRequest,
                                isHindi = isHindi,
                                modifier = if (dismissTestTag != null) {
                                    Modifier.testTag(dismissTestTag)
                                } else {
                                    Modifier
                                }
                            )
                        }
                        if (destructive) {
                            DestructiveButton(
                                text = confirmLabel,
                                onClick = onConfirm,
                                enabled = confirmEnabled,
                                loading = confirmLoading,
                                isHindi = isHindi,
                                modifier = if (confirmTestTag != null) {
                                    Modifier.testTag(confirmTestTag)
                                } else {
                                    Modifier
                                }
                            )
                        } else {
                            PrimaryButton(
                                text = confirmLabel,
                                onClick = onConfirm,
                                enabled = confirmEnabled,
                                loading = confirmLoading,
                                isHindi = isHindi,
                                modifier = if (confirmTestTag != null) {
                                    Modifier.testTag(confirmTestTag)
                                } else {
                                    Modifier
                                }
                            )
                        }
                    }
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
 * and automatic navigation-bar + IME inset safety.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    isHindi: Boolean = false,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = DesignTokens.Spacing.md, bottom = DesignTokens.Spacing.sm),
                contentAlignment = Alignment.Center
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.sm)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        isHindi = isHindi
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
            Spacer(Modifier.height(DesignTokens.Spacing.lg))
        }
    }
}
