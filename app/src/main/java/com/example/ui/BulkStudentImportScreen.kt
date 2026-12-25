package com.example.ui

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.BulkImportExecutionReport
import com.example.domain.BulkImportPartialFailureException
import com.example.domain.BulkImportPreviewRow
import com.example.domain.BulkImportProgressState
import com.example.domain.BulkStudentImportEngine
import com.example.domain.ImportRowAction
import com.example.domain.ImportRowActionOverride
import com.example.domain.ImportRowEditableValues
import com.example.domain.ParsedTabularFile
import com.example.domain.SchoolPlanEngine
import com.example.domain.StudentImportField
import com.example.ui.design.OfflineBanner
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIstDateTime
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.LocalFloatingBottomBarClearance
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.util.PdfExportHelper
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkStudentImportScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onOpenSubscriptionScreen: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val activeSchool = uiState.activeSchool
    val session = uiState.filter.session
    val validClassNames = remember(uiState.schoolClasses, activeSchool.id) {
        uiState.schoolClasses.filter { it.schoolId == activeSchool.id }.sortedBy { it.sortOrder }.map { it.name }
    }
    val existingInSession = remember(uiState.allStudents, activeSchool.id, session, uiState.studentDocIdByLongId) {
        uiState.allStudents
            .filter { it.schoolId == activeSchool.id && it.session.equals(session, ignoreCase = true) }
            .map { (uiState.studentDocIdByLongId[it.id] ?: "stu_${it.id}") to it }
    }

    var parsedFile by remember { mutableStateOf<ParsedTabularFile?>(null) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var columnMapping by remember { mutableStateOf<Map<StudentImportField, Int>>(emptyMap()) }
    var updateMatchingAdmNo by remember { mutableStateOf(false) }
    var overwriteExistingNonEmpty by remember { mutableStateOf(false) }
    var editedOverrides by remember { mutableStateOf<Map<Int, ImportRowEditableValues>>(emptyMap()) }
    var skippedRowNumbers by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var rowActionOverrides by remember { mutableStateOf<Map<Int, ImportRowActionOverride>>(emptyMap()) }
    var editingRow by remember { mutableStateOf<BulkImportPreviewRow?>(null) }
    var executionReport by remember { mutableStateOf<BulkImportExecutionReport?>(null) }
    var filterProblemsOnly by remember { mutableStateOf(false) }
    var importProgress by remember { mutableStateOf<BulkImportProgressState?>(null) }
    var isCommitting by remember { mutableStateOf(false) }
    var pendingErrorCsvContent by remember { mutableStateOf<String?>(null) }
    var pendingErrorPdfRows by remember { mutableStateOf<Pair<String, List<BulkImportPreviewRow>>?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val displayName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "students.csv"
        parseError = null
        executionReport = null
        importProgress = null
        viewModel.parseStudentImportFileUri(uri, displayName) { res ->
            res.onSuccess { parsed ->
                parsedFile = parsed
                columnMapping = BulkStudentImportEngine.autoMapColumns(parsed.headers)
                editedOverrides = emptyMap()
                skippedRowNumbers = emptySet()
                rowActionOverrides = emptyMap()
            }.onFailure { err ->
                parseError = err.message ?: "Could not read file."
            }
        }
    }

    val sampleSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = PdfExportHelper.writeTextToUri(context, BulkStudentImportEngine.buildSampleCsv(), uri)
        if (ok) {
            feedback.showSuccess(p10Label(hi, "सैंपल CSV फ़ाइल सहेजी गई।", "Sample CSV file saved."))
        } else {
            feedback.showError(p10Label(hi, "सैंपल CSV सहेजी नहीं जा सकी।", "Could not save sample CSV."))
        }
    }

    val errorCsvSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingErrorCsvContent
        pendingErrorCsvContent = null
        if (uri == null || content == null) return@rememberLauncherForActivityResult
        val ok = PdfExportHelper.writeTextToUri(context, content, uri)
        if (ok) {
            feedback.showSuccess(p10Label(hi, "त्रुटि रिपोर्ट CSV सहेजी गई।", "Error report CSV saved."))
        } else {
            feedback.showError(p10Label(hi, "त्रुटि रिपोर्ट CSV सहेजी नहीं जा सकी।", "Could not save error report CSV."))
        }
    }

    val errorPdfSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val target = pendingErrorPdfRows
        pendingErrorPdfRows = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        viewModel.generateBulkImportErrorReportPdfFile(
            schoolName = activeSchool.name,
            session = session,
            fileName = target.first,
            previewRows = target.second
        ) { pdfRes ->
            pdfRes.onSuccess { file ->
                if (PdfExportHelper.copyFileToUri(context, file, uri)) {
                    feedback.showSuccess(p10Label(hi, "त्रुटि रिपोर्ट PDF सहेजी गई।", "Error report PDF saved."))
                } else {
                    feedback.showError(p10Label(hi, "त्रुटि रिपोर्ट PDF सहेजी नहीं जा सकी।", "Could not save error report PDF."))
                }
            }.onFailure { err ->
                feedback.showError(err.message ?: "PDF error")
            }
        }
    }

    val previewSummary = remember(
        parsedFile,
        columnMapping,
        validClassNames,
        existingInSession,
        updateMatchingAdmNo,
        overwriteExistingNonEmpty,
        editedOverrides,
        skippedRowNumbers,
        rowActionOverrides
    ) {
        val pf = parsedFile ?: return@remember null
        BulkStudentImportEngine.validateAndPreviewRows(
            rawRows = pf.rows,
            mapping = columnMapping,
            validClassNames = validClassNames,
            existingStudentsInSession = existingInSession,
            updateMatchingAdmNo = updateMatchingAdmNo,
            editedOverrides = editedOverrides,
            skippedRowNumbers = skippedRowNumbers,
            rowActionOverrides = rowActionOverrides,
            overwriteExistingNonEmpty = overwriteExistingNonEmpty
        )
    }

    fun launchErrorReportCsvShare(rows: List<BulkImportPreviewRow>) {
        val csv = BulkStudentImportEngine.buildErrorReportCsv(rows)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "Bulk_Import_Error_Report.csv")
        file.writeText(csv, Charsets.UTF_8)
        PdfExportHelper.shareFile(context, file, "text/csv", p10Label(hi, "त्रुटि रिपोर्ट CSV साझा करें", "Share Error Report CSV"))
    }

    fun launchErrorReportPdfShare(fileName: String, rows: List<BulkImportPreviewRow>) {
        viewModel.generateBulkImportErrorReportPdfFile(
            schoolName = activeSchool.name,
            session = session,
            fileName = fileName,
            previewRows = rows
        ) { pdfRes ->
            pdfRes.onSuccess { file ->
                PdfExportHelper.shareFile(context, file, "application/pdf", p10Label(hi, "त्रुटि रिपोर्ट PDF साझा करें", "Share Error Report PDF"))
            }.onFailure { err ->
                feedback.showError(err.message ?: "PDF error")
            }
        }
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase14_bulk_import_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(hi, "बल्क छात्र इम्पोर्ट", "Bulk Student Import"),
                subtitle = "$session • CSV / Excel .xlsx",
                onNavigationClick = onBack,
                backTestTag = "phase14_import_back_btn",
                applyStatusBarInsets = false
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = hi,
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs)
            )

            if (!uiState.canUseBulkStudentImport) {
                BoxNoAccessSessionPromotion(
                    message = p10Label(
                        hi,
                        "बल्क छात्र इम्पोर्ट केवल संस्था स्वामी के लिए उपलब्ध है।",
                        "Bulk Student Import is available only to the Owner."
                    )
                )
                return@GlassBackdropCanvas
            }

            val currentStepIndex = when {
                executionReport != null -> 3
                isCommitting -> 3
                parsedFile != null && previewSummary != null -> 2
                parsedFile != null -> 1
                else -> 0
            }
            val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    end = spacing.lg,
                    top = spacing.md,
                    bottom = scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item(key = "import_stepper_header") {
                    GlassCard(
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.testTag("bulk_import_stepper_card")
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            val steps = listOf(
                                p10Label(hi, "1. फ़ाइल चुनें", "1. Choose File"),
                                p10Label(hi, "2. कॉलम मैप", "2. Map Columns"),
                                p10Label(hi, "3. पूर्वावलोकन", "3. Preview & Fix"),
                                p10Label(hi, "4. इम्पोर्ट", "4. Import")
                            )
                            steps.forEachIndexed { idx, stepLabel ->
                                val tone = when {
                                    idx < currentStepIndex -> StatusTone.SUCCESS
                                    idx == currentStepIndex -> StatusTone.INFO
                                    else -> StatusTone.NEUTRAL
                                }
                                StatusChip(
                                    label = stepLabel,
                                    tone = tone,
                                    isHindi = hi
                                )
                            }
                        }
                    }
                }

                item(key = "import_actions_card") {
                    GlassCard(intensity = GlassIntensity.Prominent) {
                        AdaptiveActionRow(
                            actions = listOf(
                                AdaptiveActionItem(
                                    id = "sample_csv",
                                    label = p10Label(hi, "सैंपल CSV", "Sample CSV"),
                                    icon = Icons.Default.Download,
                                    variant = GlassButtonVariant.Secondary,
                                    testTag = "phase14_download_sample_btn",
                                    onClick = { sampleSaver.launch("Sample_Students_Hindi_English.csv") }
                                ),
                                AdaptiveActionItem(
                                    id = "choose_file",
                                    label = p10Label(hi, "फ़ाइल चुनें", "Choose File"),
                                    icon = Icons.Default.CloudUpload,
                                    variant = GlassButtonVariant.Primary,
                                    testTag = "phase14_choose_import_file_btn",
                                    onClick = {
                                        filePicker.launch(
                                            arrayOf(
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "text/plain",
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "*/*"
                                            )
                                        )
                                    }
                                )
                            )
                        )
                    }
                }

                item(key = "import_guide") {
                    CollapsibleGlassSection(
                        title = p10Label(hi, "कैसे इम्पोर्ट करें (CSV या Excel .xlsx)", "How to import (CSV or Excel .xlsx)"),
                        leadingIcon = AppIcons.BulkImport,
                        initiallyExpanded = parsedFile == null
                    ) {
                        Text(
                            text = p10Label(
                                hi,
                                "1. सैंपल CSV डाउनलोड करें और Excel/Sheets में छात्र भरें (हिन्दी या अंग्रेज़ी हेडर, कॉमा/सेमीकोलन/टैब और UTF-8/Excel एन्कोडिंग अपने-आप पहचाने जाते हैं)।\n2. 'फ़ाइल चुनें' दबाएँ → कॉलम मिलाएँ → पंक्ति स्तर पर जोड़ें/अपडेट/छोड़ें चुनें या त्रुटियाँ ठीक करें।\n3. नाम + पिता + जन्मतिथि मेल खाने पर पीली चेतावनी दिखेगी पर बिना प्रवेश संख्या मेल खाए पुराना डेटा कभी नहीं बदलेगा।",
                                "1. Download Sample CSV and fill students in Excel/Sheets (Hindi & English headers, comma/semicolon/tab delimiters & UTF-8/Windows-1252 encoding auto-detected).\n2. Tap 'Choose File' (.csv or .xlsx) → verify mapping → choose Add/Update/Skip per row or fix issues.\n3. Matching Name + Father + DOB shows a yellow warning; existing records are never overwritten unless Update is enabled."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                val prog = importProgress
                if (isCommitting && prog != null) {
                    item(key = "commit_progress") {
                        GlassCard(
                            intensity = GlassIntensity.Prominent,
                            modifier = Modifier.testTag("phase14_import_progress")
                        ) {
                            Text(
                                text = p10Label(
                                    hi,
                                    "छात्र सहेजे जा रहे हैं: ${prog.completedRows} / ${prog.totalRows} (बैच ${prog.currentBatch}/${prog.totalBatches})",
                                    "Saving students: ${prog.completedRows} / ${prog.totalRows} (Batch ${prog.currentBatch}/${prog.totalBatches})"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            LinearProgressIndicator(
                                progress = {
                                    if (prog.totalRows > 0) (prog.completedRows.toFloat() / prog.totalRows.toFloat()).coerceIn(0f, 1f)
                                    else 1f
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (parseError != null) {
                    item(key = "parse_error") {
                        parseError?.let { err ->
                            GlassCard(
                                intensity = GlassIntensity.Regular,
                                tintOverride = colors.negativeAmountContainer,
                                borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = err,
                                    color = colors.negativeAmount,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                val rep = executionReport
                if (rep != null) {
                    item(key = "execution_report") {
                        KeyNumberSummaryCard(
                            title = if (rep.hasChunkFailures) {
                                p10Label(hi, "इम्पोर्ट आंशिक रूप से पूरा (त्रुटि के साथ)", "Import Completed With Batch Failures")
                            } else {
                                p10Label(hi, "इम्पोर्ट रिपोर्ट तैयार", "Import Result Report")
                            },
                            keyValue = p10Label(hi, "+${rep.addedCount} जोड़े गए", "+${rep.addedCount} added"),
                            leadingIcon = if (rep.hasChunkFailures) Icons.Default.Warning else Icons.Default.CheckCircle,
                            details = buildList {
                                add(SummaryDetailMetric(p10Label(hi, "अपडेट", "Updated"), rep.updatedCount.toString()))
                                add(SummaryDetailMetric(p10Label(hi, "छोड़े", "Skipped"), rep.skippedCount.toString()))
                                add(SummaryDetailMetric(p10Label(hi, "त्रुटियाँ", "Errors"), rep.errorCount.toString()))
                                if (rep.hasChunkFailures) {
                                    add(SummaryDetailMetric(p10Label(hi, "विफल", "Failed"), rep.failedRowNumbers.size.toString()))
                                }
                            },
                            extraContent = {
                                if (rep.hasChunkFailures) {
                                    GlassCard(
                                        intensity = GlassIntensity.Subtle,
                                        tintOverride = colors.negativeAmountContainer,
                                        borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "${rep.failedRowNumbers.size} पंक्तियाँ बैच सहेजने में विफल रहीं${rep.chunkErrorMessage?.let { ": $it" }.orEmpty()}",
                                                "${rep.failedRowNumbers.size} row(s) failed while committing batches${rep.chunkErrorMessage?.let { ": $it" }.orEmpty()}"
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.negativeAmount
                                        )
                                        GlassButton(
                                            text = p10Label(
                                                hi,
                                                "केवल विफल ${rep.failedRowNumbers.size} पंक्तियाँ पुनः प्रयास करें",
                                                "Retry failed rows only (${rep.failedRowNumbers.size})"
                                            ),
                                            leadingIcon = Icons.Default.Refresh,
                                            variant = GlassButtonVariant.Primary,
                                            enabled = !isCommitting,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("phase14_retry_failed_import_btn"),
                                            onClick = {
                                                isCommitting = true
                                                importProgress = BulkImportProgressState(0, rep.failedRowNumbers.size, 1, 1)
                                                viewModel.commitBulkStudentImportRows(
                                                    session = rep.session,
                                                    fileName = rep.fileName,
                                                    previewRows = rep.rows,
                                                    updateMatchingEnabled = rep.updateMatchingEnabled,
                                                    overwriteExistingNonEmpty = overwriteExistingNonEmpty,
                                                    onlyRowNumbers = rep.failedRowNumbers,
                                                    onProgress = { p -> importProgress = p }
                                                ) { retryRes ->
                                                    isCommitting = false
                                                    importProgress = null
                                                    retryRes.onSuccess { retryRep ->
                                                        executionReport = mergeRetryExecutionReport(rep, retryRep)
                                                    }.onFailure { err ->
                                                        if (err is BulkImportPartialFailureException) {
                                                            executionReport = mergeRetryExecutionReport(rep, err.report)
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                                AdaptiveActionRow(
                                    actions = listOf(
                                        AdaptiveActionItem(
                                            id = "csv",
                                            label = "CSV",
                                            icon = Icons.Default.Share,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = {
                                                val csv = BulkStudentImportEngine.buildImportResultCsv(rep)
                                                val dir = File(context.cacheDir, "reports").apply { mkdirs() }
                                                val file = File(dir, "Bulk_Import_Report.csv")
                                                file.writeText(csv, Charsets.UTF_8)
                                                PdfExportHelper.shareFile(context, file, "text/csv", "Share Import Report CSV")
                                            }
                                        ),
                                        AdaptiveActionItem(
                                            id = "pdf",
                                            label = p10Label(hi, "PDF रिपोर्ट", "PDF Report"),
                                            icon = Icons.Default.PictureAsPdf,
                                            variant = GlassButtonVariant.Primary,
                                            onClick = {
                                                viewModel.generateBulkImportReportPdfFile(rep) { pdfRes ->
                                                    pdfRes.onSuccess { file ->
                                                        PdfExportHelper.shareFile(context, file, "application/pdf", "Share Import Report PDF")
                                                    }.onFailure { feedback.showError(it.message ?: "PDF error") }
                                                }
                                            }
                                        )
                                    )
                                )
                                if (rep.rows.any { it.problems.isNotEmpty() }) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GlassButton(
                                            text = p10Label(hi, "त्रुटि CSV सहेजें", "Save Error CSV"),
                                            leadingIcon = Icons.Default.Download,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = {
                                                pendingErrorCsvContent = BulkStudentImportEngine.buildErrorReportCsv(rep.rows)
                                                errorCsvSaver.launch("Bulk_Import_Errors.csv")
                                            }
                                        )
                                        GlassButton(
                                            text = p10Label(hi, "त्रुटि PDF साझा करें", "Share Error PDF"),
                                            leadingIcon = Icons.Default.PictureAsPdf,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = { launchErrorReportPdfShare(rep.fileName, rep.rows) }
                                        )
                                    }
                                }
                            }
                        )
                    }
                }

                val pf = parsedFile
                val summary = previewSummary
                if (pf != null && summary != null) {
                    val delimLabel = when (pf.detectedDelimiter) {
                        ';' -> ";"
                        '\t' -> "TAB"
                        else -> ","
                    }
                    item(key = "column_mapping") {
                        CollapsibleGlassSection(
                            title = "${pf.fileName} (${pf.format} • ${pf.detectedEncoding} • '$delimLabel' • ${pf.rows.size} ${p10Label(hi, "पंक्तियाँ", "rows")})",
                            subtitle = p10Label(hi, "कॉलम मैपिंग (बदलने के लिए टैप करें)", "Column Mapping (tap to adjust)"),
                            initiallyExpanded = true
                        ) {
                            StudentImportField.entries.forEach { field ->
                                ColumnMappingDropdownRow(
                                    field = field,
                                    hi = hi,
                                    headers = pf.headers,
                                    selectedIndex = columnMapping[field],
                                    onSelect = { newIdx ->
                                        val next = columnMapping.toMutableMap()
                                        if (newIdx == null) next.remove(field) else next[field] = newIdx
                                        columnMapping = next
                                    }
                                )
                            }
                            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p10Label(hi, "मैचिंग प्रवेश संख्या अपडेट करें", "Update matching admission numbers"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "चालू करने पर बदलावों का पूर्वावलोकन दिखेगा; बंद रखने पर पुराने छात्र सुरक्षित रहेंगे।",
                                            "Off by default so existing students are never overwritten. Turn on to preview changes."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Switch(
                                    checked = updateMatchingAdmNo,
                                    onCheckedChange = { updateMatchingAdmNo = it },
                                    modifier = Modifier.testTag("phase14_update_matching_switch")
                                )
                            }
                            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p10Label(hi, "पहले से भरे फ़ील्ड ओवरराइट करें", "Overwrite existing non-empty fields"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "बंद (सुरक्षित): केवल खाली फ़ील्ड भरता है। चालू: शीट के नए मान पुराने भरे मानों को बदल देंगे।",
                                            "Off by default (safe): fills blank fields only. Turn on to replace already-filled fields."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Switch(
                                    checked = overwriteExistingNonEmpty,
                                    onCheckedChange = { overwriteExistingNonEmpty = it },
                                    modifier = Modifier.testTag("phase14_overwrite_non_empty_switch")
                                )
                            }
                        }
                    }

                    val importLimitEval = SchoolPlanEngine.evaluateBulkImportLimit(
                        planStatus = uiState.orgPlanStatus,
                        addRowsCount = summary.addCount,
                        updateRowsCount = summary.updateCount
                    )
                    if (importLimitEval.rowsOverLimit > 0) {
                        item(key = "bulk_import_limit_preview") {
                            BulkImportPlanLimitPreviewBanner(
                                evaluation = importLimitEval,
                                isOwner = uiState.isOwner,
                                isHindi = hi,
                                onUpgradeClick = onOpenSubscriptionScreen
                            )
                        }
                    }

                    val problemRowsCount = summary.rows.count { it.problems.isNotEmpty() }
                    item(key = "preview_summary") {
                        KeyNumberSummaryCard(
                            title = p10Label(hi, "पूर्वावलोकन सारांश", "Preview Summary"),
                            keyValue = p10Label(hi, "${summary.addCount + summary.updateCount} तैयार", "${summary.addCount + summary.updateCount} ready"),
                            details = buildList {
                                add(SummaryDetailMetric(p10Label(hi, "जोड़ें", "Add"), summary.addCount.toString()))
                                add(SummaryDetailMetric(p10Label(hi, "अपडेट", "Update"), summary.updateCount.toString()))
                                add(SummaryDetailMetric(p10Label(hi, "छोड़ें", "Skip"), summary.skipCount.toString()))
                                add(SummaryDetailMetric(p10Label(hi, "चेतावनी", "Warn"), summary.warningCount.toString()))
                                add(SummaryDetailMetric(p10Label(hi, "त्रुटि", "Errors"), summary.errorCount.toString()))
                            },
                            extraContent = {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GlassChip(
                                        label = "${p10Label(hi, "सभी", "All")} (${summary.rows.size})",
                                        selected = !filterProblemsOnly,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        onClick = { filterProblemsOnly = false }
                                    )
                                    GlassChip(
                                        label = "${p10Label(hi, "समस्याएँ / चेतावनियाँ", "Problems")} ($problemRowsCount)",
                                        selected = filterProblemsOnly,
                                        isWarning = problemRowsCount > 0,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        onClick = { filterProblemsOnly = true }
                                    )
                                }
                                if (problemRowsCount > 0) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GlassButton(
                                            text = p10Label(hi, "त्रुटि CSV सहेजें", "Save Error CSV"),
                                            leadingIcon = Icons.Default.Download,
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier.testTag("phase14_error_csv_save_btn"),
                                            onClick = {
                                                pendingErrorCsvContent = BulkStudentImportEngine.buildErrorReportCsv(summary.rows)
                                                errorCsvSaver.launch("Bulk_Import_Errors.csv")
                                            }
                                        )
                                        GlassButton(
                                            text = p10Label(hi, "CSV साझा करें", "Share CSV"),
                                            leadingIcon = Icons.Default.Share,
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier.testTag("phase14_error_csv_share_btn"),
                                            onClick = { launchErrorReportCsvShare(summary.rows) }
                                        )
                                        GlassButton(
                                            text = p10Label(hi, "त्रुटि PDF सहेजें", "Save Error PDF"),
                                            leadingIcon = Icons.Default.PictureAsPdf,
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier.testTag("phase14_error_pdf_save_btn"),
                                            onClick = {
                                                pendingErrorPdfRows = pf.fileName to summary.rows
                                                errorPdfSaver.launch("Bulk_Import_Errors.pdf")
                                            }
                                        )
                                        GlassButton(
                                            text = p10Label(hi, "PDF साझा करें", "Share PDF"),
                                            leadingIcon = Icons.Default.Share,
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier.testTag("phase14_error_pdf_share_btn"),
                                            onClick = { launchErrorReportPdfShare(pf.fileName, summary.rows) }
                                        )
                                    }
                                }
                                GlassButton(
                                    text = p10Label(
                                        hi,
                                        "${summary.addCount + summary.updateCount} वैध छात्र इम्पोर्ट करें",
                                        "Import ${summary.addCount + summary.updateCount} Valid Student(s)"
                                    ),
                                    onClick = {
                                        val totalActionable = summary.addCount + summary.updateCount
                                        isCommitting = true
                                        importProgress = BulkImportProgressState(
                                            completedRows = 0,
                                            totalRows = totalActionable,
                                            currentBatch = 1,
                                            totalBatches = ((totalActionable + 199) / 200).coerceAtLeast(1)
                                        )
                                        viewModel.commitBulkStudentImportRows(
                                            session = session,
                                            fileName = pf.fileName,
                                            previewRows = summary.rows,
                                            updateMatchingEnabled = updateMatchingAdmNo,
                                            overwriteExistingNonEmpty = overwriteExistingNonEmpty,
                                            onProgress = { prog -> importProgress = prog }
                                        ) { res ->
                                            isCommitting = false
                                            importProgress = null
                                            res.onSuccess { r ->
                                                executionReport = r
                                                parsedFile = null
                                            }.onFailure { err ->
                                                if (err is BulkImportPartialFailureException) {
                                                    executionReport = err.report
                                                    parsedFile = null
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isCommitting && (summary.addCount + summary.updateCount) > 0 && importLimitEval.allowed,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("phase14_commit_import_btn")
                                )
                            }
                        )
                    }

                    val rowsToShow = if (filterProblemsOnly) summary.rows.filter { it.problems.isNotEmpty() } else summary.rows
                    itemsIndexed(rowsToShow, key = { _, row -> row.rowNumber }) { index, row ->
                        BulkImportPreviewRowCard(
                            row = row,
                            hi = hi,
                            onEdit = { editingRow = row },
                            onSelectActionOverride = { chosen ->
                                rowActionOverrides = rowActionOverrides + (row.rowNumber to chosen)
                                skippedRowNumbers = if (chosen == ImportRowActionOverride.SKIP) {
                                    skippedRowNumbers + row.rowNumber
                                } else {
                                    skippedRowNumbers - row.rowNumber
                                }
                            },
                            modifier = Modifier.calmEnterOnce(index)
                        )
                    }
                }

                if (uiState.bulkImportLogs.isNotEmpty()) {
                    item(key = "recent_imports_header") {
                        SectionHeader(
                            title = p10Label(hi, "पिछले इम्पोर्ट", "Recent Bulk Imports"),
                            leadingIcon = AppIcons.BulkImport
                        )
                    }
                    itemsIndexed(uiState.bulkImportLogs, key = { _, log -> log.id }) { index, log ->
                        val dt = formatIstDateTime(log.importedAtMs, hi)
                        val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
                            authorUid = log.actorUid,
                            storedName = log.actorName,
                            deletedUserUids = uiState.deletedUserUids
                        )
                        val countSummary = if (hi) {
                            "${log.session} • +${log.addedCount} जोड़े, ${log.updatedCount} अपडेट, ${log.skippedCount} छोड़े, ${log.errorCount} त्रुटि"
                        } else {
                            "${log.session} • +${log.addedCount} added, ${log.updatedCount} updated, ${log.skippedCount} skipped, ${log.errorCount} errors"
                        }
                        GlassListItem(
                            headline = log.fileName,
                            supportingText = "$countSummary\n$dt • $actorLabel",
                            leadingIcon = AppIcons.BulkImport,
                            modifier = Modifier.calmEnterOnce(index)
                        )
                    }
                    val importFooterDecision = com.example.data.cloud.CollectionQueryLimits.evaluateHistoryFooter(
                        liveItemCount = uiState.bulkImportLogs.size,
                        displayedItemCount = uiState.bulkImportLogs.size,
                        pageSize = com.example.data.cloud.CollectionQueryLimits.BULK_IMPORT_LOG_PAGE_SIZE,
                        hasMoreFromServer = uiState.hasMoreBulkImportLogs,
                        pagesLoaded = uiState.bulkImportLogsPagesLoaded,
                        exhausted = uiState.bulkImportLogsExhausted
                    )
                    historyPaginationFooterItem(
                        key = "bulk_import_logs_footer",
                        shownCount = uiState.bulkImportLogs.size,
                        decision = importFooterDecision,
                        isLoadingMore = uiState.isLoadingMoreBulkImportLogs,
                        isOnline = uiState.isOnline,
                        isHindi = hi,
                        onLoadOlder = { viewModel.loadMoreBulkImportLogs() },
                        testTagPrefix = "bulk_import_logs"
                    )
                }
            }
        }
    }

    val editTarget = editingRow
    if (editTarget != null) {
        var name by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.name) }
        var cls by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.className) }
        var sec by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.section) }
        var adm by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.admNo) }
        var father by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.fatherName) }
        var dob by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.dob) }
        var mobile by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.mobile) }

        GlassDialog(
            onDismissRequest = { editingRow = null },
            title = "${p10Label(hi, "पंक्ति सुधारें", "Fix Row")} #${editTarget.rowNumber}",
            confirmLabel = p10Label(hi, "सहेजें", "Save"),
            onConfirm = {
                editedOverrides = editedOverrides + (
                    editTarget.rowNumber to editTarget.values.copy(
                        name = name.trim(),
                        className = cls.trim(),
                        section = sec.trim().ifBlank { "A" },
                        admNo = adm.trim(),
                        fatherName = father.trim(),
                        dob = dob.trim(),
                        mobile = mobile.trim()
                    )
                )
                skippedRowNumbers = skippedRowNumbers - editTarget.rowNumber
                if (rowActionOverrides[editTarget.rowNumber] == ImportRowActionOverride.SKIP) {
                    rowActionOverrides = rowActionOverrides - editTarget.rowNumber
                }
                editingRow = null
            },
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            onDismiss = { editingRow = null }
        ) {
            GlassTextField(value = name, onValueChange = { name = it }, label = p10Label(hi, "छात्र का नाम", "Student Name"), singleLine = true)
            GlassTextField(value = cls, onValueChange = { cls = it }, label = "${p10Label(hi, "कक्षा", "Class")} (${validClassNames.take(5).joinToString("/")})", singleLine = true)
            GlassTextField(value = sec, onValueChange = { sec = it.uppercase(Locale.US) }, label = p10Label(hi, "सेक्शन", "Section"), singleLine = true)
            GlassTextField(value = adm, onValueChange = { adm = it }, label = p10Label(hi, "प्रवेश संख्या", "Admission No."), singleLine = true)
            GlassTextField(value = father, onValueChange = { father = it }, label = p10Label(hi, "पिता का नाम", "Father Name"), singleLine = true)
            GlassTextField(value = dob, onValueChange = { dob = it }, label = p10Label(hi, "जन्म तिथि", "Date of Birth"), singleLine = true)
            GlassTextField(value = mobile, onValueChange = { mobile = it }, label = p10Label(hi, "अभिभावक मोबाइल", "Guardian Mobile"), singleLine = true)
        }
    }
}

private fun mergeRetryExecutionReport(
    previous: BulkImportExecutionReport,
    retry: BulkImportExecutionReport
): BulkImportExecutionReport {
    val combinedSaved = previous.savedRowNumbers + retry.savedRowNumbers
    val remainingFailed = retry.failedRowNumbers
    val actionable = previous.rows
    val totalAddedSaved = actionable.count { it.action == ImportRowAction.ADD && it.rowNumber in combinedSaved }
    val totalUpdatedSaved = actionable.count { it.action == ImportRowAction.UPDATE && it.rowNumber in combinedSaved }
    return previous.copy(
        addedCount = totalAddedSaved,
        updatedCount = totalUpdatedSaved,
        importedAtMs = retry.importedAtMs,
        savedRowNumbers = combinedSaved,
        failedRowNumbers = remainingFailed,
        failedChunkCount = retry.failedChunkCount,
        chunkErrorMessage = retry.chunkErrorMessage
    )
}

@Composable
private fun ColumnMappingDropdownRow(
    field: StudentImportField,
    hi: Boolean,
    headers: List<String>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit
) {
    val colors = AppTheme.colors
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = p10Label(hi, field.labelHi, field.labelEn) + if (field.isRequired) " *" else "",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (field.isRequired) FontWeight.Bold else FontWeight.Normal,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Box {
            GlassButton(
                text = selectedIndex?.let { headers.getOrNull(it) } ?: p10Label(hi, "नहीं चुना", "Unmapped"),
                onClick = { expanded = true },
                variant = GlassButtonVariant.Secondary
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(p10Label(hi, "— खाली छोड़ें —", "— Skip / Unmapped —")) },
                    onClick = { onSelect(null); expanded = false }
                )
                headers.forEachIndexed { idx, h ->
                    DropdownMenuItem(
                        text = { Text(h.ifBlank { "Column ${idx + 1}" }) },
                        onClick = { onSelect(idx); expanded = false }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkImportPreviewRowCard(
    row: BulkImportPreviewRow,
    hi: Boolean,
    onEdit: () -> Unit,
    onSelectActionOverride: (ImportRowActionOverride) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val isYellowWarningOnly = !row.hasBlockingErrors && row.hasWarnings && row.action != ImportRowAction.SKIP
    val tint = when {
        row.action == ImportRowAction.ERROR -> colors.negativeAmountContainer
        isYellowWarningOnly -> colors.warningMoneyDueContainer
        row.action == ImportRowAction.UPDATE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        else -> null
    }
    val border = when {
        row.action == ImportRowAction.ERROR -> BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
        isYellowWarningOnly -> BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.55f))
        else -> null
    }
    val badgeTone = when {
        row.action == ImportRowAction.ERROR -> StatusTone.ERROR
        isYellowWarningOnly -> StatusTone.WARNING
        row.action == ImportRowAction.SKIP -> StatusTone.NEUTRAL
        row.action == ImportRowAction.UPDATE -> StatusTone.INFO
        else -> StatusTone.SUCCESS
    }
    val badgeText = when {
        isYellowWarningOnly -> "${row.action.name} • ${p10Label(hi, "चेतावनी", "WARNING")}"
        else -> row.action.name
    }

    GlassCard(
        modifier = modifier,
        intensity = GlassIntensity.Subtle,
        tintOverride = tint,
        borderOverride = border
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            AdaptiveTitleText(
                text = "#${row.rowNumber} ${row.values.name.ifBlank { p10Label(hi, "(नाम नहीं)", "(No name)") }} • ${row.values.className}-${row.values.section}",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            StatusChip(
                label = badgeText,
                tone = badgeTone,
                isHindi = hi
            )
        }
        Text(
            text = "Adm: ${row.values.admNo.ifBlank { "Auto" }} • DOB: ${row.values.dob.ifBlank { "—" }} • Mobile: ${row.normalizedMobile.ifBlank { row.values.mobile.ifBlank { "—" } }}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        row.problems.forEach { p ->
            Text(
                text = "• ${p.message}",
                color = if (p.isBlocking) colors.negativeAmount else colors.warningMoneyDue,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (row.action == ImportRowAction.UPDATE && row.updateDiffs.isNotEmpty()) {
            Text(
                text = "${p10Label(hi, "बदलाव", "Changes")}: " + row.updateDiffs.joinToString("; ") { "${it.fieldLabel}: ${it.oldValue} → ${it.newValue}" },
                style = MaterialTheme.typography.bodySmall,
                color = colors.primaryAccent
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassButton(
                text = p10Label(hi, "सुधारें", "Fix"),
                leadingIcon = Icons.Default.Edit,
                variant = GlassButtonVariant.Text,
                modifier = Modifier.testTag("phase14_row_fix_${row.rowNumber}"),
                onClick = onEdit
            )
            GlassChip(
                label = p10Label(hi, ImportRowActionOverride.AUTO.labelHi, ImportRowActionOverride.AUTO.labelEn),
                selected = row.actionOverride == ImportRowActionOverride.AUTO,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("phase14_row_override_auto_${row.rowNumber}"),
                onClick = { onSelectActionOverride(ImportRowActionOverride.AUTO) }
            )
            GlassChip(
                label = p10Label(hi, ImportRowActionOverride.ADD.labelHi, ImportRowActionOverride.ADD.labelEn),
                selected = row.actionOverride == ImportRowActionOverride.ADD,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("phase14_row_override_add_${row.rowNumber}"),
                onClick = { onSelectActionOverride(ImportRowActionOverride.ADD) }
            )
            if (row.matchedExistingDocId != null) {
                GlassChip(
                    label = p10Label(hi, ImportRowActionOverride.UPDATE.labelHi, ImportRowActionOverride.UPDATE.labelEn),
                    selected = row.actionOverride == ImportRowActionOverride.UPDATE,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("phase14_row_override_update_${row.rowNumber}"),
                    onClick = { onSelectActionOverride(ImportRowActionOverride.UPDATE) }
                )
            }
            GlassChip(
                label = p10Label(hi, ImportRowActionOverride.SKIP.labelHi, ImportRowActionOverride.SKIP.labelEn),
                selected = row.actionOverride == ImportRowActionOverride.SKIP || row.isSkippedByUser,
                isWarning = row.isSkippedByUser,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("phase14_row_override_skip_${row.rowNumber}"),
                onClick = { onSelectActionOverride(ImportRowActionOverride.SKIP) }
            )
        }
    }
}
