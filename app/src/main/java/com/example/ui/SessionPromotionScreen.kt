package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PromotionDecision
import com.example.domain.PromotionEngine
import com.example.domain.RollAssignmentMode
import com.example.domain.SessionCopyOptions
import com.example.domain.SessionTransitionEngine
import com.example.domain.SessionTransitionRecord
import com.example.domain.SessionTransitionStatus
import com.example.domain.StudentPromotionDraft
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.util.PdfExportHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SessionPromotionTab(val hi: String, val en: String) {
    WIZARD("नया सत्र शुरू करें", "Start New Session"),
    REGISTER("प्रमोशन रजिस्टर", "Promotion Register"),
    CLASS_ORDER("कक्षा क्रम", "Class Order"),
    ALUMNI("पूर्व छात्र / इतिहास", "Alumni & History")
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SessionPromotionScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    initialTabIndex: Int? = null,
    onInitialJumpConsumed: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val context = LocalContext.current
    val canEdit = uiState.canEditSessionPromotion
    val canUndo = uiState.canUndoSessionStart
    val activeSchool = uiState.activeSchool
    val schoolDocId = uiState.activeSchoolDocId
    val fromSession = uiState.filter.session

    var selectedTab by remember {
        mutableStateOf(
            SessionPromotionTab.entries.getOrElse(initialTabIndex ?: 0) { SessionPromotionTab.WIZARD }
        )
    }
    var wizardStep by remember { mutableIntStateOf(1) }

    LaunchedEffect(initialTabIndex) {
        if (initialTabIndex != null) {
            selectedTab = SessionPromotionTab.entries.getOrElse(initialTabIndex) { SessionPromotionTab.WIZARD }
            onInitialJumpConsumed()
        }
    }

    val suggested = remember(fromSession) { SessionTransitionEngine.suggestNextSession(fromSession) }
    var newSessionName by remember(fromSession) { mutableStateOf(suggested.sessionName) }
    var startDateIso by remember(fromSession) { mutableStateOf(suggested.startDateIso) }
    var endDateIso by remember(fromSession) { mutableStateOf(suggested.endDateIso) }
    var copyOptions by remember { mutableStateOf(SessionCopyOptions()) }
    var rollMode by remember { mutableStateOf(RollAssignmentMode.KEEP_PREVIOUS_ROLL) }

    val effectiveClassOrder = remember(uiState.schoolClasses, uiState.schoolClassOrders, activeSchool.id, schoolDocId) {
        viewModel.effectiveClassOrderForActiveSchool()
    }
    var editableClassOrder by remember(effectiveClassOrder) { mutableStateOf(effectiveClassOrder) }

    val oldCalendar = remember(uiState.effectivePhase14SchoolCalendars, schoolDocId, fromSession) {
        uiState.effectivePhase14SchoolCalendars.firstOrNull {
            it.schoolId == schoolDocId && it.session.equals(fromSession, ignoreCase = true)
        }
    }
    var editableHolidays by remember(oldCalendar, newSessionName) {
        val shifted = SessionTransitionEngine.copySchoolCalendarForNewSession(
            oldCalendar = oldCalendar,
            schoolId = schoolDocId,
            toSession = newSessionName,
            startDateIso = startDateIso,
            endDateIso = endDateIso
        ).holidays
        mutableStateOf(shifted)
    }

    var drafts by remember { mutableStateOf<List<StudentPromotionDraft>>(emptyList()) }
    var selectedReviewClass by remember { mutableStateOf("ALL") }
    var graceDialogDraft by remember { mutableStateOf<StudentPromotionDraft?>(null) }
    var rollDialogDraft by remember { mutableStateOf<StudentPromotionDraft?>(null) }
    var confirmApplyDialogOpen by remember { mutableStateOf(false) }
    var appliedSummaryRecord by remember { mutableStateOf<SessionTransitionRecord?>(null) }
    var undoDialogTransition by remember { mutableStateOf<SessionTransitionRecord?>(null) }
    var bulkExceptionsBanner by remember { mutableStateOf<String?>(null) }
    var alumniQuery by remember { mutableStateOf("") }

    LaunchedEffect(schoolDocId, fromSession, uiState.allStudents.size, uiState.allMarks.size, effectiveClassOrder) {
        if (schoolDocId.isNotBlank()) {
            drafts = viewModel.buildPromotionDraftsForActiveSchool(fromSession, effectiveClassOrder)
        }
    }

    val schoolTransitions = remember(uiState.sessionTransitions, schoolDocId) {
        uiState.sessionTransitions.filter { it.schoolId == schoolDocId }
    }
    val schoolPromotions = remember(uiState.promotionRecords, schoolDocId) {
        uiState.promotionRecords.filter { it.schoolId == schoolDocId }
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase14_session_promotion_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(hi, "नया सत्र और प्रमोशन", "New Session & Promotion"),
                subtitle = "${activeSchool.name} • ${p10Label(hi, "वर्तमान सत्र", "Session")}: $fromSession",
                onNavigationClick = onBack,
                backTestTag = "phase14_session_back_btn",
                titleTestTag = "phase14_session_title",
                applyStatusBarInsets = false
            ) {
                BilingualLanguageToggleChip(
                    isHindi = hi,
                    onToggle = { viewModel.toggleHindiLabels() }
                )
            }

            val sessions = uiState.settings.sessionsList()
            if (sessions.size > 1) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.lg, vertical = spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sessions.forEach { ses ->
                        GlassChip(
                            label = if (ses.equals(uiState.settings.currentSession, ignoreCase = true)) {
                                "$ses (${p10Label(hi, "सक्रिय", "Current")})"
                            } else {
                                "$ses (${p10Label(hi, "पुराना", "Past")})"
                            },
                            selected = ses.equals(fromSession, ignoreCase = true),
                            onClick = { viewModel.selectSession(ses) }
                        )
                    }
                }
            }

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab.ordinal,
                tabs = SessionPromotionTab.entries.map { tab ->
                    p10Label(hi, tab.hi, tab.en) to "phase14_tab_${tab.name.lowercase(Locale.US)}"
                },
                onSelectTab = { idx ->
                    selectedTab = SessionPromotionTab.entries.getOrElse(idx) { SessionPromotionTab.WIZARD }
                }
            )

            if (!uiState.canViewSessionPromotion) {
                BoxNoAccessSessionPromotion(
                    message = p10Label(
                        hi,
                        "आपके पास 'सत्र और प्रमोशन' देखने की अनुमति नहीं है। संस्था के स्वामी (Owner) से संपर्क करें।",
                        "You do not have access to Session and Promotion. Ask the Organisation Owner to grant access."
                    )
                )
                return@GlassBackdropCanvas
            }

            when (selectedTab) {
                SessionPromotionTab.WIZARD -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        val inProgress = schoolTransitions.firstOrNull { it.status == SessionTransitionStatus.IN_PROGRESS }
                        if (inProgress != null && canEdit) {
                            item(key = "incomplete_transition") {
                                GlassCard(
                                    intensity = GlassIntensity.Prominent,
                                    tintOverride = colors.negativeAmountContainer,
                                    borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
                                ) {
                                    AdaptiveTitleText(
                                        text = p10Label(
                                            hi,
                                            "अधूरा सत्र प्रारंभ मिला: ${inProgress.fromSession} → ${inProgress.toSession} (${inProgress.completedBatches}/${inProgress.totalBatches} बैच)",
                                            "Incomplete session start found: ${inProgress.fromSession} → ${inProgress.toSession} (${inProgress.completedBatches}/${inProgress.totalBatches} batches)"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.negativeAmount
                                    )
                                    AdaptiveActionRow(
                                        actions = listOf(
                                            AdaptiveActionItem(
                                                id = "resume",
                                                label = p10Label(hi, "जारी रखें", "Resume"),
                                                variant = GlassButtonVariant.Primary,
                                                onClick = {
                                                    viewModel.applyNewSessionAndPromotion(
                                                        fromSession = inProgress.fromSession,
                                                        toSession = inProgress.toSession,
                                                        startDateIso = inProgress.startDateIso,
                                                        endDateIso = inProgress.endDateIso,
                                                        copyOptions = inProgress.copyOptions,
                                                        drafts = drafts,
                                                        editedHolidays = editableHolidays,
                                                        startFromBatchIndex = inProgress.completedBatches
                                                    ) { res -> res.onSuccess { appliedSummaryRecord = it } }
                                                }
                                            ),
                                            AdaptiveActionItem(
                                                id = "rollback",
                                                label = p10Label(hi, "रोलबैक करें", "Roll Back"),
                                                variant = GlassButtonVariant.Secondary,
                                                isDestructive = true,
                                                onClick = { viewModel.rollbackIncompleteTransition(inProgress) }
                                            )
                                        )
                                    )
                                }
                            }
                        }

                        val summaryRec = appliedSummaryRecord
                        if (summaryRec != null) {
                            item(key = "applied_summary") {
                                KeyNumberSummaryCard(
                                    title = p10Label(
                                        hi,
                                        "नया सत्र ${summaryRec.toSession} सफलतापूर्वक शुरू हो गया!",
                                        "New session ${summaryRec.toSession} started successfully!"
                                    ),
                                    keyValue = "${summaryRec.promotedCount + summaryRec.gracePromotedCount} promoted",
                                    keyLabel = p10Label(
                                        hi,
                                        "पिछले सत्र का बकाया आगे बढ़ाया गया: ₹${summaryRec.totalDuesCarriedForwardRs}",
                                        "Previous session dues carried forward: Rs.${summaryRec.totalDuesCarriedForwardRs}"
                                    ),
                                    leadingIcon = Icons.Default.CheckCircle,
                                    details = listOf(
                                        SummaryDetailMetric("Grace", summaryRec.gracePromotedCount.toString()),
                                        SummaryDetailMetric("Detained", summaryRec.detainedCount.toString()),
                                        SummaryDetailMetric("Passed Out", summaryRec.passedOutCount.toString()),
                                        SummaryDetailMetric("Left", summaryRec.leftCount.toString())
                                    ),
                                    extraContent = {
                                        GlassButton(
                                            text = p10Label(hi, "प्रमोशन रजिस्टर PDF देखें", "Open Promotion Register PDF"),
                                            onClick = { selectedTab = SessionPromotionTab.REGISTER },
                                            variant = GlassButtonVariant.Secondary,
                                            leadingIcon = Icons.Default.PictureAsPdf,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                )
                            }
                        }

                        val latestCompleted = schoolTransitions.firstOrNull { it.status == SessionTransitionStatus.COMPLETED }
                        if (latestCompleted != null && canUndo) {
                            val undoCheck = viewModel.evaluateUndoForTransition(latestCompleted)
                            if (undoCheck.allowed) {
                                item(key = "undo_transition") {
                                    GlassCard(
                                        intensity = GlassIntensity.Regular,
                                        tintOverride = colors.secondaryContainer.copy(alpha = 0.65f)
                                    ) {
                                        AdaptiveTitleText(
                                            text = p10Label(
                                                hi,
                                                "सत्र ${latestCompleted.toSession} वापस लें (${undoCheck.daysRemaining} दिन शेष — केवल Owner)",
                                                "Undo session ${latestCompleted.toSession} start (${undoCheck.daysRemaining}d left — Owner only)"
                                            ),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = p10Label(hi, undoCheck.reasonHi, undoCheck.reasonEn),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        GlassButton(
                                            text = p10Label(hi, "इस सत्र प्रारंभ को वापस लें", "Undo this session start"),
                                            onClick = { undoDialogTransition = latestCompleted },
                                            variant = GlassButtonVariant.Secondary,
                                            leadingIcon = Icons.Default.Undo,
                                            isDestructive = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("phase14_undo_session_btn")
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "wizard_steps") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    1 to p10Label(hi, "1. सत्र व तिथि", "1. Dates"),
                                    2 to p10Label(hi, "2. कॉपी चुनें", "2. Copy Setup"),
                                    3 to p10Label(hi, "3. प्रमोशन", "3. Promotion"),
                                    4 to p10Label(hi, "4. पुष्टि करें", "4. Confirm")
                                ).forEach { (stepNo, label) ->
                                    GlassChip(
                                        label = label,
                                        selected = wizardStep == stepNo,
                                        onClick = { wizardStep = stepNo },
                                        modifier = Modifier.testTag("phase14_wizard_step_$stepNo")
                                    )
                                }
                            }
                        }

                        when (wizardStep) {
                            1 -> item(key = "wizard_step_1") {
                                GlassCard(intensity = GlassIntensity.Regular) {
                                    AdaptiveTitleText(
                                        text = p10Label(hi, "चरण 1: नया सत्र (अप्रैल से मार्च)", "Step 1: Choose New Session (April to March)"),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "पुराने सत्र ($fromSession) के सभी अंक, उपस्थिति, शुल्क और रसीदें पूरी तरह सुरक्षित और देखने योग्य रहेंगी।",
                                            "All marks, attendance, fees, and receipts from $fromSession remain untouched and fully viewable."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                    GlassTextField(
                                        value = newSessionName,
                                        onValueChange = { newSessionName = it },
                                        label = p10Label(hi, "नया सत्र नाम (जैसे 2027-2028)", "New Session Name (e.g. 2027-2028)"),
                                        singleLine = true,
                                        modifier = Modifier.testTag("phase14_new_session_input")
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = startDateIso,
                                                onValueChange = { startDateIso = it },
                                                label = p10Label(hi, "प्रारंभ तिथि", "Start Date"),
                                                singleLine = true
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = endDateIso,
                                                onValueChange = { endDateIso = it },
                                                label = p10Label(hi, "समाप्ति तिथि", "End Date"),
                                                singleLine = true
                                            )
                                        }
                                    }
                                    val err = SessionTransitionEngine.validateSessionNameAndDates(fromSession, newSessionName, startDateIso, endDateIso)
                                    if (err != null) {
                                        Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
                                    }
                                    GlassButton(
                                        text = p10Label(hi, "आगे बढ़ें: कॉपी विकल्प", "Next: Copy Setup Options"),
                                        onClick = { if (err == null) wizardStep = 2 },
                                        enabled = err == null,
                                        variant = GlassButtonVariant.Primary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            2 -> item(key = "wizard_step_2") {
                                GlassCard(intensity = GlassIntensity.Regular) {
                                    AdaptiveTitleText(
                                        text = p10Label(hi, "चरण 2: पिछले सत्र से क्या कॉपी करें?", "Step 2: Copy Structure From $fromSession"),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    CopyCheckboxRow(
                                        checked = copyOptions.copyClassAndSections,
                                        onCheckedChange = { copyOptions = copyOptions.copy(copyClassAndSections = it) },
                                        label = p10Label(hi, "कक्षा और सेक्शन संरचना", "Class & section structure")
                                    )
                                    CopyCheckboxRow(
                                        checked = copyOptions.copySubjectsPerClass,
                                        onCheckedChange = { copyOptions = copyOptions.copy(copySubjectsPerClass = it) },
                                        label = p10Label(hi, "प्रति कक्षा विषय सूची", "Subjects per class")
                                    )
                                    CopyCheckboxRow(
                                        checked = copyOptions.copyFeeStructure,
                                        onCheckedChange = { copyOptions = copyOptions.copy(copyFeeStructure = it) },
                                        label = p10Label(hi, "फीस संरचना (ट्यूशन, परीक्षा शुल्क, वैकल्पिक मदें)", "Fee structure (tuition, exam fees, optional items)")
                                    )
                                    CopyCheckboxRow(
                                        checked = copyOptions.copyPeriodAndTimetableSettings,
                                        onCheckedChange = { copyOptions = copyOptions.copy(copyPeriodAndTimetableSettings = it) },
                                        label = p10Label(hi, "पीरियड संरचना और टाइमटेबल सेटिंग्स", "Period structure & timetable settings")
                                    )
                                    CopyCheckboxRow(
                                        checked = copyOptions.copySchoolCalendar,
                                        onCheckedChange = { copyOptions = copyOptions.copy(copySchoolCalendar = it) },
                                        label = p10Label(hi, "स्कूल कैलेंडर टेम्पलेट (${editableHolidays.size} छुट्टियाँ संपादन योग्य)", "School calendar template (${editableHolidays.size} holidays editable)")
                                    )
                                    CopyCheckboxRow(
                                        checked = copyOptions.copyTransportRoutes,
                                        onCheckedChange = { copyOptions = copyOptions.copy(copyTransportRoutes = it) },
                                        label = p10Label(hi, "वाहन रूट और किराया", "Transport routes")
                                    )
                                    CopyCheckboxRow(
                                        checked = copyOptions.copyStaffList,
                                        onCheckedChange = { copyOptions = copyOptions.copy(copyStaffList = it) },
                                        label = p10Label(hi, "शिक्षक व स्टाफ सूची", "Staff & teacher list")
                                    )

                                    if (copyOptions.copySchoolCalendar && editableHolidays.isNotEmpty()) {
                                        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                                        Text(
                                            text = p10Label(hi, "नए सत्र की छुट्टियाँ (हटाने के लिए टैप करें):", "New session holidays (tap to remove):"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textPrimary
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            editableHolidays.take(12).forEach { h ->
                                                GlassChip(
                                                    label = "${h.name} (${h.startDate})",
                                                    selected = false,
                                                    leadingIcon = Icons.Default.Close,
                                                    onClick = { editableHolidays = editableHolidays.filterNot { it.id == h.id } }
                                                )
                                            }
                                        }
                                    }

                                    AdaptiveActionRow(
                                        actions = listOf(
                                            AdaptiveActionItem(
                                                id = "step2_back",
                                                label = p10Label(hi, "पीछे", "Back"),
                                                variant = GlassButtonVariant.Secondary,
                                                onClick = { wizardStep = 1 }
                                            ),
                                            AdaptiveActionItem(
                                                id = "step2_next",
                                                label = p10Label(hi, "आगे: प्रमोशन", "Next: Promotion"),
                                                variant = GlassButtonVariant.Primary,
                                                onClick = { wizardStep = 3 }
                                            )
                                        )
                                    )
                                }
                            }

                            3 -> {
                                item(key = "wizard_step_3_header") {
                                    GlassCard(intensity = GlassIntensity.Regular) {
                                        AdaptiveTitleText(
                                            text = p10Label(hi, "चरण 3: कक्षावार प्रमोशन समीक्षा", "Step 3: Review Promotion Per Class"),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "रिपोर्ट कार्ड के समान नियम (हर विषय ≥ ${uiState.settings.passPercent}%) से निर्णय तैयार है।",
                                                "Proposed decisions use the exact report card pass rule (>= ${uiState.settings.passPercent}% in each subject)."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        val classesPresent = remember(drafts) { drafts.map { it.student.className }.distinct() }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            GlassChip(
                                                label = "${p10Label(hi, "सभी", "All")} (${drafts.size})",
                                                selected = selectedReviewClass == "ALL",
                                                onClick = { selectedReviewClass = "ALL" }
                                            )
                                            classesPresent.forEach { cls ->
                                                val cnt = drafts.count { it.student.className == cls }
                                                GlassChip(
                                                    label = "$cls ($cnt)",
                                                    selected = selectedReviewClass == cls,
                                                    onClick = { selectedReviewClass = cls }
                                                )
                                            }
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            RollAssignmentMode.entries.forEach { mode ->
                                                GlassChip(
                                                    label = p10Label(hi, mode.labelHi, mode.labelEn),
                                                    selected = rollMode == mode,
                                                    onClick = {
                                                        rollMode = mode
                                                        drafts = PromotionEngine.assignSectionsAndRollNumbers(drafts, mode)
                                                    }
                                                )
                                            }
                                        }
                                        GlassButton(
                                            text = p10Label(hi, "सभी उत्तीर्ण छात्रों को प्रमोट करें", "Promote All Passed"),
                                            onClick = {
                                                val res = PromotionEngine.applyBulkPromoteAllPassed(drafts, effectiveClassOrder)
                                                drafts = PromotionEngine.assignSectionsAndRollNumbers(res.updatedDrafts, rollMode)
                                                bulkExceptionsBanner = if (res.exceptions.isNotEmpty()) {
                                                    p10Label(
                                                        hi,
                                                        "${res.promotedCount + res.passedOutCount} उत्तीर्ण छात्र तैयार। ${res.exceptions.size} अपवाद (जाँच/रोके गए/छोड़े गए) ऊपर दिखाए गए हैं।",
                                                        "${res.promotedCount + res.passedOutCount} passed students confirmed. ${res.exceptions.size} exception(s) listed first below."
                                                    )
                                                } else {
                                                    p10Label(
                                                        hi,
                                                        "सभी ${res.promotedCount + res.passedOutCount} उत्तीर्ण छात्र प्रमोट करने के लिए तैयार हैं।",
                                                        "All ${res.promotedCount + res.passedOutCount} passed students confirmed with no exceptions."
                                                    )
                                                }
                                            },
                                            variant = GlassButtonVariant.Primary,
                                            leadingIcon = Icons.Default.PlayArrow,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("phase14_bulk_promote_passed_btn")
                                        )
                                        if (bulkExceptionsBanner != null) {
                                            Text(
                                                text = bulkExceptionsBanner!!,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.primaryAccent,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }

                                val filteredDrafts = drafts
                                    .filter { selectedReviewClass == "ALL" || it.student.className == selectedReviewClass }
                                    .sortedWith(
                                        compareBy<StudentPromotionDraft> {
                                            when (it.decision) {
                                                PromotionDecision.NEEDS_REVIEW -> 0
                                                PromotionDecision.DETAINED -> 1
                                                PromotionDecision.LEFT -> 2
                                                PromotionDecision.PROMOTED_BY_GRACE -> 3
                                                else -> 4
                                            }
                                        }.thenBy { it.student.rollNo }
                                    )

                                if (filteredDrafts.isEmpty()) {
                                    item(key = "no_drafts") {
                                        EmptyState(
                                            icon = AppIcons.Promotion,
                                            title = p10Label(hi, "कोई छात्र नहीं", "No Students Found"),
                                            message = p10Label(
                                                hi,
                                                "सत्र $fromSession में कोई छात्र नहीं मिला।",
                                                "No students found in session $fromSession."
                                            )
                                        )
                                    }
                                } else {
                                    itemsIndexed(filteredDrafts, key = { _, d -> d.oldStudentDocId }) { index, draft ->
                                        PromotionStudentDraftCard(
                                            draft = draft,
                                            hi = hi,
                                            canEdit = canEdit,
                                            onSelectDecision = { dec ->
                                                if (dec == PromotionDecision.PROMOTED_BY_GRACE) {
                                                    graceDialogDraft = draft
                                                } else {
                                                    drafts = PromotionEngine.assignSectionsAndRollNumbers(
                                                        drafts.map {
                                                            if (it.oldStudentDocId == draft.oldStudentDocId) {
                                                                PromotionEngine.updateSingleDraftDecision(it, dec, effectiveClassOrder)
                                                            } else it
                                                        },
                                                        rollMode
                                                    )
                                                }
                                            },
                                            onEditSectionRoll = { rollDialogDraft = draft },
                                            modifier = Modifier.calmEnterOnce(index)
                                        )
                                    }
                                }

                                item(key = "wizard_step_3_nav") {
                                    AdaptiveActionRow(
                                        actions = listOf(
                                            AdaptiveActionItem(
                                                id = "step3_back",
                                                label = p10Label(hi, "पीछे", "Back"),
                                                variant = GlassButtonVariant.Secondary,
                                                onClick = { wizardStep = 2 }
                                            ),
                                            AdaptiveActionItem(
                                                id = "step3_next",
                                                label = p10Label(hi, "आगे: पूर्वावलोकन", "Next: Preview"),
                                                variant = GlassButtonVariant.Primary,
                                                onClick = { wizardStep = 4 }
                                            )
                                        )
                                    )
                                }
                            }

                            4 -> item(key = "wizard_step_4") {
                                val unresolved = drafts.count { it.decision == PromotionDecision.NEEDS_REVIEW }
                                val promoted = drafts.count { it.decision == PromotionDecision.PROMOTED }
                                val grace = drafts.count { it.decision == PromotionDecision.PROMOTED_BY_GRACE }
                                val detained = drafts.count { it.decision == PromotionDecision.DETAINED }
                                val passedOut = drafts.count { it.decision == PromotionDecision.PASSED_OUT }
                                val left = drafts.count { it.decision == PromotionDecision.LEFT }
                                val totalCarryDue = drafts
                                    .filter { it.decision.createsNewSessionStudent }
                                    .sumOf { it.carriedForwardDueRs }

                                KeyNumberSummaryCard(
                                    title = p10Label(hi, "चरण 4: पूर्वावलोकन और पुष्टि", "Step 4: Final Preview & Confirm"),
                                    subtitle = "${activeSchool.name} • $fromSession → $newSessionName ($startDateIso to $endDateIso)",
                                    keyLabel = p10Label(
                                        hi,
                                        "नए सत्र में आगे बढ़ाया जाने वाला कुल बकाया शुल्क",
                                        "Total unpaid dues carried forward to $newSessionName"
                                    ),
                                    keyValue = "₹$totalCarryDue",
                                    leadingIcon = AppIcons.Promotion,
                                    isWarning = unresolved > 0,
                                    details = listOf(
                                        SummaryDetailMetric(p10Label(hi, "प्रमोटेड", "Promoted"), promoted.toString()),
                                        SummaryDetailMetric(p10Label(hi, "ग्रेस", "Grace"), grace.toString()),
                                        SummaryDetailMetric(p10Label(hi, "रोके", "Detained"), detained.toString()),
                                        SummaryDetailMetric(p10Label(hi, "उत्तीर्ण", "Passed Out"), passedOut.toString()),
                                        SummaryDetailMetric(p10Label(hi, "छोड़ा", "Left"), left.toString())
                                    ),
                                    extraContent = {
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "ऑफ़लाइन सुरक्षा: प्रमोशन सुरक्षित बैच (25 छात्र/बैच) और निश्चित ID के साथ लागू होता है, इसलिए दो लोग एक ही कक्षा को प्रमोट करें तो भी डुप्लीकेट छात्र या बकाया नहीं बनता।",
                                                "Offline conflict protection: Promotion runs in safe 25-student batches using deterministic IDs, so even if two people promote the same class offline, no duplicate students or duplicate dues are created."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        if (unresolved > 0) {
                                            Text(
                                                text = p10Label(
                                                    hi,
                                                    "$unresolved छात्र अभी भी 'जाँच आवश्यक' में हैं। कृपया चरण 3 में निर्णय चुनें।",
                                                    "$unresolved student(s) are still marked 'Needs Review'. Please choose a decision in Step 3."
                                                ),
                                                color = colors.negativeAmount,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        AdaptiveActionRow(
                                            actions = listOf(
                                                AdaptiveActionItem(
                                                    id = "step4_back",
                                                    label = p10Label(hi, "पीछे", "Back"),
                                                    variant = GlassButtonVariant.Secondary,
                                                    onClick = { wizardStep = 3 }
                                                ),
                                                AdaptiveActionItem(
                                                    id = "step4_confirm",
                                                    label = p10Label(hi, "पुष्टि करें और लागू करें", "Confirm & Apply"),
                                                    variant = GlassButtonVariant.Primary,
                                                    enabled = canEdit && unresolved == 0,
                                                    testTag = "phase14_confirm_start_session_btn",
                                                    onClick = { confirmApplyDialogOpen = true }
                                                )
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                SessionPromotionTab.REGISTER -> {
                    val groupedByClass = remember(schoolPromotions) {
                        schoolPromotions.groupBy { "${it.fromSession} -> ${it.toSession} | ${it.fromClassName}" }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        if (groupedByClass.isEmpty()) {
                            item(key = "register_empty") {
                                EmptyState(
                                    icon = Icons.Default.PictureAsPdf,
                                    title = p10Label(hi, "कोई प्रमोशन रजिस्टर नहीं", "No Promotion Registers Yet"),
                                    message = p10Label(
                                        hi,
                                        "अभी तक कोई प्रमोशन रजिस्टर नहीं बना है। नया सत्र शुरू करने पर प्रति कक्षा PDF यहाँ उपलब्ध होगा।",
                                        "No promotion registers yet. Start a new session to generate per-class A4 Promotion Register PDFs."
                                    )
                                )
                            }
                        } else {
                            groupedByClass.forEach { (key, recs) ->
                                item(key = key) {
                                    val first = recs.first()
                                    val dateTxt = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(first.confirmedAtMs))
                                    GlassCard(intensity = GlassIntensity.Regular) {
                                        AdaptiveTitleText(
                                            text = "${p10Label(hi, "कक्षा", "Class")} ${first.fromClassName} (${first.fromSession} → ${first.toSession})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "Promoted: ${recs.count { it.decision == PromotionDecision.PROMOTED }} • Grace: ${recs.count { it.decision == PromotionDecision.PROMOTED_BY_GRACE }} • Detained: ${recs.count { it.decision == PromotionDecision.DETAINED }} • Passed Out: ${recs.count { it.decision == PromotionDecision.PASSED_OUT }} • Left: ${recs.count { it.decision == PromotionDecision.LEFT }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${p10Label(hi, "पुष्टिकर्ता", "Confirmed by")}: ${first.confirmedByName} ($dateTxt)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        AdaptiveActionRow(
                                            actions = listOf(
                                                AdaptiveActionItem(
                                                    id = "share_pdf_$key",
                                                    label = p10Label(hi, "PDF शेयर करें", "Share PDF"),
                                                    icon = Icons.Default.PictureAsPdf,
                                                    variant = GlassButtonVariant.Primary,
                                                    onClick = {
                                                        viewModel.generatePromotionRegisterPdfFile(
                                                            context = context,
                                                            fromSession = first.fromSession,
                                                            toSession = first.toSession,
                                                            className = first.fromClassName,
                                                            records = recs
                                                        ) { res ->
                                                            res.onSuccess { file ->
                                                                PdfExportHelper.shareFile(context, file, "application/pdf", "Promotion Register PDF")
                                                            }.onFailure { viewModel.emitMessage(it.message ?: "PDF error") }
                                                        }
                                                    }
                                                ),
                                                AdaptiveActionItem(
                                                    id = "print_pdf_$key",
                                                    label = p10Label(hi, "प्रिंट (A4)", "Print A4"),
                                                    variant = GlassButtonVariant.Secondary,
                                                    onClick = {
                                                        viewModel.generatePromotionRegisterPdfFile(
                                                            context = context,
                                                            fromSession = first.fromSession,
                                                            toSession = first.toSession,
                                                            className = first.fromClassName,
                                                            records = recs
                                                        ) { res ->
                                                            res.onSuccess { file ->
                                                                PdfExportHelper.printPdfFile(context, file, "Promotion Register ${first.fromClassName}", false)
                                                            }.onFailure { viewModel.emitMessage(it.message ?: "Print error") }
                                                        }
                                                    }
                                                )
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SessionPromotionTab.CLASS_ORDER -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        item(key = "class_order_intro") {
                            Text(
                                text = p10Label(
                                    hi,
                                    "प्रमोशन का कक्षा क्रम संपादित करें। अंतिम कक्षा के छात्र 'उत्तीर्ण / पूर्व छात्र (Alumni)' बन जाते हैं।",
                                    "Edit promotion class order for ${activeSchool.name}. The last class promotes to Passed Out / Alumni."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        itemsIndexed(editableClassOrder) { idx, clsName ->
                            GlassCard(
                                intensity = GlassIntensity.Subtle,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.calmEnterOnce(idx)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        AdaptiveTitleText(
                                            text = "${idx + 1}. $clsName",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (idx == editableClassOrder.lastIndex) {
                                                p10Label(hi, "→ उत्तीर्ण / पूर्व छात्र (Alumni)", "→ Passed Out / Alumni")
                                            } else {
                                                "→ ${editableClassOrder[idx + 1]}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.primaryAccent
                                        )
                                    }
                                    if (canEdit) {
                                        IconButton(
                                            enabled = idx > 0,
                                            onClick = {
                                                val copy = editableClassOrder.toMutableList()
                                                val item = copy.removeAt(idx)
                                                copy.add(idx - 1, item)
                                                editableClassOrder = copy
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(48.dp)
                                        ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move up") }
                                        IconButton(
                                            enabled = idx < editableClassOrder.lastIndex,
                                            onClick = {
                                                val copy = editableClassOrder.toMutableList()
                                                val item = copy.removeAt(idx)
                                                copy.add(idx + 1, item)
                                                editableClassOrder = copy
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(48.dp)
                                        ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move down") }
                                    }
                                }
                            }
                        }
                        if (canEdit) {
                            item(key = "class_order_actions") {
                                AdaptiveActionRow(
                                    actions = listOf(
                                        AdaptiveActionItem(
                                            id = "reset_default",
                                            label = p10Label(hi, "डिफ़ॉल्ट", "Reset Default"),
                                            icon = Icons.Default.Refresh,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = { editableClassOrder = SessionTransitionEngine.DEFAULT_CLASS_ORDER }
                                        ),
                                        AdaptiveActionItem(
                                            id = "save_order",
                                            label = p10Label(hi, "क्रम सहेजें", "Save Order"),
                                            variant = GlassButtonVariant.Primary,
                                            testTag = "phase14_save_class_order_btn",
                                            onClick = { viewModel.saveClassOrderForActiveSchool(editableClassOrder) }
                                        )
                                    )
                                )
                            }
                        }
                    }
                }

                SessionPromotionTab.ALUMNI -> {
                    val alumniList = remember(schoolPromotions, alumniQuery) {
                        PromotionEngine.searchAlumni(schoolPromotions, alumniQuery)
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        item(key = "alumni_search") {
                            GlassTextField(
                                value = alumniQuery,
                                onValueChange = { alumniQuery = it },
                                label = p10Label(hi, "पूर्व छात्र खोजें (नाम, प्रवेश सं., मोबाइल)", "Search alumni (name, adm no., mobile)"),
                                leadingIcon = Icons.Default.Search,
                                trailingIcon = {
                                    if (alumniQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { alumniQuery = "" },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true
                            )
                        }
                        if (alumniList.isEmpty()) {
                            item(key = "alumni_empty") {
                                EmptyState(
                                    icon = Icons.Default.School,
                                    title = p10Label(hi, "कोई पूर्व छात्र नहीं", "No Alumni Records Found"),
                                    message = p10Label(
                                        hi,
                                        "कोई उत्तीर्ण / पूर्व छात्र रिकॉर्ड नहीं मिला। अंतिम कक्षा (जैसे 8th) प्रमोट होने पर छात्र यहाँ सुरक्षित रहते हैं।",
                                        "No alumni records found yet. Students promoted from the final class appear here and remain searchable."
                                    )
                                )
                            }
                        } else {
                            itemsIndexed(alumniList, key = { _, al -> al.id }) { index, al ->
                                GlassCard(
                                    intensity = GlassIntensity.Subtle,
                                    modifier = Modifier.calmEnterOnce(index)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.School, contentDescription = null, tint = colors.primaryAccent)
                                        AdaptiveTitleText(
                                            text = al.studentName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Text(
                                        text = "Adm: ${al.admNo.ifBlank { "—" }} • ${p10Label(hi, "पिता", "Father")}: ${al.fatherName.ifBlank { "—" }} • ${al.mobile.ifBlank { "—" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                    Text(
                                        text = "${p10Label(hi, "उत्तीर्ण कक्षा", "Passed Out")}: ${al.fromClassName}-${al.fromSection} (${al.fromSession}) • ${String.format(Locale.US, "%.1f", al.annualPercent)}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primaryAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val graceTarget = graceDialogDraft
    if (graceTarget != null) {
        var remarkText by remember(graceTarget.oldStudentDocId) { mutableStateOf(graceTarget.graceRemark) }
        GlassDialog(
            onDismissRequest = { graceDialogDraft = null },
            title = p10Label(hi, "ग्रेस से प्रमोट करें", "Promote by Grace"),
            confirmLabel = p10Label(hi, "स्वीकृत करें", "Approve"),
            confirmEnabled = remarkText.trim().isNotEmpty(),
            onConfirm = {
                val approverName = uiState.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
                val approverUid = uiState.currentMember?.uid?.ifBlank { "owner" } ?: "owner"
                drafts = PromotionEngine.assignSectionsAndRollNumbers(
                    drafts.map {
                        if (it.oldStudentDocId == graceTarget.oldStudentDocId) {
                            PromotionEngine.updateSingleDraftDecision(
                                draft = it,
                                newDecision = PromotionDecision.PROMOTED_BY_GRACE,
                                classOrder = effectiveClassOrder,
                                graceRemark = remarkText,
                                approverUid = approverUid,
                                approverName = approverName
                            )
                        } else it
                    },
                    rollMode
                )
                graceDialogDraft = null
            },
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            onDismiss = { graceDialogDraft = null }
        ) {
            Text(
                text = "${graceTarget.student.name} (${graceTarget.student.className}-${graceTarget.student.section})",
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium
            )
            GlassTextField(
                value = remarkText,
                onValueChange = { remarkText = it },
                label = p10Label(hi, "अनिवार्य टिप्पणी / कारण", "Mandatory Remark / Reason"),
                placeholder = "e.g. Approved by Principal on medical grounds",
                singleLine = false
            )
            Text(
                text = "${p10Label(hi, "स्वीकृतकर्ता", "Approved by")}: ${uiState.currentMember?.name ?: "Owner"}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }

    val rollTarget = rollDialogDraft
    if (rollTarget != null) {
        var secInput by remember(rollTarget.oldStudentDocId) { mutableStateOf(rollTarget.toSection.ifBlank { "A" }) }
        var rollInput by remember(rollTarget.oldStudentDocId) { mutableStateOf(rollTarget.toRollNo.takeIf { it > 0 }?.toString() ?: "") }
        GlassDialog(
            onDismissRequest = { rollDialogDraft = null },
            title = p10Label(hi, "नया सेक्शन व रोल नं.", "New Section & Roll No."),
            confirmLabel = p10Label(hi, "सहेजें", "Save"),
            onConfirm = {
                val rollOverride = rollInput.toIntOrNull()?.takeIf { it > 0 }
                drafts = PromotionEngine.assignSectionsAndRollNumbers(
                    drafts = drafts,
                    mode = rollMode,
                    sectionOverrideByStudentDocId = mapOf(rollTarget.oldStudentDocId to secInput.ifBlank { "A" }),
                    manualRollByStudentDocId = if (rollOverride != null) mapOf(rollTarget.oldStudentDocId to rollOverride) else emptyMap()
                )
                rollDialogDraft = null
            },
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            onDismiss = { rollDialogDraft = null }
        ) {
            Text("${rollTarget.student.name} → ${rollTarget.toClassName}", color = colors.textPrimary)
            GlassTextField(
                value = secInput,
                onValueChange = { secInput = it.uppercase(Locale.US).take(5) },
                label = p10Label(hi, "सेक्शन", "Section"),
                singleLine = true
            )
            GlassTextField(
                value = rollInput,
                onValueChange = { rollInput = it.filter { ch -> ch.isDigit() }.take(4) },
                label = p10Label(hi, "रोल नं.", "Roll No."),
                singleLine = true
            )
        }
    }

    if (confirmApplyDialogOpen) {
        GlassDialog(
            onDismissRequest = { confirmApplyDialogOpen = false },
            title = p10Label(hi, "नया सत्र $newSessionName लागू करें?", "Start Session $newSessionName?"),
            confirmLabel = p10Label(hi, "हाँ, शुरू करें", "Yes, Start Session"),
            onConfirm = {
                confirmApplyDialogOpen = false
                viewModel.applyNewSessionAndPromotion(
                    fromSession = fromSession,
                    toSession = newSessionName,
                    startDateIso = startDateIso,
                    endDateIso = endDateIso,
                    copyOptions = copyOptions,
                    drafts = drafts,
                    editedHolidays = editableHolidays
                ) { res ->
                    res.onSuccess { rec ->
                        appliedSummaryRecord = rec
                        wizardStep = 1
                    }
                }
            },
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            onDismiss = { confirmApplyDialogOpen = false }
        ) {
            Text(
                text = p10Label(
                    hi,
                    "नए सत्र के छात्र, बकाया शुल्क और चयनित सेटअप सुरक्षित बैच में लागू होंगे। पिछले सत्र ($fromSession) का कोई रिकॉर्ड नहीं बदलेगा।",
                    "New-session students, carried-forward dues, and selected setup copies will be applied in safe batches. No record in $fromSession will be altered."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
    }

    val undoTarget = undoDialogTransition
    if (undoTarget != null) {
        val check = viewModel.evaluateUndoForTransition(undoTarget)
        GlassDialog(
            onDismissRequest = { undoDialogTransition = null },
            title = p10Label(hi, "सत्र ${undoTarget.toSession} प्रारंभ वापस लें?", "Undo Session ${undoTarget.toSession} Start?"),
            icon = Icons.Default.Warning,
            confirmLabel = p10Label(hi, "हाँ, वापस लें", "Yes, Undo"),
            isDestructiveConfirm = true,
            onConfirm = {
                viewModel.undoSessionStartAsOwner(undoTarget)
                undoDialogTransition = null
            },
            dismissLabel = p10Label(hi, "रद्द करें", "Cancel"),
            onDismiss = { undoDialogTransition = null }
        ) {
            Text(p10Label(hi, check.reasonHi, check.reasonEn), color = colors.textPrimary)
            if (check.requiresNewDataWarning) {
                Text(
                    text = p10Label(
                        hi,
                        "चेतावनी: इस नए सत्र में पहले से दर्ज नया डेटा (${check.guardSummary.warningItemsEn().joinToString(", ")}) सुरक्षित रहेगा और हटाया नहीं जाएगा। केवल विज़ार्ड द्वारा बनाए गए प्रमोटेड छात्र हटाए जाएंगे।",
                        "Warning: New data already entered in ${undoTarget.toSession} (${check.guardSummary.warningItemsEn().joinToString(", ")}) will NOT be deleted silently — only wizard-created promotion docs are reverted."
                    ),
                    color = colors.negativeAmount,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun CopyCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromotionStudentDraftCard(
    draft: StudentPromotionDraft,
    hi: Boolean,
    canEdit: Boolean,
    onSelectDecision: (PromotionDecision) -> Unit,
    onEditSectionRoll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val tint = when (draft.decision) {
        PromotionDecision.NEEDS_REVIEW -> colors.negativeAmountContainer
        PromotionDecision.DETAINED -> colors.warningMoneyDueContainer
        else -> null
    }
    GlassCard(
        modifier = modifier,
        intensity = GlassIntensity.Subtle,
        tintOverride = tint,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = "${draft.student.name} (${draft.student.className}-${draft.student.section} #${draft.student.rollNo})",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = "Adm: ${draft.student.admNo} • ${p10Label(hi, "वार्षिक", "Annual")}: ${if (draft.hasAnyAnnualMarks) "${String.format(Locale.US, "%.1f", draft.annualPercent)}% (${draft.annualResultStatus.label})" else p10Label(hi, "अंक दर्ज नहीं", "No annual marks")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (draft.carriedForwardDueRs > 0) {
                Surface(
                    color = colors.warningMoneyDueContainer,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(radii.xs)
                ) {
                    Text(
                        text = "${p10Label(hi, "बकाया", "Due")} ₹${draft.carriedForwardDueRs}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warningMoneyDue,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (draft.decision.createsNewSessionStudent && draft.toClassName.isNotBlank()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "→ ${draft.toClassName}-${draft.toSection} (${p10Label(hi, "रोल", "Roll")} #${draft.toRollNo})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primaryAccent,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                if (canEdit) {
                    GlassButton(
                        text = p10Label(hi, "सेक्शन/रोल बदलें", "Edit Sec/Roll"),
                        onClick = onEditSectionRoll,
                        variant = GlassButtonVariant.Text
                    )
                }
            }
        } else if (draft.decision == PromotionDecision.PASSED_OUT) {
            Text(
                text = "→ ${p10Label(hi, "उत्तीर्ण / पूर्व छात्र (Alumni)", "Passed Out / Alumni")}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.primaryAccent,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (draft.decision == PromotionDecision.PROMOTED_BY_GRACE && draft.graceRemark.isNotBlank()) {
            Text(
                text = "${p10Label(hi, "ग्रेस टिप्पणी", "Grace")}: ${draft.graceRemark} (${draft.graceApprovedByName})",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryAccent
            )
        }

        if (canEdit) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    PromotionDecision.PROMOTED,
                    PromotionDecision.PROMOTED_BY_GRACE,
                    PromotionDecision.DETAINED,
                    PromotionDecision.LEFT,
                    PromotionDecision.PASSED_OUT
                ).forEach { opt ->
                    GlassChip(
                        label = p10Label(hi, opt.labelHi, opt.labelEn),
                        selected = draft.decision == opt,
                        onClick = { onSelectDecision(opt) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun BoxNoAccessSessionPromotion(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EmptyState(
            icon = Icons.Default.History,
            title = "Restricted",
            message = message
        )
    }
}
