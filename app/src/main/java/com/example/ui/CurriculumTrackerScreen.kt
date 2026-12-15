package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ChapterStatus
import com.example.domain.CurriculumAccessEvaluator
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumDashboardSummary
import com.example.domain.CurriculumDateMath
import com.example.domain.CurriculumLimits
import com.example.domain.CurriculumPaceStatus
import com.example.domain.CurriculumPlanProgress
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumProgressEngine
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.OrgRole
import com.example.domain.TeacherCurriculumReminders
import com.example.domain.TeacherProfile
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LogoLoadingCard
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.CurriculumPdfExporter
import com.example.util.PdfExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CurriculumTab(val en: String, val hi: String, val tag: String) {
    DASHBOARD("Dashboard", "डैशबोर्ड", "curriculum_tab_dashboard"),
    PLANS("Plans & Setup", "योजना व सेटअप", "curriculum_tab_plans")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumTrackerScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canManage = uiState.canManageCurriculum
    val isTeacherOnly = !canManage && uiState.accessProfile?.role == OrgRole.TEACHER

    var selectedPlanId by remember { mutableStateOf<String?>(null) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var filterClass by remember { mutableStateOf<String?>(null) }
    var filterTeacherId by remember { mutableStateOf<String?>(null) }

    // Dialog states
    var progressDialogTarget by remember { mutableStateOf<Pair<CurriculumPlanRecord, CurriculumChapter>?>(null) }
    var showCreatePlanDialog by remember { mutableStateOf(false) }
    var chapterEditTarget by remember { mutableStateOf<Pair<CurriculumPlanRecord, CurriculumChapter?>?>(null) }
    var showCopyPlanDialog by remember { mutableStateOf(false) }
    var copyPreselectedPlan by remember { mutableStateOf<CurriculumPlanRecord?>(null) }
    var showCsvImportDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var saveTemplatePlan by remember { mutableStateOf<CurriculumPlanRecord?>(null) }
    var showThresholdsDialog by remember { mutableStateOf(false) }
    var deletePlanConfirm by remember { mutableStateOf<CurriculumPlanRecord?>(null) }

    val handleBack: () -> Unit = {
        if (selectedPlanId != null) {
            selectedPlanId = null
        } else {
            onBack()
        }
    }
    BackHandler(onBack = handleBack)

    LaunchedEffect(schoolDocId, session) {
        viewModel.loadCurriculumForActiveSchool()
    }

    if (!uiState.canAccessCurriculum) {
        GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                GlassTopBar(
                    title = p10Label(hi, "पाठ्यक्रम व सिलेबस", "Curriculum & Syllabus"),
                    onNavigationClick = onBack,
                    backTestTag = "curriculum_back_btn"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = p10Label(hi, "पाठ्यक्रम की अनुमति नहीं है", "No Access to Curriculum Tracker"),
                        message = p10Label(
                            hi,
                            "कृपया स्कूल Owner से इस स्कूल की अनुमति या अपनी विषय असाइनमेंट जाँचने के लिए कहें।",
                            "Please ask the school Owner to grant access or assign your classes & subjects."
                        ),
                        icon = Icons.Default.WarningAmber,
                        actionLabel = p10Label(hi, "वापस जाएँ", "Go Back"),
                        onAction = onBack
                    )
                }
            }
        }
        return
    }

    val allSchoolPlans = remember(uiState.curriculumPlansBySchool, schoolDocId) {
        uiState.curriculumPlansForSchool(schoolDocId)
    }
    val visibleSessionPlans = remember(
        uiState.curriculumPlansBySchool,
        schoolDocId,
        session,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope
    ) {
        uiState.visibleCurriculumPlansForActiveSession(schoolDocId)
    }
    val thresholds = remember(uiState.curriculumSettingsBySchool, schoolDocId) {
        uiState.curriculumSettingsForSchool(schoolDocId)
    }
    val templates = remember(uiState.curriculumTemplatesBySchool, schoolDocId) {
        uiState.curriculumTemplatesForSchool(schoolDocId)
    }
    val todayIso = remember { CurriculumDateMath.todayIstIso() }
    val selectedPlan = remember(selectedPlanId, visibleSessionPlans) {
        selectedPlanId?.let { id -> visibleSessionPlans.firstOrNull { it.id == id } }
    }
    val schoolTeachers = remember(uiState.teachers, schoolDocId) {
        uiState.teachers.filter { it.schoolIds.isEmpty() || schoolDocId in it.schoolIds }
    }

    val dashboardSummary = remember(
        visibleSessionPlans,
        schoolDocId,
        session,
        todayIso,
        thresholds,
        schoolTeachers,
        uiState.classAssignments,
        filterClass,
        filterTeacherId,
        uiState.activeSchoolAliasSet
    ) {
        CurriculumProgressEngine.buildDashboardSummary(
            plans = visibleSessionPlans,
            schoolId = schoolDocId,
            session = session,
            todayIso = todayIso,
            thresholds = thresholds,
            teachers = schoolTeachers,
            classAssignments = uiState.classAssignments,
            filterClassName = filterClass,
            filterTeacherId = filterTeacherId,
            aliasSet = uiState.activeSchoolAliasSet
        )
    }

    val teacherReminders = remember(visibleSessionPlans, todayIso) {
        CurriculumProgressEngine.computeTeacherReminders(visibleSessionPlans, todayIso)
    }

    val exportPlanPdf: (CurriculumPlanRecord, Boolean) -> Unit = { planToExport, printInsteadOfShare ->
        val progressForPdf = CurriculumProgressEngine.evaluatePlan(
            plan = planToExport,
            todayIso = todayIso,
            thresholds = thresholds
        )
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                CurriculumPdfExporter.generatePlanPdf(
                    context = context,
                    school = uiState.activeSchool,
                    plan = planToExport,
                    progress = progressForPdf,
                    todayIso = todayIso
                )
            }
            result.onSuccess { file ->
                if (printInsteadOfShare) {
                    PdfExportHelper.printPdfFile(
                        context = context,
                        file = file,
                        jobName = "Syllabus ${planToExport.className} ${planToExport.subjectName}",
                        isLandscape = false
                    )
                } else {
                    PdfExportHelper.shareFile(
                        context = context,
                        file = file,
                        mimeType = "application/pdf",
                        chooserTitle = "Share Syllabus Plan (PDF)"
                    )
                }
            }
        }
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            GlassTopBar(
                title = if (selectedPlan != null) {
                    "Class ${selectedPlan.className} • ${selectedPlan.subjectName}"
                } else {
                    p10Label(hi, "पाठ्यक्रम व सिलेबस", "Curriculum & Syllabus")
                },
                subtitle = if (selectedPlan != null) {
                    "${uiState.activeSchool.name} • $session"
                } else {
                    "${uiState.activeSchool.name} • ${p10Label(hi, "सत्र", "Session")} $session"
                },
                onNavigationClick = handleBack,
                backTestTag = "curriculum_back_btn",
                actions = {
                    IconButton(
                        onClick = { viewModel.loadCurriculumForActiveSchool(forceRefresh = true) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("curriculum_refresh_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = p10Label(hi, "रिफ्रेश करें", "Refresh"),
                            tint = colors.textPrimary
                        )
                    }
                }
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = hi,
                modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xs)
            )

            // Undo banner whenever a teacher or manager just toggled chapter progress
            uiState.lastCurriculumUndo?.let { undoSnap ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.lg, vertical = spacing.xs)
                ) {
                    StatusMessageBox(
                        tone = StatusMessageTone.INFO,
                        title = p10Label(
                            hi,
                            "अध्याय अपडेट हुआ: ${undoSnap.chapterTitle}",
                            "Updated: ${undoSnap.chapterTitle}"
                        ),
                        message = p10Label(
                            hi,
                            "स्थिति: ${undoSnap.updatedChapter.status.labelHi}",
                            "Status: ${undoSnap.updatedChapter.status.labelEn}"
                        ),
                        modifier = Modifier.testTag("curriculum_undo_banner")
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(hi, "पूर्ववत करें (Undo)", "Undo"),
                                onClick = { viewModel.undoLastCurriculumChapterChange() },
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.AutoMirrored.Filled.Undo,
                                modifier = Modifier.testTag("curriculum_undo_btn")
                            )
                            GlassButton(
                                text = p10Label(hi, "बंद करें", "Dismiss"),
                                onClick = { viewModel.dismissCurriculumUndo() },
                                variant = GlassButtonVariant.Text
                            )
                        }
                    }
                }
            }

            if (selectedPlan == null && !isTeacherOnly) {
                GlassScrollableTabStrip(
                    selectedTabIndex = selectedTabIndex,
                    tabs = CurriculumTab.entries.map {
                        p10Label(hi, it.hi, it.en) to it.tag
                    },
                    onSelectTab = { selectedTabIndex = it }
                )
            }

            if (uiState.isLoadingCurriculum && visibleSessionPlans.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    LogoLoadingCard(
                        message = p10Label(hi, "पाठ्यक्रम लोड हो रहा है…", "Loading curriculum plans…"),
                        isHindi = hi
                    )
                }
            } else if (selectedPlan != null) {
                val canUpdateSelectedProgress = remember(
                    uiState.accessProfile,
                    uiState.effectiveOwnTeacherScope,
                    selectedPlan,
                    uiState.activeSchoolAliasSet
                ) {
                    uiState.activeOrg == null || CurriculumAccessEvaluator.canUpdateChapterProgress(
                        member = uiState.accessProfile,
                        teacherScope = uiState.effectiveOwnTeacherScope,
                        schoolId = selectedPlan.schoolId,
                        className = selectedPlan.className,
                        subjectName = selectedPlan.subjectName,
                        aliasSet = uiState.activeSchoolAliasSet
                    )
                }
                val selectedProgress = remember(selectedPlan, todayIso, thresholds) {
                    CurriculumProgressEngine.evaluatePlan(selectedPlan, todayIso, thresholds)
                }
                CurriculumPlanDetailContent(
                    plan = selectedPlan,
                    progress = selectedProgress,
                    canManage = canManage,
                    canUpdateProgress = canUpdateSelectedProgress,
                    isHindi = hi,
                    onTapChapterProgress = { chapter ->
                        if (canUpdateSelectedProgress) {
                            progressDialogTarget = selectedPlan to chapter
                        }
                    },
                    onAddChapter = { chapterEditTarget = selectedPlan to null },
                    onEditChapter = { chapter -> chapterEditTarget = selectedPlan to chapter },
                    onMoveChapter = { idx, delta ->
                        val targetIdx = idx + delta
                        if (targetIdx in selectedPlan.chapters.indices) {
                            val mutable = selectedPlan.chapters.toMutableList()
                            val item = mutable.removeAt(idx)
                            mutable.add(targetIdx, item)
                            val reordered = mutable.mapIndexed { i, ch -> ch.copy(order = i + 1) }
                            viewModel.saveCurriculumPlan(selectedPlan.copy(chapters = reordered))
                        }
                    },
                    onDeleteChapter = { chapter ->
                        val remaining = selectedPlan.chapters
                            .filterNot { it.id == chapter.id }
                            .mapIndexed { i, ch -> ch.copy(order = i + 1) }
                        viewModel.saveCurriculumPlan(selectedPlan.copy(chapters = remaining))
                    },
                    onSaveAsTemplate = { saveTemplatePlan = selectedPlan },
                    onCopyPlan = {
                        copyPreselectedPlan = selectedPlan
                        showCopyPlanDialog = true
                    },
                    onDeletePlan = { deletePlanConfirm = selectedPlan },
                    onSharePdf = {
                        exportPlanPdf(selectedPlan, false)
                    },
                    onPrintPdf = {
                        exportPlanPdf(selectedPlan, true)
                    }
                )
            } else if (isTeacherOnly) {
                val teacherProgressRows = remember(visibleSessionPlans, todayIso, thresholds) {
                    visibleSessionPlans.map { plan ->
                        CurriculumProgressEngine.evaluatePlan(plan, todayIso, thresholds)
                    }
                }
                CurriculumTeacherContent(
                    planProgressList = teacherProgressRows,
                    reminders = teacherReminders,
                    isHindi = hi,
                    onOpenPlan = { selectedPlanId = it.id },
                    onQuickTapChapter = { plan, chapter ->
                        progressDialogTarget = plan to chapter
                    },
                    onSharePdf = { plan ->
                        exportPlanPdf(plan, false)
                    }
                )
            } else if (selectedTabIndex == CurriculumTab.DASHBOARD.ordinal) {
                val classFilterOptions = remember(visibleSessionPlans, uiState.activeSchoolClassNames) {
                    (uiState.activeSchoolClassNames + visibleSessionPlans.map { it.className })
                        .filter { it.isNotBlank() }
                        .distinct()
                }
                CurriculumDashboardContent(
                    summary = dashboardSummary,
                    thresholds = thresholds,
                    classFilterOptions = classFilterOptions,
                    teachers = schoolTeachers,
                    selectedClassFilter = filterClass,
                    selectedTeacherFilterId = filterTeacherId,
                    canManage = canManage,
                    isHindi = hi,
                    onSelectClassFilter = { filterClass = it },
                    onSelectTeacherFilter = { filterTeacherId = it },
                    onOpenPlan = { selectedPlanId = it.id },
                    onOpenThresholds = { showThresholdsDialog = true },
                    onOpenCreatePlan = { showCreatePlanDialog = true },
                    onOpenCsvImport = { showCsvImportDialog = true }
                )
            } else {
                CurriculumManagePlansContent(
                    plans = visibleSessionPlans,
                    todayIso = todayIso,
                    thresholds = thresholds,
                    templateCount = templates.size,
                    canManage = canManage,
                    isHindi = hi,
                    onOpenPlan = { selectedPlanId = it.id },
                    onCreatePlan = { showCreatePlanDialog = true },
                    onImportCsv = { showCsvImportDialog = true },
                    onCopyPlan = {
                        copyPreselectedPlan = null
                        showCopyPlanDialog = true
                    },
                    onOpenTemplates = { showTemplatesDialog = true },
                    onSharePdf = { plan ->
                        exportPlanPdf(plan, false)
                    }
                )
            }
        }
    }

    // ---- Dialogs ----
    progressDialogTarget?.let { (plan, chapter) ->
        CurriculumChapterProgressDialog(
            plan = plan,
            chapter = chapter,
            isHindi = hi,
            onDismiss = { progressDialogTarget = null },
            onSave = { status, completedDate, note ->
                viewModel.updateCurriculumChapterProgress(
                    plan = plan,
                    chapterId = chapter.id,
                    newStatus = status,
                    actualCompletedDate = completedDate,
                    teacherNote = note
                ) { ok, _ ->
                    if (ok) progressDialogTarget = null
                }
            }
        )
    }

    if (showCreatePlanDialog) {
        CurriculumCreatePlanDialog(
            schoolDocId = schoolDocId,
            session = session,
            availableClasses = uiState.activeSchoolClassNames,
            subjectsForClass = { cls -> uiState.subjectsForClass(cls) },
            isHindi = hi,
            onDismiss = { showCreatePlanDialog = false },
            onCreate = { className, subjectName ->
                val docId = CurriculumPlanRecord.makeDocId(schoolDocId, session, className, subjectName)
                val existing = visibleSessionPlans.firstOrNull { it.id == docId }
                if (existing != null) {
                    showCreatePlanDialog = false
                    selectedPlanId = existing.id
                } else {
                    val newPlan = CurriculumPlanRecord(
                        id = docId,
                        schoolId = schoolDocId,
                        session = session,
                        className = className,
                        subjectName = subjectName
                    )
                    viewModel.saveCurriculumPlan(newPlan) { ok, _ ->
                        if (ok) {
                            showCreatePlanDialog = false
                            selectedPlanId = docId
                        }
                    }
                }
            }
        )
    }

    chapterEditTarget?.let { (plan, editingChapter) ->
        CurriculumChapterEditDialog(
            existingChapter = editingChapter,
            isHindi = hi,
            onDismiss = { chapterEditTarget = null },
            onSave = { updated ->
                val nextList = if (editingChapter == null) {
                    if (plan.chapters.size >= CurriculumLimits.MAX_CHAPTERS_PER_PLAN) {
                        plan.chapters
                    } else {
                        plan.chapters + updated.copy(order = plan.chapters.size + 1)
                    }
                } else {
                    plan.chapters.map { if (it.id == editingChapter.id) updated.copy(order = editingChapter.order) else it }
                }
                viewModel.saveCurriculumPlan(plan.copy(chapters = nextList)) { ok, _ ->
                    if (ok) chapterEditTarget = null
                }
            }
        )
    }

    if (showCopyPlanDialog) {
        CurriculumCopyPlanDialog(
            allPlans = allSchoolPlans,
            preselectedPlan = copyPreselectedPlan,
            activeSession = session,
            availableClasses = uiState.activeSchoolClassNames,
            subjectsForClass = { cls -> uiState.subjectsForClass(cls) },
            isHindi = hi,
            onDismiss = {
                showCopyPlanDialog = false
                copyPreselectedPlan = null
            },
            onCopy = { src, targetSession, targetClass, targetSubject, shiftYears, shiftDays ->
                viewModel.copyCurriculumPlanWithDateShift(
                    sourcePlan = src,
                    targetSession = targetSession,
                    targetClassName = targetClass,
                    targetSubjectName = targetSubject,
                    shiftYears = shiftYears,
                    shiftDays = shiftDays
                ) { ok, _ ->
                    if (ok) {
                        showCopyPlanDialog = false
                        copyPreselectedPlan = null
                    }
                }
            }
        )
    }

    if (showCsvImportDialog) {
        CurriculumCsvImportDialog(
            session = session,
            isHindi = hi,
            onPreview = { csv -> viewModel.previewCurriculumCsv(csv) },
            onImport = { result, done ->
                viewModel.applyCurriculumCsvImport(result) { savedCount, err ->
                    done(savedCount, err)
                    if (savedCount > 0 && err == null) {
                        showCsvImportDialog = false
                    }
                }
            },
            onDismiss = { showCsvImportDialog = false }
        )
    }

    if (showTemplatesDialog) {
        CurriculumTemplatesDialog(
            templates = templates,
            availableClasses = uiState.activeSchoolClassNames,
            subjectsForClass = { cls -> uiState.subjectsForClass(cls) },
            isHindi = hi,
            onApply = { tpl, cls, sub, done ->
                viewModel.applyCurriculumTemplateToClassSubject(tpl, cls, sub) { ok, err ->
                    done(ok, err)
                }
            },
            onDelete = { tpl -> viewModel.deleteCurriculumTemplate(tpl) },
            onDismiss = { showTemplatesDialog = false }
        )
    }

    saveTemplatePlan?.let { plan ->
        CurriculumSaveTemplateDialog(
            plan = plan,
            isHindi = hi,
            onDismiss = { saveTemplatePlan = null },
            onSave = { name, desc, keepDates ->
                viewModel.saveCurriculumTemplateFromPlan(plan, name, desc, keepDates) { ok, _ ->
                    if (ok) saveTemplatePlan = null
                }
            }
        )
    }

    if (showThresholdsDialog) {
        CurriculumThresholdsDialog(
            current = thresholds,
            isHindi = hi,
            onDismiss = { showThresholdsDialog = false },
            onSave = { slight, behind ->
                viewModel.saveCurriculumThresholdSettings(slight, behind) { ok, _ ->
                    if (ok) showThresholdsDialog = false
                }
            }
        )
    }

    deletePlanConfirm?.let { plan ->
        GlassDialog(
            onDismissRequest = { deletePlanConfirm = null },
            title = p10Label(hi, "पाठ्यक्रम योजना हटाएँ?", "Delete Curriculum Plan?"),
            confirmLabel = p10Label(hi, "हटाएँ", "Delete"),
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            isDestructiveConfirm = true,
            onConfirm = {
                viewModel.deleteCurriculumPlan(plan) { ok, _ ->
                    if (ok) {
                        deletePlanConfirm = null
                        if (selectedPlanId == plan.id) selectedPlanId = null
                    }
                }
            }
        ) {
            Text(
                text = p10Label(
                    hi,
                    "Class ${plan.className} • ${plan.subjectName} (${plan.session}) के सभी ${plan.chapters.size} अध्याय हट जाएँगे।",
                    "All ${plan.chapters.size} chapters for Class ${plan.className} • ${plan.subjectName} (${plan.session}) will be removed."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }
}

// =============================================================================
// STATELESS TEACHER CONTENT (Testable in Robolectric / Compose UI tests)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumTeacherContent(
    planProgressList: List<CurriculumPlanProgress>,
    reminders: TeacherCurriculumReminders,
    isHindi: Boolean,
    onOpenPlan: (CurriculumPlanRecord) -> Unit,
    onQuickTapChapter: (CurriculumPlanRecord, CurriculumChapter) -> Unit,
    onSharePdf: (CurriculumPlanRecord) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("curriculum_teacher_list"),
        contentPadding = PaddingValues(
            start = spacing.lg,
            end = spacing.lg,
            top = spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        if (reminders.hasAny) {
            item(key = "teacher_reminders_card") {
                StatusMessageBox(
                    tone = if (reminders.overdueChapters.isNotEmpty()) StatusMessageTone.WARNING else StatusMessageTone.INFO,
                    title = p10Label(
                        isHindi,
                        "इस सप्ताह: ${reminders.thisWeekChapters.size} • शेष/विलंबित: ${reminders.overdueChapters.size}",
                        "This week: ${reminders.thisWeekChapters.size} • Overdue: ${reminders.overdueChapters.size}"
                    ),
                    message = p10Label(
                        isHindi,
                        "अध्याय पर टैप करके स्थिति (In Progress / Completed) अपडेट करें।",
                        "Tap any chapter below to update status (In Progress / Completed)."
                    ),
                    modifier = Modifier.testTag("curriculum_teacher_reminders_box")
                )
            }
        }

        if (planProgressList.isEmpty()) {
            item(key = "teacher_empty") {
                EmptyState(
                    title = p10Label(
                        isHindi,
                        "आपके विषयों की कोई सिलेबस योजना नहीं है",
                        "No Syllabus Plans Assigned Yet"
                    ),
                    message = p10Label(
                        isHindi,
                        "आपके निर्धारित कक्षा व विषयों के लिए अभी पाठ्यक्रम योजना नहीं बनाई गई है। प्रधानाचार्य या स्कूल स्वामी से सिलेबस जोड़ने के लिए कहें।",
                        "No curriculum plan has been created yet for your assigned classes & subjects. Ask your Principal or Owner to set up the syllabus."
                    ),
                    icon = Icons.Default.MenuBook,
                    modifier = Modifier.testTag("curriculum_teacher_empty_state")
                )
            }
        } else {
            items(planProgressList, key = { it.plan.id }) { row ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("curriculum_teacher_plan_${row.plan.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdaptiveTitleText(
                                    text = "Class ${row.plan.className} • ${row.plan.subjectName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "पूर्ण: ${row.completedChapters}/${row.totalChapters} (${row.completedPercent}%) • अपेक्षित: ${row.expectedPercent}%",
                                        "Done: ${row.completedChapters}/${row.totalChapters} (${row.completedPercent}%) • Expected: ${row.expectedPercent}%"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            CurriculumPacePill(status = row.paceStatus, isHindi = isHindi)
                        }

                        LinearProgressIndicator(
                            progress = { (row.completedPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(DesignTokens.Spacing.xs)),
                            color = paceColorFor(row.paceStatus, colors),
                            trackColor = colors.solidBorder.copy(alpha = 0.35f)
                        )

                        // Quick preview of up to 3 upcoming/incomplete chapters
                        val previewChapters = row.plan.chapters
                            .filter { it.status != ChapterStatus.COMPLETED }
                            .take(3)
                        if (previewChapters.isNotEmpty()) {
                            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))
                            previewChapters.forEach { ch ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(AppTheme.radii.xs))
                                        .clickable { onQuickTapChapter(row.plan, ch) }
                                        .padding(horizontal = spacing.xs, vertical = spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    ChapterStatusIcon(ch.status)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${ch.order}. ${ch.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (ch.plannedEndDate.isNotBlank()) {
                                            Text(
                                                text = p10Label(
                                                    isHindi,
                                                    "लक्ष्य तिथि: ${ch.plannedEndDate}",
                                                    "Planned end: ${ch.plannedEndDate}"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "सभी अध्याय खोलें", "Open All Chapters"),
                                onClick = { onOpenPlan(row.plan) },
                                variant = GlassButtonVariant.Primary
                            )
                            GlassButton(
                                text = p10Label(isHindi, "PDF शेयर", "Share PDF"),
                                onClick = { onSharePdf(row.plan) },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Share
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// STATELESS PRINCIPAL / OWNER DASHBOARD (Testable in Robolectric / Compose UI)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumDashboardContent(
    summary: CurriculumDashboardSummary,
    thresholds: CurriculumThresholdSettings,
    classFilterOptions: List<String>,
    teachers: List<TeacherProfile>,
    selectedClassFilter: String?,
    selectedTeacherFilterId: String?,
    canManage: Boolean,
    isHindi: Boolean,
    onSelectClassFilter: (String?) -> Unit,
    onSelectTeacherFilter: (String?) -> Unit,
    onOpenPlan: (CurriculumPlanRecord) -> Unit,
    onOpenThresholds: () -> Unit,
    onOpenCreatePlan: () -> Unit,
    onOpenCsvImport: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val bottomPadding = rememberScrollBottomPadding()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("curriculum_dashboard_list"),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // KPI Summary Card
            item(key = "kpi_summary") {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("curriculum_kpi_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdaptiveTitleText(
                                    text = p10Label(isHindi, "सिलेबस प्रगति सारांश", "Syllabus Pace Overview"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "औसत पूर्ण: ${summary.averageCompletedPercent}% • अपेक्षित: ${summary.averageExpectedPercent}%",
                                        "Avg Completed: ${summary.averageCompletedPercent}% • Expected: ${summary.averageExpectedPercent}%"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (canManage) {
                                IconButton(
                                    onClick = onOpenThresholds,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("curriculum_thresholds_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = p10Label(isHindi, "सीमाएँ बदलें", "Edit Thresholds"),
                                        tint = colors.primaryAccent
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            PaceMetricBadge(
                                label = p10Label(isHindi, "समय पर", "On track"),
                                count = summary.onTrackCount,
                                color = colors.positiveAmount,
                                modifier = if (isTight) Modifier.fillMaxWidth() else Modifier
                            )
                            PaceMetricBadge(
                                label = p10Label(isHindi, "थोड़ा पीछे", "Slightly behind"),
                                count = summary.slightlyBehindCount,
                                color = colors.warningMoneyDue,
                                modifier = if (isTight) Modifier.fillMaxWidth() else Modifier
                            )
                            PaceMetricBadge(
                                label = p10Label(isHindi, "पीछे", "Behind"),
                                count = summary.behindCount,
                                color = colors.negativeAmount,
                                modifier = if (isTight) Modifier.fillMaxWidth() else Modifier
                            )
                        }

                        Text(
                            text = p10Label(
                                isHindi,
                                "थ्रेशोल्ड: ≥${thresholds.slightlyBehindPct}% थोड़ा पीछे • ≥${thresholds.behindPct}% पीछे",
                                "Thresholds: ≥${thresholds.slightlyBehindPct}% slightly behind • ≥${thresholds.behindPct}% behind"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Class & Teacher Filters
            if (classFilterOptions.isNotEmpty() || teachers.isNotEmpty()) {
                item(key = "filters") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            if (classFilterOptions.isNotEmpty()) {
                                Text(
                                    text = p10Label(isHindi, "कक्षा फ़िल्टर", "Filter by Class"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    GlassChip(
                                        label = p10Label(isHindi, "सभी", "All"),
                                        selected = selectedClassFilter == null,
                                        onClick = { onSelectClassFilter(null) }
                                    )
                                    classFilterOptions.forEach { cls ->
                                        GlassChip(
                                            label = cls,
                                            selected = selectedClassFilter == cls,
                                            onClick = {
                                                onSelectClassFilter(if (selectedClassFilter == cls) null else cls)
                                            }
                                        )
                                    }
                                }
                            }
                            if (teachers.isNotEmpty()) {
                                Text(
                                    text = p10Label(isHindi, "शिक्षक फ़िल्टर", "Filter by Teacher"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    GlassChip(
                                        label = p10Label(isHindi, "सभी शिक्षक", "All Teachers"),
                                        selected = selectedTeacherFilterId == null,
                                        onClick = { onSelectTeacherFilter(null) }
                                    )
                                    teachers.take(12).forEach { t ->
                                        GlassChip(
                                            label = t.name.ifBlank { t.id },
                                            selected = selectedTeacherFilterId == t.id,
                                            onClick = {
                                                onSelectTeacherFilter(if (selectedTeacherFilterId == t.id) null else t.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (summary.allItems.isEmpty()) {
                item(key = "dashboard_empty") {
                    EmptyState(
                        title = p10Label(isHindi, "कोई पाठ्यक्रम योजना नहीं मिली", "No Curriculum Plans Yet"),
                        message = p10Label(
                            isHindi,
                            "किसी भी बोर्ड या माध्यम के लिए कक्षा व विषय की अध्याय सूची बनाएँ या CSV से आयात करें।",
                            "Create a class & subject syllabus plan or import via CSV — works for any board, medium or class."
                        ),
                        icon = Icons.Default.MenuBook,
                        actionLabel = if (canManage) p10Label(isHindi, "नई योजना बनाएँ", "Create Plan") else null,
                        onAction = if (canManage) onOpenCreatePlan else null,
                        modifier = Modifier.testTag("curriculum_dashboard_empty_state")
                    )
                    if (canManage) {
                        Spacer(modifier = Modifier.height(spacing.sm))
                        GlassButton(
                            text = p10Label(isHindi, "CSV से सिलेबस इम्पोर्ट करें", "Import Syllabus from CSV"),
                            onClick = onOpenCsvImport,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.UploadFile,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                // Top 10 Most-Behind List
                if (summary.mostBehindTop10.isNotEmpty()) {
                    item(key = "most_behind_header") {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("curriculum_most_behind_card")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                AdaptiveTitleText(
                                    text = p10Label(
                                        isHindi,
                                        "सबसे पीछे चल रहे विषय (Top ${summary.mostBehindTop10.size})",
                                        "Most Behind Subjects (Top ${summary.mostBehindTop10.size})"
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.negativeAmount
                                )
                                summary.mostBehindTop10.forEach { row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(AppTheme.radii.xs))
                                            .clickable { onOpenPlan(row.plan) }
                                            .padding(vertical = spacing.xs, horizontal = spacing.xs),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Class ${row.plan.className} • ${row.plan.subjectName}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
                                            )
                                            val teacherInfo = if (row.assignedTeacherNames.isNotEmpty()) {
                                                " • ${row.assignedTeacherNames.joinToString(", ")}"
                                            } else ""
                                            Text(
                                                text = p10Label(
                                                    isHindi,
                                                    "${row.completedPercent}% पूर्ण (अपेक्षित ${row.expectedPercent}%, -${row.lagPercentPoints}%)$teacherInfo",
                                                    "${row.completedPercent}% done (expected ${row.expectedPercent}%, -${row.lagPercentPoints}%)$teacherInfo"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                        CurriculumPacePill(status = row.paceStatus, isHindi = isHindi)
                                    }
                                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.35f))
                                }
                            }
                        }
                    }
                }

                // All Class x Subject Progress List
                item(key = "all_plans_title") {
                    Text(
                        text = p10Label(
                            isHindi,
                            "सभी कक्षा व विषय (${summary.allItems.size})",
                            "All Class × Subject Plans (${summary.allItems.size})"
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                items(summary.allItems, key = { it.plan.id }) { row ->
                    CurriculumProgressRowCard(
                        row = row,
                        isHindi = isHindi,
                        onClick = { onOpenPlan(row.plan) }
                    )
                }
            }
        }
    }
}

