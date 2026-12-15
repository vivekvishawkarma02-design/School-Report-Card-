package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.CertificateEngine
import com.example.domain.CertificateRegisterStatusFilter
import com.example.domain.CertificateType
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentLifecycle
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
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
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CertificatesScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    initialStudentId: Long? = null,
    initialTabIndex: Int? = null,
    onInitialStudentConsumed: () -> Unit = {},
    onOpenCertificatePdf: ((SchoolCertificateRecord) -> Unit)? = null,
    onOpenFeeCollectionForStudent: (StudentEntity) -> Unit = {},
    onOpenTransport: () -> Unit = {},
    onOpenGatePickups: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val isOwner = uiState.isOwner
    val canEdit = OfficeOpsAccessEvaluator.canEditCertificates(uiState.accessProfile, activeSchoolDocId) ||
        uiState.canEditCertificates
    val tcIndex = remember(uiState.schoolCertificates) {
        StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val glass = AppTheme.glass

    val schoolStudents = remember(uiState.allStudents, activeSchool.id, session, tcIndex) {
        uiState.allStudents
            .filter { it.schoolId == activeSchool.id && it.session.equals(session, ignoreCase = true) }
            .sortedWith(
                compareBy<StudentEntity>(
                    { !StudentLifecycle.isActive(it, studentDocId = uiState.studentDocIdFor(it.id), tcIndex = tcIndex, schoolDocId = activeSchoolDocId) },
                    { it.className },
                    { it.section },
                    { it.rollNo },
                    { it.name }
                )
            )
    }

    var selectedTab by remember(canEdit, initialTabIndex) {
        mutableIntStateOf(initialTabIndex ?: if (canEdit) 0 else 1)
    }

    var selectedStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var studentSearchQuery by remember { mutableStateOf("") }
    var selectedCertType by remember {
        mutableStateOf(if (isOwner) CertificateType.TC else CertificateType.BONAFIDE)
    }
    var issueDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var reasonForLeaving by remember { mutableStateOf(CertificateEngine.DEFAULT_LEAVING_REASONS.first()) }
    var lastAttendanceDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var conduct by remember { mutableStateOf("Good") }
    var promotionStatus by remember { mutableStateOf("Promoted to next class") }
    var feeDuesStatus by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }
    var reissuingFromCert by remember { mutableStateOf<SchoolCertificateRecord?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var isIssuing by remember { mutableStateOf(false) }

    // M7 dialog states: Dues warning -> Atomic Leave Confirm, Bonafide warning, and Post-TC-Cancel checklist
    var pendingDuesWarningStudent by remember { mutableStateOf<Pair<StudentEntity, StudentLeavingEngine.StudentLeavingDuesSummary>?>(null) }
    var pendingProceedWithDuesReason by remember { mutableStateOf("") }
    var pendingLeaveConfirmStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var pendingBonafideWarning by remember { mutableStateOf<Pair<StudentEntity, StudentLeavingEngine.BonafideIssueWarning>?>(null) }
    var completedTcCancelChecklist by remember { mutableStateOf<Pair<SchoolCertificateRecord, StudentLeavingEngine.TcCancelChecklist>?>(null) }

    val selectedStudentDues = remember(
        selectedStudent,
        uiState.feeStructures,
        uiState.studentFeeOverrides,
        uiState.feeReceipts,
        uiState.transportRoutes,
        uiState.feePolicies,
        uiState.schoolCalendars,
        issueDateIso,
        activeSchoolDocId,
        session
    ) {
        val stu = selectedStudent ?: return@remember null
        val calendar = uiState.schoolCalendars.firstOrNull {
            it.schoolId == activeSchoolDocId && it.session.equals(session, ignoreCase = true)
        }
        StudentLeavingEngine.summarizeAccountForLeaving(
            account = uiState.computeStudentFeeAccount(stu),
            policy = uiState.feePolicyForSchool(activeSchoolDocId),
            asOfDateIso = issueDateIso.ifBlank { LeaveSubDateUtils.todayIso() },
            schoolCalendar = calendar
        )
    }

    LaunchedEffect(selectedStudent?.id, selectedStudentDues?.computedTcDuesWording) {
        if (selectedStudentDues != null) {
            feeDuesStatus = selectedStudentDues.computedTcDuesWording
            pendingProceedWithDuesReason = ""
        }
    }

    var registerSearch by remember { mutableStateOf("") }
    var registerTypeFilter by remember { mutableStateOf<CertificateType?>(null) }
    var registerAllSessions by remember { mutableStateOf(false) }
    var registerStatusFilter by remember { mutableStateOf(CertificateRegisterStatusFilter.ALL) }
    var registerFromDateIso by remember { mutableStateOf("") }
    var registerToDateIso by remember { mutableStateOf("") }
    var showDateRangeInputs by remember { mutableStateOf(false) }
    var cancelTargetCert by remember { mutableStateOf<SchoolCertificateRecord?>(null) }
    var cancelReasonText by remember { mutableStateOf("") }
    var cancelError by remember { mutableStateOf<String?>(null) }

    val entityLookup = remember(
        uiState.allStudents,
        uiState.studentDocIdByLongId,
        uiState.schoolDocIdByLongId,
        uiState.schoolClasses,
        activeSchoolDocId,
        session
    ) {
        uiState.entityLookup(activeSchoolDocId, session)
    }

    LaunchedEffect(initialStudentId, schoolStudents) {
        if (initialStudentId != null) {
            val found = schoolStudents.firstOrNull { it.id == initialStudentId }
            if (found != null) {
                selectedStudent = found
                if (canEdit) selectedTab = 0
                onInitialStudentConsumed()
            }
        }
    }

    val registerList = remember(
        uiState.schoolCertificates,
        activeSchoolDocId,
        session,
        registerAllSessions,
        registerTypeFilter,
        registerStatusFilter,
        registerFromDateIso,
        registerToDateIso,
        entityLookup,
        registerSearch
    ) {
        CertificateEngine.filterRegister(
            certificates = uiState.schoolCertificates,
            schoolId = activeSchoolDocId,
            session = session,
            allSessions = registerAllSessions,
            typeFilter = registerTypeFilter,
            includeCancelled = registerStatusFilter != CertificateRegisterStatusFilter.ISSUED_ONLY,
            statusFilter = registerStatusFilter,
            fromDateIso = registerFromDateIso,
            toDateIso = registerToDateIso,
            entityLookup = entityLookup,
            searchQuery = registerSearch
        )
    }

    val nextPreviewNumber = remember(
        activeSchoolDocId,
        session,
        selectedCertType,
        uiState.deviceNodeCode,
        uiState.schoolCertificates
    ) {
        CertificateEngine.generateNextCertificateNumber(
            schoolId = activeSchoolDocId,
            session = session,
            certificateType = selectedCertType,
            deviceNodeCode = uiState.deviceNodeCode,
            existingCertificates = uiState.schoolCertificates
        ).first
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

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase10_certificates_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "प्रमाण पत्र", "Certificates"),
                subtitle = "${p10Label(isHindi, "सत्र", "Session")}: $session",
                onNavigationClick = onBack,
                backTestTag = "cert_back_button"
            )

            if (canEdit) {
                GlassScrollableTabStrip(
                    selectedTabIndex = selectedTab.coerceIn(0, 1),
                    tabs = listOf(
                        p10Label(isHindi, "प्रमाण पत्र बनाएँ", "Prepare Certificate") to "cert_tab_prepare",
                        p10Label(isHindi, "रजिस्टर (${registerList.size})", "Register (${registerList.size})") to "cert_tab_register"
                    ),
                    onSelectTab = { selectedTab = it }
                )
            } else {
                val infoPalette = semanticColorsFor(StatusTone.INFO)
                GlassCard(
                    modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screenHorizontal, vertical = DesignTokens.Spacing.sm),
                    shape = RoundedCornerShape(DesignTokens.Radius.card),
                    tintOverride = infoPalette.container,
                    borderOverride = BorderStroke(1.dp, infoPalette.border)
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "केवल देखने की अनुमति — आप जारी प्रमाण पत्र देख और PDF प्रिंट कर सकते हैं।",
                            "View-only access — you can view the register and print/share A4 PDFs."
                        ),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                        color = infoPalette.content
                    )
                }
            }

            if (selectedTab == 0 && canEdit) {
                // ======================== PREPARE TAB ========================
                val prepareBottomPadding = rememberScrollBottomPadding()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = DesignTokens.Spacing.screenHorizontal,
                            end = DesignTokens.Spacing.screenHorizontal,
                            top = DesignTokens.Spacing.md,
                            bottom = if (selectedStudent == null) prepareBottomPadding else DesignTokens.Spacing.md
                        ),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
                ) {
                    val activeReissueCert = reissuingFromCert
                    if (activeReissueCert != null) {
                        val warnPalette = semanticColorsFor(StatusTone.WARNING)
                        GlassCard(
                            shape = RoundedCornerShape(DesignTokens.Radius.card),
                            tintOverride = warnPalette.container,
                            borderOverride = BorderStroke(1.dp, warnPalette.border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    AdaptiveTitleText(
                                        text = p10Label(
                                            isHindi,
                                            "पुनः जारी: ${activeReissueCert.certificateNumber}",
                                            "Re-issuing cancelled cert: ${activeReissueCert.certificateNumber}"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = warnPalette.content
                                    )
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "नया प्रमाण पत्र नंबर अपने आप बनेगा और पुराने से जुड़ा रहेगा।",
                                            "A new unique number will be generated and linked to the cancelled certificate."
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                                        color = colors.textSecondary
                                    )
                                }
                                TextActionButton(
                                    text = p10Label(isHindi, "हटाएँ", "Clear"),
                                    onClick = { reissuingFromCert = null },
                                    isHindi = isHindi
                                )
                            }
                        }
                    }

                    SectionHeader(
                        title = p10Label(isHindi, "1. प्रमाण पत्र चुनें", "1. Choose Certificate Type"),
                        leadingIcon = AppIcons.Certificates
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        CertificateType.entries.forEach { type ->
                            val active = selectedCertType == type
                            val labelText = when (type) {
                                CertificateType.TC -> p10Label(isHindi, "TC • स्थानांतरण", "TC • Transfer")
                                CertificateType.BONAFIDE -> p10Label(isHindi, "Bonafide • अध्ययन", "Bonafide • Study")
                                CertificateType.CHARACTER -> p10Label(isHindi, "Character • चरित्र", "Character • Conduct")
                            }
                            GlassChip(
                                label = labelText,
                                selected = active,
                                onClick = {
                                    selectedCertType = type
                                    formError = null
                                },
                                modifier = Modifier.testTag("cert_type_${type.wireValue.lowercase()}")
                            )
                        }
                    }

                    KeyNumberSummaryCard(
                        title = p10Label(isHindi, "अगला प्रमाण पत्र नंबर", "Next Certificate No."),
                        subtitle = p10Label(isHindi, "ऑफ़लाइन-सुरक्षित अनुक्रम", "Offline-safe sequence"),
                        keyValue = nextPreviewNumber,
                        leadingIcon = Icons.Default.Verified,
                        badgeText = selectedCertType.shortLabel
                    )

                    SectionHeader(
                        title = p10Label(isHindi, "2. छात्र चुनें (छात्र रजिस्टर से)", "2. Select Student"),
                        leadingIcon = AppIcons.Students
                    )

                    val stu = selectedStudent
                    if (stu != null) {
                        InfoCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cert_selected_student_card")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.md)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(radii.sm),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            tint = colors.primaryAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    StudentNameWithStatus(
                                        student = stu,
                                        studentDocId = uiState.studentDocIdFor(stu.id),
                                        certificates = uiState.schoolCertificates,
                                        tcIndex = tcIndex,
                                        schoolDocId = activeSchoolDocId,
                                        isHindi = isHindi,
                                        showBonafideChip = true,
                                        sessionForBonafide = session,
                                        nameStyle = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Adm: ${stu.admNo} • Class ${stu.className}-${stu.section} • Roll ${stu.rollNo}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primaryAccent
                                    )
                                    Text(
                                        text = "${p10Label(isHindi, "पिता", "Father")}: ${stu.fatherName.ifBlank { "—" }} • DOB: ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(stu.dob, isHindi).ifBlank { "—" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            AdaptiveActionRow(
                                actions = listOf(
                                    AdaptiveActionItem(
                                        id = "change_student",
                                        label = p10Label(isHindi, "बदलें", "Change Student"),
                                        onClick = { selectedStudent = null },
                                        variant = GlassButtonVariant.Secondary,
                                        testTag = "cert_change_student_button"
                                    )
                                )
                            )
                        }
                    } else {
                        GlassTextField(
                            value = studentSearchQuery,
                            onValueChange = { studentSearchQuery = it },
                            label = p10Label(isHindi, "छात्र का नाम, Adm No या कक्षा खोजें", "Search student name, Adm No, or class"),
                            leadingIcon = Icons.Default.Search,
                            singleLine = true,
                            modifier = Modifier.testTag("cert_student_search_input")
                        )
                        val matchingStudents = remember(schoolStudents, studentSearchQuery) {
                            val q = studentSearchQuery.trim()
                            if (q.isEmpty()) schoolStudents.take(15)
                            else schoolStudents.filter {
                                it.name.contains(q, ignoreCase = true) ||
                                    it.admNo.contains(q, ignoreCase = true) ||
                                    it.className.contains(q, ignoreCase = true) ||
                                    it.fatherName.contains(q, ignoreCase = true)
                            }.take(20)
                        }
                        if (matchingStudents.isEmpty()) {
                            DesignEmptyState(
                                title = p10Label(isHindi, "कोई छात्र नहीं मिला", "No matching students"),
                                message = p10Label(isHindi, "पहले छात्र रजिस्टर में छात्र जोड़ें।", "Add students in Student Register first."),
                                icon = AppIcons.Students,
                                isHindi = isHindi
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                                matchingStudents.forEach { stu ->
                                    InfoCard(
                                        onClick = {
                                            selectedStudent = stu
                                            formError = null
                                        },
                                        modifier = Modifier.testTag("cert_pick_student_${stu.admNo}")
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            StudentNameWithStatus(
                                                student = stu,
                                                studentDocId = uiState.studentDocIdFor(stu.id),
                                                certificates = uiState.schoolCertificates,
                                                tcIndex = tcIndex,
                                                schoolDocId = activeSchoolDocId,
                                                isHindi = isHindi,
                                                nameStyle = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "Adm ${stu.admNo} • ${stu.className}-${stu.section} • ${stu.fatherName.ifBlank { "—" }}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (selectedStudent != null) {
                        CollapsibleGlassSection(
                            title = p10Label(isHindi, "3. विवरण जाँचें / संपादित करें", "3. Review / Edit Details"),
                            leadingIcon = Icons.Default.Description,
                            initiallyExpanded = true
                        ) {
                            GlassTextField(
                                value = issueDateIso,
                                onValueChange = { issueDateIso = it },
                                label = p10Label(isHindi, "जारी तिथि", "Issue Date"),
                                placeholder = LeaveSubDateUtils.todayIso(),
                                singleLine = true,
                                modifier = Modifier.testTag("cert_issue_date_input")
                            )

                            if (selectedCertType == CertificateType.TC) {
                                GlassTextField(
                                    value = reasonForLeaving,
                                    onValueChange = { reasonForLeaving = it },
                                    label = p10Label(isHindi, "विद्यालय छोड़ने का कारण", "Reason for Leaving"),
                                    singleLine = false,
                                    modifier = Modifier.testTag("cert_reason_input")
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    CertificateEngine.DEFAULT_LEAVING_REASONS.forEach { preset ->
                                        GlassChip(
                                            label = preset,
                                            selected = reasonForLeaving == preset,
                                            onClick = { reasonForLeaving = preset }
                                        )
                                    }
                                }
                                GlassTextField(
                                    value = lastAttendanceDateIso,
                                    onValueChange = { lastAttendanceDateIso = it },
                                    label = p10Label(isHindi, "अंतिम उपस्थिति तिथि", "Last Attendance Date"),
                                    placeholder = LeaveSubDateUtils.todayIso(),
                                    singleLine = true
                                )
                                GlassTextField(
                                    value = promotionStatus,
                                    onValueChange = { promotionStatus = it },
                                    label = p10Label(isHindi, "पदोन्नति स्थिति", "Promotion Status"),
                                    singleLine = true
                                )
                                val computedDues = selectedStudentDues
                                if (computedDues != null) {
                                    val cs = MaterialTheme.colorScheme
                                    Surface(
                                        color = if (computedDues.isCleared) cs.secondaryContainer else cs.errorContainer,
                                        contentColor = if (computedDues.isCleared) cs.onSecondaryContainer else cs.onErrorContainer,
                                        shape = RoundedCornerShape(radii.md),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("cert_computed_dues_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(spacing.md),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = if (computedDues.isCleared) {
                                                    p10Label(isHindi, "शुल्क बकाया जाँच: सभी शुल्क जमा (₹0)", "Fee Dues Check: All school dues cleared (₹0)")
                                                } else {
                                                    p10Label(
                                                        isHindi,
                                                        "शुल्क बकाया जाँच: ${formatIndianRupees(computedDues.totalRemainingDueRs)} बकाया है",
                                                        "Fee Dues Check: ${formatIndianRupees(computedDues.totalRemainingDueRs)} pending"
                                                    )
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = p10Label(
                                                    isHindi,
                                                    "TC पर दर्ज स्थिति: \"${StudentLeavingEngine.resolveTcDuesWording(computedDues, feeDuesStatus)}\"",
                                                    "TC wording (auto-computed): \"${StudentLeavingEngine.resolveTcDuesWording(computedDues, feeDuesStatus)}\""
                                                ),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                    if (computedDues.refundableCautionDueRs > 0) {
                                        com.example.ui.designsystem.StatusMessageBox(
                                            tone = com.example.ui.designsystem.StatusMessageTone.INFO,
                                            icon = Icons.Default.AccountBalanceWallet,
                                            title = p10Label(
                                                isHindi,
                                                "वापसी देय: ${formatIndianRupees(computedDues.refundableCautionDueRs)}",
                                                "Refund due: ${formatIndianRupees(computedDues.refundableCautionDueRs)}"
                                            ),
                                            message = p10Label(
                                                isHindi,
                                                "जमा की गई वापसी योग्य जमानत — विद्यालय छोड़ते समय अलग से लौटाएं।",
                                                "Refundable caution deposit paid — settle refund separately upon leaving."
                                            ),
                                            modifier = Modifier.testTag("cert_refundable_caution_banner")
                                        )
                                    }
                                }
                                if (!isOwner) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        shape = RoundedCornerShape(radii.md),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = p10Label(
                                                isHindi,
                                                "केवल संस्था के मालिक ही TC जारी या रद्द कर सकते हैं। आप Bonafide या Character प्रमाण पत्र जारी कर सकते हैं।",
                                                "Only the Organisation Owner can issue or cancel a Transfer Certificate (TC). You can still issue Bonafide or Character certificates."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(spacing.md)
                                        )
                                    }
                                }
                            }

                            if (selectedCertType == CertificateType.TC || selectedCertType == CertificateType.CHARACTER) {
                                Text(
                                    text = p10Label(isHindi, "आचरण और चरित्र", "Conduct & Character"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    CertificateEngine.DEFAULT_CONDUCT_OPTIONS.forEach { option ->
                                        GlassChip(
                                            label = option,
                                            selected = conduct.equals(option, ignoreCase = true),
                                            onClick = { conduct = option }
                                        )
                                    }
                                }
                                GlassTextField(
                                    value = conduct,
                                    onValueChange = { conduct = it },
                                    label = p10Label(isHindi, "आचरण लिखें", "Conduct"),
                                    singleLine = true,
                                    modifier = Modifier.testTag("cert_conduct_input")
                                )
                            }

                            GlassTextField(
                                value = remarks,
                                onValueChange = { remarks = it },
                                label = p10Label(isHindi, "टिप्पणी / विशेष विवरण (वैकल्पिक)", "Remarks (Optional)"),
                                singleLine = false,
                                modifier = Modifier.testTag("cert_remarks_input")
                            )

                            if (formError != null) {
                                Text(
                                    text = formError!!,
                                    color = colors.negativeAmount,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            GlassSurface(
                                shape = RoundedCornerShape(radii.md),
                                intensity = GlassIntensity.Subtle,
                                tintOverride = if (glass.glassEnabled) colors.glassTintSubtle else colors.solidSubtleSurface
                            ) {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "नोट: जारी होने के बाद प्रमाण पत्र संपादित नहीं किया जा सकता। गलती होने पर कारण लिखकर रद्द और पुनः जारी करें।",
                                        "Note: Certificates are locked after issue. If there is a mistake, cancel with a reason and re-issue."
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(spacing.md)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.md))
                }

                val activeSelectedStudent = selectedStudent
                if (activeSelectedStudent != null) {
                    StickyGlassActionBar(
                        applyNavigationBarInsets = true,
                        summaryText = "${selectedCertType.shortLabel} • ${activeSelectedStudent.name}",
                        summaryValue = nextPreviewNumber
                    ) {
                        PrimaryButton(
                            text = if (isIssuing) {
                                p10Label(isHindi, "जारी हो रहा है...", "Issuing...")
                            } else if (selectedCertType == CertificateType.TC) {
                                p10Label(isHindi, "TC जारी करें और छात्र को छोड़ा चिह्नित करें", "Issue TC & Mark Left (PDF)")
                            } else {
                                p10Label(isHindi, "जारी करें और A4 PDF बनाएँ", "Issue & Generate A4 PDF")
                            },
                            leadingIcon = Icons.Default.PictureAsPdf,
                            enabled = !isIssuing && (selectedCertType != CertificateType.TC || isOwner),
                            isHindi = isHindi,
                            onClick = {
                                val stu = selectedStudent ?: return@PrimaryButton
                                val vm = viewModel ?: return@PrimaryButton
                                formError = null

                                if (selectedCertType == CertificateType.TC) {
                                    if (!isOwner) {
                                        formError = p10Label(isHindi, "केवल संस्था स्वामी ही TC जारी कर सकते हैं।", "Only the Organisation Owner can issue a TC.")
                                        return@PrimaryButton
                                    }
                                    if (reasonForLeaving.trim().length < 3) {
                                        formError = p10Label(isHindi, "कृपया विद्यालय छोड़ने का कारण लिखें।", "Please enter reason for leaving (min 3 characters).")
                                        return@PrimaryButton
                                    }
                                    val dues = selectedStudentDues ?: vm.computeStudentLeavingDues(stu)
                                    if (!dues.isCleared) {
                                        pendingDuesWarningStudent = stu to dues
                                    } else {
                                        pendingProceedWithDuesReason = ""
                                        feeDuesStatus = dues.computedTcDuesWording
                                        pendingLeaveConfirmStudent = stu
                                    }
                                } else if (selectedCertType == CertificateType.BONAFIDE) {
                                    val warning = vm.evaluateBonafideWarningsForStudent(stu)
                                    if (warning.hasAnyWarning) {
                                        pendingBonafideWarning = stu to warning
                                    } else {
                                        isIssuing = true
                                        vm.issueSchoolCertificate(
                                            student = stu,
                                            certificateType = selectedCertType,
                                            issueDateIso = issueDateIso,
                                            reasonForLeaving = "",
                                            lastAttendanceDateIso = lastAttendanceDateIso,
                                            conduct = conduct,
                                            promotionStatus = promotionStatus,
                                            feeDuesStatus = "",
                                            remarks = remarks,
                                            reissuedFromCert = reissuingFromCert
                                        ) { ok, err, savedCert ->
                                            isIssuing = false
                                            if (ok && savedCert != null) {
                                                reissuingFromCert = null
                                                if (onOpenCertificatePdf != null) onOpenCertificatePdf(savedCert)
                                                else vm.generateCertificateA4Pdf(savedCert)
                                                selectedTab = 1
                                            } else {
                                                formError = err
                                            }
                                        }
                                    }
                                } else {
                                    isIssuing = true
                                    vm.issueSchoolCertificate(
                                        student = stu,
                                        certificateType = selectedCertType,
                                        issueDateIso = issueDateIso,
                                        reasonForLeaving = "",
                                        lastAttendanceDateIso = lastAttendanceDateIso,
                                        conduct = conduct,
                                        promotionStatus = promotionStatus,
                                        feeDuesStatus = "",
                                        remarks = remarks,
                                        reissuedFromCert = reissuingFromCert
                                    ) { ok, err, savedCert ->
                                        isIssuing = false
                                        if (ok && savedCert != null) {
                                            reissuingFromCert = null
                                            if (onOpenCertificatePdf != null) onOpenCertificatePdf(savedCert)
                                            else vm.generateCertificateA4Pdf(savedCert)
                                            selectedTab = 1
                                        } else {
                                            formError = err
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cert_issue_and_pdf_button")
                        )
                    }
                }
            } else {
                CertificateRegisterTabContent(
                    session = session,
                    isHindi = isHindi,
                    isOwner = isOwner,
                    canEdit = canEdit,
                    registerSearch = registerSearch,
                    onRegisterSearchChange = { registerSearch = it },
                    registerAllSessions = registerAllSessions,
                    onRegisterAllSessionsChange = { registerAllSessions = it },
                    showDateRangeInputs = showDateRangeInputs,
                    onToggleShowDateRangeInputs = { showDateRangeInputs = !showDateRangeInputs },
                    registerFromDateIso = registerFromDateIso,
                    onRegisterFromDateChange = { registerFromDateIso = it },
                    registerToDateIso = registerToDateIso,
                    onRegisterToDateChange = { registerToDateIso = it },
                    registerTypeFilter = registerTypeFilter,
                    onRegisterTypeFilterChange = { registerTypeFilter = it },
                    registerStatusFilter = registerStatusFilter,
                    onRegisterStatusFilterChange = { registerStatusFilter = it },
                    onClearFilters = {
                        registerSearch = ""
                        registerAllSessions = false
                        registerTypeFilter = null
                        registerStatusFilter = CertificateRegisterStatusFilter.ALL
                        registerFromDateIso = ""
                        registerToDateIso = ""
                        showDateRangeInputs = false
                    },
                    registerList = registerList,
                    entityLookup = entityLookup,
                    deletedUserUids = uiState.deletedUserUids,
                    onOpenPdf = { cert ->
                        if (onOpenCertificatePdf != null) {
                            onOpenCertificatePdf(cert)
                        } else {
                            viewModel?.generateCertificateA4Pdf(cert)
                        }
                    },
                    onCancelClick = { cert ->
                        cancelTargetCert = cert
                        cancelReasonText = ""
                        cancelError = null
                    },
                    onReissueClick = { cert ->
                        val stu = schoolStudents.firstOrNull {
                            uiState.studentDocIdFor(it.id) == cert.studentId ||
                                it.admNo.equals(cert.studentAdmNo, ignoreCase = true)
                        }
                        selectedStudent = stu
                        selectedCertType = cert.certificateType
                        issueDateIso = LeaveSubDateUtils.todayIso()
                        reasonForLeaving = cert.reasonForLeaving
                        lastAttendanceDateIso = cert.lastAttendanceDateIso
                        conduct = cert.conduct
                        promotionStatus = cert.promotionStatus
                        remarks = cert.remarks
                        reissuingFromCert = cert
                        selectedTab = 0
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    val cert = cancelTargetCert
    if (cert != null) {
        val isTc = cert.certificateType == CertificateType.TC
        GlassDialog(
            onDismissRequest = { cancelTargetCert = null },
            icon = Icons.Default.Cancel,
            title = if (isTc) {
                p10Label(isHindi, "TC रद्द करें और छात्र को पुनः सक्रिय करें?", "Cancel TC & Restore Student?")
            } else {
                p10Label(isHindi, "प्रमाण पत्र रद्द करें?", "Cancel Certificate?")
            },
            subtitle = "${cert.certificateNumber} — ${cert.studentName} (${cert.certificateType.shortLabel})",
            confirmLabel = p10Label(isHindi, "रद्द करें", "Cancel Certificate"),
            isDestructiveConfirm = true,
            confirmTestTag = "cert_confirm_cancel_button",
            onConfirm = {
                if (isTc) {
                    viewModel?.cancelTcAndRestoreStudent(cert, cancelReasonText) { ok, err, checklist ->
                        if (ok) {
                            cancelTargetCert = null
                            if (checklist != null) {
                                completedTcCancelChecklist = cert to checklist
                            }
                        } else {
                            cancelError = err
                        }
                    }
                } else {
                    viewModel?.cancelSchoolCertificate(cert, cancelReasonText) { ok, err ->
                        if (ok) cancelTargetCert = null else cancelError = err
                    }
                }
            },
            dismissLabel = p10Label(isHindi, "वापस", "Close"),
            onDismiss = { cancelTargetCert = null }
        ) {
            Text(
                text = if (isTc) {
                    p10Label(
                        isHindi,
                        "TC हटाया नहीं जाएगा (सीरियल नंबर सुरक्षित रहेगा)। यह 'रद्द' चिह्नित होगा और छात्र पुनः सक्रिय हो जाएंगे। परिवहन और पिकअप स्वतः बहाल नहीं होंगे।",
                        "The TC will never be deleted (serial preserved). It will be marked Cancelled and the student restored to ACTIVE. Transport and pickup persons will NOT be silently restored."
                    )
                } else {
                    p10Label(
                        isHindi,
                        "प्रमाण पत्र हटाया नहीं जाएगा। यह रजिस्टर में 'रद्द' दिखेगा और आप नया प्रमाण पत्र पुनः जारी कर सकेंगे।",
                        "The certificate will remain in the register marked Cancelled, and you can then Re-issue a new one."
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            GlassTextField(
                value = cancelReasonText,
                onValueChange = {
                    cancelReasonText = it
                    cancelError = null
                },
                label = p10Label(isHindi, "रद्द करने का कारण (अनिवार्य)", "Reason for cancellation (required)"),
                singleLine = false,
                modifier = Modifier.testTag("cert_cancel_reason_input")
            )
            if (cancelError != null) {
                Text(
                    text = cancelError!!,
                    color = colors.negativeAmount,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    val duesWarningPair = pendingDuesWarningStudent
    if (duesWarningPair != null) {
        val (stu, dues) = duesWarningPair
        LeavingDuesWarningDialog(
            student = stu,
            duesSummary = dues,
            isOwner = isOwner,
            isHindi = isHindi,
            onCollectNow = {
                onOpenFeeCollectionForStudent(stu)
                pendingDuesWarningStudent = null
            },
            onProceedAnyway = { overrideReason, customWording ->
                pendingProceedWithDuesReason = overrideReason
                feeDuesStatus = StudentLeavingEngine.resolveTcDuesWording(dues, customWording)
                pendingLeaveConfirmStudent = stu
                pendingDuesWarningStudent = null
            },
            onDismiss = { pendingDuesWarningStudent = null }
        )
    }

    val stu = pendingLeaveConfirmStudent
    if (stu != null) {
        val stuDocId = uiState.studentDocIdFor(stu.id)
        val dues = selectedStudentDues
        val finalWording = if (dues != null) {
            StudentLeavingEngine.resolveTcDuesWording(dues, feeDuesStatus)
        } else {
            StudentLeavingEngine.DUES_CLEARED_WORDING
        }
        val activePickupsCount = uiState.authorizedPickups.count {
            it.schoolId == activeSchoolDocId && it.studentId == stuDocId && it.active
        }
        val openGatePassesCount = uiState.gatePasses.count {
            it.schoolId == activeSchoolDocId && it.studentId == stuDocId && !it.isCancelled && it.dateIso >= issueDateIso
        }
        LaunchedEffect(stuDocId, activeSchoolDocId) {
            if (stuDocId.isNotBlank()) {
                viewModel?.loadStudentDocumentsForStudent(stuDocId, activeSchoolDocId)
                viewModel?.loadLibraryLoansForLeavingCheckIfNeeded(activeSchoolDocId)
            }
        }
        val originalsToReturn = uiState.originalDocumentsToReturnForStudent(stuDocId, activeSchoolDocId)
        val libraryClearance = uiState.libraryClearanceForStudent(stuDocId, activeSchoolDocId)
        LeaveSchoolConfirmDialog(
            student = stu,
            issueTc = true,
            initialDateIso = issueDateIso,
            initialReason = reasonForLeaving,
            tcDuesWording = finalWording,
            refundableCautionDueRs = dues?.refundableCautionDueRs ?: 0,
            activePickupsCount = activePickupsCount,
            openGatePassesCount = openGatePassesCount,
            originalDocumentsToReturn = originalsToReturn,
            libraryClearance = libraryClearance,
            isHindi = isHindi,
            onConfirm = { confirmedDate, confirmedReason ->
                pendingLeaveConfirmStudent = null
                val vm = viewModel ?: return@LeaveSchoolConfirmDialog
                isIssuing = true
                vm.executeAtomicStudentLeave(
                    student = stu,
                    leftDateIso = confirmedDate,
                    leftReason = confirmedReason,
                    issueTc = true,
                    lastAttendanceDateIso = lastAttendanceDateIso,
                    conduct = conduct,
                    promotionStatus = promotionStatus,
                    remarks = remarks,
                    duesSummary = dues,
                    ownerSelectedTcDuesWording = finalWording,
                    proceedWithDuesReason = pendingProceedWithDuesReason,
                    reissuedFromCert = reissuingFromCert
                ) { ok, err, execRes ->
                    isIssuing = false
                    if (ok) {
                        reissuingFromCert = null
                        pendingProceedWithDuesReason = ""
                        val savedCert = execRes?.plan?.tcRecord
                        if (savedCert != null) {
                            if (onOpenCertificatePdf != null) onOpenCertificatePdf(savedCert)
                            else vm.generateCertificateA4Pdf(savedCert)
                        }
                        selectedTab = 1
                    } else {
                        formError = err
                    }
                }
            },
            onDismiss = { pendingLeaveConfirmStudent = null }
        )
    }

    val bonafideWarningPair = pendingBonafideWarning
    if (bonafideWarningPair != null) {
        val (stu, warning) = bonafideWarningPair
        BonafideWarningConfirmDialog(
            student = stu,
            warning = warning,
            isHindi = isHindi,
            onConfirm = {
                pendingBonafideWarning = null
                val vm = viewModel ?: return@BonafideWarningConfirmDialog
                isIssuing = true
                vm.issueSchoolCertificate(
                    student = stu,
                    certificateType = CertificateType.BONAFIDE,
                    issueDateIso = issueDateIso,
                    reasonForLeaving = "",
                    lastAttendanceDateIso = lastAttendanceDateIso,
                    conduct = conduct,
                    promotionStatus = promotionStatus,
                    feeDuesStatus = "",
                    remarks = remarks,
                    reissuedFromCert = reissuingFromCert
                ) { ok, err, savedCert ->
                    isIssuing = false
                    if (ok && savedCert != null) {
                        reissuingFromCert = null
                        if (onOpenCertificatePdf != null) onOpenCertificatePdf(savedCert)
                        else vm.generateCertificateA4Pdf(savedCert)
                        selectedTab = 1
                    } else {
                        formError = err
                    }
                }
            },
            onDismiss = { pendingBonafideWarning = null }
        )
    }

    val completedChecklistPair = completedTcCancelChecklist
    if (completedChecklistPair != null) {
        val (cert, checklist) = completedChecklistPair
        TcCancelChecklistDialog(
            cert = cert,
            checklist = checklist,
            isHindi = isHindi,
            onOpenTransport = onOpenTransport,
            onOpenPickups = onOpenGatePickups,
            onDismiss = { completedTcCancelChecklist = null }
        )
    }
}
