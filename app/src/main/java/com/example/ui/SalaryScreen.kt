package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.IdCardSubjectData
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SalaryAdvanceStatus
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalarySlipPageSize
import com.example.domain.SignatureDocumentType
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryProfileRecord
import androidx.compose.ui.graphics.RectangleShape
import com.example.ui.design.OfflineBanner
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalaryScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    initialTabIndex: Int? = null,
    onInitialJumpConsumed: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val glass = AppTheme.glass
    val isHindi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val canView = uiState.canViewSalary
    val canEdit = uiState.canEditSalary
    val isOwner = uiState.isSalaryOwner
    val entityLookup = rememberEntityLookup(uiState)

    var selectedTab by remember { mutableIntStateOf((initialTabIndex ?: 0).coerceIn(0, 3)) }
    LaunchedEffect(initialTabIndex) {
        if (initialTabIndex != null) {
            selectedTab = initialTabIndex.coerceIn(0, 3)
            onInitialJumpConsumed()
        }
    }
    var selectedYearMonth by remember {
        mutableStateOf(LeaveSubDateUtils.todayIso().take(7).ifBlank { "2026-04" })
    }
    LaunchedEffect(selectedYearMonth) {
        viewModel.ensureTeacherAttendanceMonthLoaded(selectedYearMonth)
    }

    val ruleConfig = remember(uiState.salaryRuleConfigs, schoolDocId) {
        uiState.salaryRuleConfigForSchool(schoolDocId)
    }
    val isMonthLocked = remember(uiState.salaryMonthLocks, schoolDocId, selectedYearMonth) {
        uiState.isSalaryMonthLocked(schoolDocId, selectedYearMonth)
    }
    val profilesForSchool = remember(uiState.staffSalaryProfiles, schoolDocId) {
        uiState.staffSalaryProfiles.filter { it.appliesToSchool(schoolDocId) }
    }
    val monthlyRecordsForMonth = remember(uiState.salaryMonthlyRecords, schoolDocId, selectedYearMonth) {
        uiState.salaryMonthlyRecords
            .filter { it.schoolId == schoolDocId && it.yearMonth == selectedYearMonth }
            .sortedBy { it.staffName.lowercase() }
    }
    val advancesForSchool = remember(uiState.staffSalaryAdvances, schoolDocId) {
        uiState.staffSalaryAdvances.filter { it.schoolId == schoolDocId }
    }
    val auditLogsForSchool = remember(uiState.salaryAuditLogs, schoolDocId) {
        uiState.salaryAuditLogs.filter { it.schoolId == schoolDocId }
    }

    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val whatsAppController = rememberWhatsAppShareController(uiState, viewModel)
    var showStaffIdCardSelection by remember { mutableStateOf(false) }
    var staffIdCardPreviewSubjects by remember { mutableStateOf<List<IdCardSubjectData>?>(null) }
    var editingProfile by remember { mutableStateOf<StaffSalaryProfileRecord?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var adjustingRecord by remember { mutableStateOf<SalaryMonthlyRecord?>(null) }
    var payingRecord by remember { mutableStateOf<SalaryMonthlyRecord?>(null) }
    var showIssueAdvanceDialog by remember { mutableStateOf(false) }
    var repayingAdvance by remember { mutableStateOf<StaffSalaryAdvanceRecord?>(null) }
    var showLockMonthDialog by remember { mutableStateOf(false) }
    var showComputeLockedMonthDialog by remember { mutableStateOf(false) }

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("salary_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(isHindi, "स्टाफ वेतन", "Staff Salary"),
                subtitle = p10Label(
                    isHindi,
                    "${com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool, true)} • गोपनीय पहुँच",
                    "${com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool, false)} • Sensitive Access"
                ),
                onNavigationClick = onBack,
                navigationContentDescription = p10Label(isHindi, "वापस जाएँ", "Back"),
                backTestTag = "salary_back_button",
                applyStatusBarInsets = false
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = isHindi,
                modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs)
            )

            if (!canView) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.lg),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Salary,
                        title = p10Label(isHindi, "गोपनीय पहुँच", "Restricted Module"),
                        message = p10Label(
                            isHindi,
                            "वेतन मॉड्यूल गोपनीय है। केवल Owner या Owner द्वारा अनुमति प्राप्त सदस्य इसे देख सकते हैं।",
                            "Salary data is restricted. Only the Owner or an explicitly granted member has access."
                        )
                    )
                }
            } else {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = spacing.md,
                    containerColor = Color.Transparent,
                    contentColor = colors.primaryAccent,
                    divider = {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            selectedContentColor = colors.primaryAccent,
                            unselectedContentColor = colors.textSecondary,
                            text = {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "मासिक वेतन (${monthlyRecordsForMonth.size})",
                                        "Monthly Sheet (${monthlyRecordsForMonth.size})"
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("salary_tab_monthly")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            selectedContentColor = colors.primaryAccent,
                            unselectedContentColor = colors.textSecondary,
                            text = {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "स्टाफ सेटअप (${profilesForSchool.size})",
                                        "Staff Setup (${profilesForSchool.size})"
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("salary_tab_setup")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            selectedContentColor = colors.primaryAccent,
                            unselectedContentColor = colors.textSecondary,
                            text = {
                                val activeAdvCount = advancesForSchool.count { it.status == SalaryAdvanceStatus.ACTIVE }
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "अग्रिम / लोन ($activeAdvCount)",
                                        "Advances ($activeAdvCount)"
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("salary_tab_advances")
                        )
                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            selectedContentColor = colors.primaryAccent,
                            unselectedContentColor = colors.textSecondary,
                            text = {
                                Text(
                                    text = p10Label(isHindi, "नियम व लॉग", "Rules & Audit"),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("salary_tab_rules")
                        )
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        0 -> MonthlySalarySheetTab(
                            isHindi = isHindi,
                            canEdit = canEdit,
                            isOwner = isOwner,
                            selectedYearMonth = selectedYearMonth,
                            onChangeYearMonth = { selectedYearMonth = it },
                            isMonthLocked = isMonthLocked,
                            ruleConfig = ruleConfig,
                            records = monthlyRecordsForMonth,
                            profilesCount = profilesForSchool.count { it.active },
                            entityLookup = entityLookup,
                            onPullAndCompute = {
                                if (isMonthLocked) {
                                    showComputeLockedMonthDialog = true
                                } else {
                                    viewModel.pullAttendanceAndComputeMonthlySalarySheet(selectedYearMonth)
                                }
                            },
                            onToggleLockClick = { showLockMonthDialog = true },
                            onEditRulesClick = { selectedTab = 3 },
                            onGoToSetupClick = { selectedTab = 1 },
                            onAdjustRecord = { adjustingRecord = it },
                            onMarkPaidRecord = { payingRecord = it },
                            onPrintSlip = { rec, size ->
                                viewModel.generateSalarySlipPdfAndPreview(rec, size)
                            },
                            onPrintMonthSummary = {
                                viewModel.generateSalaryMonthSummaryPdfAndPreview(selectedYearMonth)
                            },
                            onExportCsv = {
                                viewModel.exportSalaryMonthCsvFile(selectedYearMonth) { csvFile ->
                                    com.example.util.WhatsAppIntentLauncher.shareViaOtherApps(
                                        context = context,
                                        file = csvFile,
                                        mimeType = "text/csv",
                                        chooserTitle = "Share Salary CSV"
                                    )
                                }
                            },
                            canExportBankPayout = canView,
                            onExportBankPayoutCsv = {
                                viewModel.exportSalaryBankPayoutCsvFile(selectedYearMonth) { csvFile ->
                                    com.example.util.WhatsAppIntentLauncher.shareViaOtherApps(
                                        context = context,
                                        file = csvFile,
                                        mimeType = "text/csv",
                                        chooserTitle = "Share Bank Payout CSV"
                                    )
                                }
                            }
                        )

                        1 -> StaffSalarySetupTab(
                            isHindi = isHindi,
                            canEdit = canEdit,
                            isOwner = uiState.isOwner,
                            profiles = profilesForSchool,
                            entityLookup = entityLookup,
                            onSyncTeachers = { viewModel.syncTeachersToSalaryProfiles() },
                            onAddStaff = {
                                editingProfile = null
                                showProfileDialog = true
                            },
                            onEditStaff = {
                                editingProfile = it
                                showProfileDialog = true
                            },
                            onDeleteStaff = { viewModel.deleteStaffSalaryProfileForActiveSchool(it) },
                            onOpenStaffIdCards = { showStaffIdCardSelection = true }
                        )

                        2 -> StaffSalaryAdvancesTab(
                            isHindi = isHindi,
                            canEdit = canEdit,
                            advances = advancesForSchool,
                            profiles = profilesForSchool,
                            entityLookup = entityLookup,
                            onIssueAdvanceClick = { showIssueAdvanceDialog = true },
                            onRepayAdvanceClick = { repayingAdvance = it }
                        )

                        3 -> SalaryRulesAndAuditTab(
                            isHindi = isHindi,
                            canEdit = canEdit,
                            isOwner = isOwner,
                            ruleConfig = ruleConfig,
                            auditLogs = auditLogsForSchool,
                            deletedUserUids = uiState.deletedUserUids,
                            onSaveRuleConfig = { updated ->
                                viewModel.saveSalaryRuleConfigForActiveSchool(updated)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showStaffIdCardSelection && uiState.isOwner) {
        val selectableStaff = remember(profilesForSchool, uiState.teachers, uiState.filter.session) {
            profilesForSchool.map { prof ->
                val linkedTeacher = uiState.teachers.firstOrNull { t ->
                    t.id == prof.staffId ||
                        (prof.linkedMemberUid.isNotBlank() && t.linkedMemberUid == prof.linkedMemberUid)
                }
                IdCardSubjectData.fromTeacherAndSalaryProfile(
                    teacher = linkedTeacher,
                    salaryProfile = prof,
                    defaultSession = uiState.filter.session
                )
            }
        }
        StaffIdCardSelectionDialog(
            allStaffSubjects = selectableStaff,
            isHindi = isHindi,
            onDismiss = { showStaffIdCardSelection = false },
            onConfirmSelection = { chosen ->
                showStaffIdCardSelection = false
                staffIdCardPreviewSubjects = chosen
            }
        )
    }

    val pendingSalaryStaffIdCards = staffIdCardPreviewSubjects
    if (pendingSalaryStaffIdCards != null && uiState.isOwner) {
        val resolvedSigs = remember(uiState.schoolSignatures, schoolDocId, uiState.schoolSignaturePrintConfigs) {
            uiState.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.ID_CARD,
                documentDateIso = LeaveSubDateUtils.todayIso(),
                schoolDocId = schoolDocId,
                decodeBitmaps = true
            )
        }
        IdCardBatchPreviewAndGenerateDialog(
            school = uiState.activeSchool,
            schoolKey = schoolDocId.ifBlank { uiState.activeSchool.id.toString() },
            session = uiState.filter.session,
            subjects = pendingSalaryStaffIdCards,
            signatures = resolvedSigs,
            offlinePrefs = offlinePrefs,
            isOwner = uiState.isOwner,
            isHindi = isHindi,
            whatsAppController = whatsAppController,
            batchScopeTitle = if (pendingSalaryStaffIdCards.size == 1) pendingSalaryStaffIdCards.first().fullName else "School Staff",
            onDismiss = { staffIdCardPreviewSubjects = null }
        )
    }

    if (showProfileDialog) {
        StaffSalaryProfileEditorDialog(
            existing = editingProfile,
            ruleConfig = ruleConfig,
            schoolDocId = schoolDocId,
            isHindi = isHindi,
            onDismiss = { showProfileDialog = false },
            onSave = { updatedProfile ->
                viewModel.saveStaffSalaryProfileForActiveSchool(updatedProfile) { ok, _ ->
                    if (ok) showProfileDialog = false
                }
            }
        )
    }

    val activeAdjustingRecord = adjustingRecord
    if (activeAdjustingRecord != null) {
        SalaryRecordAdjustDialog(
            record = activeAdjustingRecord,
            isMonthLocked = isMonthLocked,
            isHindi = isHindi,
            entityLookup = entityLookup,
            onDismiss = { adjustingRecord = null },
            onSave = { p, a, lv, hd, lt, advDed, manAdj, remark, lockReason, setError ->
                viewModel.updateSingleStaffMonthlySalary(
                    existingRecord = activeAdjustingRecord,
                    presentDays = p,
                    absentDays = a,
                    onLeaveDays = lv,
                    halfDays = hd,
                    lateDays = lt,
                    advanceDeductionRs = advDed,
                    manualAdjustmentRs = manAdj,
                    adjustmentRemark = remark,
                    lockOverrideReason = lockReason
                ) { ok, msg ->
                    if (ok) adjustingRecord = null else setError(msg)
                }
            }
        )
    }

    val activePayingRecord = payingRecord
    if (activePayingRecord != null) {
        SalaryMarkPaidDialog(
            record = activePayingRecord,
            isMonthLocked = isMonthLocked,
            isHindi = isHindi,
            entityLookup = entityLookup,
            onDismiss = { payingRecord = null },
            onConfirmPay = { dateIso, mode, ref, lockReason, setError ->
                viewModel.markStaffSalaryPaid(
                    record = activePayingRecord,
                    paidDateIso = dateIso,
                    paymentMode = mode,
                    paymentReference = ref,
                    lockOverrideReason = lockReason
                ) { ok, msg ->
                    if (ok) payingRecord = null else setError(msg)
                }
            }
        )
    }

    if (showIssueAdvanceDialog) {
        IssueSalaryAdvanceDialog(
            profiles = profilesForSchool,
            isHindi = isHindi,
            entityLookup = entityLookup,
            onDismiss = { showIssueAdvanceDialog = false },
            onSave = { staff, dateIso, principal, instalment, mode, note, setError ->
                viewModel.issueStaffSalaryAdvance(
                    staffId = staff.staffId,
                    staffName = entityLookup.resolveStaff(staff.staffId, staff.linkedMemberUid, staff.staffName, staff.isTeachingStaff).name,
                    staffUid = staff.linkedMemberUid,
                    advanceDateIso = dateIso,
                    principalAmountRs = principal,
                    monthlyInstalmentRs = instalment,
                    paymentMode = mode,
                    note = note
                ) { ok, msg ->
                    if (ok) showIssueAdvanceDialog = false else setError(msg)
                }
            }
        )
    }

    val activeRepayingAdvance = repayingAdvance
    if (activeRepayingAdvance != null) {
        ManualAdvanceRepaymentDialog(
            advance = activeRepayingAdvance,
            isHindi = isHindi,
            entityLookup = entityLookup,
            onDismiss = { repayingAdvance = null },
            onSave = { amountRs, dateIso, mode, note, setError ->
                viewModel.recordStaffAdvanceManualRepayment(
                    advance = activeRepayingAdvance,
                    repaymentAmountRs = amountRs,
                    dateIso = dateIso,
                    paymentMode = mode,
                    note = note
                ) { ok, msg ->
                    if (ok) repayingAdvance = null else setError(msg)
                }
            }
        )
    }

    if (showLockMonthDialog) {
        SalaryMonthLockDialog(
            yearMonth = selectedYearMonth,
            currentlyLocked = isMonthLocked,
            isHindi = isHindi,
            onDismiss = { showLockMonthDialog = false },
            onConfirm = { note, setError ->
                viewModel.setFinishedSalaryMonthLock(
                    yearMonth = selectedYearMonth,
                    locked = !isMonthLocked,
                    note = note
                ) { ok, msg ->
                    if (ok) showLockMonthDialog = false else setError(msg)
                }
            }
        )
    }

    if (showComputeLockedMonthDialog) {
        PostLockReasonPromptDialog(
            yearMonth = selectedYearMonth,
            isHindi = isHindi,
            onDismiss = { showComputeLockedMonthDialog = false },
            onConfirm = { reason ->
                viewModel.pullAttendanceAndComputeMonthlySalarySheet(
                    yearMonth = selectedYearMonth,
                    lockOverrideReason = reason
                ) { ok, _ ->
                    if (ok) showComputeLockedMonthDialog = false
                }
            }
        )
    }
}

/**
 * Displayed on Teacher Home (`DashboardScreen.kt`) when the Owner enables teacher self-slip access
 * and the logged-in teacher has at least one salary slip.
 */
@Composable
fun TeacherOwnSalarySlipsCard(
    slips: List<SalaryMonthlyRecord>,
    isHindi: Boolean,
    onPrintSlip: (SalaryMonthlyRecord, SalarySlipPageSize) -> Unit,
    modifier: Modifier = Modifier
) {
    if (slips.isEmpty()) return
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("teacher_own_salary_slips_card"),
        intensity = GlassIntensity.Prominent
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Icon(
                imageVector = AppIcons.Salary,
                contentDescription = null,
                tint = colors.primaryAccent
            )
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "मेरी वेतन पर्ची", "My Salary Slips"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "Owner द्वारा आपके लिए सक्षम • केवल आपकी स्वयं की पर्ची",
                        "Enabled by Owner • Your personal salary slips"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        slips.take(4).forEach { slip ->
            GlassSurface(
                shape = RoundedCornerShape(radii.sm),
                intensity = GlassIntensity.Subtle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${slip.yearMonth}  •  Net ${formatIndianRupees(slip.netPayableRs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "P:${slip.presentDays} A:${slip.absentDays} Lv:${slip.onLeaveDays} • ${slip.status.wireValue}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        GlassButton(
                            text = "A4 PDF",
                            onClick = { onPrintSlip(slip, SalarySlipPageSize.A4) },
                            leadingIcon = Icons.Filled.PictureAsPdf,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassButton(
                            text = "A5 PDF",
                            onClick = { onPrintSlip(slip, SalarySlipPageSize.A5) },
                            leadingIcon = Icons.Filled.PictureAsPdf,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
