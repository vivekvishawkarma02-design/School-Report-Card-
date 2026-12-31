package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import com.example.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.domain.ClassComparisonMode
import com.example.domain.InstitutionEnvironment
import com.example.domain.ResultAnalysisBundle
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.ResultFeeWithholdEngine
import com.example.domain.StudentProgressReport
import com.example.domain.TieBreakRule
import com.example.domain.TopperScope
import com.example.domain.WeakFilterMode
import com.example.domain.WhatsAppMessageType
import com.example.util.WhatsAppIntentLauncher
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import com.example.util.ResultAnalysisPdfType
import java.util.Locale
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

private enum class ResultAnalysisTab(val en: String, val hi: String) {
    OVERVIEW("Overview", "सारांश"),
    TOPPERS("Toppers", "टॉपर्स"),
    SUBJECTS("Subjects", "विषयवार"),
    WEAK("Weak", "कमज़ोर छात्र"),
    PROGRESS("Progress", "प्रगति"),
    COMPARE("Compare", "तुलना"),
    MISSING("Missing", "अधूरे अंक")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultAnalysisScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale

    val hi = uiState.phase10HindiLabels
    val context = LocalContext.current
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    @Suppress("DEPRECATION")
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()

    val allowedSchools = remember(
        uiState.activeSchools,
        uiState.schoolDocIdByLongId,
        uiState.accessProfile,
        uiState.activeOrg
    ) {
        uiState.allowedSchoolsForResultAnalysis()
    }
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val sessions = remember(uiState.settings) { uiState.settings.sessionsList() }

    var selectedSession by remember(uiState.filter.session) { mutableStateOf(uiState.filter.session) }
    var selectedClass by remember(activeSchoolDocId, selectedSession) { mutableStateOf("ALL") }
    var selectedSection by remember(activeSchoolDocId, selectedSession) { mutableStateOf("ALL") }
    var selectedExam by remember { mutableStateOf(ResultAnalysisExamFilter.ALL) }
    var selectedTab by remember { mutableStateOf(ResultAnalysisTab.OVERVIEW) }

    var topperScope by remember { mutableStateOf(TopperScope.CLASS) }
    var topNInput by remember { mutableStateOf("10") }
    var tieRule by remember { mutableStateOf(TieBreakRule.COMPETITION_INCLUDE_ALL_TIED) }

    var weakThresholdInput by remember { mutableStateOf("40") }
    var weakFilterMode by remember { mutableStateOf(WeakFilterMode.FAIL_OR_BELOW_THRESHOLD) }

    var comparisonMode by remember { mutableStateOf(ClassComparisonMode.BY_SECTION) }

    var studentSearchQuery by remember { mutableStateOf("") }
    var selectedProgressStudentId by remember(activeSchoolDocId, selectedSession) { mutableStateOf<Long?>(null) }

    var showPdfMenuDialog by remember { mutableStateOf(false) }
    var showCsvMenuDialog by remember { mutableStateOf(false) }

    val scopedData = remember(
        activeSchoolDocId,
        selectedSession,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope,
        uiState.schoolClasses,
        uiState.subjects,
        uiState.allStudents,
        uiState.allMarks,
        uiState.schoolClassOrders
    ) {
        viewModel.buildScopedResultAnalysisData(selectedSession)
    }

    LaunchedEffect(scopedData.allowedClasses, scopedData.allowedSectionsByClass) {
        if (selectedClass != "ALL" && scopedData.allowedClasses.none { it.equals(selectedClass, ignoreCase = true) }) {
            selectedClass = if (scopedData.allowedClasses.size == 1 && scopedData.isTeacherRestricted) {
                scopedData.allowedClasses.first()
            } else {
                "ALL"
            }
        }
        if (selectedClass != "ALL") {
            val secs = scopedData.allowedSectionsByClass[selectedClass].orEmpty()
            if (selectedSection != "ALL" && secs.none { it.equals(selectedSection, ignoreCase = true) }) {
                selectedSection = "ALL"
            }
        } else {
            selectedSection = "ALL"
        }
    }

