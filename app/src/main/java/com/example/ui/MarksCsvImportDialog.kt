package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import com.example.util.BackupAndCsvManager

@Composable
fun MarksCsvImportController(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    showSetupDialog: Boolean,
    onDismissSetupDialog: () -> Unit
) {
    val pendingPreview by viewModel.pendingMarksCsvImport.collectAsStateWithLifecycle()

    val openCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onDismissSetupDialog()
            viewModel.prepareMarksCsvImportFromUri(uri)
        }
    }

    val saveTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportMarksCsvTemplateToUri(uri)
        }
    }

    val activeClass = uiState.effectiveClassName
    val suggestedTemplateFileName =
        "Marks_Template_Class_${activeClass}_${uiState.filter.section}_${uiState.filter.session}.csv"

    if (showSetupDialog && pendingPreview == null) {
        GlassDialog(
            onDismissRequest = onDismissSetupDialog,
            title = "Import Marks from CSV",
            icon = Icons.Default.UploadFile,
            confirmLabel = "Close",
            onConfirm = onDismissSetupDialog,
            dismissLabel = null,
            onDismiss = null,
            confirmTestTag = "close_marks_csv_setup_button"
        ) {
            val colors = AppTheme.colors
            Text(
                text = "Bulk-import Term-I & Term-II marks (IA 10 / UT 30 / Exam 60) for session ${uiState.filter.session}.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )

            Surface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                color = colors.solidSubtleSurface,
                border = BorderStroke(1.dp, colors.solidBorder)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Standardized CSV Columns",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryAccent
                    )
                    Text(
                        text = BackupAndCsvManager.MARKS_CSV_HEADER,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.textPrimary
                    )
                }
            }

            Text(
                text = "• Matches students in ${uiState.activeSchool.name} by Adm No. (or Class + Section + Roll No.).\n" +
                    "• Enter AB for absent; blank cells keep existing marks unchanged.\n" +
                    "• Download the pre-filled template for Class $activeClass-${uiState.filter.section} to edit in Excel or Google Sheets.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(2.dp))

            GlassButton(
                text = "Choose Marks CSV File",
                onClick = {
                    openCsvLauncher.launch(
                        arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")
                    )
                },
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.UploadFile,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("choose_marks_csv_button")
            )

            GlassButton(
                text = "Save CSV Template ($activeClass-${uiState.filter.section})",
                onClick = { saveTemplateLauncher.launch(suggestedTemplateFileName) },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Download,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_marks_csv_template_button")
            )
        }
    }

    val preview = pendingPreview
    if (preview != null) {
        val hasValid = preview.validMarks.isNotEmpty()
        val hasIssues = preview.issues.isNotEmpty()

        GlassDialog(
            onDismissRequest = viewModel::cancelPendingMarksCsvImport,
            title = "Review Marks CSV Import",
            icon = if (hasValid) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            confirmLabel = if (hasValid) "Import ${preview.validMarks.size} Marks" else "Import",
            onConfirm = viewModel::confirmMarksCsvImport,
            confirmEnabled = hasValid,
            dismissLabel = "Cancel",
            onDismiss = viewModel::cancelPendingMarksCsvImport,
            confirmTestTag = "confirm_marks_csv_import_button",
            dismissTestTag = "cancel_marks_csv_import_button"
        ) {
            StatusMessageBox(
                tone = if (hasValid) StatusMessageTone.SUCCESS else StatusMessageTone.DANGER,
                title = if (hasValid) {
                    "Ready to import ${preview.validMarks.size} mark(s)"
                } else {
                    "No valid marks found in this CSV"
                }
            ) { palette ->
                Text(
                    text = "Matched Students: ${preview.matchedStudentCount}  •  Rows Checked: ${preview.processedRowCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.contentColor
                )
                if (preview.skippedEmptyCells > 0) {
                    Text(
                        text = "${preview.skippedEmptyCells} blank cell(s) ignored (existing marks preserved).",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.contentColor
                    )
                }
            }

            if (hasIssues) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    title = "${preview.issues.size} Warning(s) — skipped automatically",
                    cornerRadius = 10.dp,
                    contentPadding = 10.dp
                ) { warningPalette ->
                    preview.issues.take(8).forEach { issue ->
                        Text(
                            text = "• ${issue.summary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = warningPalette.contentColor
                        )
                    }
                    if (preview.issues.size > 8) {
                        Text(
                            text = "… and ${preview.issues.size - 8} more warning(s).",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = warningPalette.titleColor
                        )
                    }
                }
            }
        }
    }
}
