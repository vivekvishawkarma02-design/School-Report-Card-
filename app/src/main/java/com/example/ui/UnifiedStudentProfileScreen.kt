package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.EntityLookup
import com.example.domain.LeaveSubDateUtils
import com.example.domain.RemarksGateAccessEvaluator
import com.example.domain.ReportCalculations
import com.example.domain.SchoolCalendarConfig
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentLifecycle
import com.example.domain.TransportEngine
import com.example.domain.TransportResolvedDisplay
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppTemplateRenderer
import com.example.domain.WhatsAppTemplateValues
import com.example.ui.design.Avatar
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.OfflineBanner
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.LoadingState
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.launch
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

enum class StudentProfileTab(
    val id: String,
    val titleEn: String,
    val titleHi: String
) {
    OVERVIEW("OVERVIEW", "Overview", "विवरण"),
    COMPLETE_INFO("COMPLETE_INFO", "Complete Info", "संपूर्ण जानकारी"),
    FEES("FEES", "Fees", "शुल्क"),
    ATTENDANCE("ATTENDANCE", "Attendance", "उपस्थिति"),
    MARKS("MARKS", "Marks", "अंक"),
    TRANSPORT("TRANSPORT", "Transport", "परिवहन"),
    DOCUMENTS("DOCUMENTS", "Documents", "दस्तावेज़"),
    CONSENT("CONSENT", "Consent", "सहमति"),
    RECORDS("RECORDS", "Records", "रिकॉर्ड")
}

fun SchoolUiState.canViewStudentProfile(student: StudentEntity? = null): Boolean {
    if (canViewStudentRegister || canView(AppModule.STUDENTS)) return true
    if (canViewFees || canViewTransport || canViewCertificates || canViewBirthdays || canViewEnquiry || canViewSessionPromotion) return true
    if (canOpenStudentRemarksModule || canViewGateModule || canViewExams) return true
    if (student != null) {
        if (canViewSectionAttendance(activeSchoolDocId, student.className, student.section)) return true
        if (canViewMarksForStudent(student)) return true
    } else {
        if (canAccessStudentAttendance || canView(AppModule.MARKS) || canView(AppModule.REPORTS)) return true
    }
    return false
}

private fun SchoolUiState.teacherScopeMatchesStudent(student: StudentEntity): Boolean {
    val scope = effectiveOwnTeacherScope ?: return true
    val schDocId = schoolDocIdByLongId[student.schoolId].orEmpty().ifBlank { activeSchoolDocId }
    val normSec = student.section.trim().uppercase().ifBlank { "A" }
    if (scope.isClassTeacherOf(schDocId, student.className, normSec)) return true
    val prefix = "${schDocId.trim()}|${student.className.trim()}|$normSec|"
    return scope.assignedClassSectionSubjects.any { it.startsWith(prefix, ignoreCase = true) }
}

fun SchoolUiState.canViewMarksForStudent(student: StudentEntity): Boolean {
    if (!canView(AppModule.MARKS) && !canView(AppModule.REPORTS) && !canView(AppModule.CO_SCHOLASTIC)) return false
    return teacherScopeMatchesStudent(student)
}

fun SchoolUiState.canEditMarksForStudent(student: StudentEntity): Boolean {
    if (!canEdit(AppModule.MARKS)) return false
    return teacherScopeMatchesStudent(student)
}

fun SchoolUiState.canViewAttendanceForStudent(student: StudentEntity): Boolean {
    return canViewSectionAttendance(activeSchoolDocId, student.className, student.section)
}

fun SchoolUiState.canViewRemarksForStudent(student: StudentEntity): Boolean {
    if (activeOrg == null) return true
    return RemarksGateAccessEvaluator.canViewStudentRemarksForClass(
        member = accessProfile,
        teacherScope = effectiveOwnTeacherScope,
        schoolId = activeSchoolDocId,
        className = student.className,
        section = student.section
    )
}

