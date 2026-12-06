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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BulkImportExecutionReport
import com.example.domain.BulkImportPreviewRow
import com.example.domain.BulkStudentImportEngine
import com.example.domain.ImportRowAction
import com.example.domain.ImportRowEditableValues
import com.example.domain.ParsedTabularFile
import com.example.domain.SchoolPlanEngine
import com.example.domain.StudentImportField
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
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.util.PdfExportHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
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
    var editedOverrides by remember { mutableStateOf<Map<Int, ImportRowEditableValues>>(emptyMap()) }
    var skippedRowNumbers by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var editingRow by remember { mutableStateOf<BulkImportPreviewRow?>(null) }
    var executionReport by remember { mutableStateOf<BulkImportExecutionReport?>(null) }
    var filterProblemsOnly by remember { mutableStateOf(false) }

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
        viewModel.parseStudentImportFileUri(uri, displayName) { res ->
            res.onSuccess { parsed ->
                parsedFile = parsed
                columnMapping = BulkStudentImportEngine.autoMapColumns(parsed.headers)
                editedOverrides = emptyMap()
                skippedRowNumbers = emptySet()
            }.onFailure { err ->
                parseError = err.message ?: "Could not read file."
            }
        }
    }

    val sampleSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(BulkStudentImportEngine.buildSampleCsv().toByteArray(Charsets.UTF_8))
            }
            viewModel.emitMessage(p10Label(hi, "सैंपल CSV फ़ाइल सहेजी गई।", "Sample CSV file saved."))
        }.onFailure {
            viewModel.emitMessage(it.message ?: "Could not save sample CSV.")
        }
    }

    val previewSummary = remember(
        parsedFile,
        columnMapping,
        validClassNames,
        existingInSession,
        updateMatchingAdmNo,
        editedOverrides,
        skippedRowNumbers
    ) {
        val pf = parsedFile ?: return@remember null
        BulkStudentImportEngine.validateAndPreviewRows(
            rawRows = pf.rows,
            mapping = columnMapping,
            validClassNames = validClassNames,
            existingStudentsInSession = existingInSession,
            updateMatchingAdmNo = updateMatchingAdmNo,
            editedOverrides = editedOverrides,
            skippedRowNumbers = skippedRowNumbers
        )
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase14_bulk_import_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(hi, "बल्क छात्र इम्पोर्ट", "Bulk Student Import"),
                subtitle = "${activeSchool.name} • $session (CSV / Excel .xlsx)",
                onNavigationClick = onBack,
                backTestTag = "phase14_import_back_btn",
                applyStatusBarInsets = false
            ) {
                BilingualLanguageToggleChip(
                    isHindi = hi,
                    onToggle = { viewModel.toggleHindiLabels() }
                )
            }

            if (!uiState.canUseBulkStudentImport) {
                BoxNoAccessSessionPromotion(
                    message = p10Label(
                        hi,
                        "बल्क छात्र इम्पोर्ट केवल संस्था के स्वामी (Owner) के लिए उपलब्ध है।",
                        "Bulk Student Import is available only to the Owner."
                    )
                )
                return@GlassBackdropCanvas
            }

            val bottomClearance = maxOf(0.dp, com.example.ui.designsystem.LocalFloatingBottomBarClearance.current)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    end = spacing.lg,
                    top = spacing.md,
                    bottom = spacing.md + bottomClearance
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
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
                                "1. सैंपल CSV डाउनलोड करें और Excel/Sheets में छात्र भरें (हिन्दी या अंग्रेज़ी हेडर दोनों चलेंगे)।\n2. 'फ़ाइल चुनें' दबाएँ → कॉलम मिलाएँ → त्रुटियाँ ठीक करें या पंक्ति छोड़ें → इम्पोर्ट करें।\n3. मोबाइल नंबर अपने-आप +91 रूप में सही हो जाते हैं। मौजूदा छात्र तब तक नहीं बदलते जब तक आप 'मैचिंग प्रवेश संख्या अपडेट करें' चालू न करें।",
                                "1. Download Sample CSV and fill students in Excel/Sheets (Hindi & English headers supported).\n2. Tap 'Choose File' (.csv or .xlsx) → verify column mapping → fix or skip problem rows → Import.\n3. Mobile numbers auto-normalise to +91. Existing students are never overwritten unless you enable 'Update matching admission numbers'."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                if (parseError != null) {
                    item(key = "parse_error") {
                        GlassCard(
                            intensity = GlassIntensity.Regular,
                            tintOverride = colors.negativeAmountContainer,
                            borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = parseError!!,
                                color = colors.negativeAmount,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                val rep = executionReport
                if (rep != null) {
                    item(key = "execution_report") {
                        KeyNumberSummaryCard(
                            title = p10Label(hi, "इम्पोर्ट रिपोर्ट तैयार", "Import Result Report"),
                            keyValue = "+${rep.addedCount} added",
                            leadingIcon = Icons.Default.CheckCircle,
                            details = listOf(
                                SummaryDetailMetric("Updated", rep.updatedCount.toString()),
                                SummaryDetailMetric("Skipped", rep.skippedCount.toString()),
                                SummaryDetailMetric("Errors", rep.errorCount.toString())
                            ),
                            extraContent = {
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
                                                    }.onFailure { viewModel.emitMessage(it.message ?: "PDF error") }
                                                }
                                            }
                                        )
                                    )
                                )
                            }
                        )
                    }
                }

                val pf = parsedFile
                val summary = previewSummary
                if (pf != null && summary != null) {
                    item(key = "column_mapping") {
                        CollapsibleGlassSection(
                            title = "${pf.fileName} (${pf.format} • ${pf.rows.size} ${p10Label(hi, "पंक्तियाँ", "rows")})",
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

                    item(key = "preview_summary") {
                        KeyNumberSummaryCard(
                            title = p10Label(hi, "पूर्वावलोकन सारांश", "Preview Summary"),
                            keyValue = "${summary.addCount + summary.updateCount} ready",
                            details = listOf(
                                SummaryDetailMetric("Add", summary.addCount.toString()),
                                SummaryDetailMetric("Update", summary.updateCount.toString()),
                                SummaryDetailMetric("Skip", summary.skipCount.toString()),
                                SummaryDetailMetric("Errors", summary.errorCount.toString())
                            ),
                            extraContent = {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GlassChip(
                                        label = "${p10Label(hi, "सभी", "All")} (${summary.rows.size})",
                                        selected = !filterProblemsOnly,
                                        onClick = { filterProblemsOnly = false }
                                    )
                                    GlassChip(
                                        label = "${p10Label(hi, "समस्याएँ", "Problems")} (${summary.errorCount})",
                                        selected = filterProblemsOnly,
                                        isWarning = summary.errorCount > 0,
                                        onClick = { filterProblemsOnly = true }
                                    )
                                }
                                GlassButton(
                                    text = p10Label(
                                        hi,
                                        "${summary.addCount + summary.updateCount} वैध छात्र इम्पोर्ट करें",
                                        "Import ${summary.addCount + summary.updateCount} Valid Student(s)"
                                    ),
                                    onClick = {
                                        viewModel.commitBulkStudentImportRows(
                                            session = session,
                                            fileName = pf.fileName,
                                            previewRows = summary.rows,
                                            updateMatchingEnabled = updateMatchingAdmNo
                                        ) { res ->
                                            res.onSuccess { r ->
                                                executionReport = r
                                                parsedFile = null
                                            }
                                        }
                                    },
                                    enabled = (summary.addCount + summary.updateCount) > 0 && importLimitEval.allowed,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("phase14_commit_import_btn")
                                )
                            }
                        )
                    }

                    val rowsToShow = if (filterProblemsOnly) summary.rows.filter { it.action == ImportRowAction.ERROR } else summary.rows
                    itemsIndexed(rowsToShow, key = { _, row -> row.rowNumber }) { index, row ->
                        BulkImportPreviewRowCard(
                            row = row,
                            hi = hi,
                            onEdit = { editingRow = row },
                            onToggleSkip = {
                                skippedRowNumbers = if (row.rowNumber in skippedRowNumbers) {
                                    skippedRowNumbers - row.rowNumber
                                } else {
                                    skippedRowNumbers + row.rowNumber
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
                    itemsIndexed(uiState.bulkImportLogs.take(5), key = { _, log -> log.id }) { index, log ->
                        val dt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(log.importedAtMs))
                        val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
                            authorUid = log.actorUid,
                            storedName = log.actorName,
                            deletedUserUids = uiState.deletedUserUids
                        )
                        GlassListItem(
                            headline = log.fileName,
                            supportingText = "${log.session} • +${log.addedCount} added, ${log.updatedCount} updated, ${log.skippedCount} skipped, ${log.errorCount} errors\n$dt • $actorLabel",
                            leadingIcon = AppIcons.BulkImport,
                            modifier = Modifier.calmEnterOnce(index)
                        )
                    }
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
        var mobile by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.mobile) }
        var father by remember(editTarget.rowNumber) { mutableStateOf(editTarget.values.fatherName) }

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
                        mobile = mobile.trim()
                    )
                )
                skippedRowNumbers = skippedRowNumbers - editTarget.rowNumber
                editingRow = null
            },
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            onDismiss = { editingRow = null }
        ) {
            GlassTextField(value = name, onValueChange = { name = it }, label = "Student Name", singleLine = true)
            GlassTextField(value = cls, onValueChange = { cls = it }, label = "Class (${validClassNames.take(5).joinToString("/")})", singleLine = true)
            GlassTextField(value = sec, onValueChange = { sec = it.uppercase(Locale.US) }, label = "Section", singleLine = true)
            GlassTextField(value = adm, onValueChange = { adm = it }, label = "Admission No.", singleLine = true)
            GlassTextField(value = father, onValueChange = { father = it }, label = "Father Name", singleLine = true)
            GlassTextField(value = mobile, onValueChange = { mobile = it }, label = "Guardian Mobile", singleLine = true)
        }
    }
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

