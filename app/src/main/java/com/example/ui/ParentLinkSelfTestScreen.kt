package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.data.cloud.AppCheckDiagnosticState
import com.example.data.cloud.AppCheckManager
import com.example.data.cloud.AppCheckStatus
import com.example.data.cloud.ChildSummaryChildDiagnostics
import com.example.domain.ChildParentLinkState
import com.example.domain.ParentBridgeAccessPolicy
import com.example.domain.ParentLinkCardStateResolver
import com.example.domain.ParentLinkPrivacyMasker
import com.example.domain.ParentLinkSelfTestReport
import com.example.domain.ParentLinkSelfTestRunner
import com.example.domain.ParentLinkSelfTestStatus
import com.example.domain.ParentLinkSelfTestStepId
import com.example.domain.ParentLinkSelfTestStepResult
import com.example.domain.StudentLifecycle
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LogoLoadingInline
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen dialog host for [ParentLinkSelfTestScreen] so it can be launched from
 * `Manage -> Settings -> About/Diagnostics`, `Manage -> About & Legal`, or a Student Profile card.
 */
@Composable
fun ParentLinkSelfTestDialog(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    initialStudent: StudentEntity? = null,
    initialReportOverride: ParentLinkSelfTestReport? = null,
    onRunTestOverride: ((StudentEntity) -> Unit)? = null,
    childDiagnosticsOverride: ChildSummaryChildDiagnostics? = null,
    childLinkStateOverride: ChildParentLinkState? = null,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            ParentLinkSelfTestScreen(
                uiState = uiState,
                viewModel = viewModel,
                initialStudent = initialStudent,
                initialReportOverride = initialReportOverride,
                onRunTestOverride = onRunTestOverride,
                childDiagnosticsOverride = childDiagnosticsOverride,
                childLinkStateOverride = childLinkStateOverride,
                onBack = onDismiss
            )
        }
    }
}