fun SchoolUiState.visibleStudentProfileTabs(student: StudentEntity): List<StudentProfileTab> {
    val tabs = mutableListOf<StudentProfileTab>()
    if (canViewStudentProfile(student)) {
        tabs += StudentProfileTab.OVERVIEW
        if (canViewStudentRegister || canView(AppModule.STUDENTS)) {
            tabs += StudentProfileTab.COMPLETE_INFO
        }
    }
    if (canViewFees) {
        tabs += StudentProfileTab.FEES
    }
    if (canViewAttendanceForStudent(student)) {
        tabs += StudentProfileTab.ATTENDANCE
    }
    if (canViewMarksForStudent(student)) {
        tabs += StudentProfileTab.MARKS
    }
    if (canViewTransport) {
        tabs += StudentProfileTab.TRANSPORT
    }
    if (canViewStudentRegister || canView(AppModule.STUDENTS)) {
        tabs += StudentProfileTab.DOCUMENTS
        tabs += StudentProfileTab.CONSENT
    }
    val canViewAnyRecords = canViewCertificates ||
        canViewRemarksForStudent(student) ||
        canViewGateModule ||
        canViewExams ||
        canViewBirthdays ||
        canViewEnquiry ||
        canViewSessionPromotion ||
        canViewStudentRegister
    if (canViewAnyRecords) {
        tabs += StudentProfileTab.RECORDS
    }
    return tabs
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedStudentProfileScreen(
    studentId: Long?,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onBack: () -> Unit,
    onOpenFeeManagementForStudent: (StudentEntity) -> Unit = {},
    onOpenAttendanceForStudent: (StudentEntity) -> Unit = {},
    onOpenMarksForStudent: (StudentEntity) -> Unit = {},
    onOpenReportCardForStudent: (StudentEntity) -> Unit = {},
    onOpenCertificatesForStudent: (StudentEntity) -> Unit = {},
    onOpenRemarksForStudent: (StudentEntity) -> Unit = {},
    onOpenGatePassForStudent: (StudentEntity) -> Unit = {},
    onOpenExamsForStudent: (StudentEntity) -> Unit = {},
    onOpenBirthdaysForStudent: (StudentEntity) -> Unit = {},
    onOpenEnquiryForStudent: (StudentEntity) -> Unit = {},
    onOpenSessionPromotionForStudent: (StudentEntity) -> Unit = {},
    onOpenFeeRegisterForStudent: (StudentEntity) -> Unit = {},
    onOpenMarksheetRegisterForStudent: (StudentEntity) -> Unit = {},
    onOpenReceiptPdf: ((com.example.domain.FeeReceiptRecord) -> Unit)? = null,
    onOpenCertificatePdf: ((com.example.domain.SchoolCertificateRecord) -> Unit)? = null,
    onEditStudentClick: ((StudentEntity, Boolean) -> Unit)? = null,
    initialTab: StudentProfileTab? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isHindi = uiState.phase10HindiLabels

    LaunchedEffect(uiState.filter.session) {
        viewModel?.ensureFullSessionStudentAttendanceLoaded(uiState.filter.session)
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
    val waController = rememberWhatsAppShareController(uiState, viewModel)

    // Live single-source-of-truth lookup by studentId
    val student = remember(studentId, uiState.allStudents, uiState.selectedStudent) {
        if (studentId != null && studentId != 0L) {
            uiState.allStudents.firstOrNull { it.id == studentId }
                ?: uiState.selectedStudent?.takeIf { it.id == studentId }
        } else {
            uiState.selectedStudent ?: uiState.allStudents.firstOrNull()
        }
    }

    var showEditStudentDialog by rememberSaveable { mutableStateOf(false) }
    var focusTransportInEditDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirmForStudent by remember { mutableStateOf<StudentEntity?>(null) }
    val appFeedback = LocalAppFeedbackHost.current

    fun triggerEditStudent(target: StudentEntity, focusTransport: Boolean) {
        if (onEditStudentClick != null) {
            onEditStudentClick(target, focusTransport)
        } else {
            focusTransportInEditDialog = focusTransport
            showEditStudentDialog = true
        }
    }

    val schoolStudents = remember(uiState.allStudents, student?.schoolId, student?.session, uiState.activeSchool.id, uiState.filter.session) {
        val targetSchoolId = student?.schoolId ?: uiState.activeSchool.id
        val targetSession = student?.session ?: uiState.filter.session
        uiState.allStudents.filter {
            it.schoolId == targetSchoolId && it.session.equals(targetSession, ignoreCase = true)
        }
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("unified_student_profile_root")
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                GlassTopBar(
                    title = student?.name?.ifBlank {
                        suiteUiStr(isHindi, "छात्र प्रोफाइल", "Student Profile")
                    } ?: suiteUiStr(isHindi, "छात्र प्रोफाइल", "Student Profile"),
                    subtitle = student?.let {
                        "Class ${it.className}-${it.section.ifBlank { "A" }} • Roll ${it.rollNo} • Adm ${it.admNo.ifBlank { "—" }}"
                    },
                    navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                    navigationContentDescription = suiteUiStr(isHindi, "वापस जाएँ", "Back"),
                    onNavigationClick = onBack,
                    actions = {
                        if (student != null && uiState.canEditStudentRegister) {
                            IconButton(
                                onClick = { triggerEditStudent(student, false) },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("profile_topbar_edit_student_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = suiteUiStr(isHindi, "छात्र संपादित करें", "Edit Student")
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                val canShowDelete = student != null &&
                    uiState.canEditStudentRegister &&
                    uiState.isAdmin &&
                    !StudentLifecycle.isArchived(student) &&
                    viewModel != null
                if (student != null && uiState.canViewStudentProfile(student) && uiState.canEditStudentRegister) {
                    FloatingActionBar(
                        primaryLabel = p10Label(isHindi, "छात्र संपादित करें", "Edit Student"),
                        onPrimaryClick = { triggerEditStudent(student, false) },
                        primaryIcon = Icons.Default.Edit,
                        primaryTestTag = "profile_fab_edit_student_btn",
                        secondaryLabel = if (canShowDelete) {
                            p10Label(isHindi, "आर्काइव / हटाएँ", "Delete / Archive")
                        } else null,
                        onSecondaryClick = if (canShowDelete) {
                            { showDeleteConfirmForStudent = student }
                        } else null,
                        secondaryIcon = if (canShowDelete) Icons.Default.DeleteOutline else null,
                        secondaryTestTag = if (canShowDelete) "profile_fab_delete_student_btn" else null,
                        isHindi = isHindi
                    )
                }
            }
        ) { innerPadding ->
            val hasFloatingActionBar = student != null && uiState.canViewStudentProfile(student) && uiState.canEditStudentRegister
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(
                        if (hasFloatingActionBar) Modifier
                        else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    )
            ) {
                if (student == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyState(
                            title = suiteUiStr(isHindi, "छात्र नहीं मिला", "Student not found"),
                            message = suiteUiStr(isHindi, "यह छात्र रिकॉर्ड उपलब्ध नहीं है या हटाया जा चुका है।", "This student record could not be found in the current school/session."),
                            icon = Icons.Default.Person,
                            actionLabel = suiteUiStr(isHindi, "वापस जाएँ", "Go Back"),
                            onAction = onBack,
                            modifier = Modifier.testTag("student_profile_not_found_empty")
                        )
                    }
                    return@Box
                }

                if (!uiState.canViewStudentProfile(student)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyState(
                            title = suiteUiStr(isHindi, "अनुमति नहीं है", "No access to this student profile"),
                            message = suiteUiStr(isHindi, "आपके पास इस छात्र की कक्षा या मॉड्यूल देखने की अनुमति नहीं है।", "Your role does not have permission to view this student's profile."),
                            icon = Icons.Default.WarningAmber,
                            actionLabel = suiteUiStr(isHindi, "वापस जाएँ", "Go Back"),
                            onAction = onBack,
                            modifier = Modifier.testTag("student_profile_no_access_empty")
                        )
                    }
                    return@Box
                }

            val visibleTabs = remember(student, uiState) {
                uiState.visibleStudentProfileTabs(student)
            }
            val initialPageIndex = remember(visibleTabs, initialTab) {
                if (initialTab != null) {
                    visibleTabs.indexOf(initialTab).coerceAtLeast(0)
                } else 0
            }
            val pagerState = rememberPagerState(
                initialPage = initialPageIndex,
                pageCount = { visibleTabs.size.coerceAtLeast(1) }
            )
            LaunchedEffect(initialTab, visibleTabs) {
                if (initialTab != null) {
                    val idx = visibleTabs.indexOf(initialTab)
                    if (idx >= 0 && pagerState.currentPage != idx) {
                        pagerState.scrollToPage(idx)
                    }
                }
            }

            val stuDocKey = remember(student.id, uiState.studentDocIdByLongId) {
                uiState.studentDocIdFor(student.id).ifBlank { student.id.toString() }
            }
            val schoolDocId = uiState.activeSchoolDocId
            LaunchedEffect(stuDocKey, schoolDocId) {
                if (uiState.canViewStudentRegister || uiState.canView(AppModule.STUDENTS)) {
                    viewModel?.loadStudentDocumentsForStudent(stuDocKey, schoolDocId)
                    viewModel?.loadStudentConsentRecord(stuDocKey, schoolDocId)
                }
            }
            val entityLookup = rememberEntityLookup(
                uiState = uiState,
                schoolDocId = schoolDocId,
                session = student.session.ifBlank { uiState.filter.session }
            )

            // Header chip computations (reusing existing engines only)
            val feeAccountSummary: StudentFeeAccountSummary? = remember(
                student,
                uiState.canViewFees,
                uiState.feeStructures,
                uiState.studentFeeOverrides,
                uiState.feeReceipts,
                uiState.transportRoutes
            ) {
                if (uiState.canViewFees) {
                    uiState.computeStudentFeeAccount(student)
                } else null
            }

            val todayIso = remember { LeaveSubDateUtils.todayIso() }
            val monthStartIso = remember(todayIso) { "${todayIso.take(7)}-01" }

            val currentMonthAttendanceSummary = remember(
                student,
                stuDocKey,
                schoolDocId,
                uiState.studentAttendanceSheets,
                uiState.schoolCalendars,
                todayIso
            ) {
                if (uiState.canViewAttendanceForStudent(student)) {
                    val cal = uiState.schoolCalendars.firstOrNull {
                        it.schoolId == schoolDocId && it.session.equals(student.session, ignoreCase = true)
                    } ?: SchoolCalendarConfig(schoolId = schoolDocId, session = student.session)
                    StudentAttendanceEngine.buildSectionRangeSummary(
                        students = listOf(stuDocKey to student),
                        schoolId = schoolDocId,
                        session = student.session,
                        calendar = cal,
                        sheets = uiState.studentAttendanceSheets,
                        startDate = monthStartIso,
                        endDate = todayIso
                    ).firstOrNull()
                } else null
            }

            val currentMonthMarkedDays = currentMonthAttendanceSummary?.let { row ->
                row.presentCount + row.lateCount + row.halfDayCount + row.leaveCount + row.absentCount
            } ?: 0

            val transportDisplay: TransportResolvedDisplay? = remember(
                student,
                uiState.canViewTransport,
                uiState.transportRoutes
            ) {
                if (uiState.canViewTransport) {
                    val schoolRoutes = uiState.transportRoutes.filter { it.schoolId == schoolDocId }
                    TransportEngine.resolveDisplay(student, schoolRoutes)
                } else null
            }

            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                OfflineBanner(
                    isOffline = !uiState.isOnline,
                    isHindi = isHindi,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                // ==================== 1. HEADER (ALWAYS VISIBLE) ====================
                StudentProfileAlwaysVisibleHeader(
                    student = student,
                    studentDocId = stuDocKey,
                    schoolDocId = schoolDocId,
                    certificates = uiState.schoolCertificates,
                    entityLookup = entityLookup,
                    isHindi = isHindi,
                    isInitialized = uiState.isInitialized,
                    isOnline = uiState.isOnline,
                    canViewFees = uiState.canViewFees,
                    canViewAttendance = uiState.canViewAttendanceForStudent(student),
                    canViewTransport = uiState.canViewTransport,
                    photoConsentWithdrawn = uiState.isStudentPhotoConsentWithdrawn(stuDocKey, schoolDocId),
                    whatsAppConsentWithdrawn = uiState.isStudentWhatsAppConsentWithdrawn(stuDocKey, schoolDocId),
                    feeAccountSummary = feeAccountSummary,
                    monthAttendancePercent = currentMonthAttendanceSummary?.attendancePercent,
                    monthMarkedDays = currentMonthMarkedDays,
                    transportDisplay = transportDisplay,
                    onCallMobile = { phone ->
                        val digits = phone.filter { it.isDigit() }
                        if (digits.isNotEmpty()) {
                            runCatching {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        }
                    },
                    onWhatsAppMobile = { phone ->
                        val guardian = student.fatherName.ifBlank { student.motherName }
                        val templates = uiState.feeStructureForSchool(uiState.activeSchoolDocId, uiState.filter.session).messageTemplates
                        val defaultMsg = WhatsAppTemplateRenderer.renderForType(
                            templates = templates,
                            type = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                            values = WhatsAppTemplateValues(
                                student = student.name,
                                guardian = guardian,
                                classSection = "${student.className}-${student.section}",
                                section = student.section,
                                date = LeaveSubDateUtils.todayIso(),
                                school = uiState.activeSchool.name
                            ),
                            isHindi = isHindi
                        )
                        waController.share(
                            WhatsAppShareRequest(
                                schoolDocId = uiState.activeSchoolDocId,
                                studentDocId = uiState.studentDocIdFor(student.id),
                                studentName = student.name,
                                className = student.className,
                                section = student.section,
                                guardianName = guardian,
                                rawMobile = phone,
                                messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                contextDetail = LeaveSubDateUtils.todayIso(),
                                initialMessage = defaultMsg,
                                promptSentConfirmation = true
                            )
                        )
                    },
                    onSelectTab = { targetTab ->
                        val idx = visibleTabs.indexOf(targetTab)
                        if (idx >= 0) {
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        }
                    }
                )

                // ==================== 2. 6 SWIPEABLE TABS ====================
                if (visibleTabs.isNotEmpty()) {
                    GlassScrollableTabStrip(
                        selectedTabIndex = pagerState.currentPage.coerceIn(0, visibleTabs.lastIndex),
                        tabs = visibleTabs.map { tab ->
                            (suiteUiStr(isHindi, tab.titleHi, tab.titleEn)) to "profile_tab_${tab.id}"
                        },
                        onSelectTab = { index ->
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_profile_tab_row")
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("student_profile_pager")
                    ) { pageIndex ->
                        // Compute each tab's data lazily only when that page is active (or adjacent)
                        val activeTab = visibleTabs.getOrNull(pageIndex) ?: StudentProfileTab.OVERVIEW
                        when (activeTab) {
                            StudentProfileTab.OVERVIEW -> StudentProfileOverviewTab(
                                student = student,
                                stuDocKey = stuDocKey,
                                schoolDocId = schoolDocId,
                                schoolStudents = schoolStudents,
                                entityLookup = entityLookup,
                                uiState = uiState,
                                viewModel = viewModel,
                                isHindi = isHindi,
                                onEditStudent = { triggerEditStudent(student, false) }
                            )

                            StudentProfileTab.COMPLETE_INFO -> StudentProfileCompleteInfoTab(
                                student = student,
                                stuDocKey = stuDocKey,
                                schoolDocId = schoolDocId,
                                uiState = uiState,
                                viewModel = viewModel,
                                isHindi = isHindi,
                                onEditStudent = { triggerEditStudent(student, false) }
                            )

                            StudentProfileTab.FEES -> StudentProfileFeesViewOnlyTab(
                                student = student,
                                stuDocKey = stuDocKey,
                                schoolDocId = schoolDocId,
                                feeAccountSummary = feeAccountSummary,
                                uiState = uiState,
                                isHindi = isHindi,
                                onOpenFeeManagement = { onOpenFeeManagementForStudent(student) },
                                onOpenFeeRegister = { onOpenFeeRegisterForStudent(student) },
                                onOpenReceiptPdf = { receipt ->
                                    if (onOpenReceiptPdf != null) {
                                        onOpenReceiptPdf(receipt)
                                    } else {
                                        viewModel?.generateFeeReceiptPdfPreview(receipt)
                                    }
                                }
                            )

                            StudentProfileTab.ATTENDANCE -> StudentProfileAttendanceTab(
                                student = student,
                                stuDocKey = stuDocKey,
                                schoolDocId = schoolDocId,
                                currentMonthSummary = currentMonthAttendanceSummary,
                                currentMonthMarkedDays = currentMonthMarkedDays,
                                uiState = uiState,
                                isHindi = isHindi,
                                onOpenAttendanceSheet = { onOpenAttendanceForStudent(student) }
                            )

                            StudentProfileTab.MARKS -> StudentProfileMarksTab(
                                student = student,
                                uiState = uiState,
                                viewModel = viewModel,
                                isHindi = isHindi,
                                onOpenMarksEntry = { onOpenMarksForStudent(student) },
                                onOpenReportCard = { onOpenReportCardForStudent(student) },
                                onOpenMarksheetRegister = { onOpenMarksheetRegisterForStudent(student) }
                            )

                            StudentProfileTab.TRANSPORT -> StudentProfileTransportTab(
                                student = student,
                                transportDisplay = transportDisplay,
                                feeAccountSummary = feeAccountSummary,
                                entityLookup = entityLookup,
                                uiState = uiState,
                                isHindi = isHindi,
                                onEditTransport = { triggerEditStudent(student, true) }
                            )

                            StudentProfileTab.DOCUMENTS -> {
                                val docTypes = remember(uiState.documentTypesBySchool, schoolDocId) {
                                    uiState.documentTypesForSchool(schoolDocId)
                                }
                                val docSummary = remember(
                                    student,
                                    stuDocKey,
                                    schoolDocId,
                                    uiState.documentTypesBySchool,
                                    uiState.studentDocumentsByDocId,
                                    todayIso
                                ) {
                                    uiState.studentDocumentSummaryFor(
                                        student = student,
                                        studentDocId = stuDocKey,
                                        schoolDocId = schoolDocId,
                                        todayIso = todayIso
                                    )
                                }
                                StudentDocumentsProfileTab(
                                    student = student,
                                    stuDocKey = stuDocKey,
                                    schoolDocId = schoolDocId,
                                    schoolName = uiState.activeSchool.name,
                                    availableClasses = uiState.activeSchoolClassNames,
                                    docTypes = docTypes,
                                    summary = docSummary,
                                    canEdit = uiState.canEditStudentRegister,
                                    isHindi = isHindi,
                                    onUpdateEntry = { docTypeId, entry ->
                                        viewModel?.updateStudentDocumentEntry(stuDocKey, docTypeId, entry)
                                    },
                                    onSaveDocType = { cfg, onDone ->
                                        viewModel?.saveDocumentType(cfg) { ok, _ -> onDone(ok) }
                                    },
                                    onApplyQuickStart = { keys, onDone ->
                                        viewModel?.applyDocumentQuickStartTypes(keys) { ok, _ -> onDone(ok) }
                                    },
                                    onSendWhatsAppReminder = if (student.mobile.isNotBlank()) {
                                        { msg ->
                                            val guardian = student.fatherName.ifBlank { student.motherName }
                                            waController.share(
                                                WhatsAppShareRequest(
                                                    schoolDocId = schoolDocId,
                                                    studentDocId = stuDocKey,
                                                    studentName = student.name,
                                                    className = student.className,
                                                    section = student.section,
                                                    guardianName = guardian,
                                                    rawMobile = student.mobile,
                                                    messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                                    contextDetail = "pending_documents",
                                                    initialMessage = msg,
                                                    promptSentConfirmation = true
                                                )
                                            )
                                        }
                                    } else null
                                )
                            }

                            StudentProfileTab.CONSENT -> StudentProfileConsentTab(
                                student = student,
                                studentDocId = stuDocKey,
                                schoolDocId = schoolDocId,
                                uiState = uiState,
                                viewModel = viewModel
                            )

                            StudentProfileTab.RECORDS -> StudentProfileRecordsTab(
                                student = student,
                                stuDocKey = stuDocKey,
                                schoolDocId = schoolDocId,
                                todayIso = todayIso,
                                entityLookup = entityLookup,
                                uiState = uiState,
                                isHindi = isHindi,
                                onOpenCertificates = { onOpenCertificatesForStudent(student) },
                                onOpenCertificatePdf = { cert ->
                                    if (onOpenCertificatePdf != null) {
                                        onOpenCertificatePdf(cert)
                                    } else {
                                        viewModel?.generateCertificateA4Pdf(cert)
                                    }
                                },
                                onOpenRemarks = { onOpenRemarksForStudent(student) },
                                onOpenGatePass = { onOpenGatePassForStudent(student) },
                                onOpenExams = { onOpenExamsForStudent(student) },
                                onOpenBirthdays = { onOpenBirthdaysForStudent(student) },
                                onOpenEnquiry = { onOpenEnquiryForStudent(student) },
                                onOpenSessionPromotion = { onOpenSessionPromotionForStudent(student) }
                            )
                        }
                    }
                }
            }
        }
        }
    }

    // ==================== ONE EDIT PATH: StudentRegisterAddEditDialog ====================
    if (showEditStudentDialog && student != null && viewModel != null) {
        StudentRegisterAddEditDialog(
            viewModel = viewModel,
            existingStudent = student,
            allSchoolStudents = schoolStudents,
            focusTransportSection = focusTransportInEditDialog,
            onDismiss = {
                showEditStudentDialog = false
                focusTransportInEditDialog = false
            }
        )
    }

    showDeleteConfirmForStudent?.let { target ->
        if (viewModel != null) {
            val summary = remember(
                target.id,
                uiState.allMarks,
                uiState.feeReceipts,
                uiState.studentAttendanceSheets,
                uiState.schoolCertificates,
                uiState.promotionRecords
            ) {
                viewModel.previewStudentDeletion(target)
            }
            val linkedBreakdown = remember(summary) {
                summary.nonZeroModules.joinToString(", ") { "${it.moduleLabel}: ${it.count}" }
            }
            if (summary.canHardDelete) {
                ConfirmDialog(
                    title = p10Label(isHindi, "छात्र को स्थायी रूप से हटाएँ?", "Delete Student Permanently?"),
                    message = p10Label(
                        isHindi,
                        "छात्र ${target.name} (प्रवेश संख्या: ${target.admNo.ifBlank { "—" }}, कक्षा ${target.className}-${target.section}) का पूरा प्रोफ़ाइल और रजिस्टर प्रविष्टि स्थायी रूप से हटा दी जाएगी।",
                        "Student ${target.name} (Adm No: ${target.admNo.ifBlank { "—" }}, Class ${target.className}-${target.section}) will be permanently removed from the register."
                    ),
                    consequenceNote = p10Label(
                        isHindi,
                        "इस छात्र के 0 लिंक किए गए शुल्क, उपस्थिति या अंक रिकॉर्ड हैं। यह क्रिया वापस नहीं ली जा सकती।",
                        "0 linked fee, attendance, marks, or certificate records found. This action cannot be undone."
                    ),
                    confirmLabel = p10Label(isHindi, "स्थायी रूप से हटाएँ", "Delete Permanently"),
                    dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
                    destructive = true,
                    isHindi = isHindi,
                    confirmTestTag = "profile_delete_confirm_btn",
                    dismissTestTag = "profile_delete_cancel_btn",
                    onConfirm = {
                        viewModel.confirmHardDeleteStudent(target)
                        showDeleteConfirmForStudent = null
                        appFeedback?.showSuccess(p10Label(isHindi, "छात्र हटाया गया।", "Student deleted."))
                        onBack()
                    },
                    onDismiss = { showDeleteConfirmForStudent = null },
                    modifier = Modifier.testTag("profile_delete_confirm_dialog")
                )
            } else {
                ConfirmDialog(
                    title = p10Label(isHindi, "छात्र को आर्काइव करें?", "Archive Student Instead of Deleting?"),
                    message = p10Label(
                        isHindi,
                        "${target.name} (प्रवेश संख्या: ${target.admNo.ifBlank { "—" }}) से जुड़े रिकॉर्ड हैं: $linkedBreakdown। ऑडिट इतिहास सुरक्षित रखने के लिए छात्र को आर्काइव किया जाएगा।",
                        "${target.name} (Adm No: ${target.admNo.ifBlank { "—" }}) has linked records: $linkedBreakdown. To preserve financial and academic history, the student will be archived instead of hard-deleted."
                    ),
                    consequenceNote = p10Label(
                        isHindi,
                        "छात्र सक्रिय कक्षा सूची से हट जाएगा, लेकिन शुल्क रसीदें, अंक, उपस्थिति और प्रमाणपत्र सुरक्षित रहेंगे।",
                        "Removes the student from active class lists while keeping all receipts, marks, attendance, and certificates intact."
                    ),
                    confirmLabel = p10Label(isHindi, "छात्र आर्काइव करें", "Archive Student"),
                    dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
                    destructive = true,
                    isHindi = isHindi,
                    confirmTestTag = "profile_archive_confirm_btn",
                    dismissTestTag = "profile_delete_cancel_btn",
                    onConfirm = {
                        viewModel.archiveStudent(target)
                        showDeleteConfirmForStudent = null
                        appFeedback?.showSuccess(p10Label(isHindi, "छात्र आर्काइव किया गया।", "Student archived."))
                    },
                    onDismiss = { showDeleteConfirmForStudent = null },
                    modifier = Modifier.testTag("profile_delete_confirm_dialog")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentProfileAlwaysVisibleHeader(
    student: StudentEntity,
    studentDocId: String,
    schoolDocId: String,
    certificates: List<com.example.domain.SchoolCertificateRecord>,
    entityLookup: EntityLookup,
    isHindi: Boolean,
    isInitialized: Boolean,
    isOnline: Boolean,
    canViewFees: Boolean,
    canViewAttendance: Boolean,
    canViewTransport: Boolean,
    photoConsentWithdrawn: Boolean = false,
    whatsAppConsentWithdrawn: Boolean = false,
    feeAccountSummary: StudentFeeAccountSummary?,
    monthAttendancePercent: Double?,
    monthMarkedDays: Int,
    transportDisplay: TransportResolvedDisplay?,
    onCallMobile: (String) -> Unit,
    onWhatsAppMobile: (String) -> Unit,
    onSelectTab: (StudentProfileTab) -> Unit
) {
    val appColors = AppTheme.colors
    val primaryGuardianName = remember(student.fatherName, student.motherName) {
        student.fatherName.ifBlank { student.motherName }.trim()
    }
    val primaryMobile = remember(student.mobile, student.secondMobile) {
        student.mobile.ifBlank { student.secondMobile }.trim()
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("student_profile_header_card"),
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Avatar(
                name = student.name,
                photoBase64 = if (photoConsentWithdrawn) "" else student.photoBase64,
                size = 56.dp,
                contentDescription = student.name
            )

            Column(modifier = Modifier.weight(1f)) {
                com.example.ui.designsystem.StudentNameWithStatus(
                    student = student,
                    studentDocId = studentDocId,
                    certificates = certificates,
                    schoolDocId = schoolDocId,
                    isHindi = isHindi,
                    showBonafideChip = true,
                    showActiveBadge = true,
                    sessionForBonafide = student.session,
                    nameStyle = MaterialTheme.typography.titleMedium,
                    nameFontWeight = FontWeight.Bold,
                    nameColor = appColors.textPrimary,
                    nameTestTag = "profile_header_student_name",
                    chipTestTag = "profile_header_status_badge",
                    modifier = Modifier.fillMaxWidth()
                )

                val resolvedClass = entityLookup.resolveClassForStudent(student)
                Text(
                    text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "कक्षा {0} • रोल {1} • प्रवेश {2}", "Class {0} • Roll {1} • Adm {2}", resolvedClass.classSectionCompact, student.rollNo, student.admNo.ifBlank { "—" }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("profile_header_class_roll_adm")
                )

                if (!isOnline) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .testTag("profile_offline_indicator")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = suiteUiStr(isHindi, "ऑफ़लाइन डेटा", "Offline data"),
                            modifier = Modifier.size(13.dp),
                            tint = appColors.warningMoneyDue
                        )
                        Text(
                            text = suiteUiStr(isHindi, "ऑफ़लाइन कैश्ड डेटा", "Offline data"),
                            style = MaterialTheme.typography.labelSmall,
                            color = appColors.warningMoneyDue
                        )
                    }
                }
            }
        }

        // Guardian & One-tap Call / WhatsApp row
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (primaryGuardianName.isNotBlank()) {
                        suiteUiFmt(isHindi, "अभिभावक: {0}", "Guardian: {0}", primaryGuardianName)
                    } else {
                        suiteUiStr(isHindi, "अभिभावक: दर्ज नहीं", "Guardian: Not recorded")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("profile_header_guardian_name")
                )
                if (primaryMobile.isNotBlank()) {
                    Text(
                        text = primaryMobile,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (primaryMobile.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { onCallMobile(primaryMobile) },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("profile_header_call_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = suiteUiStr(isHindi, "अभिभावक को कॉल करें", "Call Guardian"),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (whatsAppConsentWithdrawn) {
                        com.example.ui.designsystem.StatusChip(
                            text = suiteUiStr(isHindi, "व्हाट्सऐप बंद", "WhatsApp off"),
                            tone = com.example.ui.designsystem.StatusMessageTone.WARNING,
                            modifier = Modifier.testTag("profile_header_whatsapp_withdrawn_chip")
                        )
                    } else {
                        IconButton(
                            onClick = { onWhatsAppMobile(primaryMobile) },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("profile_header_whatsapp_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = suiteUiStr(isHindi, "व्हाट्सएप संदेश भेजें", "WhatsApp Guardian"),
                                tint = appColors.positiveAmount
                            )
                        }
                    }
                }
            }
        }

        // Three status chips: Dues, Attendance % (this month), Transport
        Spacer(modifier = Modifier.height(8.dp))
        if (!isInitialized) {
            LoadingState(
                itemCount = 1,
                showHeaderSkeleton = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_chips_loading_skeleton")
            )
        } else {
            val duesLabel = when {
                !canViewFees -> suiteUiStr(isHindi, "बकाया: —", "Dues: —")
                feeAccountSummary != null -> {
                    val formattedDue = formatIndianRupees(feeAccountSummary.totalRemainingDue)
                    suiteUiFmt(isHindi, "बकाया: {0}", "Dues: {0}", formattedDue)
                }
                else -> suiteUiStr(isHindi, "बकाया: ₹0", "Dues: ₹0")
            }
            val hasPositiveDues = canViewFees && (feeAccountSummary?.totalRemainingDue ?: 0) > 0

            val attendanceLabel = when {
                !canViewAttendance -> suiteUiStr(isHindi, "उपस्थिति: —", "Att: —")
                monthMarkedDays > 0 && monthAttendancePercent != null -> {
                    val pctText = ReportCalculations.formatNumber(monthAttendancePercent)
                    suiteUiFmt(isHindi, "इस माह: {0}%", "Att: {0}%", pctText)
                }
                else -> suiteUiStr(isHindi, "इस माह: 0%", "Att: 0%")
            }

            val transportLabel = when {
                !canViewTransport -> suiteUiStr(isHindi, "बस: —", "Bus: —")
                student.usesTransport -> {
                    val resolvedTr = entityLookup.resolveStudentTransport(student)
                    val rName = if (resolvedTr.isRouteRemoved) {
                        resolvedTr.routeNameWithStatus.takeIf { it.isNotBlank() }
                    } else {
                        transportDisplay?.routeName?.ifBlank { student.transportRouteName }?.takeIf { it.isNotBlank() && it != "No Route" }
                    }
                    if (rName != null) {
                        suiteUiFmt(isHindi, "बस: हाँ ({0})", "Bus: Yes ({0})", rName)
                    } else {
                        suiteUiStr(isHindi, "बस: हाँ", "Bus: Yes")
                    }
                }
                else -> suiteUiStr(isHindi, "बस: नहीं", "Bus: No")
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_status_chips_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChip(
                    label = duesLabel,
                    selected = hasPositiveDues,
                    enabled = canViewFees,
                    isWarning = hasPositiveDues,
                    onClick = { if (canViewFees) onSelectTab(StudentProfileTab.FEES) },
                    leadingIcon = Icons.Default.AccountBalanceWallet,
                    modifier = Modifier.testTag("profile_chip_dues")
                )
                GlassChip(
                    label = attendanceLabel,
                    selected = false,
                    enabled = canViewAttendance,
                    onClick = { if (canViewAttendance) onSelectTab(StudentProfileTab.ATTENDANCE) },
                    leadingIcon = Icons.Default.FactCheck,
                    modifier = Modifier.testTag("profile_chip_attendance")
                )
                GlassChip(
                    label = transportLabel,
                    selected = canViewTransport && student.usesTransport,
                    enabled = canViewTransport,
                    onClick = { if (canViewTransport) onSelectTab(StudentProfileTab.TRANSPORT) },
                    leadingIcon = Icons.Default.DirectionsBus,
                    modifier = Modifier.testTag("profile_chip_transport")
                )
            }
        }
    }
}

@Composable
internal fun ProfileKeyValueRow(
    label: String,
    value: String,
    highlightWarning: Boolean = false
) {
    val appColors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(0.45f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlightWarning) appColors.warningMoneyDue else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f)
        )
    }
}
