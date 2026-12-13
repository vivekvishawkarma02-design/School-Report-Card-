package com.example.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.ConsentChannel
import com.example.domain.ConsentPurposeDefinition
import com.example.domain.ConsentPurposeEffectKind
import com.example.domain.ConsentRegisterEngine
import com.example.domain.DataCategoryInventoryBuilder
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.DataPrincipalRequestStatus
import com.example.domain.DataPrincipalRequestType
import com.example.domain.DataRequestEngine
import com.example.domain.IncidentLogRecord
import com.example.domain.IncidentLogValidator
import com.example.domain.IncidentStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PrivacyDpdpNotices
import com.example.domain.RetentionCategory
import com.example.domain.RetentionEvaluator
import com.example.domain.RetentionRuleEntry
import com.example.domain.RetentionRuleMode
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.ui.theme.AppTheme
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.util.PdfExportHelper

/**
 * TASK M6 — Settings -> Privacy & Data / गोपनीयता और डेटा Hub
 *
 * 5 tabs:
 * 0. Profile & Notice (School Privacy Profile, 12-category data inventory, HTML/PDF Notice)
 * 1. Consent Register (School-defined purposes, Quick-Start, bulk mark + undo, pending PDF/CSV)
 * 2. Data Requests (Open/Overdue/All filters, deep links to Data Copy, Profile Edit & Erasure)
 * 3. Retention & Erasure (11-category retention settings OFF by default, flagged LEFT students, Owner Erasure)
 * 4. Incident Log (Editable "If something goes wrong" guidance, Incident log + PDF export)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PrivacyAndDataHubScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    initialTabIndex: Int = 0,
    onOpenStudentProfile: (StudentEntity, StudentProfileTab?) -> Unit = { _, _ -> },
    onOpenBackupExport: () -> Unit = {},
    onOpenPublicPrivacyScreen: () -> Unit = {},
    onBack: () -> Unit
) {
    val isHi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val context = LocalContext.current
    val schoolDocId = uiState.activeSchoolDocId
    val todayIso = remember { LeaveSubDateUtils.todayIso() }

    LaunchedEffect(schoolDocId) {
        viewModel?.loadPrivacyHubDataForActiveSchool(forceRefresh = false)
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTabIndex.coerceIn(0, 4)) }
    val profile = uiState.privacyProfileForSchool(schoolDocId)
    val retention = uiState.retentionSettingsForSchool(schoolDocId)
    val requests = uiState.dataRequestsForSchool(schoolDocId)
    val incidents = uiState.incidentLogsForSchool(schoolDocId)
    val reqCounters = remember(requests, todayIso) { DataRequestEngine.counters(requests, todayIso) }

    var erasurePreselectedStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var showErasureWizard by remember { mutableStateOf(false) }
    var showLivePrivacyView by remember { mutableStateOf(false) }

    if (showLivePrivacyView) {
        PrivacyAndTermsScreen(
            docType = LegalDocType.PRIVACY_POLICY,
            onBack = { showLivePrivacyView = false },
            privacyProfile = profile,
            isHindi = isHi,
            canManagePrivacyHub = false,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    val activeSchoolStudents = remember(uiState.allStudents, uiState.activeSchool.id, uiState.filter.session) {
        uiState.allStudents.filter {
            it.schoolId == uiState.activeSchool.id && it.session == uiState.filter.session
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = colors.solidSubtleSurface,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isHi) "गोपनीयता और डेटा (DPDP)" else "Privacy & Data (DPDP)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = uiState.activeSchool.name.ifBlank { if (isHi) "स्कूल" else "School" },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("privacy_hub_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isHi) "वापस" else "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel?.loadPrivacyHubDataForActiveSchool(forceRefresh = true) },
                        modifier = Modifier.testTag("privacy_hub_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = if (isHi) "रीफ़्रेश" else "Refresh"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.solidSurface,
                    titleContentColor = colors.textPrimary
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = listOf(
                    (if (isHi) "प्रोफ़ाइल व सूचना" else "Profile & Notice") to "privacy_tab_profile",
                    (if (isHi) "सहमति रजिस्टर" else "Consent Register") to "privacy_tab_consent",
                    (if (isHi) "अनुरोध (${reqCounters.openCount})" else "Requests (${reqCounters.openCount})") to "privacy_tab_requests",
                    (if (isHi) "अवधि व विलोपन" else "Retention & Erase") to "privacy_tab_retention",
                    (if (isHi) "घटना लॉग" else "Incident Log") to "privacy_tab_incidents"
                ),
                onSelectTab = { selectedTab = it }
            )

            // Summary strip with Open/Overdue request chips + Lawyer/CA reminder
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusChip(
                    text = if (isHi) "खुले अनुरोध: ${reqCounters.openCount}" else "Open: ${reqCounters.openCount}",
                    tone = if (reqCounters.openCount > 0) StatusMessageTone.INFO else StatusMessageTone.NEUTRAL
                )
                if (reqCounters.overdueCount > 0) {
                    StatusChip(
                        text = if (isHi) "अतिदेय: ${reqCounters.overdueCount}" else "Overdue: ${reqCounters.overdueCount}",
                        tone = StatusMessageTone.DANGER,
                        leadingIcon = Icons.Default.Warning
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { showLivePrivacyView = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("privacy_hub_live_view_button")
                ) {
                    Text(if (isHi) "लाइव दृश्य" else "Live View")
                }
            }

            when (selectedTab) {
                0 -> PrivacyProfileAndNoticeTab(
                    uiState = uiState,
                    profile = profile,
                    retention = retention,
                    isHi = isHi,
                    onSaveProfile = { updated -> viewModel?.saveSchoolPrivacyProfile(updated) },
                    onExportHtml = {
                        viewModel?.exportPrivacyNoticeFiles(isHtml = true) { file ->
                            if (file != null) {
                                PdfExportHelper.shareFile(context, file, "text/html", "Privacy Notice (HTML)")
                            }
                        }
                    },
                    onExportPdf = {
                        viewModel?.exportPrivacyNoticeFiles(isHtml = false) { file ->
                            if (file != null) {
                                PdfExportHelper.shareFile(context, file, "application/pdf", "Privacy Notice (A4 PDF)")
                            }
                        }
                    }
                )
                1 -> ConsentRegisterHubTab(
                    uiState = uiState,
                    profile = profile,
                    students = activeSchoolStudents,
                    isHi = isHi,
                    viewModel = viewModel,
                    onOpenStudentConsent = { st -> onOpenStudentProfile(st, StudentProfileTab.CONSENT) }
                )
                2 -> DataPrincipalRequestsHubTab(
                    uiState = uiState,
                    profile = profile,
                    requests = requests,
                    students = activeSchoolStudents,
                    todayIso = todayIso,
                    isHi = isHi,
                    viewModel = viewModel,
                    onOpenStudentCorrection = { st -> onOpenStudentProfile(st, StudentProfileTab.COMPLETE_INFO) },
                    onOpenErasureForStudent = { st ->
                        erasurePreselectedStudent = st
                        showErasureWizard = true
                    }
                )
                3 -> RetentionAndErasureHubTab(
                    uiState = uiState,
                    retention = retention,
                    todayIso = todayIso,
                    isHi = isHi,
                    onSaveRetention = { updated -> viewModel?.saveRetentionSettingsForActiveSchool(updated) },
                    onOpenErasureWizard = { student ->
                        erasurePreselectedStudent = student
                        showErasureWizard = true
                    }
                )
                4 -> IncidentLogHubTab(
                    uiState = uiState,
                    profile = profile,
                    incidents = incidents,
                    todayIso = todayIso,
                    isHi = isHi,
                    viewModel = viewModel
                )
            }
        }
    }

    if (showErasureWizard) {
        PrivacyErasureWizardDialog(
            uiState = uiState,
            viewModel = viewModel,
            preselectedStudent = erasurePreselectedStudent,
            onOpenBackupExport = {
                showErasureWizard = false
                onOpenBackupExport()
            },
            onDismiss = {
                showErasureWizard = false
                erasurePreselectedStudent = null
            }
        )
    }
}

// =============================================================================
// TAB 0 — SCHOOL PRIVACY PROFILE, DATA INVENTORY & PRIVACY NOTICE
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacyProfileAndNoticeTab(
    uiState: SchoolUiState,
    profile: SchoolPrivacyProfile,
    retention: SchoolRetentionSettings,
    isHi: Boolean,
    onSaveProfile: (SchoolPrivacyProfile) -> Unit,
    onExportHtml: () -> Unit,
    onExportPdf: () -> Unit
) {
    val colors = AppTheme.colors
    var controllerName by remember(profile) { mutableStateOf(profile.dataControllerName.ifBlank { uiState.activeSchool.name }) }
    var officerName by remember(profile) { mutableStateOf(profile.grievanceOfficerName) }
    var officerPhone by remember(profile) { mutableStateOf(profile.grievanceOfficerPhone) }
    var officerEmail by remember(profile) { mutableStateOf(profile.grievanceOfficerEmail) }
    var officerAddress by remember(profile) { mutableStateOf(profile.grievanceOfficerAddress) }
    var officeHours by remember(profile) { mutableStateOf(profile.grievanceOfficeHours) }
    var responseDaysText by remember(profile) {
        mutableStateOf(if (profile.responseTimePromiseDays > 0) profile.responseTimePromiseDays.toString() else "")
    }
    var dpoName by remember(profile) { mutableStateOf(profile.dpoName) }
    var dpoEmail by remember(profile) { mutableStateOf(profile.dpoEmail) }
    var dpoPhone by remember(profile) { mutableStateOf(profile.dpoPhone) }
    var noticeVersion by remember(profile) { mutableStateOf(profile.noticeVersion.ifBlank { "1.0" }) }
    var noticeDateIso by remember(profile) { mutableStateOf(profile.noticeEffectiveDateIso) }
    var noticeIntro by remember(profile) { mutableStateOf(profile.noticeIntroText) }
    var noticeRights by remember(profile) { mutableStateOf(profile.noticeRightsText) }
    var noticeSharing by remember(profile) { mutableStateOf(profile.noticeSharingText) }
    var noticeSecurity by remember(profile) { mutableStateOf(profile.noticeSecurityText) }
    var requireConsentAdmission by remember(profile) { mutableStateOf(profile.requireConsentBeforeAdmissionComplete) }
    var purposeOverrides by remember(profile) { mutableStateOf(profile.categoryPurposeOverrides) }
    var liveBusNoticeDraft by remember(profile) {
        mutableStateOf(profile.categoryPurposeOverrides[PrivacyDpdpNotices.LIVE_BUS_NOTICE_OVERRIDE_KEY].orEmpty())
    }

    var editingCategoryId by remember { mutableStateOf<String?>(null) }
    var editingCategoryDraft by remember { mutableStateOf("") }

    val inventory = remember(profile, retention, purposeOverrides) {
        DataCategoryInventoryBuilder.build(
            profile = profile.copy(categoryPurposeOverrides = purposeOverrides),
            retentionSettings = retention,
            isHindi = isHi
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_profile_tab_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StatusMessageBox(
                tone = StatusMessageTone.WARNING,
                title = if (isHi) "कानूनी सूचना (सॉफ़्टवेयर सहायता, कानूनी सलाह नहीं)" else "School-Editable Notice (Not Legal Advice)",
                message = if (isHi) PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_HI else PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN,
                modifier = Modifier.testTag("privacy_lawyer_ca_disclaimer")
            )
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isHi) "1. स्कूल गोपनीयता प्रोफ़ाइल व शिकायत अधिकारी" else "1. School Privacy Profile & Grievance Officer",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = controllerName,
                        onValueChange = { controllerName = it.take(140) },
                        label = { Text(if (isHi) "डेटा नियंत्रक (स्कूल / ट्रस्ट का नाम)" else "Data Controller (School / Trust Legal Name)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("privacy_controller_input")
                    )
                    OutlinedTextField(
                        value = officerName,
                        onValueChange = { officerName = it.take(120) },
                        label = { Text(if (isHi) "शिकायत अधिकारी का नाम (Grievance Officer)" else "Grievance Officer Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("privacy_grievance_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = officerPhone,
                            onValueChange = { officerPhone = it.take(40) },
                            label = { Text(if (isHi) "फ़ोन" else "Phone") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = officerEmail,
                            onValueChange = { officerEmail = it.take(120) },
                            label = { Text(if (isHi) "ईमेल" else "Email") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = officerAddress,
                        onValueChange = { officerAddress = it.take(240) },
                        label = { Text(if (isHi) "कार्यालय का पता" else "Office Address") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = officeHours,
                            onValueChange = { officeHours = it.take(80) },
                            label = { Text(if (isHi) "कार्यालय समय" else "Office Hours") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = responseDaysText,
                            onValueChange = { responseDaysText = it.filter(Char::isDigit).take(3) },
                            label = { Text(if (isHi) "उत्तर अवधि (दिन, वैकल्पिक)" else "Response Days (Optional)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("privacy_response_days_input")
                        )
                    }
                    Text(
                        text = if (isHi) "कोई डिफ़ॉल्ट अवधि पूर्व-निर्धारित नहीं है — अपने स्कूल/वकील द्वारा तय दिन दर्ज करें (या खाली छोड़ें)।"
                        else "No legal period is pre-filled — enter your school-approved response days or leave blank.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )

                    HorizontalDivider()
                    Text(
                        text = if (isHi) "डेटा संरक्षण अधिकारी (DPO — वैकल्पिक)" else "Data Protection Officer (DPO — Optional)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = dpoName,
                        onValueChange = { dpoName = it.take(120) },
                        label = { Text(if (isHi) "DPO नाम (यदि लागू हो)" else "DPO Name (if applicable)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dpoPhone,
                            onValueChange = { dpoPhone = it.take(40) },
                            label = { Text(if (isHi) "DPO फ़ोन" else "DPO Phone") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dpoEmail,
                            onValueChange = { dpoEmail = it.take(120) },
                            label = { Text(if (isHi) "DPO ईमेल" else "DPO Email") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = noticeVersion,
                            onValueChange = { noticeVersion = it.take(30) },
                            label = { Text(if (isHi) "सूचना संस्करण" else "Notice Version") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = noticeDateIso,
                            onValueChange = { noticeDateIso = it.take(20) },
                            label = { Text(if (isHi) "प्रभावी तिथि (YYYY-MM-DD)" else "Effective Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = noticeIntro,
                        onValueChange = { noticeIntro = it.take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN) },
                        label = { Text(if (isHi) "सूचना परिचय (संपादन योग्य)" else "Privacy Notice Intro (Editable)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noticeRights,
                        onValueChange = { noticeRights = it.take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN) },
                        label = { Text(if (isHi) "अभिभावक/डेटा अधिकार अनुभाग (संपादन योग्य)" else "Parent / Data Principal Rights Text (Editable)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noticeSharing,
                        onValueChange = { noticeSharing = it.take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN) },
                        label = { Text(if (isHi) "डेटा साझाकरण विवरण (संपादन योग्य)" else "Data Sharing Disclosure (Editable)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noticeSecurity,
                        onValueChange = { noticeSecurity = it.take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN) },
                        label = { Text(if (isHi) "सुरक्षा उपाय (संपादन योग्य)" else "Security Measures Text (Editable)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = liveBusNoticeDraft,
                        onValueChange = { liveBusNoticeDraft = it.take(PrivacyDpdpNotices.MAX_LIVE_BUS_NOTICE_LEN) },
                        label = {
                            Text(
                                if (isHi) "लाइव बस स्थान सूचना (संपादन योग्य — डिफ़ॉल्ट के लिए खाली छोड़ें)"
                                else "Live Bus Location Notice (Editable — blank uses default)"
                            )
                        },
                        placeholder = {
                            Text(
                                if (isHi) PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_HI
                                else PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_EN
                            )
                        },
                        supportingText = {
                            Text(
                                if (isHi) {
                                    "${liveBusNoticeDraft.length}/${PrivacyDpdpNotices.MAX_LIVE_BUS_NOTICE_LEN} • केवल सॉफ़्टवेयर सहायता — उपयोग से पहले अपने वकील/CA से पुष्टि कराएँ।"
                                } else {
                                    "${liveBusNoticeDraft.length}/${PrivacyDpdpNotices.MAX_LIVE_BUS_NOTICE_LEN} • Software template only (not legal advice) — have your lawyer/CA approve before publishing."
                                }
                            )
                        },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("privacy_live_bus_notice_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHi) "प्रवेश से पहले आवश्यक सहमति अनिवार्य करें" else "Require mandatory consents before completing admission",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isHi) "डिफ़ॉल्ट बंद (गैर-अवरोधक)।" else "Default OFF (non-blocking checklist).",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = requireConsentAdmission,
                            onCheckedChange = { requireConsentAdmission = it },
                            modifier = Modifier.testTag("privacy_require_consent_admission_switch")
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val nextOverrides = purposeOverrides.toMutableMap().apply {
                                    val trimmedBusNotice = liveBusNoticeDraft.trim()
                                    if (trimmedBusNotice.isEmpty()) {
                                        remove(PrivacyDpdpNotices.LIVE_BUS_NOTICE_OVERRIDE_KEY)
                                    } else {
                                        put(PrivacyDpdpNotices.LIVE_BUS_NOTICE_OVERRIDE_KEY, trimmedBusNotice)
                                    }
                                }
                                onSaveProfile(
                                    profile.copy(
                                        dataControllerName = controllerName.trim(),
                                        grievanceOfficerName = officerName.trim(),
                                        grievanceOfficerPhone = officerPhone.trim(),
                                        grievanceOfficerEmail = officerEmail.trim(),
                                        grievanceOfficerAddress = officerAddress.trim(),
                                        grievanceOfficeHours = officeHours.trim(),
                                        responseTimePromiseDays = responseDaysText.toIntOrNull()?.coerceIn(0, 365) ?: 0,
                                        dpoName = dpoName.trim(),
                                        dpoEmail = dpoEmail.trim(),
                                        dpoPhone = dpoPhone.trim(),
                                        noticeVersion = noticeVersion.trim().ifBlank { "1.0" },
                                        noticeEffectiveDateIso = noticeDateIso.trim(),
                                        noticeIntroText = noticeIntro.trim(),
                                        noticeRightsText = noticeRights.trim(),
                                        noticeSharingText = noticeSharing.trim(),
                                        noticeSecurityText = noticeSecurity.trim(),
                                        requireConsentBeforeAdmissionComplete = requireConsentAdmission,
                                        categoryPurposeOverrides = nextOverrides
                                    )
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("privacy_save_profile_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isHi) "प्रोफ़ाइल सहेजें" else "Save Profile")
                        }
                        OutlinedButton(
                            onClick = onExportPdf,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("privacy_export_notice_pdf_button")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isHi) "सूचना PDF (A4)" else "Notice PDF (A4)")
                        }
                        OutlinedButton(
                            onClick = onExportHtml,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("privacy_export_notice_html_button")
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isHi) "वेबसाइट HTML" else "Website HTML")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = if (isHi) "2. हम कौन-सा डेटा रखते हैं और क्यों (${inventory.size} श्रेणियाँ)" else "2. What Data We Keep & Why (${inventory.size} Categories)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(inventory, key = { it.key.id }) { row ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHi) row.labelHi else row.labelEn,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                editingCategoryId = row.key.id
                                editingCategoryDraft = row.purposeText
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = if (isHi) "उद्देश्य संपादित करें" else "Edit purpose"
                            )
                        }
                    }
                    Text(
                        text = row.purposeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusChip(
                            text = if (isHi) "पहुँच: ${row.whoCanSeeHi}" else "Access: ${row.whoCanSeeEn}",
                            tone = StatusMessageTone.NEUTRAL
                        )
                        StatusChip(
                            text = if (isHi) "अवधि: ${row.retentionSummaryHi}" else "Retention: ${row.retentionSummaryEn}",
                            tone = StatusMessageTone.INFO
                        )
                        if (row.parentAppAllowedFields.isNotEmpty()) {
                            StatusChip(
                                text = (if (isHi) "अभिभावक ऐप: " else "Parent app: ") + row.parentAppAllowedFields.joinToString(", "),
                                tone = StatusMessageTone.SUCCESS
                            )
                        } else {
                            StatusChip(
                                text = if (isHi) "अभिभावक ऐप में साझा नहीं" else "Not shared with Parent app",
                                tone = StatusMessageTone.NEUTRAL
                            )
                        }
                    }
                }
            }
        }
    }

    if (editingCategoryId != null) {
        AlertDialog(
            onDismissRequest = { editingCategoryId = null },
            title = { Text(if (isHi) "डेटा श्रेणी का उद्देश्य संपादित करें" else "Edit Category Purpose") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editingCategoryDraft,
                        onValueChange = { editingCategoryDraft = it.take(300) },
                        label = { Text(if (isHi) "स्कूल का उद्देश्य" else "School Purpose Description") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (isHi) "परिवर्तन सहेजने के लिए ऊपर 'प्रोफ़ाइल सहेजें' दबाएँ।" else "Tap 'Save Profile' after editing to save changes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val id = editingCategoryId!!
                    val next = purposeOverrides.toMutableMap()
                    if (editingCategoryDraft.isBlank()) next.remove(id) else next[id] = editingCategoryDraft.trim()
                    purposeOverrides = next
                    editingCategoryId = null
                }) {
                    Text(if (isHi) "लागू करें" else "Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCategoryId = null }) {
                    Text(if (isHi) "रद्द करें" else "Cancel")
                }
            }
        )
    }
}

// =============================================================================
// TAB 1 — CONSENT REGISTER (PURPOSES, QUICK-START, BULK MARK + UNDO, REPORTS)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsentRegisterHubTab(
    uiState: SchoolUiState,
    profile: SchoolPrivacyProfile,
    students: List<StudentEntity>,
    isHi: Boolean,
    viewModel: SchoolViewModel?,
    onOpenStudentConsent: (StudentEntity) -> Unit
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val activePurposes = remember(profile) { profile.activePurposes() }
    val activeStudents = remember(students) { students.filter { com.example.domain.StudentLifecycle.isActive(it) } }
    val classNames = remember(activeStudents) { activeStudents.map { it.className }.filter { it.isNotBlank() }.distinct().sorted() }

    var selectedClassFilter by remember { mutableStateOf("") }
    var showAddPurposeDialog by remember { mutableStateOf(false) }
    var showBulkMarkDialog by remember { mutableStateOf(false) }

    val pendingRows = remember(activeStudents, uiState.studentDocIdByLongId, activePurposes, uiState.consentRecordsByStudentId, selectedClassFilter) {
        ConsentRegisterEngine.buildClassPendingReport(
            students = activeStudents,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            purposes = activePurposes,
            recordsByStudentId = uiState.consentRecordsByStudentId,
            classFilter = selectedClassFilter
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_consent_tab_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isHi) "स्कूल के सहमति उद्देश्य (${activePurposes.size})" else "School Consent Purposes (${activePurposes.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (activePurposes.isEmpty()) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            title = if (isHi) "अभी कोई सहमति उद्देश्य नहीं" else "No consent purposes configured yet",
                            message = if (isHi) "हर स्कूल अपने उद्देश्य स्वयं तय करता है। आप 5 सामान्य उद्देश्य तुरंत जोड़कर संपादित कर सकते हैं या नया बना सकते हैं।"
                            else "Every school defines its own consent purposes. Use Quick-Start to add 5 common editable purposes or add your own."
                        )
                    } else {
                        activePurposes.forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p.displayName(isHi),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = (if (isHi) p.effectKind.labelHi else p.effectKind.labelEn) +
                                            if (p.requiredForAdmission) (if (isHi) " • प्रवेश हेतु आवश्यक" else " • Required") else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        val updated = profile.consentPurposes.map {
                                            if (it.key == p.key) it.copy(active = false) else it
                                        }
                                        viewModel?.saveSchoolPrivacyProfile(profile.copy(consentPurposes = updated))
                                    }
                                ) {
                                    Text(if (isHi) "निष्क्रिय" else "Archive")
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel?.applyConsentPurposeQuickStart() },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("privacy_consent_quickstart_button")
                        ) {
                            Icon(Icons.Default.GppGood, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isHi) "त्वरित प्रारंभ (5 उद्देश्य)" else "Quick-Start (5 Purposes)")
                        }
                        OutlinedButton(
                            onClick = { showAddPurposeDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("privacy_add_purpose_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isHi) "नया उद्देश्य" else "Add Purpose")
                        }
                    }
                }
            }
        }

        if (activePurposes.isNotEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isHi) "कक्षा फ़िल्टर, बल्क सहमति व रिपोर्ट" else "Class Filter, Bulk Mark & Reports",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedClassFilter.isBlank(),
                                onClick = { selectedClassFilter = "" },
                                label = { Text(if (isHi) "सभी कक्षाएँ" else "All Classes") }
                            )
                            classNames.forEach { cls ->
                                FilterChip(
                                    selected = selectedClassFilter == cls,
                                    onClick = { selectedClassFilter = cls },
                                    label = { Text(cls) }
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showBulkMarkDialog = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("privacy_bulk_mark_consent_button")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isHi) "बल्क सहमति दर्ज करें" else "Bulk Mark Received")
                            }
                            if (uiState.lastBulkConsentUndo != null) {
                                OutlinedButton(
                                    onClick = { viewModel?.undoLastBulkConsentUpdate() },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("privacy_undo_bulk_consent_button")
                                ) {
                                    Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isHi) "बल्क पूर्ववत करें" else "Undo Last Bulk")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel?.exportPendingConsentReport(selectedClassFilter, asCsv = false) { f ->
                                        if (f != null) PdfExportHelper.shareFile(context, f, "application/pdf", "Pending Consents PDF")
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isHi) "लंबित PDF" else "Pending PDF")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel?.exportPendingConsentReport(selectedClassFilter, asCsv = true) { f ->
                                        if (f != null) PdfExportHelper.shareFile(context, f, "text/csv", "Pending Consents CSV")
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isHi) "लंबित CSV" else "Pending CSV")
                            }
                            OutlinedButton(
                                onClick = {
                                    val classStudents = activeStudents.filter {
                                        selectedClassFilter.isBlank() || it.className.equals(selectedClassFilter, ignoreCase = true)
                                    }
                                    viewModel?.exportConsentFormsPdf(classStudents) { f ->
                                        if (f != null) PdfExportHelper.shareFile(context, f, "application/pdf", "Consent Forms PDF")
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isHi) "कक्षा सहमति फ़ॉर्म PDF" else "Class Forms PDF")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = if (isHi) "लंबित सहमति वाले छात्र (${pendingRows.size})" else "Students with Pending Consent (${pendingRows.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (pendingRows.isEmpty()) {
                item {
                    StatusMessageBox(
                        tone = StatusMessageTone.SUCCESS,
                        message = if (isHi) "चयनित कक्षा में कोई लंबित सहमति नहीं है।" else "No pending consents in the selected class filter."
                    )
                }
            } else {
                items(pendingRows, key = { it.studentDocId }) { row ->
                    val studentObj = activeStudents.firstOrNull {
                        (uiState.studentDocIdByLongId[it.id] ?: it.id.toString()) == row.studentDocId
                    }
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${row.studentName} (${row.className} ${row.section})".trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = (if (isHi) "लंबित: " else "Pending: ") +
                                        (if (isHi) row.pendingPurposesHi else row.pendingPurposesEn).joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            StatusChip(
                                text = "${row.givenCount}/${row.totalPurposes}",
                                tone = StatusMessageTone.WARNING
                            )
                            if (studentObj != null) {
                                TextButton(
                                    onClick = { onOpenStudentConsent(studentObj) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(if (isHi) "खोलें" else "Open")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPurposeDialog) {
        AddConsentPurposeDialog(
            isHi = isHi,
            existingCount = profile.consentPurposes.size,
            onDismiss = { showAddPurposeDialog = false },
            onAdd = { newPurpose ->
                viewModel?.saveSchoolPrivacyProfile(
                    profile.copy(consentPurposes = profile.consentPurposes + newPurpose)
                )
                showAddPurposeDialog = false
            }
        )
    }

    if (showBulkMarkDialog && activePurposes.isNotEmpty()) {
        BulkMarkConsentDialog(
            isHi = isHi,
            purposes = activePurposes,
            targetStudents = activeStudents.filter {
                selectedClassFilter.isBlank() || it.className.equals(selectedClassFilter, ignoreCase = true)
            },
            classLabel = selectedClassFilter.ifBlank { if (isHi) "सभी कक्षाएँ" else "All Classes" },
            onDismiss = { showBulkMarkDialog = false },
            onConfirm = { purpose, channel ->
                val list = activeStudents.filter {
                    selectedClassFilter.isBlank() || it.className.equals(selectedClassFilter, ignoreCase = true)
                }
                viewModel?.bulkMarkConsentGivenForStudents(list, purpose, channel)
                showBulkMarkDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddConsentPurposeDialog(
    isHi: Boolean,
    existingCount: Int,
    onDismiss: () -> Unit,
    onAdd: (ConsentPurposeDefinition) -> Unit
) {
    var nameEn by remember { mutableStateOf("") }
    var nameHi by remember { mutableStateOf("") }
    var descEn by remember { mutableStateOf("") }
    var required by remember { mutableStateOf(false) }
    var effectKind by remember { mutableStateOf(ConsentPurposeEffectKind.GENERAL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHi) "नया सहमति उद्देश्य जोड़ें" else "Add Consent Purpose") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it.take(100) },
                    label = { Text(if (isHi) "नाम (English)" else "Purpose Name (English)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nameHi,
                    onValueChange = { nameHi = it.take(100) },
                    label = { Text(if (isHi) "नाम (हिंदी, वैकल्पिक)" else "Name (Hindi, optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = descEn,
                    onValueChange = { descEn = it.take(300) },
                    label = { Text(if (isHi) "विवरण" else "Description") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (isHi) "वापसी (Withdrawal) प्रभाव:" else "Withdrawal Effect:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConsentPurposeEffectKind.entries.forEach { kind ->
                        FilterChip(
                            selected = effectKind == kind,
                            onClick = { effectKind = kind },
                            label = { Text(if (isHi) kind.labelHi else kind.labelEn) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = required, onCheckedChange = { required = it })
                    Text(if (isHi) "प्रवेश के लिए आवश्यक चिह्नित करें" else "Mark as required for admission")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = nameEn.isNotBlank() || nameHi.isNotBlank(),
                onClick = {
                    val key = ConsentPurposeDefinition.makeKey(nameEn.ifBlank { nameHi })
                    onAdd(
                        ConsentPurposeDefinition(
                            key = key,
                            nameEn = nameEn.ifBlank { nameHi }.trim(),
                            nameHi = nameHi.trim(),
                            descriptionEn = descEn.trim(),
                            requiredForAdmission = required,
                            effectKind = effectKind,
                            active = true,
                            sortOrder = existingCount
                        )
                    )
                }
            ) {
                Text(if (isHi) "जोड़ें" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHi) "रद्द करें" else "Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkMarkConsentDialog(
    isHi: Boolean,
    purposes: List<ConsentPurposeDefinition>,
    targetStudents: List<StudentEntity>,
    classLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (ConsentPurposeDefinition, ConsentChannel) -> Unit
) {
    var selectedPurpose by remember { mutableStateOf(purposes.first()) }
    var selectedChannel by remember { mutableStateOf(ConsentChannel.PAPER_FORM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHi) "बल्क सहमति दर्ज करें" else "Bulk Mark Consent Received") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusMessageBox(
                    tone = StatusMessageTone.INFO,
                    message = if (isHi) "पूर्वावलोकन: $classLabel के ${targetStudents.size} सक्रिय छात्रों के लिए सहमति 'प्राप्त' चिह्नित होगी (बाद में Undo उपलब्ध है)।"
                    else "Preview: ${targetStudents.size} active student(s) in $classLabel will be marked GIVEN (Undo is available right after)."
                )
                Text(
                    text = if (isHi) "उद्देश्य चुनें:" else "Select Purpose:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    purposes.forEach { p ->
                        FilterChip(
                            selected = selectedPurpose.key == p.key,
                            onClick = { selectedPurpose = p },
                            label = { Text(p.displayName(isHi)) }
                        )
                    }
                }
                Text(
                    text = if (isHi) "माध्यम (Channel):" else "Channel:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConsentChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = selectedChannel == ch,
                            onClick = { selectedChannel = ch },
                            label = { Text(if (isHi) ch.labelHi else ch.labelEn) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = targetStudents.isNotEmpty(),
                onClick = { onConfirm(selectedPurpose, selectedChannel) }
            ) {
                Text(if (isHi) "पुष्टि करें (${targetStudents.size})" else "Confirm (${targetStudents.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHi) "रद्द करें" else "Cancel") }
        }
    )
}