    val topN = topNInput.toIntOrNull()?.coerceIn(1, 200) ?: 10
    val weakThreshold = weakThresholdInput.toIntOrNull()?.coerceIn(1, 100) ?: 40
    val classOrder = remember(uiState.schoolClasses, uiState.schoolClassOrders, activeSchool.id, activeSchoolDocId) {
        viewModel.effectiveClassOrderForActiveSchool()
    }

    val bundle: ResultAnalysisBundle = remember(
        scopedData,
        activeSchoolDocId,
        selectedClass,
        selectedSection,
        selectedExam,
        uiState.settings.passPercent,
        topperScope,
        topN,
        tieRule,
        weakThreshold,
        weakFilterMode,
        comparisonMode,
        uiState.classAssignments,
        uiState.effectivePhase12Teachers,
        classOrder
    ) {
        ResultAnalysisEngine.computeBundle(
            scopedData = scopedData,
            schoolDocId = activeSchoolDocId,
            selectedClass = selectedClass,
            selectedSection = selectedSection,
            examFilter = selectedExam,
            passPercent = uiState.settings.passPercent,
            topperScope = topperScope,
            topN = topN,
            tieRule = tieRule,
            weakThresholdPercent = weakThreshold,
            weakFilterMode = weakFilterMode,
            comparisonMode = comparisonMode,
            classAssignments = uiState.classAssignments,
            teachers = uiState.effectivePhase12Teachers,
            classOrder = classOrder
        )
    }

    val candidateProgressStudents = remember(bundle.evaluatedStudents, studentSearchQuery) {
        val all = bundle.evaluatedStudents.map { it.student }
        val q = studentSearchQuery.trim()
        if (q.isBlank()) all
        else all.filter { st ->
            st.name.contains(q, ignoreCase = true) ||
                st.admNo.contains(q, ignoreCase = true) ||
                st.rollNo.toString() == q ||
                "${st.className}-${st.section}".contains(q, ignoreCase = true)
        }
    }

    val activeProgressStudent = remember(selectedProgressStudentId, candidateProgressStudents, bundle.evaluatedStudents) {
        val all = bundle.evaluatedStudents.map { it.student }
        all.firstOrNull { it.id == selectedProgressStudentId } ?: candidateProgressStudents.firstOrNull()
    }

