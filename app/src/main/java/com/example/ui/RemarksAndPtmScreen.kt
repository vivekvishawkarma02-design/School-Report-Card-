package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LeaveSubDateUtils
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.StudentRemarkRecord
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme
import java.util.Locale

// =============================================================================
// STUDENT REMARKS & PARENT MEETINGS (PTM) SCREEN
// =============================================================================

private enum class RemarksAndPtmTab(val en: String, val hi: String) {
    REMARKS("Student Remarks", "छात्र टिप्पणियाँ"),
    FOLLOW_UPS("Follow-ups Due", "बकाया फॉलो-अप"),
    PTM("Parent Meetings (PTM)", "अभिभावक बैठक (PTM)")
}

@Composable
fun RemarksAndPtmScreen(
    viewModel: SchoolViewModel,
    initialOpenCategoryDialog: Boolean = false,
    initialTabIndex: Int? = null,
    onInitialJumpConsumed: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    if (!uiState.canOpenStudentRemarksModule) {
        GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                GlassTopBar(
                    title = p10Label(hi, "छात्र टिप्पणियाँ व PTM", "Student Remarks & PTM"),
                    onNavigationClick = onBack,
                    backTestTag = "phase19_remarks_back_btn"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = colors.negativeAmount,
                                modifier = Modifier.size(48.dp)
                            )
                            AdaptiveTitleText(
                                text = p10Label(
                                    hi,
                                    "छात्र टिप्पणियाँ (Student Remarks) देखने की अनुमति नहीं है",
                                    "No access to Student Remarks & Parent Meetings"
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Label(
                                    hi,
                                    "टिप्पणियाँ संवेदनशील होती हैं। केवल कक्षा शिक्षक (Class Teacher), स्कूल स्वामी (Owner) या जिन्हें अनुमति दी गई है वे ही इन्हें देख सकते हैं।",
                                    "Remarks are sensitive: by default only the student's Class Teacher and the Owner can read remarks unless explicitly granted."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            GlassButton(
                                text = p10Label(hi, "वापस जाएँ", "Go Back"),
                                onClick = onBack,
                                variant = GlassButtonVariant.Primary
                            )
                        }
                    }
                }
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf((initialTabIndex ?: 0).coerceIn(0, 2)) }
    LaunchedEffect(initialTabIndex) {
        if (initialTabIndex != null) {
            selectedTab = initialTabIndex.coerceIn(0, 2)
            onInitialJumpConsumed()
        }
    }
    val activeSchoolDocId = uiState.activeSchoolDocId
    val activeSchoolLongId = uiState.activeSchool.id
    val schoolName = uiState.activeSchool.name
    val session = uiState.filter.session
    val todayIso = remember { LeaveSubDateUtils.todayIso() }

    LaunchedEffect(session) {
        viewModel.ensureFullSessionStudentAttendanceLoaded(session)
    }

    val categoryConfig = remember(uiState.remarkCategoryConfigs, activeSchoolDocId) {
        uiState.remarkCategoryConfigForSchool(activeSchoolDocId)
    }
    val allCategories = remember(categoryConfig) {
        categoryConfig.effectiveCategories
    }

    val allSchoolClasses = remember(uiState.schoolClasses, activeSchoolLongId) {
        val raw = uiState.classesForSchool(activeSchoolLongId).map { it.name.trim() }.filter { it.isNotBlank() }.distinct()
        raw.ifEmpty { listOf("1st", "2nd", "3rd", "4th", "5th", "6th", "7th", "8th", "9th", "10th") }
    }
    val visibleClasses = remember(
        allSchoolClasses,
        uiState.allStudents,
        activeSchoolDocId,
        activeSchoolLongId,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope
    ) {
        allSchoolClasses.filter { cls ->
            val sections = uiState.allStudents
                .filter { it.schoolId == activeSchoolLongId && it.className.trim().equals(cls, ignoreCase = true) && com.example.domain.StudentLifecycle.isActive(it) }
                .map { it.section.trim().uppercase(Locale.US).ifBlank { "A" } }
                .distinct()
                .ifEmpty { listOf("A") }
            sections.any { sec ->
                viewModel.canViewStudentRemarksForClassSection(activeSchoolDocId, cls, sec)
            }
        }
    }

    val visibleRemarks = remember(
        uiState.studentRemarks,
        activeSchoolDocId,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope
    ) {
        viewModel.visibleStudentRemarksForActiveSchool(activeSchoolDocId)
    }

    val dueFollowUps = remember(visibleRemarks, todayIso) {
        RemarksPtmAndGateEngine.buildFollowUpsDueList(visibleRemarks)
    }

    var showCategoryConfigDialog by remember { mutableStateOf(initialOpenCategoryDialog && uiState.isAdmin) }
    LaunchedEffect(initialOpenCategoryDialog, uiState.isAdmin) {
        if (initialOpenCategoryDialog) {
            if (uiState.isAdmin) {
                showCategoryConfigDialog = true
            }
            onInitialJumpConsumed()
        }
    }
    var remarkPendingCancel by remember { mutableStateOf<StudentRemarkRecord?>(null) }
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = activeSchoolDocId, session = session)
    var remarkPendingFollowUpDone by remember { mutableStateOf<StudentRemarkRecord?>(null) }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(
                    hi,
                    "छात्र टिप्पणियाँ व अभिभावक बैठक",
                    "Student Remarks & PTM"
                ),
                subtitle = "$schoolName • $session",
                onNavigationClick = onBack,
                backTestTag = "phase19_remarks_back_btn",
                adaptiveActions = buildList {
                    if (uiState.isAdmin) {
                        add(
                            AdaptiveActionItem(
                                id = "remark_cat_settings",
                                label = p10Label(hi, "श्रेणी सेटिंग्स", "Categories"),
                                icon = Icons.Default.Settings,
                                onClick = { showCategoryConfigDialog = true },
                                testTag = "remarks_category_settings_btn"
                            )
                        )
                    }
                    add(
                        AdaptiveActionItem(
                            id = "remark_lang_toggle",
                            label = standardLanguageToggleLabel(hi),
                            icon = Icons.Default.Translate,
                            onClick = { viewModel.setHindiLabels(!hi) },
                            testTag = "phase19_remarks_lang_toggle"
                        )
                    )
                }
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = RemarksAndPtmTab.entries.map { tab ->
                    val badgeSuffix = if (tab == RemarksAndPtmTab.FOLLOW_UPS && dueFollowUps.isNotEmpty()) {
                        " (${dueFollowUps.size})"
                    } else ""
                    ((if (hi) tab.hi else tab.en) + badgeSuffix) to "remarks_tab_${tab.name.lowercase()}"
                },
                onSelectTab = { selectedTab = it }
            )

            when (RemarksAndPtmTab.entries[selectedTab]) {
                RemarksAndPtmTab.REMARKS -> {
                    StudentRemarksMainTab(
                        viewModel = viewModel,
                        uiState = uiState,
                        hi = hi,
                        activeSchoolDocId = activeSchoolDocId,
                        activeSchoolLongId = activeSchoolLongId,
                        session = session,
                        todayIso = todayIso,
                        visibleClasses = visibleClasses,
                        allCategories = allCategories,
                        categoryConfig = categoryConfig,
                        visibleRemarks = visibleRemarks,
                        onRequestCancelRemark = { remarkPendingCancel = it },
                        onRequestFollowUpToggle = { remarkPendingFollowUpDone = it },
                        onOpenCategorySettings = { showCategoryConfigDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                RemarksAndPtmTab.FOLLOW_UPS -> {
                    FollowUpsDueTab(
                        hi = hi,
                        todayIso = todayIso,
                        dueFollowUps = dueFollowUps,
                        deletedUserUids = uiState.deletedUserUids,
                        canEditRemark = { remark ->
                            viewModel.canEditStudentRemarksForClassSection(
                                activeSchoolDocId,
                                remark.className,
                                remark.section
                            )
                        },
                        onMarkDoneClick = { remarkPendingFollowUpDone = it },
                        onCancelClick = { remarkPendingCancel = it },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                RemarksAndPtmTab.PTM -> {
                    ParentMeetingsPtmTab(
                        viewModel = viewModel,
                        uiState = uiState,
                        hi = hi,
                        activeSchoolDocId = activeSchoolDocId,
                        activeSchoolLongId = activeSchoolLongId,
                        schoolName = schoolName,
                        session = session,
                        todayIso = todayIso,
                        visibleClasses = visibleClasses,
                        clipboard = clipboard,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }

    remarkPendingCancel?.let { remark ->
        CancelRemarkDialog(
            remark = remark,
            entityLookup = entityLookup,
            hi = hi,
            viewModel = viewModel,
            onDismiss = { remarkPendingCancel = null }
        )
    }

    remarkPendingFollowUpDone?.let { remark ->
        FollowUpDoneDialog(
            remark = remark,
            entityLookup = entityLookup,
            hi = hi,
            viewModel = viewModel,
            onDismiss = { remarkPendingFollowUpDone = null }
        )
    }

    if (showCategoryConfigDialog && uiState.isAdmin) {
        RemarkCategoriesConfigDialog(
            categoryConfig = categoryConfig,
            activeSchoolDocId = activeSchoolDocId,
            hi = hi,
            viewModel = viewModel,
            onDismiss = { showCategoryConfigDialog = false }
        )
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }
}
