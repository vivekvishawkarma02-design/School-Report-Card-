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

    val isHindi = uiState.phase10HindiLabels
    val activeClass = uiState.effectiveClassName
    val suggestedTemplateFileName =
        "Marks_Template_Class_${activeClass}_${uiState.filter.section}_${uiState.filter.session}.csv"

    if (showSetupDialog && pendingPreview == null) {
        GlassDialog(
            onDismissRequest = onDismissSetupDialog,
            title = p10Label(isHindi, "CSV से अंक आयात करें", "Import Marks from CSV"),
            icon = Icons.Default.UploadFile,
            confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
            onConfirm = onDismissSetupDialog,
            dismissLabel = null,
            onDismiss = null,
            confirmTestTag = "close_marks_csv_setup_button"
        ) {
            val colors = AppTheme.colors
            Text(
                text = p10Fmt(
                    isHindi,
                    "सत्र {0} के टर्म-I व टर्म-II अंक (IA 10 / UT 30 / परीक्षा 60) एक साथ आयात करें।",
                    "Bulk-import Term-I & Term-II marks (IA 10 / UT 30 / Exam 60) for session {0}.",
                    uiState.filter.session
                ),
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
                        text = p10Label(isHindi, "मानक CSV कॉलम", "Standardized CSV Columns"),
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
                text = p10Fmt(
                    isHindi,
                    "• {0} में छात्रों को प्रवेश संख्या (या कक्षा + सेक्शन + रोल नं.) से मिलाया जाता है।\n" +
                        "• अनुपस्थिति के लिए AB लिखें; खाली सेल पुराने अंक नहीं बदलते।\n" +
                        "• Excel या Google Sheets में भरने के लिए कक्षा {1}-{2} का तैयार टेम्पलेट डाउनलोड करें।",
                    "• Matches students in {0} by Adm No. (or Class + Section + Roll No.).\n" +
                        "• Enter AB for absent; blank cells keep existing marks unchanged.\n" +
                        "• Download the pre-filled template for Class {1}-{2} to edit in Excel or Google Sheets.",
                    uiState.activeSchool.name,
                    activeClass,
                    uiState.filter.section
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(2.dp))

            GlassButton(
                text = p10Label(isHindi, "अंक CSV फ़ाइल चुनें", "Choose Marks CSV File"),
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
                text = p10Fmt(isHindi, "CSV टेम्पलेट सेव करें ({0}-{1})", "Save CSV Template ({0}-{1})", activeClass, uiState.filter.section),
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
            title = p10Label(isHindi, "अंक CSV आयात की जाँच करें", "Review Marks CSV Import"),
            icon = if (hasValid) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            confirmLabel = if (hasValid) {
                p10Fmt(isHindi, "{0} अंक आयात करें", "Import {0} Marks", preview.validMarks.size)
            } else {
                p10Label(isHindi, "आयात करें", "Import")
            },
            onConfirm = viewModel::confirmMarksCsvImport,
            confirmEnabled = hasValid,
            dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
            onDismiss = viewModel::cancelPendingMarksCsvImport,
            confirmTestTag = "confirm_marks_csv_import_button",
            dismissTestTag = "cancel_marks_csv_import_button"
        ) {
            val csvHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
            StatusMessageBox(
                tone = if (hasValid) StatusMessageTone.SUCCESS else StatusMessageTone.DANGER,
                title = if (hasValid) {
                    p10Fmt(csvHi, "{0} अंक आयात करने के लिए तैयार", "Ready to import {0} mark(s)", preview.validMarks.size)
                } else {
                    p10Label(csvHi, "इस CSV में कोई वैध अंक नहीं मिला", "No valid marks found in this CSV")
                }
            ) { palette ->
                Text(
                    text = p10Fmt(csvHi, "मिलान हुए छात्र: {0}  •  जाँची गई पंक्तियाँ: {1}", "Matched Students: {0}  •  Rows Checked: {1}", preview.matchedStudentCount, preview.processedRowCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.contentColor
                )
                if (preview.skippedEmptyCells > 0) {
                    Text(
                        text = p10Fmt(csvHi, "{0} रिक्त सेल अनदेखे किए गए (मौजूदा अंक सुरक्षित)।", "{0} blank cell(s) ignored (existing marks preserved).", preview.skippedEmptyCells),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.contentColor
                    )
                }
            }

            if (hasIssues) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    title = p10Fmt(csvHi, "{0} चेतावनी — स्वतः छोड़ी गईं", "{0} Warning(s) — skipped automatically", preview.issues.size),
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
                            text = p10Fmt(csvHi, "… और {0} अतिरिक्त चेतावनियाँ।", "… and {0} more warning(s).", preview.issues.size - 8),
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