@Composable
private fun BulkImportPreviewRowCard(
    row: BulkImportPreviewRow,
    hi: Boolean,
    onEdit: () -> Unit,
    onToggleSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val tint = when (row.action) {
        ImportRowAction.ERROR -> colors.negativeAmountContainer
        ImportRowAction.UPDATE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        ImportRowAction.SKIP -> null
        ImportRowAction.ADD -> null
    }
    GlassCard(
        modifier = modifier,
        intensity = GlassIntensity.Subtle,
        tintOverride = tint,
        borderOverride = if (row.action == ImportRowAction.ERROR) {
            BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
        } else null
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            AdaptiveTitleText(
                text = "#${row.rowNumber} ${row.values.name.ifBlank { "(No name)" }} • ${row.values.className}-${row.values.section}",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = row.action.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (row.action == ImportRowAction.ERROR) colors.negativeAmount else colors.primaryAccent
            )
        }
        Text(
            text = "Adm: ${row.values.admNo.ifBlank { "Auto" }} • Mobile: ${row.normalizedMobile.ifBlank { row.values.mobile.ifBlank { "—" } }}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        row.problems.forEach { p ->
            Text("• ${p.message}", color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
        }
        if (row.action == ImportRowAction.UPDATE && row.updateDiffs.isNotEmpty()) {
            Text(
                text = "${p10Label(hi, "बदलाव", "Changes")}: " + row.updateDiffs.joinToString("; ") { "${it.fieldLabel}: ${it.oldValue} → ${it.newValue}" },
                style = MaterialTheme.typography.bodySmall,
                color = colors.primaryAccent
            )
        }
        AdaptiveActionRow(
            actions = listOf(
                AdaptiveActionItem(
                    id = "edit_${row.rowNumber}",
                    label = p10Label(hi, "सुधारें", "Fix"),
                    icon = Icons.Default.Edit,
                    variant = GlassButtonVariant.Text,
                    onClick = onEdit
                ),
                AdaptiveActionItem(
                    id = "skip_${row.rowNumber}",
                    label = if (row.isSkippedByUser) p10Label(hi, "शामिल करें", "Include") else p10Label(hi, "छोड़ें", "Skip"),
                    variant = GlassButtonVariant.Text,
                    onClick = onToggleSkip
                )
            )
        )
    }
}