    val studentProgressReport: StudentProgressReport? = remember(
        activeProgressStudent,
        scopedData,
        uiState.settings.passPercent
    ) {
        val stu = activeProgressStudent ?: return@remember null
        val marks = scopedData.scopedMarks.filter { it.studentId == stu.id }
        ResultAnalysisEngine.computeStudentProgress(
            student = stu,
            scopedData = scopedData,
            marksForStudent = marks,
            passPercent = uiState.settings.passPercent
        )
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportResultAnalysisCsvToUri(uri, selectedSession, bundle)
        }
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }

    val headerActions = remember(uiState.canViewResultAnalysis, uiState.canExportResultAnalysisCsv, hi) {
        buildList {
            add(
                AdaptiveActionItem(
                    id = "pdf",
                    label = p10Label(hi, "PDF रिपोर्ट", "PDF Report"),
                    icon = Icons.Default.PictureAsPdf,
                    variant = GlassButtonVariant.Primary,
                    enabled = uiState.canViewResultAnalysis,
                    onClick = { showPdfMenuDialog = true },
                    testTag = "phase17_pdf_menu_btn"
                )
            )
            if (uiState.canExportResultAnalysisCsv) {
                add(
                    AdaptiveActionItem(
                        id = "csv",
                        label = p10Label(hi, "CSV एक्सपोर्ट", "Export CSV"),
                        icon = Icons.Default.Download,
                        variant = GlassButtonVariant.Secondary,
                        onClick = { showCsvMenuDialog = true },
                        testTag = "phase17_csv_export_btn"
                    )
                )
            }
        }
    }

    GlassBackdropCanvas {
        Column(modifier = Modifier.fillMaxSize()) {
            val env = rememberActiveInstitutionEnvironment(uiState)
            GlassTopBar(
                title = if (env == InstitutionEnvironment.SCHOOL) {
                    p10Label(hi, "रिज़ल्ट विश्लेषण", "Result Analysis")
                } else {
                    p10Fmt(hi, "{0} टेस्ट विश्लेषण", "Test Series Analysis", p10Label(hi, env.labelHi, env.labelEn))
                },
                subtitle = "$selectedSession • ${p10Label(hi, selectedExam.labelHi, selectedExam.labelEn)}",
                onNavigationClick = onBack,
                backTestTag = "phase17_back_btn",
                titleTestTag = "phase17_title",
                applyStatusBarInsets = false
            )

            if (!uiState.canViewResultAnalysis) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DesignTokens.Spacing.screenHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    InfoCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = p10Label(
                                    hi,
                                    "आपके पास 'रिज़ल्ट विश्लेषण' देखने की अनुमति नहीं है। संस्था के Owner से संपर्क करें।",
                                    "You do not have permission to view Result Analysis. Ask your Organisation Owner to enable this module."
                                ),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyLarge, isHindi = hi),
                                color = colors.textSecondary,
                                modifier = Modifier.testTag("phase17_no_access_msg")
                            )
                        }
                    }
                }
                return@Column
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.screenHorizontal, vertical = DesignTokens.Spacing.xs)
            ) {
                AdaptiveActionRow(
                    actions = headerActions,
                    collapseToOverflowWhenTight = false,
                    testTagPrefix = "phase17_header"
                )
                ResultAnalysisBroadsheetSection(
                    uiState = uiState,
                    viewModel = viewModel,
                    selectedSession = selectedSession,
                    selectedClass = selectedClass,
                    selectedSection = selectedSection,
                    selectedExam = selectedExam,
                    bundle = bundle,
                    scopedData = scopedData,
                    tieRule = tieRule
                )
            }

            val tabSpecs = ResultAnalysisTab.entries.map { tab ->
                val label = if (tab == ResultAnalysisTab.MISSING && bundle.missingRows.isNotEmpty()) {
                    "${p10Label(hi, tab.hi, tab.en)} (${bundle.missingRows.size})"
                } else {
                    p10Label(hi, tab.hi, tab.en)
                }
                label to "phase17_tab_${tab.name.lowercase(Locale.US)}"
            }
            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab.ordinal,
                tabs = tabSpecs,
                onSelectTab = { idx -> selectedTab = ResultAnalysisTab.entries[idx] }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.screenHorizontal, vertical = DesignTokens.Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
            ) {
                val localizedScopeLabel = remember(bundle.scopeLabel, hi) {
                    if (!hi) {
                        bundle.scopeLabel
                    } else {
                        bundle.scopeLabel
                            .replace("All Classes", p10Label(true, "सभी कक्षाएँ", "All Classes"))
                            .replace("All Sections", p10Label(true, "सभी सेक्शन", "All Sections"))
                    }
                }
                CollapsibleGlassSection(
                    title = "$localizedScopeLabel • ${suiteUiStr(hi, selectedExam.labelHi, selectedExam.labelEn)}",
                    subtitle = selectedSession,
                    initiallyExpanded = true
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        if (allowedSchools.size > 1) {
                            SimpleDropdownField(
                                label = p10Label(hi, "स्कूल चुनें", "School"),
                                selectedValue = activeSchool.name,
                                options = allowedSchools.map { it.name },
                                onSelected = { pickedName ->
                                    allowedSchools.firstOrNull { it.name == pickedName }?.let { sch ->
                                        viewModel.selectSchool(sch.id)
                                    }
                                },
                                testTag = "phase17_school_picker"
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                SimpleDropdownField(
                                    label = p10Label(hi, "सत्र", "Session"),
                                    selectedValue = selectedSession,
                                    options = sessions,
                                    onSelected = { selectedSession = it },
                                    testTag = "phase17_session_picker"
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                val classOptions = buildList {
                                    if (!scopedData.isTeacherRestricted || scopedData.allowedClasses.size > 1) {
                                        add(p10Label(hi, "सभी कक्षाएँ", "All Classes") to "ALL")
                                    }
                                    scopedData.allowedClasses.forEach { add(it to it) }
                                }
                                val selectedClassDisplay = classOptions.firstOrNull {
                                    it.second.equals(selectedClass, ignoreCase = true)
                                }?.first ?: selectedClass
                                SimpleDropdownField(
                                    label = p10Label(hi, "कक्षा", "Class"),
                                    selectedValue = selectedClassDisplay,
                                    options = classOptions.map { it.first },
                                    onSelected = { picked ->
                                        val code = classOptions.firstOrNull { it.first == picked }?.second ?: "ALL"
                                        selectedClass = code
                                        selectedSection = "ALL"
                                    },
                                    testTag = "phase17_class_picker"
                                )
                            }
                        }

                        if (selectedClass != "ALL") {
                            val secList = scopedData.allowedSectionsByClass[selectedClass].orEmpty()
                            if (secList.isNotEmpty()) {
                                val secOptions = buildList {
                                    if (!scopedData.isTeacherRestricted || secList.size > 1) {
                                        add(p10Label(hi, "सभी सेक्शन", "All Sections") to "ALL")
                                    }
                                    secList.forEach { add("Sec $it" to it) }
                                }
                                val selSecLabel = secOptions.firstOrNull {
                                    it.second.equals(selectedSection, ignoreCase = true)
                                }?.first ?: selectedSection
                                SimpleDropdownField(
                                    label = p10Label(hi, "सेक्शन", "Section"),
                                    selectedValue = selSecLabel,
                                    options = secOptions.map { it.first },
                                    onSelected = { picked ->
                                        selectedSection = secOptions.firstOrNull { it.first == picked }?.second ?: "ALL"
                                    },
                                    testTag = "phase17_section_picker"
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ResultAnalysisExamFilter.entries.forEach { exam ->
                                GlassChip(
                                    label = suiteUiStr(hi, exam.labelHi, exam.labelEn),
                                    selected = selectedExam == exam,
                                    onClick = { selectedExam = exam },
                                    modifier = Modifier.testTag("phase17_exam_${exam.key.lowercase(Locale.US)}")
                                )
                            }
                        }

                        if (scopedData.isTeacherRestricted) {
                            val scopeHint = if (scopedData.allowedClasses.isEmpty()) {
                                p10Label(
                                    hi,
                                    "आपको अभी कोई कक्षा या विषय असाइन नहीं है, इसलिए कोई डेटा नहीं दिख रहा है।",
                                    "No classes or subjects are assigned to you yet, so no results are shown."
                                )
                            } else {
                                p10Label(
                                    hi,
                                    "टीचर दायरा: केवल आपकी असाइन कक्षाओं व विषयों (${scopedData.allowedClasses.joinToString(", ")}) का विश्लेषण दिख रहा है।",
                                    "Teacher scope: Showing analysis only for your assigned classes and subjects (${scopedData.allowedClasses.joinToString(", ")})."
                                )
                            }
                            StatusMessageBox(
                                tone = StatusMessageTone.INFO,
                                message = scopeHint,
                                cornerRadius = radii.sm,
                                contentPadding = 8.dp
                            )
                        }
                    }
                }

                if (bundle.hasIncompleteMarks && selectedTab != ResultAnalysisTab.MISSING) {
                    val incompleteMessage = suiteUiFmt(hi, "अंक अधूरे हैं: {0}/{1} प्रविष्टियाँ बाकी ({2} छात्र बिना अंक)।", "Marks incomplete: {0}/{1} entries missing ({2} student(s) pending).", bundle.missingEntries, bundle.totalExpectedEntries, bundle.overview.pendingCount)
                    StatusMessageBox(
                        tone = StatusMessageTone.WARNING,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("phase17_incomplete_marks_banner")
                    ) { palette ->
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = palette.iconTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = incompleteMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.contentColor
                                        )
                                    }
                                    SecondaryButton(
                                        text = p10Label(hi, "देखें", "View Missing"),
                                        onClick = { selectedTab = ResultAnalysisTab.MISSING },
                                        isHindi = hi,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("result_analysis_view_missing_button")
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = palette.iconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = incompleteMessage,
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                        color = palette.contentColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SecondaryButton(
                                        text = p10Label(hi, "देखें", "View Missing"),
                                        onClick = { selectedTab = ResultAnalysisTab.MISSING },
                                        isHindi = hi,
                                        modifier = Modifier.testTag("result_analysis_view_missing_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    ResultAnalysisTab.OVERVIEW -> OverviewTabContent(
                        bundle = bundle,
                        hi = hi,
                        onExportPdf = {
                            viewModel.generateResultAnalysisPdfAndPreview(
                                type = ResultAnalysisPdfType.CLASS_SUMMARY,
                                session = selectedSession,
                                bundle = bundle
                            )
                        }
                    )

                    ResultAnalysisTab.TOPPERS -> ToppersTabContent(
                        bundle = bundle,
                        hi = hi,
                        topperScope = topperScope,
                        onScopeChange = { topperScope = it },
                        topNInput = topNInput,
                        onTopNInputChange = { topNInput = it },
                        tieRule = tieRule,
                        onTieRuleChange = { tieRule = it },
                        isTeacherRestricted = scopedData.isTeacherRestricted,
                        onExportPdf = {
                            viewModel.generateResultAnalysisPdfAndPreview(
                                type = ResultAnalysisPdfType.TOPPERS,
                                session = selectedSession,
                                bundle = bundle,
                                topperScope = topperScope,
                                topN = topN,
                                tieRule = tieRule
                            )
                        }
                    )

                    ResultAnalysisTab.SUBJECTS -> SubjectsTabContent(
                        bundle = bundle,
                        hi = hi,
                        onExportPdf = {
                            viewModel.generateResultAnalysisPdfAndPreview(
                                type = ResultAnalysisPdfType.SUBJECT_ANALYSIS,
                                session = selectedSession,
                                bundle = bundle
                            )
                        }
                    )

                    ResultAnalysisTab.WEAK -> WeakStudentsTabContent(
                        bundle = bundle,
                        hi = hi,
                        thresholdInput = weakThresholdInput,
                        onThresholdChange = { weakThresholdInput = it },
                        filterMode = weakFilterMode,
                        onFilterModeChange = { weakFilterMode = it },
                        onOpenStudentProgress = { stId ->
                            selectedProgressStudentId = stId
                            selectedTab = ResultAnalysisTab.PROGRESS
                        },
                        onExportPdf = {
                            viewModel.generateResultAnalysisPdfAndPreview(
                                type = ResultAnalysisPdfType.WEAK_STUDENTS,
                                session = selectedSession,
                                bundle = bundle,
                                weakThresholdPercent = weakThreshold,
                                weakFilterMode = weakFilterMode
                            )
                        }
                    )

                    ResultAnalysisTab.PROGRESS -> {
                        val depthFlags by AcademicDepthFlags.state.collectAsStateWithLifecycle()
                        val depthPrefs = remember(context) { AcademicDepthPrefsStore(context) }
                        var ownerOverrideIds by remember { mutableStateOf(emptySet<Long>()) }
                        val progressStudent = activeProgressStudent
                        val withholdDecision = if (depthFlags.resultFeeWithholdEnabled && progressStudent != null) {
                            val policy = remember(uiState.activeOrgId, activeSchoolDocId) {
                                depthPrefs.loadResultFeeWithholdPolicy(uiState.activeOrgId, activeSchoolDocId)
                            }
                            val feeDueRs = remember(progressStudent.id, uiState.feeReceipts, uiState.feeStructures) {
                                uiState.computeStudentFeeAccount(progressStudent).totalRemainingDue
                            }
                            ResultFeeWithholdEngine.evaluate(
                                featureFlagEnabled = depthFlags.resultFeeWithholdEnabled,
                                policy = policy,
                                totalRemainingDueRs = feeDueRs,
                                isOwnerOrAdmin = uiState.isAdmin,
                                ownerOverrideActive = progressStudent.id in ownerOverrideIds
                            )
                        } else {
                            null
                        }
                        StudentProgressTabContent(
                            hi = hi,
                            schoolName = activeSchool.name,
                            session = selectedSession,
                            searchQuery = studentSearchQuery,
                            onSearchChange = { studentSearchQuery = it },
                            candidateStudents = candidateProgressStudents,
                            progress = studentProgressReport,
                            onSelectStudent = { selectedProgressStudentId = it },
                            withholdDecision = withholdDecision,
                            onOwnerOverrideHold = if (progressStudent != null && uiState.isAdmin) {
                                { ownerOverrideIds = ownerOverrideIds + progressStudent.id }
                            } else null,
                            onCopyMessage = { msg ->
                                WhatsAppIntentLauncher.copyToClipboard(context, "Guardian Progress", msg)
                                viewModel.feedbackController.showSuccess(
                                    p10ResId(R.string.feedback_message_copied, R.string.feedback_message_copied_hi, R.string.feedback_message_copied_en, hi)
                                )
                            },
                            onShareMessage = { msg ->
                                val stu = activeProgressStudent
                                val stuDocId = stu?.let { uiState.studentDocIdFor(it.id) }.orEmpty()
                                waController.share(
                                    WhatsAppShareRequest(
                                        schoolDocId = activeSchoolDocId,
                                        studentDocId = stuDocId,
                                        studentName = stu?.name.orEmpty(),
                                        className = stu?.className.orEmpty(),
                                        section = stu?.section.orEmpty(),
                                        guardianName = stu?.fatherName?.ifBlank { stu.motherName }.orEmpty(),
                                        rawMobile = stu?.mobile?.ifBlank { stu.secondMobile }.orEmpty(),
                                        messageType = WhatsAppMessageType.RESULT_MARKSHEET_READY,
                                        contextDetail = "${selectedSession}_${selectedExam.name}",
                                        initialMessage = msg,
                                        allowDirectShareWithoutPhone = true
                                    )
                                )
                            },
                            onExportPdf = { rep ->
                                viewModel.generateResultAnalysisPdfAndPreview(
                                    type = ResultAnalysisPdfType.STUDENT_PROGRESS,
                                    session = selectedSession,
                                    studentProgress = rep
                                )
                            }
                        )
                    }

                    ResultAnalysisTab.COMPARE -> ComparisonTabContent(
                        bundle = bundle,
                        hi = hi,
                        mode = comparisonMode,
                        onModeChange = { comparisonMode = it },
                        onExportPdf = {
                            viewModel.generateResultAnalysisPdfAndPreview(
                                type = ResultAnalysisPdfType.CLASS_SUMMARY,
                                session = selectedSession,
                                bundle = bundle
                            )
                        }
                    )

                    ResultAnalysisTab.MISSING -> MissingMarksTabContent(
                        bundle = bundle,
                        hi = hi
                    )
                }
            }
        }
    }

    if (showPdfMenuDialog) {
        GlassDialog(
            onDismissRequest = { showPdfMenuDialog = false },
            title = p10Label(hi, "ऑफलाइन A4 PDF चुनें", "Choose A4 PDF Report"),
            confirmLabel = p10Label(hi, "बंद करें", "Close"),
            onConfirm = { showPdfMenuDialog = false },
            dismissLabel = null,
            onDismiss = null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PdfChoiceButton(
                    title = p10Label(hi, "कक्षा रिज़ल्ट सारांश PDF", "Class Result Summary PDF"),
                    onClick = {
                        showPdfMenuDialog = false
                        viewModel.generateResultAnalysisPdfAndPreview(
                            type = ResultAnalysisPdfType.CLASS_SUMMARY,
                            session = selectedSession,
                            bundle = bundle
                        )
                    }
                )
                PdfChoiceButton(
                    title = p10Label(hi, "टॉपर्स सूची PDF", "Topper List PDF"),
                    onClick = {
                        showPdfMenuDialog = false
                        viewModel.generateResultAnalysisPdfAndPreview(
                            type = ResultAnalysisPdfType.TOPPERS,
                            session = selectedSession,
                            bundle = bundle,
                            topperScope = topperScope,
                            topN = topN,
                            tieRule = tieRule
                        )
                    }
                )
                PdfChoiceButton(
                    title = p10Label(hi, "विषयवार विश्लेषण PDF", "Subject-Wise Analysis PDF"),
                    onClick = {
                        showPdfMenuDialog = false
                        viewModel.generateResultAnalysisPdfAndPreview(
                            type = ResultAnalysisPdfType.SUBJECT_ANALYSIS,
                            session = selectedSession,
                            bundle = bundle
                        )
                    }
                )
                PdfChoiceButton(
                    title = p10Label(hi, "कमज़ोर छात्रों की सूची PDF", "Weak Students List PDF"),
                    onClick = {
                        showPdfMenuDialog = false
                        viewModel.generateResultAnalysisPdfAndPreview(
                            type = ResultAnalysisPdfType.WEAK_STUDENTS,
                            session = selectedSession,
                            bundle = bundle,
                            weakThresholdPercent = weakThreshold,
                            weakFilterMode = weakFilterMode
                        )
                    }
                )
                if (studentProgressReport != null) {
                    PdfChoiceButton(
                        title = suiteUiFmt(hi, "छात्र प्रगति शीट: {0}", "Student Progress Sheet: {0}", studentProgressReport.student.name),
                        onClick = {
                            showPdfMenuDialog = false
                            viewModel.generateResultAnalysisPdfAndPreview(
                                type = ResultAnalysisPdfType.STUDENT_PROGRESS,
                                session = selectedSession,
                                studentProgress = studentProgressReport
                            )
                        }
                    )
                }
            }
        }
    }

    if (showCsvMenuDialog) {
        GlassDialog(
            onDismissRequest = { showCsvMenuDialog = false },
            title = p10Label(hi, "रिज़ल्ट विश्लेषण CSV एक्सपोर्ट", "Export Result Analysis CSV"),
            confirmLabel = p10Label(hi, "बंद करें", "Close"),
            onConfirm = { showCsvMenuDialog = false },
            dismissLabel = null,
            onDismiss = null
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = p10Label(
                        hi,
                        "इसमें ओवरव्यू, ग्रेड वितरण, टॉपर्स, विषयवार विश्लेषण, कमज़ोर छात्र और तुलना तालिका शामिल होगी।",
                        "Includes Class Overview, Grade Distribution, Toppers, Subject Analysis, Weak Students, and Comparison."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                PrimaryButton(
                    text = p10Label(hi, "फ़ोन में सेव करें (.csv)", "Save CSV to Device"),
                    onClick = {
                        showCsvMenuDialog = false
                        val safeSes = selectedSession.replace(Regex("[^A-Za-z0-9_-]"), "_")
                        saveCsvLauncher.launch("Result_Analysis_${safeSes}_${bundle.examFilter.key}.csv")
                    },
                    leadingIcon = Icons.Default.Download,
                    isHindi = hi,
                    modifier = Modifier.fillMaxWidth()
                )
                SecondaryButton(
                    text = p10Label(hi, "CSV शेयर करें", "Share CSV"),
                    onClick = {
                        showCsvMenuDialog = false
                        viewModel.shareResultAnalysisCsv(selectedSession, bundle)
                    },
                    leadingIcon = Icons.Default.Share,
                    isHindi = hi,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PdfChoiceButton(title: String, onClick: () -> Unit) {
    SecondaryButton(
        text = title,
        onClick = onClick,
        leadingIcon = Icons.Default.PictureAsPdf,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun SimpleDropdownField(
    label: String,
    selectedValue: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    testTag: String
) {
    CompactDropdownSelector(
        label = label,
        selectedValue = selectedValue,
        options = options,
        onSelect = onSelected,
        modifier = Modifier.fillMaxWidth(),
        testTag = testTag
    )
}

@Composable
internal fun EmptyAnalysisCard(message: String, isHindi: Boolean = false) {
    DesignEmptyState(
        message = message,
        icon = Icons.Default.Analytics,
        isHindi = isHindi
    )
}
