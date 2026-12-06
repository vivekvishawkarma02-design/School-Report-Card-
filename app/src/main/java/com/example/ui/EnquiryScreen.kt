package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AdmissionEnquiryEngine
import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.EnquiryFollowUpRow
import com.example.domain.EnquirySettingsConfig
import com.example.domain.EnquiryStatus
import com.example.domain.FollowUpUrgency
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.PhoneNormalizer
import com.example.domain.PhoneValidationResult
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
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EnquiryScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    initialOpenSettingsDialog: Boolean = false,
    initialOpenAddEnquiryDialog: Boolean = false,
    onInitialJumpConsumed: () -> Unit = {},
    onOpenSubscriptionScreen: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val todayIso = remember { LeaveSubDateUtils.todayIso() }
    val canEdit = OfficeOpsAccessEvaluator.canEditEnquiry(uiState.accessProfile, activeSchoolDocId) ||
        uiState.canEditEnquiry

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val settings = remember(uiState.enquirySettingsList, activeSchoolDocId) {
        uiState.enquirySettingsForSchool(activeSchoolDocId)
    }

    val availableClasses = remember(uiState.schoolClasses, activeSchool.id) {
        val fromSchool = uiState.classesForSchool(activeSchool.id).map { it.name }.distinct()
        fromSchool.ifEmpty { listOf("Nursery", "LKG", "UKG", "1", "2", "3", "4", "5", "6", "7", "8") }
    }

    val monthlySummary = remember(uiState.admissionEnquiries, activeSchoolDocId, todayIso) {
        AdmissionEnquiryEngine.computeMonthlySummary(
            enquiries = uiState.admissionEnquiries,
            schoolId = activeSchoolDocId,
            todayIso = todayIso
        )
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var includeUpcoming by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<EnquiryStatus?>(null) }

    var showAddEditDialog by remember { mutableStateOf(initialOpenAddEnquiryDialog && canEdit) }
    var editingEnquiry by remember { mutableStateOf<AdmissionEnquiryRecord?>(null) }
    var whatsappDialogTarget by remember { mutableStateOf<AdmissionEnquiryRecord?>(null) }
    var convertTarget by remember { mutableStateOf<AdmissionEnquiryRecord?>(null) }
    var showSettingsDialog by remember { mutableStateOf(initialOpenSettingsDialog) }
    LaunchedEffect(initialOpenAddEnquiryDialog, canEdit) {
        if (initialOpenAddEnquiryDialog) {
            if (canEdit) {
                editingEnquiry = null
                showAddEditDialog = true
            }
            onInitialJumpConsumed()
        }
    }
    LaunchedEffect(initialOpenSettingsDialog) {
        if (initialOpenSettingsDialog) {
            showSettingsDialog = true
            onInitialJumpConsumed()
        }
    }

    val followUpRows = remember(
        uiState.admissionEnquiries,
        activeSchoolDocId,
        activeSchool.name,
        todayIso,
        settings.whatsappTemplate,
        includeUpcoming
    ) {
        AdmissionEnquiryEngine.buildFollowUpQueue(
            enquiries = uiState.admissionEnquiries,
            schoolId = activeSchoolDocId,
            schoolName = activeSchool.name,
            todayIso = todayIso,
            template = settings.whatsappTemplate,
            includeUpcoming = includeUpcoming
        )
    }

    val allSchoolEnquiries = remember(uiState.admissionEnquiries, activeSchoolDocId, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        uiState.admissionEnquiries
            .filter { enq ->
                enq.schoolId == activeSchoolDocId &&
                    (statusFilter == null || enq.status == statusFilter) &&
                    (q.isEmpty() ||
                        enq.childName.lowercase().contains(q) ||
                        enq.guardianName.lowercase().contains(q) ||
                        enq.mobile.contains(q) ||
                        enq.classWanted.lowercase().contains(q) ||
                        enq.source.lowercase().contains(q))
            }
            .sortedByDescending { it.createdAtMs }
    }

    fun launchDialer(rawPhone: String) {
        val digits = when (val v = PhoneNormalizer.normalizeIndianMobile(rawPhone)) {
            is PhoneValidationResult.Valid -> v.e164WithPlus
            is PhoneValidationResult.Invalid -> rawPhone.trim()
        }
        if (digits.isNotBlank()) {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
            context.startActivity(intent)
        }
    }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase10_enquiry_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "प्रवेश पूछताछ (Enquiry)", "Admission Enquiry"),
                subtitle = activeSchool.name,
                onNavigationClick = onBack,
                backTestTag = "enquiry_back_button",
                titleTestTag = "enquiry_header_title",
                adaptiveActions = if (canEdit) {
                    listOf(
                        AdaptiveActionItem(
                            id = "enquiry_settings",
                            label = p10Label(isHindi, "सेटिंग", "Settings"),
                            icon = Icons.Default.Settings,
                            variant = GlassButtonVariant.Secondary,
                            onClick = { showSettingsDialog = true },
                            testTag = "enquiry_settings_button"
                        )
                    )
                } else {
                    emptyList()
                },
                actions = {
                    BilingualLanguageToggleChip(
                        isHindi = isHindi,
                        onToggle = viewModel::toggleHindiLabels
                    )
                }
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab.coerceIn(0, 1),
                tabs = listOf(
                    p10Label(isHindi, "आज का फॉलो-अप (${followUpRows.size})", "Follow Up Today (${followUpRows.size})") to "enquiry_tab_followup",
                    p10Label(isHindi, "सभी पूछताछ (${allSchoolEnquiries.size})", "All Enquiries (${allSchoolEnquiries.size})") to "enquiry_tab_all"
                ),
                onSelectTab = { selectedTab = it }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg, vertical = spacing.md)
                    .then(if (!canEdit) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "इस माह पूछताछ", "Enquiries This Month"),
                    keyValue = "${monthlySummary.totalEnquiriesThisMonth}",
                    leadingIcon = AppIcons.Enquiry,
                    isWarning = monthlySummary.overdueCount > 0,
                    badgeText = if (monthlySummary.overdueCount > 0) {
                        p10Label(isHindi, "${monthlySummary.overdueCount} देरी", "${monthlySummary.overdueCount} Overdue")
                    } else null,
                    details = listOf(
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "प्रवेश (Admitted)", "Admitted"),
                            value = "${monthlySummary.admittedCount}",
                            accentColor = colors.positiveAmount
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "रूपांतरण %", "Conversion"),
                            value = "${monthlySummary.conversionPercent}%",
                            accentColor = colors.primaryAccent
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "बाकी / आज", "Overdue/Today"),
                            value = "${monthlySummary.overdueCount}/${monthlySummary.dueTodayCount}",
                            accentColor = if (monthlySummary.overdueCount > 0) colors.negativeAmount else colors.textSecondary
                        )
                    ),
                    modifier = Modifier.testTag("enquiry_monthly_summary_card")
                )

                if (selectedTab == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = p10Label(isHindi, "देरी वाले सबसे ऊपर", "Overdue first, then Due Today"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassChip(
                            label = p10Label(isHindi, "आगामी दिखाएँ", "Show Upcoming"),
                            selected = includeUpcoming,
                            onClick = { includeUpcoming = !includeUpcoming }
                        )
                    }

                    if (followUpRows.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyState(
                                title = p10Label(isHindi, "आज के लिए कोई फॉलो-अप बाकी नहीं", "All caught up!"),
                                message = p10Label(isHindi, "आज के सभी फॉलो-अप पूरे हो गए हैं।", "No follow-ups due today."),
                                icon = AppIcons.Enquiry
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(spacing.md),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(followUpRows, key = { it.enquiry.id }) { row ->
                                EnquiryCard(
                                    enquiry = row.enquiry,
                                    urgencyBadge = row,
                                    isHindi = isHindi,
                                    canEdit = canEdit,
                                    onWhatsAppClick = { whatsappDialogTarget = row.enquiry },
                                    onCallClick = { launchDialer(row.enquiry.mobile) },
                                    onEditClick = {
                                        editingEnquiry = row.enquiry
                                        showAddEditDialog = true
                                    },
                                    onConvertClick = { convertTarget = row.enquiry }
                                )
                            }
                        }
                    }
                } else {
                    GlassTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = p10Label(isHindi, "बच्चे, अभिभावक या मोबाइल से खोजें", "Search child, guardian, mobile, or class"),
                        leadingIcon = Icons.Default.Search,
                        singleLine = true,
                        modifier = Modifier.testTag("enquiry_search_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassChip(
                            label = p10Label(isHindi, "सभी", "All"),
                            selected = statusFilter == null,
                            onClick = { statusFilter = null }
                        )
                        EnquiryStatus.entries.forEach { st ->
                            GlassChip(
                                label = if (isHindi) st.hindiLabel else st.englishLabel,
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st }
                            )
                        }
                    }

                    if (allSchoolEnquiries.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyState(
                                title = p10Label(isHindi, "कोई पूछताछ नहीं मिली", "No enquiries found"),
                                message = p10Label(isHindi, "नई प्रवेश पूछताछ जोड़ने के लिए नीचे बटन दबाएँ।", "Tap the button below to record an admission enquiry."),
                                icon = AppIcons.Enquiry
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(spacing.md),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(allSchoolEnquiries, key = { it.id }) { enq ->
                                EnquiryCard(
                                    enquiry = enq,
                                    urgencyBadge = null,
                                    isHindi = isHindi,
                                    canEdit = canEdit,
                                    onWhatsAppClick = { whatsappDialogTarget = enq },
                                    onCallClick = { launchDialer(enq.mobile) },
                                    onEditClick = {
                                        editingEnquiry = enq
                                        showAddEditDialog = true
                                    },
                                    onConvertClick = { convertTarget = enq }
                                )
                            }
                        }
                    }
                }
            }

            if (canEdit) {
                StickyGlassActionBar(applyNavigationBarInsets = true) {
                    GlassButton(
                        text = p10Label(isHindi, "नई प्रवेश पूछताछ जोड़ें (< 1 मिनट)", "Add New Admission Enquiry"),
                        leadingIcon = Icons.Default.PersonAdd,
                        onClick = {
                            editingEnquiry = null
                            showAddEditDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("enquiry_add_button")
                    )
                }
            }
        }
    }

    if (showAddEditDialog) {
        EnquiryAddEditDialog(
            isHindi = isHindi,
            existing = editingEnquiry,
            availableClasses = availableClasses,
            sources = settings.sources,
            todayIso = todayIso,
            onDismiss = { showAddEditDialog = false },
            onSave = { child, cls, guardian, mobile, source, notes, nextDate, status, lostReason, cb ->
                viewModel.saveAdmissionEnquiry(
                    existing = editingEnquiry,
                    childName = child,
                    classWanted = cls,
                    guardianName = guardian,
                    mobile = mobile,
                    source = source,
                    notes = notes,
                    nextFollowUpDateIso = nextDate,
                    status = status,
                    lostReason = lostReason,
                    onResult = cb
                )
            }
        )
    }

    if (whatsappDialogTarget != null) {
        val enq = whatsappDialogTarget!!
        val phoneVal = remember(enq.mobile) { PhoneNormalizer.normalizeIndianMobile(enq.mobile) }
        var messageText by remember(enq.id) {
            mutableStateOf(
                AdmissionEnquiryEngine.fillEnquiryTemplate(
                    template = settings.whatsappTemplate,
                    guardianName = enq.guardianName,
                    childName = enq.childName,
                    classWanted = enq.classWanted,
                    schoolName = activeSchool.name
                )
            )
        }
        GlassDialog(
            onDismissRequest = { whatsappDialogTarget = null },
            icon = Icons.AutoMirrored.Filled.Send,
            title = p10Label(isHindi, "WhatsApp संदेश भेजें", "Send on WhatsApp"),
            subtitle = "${enq.guardianName} (${enq.childName} • Class ${enq.classWanted})",
            confirmLabel = p10Label(isHindi, "WhatsApp खोलें", "Open WhatsApp"),
            confirmEnabled = phoneVal is PhoneValidationResult.Valid && messageText.isNotBlank(),
            confirmTestTag = "enquiry_whatsapp_launch_button",
            onConfirm = {
                val valid = phoneVal as? PhoneValidationResult.Valid ?: return@GlassDialog
                val waUrl = PhoneNormalizer.buildWaMeLink(valid.waMeDigits, messageText)
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(waUrl))
                context.startActivity(intent)
                whatsappDialogTarget = null
            },
            dismissLabel = p10Label(isHindi, "बंद करें", "Cancel"),
            onDismiss = { whatsappDialogTarget = null }
        ) {
            when (phoneVal) {
                is PhoneValidationResult.Valid -> {
                    Text(
                        text = "${p10Label(isHindi, "सत्यापित नंबर", "Verified number")}: ${phoneVal.e164WithPlus}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.positiveAmount
                    )
                }
                is PhoneValidationResult.Invalid -> {
                    Text(
                        text = "${p10Label(isHindi, "अमान्य मोबाइल नंबर", "Invalid mobile number")}: ${phoneVal.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount
                    )
                }
            }
            GlassTextField(
                value = messageText,
                onValueChange = { messageText = it },
                label = p10Label(isHindi, "संदेश संपादित करें", "Edit message before opening WhatsApp"),
                singleLine = false,
                maxLines = 5,
                modifier = Modifier.testTag("enquiry_whatsapp_message_input")
            )
            Text(
                text = p10Label(
                    isHindi,
                    "नोट: यह आपके फ़ोन पर WhatsApp चैट खोलेगा। संदेश अपने आप नहीं भेजा जाता।",
                    "Note: Opens WhatsApp chat on this phone via wa.me. Messages are never sent automatically."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }

    if (convertTarget != null) {
        val enq = convertTarget!!
        var admNoText by remember(enq.id) { mutableStateOf("") }
        var classText by remember(enq.id) { mutableStateOf(enq.classWanted.ifBlank { availableClasses.firstOrNull().orEmpty() }) }
        var sectionText by remember(enq.id) { mutableStateOf("A") }
        var rollNoText by remember(enq.id) { mutableStateOf("1") }
        var admDateText by remember(enq.id) { mutableStateOf(todayIso) }
        var convErr by remember { mutableStateOf<String?>(null) }

        val convertLimitCheck = remember(uiState.orgPlanStatus) {
            viewModel.checkCanAddNewStudentsForPlan(1)
        }

        GlassDialog(
            onDismissRequest = { convertTarget = null },
            icon = Icons.Default.HowToReg,
            title = p10Label(isHindi, "प्रवेश में बदलें (Convert to Admission)", "Convert to Admission"),
            confirmLabel = p10Label(isHindi, "प्रवेश बनाएँ", "Create Student"),
            confirmEnabled = convertLimitCheck.allowed,
            confirmTestTag = "enquiry_convert_confirm_button",
            onConfirm = {
                viewModel.convertEnquiryToStudent(
                    enquiry = enq,
                    admNo = admNoText,
                    className = classText,
                    section = sectionText.ifBlank { "A" },
                    rollNo = rollNoText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                    admissionDateIso = admDateText
                ) { ok, err ->
                    if (ok) convertTarget = null else convErr = err
                }
            },
            dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
            onDismiss = { convertTarget = null }
        ) {
            if (!convertLimitCheck.allowed) {
                StudentPlanLimitBlockedBanner(
                    limitCheck = convertLimitCheck,
                    isOwner = uiState.isOwner,
                    isHindi = isHindi,
                    tagPrefix = "enquiry_convert_limit",
                    onUpgradeClick = {
                        convertTarget = null
                        onOpenSubscriptionScreen()
                    }
                )
            }
            Text(
                text = p10Label(
                    isHindi,
                    "${enq.childName} (अभिभावक: ${enq.guardianName}) को Student Register में जोड़ें और लिंक सुरक्षित रखें।",
                    "Creates ${enq.childName} (Guardian: ${enq.guardianName}) in Student Register and keeps the link."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            GlassTextField(
                value = admNoText,
                onValueChange = {
                    admNoText = it
                    convErr = null
                },
                label = p10Label(isHindi, "प्रवेश संख्या (Admission No.) *", "Admission No. *"),
                singleLine = true,
                modifier = Modifier.testTag("enquiry_convert_admno_input")
            )
            GlassTextField(
                value = classText,
                onValueChange = { classText = it },
                label = p10Label(isHindi, "कक्षा (Class)", "Class"),
                singleLine = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = sectionText,
                        onValueChange = { sectionText = it.take(4) },
                        label = p10Label(isHindi, "सेक्शन", "Section"),
                        singleLine = true
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = rollNoText,
                        onValueChange = { rollNoText = it.filter(Char::isDigit) },
                        label = p10Label(isHindi, "रोल नं.", "Roll No."),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            }
            GlassTextField(
                value = admDateText,
                onValueChange = { admDateText = it },
                label = p10Label(isHindi, "प्रवेश तिथि (YYYY-MM-DD)", "Admission Date (YYYY-MM-DD)"),
                singleLine = true
            )
            if (convErr != null) {
                Text(convErr!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showSettingsDialog) {
        EnquirySettingsDialog(
            isHindi = isHindi,
            settings = settings,
            onDismiss = { showSettingsDialog = false },
            onSave = { srcs, tpl ->
                viewModel.saveEnquirySettings(srcs, tpl) { ok, _ ->
                    if (ok) showSettingsDialog = false
                }
            }
        )
    }
}

@Composable
private fun EnquiryCard(
    enquiry: AdmissionEnquiryRecord,
    urgencyBadge: EnquiryFollowUpRow?,
    isHindi: Boolean,
    canEdit: Boolean,
    onWhatsAppClick: () -> Unit,
    onCallClick: () -> Unit,
    onEditClick: () -> Unit,
    onConvertClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val (badgeBg, badgeFg, badgeLabel) = when {
        urgencyBadge?.urgency == FollowUpUrgency.OVERDUE -> Triple(
            colors.negativeAmountContainer,
            colors.negativeAmount,
            p10Label(isHindi, "${urgencyBadge.daysOverdue} दिन देरी", "Overdue ${urgencyBadge.daysOverdue}d")
        )
        urgencyBadge?.urgency == FollowUpUrgency.DUE_TODAY -> Triple(
            colors.warningMoneyDueContainer,
            colors.warningMoneyDue,
            p10Label(isHindi, "आज फॉलो-अप", "Due Today")
        )
        enquiry.status == EnquiryStatus.ADMITTED -> Triple(
            colors.positiveAmountContainer,
            colors.positiveAmount,
            if (isHindi) enquiry.status.hindiLabel else enquiry.status.englishLabel
        )
        enquiry.status == EnquiryStatus.LOST -> Triple(
            colors.negativeAmountContainer,
            colors.negativeAmount,
            if (isHindi) enquiry.status.hindiLabel else enquiry.status.englishLabel
        )
        else -> Triple(
            colors.secondaryContainer,
            colors.onSecondaryContainer,
            if (isHindi) enquiry.status.hindiLabel else enquiry.status.englishLabel
        )
    }

    val actions = buildList {
        add(
            AdaptiveActionItem(
                id = "whatsapp",
                label = p10Label(isHindi, "WhatsApp भेजें", "Send on WhatsApp"),
                onClick = onWhatsAppClick,
                icon = Icons.AutoMirrored.Filled.Send,
                variant = GlassButtonVariant.Secondary,
                testTag = "enquiry_whatsapp_button_${enquiry.id}"
            )
        )
        add(
            AdaptiveActionItem(
                id = "call",
                label = p10Label(isHindi, "कॉल करें", "Call"),
                onClick = onCallClick,
                icon = Icons.Default.Call,
                variant = GlassButtonVariant.Secondary,
                testTag = "enquiry_call_button_${enquiry.id}"
            )
        )
        if (canEdit) {
            add(
                AdaptiveActionItem(
                    id = "edit",
                    label = p10Label(isHindi, "स्थिति / संपादित", "Status / Edit"),
                    onClick = onEditClick,
                    icon = Icons.Default.Edit,
                    variant = GlassButtonVariant.Secondary,
                    testTag = "enquiry_edit_button_${enquiry.id}"
                )
            )
            if (!enquiry.isConverted) {
                add(
                    AdaptiveActionItem(
                        id = "convert",
                        label = p10Label(isHindi, "प्रवेश में बदलें", "Convert to Admission"),
                        onClick = onConvertClick,
                        icon = Icons.Default.HowToReg,
                        variant = GlassButtonVariant.Primary,
                        testTag = "enquiry_convert_button_${enquiry.id}"
                    )
                )
            }
        }
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .calmEnterOnce()
            .testTag("enquiry_card_${enquiry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AdaptiveTitleText(
                    text = "${enquiry.childName} • Class ${enquiry.classWanted.ifBlank { "—" }}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${p10Label(isHindi, "अभिभावक", "Guardian")}: ${enquiry.guardianName} • ${enquiry.mobile}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Surface(color = badgeBg, shape = RoundedCornerShape(radii.pill)) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                )
            }
        }

        Text(
            text = "${p10Label(isHindi, "स्रोत", "Source")}: ${enquiry.source} • ${p10Label(isHindi, "अगला फॉलो-अप", "Next Follow-up")}: ${LeaveSubDateUtils.formatDisplayDate(enquiry.nextFollowUpDateIso)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )

        if (enquiry.notes.isNotBlank()) {
            Text(
                text = enquiry.notes,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )
        }

        if (enquiry.status == EnquiryStatus.LOST && enquiry.lostReason.isNotBlank()) {
            Text(
                text = "${p10Label(isHindi, "रद्द कारण", "Lost reason")}: ${enquiry.lostReason}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount
            )
        }

        if (enquiry.isConverted) {
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                tintOverride = colors.positiveAmountContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.positiveAmount,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "Student Register से जुड़ा • Adm No: ${enquiry.convertedStudentAdmNo}",
                            "Linked in Student Register • Adm No: ${enquiry.convertedStudentAdmNo}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.positiveAmount
                    )
                }
            }
        }

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))

        AdaptiveActionRow(
            actions = actions,
            collapseToOverflowWhenTight = actions.size > 2,
            maxInlineWhenTight = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnquiryAddEditDialog(
    isHindi: Boolean,
    existing: AdmissionEnquiryRecord?,
    availableClasses: List<String>,
    sources: List<String>,
    todayIso: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, EnquiryStatus, String, (Boolean, String?) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var childName by remember { mutableStateOf(existing?.childName.orEmpty()) }
    var classWanted by remember { mutableStateOf(existing?.classWanted.orEmpty().ifBlank { availableClasses.firstOrNull().orEmpty() }) }
    var guardianName by remember { mutableStateOf(existing?.guardianName.orEmpty()) }
    var mobile by remember { mutableStateOf(existing?.mobile.orEmpty()) }
    var source by remember { mutableStateOf(existing?.source.orEmpty().ifBlank { sources.firstOrNull() ?: "Walk-in" }) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var nextFollowUp by remember { mutableStateOf(existing?.nextFollowUpDateIso.orEmpty().ifBlank { LeaveSubDateUtils.addDays(todayIso, 1) }) }
    var status by remember { mutableStateOf(existing?.status ?: EnquiryStatus.NEW) }
    var lostReason by remember { mutableStateOf(existing?.lostReason.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val phoneCheck = remember(mobile) { PhoneNormalizer.normalizeIndianMobile(mobile) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existing == null) {
            p10Label(isHindi, "नई प्रवेश पूछताछ", "New Admission Enquiry")
        } else {
            p10Label(isHindi, "पूछताछ अपडेट करें", "Update Enquiry")
        },
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        confirmTestTag = "enquiry_save_button",
        onConfirm = {
            onSave(childName, classWanted, guardianName, mobile, source, notes, nextFollowUp, status, lostReason) { ok, err ->
                if (ok) onDismiss() else errorMsg = err
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
        onDismiss = onDismiss
    ) {
        GlassTextField(
            value = childName,
            onValueChange = {
                childName = it
                errorMsg = null
            },
            label = p10Label(isHindi, "बच्चे का नाम *", "Child Name *"),
            singleLine = true,
            modifier = Modifier.testTag("enquiry_child_name_input")
        )

        Text(
            text = p10Label(isHindi, "कक्षा (Class Wanted)", "Class Wanted"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            availableClasses.forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = classWanted.equals(cls, ignoreCase = true),
                    onClick = { classWanted = cls }
                )
            }
        }

        GlassTextField(
            value = guardianName,
            onValueChange = {
                guardianName = it
                errorMsg = null
            },
            label = p10Label(isHindi, "अभिभावक का नाम *", "Guardian Name *"),
            singleLine = true,
            modifier = Modifier.testTag("enquiry_guardian_name_input")
        )

        GlassTextField(
            value = mobile,
            onValueChange = { mobile = it },
            label = p10Label(isHindi, "मोबाइल नंबर (10 अंक)", "Mobile Number (10 digits)"),
            supportingText = if (mobile.isNotBlank()) {
                when (phoneCheck) {
                    is PhoneValidationResult.Valid -> "WhatsApp ready: ${phoneCheck.e164WithPlus}"
                    is PhoneValidationResult.Invalid -> phoneCheck.reason
                }
            } else null,
            isError = mobile.isNotBlank() && phoneCheck is PhoneValidationResult.Invalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.testTag("enquiry_mobile_input")
        )

        Text(
            text = p10Label(isHindi, "स्रोत (Source)", "Enquiry Source"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            sources.forEach { src ->
                GlassChip(
                    label = src,
                    selected = source == src,
                    onClick = { source = src }
                )
            }
        }

        Text(
            text = p10Label(isHindi, "अगला फॉलो-अप तिथि", "Next Follow-up Date"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            val quickDates = listOf(
                p10Label(isHindi, "आज", "Today") to todayIso,
                p10Label(isHindi, "कल", "Tomorrow") to LeaveSubDateUtils.addDays(todayIso, 1),
                "+3d" to LeaveSubDateUtils.addDays(todayIso, 3),
                "+7d" to LeaveSubDateUtils.addDays(todayIso, 7)
            )
            quickDates.forEach { (lbl, iso) ->
                GlassChip(
                    label = lbl,
                    selected = nextFollowUp == iso,
                    onClick = { nextFollowUp = iso }
                )
            }
        }
        GlassTextField(
            value = nextFollowUp,
            onValueChange = { nextFollowUp = it },
            label = p10Label(isHindi, "फॉलो-अप तिथि (YYYY-MM-DD)", "Follow-up Date (YYYY-MM-DD)"),
            singleLine = true
        )

        if (existing != null && !existing.isConverted) {
            Text(
                text = p10Label(isHindi, "स्थिति (Status)", "Status"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                listOf(EnquiryStatus.NEW, EnquiryStatus.CONTACTED, EnquiryStatus.VISIT_PLANNED, EnquiryStatus.LOST).forEach { st ->
                    GlassChip(
                        label = if (isHindi) st.hindiLabel else st.englishLabel,
                        selected = status == st,
                        onClick = { status = st }
                    )
                }
            }
            if (status == EnquiryStatus.LOST) {
                GlassTextField(
                    value = lostReason,
                    onValueChange = {
                        lostReason = it
                        errorMsg = null
                    },
                    label = p10Label(isHindi, "नहीं आने का कारण (अनिवार्य)", "Lost reason (required)"),
                    singleLine = false,
                    modifier = Modifier.testTag("enquiry_lost_reason_input")
                )
            }
        }

        GlassTextField(
            value = notes,
            onValueChange = { notes = it },
            label = p10Label(isHindi, "नोट्स (वैकल्पिक)", "Notes (optional)"),
            singleLine = false
        )

        if (errorMsg != null) {
            Text(errorMsg!!, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnquirySettingsDialog(
    isHindi: Boolean,
    settings: EnquirySettingsConfig,
    onDismiss: () -> Unit,
    onSave: (List<String>, String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var sourceList by remember(settings.sources) { mutableStateOf(settings.sources) }
    var newSource by remember { mutableStateOf("") }
    var templateText by remember(settings.whatsappTemplate) { mutableStateOf(settings.whatsappTemplate) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "पूछताछ सेटिंग्स", "Enquiry Settings"),
        confirmLabel = p10Label(isHindi, "सेव करें", "Save"),
        onConfirm = { onSave(sourceList, templateText) },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
        onDismiss = onDismiss
    ) {
        Text(
            text = p10Label(isHindi, "पूछताछ स्रोत (Sources)", "Enquiry Sources"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            sourceList.forEach { src ->
                GlassChip(
                    label = if (sourceList.size > 1) "$src ×" else src,
                    selected = false,
                    onClick = {
                        if (sourceList.size > 1) sourceList = sourceList.filterNot { it == src }
                    }
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = newSource,
                    onValueChange = { newSource = it },
                    label = p10Label(isHindi, "नया स्रोत", "New source"),
                    singleLine = true
                )
            }
            GlassButton(
                text = p10Label(isHindi, "जोड़ें", "Add"),
                leadingIcon = Icons.Default.Add,
                onClick = {
                    val clean = newSource.trim()
                    if (clean.isNotEmpty() && sourceList.none { it.equals(clean, ignoreCase = true) }) {
                        sourceList = sourceList + clean
                        newSource = ""
                    }
                }
            )
        }

        GlassTextField(
            value = templateText,
            onValueChange = { templateText = it },
            label = p10Label(isHindi, "WhatsApp टेम्पलेट", "WhatsApp Message Template"),
            supportingText = "Placeholders: {guardian}, {child}, {class}, {school}",
            singleLine = false,
            maxLines = 4
        )
    }
}