/**
 * Owner/Admin 7-Step Parent-Linking Self-Test Screen (Part 3 + M8 Summary Health).
 *
 * Runs live checks (a)–(g) for a selected student, displays exact Firestore operations,
 * masked path patterns (IDs masked to 4 chars), exception codes, bilingual hints,
 * ReadMeter/WriteMeter operation counts, per-child summary health (last published time,
 * doc size in KB, truncated flag, last 10 recent triggers), and privacy-safe Copy & Share.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentLinkSelfTestScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    initialStudent: StudentEntity? = null,
    initialReportOverride: ParentLinkSelfTestReport? = null,
    onRunTestOverride: ((StudentEntity) -> Unit)? = null,
    childDiagnosticsOverride: ChildSummaryChildDiagnostics? = null,
    childLinkStateOverride: ChildParentLinkState? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val isHindi = uiState.phase10HindiLabels
    val spacing = AppTheme.spacing
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val isOwnerOrAdmin = remember(uiState.accessProfile) {
        ParentBridgeAccessPolicy.isOwnerOrAdmin(uiState.accessProfile)
    }
    val appCheckState by AppCheckManager.state.collectAsStateWithLifecycle()

    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id, uiState.filter.session) {
        val inSchoolSession = uiState.allStudents.filter {
            it.schoolId == uiState.activeSchool.id &&
                (uiState.filter.session.isBlank() || it.session.equals(uiState.filter.session, ignoreCase = true))
        }
        inSchoolSession.ifEmpty {
            uiState.allStudents.filter { it.schoolId == uiState.activeSchool.id }
        }.ifEmpty {
            uiState.allStudents
        }
    }

    val defaultStudent = remember(initialStudent, schoolStudents, uiState.schoolCertificates, uiState.activeSchoolDocId) {
        initialStudent ?: run {
            val tcIndex = StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
            schoolStudents.firstOrNull { st ->
                val sid = uiState.studentDocIdFor(st.id)
                sid.isNotBlank() && StudentLifecycle.isActive(
                    st,
                    studentDocId = sid,
                    tcIndex = tcIndex,
                    schoolDocId = uiState.activeSchoolDocId
                )
            } ?: schoolStudents.firstOrNull()
        }
    }

    var selectedStudentId by remember(defaultStudent?.id) {
        mutableStateOf(defaultStudent?.id ?: 0L)
    }
    val selectedStudent = remember(selectedStudentId, schoolStudents, defaultStudent) {
        schoolStudents.firstOrNull { it.id == selectedStudentId } ?: defaultStudent
    }
    val selectedChildKey = remember(selectedStudent, uiState) {
        selectedStudent?.let { uiState.studentDocIdFor(it.id) }.orEmpty()
    }

    val liveDiagnosticsMap = if (viewModel != null) {
        viewModel.childSummaryDiagnostics.collectAsStateWithLifecycle().value
    } else {
        emptyMap()
    }
    val liveLinkStatesMap = if (viewModel != null) {
        viewModel.childLinkStates.collectAsStateWithLifecycle().value
    } else {
        emptyMap()
    }
    val selectedDiagnostics = childDiagnosticsOverride ?: liveDiagnosticsMap[selectedChildKey]
    val selectedLinkState = childLinkStateOverride ?: liveLinkStatesMap[selectedChildKey]

    val schoolRoutes = remember(uiState.transportRoutes, uiState.activeSchoolDocId) {
        uiState.transportRoutes.filter {
            uiState.activeSchoolDocId.isBlank() || it.schoolId == uiState.activeSchoolDocId
        }
    }
    var selectedRouteId by remember(schoolRoutes.firstOrNull()?.id) {
        mutableStateOf(schoolRoutes.firstOrNull()?.id.orEmpty())
    }
    val selectedRoute = remember(schoolRoutes, selectedRouteId) {
        schoolRoutes.firstOrNull { it.id == selectedRouteId } ?: schoolRoutes.firstOrNull()
    }
    val liveBusDiagnosticsMap = if (viewModel != null) {
        viewModel.busSummaryDiagnostics.collectAsStateWithLifecycle().value
    } else {
        emptyMap()
    }
    val liveBusLinkStatesMap = if (viewModel != null) {
        viewModel.busLinkStates.collectAsStateWithLifecycle().value
    } else {
        emptyMap()
    }
    val liveBusViewerDiagnosticsMap = if (viewModel != null) {
        viewModel.busViewerDiagnostics.collectAsStateWithLifecycle().value
    } else {
        emptyMap()
    }
    val liveBusLiveSnapshotsMap = if (viewModel != null) {
        viewModel.busLiveSnapshots.collectAsStateWithLifecycle().value
    } else {
        emptyMap()
    }
    val liveBusCheckedAtMap = if (viewModel != null) {
        viewModel.busLiveCheckedAtMs.collectAsStateWithLifecycle().value
    } else {
        emptyMap()
    }
    val liveBusCheckingKeys = if (viewModel != null) {
        viewModel.busLiveLoadingKeys.collectAsStateWithLifecycle().value
    } else {
        emptySet()
    }
    LaunchedEffect(selectedRoute?.id, viewModel) {
        if (viewModel != null && selectedRoute != null && liveBusLinkStatesMap[selectedRoute.id] == null) {
            viewModel.loadBusDriverLinkState(selectedRoute)
        }
    }
    val estimatedBusSnapshot = remember(selectedRoute, uiState, viewModel) {
        if (viewModel != null && selectedRoute != null) {
            val schDocId = selectedRoute.schoolId.ifBlank { uiState.activeSchoolDocId }
            if (schDocId.isNotBlank()) {
                runCatching { viewModel.buildBusSummarySnapshot(selectedRoute, schDocId, uiState) }.getOrNull()
            } else null
        } else null
    }

    LaunchedEffect(selectedChildKey, viewModel) {
        if (viewModel != null && selectedChildKey.isNotBlank() && liveLinkStatesMap[selectedChildKey] == null) {
            viewModel.loadChildParentLinkState(selectedChildKey)
        }
    }

    val estimatedSnapshotPreview = remember(selectedStudent, selectedChildKey, uiState, viewModel) {
        if (viewModel != null && selectedStudent != null && selectedChildKey.isNotBlank()) {
            val schDocId = uiState.schoolDocIdByLongId[selectedStudent.schoolId] ?: uiState.activeSchoolDocId
            if (schDocId.isNotBlank()) {
                runCatching {
                    viewModel.buildChildSummarySnapshot(
                        student = selectedStudent,
                        studentDocId = selectedChildKey,
                        schoolDocId = schDocId,
                        state = uiState
                    )
                }.getOrNull()
            } else null
        } else null
    }

    var report by remember(initialReportOverride) {
        mutableStateOf(initialReportOverride)
    }

    val displayedReport = remember(report, selectedStudent, uiState) {
        report ?: buildInitialPendingReport(uiState, selectedStudent)
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("parent_link_self_test_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "अभिभावक-लिंक जाँच", "Parent link check"),
                subtitle = p10Label(
                    isHindi,
                    "7-चरण एंड-टू-एंड Firestore नियम व डेटा सत्यापन",
                    "7-step end-to-end Firestore rules & payload verification"
                ),
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                onNavigationClick = onBack,
                navigationContentDescription = p10Label(isHindi, "वापस", "Back"),
                applyStatusBarInsets = false,
                modifier = Modifier.testTag("parent_link_self_test_top_bar")
            )

            val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("parent_link_self_test_list"),
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    top = spacing.md,
                    end = spacing.lg,
                    bottom = scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                if (!isOwnerOrAdmin) {
                    item(key = "non_owner_guard") {
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            title = p10Label(
                                isHindi,
                                "केवल Owner / Admin के लिए उपलब्ध",
                                "Restricted to Owner / Admin"
                            ),
                            message = p10Label(
                                isHindi,
                                "अभिभावक-लिंक जाँच चलाने के लिए Owner या Settings संपादन अनुमति वाले Admin के रूप में साइन-इन करें।",
                                "Sign in as the school Owner or an Admin with Settings edit access to run the Parent link check."
                            ),
                            icon = Icons.Default.WarningAmber,
                            modifier = Modifier.testTag("parent_link_self_test_restricted_box")
                        )
                    }
                    return@LazyColumn
                }

                // Header control card: Student picker + Run button + ReadMeter/WriteMeter counters
                item(key = "control_card") {
                    GlassCard(
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parent_link_self_test_control_card")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FactCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "लाइव अभिभावक-लिंक निदान (Owner/Admin)",
                                        "Live Parent-Link Diagnostics (Owner/Admin)"
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Text(
                                text = p10Label(
                                    isHindi,
                                    "यह जाँच चुने गए छात्र के लिए childSummaries और parentLinkCodes के सभी 7 चरणों का परीक्षण करती है और 10-मिनट के परीक्षण कोड को तुरंत रद्द कर देती है। रिपोर्ट में कोई भी व्यक्तिगत डेटा (PII) शामिल नहीं होता।",
                                    "Tests all 7 Firestore operations on childSummaries and parentLinkCodes for the selected student and immediately revokes the temporary 10-minute test code. Reports mask all IDs to 4 characters with zero PII."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (schoolStudents.isEmpty()) {
                                StatusMessageBox(
                                    tone = StatusMessageTone.INFO,
                                    title = p10Label(isHindi, "कोई छात्र नहीं मिला", "No students found"),
                                    message = p10Label(
                                        isHindi,
                                        "जाँच चलाने से पहले इस विद्यालय में कम से कम एक छात्र जोड़ें।",
                                        "Add at least one student in this school before running the Parent link check."
                                    )
                                )
                            } else {
                                val optionLabels = remember(schoolStudents, uiState) {
                                    schoolStudents.map { st ->
                                        val maskedId = ParentLinkPrivacyMasker.maskId4(uiState.studentDocIdFor(st.id))
                                        "${st.name} (${st.className}-${st.section.ifBlank { "A" }} • $maskedId)"
                                    }
                                }
                                val selectedIdx = schoolStudents.indexOfFirst { it.id == selectedStudent?.id }
                                    .coerceAtLeast(0)
                                val currentLabel = optionLabels.getOrElse(selectedIdx) { optionLabels.first() }

                                CompactDropdownSelector(
                                    label = p10Label(isHindi, "परीक्षण हेतु छात्र चुनें", "Select student for check"),
                                    selectedValue = currentLabel,
                                    options = optionLabels,
                                    onSelect = { chosenLabel ->
                                        val idx = optionLabels.indexOf(chosenLabel)
                                        if (idx in schoolStudents.indices) {
                                            selectedStudentId = schoolStudents[idx].id
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("parent_link_self_test_student_picker")
                                )
                            }

                            // Session & ReadMeter/WriteMeter summary chips
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parent_link_self_test_meters"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DiagnosticMetaPill(
                                    text = "Org: ${displayedReport.maskedOrgId} • Sch: ${displayedReport.maskedSchoolId}"
                                )
                                DiagnosticMetaPill(
                                    text = "Child: ${displayedReport.maskedChildKey} • Role: ${displayedReport.roleLabel}"
                                )
                                DiagnosticMetaPill(
                                    text = "ReadMeter: ${displayedReport.totalReads} • WriteMeter: ${displayedReport.totalWrites}",
                                    highlight = true
                                )
                            }

                            if (displayedReport.isRunning) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    modifier = Modifier.testTag("parent_link_self_test_loading")
                                ) {
                                    LogoLoadingInline(isHindi = isHindi)
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "Firestore नियम व सारांश जाँचा जा रहा है…",
                                            "Running 7-step Firestore rules & summary check…"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                GlassButton(
                                    text = if (displayedReport.isRunning) {
                                        p10Label(isHindi, "जाँच चल रही है…", "Running check…")
                                    } else {
                                        p10Label(isHindi, "जाँच शुरू करें", "Run Parent link check")
                                    },
                                    onClick = {
                                        val target = selectedStudent ?: return@GlassButton
                                        if (onRunTestOverride != null) {
                                            onRunTestOverride(target)
                                        } else {
                                            viewModel?.runParentLinkSelfTest(
                                                student = target,
                                                onReportUpdated = { updated ->
                                                    report = updated
                                                }
                                            )
                                        }
                                    },
                                    enabled = !displayedReport.isRunning && selectedStudent != null,
                                    leadingIcon = Icons.Default.PlayArrow,
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("parent_link_self_test_run_button")
                                )

                                GlassButton(
                                    text = p10Label(isHindi, "रिपोर्ट कॉपी करें", "Copy report"),
                                    onClick = {
                                        val text = displayedReport.toPrivacySafeText(isHindi)
                                        copyPrivacySafeReportToClipboard(context, text)
                                        val msg = p10Label(
                                            isHindi,
                                            "गोपनीयता-सुरक्षित निदान रिपोर्ट कॉपी की गई।",
                                            "Copied privacy-safe diagnostic report."
                                        )
                                        if (feedback != null) {
                                            feedback.showSuccess(msg)
                                        } else {
                                            viewModel?.feedbackController?.showSuccess(msg)
                                        }
                                    },
                                    leadingIcon = Icons.Default.ContentCopy,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("parent_link_self_test_copy_button")
                                )

                                GlassButton(
                                    text = p10Label(isHindi, "साझा करें", "Share"),
                                    onClick = {
                                        val text = displayedReport.toPrivacySafeText(isHindi)
                                        sharePrivacySafeReport(context, text)
                                    },
                                    leadingIcon = Icons.Default.Share,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("parent_link_self_test_share_button")
                                )
                            }
                        }
                    }
                }

                // Loud warning if temporary test code revocation failed in step (f)
                if (displayedReport.revokeCleanupFailedLoudWarning) {
                    item(key = "revoke_loud_warning") {
                        StatusMessageBox(
                            tone = StatusMessageTone.DANGER,
                            title = p10Label(
                                isHindi,
                                "चेतावनी: परीक्षण लिंक कोड स्वतः रद्द नहीं हो सका",
                                "Warning: Temporary test code could not be revoked automatically"
                            ),
                            message = p10Label(
                                isHindi,
                                "चरण (e) में बना 10-मिनट का परीक्षण कोड चरण (f) में रद्द नहीं हो सका। कृपया छात्र प्रोफ़ाइल के 'अभिभावक ऐप' कार्ड में जाकर इसे मैन्युअल रूप से रद्द करें।",
                                "The 10-minute test code created in step (e) failed to revoke in step (f). Please open the student's 'Parent app' card and revoke it manually."
                            ),
                            icon = Icons.Default.ErrorOutline,
                            modifier = Modifier.testTag("parent_link_self_test_revoke_warning_box")
                        )
                    }
                }

                // Overall summary banner once completed
                if (displayedReport.completedAtMs > 0L) {
                    item(key = "overall_outcome_banner") {
                        val failedStep = displayedReport.firstFailedStep
                        if (displayedReport.allPassedOrSkipped) {
                            StatusMessageBox(
                                tone = StatusMessageTone.SUCCESS,
                                title = p10Label(
                                    isHindi,
                                    "सभी चरण सफल (ALL PASSED)",
                                    "All Parent-linking checks passed"
                                ),
                                message = p10Label(
                                    isHindi,
                                    "childSummaries और parentLinkCodes के लिए Firestore नियम और पेलोड पूरी तरह सही काम कर रहे हैं (Reads: ${displayedReport.totalReads}, Writes: ${displayedReport.totalWrites})।",
                                    "Firestore security rules and payloads for childSummaries and parentLinkCodes are working end to end (Reads: ${displayedReport.totalReads}, Writes: ${displayedReport.totalWrites})."
                                ),
                                icon = Icons.Default.CheckCircle,
                                modifier = Modifier.testTag("parent_link_self_test_overall_pass_box")
                            )
                        } else if (failedStep != null) {
                            StatusMessageBox(
                                tone = StatusMessageTone.DANGER,
                                title = p10Label(
                                    isHindi,
                                    "विफल चरण: ${failedStep.step.titleHi} (${failedStep.errorCode.ifBlank { "ERROR" }})",
                                    "Failing step: ${failedStep.step.titleEn} (${failedStep.errorCode.ifBlank { "ERROR" }})"
                                ),
                                message = "${failedStep.firestoreOp} ${failedStep.maskedPath}\n${failedStep.hint(isHindi)}",
                                icon = Icons.Default.ErrorOutline,
                                modifier = Modifier.testTag("parent_link_self_test_overall_fail_box")
                            )
                        }
                    }
                }

                // M8 / M9: Per-child Summary Health Diagnostics (last published, doc size KB, truncated, curriculum/library blocks, recent 10 triggers)
                if (selectedStudent != null) {
                    item(key = "summary_health_card") {
                        ParentSummaryHealthCard(
                            studentName = selectedStudent.name,
                            maskedChildKey = ParentLinkPrivacyMasker.maskId4(selectedChildKey),
                            diagnostics = selectedDiagnostics,
                            linkState = selectedLinkState,
                            estimatedSnapshotBytes = estimatedSnapshotPreview?.estimatedBytes ?: 0,
                            estimatedSnapshotTruncated = estimatedSnapshotPreview?.truncated ?: false,
                            estimatedHasCurriculum = (estimatedSnapshotPreview?.payload?.get("curriculum") as? List<*>)?.isNotEmpty() == true,
                            estimatedHasLibrary = estimatedSnapshotPreview?.payload?.get("library") is Map<*, *>,
                            isHindi = isHindi
                        )
                    }
                }

                // M10 / M11 / M14: Sibling Driver-Link & Live Bus Diagnostics card ("ड्राइवर-लिंक जाँच")
                item(key = "driver_link_health_card_item") {
                    val activeTransportPlan = viewModel?.transportPlan?.collectAsStateWithLifecycle()?.value
                    val selectedRouteEntitlement = remember(schoolRoutes, activeTransportPlan, selectedRoute) {
                        selectedRoute?.let { rt ->
                            com.example.domain.TransportPlanEngine.evaluateForRoutes(
                                routes = schoolRoutes,
                                plan = activeTransportPlan,
                                nowMs = System.currentTimeMillis()
                            ).entitlementFor(rt.id, rt.vehicleType)
                        }
                    }
                    DriverLinkHealthCard(
                        routes = schoolRoutes,
                        selectedRouteId = selectedRoute?.id.orEmpty(),
                        onSelectRoute = { selectedRouteId = it },
                        linkState = selectedRoute?.let { liveBusLinkStatesMap[it.id] },
                        diagnostics = selectedRoute?.let { liveBusDiagnosticsMap[it.id] },
                        estimatedSnapshot = estimatedBusSnapshot,
                        vehicleEntitlement = selectedRouteEntitlement,
                        isHindi = isHindi,
                        onSyncSelectedBus = if (viewModel != null && selectedRoute != null) {
                            {
                                viewModel.syncBusSummaryNow(selectedRoute) { ok, err ->
                                    if (ok) {
                                        feedback.showSuccess(
                                            p10Label(isHindi, "बस सारांश सिंक हो गया।", "Bus summary synced.")
                                        )
                                    } else if (!err.isNullOrBlank()) {
                                        feedback.showError(err)
                                    }
                                }
                            }
                        } else null,
                        viewerDiagnostics = selectedRoute?.let { liveBusViewerDiagnosticsMap[it.id] },
                        liveSnapshot = selectedRoute?.let { liveBusLiveSnapshotsMap[it.id] },
                        liveCheckedAtMs = selectedRoute?.let { liveBusCheckedAtMap[it.id] } ?: 0L,
                        isLiveChecking = selectedRoute != null && selectedRoute.id in liveBusCheckingKeys,
                        canManageLiveTrip = selectedRoute != null &&
                            com.example.domain.DriverBridgeAccessPolicy.canManageDriverLinks(
                                uiState.accessProfile,
                                selectedRoute.schoolId.ifBlank { uiState.activeSchoolDocId }
                            ),
                        onCheckLiveBus = if (viewModel != null && selectedRoute != null) {
                            {
                                viewModel.checkLiveBusOnDemand(selectedRoute) { _, err ->
                                    if (!err.isNullOrBlank()) feedback.showError(err)
                                }
                            }
                        } else null,
                        onEndStuckTrip = if (viewModel != null && selectedRoute != null) {
                            {
                                viewModel.endStuckTripForBus(selectedRoute) { ok, err ->
                                    if (ok) {
                                        feedback.showSuccess(
                                            p10Label(isHindi, "अटकी ट्रिप बंद की गई।", "Stuck live trip ended.")
                                        )
                                    } else if (!err.isNullOrBlank()) {
                                        feedback.showError(err)
                                    }
                                }
                            }
                        } else null
                    )
                }

                // Step-by-step diagnostic rows (a)–(g)
                items(
                    items = displayedReport.steps,
                    key = { it.step.code }
                ) { stepResult ->
                    SelfTestStepRowCard(
                        stepResult = stepResult,
                        isHindi = isHindi
                    )
                }

                // App Check readiness diagnostic card (L1-B Part B — default OFF)
                item(key = "app_check_status_card") {
                    AppCheckReadinessStatusCard(
                        appCheckState = appCheckState,
                        isHindi = isHindi
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelfTestStepRowCard(
    stepResult: ParentLinkSelfTestStepResult,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val stepCode = stepResult.step.code

    val statusColor = when (stepResult.status) {
        ParentLinkSelfTestStatus.PASSED -> MaterialTheme.colorScheme.primary
        ParentLinkSelfTestStatus.FAILED -> MaterialTheme.colorScheme.error
        ParentLinkSelfTestStatus.RUNNING -> MaterialTheme.colorScheme.tertiary
        ParentLinkSelfTestStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
        ParentLinkSelfTestStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val statusLabel = when (stepResult.status) {
        ParentLinkSelfTestStatus.PASSED -> p10Label(isHindi, "सफल (PASS)", "PASS")
        ParentLinkSelfTestStatus.FAILED -> p10Label(isHindi, "विफल (FAIL)", "FAIL")
        ParentLinkSelfTestStatus.RUNNING -> p10Label(isHindi, "चल रहा है…", "RUNNING")
        ParentLinkSelfTestStatus.SKIPPED -> p10Label(isHindi, "छोड़ा गया (SKIP)", "SKIPPED")
        ParentLinkSelfTestStatus.PENDING -> p10Label(isHindi, "प्रतीक्षित", "PENDING")
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_link_self_test_step_$stepCode")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = when (stepResult.status) {
                        ParentLinkSelfTestStatus.PASSED -> Icons.Default.CheckCircle
                        ParentLinkSelfTestStatus.FAILED -> Icons.Default.ErrorOutline
                        ParentLinkSelfTestStatus.SKIPPED -> Icons.Default.RemoveCircleOutline
                        ParentLinkSelfTestStatus.RUNNING -> Icons.Default.PlayArrow
                        ParentLinkSelfTestStatus.PENDING -> Icons.Default.RemoveCircleOutline
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = statusLabel,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stepResult.step.title(isHindi),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("parent_link_self_test_step_status_$stepCode")
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }

            // Operation & masked path line
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${stepResult.firestoreOp} • ${stepResult.maskedPath}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stepResult.readsUsed > 0 || stepResult.writesUsed > 0) {
                    Text(
                        text = "(R:${stepResult.readsUsed} / W:${stepResult.writesUsed})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val detailText = stepResult.detail(isHindi)
            if (detailText.isNotBlank()) {
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (stepResult.status == ParentLinkSelfTestStatus.FAILED) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                        .padding(spacing.sm)
                        .testTag("parent_link_self_test_step_error_$stepCode"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "त्रुटि कोड (Exception Code): ${stepResult.errorCode.ifBlank { "ERROR" }}",
                            "Exception Code: ${stepResult.errorCode.ifBlank { "ERROR" }}"
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "ऑपरेशन व पथ: ${stepResult.firestoreOp} ${stepResult.maskedPath}",
                            "Operation & Path: ${stepResult.firestoreOp} ${stepResult.maskedPath}"
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (stepResult.errorMessage.isNotBlank()) {
                        Text(
                            text = stepResult.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    val hintText = stepResult.hint(isHindi)
                    if (hintText.isNotBlank()) {
                        Text(
                            text = p10Label(isHindi, "सुझाव: $hintText", "Hint: $hintText"),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParentSummaryHealthCard(
    studentName: String,
    maskedChildKey: String,
    diagnostics: ChildSummaryChildDiagnostics?,
    linkState: ChildParentLinkState?,
    estimatedSnapshotBytes: Int,
    estimatedSnapshotTruncated: Boolean,
    estimatedHasCurriculum: Boolean,
    estimatedHasLibrary: Boolean,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val lastPublishedMs = maxOf(
        diagnostics?.lastPublishedAtMs ?: 0L,
        linkState?.publishedAtMs ?: 0L,
        linkState?.updatedAtMs ?: 0L
    )
    val docBytes = when {
        (diagnostics?.lastDocumentBytes ?: 0) > 0 -> diagnostics!!.lastDocumentBytes
        (linkState?.estimatedBytes ?: 0) > 0 -> linkState!!.estimatedBytes
        else -> estimatedSnapshotBytes
    }
    val isEstimatedOnly = (diagnostics?.lastDocumentBytes ?: 0) <= 0 && (linkState?.estimatedBytes ?: 0) <= 0 && docBytes > 0
    val truncatedFlag = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.lastTruncated
        linkState != null && linkState.summaryExists -> linkState.truncated
        else -> estimatedSnapshotTruncated
    }
    val hasCurriculumBlock = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.hasCurriculumBlock
        linkState != null && linkState.summaryExists -> linkState.hasCurriculumBlock
        else -> estimatedHasCurriculum
    }
    val hasLibraryBlock = when {
        diagnostics != null && diagnostics.lastPublishedAtMs > 0L -> diagnostics.hasLibraryBlock
        linkState != null && linkState.summaryExists -> linkState.hasLibraryBlock
        else -> estimatedHasLibrary
    }
    val recentTriggers = diagnostics?.recentTriggers.orEmpty().take(10)

    val lastPublishedLabel = if (lastPublishedMs > 0L) {
        ParentLinkCardStateResolver.formatLastSyncedLabel(lastPublishedMs, isHindi)
    } else {
        p10Label(isHindi, "अभी प्रकाशित नहीं", "Not published yet")
    }
    val docSizeKbText = if (docBytes > 0) {
        val kb = String.format(Locale.US, "%.1f", docBytes / 1024.0)
        val suffix = if (isEstimatedOnly) p10Label(isHindi, " (अनुमानित)", " (est.)") else ""
        "$kb KB ($docBytes B)$suffix"
    } else {
        p10Label(isHindi, "0.0 KB (उपलब्ध नहीं)", "0.0 KB (not built)")
    }
    val truncatedLabel = if (truncatedFlag) {
        p10Label(isHindi, "हाँ (सीमा के कारण छोटा किया गया)", "Yes (trimmed to fit budget)")
    } else {
        p10Label(isHindi, "नहीं", "No")
    }
    val curriculumPresenceLabel = if (hasCurriculumBlock) {
        p10Label(isHindi, "मौजूद", "Present")
    } else {
        p10Label(isHindi, "नहीं (कोई योजना नहीं)", "Absent")
    }
    val libraryPresenceLabel = if (hasLibraryBlock) {
        p10Label(isHindi, "मौजूद", "Present")
    } else {
        p10Label(isHindi, "नहीं (कोई सक्रिय पुस्तक/जुर्माना नहीं)", "Absent")
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_link_summary_health_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.DataUsage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "सारांश स्वास्थ्य • $studentName ($maskedChildKey)",
                        "Summary Health • $studentName ($maskedChildKey)"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "अंतिम प्रकाशन: $lastPublishedLabel",
                        "Last published: $lastPublishedLabel"
                    ),
                    modifier = Modifier.testTag("parent_link_summary_health_published")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "दस्तावेज़ आकार: $docSizeKbText",
                        "Doc size: $docSizeKbText"
                    ),
                    highlight = true,
                    modifier = Modifier.testTag("parent_link_summary_health_size")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "छोटा किया गया (Truncated): $truncatedLabel",
                        "Truncated: $truncatedLabel"
                    ),
                    modifier = Modifier.testTag("parent_link_summary_health_truncated")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "पाठ्यक्रम ब्लॉक (Curriculum): $curriculumPresenceLabel",
                        "Curriculum block: $curriculumPresenceLabel"
                    ),
                    highlight = hasCurriculumBlock,
                    modifier = Modifier.testTag("parent_link_summary_health_curriculum")
                )
                DiagnosticMetaPill(
                    text = p10Label(
                        isHindi,
                        "पुस्तकालय ब्लॉक (Library): $libraryPresenceLabel",
                        "Library block: $libraryPresenceLabel"
                    ),
                    highlight = hasLibraryBlock,
                    modifier = Modifier.testTag("parent_link_summary_health_library")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("parent_link_summary_health_triggers"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "हालिया ट्रिगर (अंतिम 10):",
                        "Recent triggers fired (last 10):"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (recentTriggers.isEmpty()) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "इस सत्र में अभी कोई री-पब्लिश ट्रिगर दर्ज नहीं हुआ है।",
                            "No republish triggers recorded in this session yet."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recentTriggers.forEachIndexed { idx, ev ->
                        val timeText = remember(ev.timestampMs) {
                            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ev.timestampMs))
                        }
                        val outcomeLabel = formatTriggerOutcome(ev.outcome, isHindi)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("parent_link_summary_trigger_row_$idx"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${ev.trigger.label(isHindi)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$outcomeLabel • $timeText",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatTriggerOutcome(outcome: String, isHindi: Boolean): String = when (outcome.uppercase(Locale.US)) {
    "WRITTEN" -> p10Label(isHindi, "अपडेटेड", "WRITTEN")
    "UNCHANGED" -> p10Label(isHindi, "अपरिवर्तित", "UNCHANGED")
    "SYNCED" -> p10Label(isHindi, "सिंक", "SYNCED")
    "LEFT" -> p10Label(isHindi, "छोड़ा (LEFT)", "LEFT")
    "ARCHIVED" -> p10Label(isHindi, "संग्रहीत", "ARCHIVED")
    "UNLINKED" -> p10Label(isHindi, "अनलिंक", "UNLINKED")
    "RETRY_QUEUED" -> p10Label(isHindi, "पुनः प्रयास", "RETRY")
    else -> outcome
}

@Composable
private fun DiagnosticMetaPill(
    text: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = if (highlight) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = if (highlight) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            color = fg
        )
    }
}

private fun buildInitialPendingReport(
    uiState: SchoolUiState,
    selectedStudent: StudentEntity?
): ParentLinkSelfTestReport {
    val childKey = selectedStudent?.let { uiState.studentDocIdFor(it.id) }.orEmpty()
    val maskedUid = ParentLinkPrivacyMasker.maskId4(uiState.currentMember?.uid ?: uiState.accessProfile?.uid)
    val maskedOrg = ParentLinkPrivacyMasker.maskId4(uiState.activeOrg?.id)
    val maskedSch = ParentLinkPrivacyMasker.maskId4(uiState.activeSchoolDocId)
    val maskedChild = ParentLinkPrivacyMasker.maskId4(childKey)
    val roleLabel = uiState.accessProfile?.role?.name ?: "OWNER"
    val moduleSummary = ParentLinkSelfTestRunner.formatAccessProfileModules(uiState.accessProfile)

    val steps = ParentLinkSelfTestStepId.entries.map { stepId ->
        val path = when (stepId) {
            ParentLinkSelfTestStepId.STEP_A_SESSION_MEMBERSHIP ->
                "organisations/$maskedOrg/members/$maskedUid"
            ParentLinkSelfTestStepId.STEP_B_READ_CHILD_SUMMARY,
            ParentLinkSelfTestStepId.STEP_C_BUILD_WRITE_CHILD_SUMMARY ->
                "organisations/$maskedOrg/childSummaries/$maskedChild"
            ParentLinkSelfTestStepId.STEP_D_QUERY_PARENT_LINK_CODES ->
                "organisations/$maskedOrg/parentLinkCodes?childKey=$maskedChild"
            ParentLinkSelfTestStepId.STEP_E_CREATE_TEMP_CODE,
            ParentLinkSelfTestStepId.STEP_F_REVOKE_TEMP_CODE ->
                "organisations/$maskedOrg/parentLinkCodes/code…"
            ParentLinkSelfTestStepId.STEP_G_COLLECTION_GROUP_CHECK ->
                "{path=**}/childSummaries?guardianUids∋$maskedUid"
        }
        ParentLinkSelfTestStepResult(
            step = stepId,
            status = ParentLinkSelfTestStatus.PENDING,
            maskedPath = path
        )
    }
    return ParentLinkSelfTestReport(
        maskedUserUid = maskedUid,
        maskedOrgId = maskedOrg,
        maskedSchoolId = maskedSch,
        maskedChildKey = maskedChild,
        roleLabel = roleLabel,
        modulePermissionsSummary = moduleSummary,
        steps = steps,
        totalReads = 0,
        totalWrites = 0,
        isRunning = false,
        completedAtMs = 0L
    )
}

private fun copyPrivacySafeReportToClipboard(context: Context, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Parent Link Report", text))
    }
}

private fun sharePrivacySafeReport(context: Context, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(
            Intent.createChooser(intent, "Share Parent Link Check Report")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun AppCheckReadinessStatusCard(
    appCheckState: AppCheckDiagnosticState,
    isHindi: Boolean
) {
    val spacing = AppTheme.spacing
    val (badgeLabel, badgeContainer, badgeContent) = when (appCheckState.status) {
        AppCheckStatus.ON -> Triple(
            "ON",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        AppCheckStatus.ERROR -> Triple(
            "ERROR",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        AppCheckStatus.OFF -> Triple(
            "OFF",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    GlassCard(
        intensity = GlassIntensity.Subtle,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_link_self_test_app_check_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = p10Label(isHindi, "Firebase App Check स्थिति", "Firebase App Check status"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeContent,
                        modifier = Modifier.testTag("parent_link_self_test_app_check_badge")
                    )
                }
            }
            Text(
                text = p10Label(
                    isHindi,
                    "Remote Config (app_check_enabled): ${appCheckState.remoteFlagEnabled} • प्रदाता: ${appCheckState.providerLabel} (${appCheckState.buildModeLabel})",
                    "Remote Config (app_check_enabled): ${appCheckState.remoteFlagEnabled} • Provider: ${appCheckState.providerLabel} (${appCheckState.buildModeLabel})"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = appCheckState.detailMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

