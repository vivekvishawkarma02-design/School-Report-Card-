package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteHardeningFlags
import com.example.util.rememberDebouncedSearchQuery
import com.example.domain.AuthorDisplayHelper
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MarksheetRegisterAccessEvaluator
import com.example.domain.MarksheetRegisterEngine
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.MarksheetRegisterStatusFilter
import com.example.domain.MarksheetStaleReason
import com.example.domain.MarksheetStaleRuleEngine
import com.example.domain.MarksheetStaleStatus
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarksheetRegisterScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    initialStudentIdFilter: String? = null,
    initialStudentLabel: String? = null,
    initialSearchQuery: String? = null,
    onInitialFilterConsumed: () -> Unit = {},
    onReprintPdf: ((MarksheetRegisterRecord) -> Unit)? = null,
    onCancelMarksheet: ((MarksheetRegisterRecord, String) -> Unit)? = null,
    onReissueMarksheet: ((MarksheetRegisterRecord) -> Unit)? = null,
    onLoadMore: (() -> Unit)? = null,
    onExportSummaryPdf: ((List<MarksheetRegisterRecord>, String) -> Unit)? = null,
    onExportCsv: ((List<MarksheetRegisterRecord>) -> Unit)? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session

    val isOwnerAllowed = remember(uiState.activeOrg, uiState.currentMember) {
        if (uiState.activeOrg == null && uiState.currentMember == null) {
            true
        } else {
            MarksheetRegisterAccessEvaluator.canViewRegister(uiState.accessProfile)
        }
    }

    if (viewModel != null) {
        val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
        if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
            TimetablePdfPreviewDialog(
                pdfState = pdfState,
                onSavePdfToUri = viewModel::saveTimetablePdfToUri,
                onSaveZipToUri = viewModel::saveTimetableZipToUri,
                onDismiss = viewModel::clearTimetablePdfPreview
            )
        }
    }

    var pendingCsvFile by remember { mutableStateOf<File?>(null) }
    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val file = pendingCsvFile
        pendingCsvFile = null
        if (uri != null && file != null && file.exists()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
            }.onSuccess {
                viewModel?.feedbackController?.showSuccess(
                    p10Label(isHindi, "CSV सहेजी गई", "CSV saved")
                )
            }.onFailure { err ->
                viewModel?.feedbackController?.showError(err.message ?: "Save failed")
            }
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery ?: "") }
    var allSessions by rememberSaveable { mutableStateOf(initialStudentIdFilter != null) }
    var selectedClassFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedExamScope by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedStatusFilter by rememberSaveable { mutableStateOf(MarksheetRegisterStatusFilter.ALL) }
    var driftedOnly by rememberSaveable { mutableStateOf(false) }
    var studentIdFilter by rememberSaveable { mutableStateOf(initialStudentIdFilter) }
    var studentLabelFilter by rememberSaveable { mutableStateOf(initialStudentLabel) }
    var showAllClassChips by rememberSaveable { mutableStateOf(false) }

    var cancelTarget by remember { mutableStateOf<MarksheetRegisterRecord?>(null) }
    var cancelReasonInput by remember { mutableStateOf("") }
    var cancelValidationError by remember { mutableStateOf<String?>(null) }
    var reissueTarget by remember { mutableStateOf<MarksheetRegisterRecord?>(null) }

    LaunchedEffect(initialStudentIdFilter, initialStudentLabel, initialSearchQuery) {
        var consumed = false
        if (initialStudentIdFilter != null) {
            studentIdFilter = initialStudentIdFilter
            studentLabelFilter = initialStudentLabel
            allSessions = true
            consumed = true
        }
        if (!initialSearchQuery.isNullOrBlank()) {
            searchQuery = initialSearchQuery
            consumed = true
        }
        if (consumed) onInitialFilterConsumed()
    }

    val depthFlags by AcademicDepthFlags.state.collectAsStateWithLifecycle()
    val baseDriftedIds = remember(
        uiState.marksheetRegisters,
        uiState.allStudents,
        uiState.allMarks,
        uiState.schoolClasses,
        uiState.subjects,
        uiState.studentDocIdByLongId
    ) {
        uiState.driftedMarksheetRecordIds()
    }
    val staleStatusesById: Map<String, MarksheetStaleStatus> = remember(
        depthFlags.marksheetStaleBadgeEnabled,
        uiState.marksheetRegisters,
        uiState.allStudents,
        uiState.allMarks,
        uiState.schoolClasses,
        uiState.subjects,
        uiState.studentDocIdByLongId,
        uiState.settings.passPercent,
        uiState.activeOrgId,
        activeSchoolDocId
    ) {
        if (!depthFlags.marksheetStaleBadgeEnabled || uiState.marksheetRegisters.isEmpty()) {
            emptyMap()
        } else {
            val offlineStore = OfflinePrefsStore(context)
            val depthStore = AcademicDepthPrefsStore(context)
            val gradingCfg = offlineStore.loadAcademicGradingStructure(uiState.activeOrgId, activeSchoolDocId)
            val currentDigest = MarksheetStaleRuleEngine.computeCombinedRulesDigest(uiState.settings.passPercent, gradingCfg)
            val storedDigests = depthStore.loadMarksheetRulesDigests(uiState.activeOrgId, activeSchoolDocId)
            val studentByDoc = uiState.allStudents.associateBy { st -> uiState.studentDocIdFor(st.id) }
            buildMap {
                uiState.marksheetRegisters.forEach { rec ->
                    if (!rec.isIssued) return@forEach
                    val st = studentByDoc[rec.studentId] ?: return@forEach
                    val subjects = uiState.subjectsForClass(st.className, st.schoolId)
                    val liveMarks = uiState.marksMapForStudent(st.id)
                    val status = MarksheetStaleRuleEngine.evaluateStaleness(
                        record = rec,
                        liveSubjects = subjects,
                        liveMarksBySubjectAndKey = liveMarks,
                        staleRuleFlagEnabled = true,
                        storedRulesDigest = storedDigests[rec.id],
                        currentRulesDigest = currentDigest
                    )
                    if (status.isStale) put(rec.id, status)
                }
            }
        }
    }
    val driftedIds = remember(baseDriftedIds, staleStatusesById) {
        baseDriftedIds + staleStatusesById.keys
    }

    val availableClasses = remember(uiState.activeSchoolClassNames, uiState.marksheetRegisters, activeSchoolDocId) {
        val regClasses = uiState.marksheetRegisters
            .filter { activeSchoolDocId.isBlank() || it.schoolId == activeSchoolDocId }
            .map { it.className }
            .filter { it.isNotBlank() }
        (uiState.activeSchoolClassNames + regClasses).distinct().sorted()
    }

    val hardeningFlags by SuiteHardeningFlags.state.collectAsStateWithLifecycle()
    val debouncedQuery = rememberDebouncedSearchQuery(
        rawQuery = searchQuery,
        enabled = hardeningFlags.suiteHardeningV1Enabled
    )

    val filteredRecords = remember(
        uiState.marksheetRegisters,
        activeSchoolDocId,
        session,
        allSessions,
        selectedClassFilter,
        selectedExamScope,
        selectedStatusFilter,
        driftedOnly,
        driftedIds,
        debouncedQuery,
        studentIdFilter
    ) {
        MarksheetRegisterEngine.filterRecords(
            records = uiState.marksheetRegisters,
            schoolIdFilter = activeSchoolDocId,
            sessionFilter = if (allSessions) "" else session,
            classNameFilter = selectedClassFilter.orEmpty(),
            examScopeFilter = selectedExamScope.orEmpty(),
            statusFilter = selectedStatusFilter,
            driftedOnly = driftedOnly,
            driftedIds = driftedIds,
            query = debouncedQuery,
            studentIdFilter = studentIdFilter.orEmpty()
        )
    }

    val summary = remember(filteredRecords, driftedIds) {
        MarksheetRegisterEngine.computeSummary(filteredRecords, driftedIds)
    }

    val hasActiveFilter = searchQuery.isNotBlank() ||
        allSessions ||
        selectedClassFilter != null ||
        selectedExamScope != null ||
        selectedStatusFilter != MarksheetRegisterStatusFilter.ALL ||
        driftedOnly ||
        !studentIdFilter.isNullOrBlank()

    val filterSummaryText = remember(allSessions, session, selectedClassFilter, selectedExamScope, selectedStatusFilter, driftedOnly) {
        buildList {
            add(if (allSessions) "All Sessions" else "Session $session")
            if (!selectedClassFilter.isNullOrBlank()) add("Class $selectedClassFilter")
            selectedExamScope?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (selectedStatusFilter != MarksheetRegisterStatusFilter.ALL) add(selectedStatusFilter.labelEn)
            if (driftedOnly) add("Marks Changed Only")
        }.joinToString(" • ")
    }

    val triggerExportPdf = {
        if (onExportSummaryPdf != null) {
            onExportSummaryPdf(filteredRecords, filterSummaryText)
        } else {
            viewModel?.exportMarksheetRegisterSummaryPdf(filteredRecords, filterSummaryText)
        }
    }

    val triggerExportCsv = {
        if (onExportCsv != null) {
            onExportCsv(filteredRecords)
        } else {
            viewModel?.exportMarksheetRegisterCsvFile(filteredRecords) { file ->
                pendingCsvFile = file
                saveCsvLauncher.launch(file.name)
            }
        }
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("marksheet_register_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(
                    isHindi,
                    stringResource(R.string.marksheet_register_title),
                    stringResource(R.string.marksheet_register_title_en)
                ),
                subtitle = if (allSessions) p10Label(isHindi, "सभी सत्र", "All Sessions") else "${p10Label(isHindi, "सत्र", "Session")} $session",
                onNavigationClick = onBack,
                backTestTag = "marksheet_register_back_btn",
                collapseActionsToOverflowWhenTight = true,
                adaptiveActions = buildList {
                    if (isOwnerAllowed) {
                        add(
                            com.example.ui.designsystem.AdaptiveActionItem(
                                id = "marksheet_pdf",
                                label = p10Label(isHindi, "PDF", "PDF"),
                                icon = Icons.Default.PictureAsPdf,
                                onClick = { triggerExportPdf() },
                                testTag = "marksheet_register_export_pdf_btn"
                            )
                        )
                        add(
                            com.example.ui.designsystem.AdaptiveActionItem(
                                id = "marksheet_csv",
                                label = p10Label(isHindi, "CSV", "CSV"),
                                icon = Icons.Default.TableChart,
                                onClick = { triggerExportCsv() },
                                testTag = "marksheet_register_export_csv_btn"
                            )
                        )
                    }
                }
            )

            if (!isOwnerAllowed) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DesignTokens.Spacing.screenHorizontal)
                        .testTag("marksheet_register_no_access_state"),
                    contentAlignment = Alignment.Center
                ) {
                    DesignEmptyState(
                        title = p10Label(
                            isHindi,
                            stringResource(R.string.marksheet_register_owner_only_title),
                            stringResource(R.string.marksheet_register_owner_only_title_en)
                        ),
                        message = p10Label(
                            isHindi,
                            stringResource(R.string.marksheet_register_owner_only_msg),
                            stringResource(R.string.marksheet_register_owner_only_msg_en)
                        ),
                        icon = Icons.Default.Lock,
                        isHindi = isHindi
                    )
                }
                return@Column
            }

            val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("marksheet_register_list"),
                contentPadding = PaddingValues(
                    start = DesignTokens.Spacing.screenHorizontal,
                    end = DesignTokens.Spacing.screenHorizontal,
                    top = DesignTokens.Spacing.sm,
                    bottom = scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                item(key = "summary_strip") {
                    KeyNumberSummaryCard(
                        title = p10Label(
                            isHindi,
                            stringResource(R.string.marksheet_register_title),
                            stringResource(R.string.marksheet_register_title_en)
                        ),
                        subtitle = p10Label(
                            isHindi,
                            stringResource(R.string.marksheet_register_subtitle),
                            stringResource(R.string.marksheet_register_subtitle_en)
                        ),
                        keyValue = "${summary.issuedCount}",
                        keyLabel = p10Label(
                            isHindi,
                            stringResource(R.string.marksheet_summary_active),
                            stringResource(R.string.marksheet_summary_active_en)
                        ),
                        leadingIcon = Icons.Default.Description,
                        badgeText = if (summary.driftedCount > 0) {
                            "${summary.driftedCount} " + p10Label(isHindi, "बदले", "changed")
                        } else null,
                        isWarning = summary.driftedCount > 0,
                        keyValueTestTag = "marksheet_summary_issued_value",
                        details = listOf(
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "कुल", "Total"),
                                value = "${summary.totalCount}",
                                testTag = "marksheet_summary_total"
                            ),
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "सक्रिय", "Issued"),
                                value = "${summary.issuedCount}",
                                accentColor = colors.positiveAmount,
                                testTag = "marksheet_summary_issued"
                            ),
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "रद्द", "Cancelled"),
                                value = "${summary.cancelledCount}",
                                accentColor = if (summary.cancelledCount > 0) colors.negativeAmount else null,
                                testTag = "marksheet_summary_cancelled"
                            ),
                            SummaryDetailMetric(
                                label = p10Label(isHindi, "अंक बदले", "Changed"),
                                value = "${summary.driftedCount}",
                                accentColor = if (summary.driftedCount > 0) colors.warningMoneyDue else null,
                                testTag = "marksheet_summary_drifted"
                            )
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("marksheet_register_summary_card")
                    )
                }

                item(key = "search_and_filters_card") {
                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                            GlassTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = p10Label(
                                    isHindi,
                                    "सीरियल MS-..., छात्र का नाम, प्रवेश # या कक्षा खोजें...",
                                    "Search serial MS-..., student name, adm no, or class..."
                                ),
                                leadingIcon = Icons.Default.Search,
                                trailingIcon = if (searchQuery.isNotBlank()) {
                                    {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("marksheet_register_clear_search_btn")
                                        ) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("marksheet_register_search_input")
                            )

                            if (!studentIdFilter.isNullOrBlank()) {
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        studentIdFilter = null
                                        studentLabelFilter = null
                                    },
                                    label = {
                                        Text(
                                            text = p10Label(
                                                isHindi,
                                                "छात्र: ${studentLabelFilter ?: studentIdFilter} • हटाएं",
                                                "Student: ${studentLabelFilter ?: studentIdFilter} • Clear"
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("marksheet_register_student_filter_chip")
                                )
                            }

                            // Session chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = p10Label(isHindi, "सत्र $session", "Session $session"),
                                    selected = !allSessions,
                                    onClick = { allSessions = false },
                                    modifier = Modifier.testTag("marksheet_filter_session_current")
                                )
                                GlassChip(
                                    label = p10Label(isHindi, "सभी सत्र", "All Sessions"),
                                    selected = allSessions,
                                    onClick = { allSessions = true },
                                    modifier = Modifier.testTag("marksheet_filter_session_all")
                                )
                                MarksheetRegisterStatusFilter.entries.forEach { statusF ->
                                    GlassChip(
                                        label = if (isHindi) statusF.labelHi else statusF.labelEn,
                                        selected = selectedStatusFilter == statusF,
                                        onClick = { selectedStatusFilter = statusF },
                                        modifier = Modifier.testTag("marksheet_filter_status_${statusF.name.lowercase()}")
                                    )
                                }
                                GlassChip(
                                    label = p10Label(isHindi, "अंक बदले", "Marks Changed"),
                                    selected = driftedOnly,
                                    isWarning = driftedOnly || summary.driftedCount > 0,
                                    onClick = { driftedOnly = !driftedOnly },
                                    modifier = Modifier.testTag("marksheet_filter_drifted_toggle")
                                )
                            }

                            // Exam Scope chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = p10Label(isHindi, "सभी परीक्षाएँ", "All Exams"),
                                    selected = selectedExamScope == null,
                                    onClick = { selectedExamScope = null },
                                    modifier = Modifier.testTag("marksheet_filter_exam_all")
                                )
                                ReportType.entries.forEach { rt ->
                                    GlassChip(
                                        label = when (rt) {
                                            ReportType.UT1 -> "UT-1"
                                            ReportType.UT2 -> "UT-2"
                                            ReportType.HALF_YEARLY -> if (isHindi) "अर्धवार्षिक" else "Half-Yearly"
                                            ReportType.ANNUAL -> if (isHindi) "वार्षिक" else "Annual"
                                        },
                                        selected = selectedExamScope == rt.name,
                                        onClick = {
                                            selectedExamScope = if (selectedExamScope == rt.name) null else rt.name
                                        },
                                        modifier = Modifier.testTag("marksheet_filter_exam_${rt.name.lowercase()}")
                                    )
                                }
                            }

                            // Class Filter chips
                            if (availableClasses.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    GlassChip(
                                        label = p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
                                        selected = selectedClassFilter == null,
                                        onClick = { selectedClassFilter = null },
                                        modifier = Modifier.testTag("marksheet_filter_class_all")
                                    )
                                    val classesShown = if (showAllClassChips || availableClasses.size <= 8) {
                                        availableClasses
                                    } else {
                                        availableClasses.take(6)
                                    }
                                    classesShown.forEach { cls ->
                                        val safeTag = cls.replace(" ", "_").lowercase()
                                        GlassChip(
                                            label = cls,
                                            selected = selectedClassFilter.equals(cls, ignoreCase = true),
                                            onClick = {
                                                selectedClassFilter =
                                                    if (selectedClassFilter.equals(cls, ignoreCase = true)) null else cls
                                            },
                                            modifier = Modifier.testTag("marksheet_filter_class_$safeTag")
                                        )
                                    }
                                    if (availableClasses.size > 8) {
                                        GlassChip(
                                            label = if (showAllClassChips) {
                                                p10Label(isHindi, "कम कक्षाएँ", "Less")
                                            } else {
                                                p10Label(isHindi, "अन्य (+${availableClasses.size - 6})", "+${availableClasses.size - 6}")
                                            },
                                            selected = showAllClassChips,
                                            onClick = { showAllClassChips = !showAllClassChips },
                                            modifier = Modifier.testTag("marksheet_filter_toggle_classes")
                                        )
                                    }
                                }
                            }

                            HorizontalDivider()

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "${filteredRecords.size} मार्कशीट मिलीं",
                                        "${filteredRecords.size} marksheet(s) found"
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primaryAccent,
                                    modifier = Modifier
                                        .padding(vertical = 4.dp)
                                        .testTag("marksheet_register_result_count")
                                )
                                if (hasActiveFilter) {
                                    GlassChip(
                                        label = p10Label(isHindi, "फ़िल्टर साफ़ करें", "Clear Filters"),
                                        selected = false,
                                        onClick = {
                                            searchQuery = ""
                                            allSessions = false
                                            selectedClassFilter = null
                                            selectedExamScope = null
                                            selectedStatusFilter = MarksheetRegisterStatusFilter.ALL
                                            driftedOnly = false
                                            studentIdFilter = null
                                            studentLabelFilter = null
                                        },
                                        modifier = Modifier.testTag("marksheet_register_clear_filters_btn")
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredRecords.isEmpty()) {
                    item(key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("marksheet_register_empty_state")
                        ) {
                            DesignEmptyState(
                                title = p10Label(
                                    isHindi,
                                    stringResource(R.string.marksheet_empty_title),
                                    stringResource(R.string.marksheet_empty_title_en)
                                ),
                                message = p10Label(
                                    isHindi,
                                    stringResource(R.string.marksheet_empty_msg),
                                    stringResource(R.string.marksheet_empty_msg_en)
                                ),
                                icon = Icons.Default.Description,
                                isHindi = isHindi
                            )
                        }
                    }
                } else {
                    items(
                        items = filteredRecords,
                        key = { rec -> rec.id.ifBlank { rec.serial } }
                    ) { rec ->
                        val isDrifted = rec.isIssued && rec.id in driftedIds
                        val staleReason = staleStatusesById[rec.id]?.reason ?: MarksheetStaleReason.NONE
                        MarksheetRegisterCard(
                            record = rec,
                            isDrifted = isDrifted,
                            staleReason = staleReason,
                            isHindi = isHindi,
                            deletedUserUids = uiState.deletedUserUids,
                            onReprintClick = {
                                if (onReprintPdf != null) {
                                    onReprintPdf(rec)
                                } else {
                                    viewModel?.reprintIssuedMarksheetPdf(rec)
                                }
                            },
                            onCancelClick = {
                                cancelTarget = rec
                                cancelReasonInput = ""
                                cancelValidationError = null
                            },
                            onReissueClick = {
                                reissueTarget = rec
                            }
                        )
                    }

                    if (uiState.hasMoreMarksheetRegisters) {
                        item(key = "load_more_marksheet_register") {
                            SecondaryButton(
                                text = if (uiState.isLoadingMoreMarksheetRegisters) {
                                    p10Label(isHindi, "लोड हो रहा है…", "Loading…")
                                } else {
                                    p10Label(
                                        isHindi,
                                        stringResource(R.string.marksheet_load_more),
                                        stringResource(R.string.marksheet_load_more_en)
                                    )
                                },
                                enabled = !uiState.isLoadingMoreMarksheetRegisters,
                                loading = uiState.isLoadingMoreMarksheetRegisters,
                                isHindi = isHindi,
                                onClick = {
                                    if (onLoadMore != null) {
                                        onLoadMore()
                                    } else {
                                        viewModel?.loadMoreMarksheetRegisters()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("marksheet_register_load_more_btn")
                            )
                        }
                    }
                }
            }
        }
    }

    // Cancel Confirmation + Required Reason Dialog
    cancelTarget?.let { target ->
        GlassDialog(
            onDismissRequest = { cancelTarget = null },
            icon = Icons.Default.Cancel,
            title = p10Label(
                isHindi,
                stringResource(R.string.marksheet_cancel_dialog_title),
                stringResource(R.string.marksheet_cancel_dialog_title_en)
            ),
            subtitle = "${target.serial} • ${target.studentName}",
            confirmLabel = p10Label(
                isHindi,
                stringResource(R.string.marksheet_cancel_action),
                stringResource(R.string.marksheet_cancel_action_en)
            ),
            isDestructiveConfirm = true,
            confirmTestTag = "marksheet_confirm_cancel_btn",
            onConfirm = {
                val trimmed = cancelReasonInput.trim()
                if (trimmed.isEmpty()) {
                    cancelValidationError = if (isHindi) {
                        "कृपया रद्द करने का कारण लिखें।"
                    } else {
                        "Please enter a reason for cancellation."
                    }
                } else {
                    if (onCancelMarksheet != null) {
                        onCancelMarksheet(target, trimmed)
                    } else {
                        viewModel?.cancelIssuedMarksheet(target, trimmed)
                    }
                    cancelTarget = null
                }
            },
            dismissLabel = p10Label(isHindi, "वापस", "Close"),
            dismissTestTag = "marksheet_dismiss_cancel_btn",
            onDismiss = { cancelTarget = null }
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    stringResource(R.string.marksheet_cancel_dialog_body),
                    stringResource(R.string.marksheet_cancel_dialog_body_en)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            GlassTextField(
                value = cancelReasonInput,
                onValueChange = {
                    cancelReasonInput = it
                    cancelValidationError = null
                },
                label = p10Label(
                    isHindi,
                    stringResource(R.string.marksheet_cancel_reason_label),
                    stringResource(R.string.marksheet_cancel_reason_label_en)
                ),
                singleLine = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("marksheet_cancel_reason_input")
            )
            cancelValidationError?.let { err ->
                Text(
                    text = err,
                    color = colors.negativeAmount,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("marksheet_cancel_reason_error")
                )
            }
        }
    }

    // Re-issue Confirmation Dialog
    reissueTarget?.let { target ->
        GlassDialog(
            onDismissRequest = { reissueTarget = null },
            icon = Icons.Default.Refresh,
            title = p10Label(
                isHindi,
                stringResource(R.string.marksheet_reissue_dialog_title),
                stringResource(R.string.marksheet_reissue_dialog_title_en)
            ),
            subtitle = "${target.serial} → New MS-${target.session}-… (${target.studentName})",
            confirmLabel = p10Label(
                isHindi,
                stringResource(R.string.marksheet_reissue_action),
                stringResource(R.string.marksheet_reissue_action_en)
            ),
            confirmTestTag = "marksheet_confirm_reissue_btn",
            onConfirm = {
                reissueTarget = null
                if (onReissueMarksheet != null) {
                    onReissueMarksheet(target)
                } else {
                    viewModel?.reissueIssuedMarksheet(target)
                }
            },
            dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
            dismissTestTag = "marksheet_dismiss_reissue_btn",
            onDismiss = { reissueTarget = null }
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    stringResource(R.string.marksheet_reissue_dialog_body),
                    stringResource(R.string.marksheet_reissue_dialog_body_en)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarksheetRegisterCard(
    record: MarksheetRegisterRecord,
    isDrifted: Boolean,
    staleReason: MarksheetStaleReason = MarksheetStaleReason.NONE,
    isHindi: Boolean,
    deletedUserUids: Set<String>,
    onReprintClick: () -> Unit,
    onCancelClick: () -> Unit,
    onReissueClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val issuedByLabel = AuthorDisplayHelper.resolveAuthorName(
        authorUid = record.issuedByUid,
        storedName = record.issuedByName,
        deletedUserUids = deletedUserUids
    )
    val issuedDateLabel = remember(record.issuedAtMs) {
        if (record.issuedAtMs > 0L) {
            formatIstDateDdMmmYyyy(record.issuedAtMs)
        } else "—"
    }

    val actions = buildList {
        add(
            AdaptiveActionItem(
                id = "reprint_pdf",
                label = p10Label(
                    isHindi,
                    stringResource(R.string.marksheet_reprint_action),
                    stringResource(R.string.marksheet_reprint_action_en)
                ),
                icon = Icons.Default.PictureAsPdf,
                variant = GlassButtonVariant.Secondary,
                onClick = onReprintClick,
                testTag = "marksheet_reprint_btn_${record.serial}"
            )
        )
        if (record.isIssued) {
            add(
                AdaptiveActionItem(
                    id = "cancel_marksheet",
                    label = p10Label(
                        isHindi,
                        stringResource(R.string.marksheet_cancel_action),
                        stringResource(R.string.marksheet_cancel_action_en)
                    ),
                    icon = Icons.Default.Cancel,
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    onClick = onCancelClick,
                    testTag = "marksheet_cancel_btn_${record.serial}"
                )
            )
        }
        if (record.replacedBySerial.isBlank()) {
            add(
                AdaptiveActionItem(
                    id = "reissue_marksheet",
                    label = p10Label(
                        isHindi,
                        stringResource(R.string.marksheet_reissue_action),
                        stringResource(R.string.marksheet_reissue_action_en)
                    ),
                    icon = Icons.Default.Refresh,
                    variant = GlassButtonVariant.Primary,
                    onClick = onReissueClick,
                    testTag = "marksheet_reissue_btn_${record.serial}"
                )
            )
        }
    }

    val warningPalette = semanticColorsFor(StatusTone.WARNING)
    val errorPalette = semanticColorsFor(StatusTone.ERROR)

    InfoCard(
        onClick = onReprintClick,
        modifier = Modifier
            .fillMaxWidth()
            .calmEnterOnce()
            .testTag("marksheet_register_card_${record.serial}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
            // Serial + Exam + Status row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = record.serial,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (record.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (record.isCancelled) errorPalette.content else colors.primaryAccent,
                        modifier = Modifier.testTag("marksheet_serial_${record.serial}")
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(radii.xs)
                    ) {
                        Text(
                            text = record.examScopeKey,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                StatusChip(
                    label = if (record.isCancelled) {
                        p10Label(
                            isHindi,
                            stringResource(R.string.marksheet_status_cancelled),
                            stringResource(R.string.marksheet_status_cancelled_en)
                        )
                    } else {
                        p10Label(
                            isHindi,
                            stringResource(R.string.marksheet_status_issued),
                            stringResource(R.string.marksheet_status_issued_en)
                        )
                    },
                    tone = if (record.isCancelled) StatusTone.ERROR else StatusTone.SUCCESS,
                    isHindi = isHindi,
                    modifier = Modifier.testTag("marksheet_status_badge_${record.serial}")
                )
            }

            if (isDrifted) {
                Surface(
                    shape = RoundedCornerShape(DesignTokens.Radius.button),
                    color = warningPalette.container,
                    border = BorderStroke(1.dp, warningPalette.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("marksheet_drift_badge_${record.serial}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = warningPalette.content,
                            modifier = Modifier.size(16.dp)
                        )
                        val driftLabel = if (staleReason == MarksheetStaleReason.RULES_CHANGED || staleReason == MarksheetStaleReason.MARKS_AND_RULES_CHANGED) {
                            MarksheetStaleRuleEngine.outdatedBadgeText(staleReason, isHindi)
                        } else {
                            p10Label(
                                isHindi,
                                stringResource(R.string.marksheet_marks_changed_badge),
                                stringResource(R.string.marksheet_marks_changed_badge_en)
                            )
                        }
                        Text(
                            text = driftLabel,
                            style = DesignTokens.Type.scaledTextStyle(
                                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                isHindi = isHindi
                            ),
                            color = warningPalette.content
                        )
                    }
                }
            }

            AdaptiveTitleText(
                text = "${record.studentName} • Class ${record.className}-${record.section} • Roll ${record.rollNo}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (record.studentAdmNo.isNotBlank()) {
                    Text(
                        text = p10Label(isHindi, "प्रवेश #: ${record.studentAdmNo}", "Adm: ${record.studentAdmNo}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (record.fatherName.isNotBlank()) {
                    Text(
                        text = p10Label(isHindi, "पिता: ${record.fatherName}", "Father: ${record.fatherName}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = p10Label(isHindi, "सत्र: ${record.session}", "Session: ${record.session}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            // Snapshot Score & Grade Summary
            Text(
                text = "${record.templateLabel} • ${ReportCalculations.formatNumber(record.totalObtained)}/${record.totalMax} (${ReportCalculations.formatPercent(record.percentage)}%, ${record.grade}, ${record.resultStatus})",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )

            Text(
                text = p10Label(
                    isHindi,
                    "जारी: $issuedDateLabel • जारीकर्ता: $issuedByLabel • रीप्रिंट: ${record.reprintCount}",
                    "Issued: $issuedDateLabel • By: $issuedByLabel • Reprints: ${record.reprintCount}"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )

            if (record.replacesSerial.isNotBlank()) {
                Text(
                    text = p10Label(
                        isHindi,
                        "पिछली मार्कशीट से बदली गई: ${record.replacesSerial}",
                        "Replaces previous serial: ${record.replacesSerial}"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryAccent
                )
            }
            if (record.replacedBySerial.isNotBlank()) {
                Text(
                    text = p10Label(
                        isHindi,
                        "नई मार्कशीट द्वारा प्रतिस्थापित: ${record.replacedBySerial}",
                        "Replaced by new serial: ${record.replacedBySerial}"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (record.isCancelled && record.cancelReason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(DesignTokens.Radius.button),
                    color = errorPalette.container,
                    border = BorderStroke(1.dp, errorPalette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "रद्द कारण: ${record.cancelReason}",
                            "Cancel Reason: ${record.cancelReason}"
                        ),
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.labelSmall,
                            isHindi = isHindi
                        ),
                        color = errorPalette.content,
                        modifier = Modifier.padding(spacing.sm)
                    )
                }
            }

            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))

            AdaptiveActionRow(
                actions = actions,
                collapseToOverflowWhenTight = actions.size > 1,
                maxInlineWhenTight = 1,
                testTagPrefix = "marksheet_actions_${record.serial}"
            )
        }
    }
}
