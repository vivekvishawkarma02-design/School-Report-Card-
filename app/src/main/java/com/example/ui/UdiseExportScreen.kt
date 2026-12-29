package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.OrgAccessEvaluator
import com.example.domain.UdiseExportColumn
import com.example.domain.UdiseExportEngine
import com.example.domain.UdiseStudentValidationIssue
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.CrashReporter
import com.example.util.PdfExportHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UdiseExportScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onFixStudent: (StudentEntity) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val scope = rememberCoroutineScope()

    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val isPermitted = (uiState.isOwner || uiState.canEditStudentRegister || uiState.canEdit(AppModule.STUDENTS)) &&
        (uiState.activeOrg == null || OrgAccessEvaluator.canAccessSchool(uiState.accessProfile, activeSchoolDocId))

    LaunchedEffect(activeSchoolDocId, isPermitted) {
        if (isPermitted && activeSchoolDocId.isNotBlank()) {
            viewModel?.ensureAllStudentInfoLoadedForSchool(activeSchoolDocId)
        }
    }

    var selectedClassFilter by remember { mutableStateOf<String?>(null) }
    var includeLeftStudents by remember { mutableStateOf(false) }
    var selectedColumns by remember { mutableStateOf(UdiseExportEngine.defaultSelectedColumns()) }
    var showAadhaarDpdpDialog by remember { mutableStateOf(false) }
    var showAllIssues by remember { mutableStateOf(false) }
    var showColumnsEditor by remember { mutableStateOf(true) }
    var pendingSaveCsvContent by remember { mutableStateOf<String?>(null) }
    var pendingSaveStudentCount by remember { mutableStateOf(0) }
    var activeExportJob by remember { mutableStateOf<Job?>(null) }

    val availableClasses = remember(uiState.schoolClasses, activeSchool.id) {
        uiState.schoolClasses
            .filter { it.schoolId == activeSchool.id }
            .sortedBy { it.sortOrder }
            .map { it.name }
            .distinct()
    }

    val allStudentsWithDocIds = remember(uiState.allStudents, uiState.studentDocIdByLongId) {
        uiState.allStudents.map { st ->
            (uiState.studentDocIdByLongId[st.id] ?: st.id.toString()) to st
        }
    }

    val scopedStudents = remember(
        allStudentsWithDocIds,
        activeSchool.id,
        session,
        selectedClassFilter,
        includeLeftStudents
    ) {
        UdiseExportEngine.filterStudentsForExport(
            studentsWithDocIds = allStudentsWithDocIds,
            schoolId = activeSchool.id,
            session = session,
            selectedClass = selectedClassFilter,
            includeLeftStudents = includeLeftStudents
        )
    }

    val validationReport = remember(scopedStudents, uiState.studentInfoByDocId) {
        UdiseExportEngine.validateForUdiseExport(
            studentsWithDocIds = scopedStudents,
            infoByStudentDocId = uiState.studentInfoByDocId
        )
    }

    val includeAadhaarLast4 = UdiseExportColumn.AADHAAR_LAST_4 in selectedColumns
    val orderedSelectedColumns = remember(selectedColumns) {
        UdiseExportEngine.orderedSelectedColumns(selectedColumns)
    }
    val suggestedFileName = remember(activeSchool.name, session, selectedClassFilter) {
        UdiseExportEngine.buildSuggestedFileName(activeSchool.name, session, selectedClassFilter)
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingSaveCsvContent
        val count = pendingSaveStudentCount
        pendingSaveCsvContent = null
        pendingSaveStudentCount = 0
        if (uri == null || content == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                PdfExportHelper.writeTextToUri(context, content, uri)
            }
            if (saved) {
                viewModel?.recordUdiseExportAudit(
                    schoolDocId = activeSchoolDocId,
                    exportedCount = count,
                    includeAadhaarLast4 = includeAadhaarLast4
                )
                feedback.showSuccess(
                    suiteUiFmt(hi, "UDISE+ CSV सहेजा गया ({0} छात्र)", "Saved UDISE+ CSV ({0} students).", count)
                )
            } else {
                feedback.showError(
                    suiteUiStr(hi, "CSV फ़ाइल सहेजी नहीं जा सकी।", "Unable to save UDISE+ CSV file.")
                )
            }
        }
    }

    fun startCsvExport(isShare: Boolean) {
        if (scopedStudents.isEmpty()) {
            feedback.showError(suiteUiStr(hi, "निर्यात के लिए कोई छात्र नहीं मिला।", "No students in current filter to export."))
            return
        }
        if (orderedSelectedColumns.isEmpty()) {
            feedback.showError(suiteUiStr(hi, "कम से कम एक कॉलम चुनें।", "Select at least one column to export."))
            return
        }
        activeExportJob?.cancel()
        lateinit var jobRef: Job
        jobRef = scope.launch {
            feedback.showLoading(
                message = suiteUiStr(hi, "UDISE+ शीट तैयार की जा रही है...", "Preparing UDISE+ CSV..."),
                progress = 0f,
                progressLabel = "0 / ${scopedStudents.size}",
                onCancel = {
                    jobRef.cancel()
                }
            )
            try {
                val csvText = withContext(Dispatchers.Default) {
                    UdiseExportEngine.buildUdiseCsvInChunks(
                        studentsWithDocIds = scopedStudents,
                        infoByStudentDocId = uiState.studentInfoByDocId,
                        selectedColumns = orderedSelectedColumns
                    ) { processed, total ->
                        val frac = if (total > 0) processed.toFloat() / total.toFloat() else 1f
                        feedback.updateLoadingProgress(
                            progress = frac,
                            progressLabel = "$processed / $total"
                        )
                    }
                }
                feedback.hideLoading(immediate = true)
                if (isShare) {
                    val exportFile = withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val target = File(dir, suggestedFileName)
                        target.writeText(csvText, Charsets.UTF_8)
                        target
                    }
                    viewModel?.recordUdiseExportAudit(
                        schoolDocId = activeSchoolDocId,
                        exportedCount = scopedStudents.size,
                        includeAadhaarLast4 = includeAadhaarLast4
                    )
                    PdfExportHelper.shareFile(
                        context = context,
                        file = exportFile,
                        mimeType = "text/csv",
                        chooserTitle = suiteUiStr(hi, "UDISE+ CSV साझा करें", "Share UDISE+ CSV")
                    )
                } else {
                    pendingSaveCsvContent = csvText
                    pendingSaveStudentCount = scopedStudents.size
                    saveCsvLauncher.launch(suggestedFileName)
                }
            } catch (_: CancellationException) {
                feedback.hideLoading(immediate = true)
                feedback.showInfo(suiteUiStr(hi, "UDISE+ निर्यात रद्द किया गया।", "UDISE+ export cancelled."))
            } catch (t: Throwable) {
                CrashReporter.recordNonFatal(t, "udise_export_csv")
                feedback.hideLoading(immediate = true)
                feedback.showError(suiteUiStr(hi, "UDISE+ CSV बनाने में त्रुटि हुई।", "Could not generate UDISE+ CSV."))
            } finally {
                if (activeExportJob == jobRef) activeExportJob = null
            }
        }
        activeExportJob = jobRef
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("udise_export_root")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = suiteUiStr(hi, "UDISE+ निर्यात और सत्यापन", "UDISE+ Export"),
                subtitle = "${p10Label(hi, "सत्र", "Session")}: $session",
                onNavigationClick = onBack,
                backTestTag = "udise_export_back_btn"
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = hi,
                modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs)
            )

            if (!isPermitted) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(spacing.md),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = suiteUiStr(hi, "अनुमति नहीं है", "Permission required"),
                        message = suiteUiStr(hi, "UDISE+ छात्र डेटा निर्यात केवल स्वामी या छात्र-संपादन अनुमति वाले स्टाफ के लिए उपलब्ध है।", "UDISE+ student export is restricted to School Owners or staff with Student Register edit access."),
                        icon = Icons.Default.Shield,
                        actionLabel = suiteUiStr(hi, "वापस जाएँ", "Go Back"),
                        onAction = onBack,
                        modifier = Modifier.testTag("udise_export_denied_empty")
                    )
                }
                return@Column
            }

            val bottomClearance = rememberScrollBottomPadding()
            val isLoadedForSchool = uiState.activeOrg == null || activeSchoolDocId in uiState.studentInfoLoadedSchools

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("udise_export_list"),
                contentPadding = PaddingValues(
                    start = spacing.md,
                    top = spacing.md,
                    end = spacing.md,
                    bottom = bottomClearance
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                if (uiState.isBulkLoadingStudentInfo) {
                    item {
                        GlassCard(intensity = GlassIntensity.Regular) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = suiteUiStr(hi, "स्कूल का UDISE+ डेटा लोड हो रहा है...", "Loading school UDISE+ records..."),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                } else if (!isLoadedForSchool && activeSchoolDocId.isNotBlank()) {
                    item {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            title = suiteUiStr(hi, "पूर्ण डेटा लोड नहीं हुआ", "School UDISE+ details not yet loaded"),
                            message = suiteUiStr(hi, "सही सत्यापन के लिए विस्तारित छात्र विवरण पुनः लोड करें।", "Reload extended student info so validation reflects the latest records."),
                            extraContent = {
                                GlassButton(
                                    text = suiteUiStr(hi, "पुनः लोड करें", "Retry Load"),
                                    onClick = { viewModel?.ensureAllStudentInfoLoadedForSchool(activeSchoolDocId, forceRefresh = true) },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Refresh,
                                    modifier = Modifier.testTag("udise_retry_load_btn")
                                )
                            }
                        )
                    }
                }

                // Scope & Class filter card
                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = suiteUiStr(hi, "निर्यात दायरा चुनें", "Export Scope"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassChip(
                                    label = suiteUiStr(hi, "सभी कक्षाएँ", "All Classes"),
                                    selected = selectedClassFilter == null,
                                    onClick = { selectedClassFilter = null },
                                    modifier = Modifier.testTag("udise_scope_all_classes")
                                )
                                availableClasses.forEach { clsName ->
                                    GlassChip(
                                        label = clsName,
                                        selected = selectedClassFilter == clsName,
                                        onClick = { selectedClassFilter = clsName },
                                        modifier = Modifier.testTag("udise_scope_class_$clsName")
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { includeLeftStudents = !includeLeftStudents }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = suiteUiStr(hi, "TC / गए हुए छात्र शामिल करें", "Include Left / TC students"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = suiteUiStr(hi, "डिफ़ॉल्ट रूप से केवल सक्रिय छात्र निर्यात होते हैं", "Default exports active students only"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Switch(
                                    checked = includeLeftStudents,
                                    onCheckedChange = { includeLeftStudents = it },
                                    modifier = Modifier.testTag("udise_include_left_switch")
                                )
                            }
                        }
                    }
                }

                // Summary KPI Card
                item {
                    KeyNumberSummaryCard(
                        title = suiteUiStr(hi, "UDISE+ तैयारी सारांश", "UDISE+ Readiness Summary"),
                        keyValue = "${validationReport.readyCount} / ${validationReport.totalStudents}",
                        keyLabel = suiteUiStr(hi, "सत्यापित व तैयार छात्र", "Ready for UDISE+ upload"),
                        details = listOf(
                            SummaryDetailMetric(
                                label = suiteUiStr(hi, "अधूरे / त्रुटि", "Incomplete"),
                                value = "${validationReport.incompleteCount}"
                            ),
                            SummaryDetailMetric(
                                label = suiteUiStr(hi, "डुप्लिकेट PEN", "Dup. PEN"),
                                value = "${validationReport.duplicatePenValues.size}"
                            ),
                            SummaryDetailMetric(
                                label = suiteUiStr(hi, "डुप्लिकेट APAAR", "Dup. APAAR"),
                                value = "${validationReport.duplicateApaarValues.size}"
                            )
                        )
                    )
                }

                // Action buttons row
                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = suiteUiFmt(hi, "UTF-8 CSV निर्यात ({0} कॉलम)", "UTF-8 CSV Export ({0} columns)", orderedSelectedColumns.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = suiteUiStr(hi, "एक्सेल और UDISE+ पोर्टल के लिए UTF-8 BOM के साथ। अधूरे छात्रों में कारण सहित 'UDISE+ Status' कॉलम जुड़ा रहेगा।", "Includes UTF-8 BOM for clean Hindi text in Excel & UDISE+. Incomplete records are marked in the 'UDISE+ Status' column so you can still export partial data."),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                GlassButton(
                                    text = suiteUiStr(hi, "CSV सहेजें", "Save CSV"),
                                    onClick = { startCsvExport(isShare = false) },
                                    enabled = scopedStudents.isNotEmpty() && orderedSelectedColumns.isNotEmpty(),
                                    variant = GlassButtonVariant.Primary,
                                    leadingIcon = Icons.Default.Download,
                                    modifier = Modifier.testTag("udise_export_save_csv_btn")
                                )
                                GlassButton(
                                    text = suiteUiStr(hi, "CSV साझा करें", "Share CSV"),
                                    onClick = { startCsvExport(isShare = true) },
                                    enabled = scopedStudents.isNotEmpty() && orderedSelectedColumns.isNotEmpty(),
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Share,
                                    modifier = Modifier.testTag("udise_export_share_csv_btn")
                                )
                            }
                        }
                    }
                }

                // Validation issues section
                if (validationReport.hasIssues) {
                    item {
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            icon = Icons.Default.WarningAmber,
                            title = suiteUiFmt(hi, "{0} छात्रों में जानकारी अधूरी या डुप्लिकेट है", "{0} student(s) need attention", validationReport.incompleteCount),
                            message = suiteUiStr(hi, "सीधे उस छात्र की 'संपूर्ण जानकारी' टैब खोलने के लिए 'सुधारें' दबाएँ।", "Tap 'Fix' on any student below to jump directly to their Complete Info tab.")
                        )
                    }

                    val visibleIssues = if (showAllIssues) validationReport.issues else validationReport.issues.take(15)
                    items(
                        items = visibleIssues,
                        key = { "issue_${it.studentDocId}_${it.student.id}" }
                    ) { issue ->
                        UdiseValidationIssueRow(
                            issue = issue,
                            isHindi = hi,
                            onFixClick = { onFixStudent(issue.student) }
                        )
                    }

                    if (validationReport.issues.size > 15 && !showAllIssues) {
                        item {
                            GlassButton(
                                text = suiteUiFmt(hi, "सभी {0} छात्र दिखाएँ", "Show all {0} students", validationReport.issues.size),
                                onClick = { showAllIssues = true },
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("udise_show_all_issues_btn")
                            )
                        }
                    }
                } else if (validationReport.totalStudents > 0) {
                    item {
                        StatusMessageBox(
                            tone = StatusMessageTone.SUCCESS,
                            title = suiteUiFmt(hi, "सभी {0} छात्र तैयार हैं", "All {0} student(s) ready", validationReport.totalStudents),
                            message = suiteUiStr(hi, "सभी अनिवार्य UDISE+ फ़ील्ड और आईडी सत्यापित हैं।", "All 12 mandatory UDISE+ fields and PEN/APAAR checks passed with zero duplicates.")
                        )
                    }
                }

                item(key = "udise_personal_data_reminder") {
                    StatusMessageBox(
                        tone = StatusMessageTone.WARNING,
                        message = if (hi) {
                            com.example.domain.PrivacyDpdpNotices.EXPORT_PERSONAL_DATA_REMINDER_HI
                        } else {
                            com.example.domain.PrivacyDpdpNotices.EXPORT_PERSONAL_DATA_REMINDER_EN
                        },
                        modifier = Modifier.testTag("udise_export_personal_data_reminder")
                    )
                }

                // Single flat editable column checklist (with Aadhaar last-4 OFF by default & DPDP confirmation)
                item(key = "udise_columns_header") {
                    CollapsibleGlassSection(
                        title = suiteUiStr(hi, "निर्यात कॉलम संपादित करें", "Columns to Export (Flat List)"),
                        subtitle = if (includeAadhaarLast4) {
                            "${orderedSelectedColumns.size}/${UdiseExportColumn.entries.size} • " +
                                suiteUiStr(hi, "आधार अंतिम-4 चालू", "Aadhaar Last-4 ON")
                        } else {
                            "${orderedSelectedColumns.size}/${UdiseExportColumn.entries.size} • " +
                                suiteUiStr(hi, "आधार अलग (DPDP)", "Aadhaar excluded (DPDP)")
                        },
                        leadingIcon = Icons.Default.TableView,
                        expandedState = showColumnsEditor,
                        onToggleExpanded = { showColumnsEditor = it },
                        headerTestTag = "udise_columns_section_header"
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassChip(
                                label = suiteUiStr(hi, "डिफ़ॉल्ट कॉलम", "Default Columns"),
                                selected = selectedColumns == UdiseExportEngine.defaultSelectedColumns(),
                                onClick = { selectedColumns = UdiseExportEngine.defaultSelectedColumns() },
                                modifier = Modifier.testTag("udise_cols_default_chip")
                            )
                            GlassChip(
                                label = suiteUiStr(hi, "सभी (आधार छोड़कर)", "All Except Aadhaar"),
                                selected = selectedColumns == UdiseExportColumn.entries.filterNot { it.isAadhaarLast4 }.toSet(),
                                onClick = {
                                    selectedColumns = UdiseExportColumn.entries.filterNot { it.isAadhaarLast4 }.toSet()
                                },
                                modifier = Modifier.testTag("udise_cols_all_safe_chip")
                            )
                        }
                    }
                }

                if (showColumnsEditor) {
                    items(
                        items = UdiseExportColumn.entries,
                        key = { "udise_col_item_${it.id}" }
                    ) { column ->
                        val checked = column in selectedColumns
                        val toggleColumn = {
                            if (column.isAadhaarLast4 && !checked) {
                                showAadhaarDpdpDialog = true
                            } else {
                                selectedColumns = if (checked) selectedColumns - column else selectedColumns + column
                            }
                        }
                        GlassCard(
                            intensity = GlassIntensity.Regular,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable(onClick = toggleColumn)
                                    .padding(vertical = 2.dp)
                                    .testTag("udise_col_${column.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { toggleColumn() }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = suiteUiStr(hi, column.labelHi, column.labelEn),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (column.isAadhaarLast4) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (column.isAadhaarLast4) colors.warningMoneyDue else colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = column.headerLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAadhaarDpdpDialog) {
        GlassDialog(
            onDismissRequest = { showAadhaarDpdpDialog = false },
            title = suiteUiStr(hi, "आधार के अंतिम 4 अंक शामिल करें?", "Include Aadhaar Last 4 Digits?"),
            icon = Icons.Default.Shield,
            confirmLabel = suiteUiStr(hi, "हाँ, शामिल करें", "Yes, Include"),
            onConfirm = {
                selectedColumns = selectedColumns + UdiseExportColumn.AADHAAR_LAST_4
                showAadhaarDpdpDialog = false
            },
            dismissLabel = suiteUiStr(hi, "रद्द करें", "Keep Excluded"),
            onDismiss = { showAadhaarDpdpDialog = false },
            confirmTestTag = "udise_dpdp_confirm_btn",
            dismissTestTag = "udise_dpdp_cancel_btn"
        ) {
            StatusMessageBox(
                tone = StatusMessageTone.WARNING,
                title = suiteUiStr(hi, "गोपनीयता एवं DPDP सूचना", "Privacy & DPDP Minimisation Notice"),
                message = suiteUiStr(hi, "केवल सरकारी UDISE+ पोर्टल अपलोड के लिए आवश्यक होने पर ही अंतिम 4 अंक जोड़ें। ऐप कभी भी पूरा 12-अंकीय आधार सहेजता या निर्यात नहीं करता।", "Include the last 4 digits only when required for official UDISE+ verification. The app never stores or exports full 12-digit Aadhaar numbers, and this export is logged in the org audit trail.")
            )
        }
    }
}

@Composable
private fun UdiseValidationIssueRow(
    issue: UdiseStudentValidationIssue,
    isHindi: Boolean,
    onFixClick: () -> Unit
) {
    val colors = AppTheme.colors
    val student = issue.student
    val reasonsList = if (issue.reasonsHi.size == issue.reasonsEn.size) {
        issue.reasonsEn.mapIndexed { i, en -> suiteUiStr(isHindi, issue.reasonsHi[i], en) }
    } else if (isHindi) {
        issue.reasonsHi
    } else {
        issue.reasonsEn
    }
    val reasonsText = reasonsList.joinToString(" • ")
    val studentKey = student.admNo.ifBlank { student.id.toString() }

    GlassCard(intensity = GlassIntensity.Subtle) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = student.name.ifBlank { suiteUiStr(isHindi, "अनाम छात्र", "Unnamed Student") },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isHindi) {
                        "कक्षा ${student.className.ifBlank { "—" }}-${student.section.ifBlank { "—" }} • प्रवेश सं. ${student.admNo.ifBlank { "—" }}"
                    } else {
                        "Class ${student.className.ifBlank { "—" }}-${student.section.ifBlank { "—" }} • Adm ${student.admNo.ifBlank { "—" }}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Text(
                    text = reasonsText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount
                )
            }
            GlassButton(
                text = suiteUiStr(isHindi, "सुधारें", "Fix"),
                onClick = onFixClick,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Build,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("udise_fix_$studentKey")
            )
        }
    }
}
