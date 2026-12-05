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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import com.example.data.StudentEntity
import com.example.domain.AuthorDisplayHelper
import com.example.domain.CertificateEngine
import com.example.domain.CertificateRegisterStatusFilter
import com.example.domain.CertificateType
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.SchoolCertificateRecord
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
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
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CertificatesScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    initialStudentId: Long? = null,
    initialTabIndex: Int? = null,
    onInitialStudentConsumed: () -> Unit = {},
    onOpenCertificatePdf: ((SchoolCertificateRecord) -> Unit)? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEdit = OfficeOpsAccessEvaluator.canEditCertificates(uiState.accessProfile, activeSchoolDocId) ||
        uiState.canEditCertificates

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val glass = AppTheme.glass

    val schoolStudents = remember(uiState.allStudents, activeSchool.id, session) {
        uiState.allStudents
            .filter { it.schoolId == activeSchool.id && it.session.equals(session, ignoreCase = true) }
            .sortedWith(compareBy<StudentEntity>({ !it.isActiveStatus }, { it.className }, { it.section }, { it.rollNo }, { it.name }))
    }

    var selectedTab by remember(canEdit, initialTabIndex) {
        mutableIntStateOf(initialTabIndex ?: if (canEdit) 0 else 1)
    }

    var selectedStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var studentSearchQuery by remember { mutableStateOf("") }
    var selectedCertType by remember { mutableStateOf(CertificateType.TC) }
    var issueDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var reasonForLeaving by remember { mutableStateOf(CertificateEngine.DEFAULT_LEAVING_REASONS.first()) }
    var lastAttendanceDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var conduct by remember { mutableStateOf("Good") }
    var promotionStatus by remember { mutableStateOf("Promoted to next class") }
    var feeDuesStatus by remember { mutableStateOf("All school dues cleared") }
    var remarks by remember { mutableStateOf("") }
    var reissuingFromCert by remember { mutableStateOf<SchoolCertificateRecord?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var isIssuing by remember { mutableStateOf(false) }

    var markLeftPromptTarget by remember { mutableStateOf<Pair<StudentEntity, SchoolCertificateRecord>?>(null) }
    var markLeftDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var markLeftReason by remember { mutableStateOf("") }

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
                title = p10Label(isHindi, "प्रमाण पत्र (Certificates)", "Certificates"),
                subtitle = "${activeSchool.name} • $session",
                onNavigationClick = onBack,
                backTestTag = "cert_back_button",
                actions = {
                    if (viewModel != null) {
                        BilingualLanguageToggleChip(
                            isHindi = isHindi,
                            onToggle = viewModel::toggleHindiLabels
                        )
                    }
                }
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
                GlassCard(
                    modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm),
                    intensity = GlassIntensity.Subtle,
                    tintOverride = colors.secondaryContainer
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "केवल देखने की अनुमति — आप जारी प्रमाण पत्र देख और PDF प्रिंट कर सकते हैं।",
                            "View-only access — you can view the register and print/share A4 PDFs."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSecondaryContainer
                    )
                }
            }

            if (selectedTab == 0 && canEdit) {
                // ======================== PREPARE TAB ========================
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.lg, vertical = spacing.md)
                        .then(
                            if (selectedStudent == null) Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                            else Modifier
                        ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    if (reissuingFromCert != null) {
                        GlassCard(
                            tintOverride = colors.warningMoneyDueContainer,
                            borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    AdaptiveTitleText(
                                        text = p10Label(
                                            isHindi,
                                            "पुनः जारी (Re-issue): ${reissuingFromCert!!.certificateNumber}",
                                            "Re-issuing cancelled cert: ${reissuingFromCert!!.certificateNumber}"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.warningMoneyDue
                                    )
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "नया प्रमाण पत्र नंबर अपने आप बनेगा और पुराने से जुड़ा रहेगा।",
                                            "A new unique number will be generated and linked to the cancelled certificate."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                GlassButton(
                                    text = p10Label(isHindi, "हटाएँ", "Clear"),
                                    onClick = { reissuingFromCert = null },
                                    variant = GlassButtonVariant.Text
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
                        title = p10Label(isHindi, "2. छात्र चुनें (Student Register से)", "2. Select Student"),
                        leadingIcon = AppIcons.Students
                    )

                    if (selectedStudent != null) {
                        val stu = selectedStudent!!
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cert_selected_student_card"),
                            intensity = GlassIntensity.Prominent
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
                                    AdaptiveTitleText(
                                        text = stu.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Adm: ${stu.admNo} • Class ${stu.className}-${stu.section} • Roll ${stu.rollNo}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.primaryAccent
                                    )
                                    Text(
                                        text = "${p10Label(isHindi, "पिता", "Father")}: ${stu.fatherName.ifBlank { "—" }} • DOB: ${stu.dob.ifBlank { "—" }}",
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
                            EmptyState(
                                title = p10Label(isHindi, "कोई छात्र नहीं मिला", "No matching students"),
                                message = p10Label(isHindi, "पहले Student Register में छात्र जोड़ें।", "Add students in Student Register first."),
                                icon = AppIcons.Students
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                matchingStudents.forEach { stu ->
                                    GlassCard(
                                        onClick = {
                                            selectedStudent = stu
                                            formError = null
                                        },
                                        intensity = GlassIntensity.Subtle,
                                        contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.md),
                                        modifier = Modifier.testTag("cert_pick_student_${stu.admNo}")
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                AdaptiveTitleText(
                                                    text = stu.name,
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Text(
                                                    text = "Adm ${stu.admNo} • ${stu.className}-${stu.section} • ${stu.fatherName.ifBlank { "—" }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textSecondary
                                                )
                                            }
                                            if (!stu.isActiveStatus) {
                                                Surface(
                                                    color = colors.negativeAmountContainer,
                                                    shape = RoundedCornerShape(radii.pill)
                                                ) {
                                                    Text(
                                                        text = p10Label(isHindi, "छोड़ दिया", "Left"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.negativeAmount,
                                                        modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                                                    )
                                                }
                                            }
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
                                label = p10Label(isHindi, "जारी तिथि (YYYY-MM-DD)", "Issue Date (YYYY-MM-DD)"),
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
                                    label = p10Label(isHindi, "अंतिम उपस्थिति तिथि (YYYY-MM-DD)", "Last Attendance Date (YYYY-MM-DD)"),
                                    singleLine = true
                                )
                                GlassTextField(
                                    value = promotionStatus,
                                    onValueChange = { promotionStatus = it },
                                    label = p10Label(isHindi, "पदोन्नति स्थिति (Promotion Status)", "Promotion Status"),
                                    singleLine = true
                                )
                                GlassTextField(
                                    value = feeDuesStatus,
                                    onValueChange = { feeDuesStatus = it },
                                    label = p10Label(isHindi, "फीस बकाया स्थिति (Fee Dues Status)", "Fee Dues Status"),
                                    singleLine = true
                                )
                            }

                            if (selectedCertType == CertificateType.TC || selectedCertType == CertificateType.CHARACTER) {
                                Text(
                                    text = p10Label(isHindi, "आचरण / चरित्र (Conduct)", "Conduct & Character"),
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
                                        "नोट: जारी होने के बाद प्रमाण पत्र संपादित नहीं किया जा सकता। गलती होने पर कारण लिखकर रद्द (Cancel) और पुनः जारी (Re-issue) करें।",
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

                if (selectedStudent != null) {
                    StickyGlassActionBar(
                        applyNavigationBarInsets = true,
                        summaryText = "${selectedCertType.shortLabel} • ${selectedStudent!!.name}",
                        summaryValue = nextPreviewNumber
                    ) {
                        GlassButton(
                            text = if (isIssuing) {
                                p10Label(isHindi, "जारी हो रहा है...", "Issuing...")
                            } else {
                                p10Label(isHindi, "जारी करें और A4 PDF बनाएँ", "Issue & Generate A4 PDF")
                            },
                            leadingIcon = Icons.Default.PictureAsPdf,
                            enabled = !isIssuing,
                            onClick = {
                                val stu = selectedStudent ?: return@GlassButton
                                if (selectedCertType == CertificateType.TC && reasonForLeaving.trim().isEmpty()) {
                                    formError = p10Label(isHindi, "कृपया विद्यालय छोड़ने का कारण लिखें।", "Please enter reason for leaving.")
                                    return@GlassButton
                                }
                                isIssuing = true
                                formError = null
                                val vm = viewModel
                                if (vm == null) {
                                    isIssuing = false
                                    return@GlassButton
                                }
                                vm.issueSchoolCertificate(
                                    student = stu,
                                    certificateType = selectedCertType,
                                    issueDateIso = issueDateIso,
                                    reasonForLeaving = reasonForLeaving,
                                    lastAttendanceDateIso = lastAttendanceDateIso,
                                    conduct = conduct,
                                    promotionStatus = promotionStatus,
                                    feeDuesStatus = feeDuesStatus,
                                    remarks = remarks,
                                    reissuedFromCert = reissuingFromCert
                                ) { ok, err, savedCert ->
                                    isIssuing = false
                                    if (ok && savedCert != null) {
                                        reissuingFromCert = null
                                        if (onOpenCertificatePdf != null) {
                                            onOpenCertificatePdf(savedCert)
                                        } else {
                                            vm.generateCertificateA4Pdf(savedCert)
                                        }
                                        if (savedCert.certificateType == CertificateType.TC && stu.isActiveStatus) {
                                            markLeftDateIso = savedCert.issueDateIso.ifBlank { LeaveSubDateUtils.todayIso() }
                                            markLeftReason = savedCert.reasonForLeaving.ifBlank { "TC ${savedCert.certificateNumber} issued" }
                                            markLeftPromptTarget = stu to savedCert
                                        }
                                        selectedTab = 1
                                    } else {
                                        formError = err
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
                // ======================== REGISTER TAB ========================
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = spacing.lg, vertical = spacing.md)
                ) {
                    GlassTextField(
                        value = registerSearch,
                        onValueChange = { registerSearch = it },
                        label = p10Label(
                            isHindi,
                            "नंबर, छात्र, प्रवेश क्र., पिता, फ़ोन या जारीकर्ता खोजें",
                            "Search number, student, adm no, father, phone, or issuer"
                        ),
                        leadingIcon = Icons.Default.Search,
                        singleLine = true,
                        modifier = Modifier.testTag("cert_register_search_input")
                    )

                    Spacer(modifier = Modifier.height(spacing.sm))

                    // Session filter: Current session (default) vs All sessions + Date range toggle
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassChip(
                            label = p10Label(isHindi, "सत्र $session", "Session $session"),
                            selected = !registerAllSessions,
                            onClick = { registerAllSessions = false },
                            modifier = Modifier.testTag("cert_filter_current_session")
                        )
                        GlassChip(
                            label = p10Label(isHindi, "सभी सत्र", "All sessions"),
                            selected = registerAllSessions,
                            onClick = { registerAllSessions = true },
                            modifier = Modifier.testTag("cert_filter_all_sessions")
                        )
                        GlassChip(
                            label = if (registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank()) {
                                "${registerFromDateIso.ifBlank { "…" }} → ${registerToDateIso.ifBlank { "…" }}"
                            } else {
                                p10Label(isHindi, "तिथि सीमा", "Date Range")
                            },
                            selected = showDateRangeInputs || registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank(),
                            onClick = { showDateRangeInputs = !showDateRangeInputs },
                            modifier = Modifier.testTag("cert_filter_date_range_toggle")
                        )
                    }

                    if (showDateRangeInputs || registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank()) {
                        Spacer(modifier = Modifier.height(spacing.xs))
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                    GlassTextField(
                                        value = registerFromDateIso,
                                        onValueChange = { registerFromDateIso = it },
                                        label = p10Label(isHindi, "तिथि से (YYYY-MM-DD)", "From Date (YYYY-MM-DD)"),
                                        singleLine = true,
                                        modifier = Modifier.testTag("cert_filter_from_date_input")
                                    )
                                    GlassTextField(
                                        value = registerToDateIso,
                                        onValueChange = { registerToDateIso = it },
                                        label = p10Label(isHindi, "तिथि तक (YYYY-MM-DD)", "To Date (YYYY-MM-DD)"),
                                        singleLine = true,
                                        modifier = Modifier.testTag("cert_filter_to_date_input")
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = registerFromDateIso,
                                            onValueChange = { registerFromDateIso = it },
                                            label = p10Label(isHindi, "तिथि से (YYYY-MM-DD)", "From Date (YYYY-MM-DD)"),
                                            singleLine = true,
                                            modifier = Modifier.testTag("cert_filter_from_date_input")
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        GlassTextField(
                                            value = registerToDateIso,
                                            onValueChange = { registerToDateIso = it },
                                            label = p10Label(isHindi, "तिथि तक (YYYY-MM-DD)", "To Date (YYYY-MM-DD)"),
                                            singleLine = true,
                                            modifier = Modifier.testTag("cert_filter_to_date_input")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.xs))

                    // Type & Status filters
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassChip(
                            label = p10Label(isHindi, "सभी प्रकार", "All Types"),
                            selected = registerTypeFilter == null,
                            onClick = { registerTypeFilter = null },
                            modifier = Modifier.testTag("cert_filter_type_all")
                        )
                        CertificateType.entries.forEach { t ->
                            GlassChip(
                                label = t.shortLabel,
                                selected = registerTypeFilter == t,
                                onClick = { registerTypeFilter = if (registerTypeFilter == t) null else t },
                                modifier = Modifier.testTag("cert_filter_type_${t.wireValue.lowercase()}")
                            )
                        }
                        CertificateRegisterStatusFilter.entries.forEach { st ->
                            GlassChip(
                                label = if (isHindi) st.labelHi else st.labelEn,
                                selected = registerStatusFilter == st,
                                onClick = { registerStatusFilter = st },
                                modifier = Modifier.testTag("cert_filter_status_${st.wireValue.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.xs))

                    // Result count summary line
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cert_register_result_count_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) {
                                "${registerList.size} प्रमाण पत्र मिले"
                            } else {
                                "${registerList.size} certificate(s) found"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.testTag("cert_register_result_count_text")
                        )
                        if (registerSearch.isNotBlank() || registerAllSessions || registerTypeFilter != null ||
                            registerStatusFilter != CertificateRegisterStatusFilter.ALL ||
                            registerFromDateIso.isNotBlank() || registerToDateIso.isNotBlank()
                        ) {
                            GlassChip(
                                label = p10Label(isHindi, "फ़िल्टर साफ़ करें", "Clear Filters"),
                                selected = false,
                                onClick = {
                                    registerSearch = ""
                                    registerAllSessions = false
                                    registerTypeFilter = null
                                    registerStatusFilter = CertificateRegisterStatusFilter.ALL
                                    registerFromDateIso = ""
                                    registerToDateIso = ""
                                    showDateRangeInputs = false
                                },
                                modifier = Modifier.testTag("cert_register_clear_filters")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.sm))

                    if (registerList.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.navigationBars),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyState(
                                title = p10Label(isHindi, "कोई प्रमाण पत्र नहीं", "No certificates found"),
                                message = p10Label(
                                    isHindi,
                                    "चयनित फ़िल्टर या खोज के लिए कोई प्रमाण पत्र नहीं मिला।",
                                    "No certificates match the current search or filters."
                                ),
                                icon = Icons.Default.Description
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .testTag("cert_register_list"),
                            verticalArrangement = Arrangement.spacedBy(spacing.md),
                            contentPadding = PaddingValues(bottom = 80.dp)
                        ) {
                            items(registerList, key = { it.id }) { cert ->
                                val livePhone = remember(cert.id, cert.studentId, entityLookup) {
                                    CertificateEngine.resolveLiveStudentPhonesForCertificate(cert, entityLookup).firstOrNull().orEmpty()
                                }
                                CertificateRegisterCard(
                                    cert = cert,
                                    liveStudentPhone = livePhone,
                                    isHindi = isHindi,
                                    canEdit = canEdit,
                                    deletedUserUids = uiState.deletedUserUids,
                                    onOpenPdf = {
                                        if (onOpenCertificatePdf != null) {
                                            onOpenCertificatePdf(cert)
                                        } else {
                                            viewModel?.generateCertificateA4Pdf(cert)
                                        }
                                    },
                                    onCancelClick = {
                                        cancelTargetCert = cert
                                        cancelReasonText = ""
                                        cancelError = null
                                    },
                                    onReissueClick = {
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
                                        feeDuesStatus = cert.feeDuesStatus
                                        remarks = cert.remarks
                                        reissuingFromCert = cert
                                        selectedTab = 0
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (cancelTargetCert != null) {
        val cert = cancelTargetCert!!
        GlassDialog(
            onDismissRequest = { cancelTargetCert = null },
            icon = Icons.Default.Cancel,
            title = p10Label(isHindi, "प्रमाण पत्र रद्द करें?", "Cancel Certificate?"),
            subtitle = "${cert.certificateNumber} — ${cert.studentName} (${cert.certificateType.shortLabel})",
            confirmLabel = p10Label(isHindi, "रद्द करें", "Cancel Certificate"),
            isDestructiveConfirm = true,
            confirmTestTag = "cert_confirm_cancel_button",
            onConfirm = {
                viewModel?.cancelSchoolCertificate(cert, cancelReasonText) { ok, err ->
                    if (ok) cancelTargetCert = null else cancelError = err
                }
            },
            dismissLabel = p10Label(isHindi, "वापस", "Close"),
            onDismiss = { cancelTargetCert = null }
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "प्रमाण पत्र हटाया नहीं जाएगा। यह रजिस्टर में 'रद्द (Cancelled)' दिखेगा और आप नया प्रमाण पत्र पुनः जारी कर सकेंगे।",
                    "The certificate will remain in the register marked Cancelled, and you can then Re-issue a new one."
                ),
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

    if (markLeftPromptTarget != null) {
        val (stu, cert) = markLeftPromptTarget!!
        GlassDialog(
            onDismissRequest = { markLeftPromptTarget = null },
            icon = Icons.Default.WarningAmber,
            title = p10Label(isHindi, "छात्र को 'विद्यालय छोड़ा (Left)' चिह्नित करें?", "Mark Student as Left School?"),
            confirmLabel = p10Label(isHindi, "हाँ, Left मार्क करें", "Yes, Mark Left"),
            confirmTestTag = "cert_mark_student_left_confirm",
            onConfirm = {
                viewModel?.markStudentLeftAfterTc(stu, markLeftDateIso, markLeftReason) { _, _ ->
                    markLeftPromptTarget = null
                }
            },
            dismissLabel = p10Label(isHindi, "अभी नहीं", "Not Now"),
            dismissTestTag = "cert_mark_student_left_skip",
            onDismiss = { markLeftPromptTarget = null }
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    "${stu.name} के लिए TC (${cert.certificateNumber}) जारी हो गया है। क्या आप Student Register में इन्हें 'Left' मार्क करना चाहते हैं?",
                    "TC (${cert.certificateNumber}) has been issued for ${stu.name}. Would you like to mark them as 'Left' in the Student Register?"
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
            GlassTextField(
                value = markLeftDateIso,
                onValueChange = { markLeftDateIso = it },
                label = p10Label(isHindi, "छोड़ने की तिथि (YYYY-MM-DD)", "Left Date (YYYY-MM-DD)"),
                singleLine = true
            )
            GlassTextField(
                value = markLeftReason,
                onValueChange = { markLeftReason = it },
                label = p10Label(isHindi, "कारण", "Reason"),
                singleLine = false
            )
        }
    }
}

@Composable
private fun CertificateRegisterCard(
    cert: SchoolCertificateRecord,
    liveStudentPhone: String = "",
    isHindi: Boolean,
    canEdit: Boolean,
    deletedUserUids: Set<String> = emptySet(),
    onOpenPdf: () -> Unit,
    onCancelClick: () -> Unit,
    onReissueClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val issuedByLabel = AuthorDisplayHelper.resolveAuthorName(
        authorUid = cert.issuedByUid,
        storedName = cert.issuedByName,
        deletedUserUids = deletedUserUids
    )

    val actions = buildList {
        add(
            AdaptiveActionItem(
                id = "open_pdf",
                label = p10Label(isHindi, "A4 PDF देखें / प्रिंट", "A4 PDF / Print / Share"),
                onClick = onOpenPdf,
                icon = Icons.Default.PictureAsPdf,
                variant = GlassButtonVariant.Secondary,
                testTag = "cert_pdf_button_${cert.certificateNumber}"
            )
        )
        if (canEdit && !cert.isCancelled) {
            add(
                AdaptiveActionItem(
                    id = "cancel_cert",
                    label = p10Label(isHindi, "रद्द करें", "Cancel"),
                    onClick = onCancelClick,
                    icon = Icons.Default.Cancel,
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    testTag = "cert_cancel_button_${cert.certificateNumber}"
                )
            )
        }
        if (canEdit && cert.isCancelled) {
            add(
                AdaptiveActionItem(
                    id = "reissue_cert",
                    label = p10Label(isHindi, "पुनः जारी करें", "Re-issue"),
                    onClick = onReissueClick,
                    icon = Icons.Default.Refresh,
                    variant = GlassButtonVariant.Primary,
                    testTag = "cert_reissue_button_${cert.certificateNumber}"
                )
            )
        }
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .calmEnterOnce()
            .clickable { onOpenPdf() }
            .testTag("cert_register_card_${cert.certificateNumber}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(radii.xs)
            ) {
                Text(
                    text = cert.certificateType.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                )
            }
            Text(
                text = cert.certificateNumber,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textDecoration = if (cert.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                color = if (cert.isCancelled) colors.negativeAmountContainer else colors.positiveAmountContainer,
                shape = RoundedCornerShape(radii.pill)
            ) {
                Text(
                    text = if (cert.isCancelled) {
                        p10Label(isHindi, "रद्द", "CANCELLED")
                    } else {
                        p10Label(isHindi, "जारी", "ISSUED")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (cert.isCancelled) colors.negativeAmount else colors.positiveAmount,
                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                )
            }
        }

        AdaptiveTitleText(
            text = "${cert.studentName} • Adm ${cert.studentAdmNo} • Class ${cert.className}-${cert.section}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )

        val fatherAndPhoneLine = buildList {
            if (cert.fatherName.isNotBlank()) {
                add("${p10Label(isHindi, "पिता", "Father")}: ${cert.fatherName}")
            }
            if (liveStudentPhone.isNotBlank()) {
                add("${p10Label(isHindi, "फ़ोन", "Phone")}: $liveStudentPhone")
            }
            if (cert.session.isNotBlank()) {
                add("${p10Label(isHindi, "सत्र", "Session")}: ${cert.session}")
            }
        }.joinToString(" • ")

        if (fatherAndPhoneLine.isNotBlank()) {
            Text(
                text = fatherAndPhoneLine,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        Text(
            text = "${p10Label(isHindi, "तिथि", "Date")}: ${LeaveSubDateUtils.formatDisplayDate(cert.issueDateIso)} • ${p10Label(isHindi, "जारीकर्ता", "Issued by")}: $issuedByLabel",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (cert.reissuedFromCertNumber.isNotBlank()) {
            Text(
                text = "${p10Label(isHindi, "पुनः जारी मूल नंबर", "Re-issued from")}: ${cert.reissuedFromCertNumber}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryAccent
            )
        }

        if (cert.isCancelled) {
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                tintOverride = colors.negativeAmountContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${p10Label(isHindi, "रद्द कारण", "Cancel Reason")}: ${cert.cancelReason} (${cert.cancelledByName})",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.negativeAmount,
                    modifier = Modifier.padding(spacing.sm)
                )
            }
        }

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))

        AdaptiveActionRow(
            actions = actions,
            collapseToOverflowWhenTight = actions.size > 1,
            maxInlineWhenTight = 1
        )
    }
}
