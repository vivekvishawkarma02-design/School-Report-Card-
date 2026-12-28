package com.example.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.CustomFeeChargeDraft
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeMessageType
import com.example.domain.FeePolicyConfig
import com.example.domain.FeePolicyEngine
import com.example.domain.FeeReceiptRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MemberStatus
import com.example.domain.OneTimeFeeCollectionState
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.ReceiptPolicySnapshot
import com.example.domain.SelectedOptionalSaleDraft
import com.example.domain.StockEngine
import com.example.domain.StudentLifecycle
import com.example.domain.StudentRegisterEngine
import com.example.ui.design.FormField
import com.example.ui.design.LocalHapticsEnabled
import com.example.ui.design.SkeletonList
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme

@Composable
fun FeeCollectAndAccountTab(
    viewModel: SchoolViewModel,
    preselectedStudent: StudentEntity? = null,
    onOpenStudentRegister: () -> Unit = {},
    onOpenTransport: () -> Unit = {},
    onOpenStudentProfile: (StudentEntity) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    FeeCollectAndAccountContent(
        uiState = uiState,
        currentUserId = viewModel.currentUserId,
        preselectedStudent = preselectedStudent,
        onOpenStudentRegister = onOpenStudentRegister,
        onOpenTransport = onOpenTransport,
        onOpenStudentProfile = onOpenStudentProfile,
        onGenerateStudentDuesSlipPdf = viewModel::generateStudentDuesSlipPdfPreview,
        onGenerateFeeReceiptPdf = viewModel::generateFeeReceiptPdfPreview,
        onEmitMessage = viewModel::emitMessage,
        onIssueFeeReceipt = { st, draft, cMode, cScope, cLineId, cVal, cRem, cBy, cAdmUid, cAdmName, pMode, note, customList, cb ->
            viewModel.issueFeeReceipt(
                student = st,
                draft = draft,
                concessionMode = cMode,
                concessionScope = cScope,
                concessionTargetLineId = cLineId,
                concessionInputValue = cVal,
                concessionRemark = cRem,
                concessionGivenByName = cBy,
                concessionApprovedByAdminUid = cAdmUid,
                concessionApprovedByAdminName = cAdmName,
                paymentMode = pMode,
                note = note,
                customChargesToCatalogue = customList,
                onResult = cb
            )
        },
        onCancelFeeReceipt = viewModel::cancelFeeReceipt,
        onMarkFeeQueueMessageSent = { sId, stDocId, stName, cls, sec, gName, e164, mType, cKey, msg ->
            viewModel.markFeeQueueMessageSent(
                schoolDocId = sId,
                studentDocId = stDocId,
                studentName = stName,
                className = cls,
                section = sec,
                guardianName = gName,
                guardianMobileE164 = e164,
                messageType = mType,
                contextKey = cKey,
                messageText = msg
            )
        },
        onShareWhatsApp = { waController.share(it) },
        onAssignStudentPolicy = { stu, concId, instPlanId ->
            viewModel.saveStudentPolicyAssignments(
                student = stu,
                concessionTypeId = concId,
                installmentPlanId = instPlanId
            )
        },
        onIssueFeeReceiptWithPolicy = { st, draft, cMode, cScope, cLineId, cVal, cRem, cBy, cAdmUid, cAdmName, pMode, note, customList, snapshot, cb ->
            viewModel.issueFeeReceipt(
                student = st,
                draft = draft,
                concessionMode = cMode,
                concessionScope = cScope,
                concessionTargetLineId = cLineId,
                concessionInputValue = cVal,
                concessionRemark = cRem,
                concessionGivenByName = cBy,
                concessionApprovedByAdminUid = cAdmUid,
                concessionApprovedByAdminName = cAdmName,
                paymentMode = pMode,
                note = note,
                customChargesToCatalogue = customList,
                policySnapshot = snapshot,
                onResult = cb
            )
        }
    )
}

@Composable
internal fun FeeCollectAndAccountContent(
    uiState: SchoolUiState,
    currentUserId: String = "",
    preselectedStudent: StudentEntity? = null,
    onOpenStudentRegister: () -> Unit = {},
    onOpenTransport: () -> Unit = {},
    onOpenStudentProfile: (StudentEntity) -> Unit = {},
    onGenerateStudentDuesSlipPdf: (StudentEntity) -> Unit = {},
    onGenerateFeeReceiptPdf: (FeeReceiptRecord) -> Unit = {},
    onEmitMessage: (String) -> Unit = {},
    onIssueFeeReceipt: (
        student: StudentEntity,
        draft: com.example.domain.FeePaymentDraftComputation,
        concessionMode: ConcessionMode,
        concessionScope: ConcessionScope,
        concessionTargetLineId: String,
        concessionInputValue: Double,
        concessionRemark: String,
        concessionGivenByName: String,
        concessionApprovedByAdminUid: String,
        concessionApprovedByAdminName: String,
        paymentMode: PaymentMode,
        note: String,
        customChargesToCatalogue: List<CustomFeeChargeDraft>,
        onResult: (Boolean, String?, FeeReceiptRecord?) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onCancelFeeReceipt: (FeeReceiptRecord, String, (Boolean, String?) -> Unit) -> Unit = { _, _, _ -> },
    onMarkFeeQueueMessageSent: (
        schoolDocId: String,
        studentDocId: String,
        studentName: String,
        className: String,
        section: String,
        guardianName: String,
        guardianMobileE164: String,
        messageType: FeeMessageType,
        contextKey: String,
        messageText: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onShareWhatsApp: ((WhatsAppShareRequest) -> Unit)? = null,
    onAssignStudentPolicy: (StudentEntity, String?, String?) -> Unit = { _, _, _ -> },
    onIssueFeeReceiptWithPolicy: ((
        student: StudentEntity,
        draft: com.example.domain.FeePaymentDraftComputation,
        concessionMode: ConcessionMode,
        concessionScope: ConcessionScope,
        concessionTargetLineId: String,
        concessionInputValue: Double,
        concessionRemark: String,
        concessionGivenByName: String,
        concessionApprovedByAdminUid: String,
        concessionApprovedByAdminName: String,
        paymentMode: PaymentMode,
        note: String,
        customChargesToCatalogue: List<CustomFeeChargeDraft>,
        policySnapshot: ReceiptPolicySnapshot?,
        onResult: (Boolean, String?, FeeReceiptRecord?) -> Unit
    ) -> Unit)? = null
) {
    val spacing = AppTheme.spacing
    val appFeedback = com.example.ui.design.LocalAppFeedbackHost.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current

    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEditFees = FeeAccessEvaluator.canEditFees(uiState.accessProfile, schoolDocId) || uiState.canEditFees

    val structure = remember(uiState.feeStructures, schoolDocId, session, uiState.activeSchoolClassNames) {
        uiState.feeStructureForSchool(schoolDocId, session)
    }

    val tcIndex = remember(uiState.schoolCertificates) {
        StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }
    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id, session, preselectedStudent?.id) {
        uiState.allStudents.filter {
            it.schoolId == uiState.activeSchool.id &&
                it.session.equals(session, ignoreCase = true) &&
                (!StudentLifecycle.isArchived(it) || it.id == preselectedStudent?.id)
        }
    }
    val leftStudentCount = remember(schoolStudents, uiState.studentDocIdByLongId, tcIndex, schoolDocId) {
        schoolStudents.count { st ->
            !StudentLifecycle.isActive(
                student = st,
                studentDocId = uiState.studentDocIdFor(st.id),
                tcIndex = tcIndex,
                schoolDocId = schoolDocId
            )
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedClassChip by remember { mutableStateOf<String?>(null) }
    var showLeftStudents by remember(preselectedStudent?.id) {
        mutableStateOf(
            preselectedStudent != null && !StudentLifecycle.isActive(
                student = preselectedStudent,
                studentDocId = uiState.studentDocIdFor(preselectedStudent.id),
                tcIndex = tcIndex,
                schoolDocId = schoolDocId
            )
        )
    }
    var selectedStudentId by remember(preselectedStudent?.id, schoolStudents) {
        mutableStateOf(
            preselectedStudent?.id
                ?: uiState.selectedStudent?.id
                ?: schoolStudents.firstOrNull { st ->
                    StudentLifecycle.isActive(
                        student = st,
                        studentDocId = uiState.studentDocIdFor(st.id),
                        tcIndex = tcIndex,
                        schoolDocId = schoolDocId
                    )
                }?.id
                ?: schoolStudents.firstOrNull()?.id
        )
    }

    LaunchedEffect(preselectedStudent?.id) {
        if (preselectedStudent != null) {
            selectedStudentId = preselectedStudent.id
        }
    }

    val allMatchingPickerStudents = remember(schoolStudents, searchQuery, selectedClassChip, showLeftStudents, tcIndex, schoolDocId, preselectedStudent?.id) {
        val q = searchQuery.trim().lowercase()
        schoolStudents.filter { st ->
            val isStActive = StudentLifecycle.isActive(
                student = st,
                studentDocId = uiState.studentDocIdFor(st.id),
                tcIndex = tcIndex,
                schoolDocId = schoolDocId
            )
            val statusMatch = showLeftStudents || isStActive || st.id == preselectedStudent?.id
            val clsMatch = selectedClassChip == null || st.className.equals(selectedClassChip, ignoreCase = true)
            val qMatch = q.isBlank() ||
                st.name.lowercase().contains(q) ||
                st.admNo.lowercase().contains(q) ||
                st.mobile.lowercase().contains(q) ||
                st.secondMobile.lowercase().contains(q) ||
                st.fatherName.lowercase().contains(q)
            statusMatch && clsMatch && qMatch
        }
    }
    val totalMatchingPickerCount = allMatchingPickerStudents.size
    val filteredPickerStudents = remember(allMatchingPickerStudents) {
        allMatchingPickerStudents.take(30)
    }

    val currentStudent = remember(schoolStudents, selectedStudentId, filteredPickerStudents) {
        schoolStudents.firstOrNull { it.id == selectedStudentId }
            ?: filteredPickerStudents.firstOrNull()
    }
    val isCurrentStudentActive = remember(currentStudent, uiState.studentDocIdByLongId, tcIndex, schoolDocId) {
        currentStudent != null && StudentLifecycle.isActive(
            student = currentStudent,
            studentDocId = uiState.studentDocIdFor(currentStudent.id),
            tcIndex = tcIndex,
            schoolDocId = schoolDocId
        )
    }
    val canCollectForCurrentStudent = canEditFees && isCurrentStudentActive

    val account = remember(
        currentStudent,
        structure,
        uiState.studentFeeOverrides,
        uiState.feeReceipts,
        uiState.transportRoutes
    ) {
        currentStudent?.let { uiState.computeStudentFeeAccount(it) }
    }

    val feePolicy = remember(uiState.feePolicies, schoolDocId) {
        uiState.feePolicyForSchool(schoolDocId)
    }
    val todayIso = remember { LeaveSubDateUtils.todayIso() }
    val policyEffective = remember(feePolicy, todayIso, currentStudent) {
        !feePolicy.isAllOff && FeePolicyEngine.isPolicyEffectiveOn(
            feePolicy,
            FeePolicyEngine.resolveEffectiveAsOfDateIso(todayIso, currentStudent)
        )
    }
    val schoolCalendar = remember(uiState.schoolCalendars, schoolDocId, session) {
        uiState.calendarForSchool(schoolDocId, session)
    }
    val schoolStudentsWithDocIds = remember(schoolStudents, uiState.studentDocIdByLongId) {
        schoolStudents.map { st -> uiState.studentDocIdFor(st.id) to st }
    }
    val currentStudentDocId = currentStudent?.let { uiState.studentDocIdFor(it.id) }.orEmpty()
    val currentStudentOverride = remember(currentStudentDocId, uiState.studentFeeOverrides, schoolDocId, session) {
        if (currentStudentDocId.isBlank()) null else uiState.feeOverrideForStudent(currentStudentDocId, schoolDocId, session)
    }
    val policyUpdatedByOwnerMember = remember(feePolicy.updatedByUid, uiState.orgMembers) {
        uiState.orgMembers.firstOrNull { member ->
            val mUid = member.uid.ifBlank { member.id }
            mUid == feePolicy.updatedByUid &&
                member.orgRole == OrgRole.OWNER &&
                member.memberStatus == MemberStatus.ACTIVE
        }
    }
    val policyApprovedByOwner = uiState.isOwner || policyUpdatedByOwnerMember != null

    // Selection states for Collect Fees
    val tickedCellKeys = remember(currentStudent?.id) { mutableStateListOf<String>() }
    val selectedOneTimeHeadIds = remember(currentStudent?.id) { mutableStateListOf<String>() }
    val selectedOptionalItems = remember(currentStudent?.id) { mutableStateListOf<SelectedOptionalSaleDraft>() }
    val customCharges = remember(currentStudent?.id) { mutableStateListOf<CustomFeeChargeDraft>() }

    var confirmHeuristicSibling by remember(currentStudent?.id) { mutableStateOf(false) }
    var applyExplicitSibling by remember(currentStudent?.id) { mutableStateOf(true) }
    var waiveLateFine by remember(currentStudent?.id) { mutableStateOf(false) }
    var lateFineWaiveReason by remember(currentStudent?.id) { mutableStateOf("") }
    var showLateFineWaiveDialog by remember(currentStudent?.id) { mutableStateOf(false) }

    var customChargeName by remember(currentStudent?.id) { mutableStateOf("") }
    var customChargeAmountText by remember(currentStudent?.id) { mutableStateOf("") }
    var customChargeMonth by remember(currentStudent?.id, structure.monthOrder) {
        mutableStateOf(structure.monthOrder.firstOrNull() ?: "APR")
    }
    var customChargeAddToCatalogue by remember(currentStudent?.id) { mutableStateOf(false) }

    var concessionMode by remember(currentStudent?.id) { mutableStateOf(ConcessionMode.NONE) }
    var concessionInputText by remember(currentStudent?.id) { mutableStateOf("") }
    var concessionTargetLineId by remember(currentStudent?.id) { mutableStateOf("") }
    var concessionRemark by remember(currentStudent?.id) { mutableStateOf("") }
    val concessionGivenByName = remember(currentStudent?.id, uiState.currentMember) {
        uiState.currentMember?.name?.ifBlank { uiState.currentMember?.email.orEmpty() }.orEmpty()
    }
    val concessionApprovedByAdminName = remember(currentStudent?.id, uiState.isAdmin, uiState.currentMember) {
        if (uiState.isAdmin) uiState.currentMember?.name.orEmpty() else ""
    }
    var adminApprovalConfirmed by remember(currentStudent?.id) { mutableStateOf(uiState.isAdmin) }

    var partialPaymentCustomEnabled by remember(currentStudent?.id) { mutableStateOf(false) }
    var customAmountPaidText by remember(currentStudent?.id) { mutableStateOf("") }
    var paymentMode by remember(currentStudent?.id) { mutableStateOf(PaymentMode.CASH) }
    var paymentModeRef by remember(currentStudent?.id) { mutableStateOf("") }
    var receiptNote by remember(currentStudent?.id) { mutableStateOf("") }

    var cancelingReceiptTarget by remember { mutableStateOf<FeeReceiptRecord?>(null) }
    var previewReceiptTarget by remember { mutableStateOf<FeeReceiptRecord?>(null) }
    var pendingWhatsAppSentPrompt by remember { mutableStateOf<Triple<String, FeeMessageType, String>?>(null) }
    var showUpiQrDialog by remember { mutableStateOf(false) }
    val launchFlags by com.example.data.cloud.LaunchSuiteFeatureFlags.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val offlinePrefs = remember(context) { com.example.data.cloud.OfflinePrefsStore(context.applicationContext) }

    val oneTimeStatuses = remember(currentStudent, currentStudentDocId, feePolicy, uiState.feeReceipts, policyEffective) {
        if (currentStudent == null || !policyEffective || !feePolicy.oneTimeAdmissionPolicy.enabled) emptyList()
        else FeePolicyEngine.evaluateOneTimeFeeHeads(
            policy = feePolicy,
            student = currentStudent,
            studentDocId = currentStudentDocId,
            receiptsForStudent = account?.receipts ?: uiState.feeReceipts,
            aliasSet = uiState.aliasSetForSchool(schoolDocId)
        )
    }
    val selectedOneTimeStatuses = remember(oneTimeStatuses, selectedOneTimeHeadIds.toList()) {
        oneTimeStatuses.filter { it.head.id in selectedOneTimeHeadIds }
    }
    val accountOverdueLateFineRupees = remember(account, feePolicy, currentStudent, schoolCalendar, todayIso, policyEffective) {
        if (account == null || currentStudent == null || !policyEffective || !feePolicy.lateFinePolicy.enabled) 0
        else FeePolicyConfig.paiseToWholeRupees(
            FeePolicyEngine.computeAccountOverdueLateFinePaise(
                policy = feePolicy,
                student = currentStudent,
                session = session,
                account = account,
                todayIso = todayIso,
                schoolCalendar = schoolCalendar
            ),
            feePolicy.roundingMode
        )
    }

    val policyDraftResult = remember(
        account,
        feePolicy,
        currentStudent,
        currentStudentDocId,
        currentStudentOverride,
        schoolCalendar,
        schoolStudentsWithDocIds,
        tickedCellKeys.toList(),
        selectedOneTimeStatuses,
        selectedOptionalItems.toList(),
        customCharges.toList(),
        confirmHeuristicSibling,
        applyExplicitSibling,
        waiveLateFine,
        lateFineWaiveReason,
        concessionMode,
        concessionInputText,
        concessionTargetLineId,
        concessionRemark,
        partialPaymentCustomEnabled,
        customAmountPaidText,
        structure.maxConcessionPercentWithoutAdminApproval,
        uiState.accessProfile,
        uiState.isAdmin,
        adminApprovalConfirmed,
        policyApprovedByOwner
    ) {
        if (account == null) null
        else {
            val selectedCells = account.allCells.filter { it.cellKey in tickedCellKeys }
            val customAmt = if (partialPaymentCustomEnabled) {
                customAmountPaidText.toIntOrNull()
            } else {
                null
            }
            val scope = if (concessionTargetLineId.isBlank()) ConcessionScope.WHOLE_RECEIPT else ConcessionScope.SINGLE_LINE
            val waiveByUid = uiState.currentMember?.uid ?: currentUserId
            val waiveByName = uiState.currentMember?.name?.ifBlank { uiState.currentMember.email }.orEmpty()
            FeeCollectionEngine.computePolicyAwarePaymentDraft(
                selectedGridCells = selectedCells,
                selectedOptionalItems = selectedOptionalItems.toList(),
                customCharges = customCharges.toList(),
                selectedOneTimeHeads = selectedOneTimeStatuses,
                policy = feePolicy,
                student = currentStudent,
                studentDocId = currentStudentDocId,
                session = session,
                asOfDateIso = todayIso,
                allSchoolStudentsWithDocIds = schoolStudentsWithDocIds,
                classOrder = uiState.activeSchoolClassNames,
                override = currentStudentOverride,
                receiptsForStudent = account.receipts,
                schoolCalendar = schoolCalendar,
                accountForInstallments = account,
                confirmHeuristicSiblingDiscount = confirmHeuristicSibling,
                applySiblingDiscountToggle = applyExplicitSibling,
                waiveLateFine = waiveLateFine,
                lateFineWaiveReason = lateFineWaiveReason,
                lateFineWaivedByUid = waiveByUid,
                lateFineWaivedByName = waiveByName,
                concessionMode = concessionMode,
                concessionScope = scope,
                concessionTargetLineId = concessionTargetLineId,
                concessionInputValue = concessionInputText.toDoubleOrNull() ?: 0.0,
                concessionRemark = concessionRemark,
                amountPaidInput = customAmt,
                maxConcessionPercentWithoutAdmin = structure.maxConcessionPercentWithoutAdminApproval,
                actorMember = uiState.accessProfile,
                hasExplicitAdminApproval = uiState.isAdmin && adminApprovalConfirmed,
                policyApprovedByOwner = policyApprovedByOwner,
                aliasSet = uiState.aliasSetForSchool(schoolDocId)
            )
        }
    }
    val draftResult = policyDraftResult?.draft
    val policyCalc = policyDraftResult?.calculation

    val concAmt = draftResult?.concessionAmount ?: 0
    val netPayable = draftResult?.netPayableAmount ?: 0
    val paidAmt = draftResult?.amountPaid ?: 0

    val stockSummariesForSale = remember(
        uiState.stockTransactions,
        uiState.effectivePhase11FeeReceipts,
        structure.optionalCatalogue,
        uiState.activeSchoolDocId,
        uiState.filter.session
    ) {
        StockEngine.computeStockSummary(
            schoolId = uiState.activeSchoolDocId,
            session = uiState.filter.session,
            catalogue = structure.optionalCatalogue,
            transactions = uiState.stockTransactions,
            feeReceipts = uiState.effectivePhase11FeeReceipts
        )
    }
    val belowZeroWarnings = remember(selectedOptionalItems.toList(), stockSummariesForSale) {
        if (selectedOptionalItems.isEmpty()) emptyList()
        else {
            val qtyMap = selectedOptionalItems
                .groupBy { it.catalogueItem.id }
                .mapValues { (_, list) -> list.sumOf { it.quantity.coerceAtLeast(1) } }
            StockEngine.checkBelowZeroSaleWarnings(qtyMap, stockSummariesForSale)
        }
    }
    var allowBelowZeroStockOverride by remember(belowZeroWarnings) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_fee_collect_tab")
    ) {
        val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("fee_collect_list"),
            contentPadding = PaddingValues(
                start = spacing.md,
                top = spacing.md,
                end = spacing.md,
                bottom = scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // 1. Student Picker Card
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    AdaptiveTitleText(
                        text = p10Label(uiState.phase10HindiLabels, "शुल्क संग्रह के लिए छात्र चुनें", "Select Student to Collect Fees"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                    FormField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = p10Label(uiState.phase10HindiLabels, "छात्र खोजें", "Search Student"),
                        placeholder = p10Label(
                            uiState.phase10HindiLabels,
                            "नाम, प्रवेश संख्या या मोबाइल…",
                            "Name, admission no., or mobile…"
                        ),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = if (searchQuery.isNotBlank()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = p10Label(uiState.phase10HindiLabels, "खोज साफ़ करें", "Clear search")
                                    )
                                }
                            }
                        } else null,
                        fieldTestTag = "fee_collect_student_search",
                        isHindi = uiState.phase10HindiLabels
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassChip(
                            label = p10Label(uiState.phase10HindiLabels, "सभी कक्षाएँ", "All Classes"),
                            selected = selectedClassChip == null,
                            onClick = { selectedClassChip = null }
                        )
                        if (leftStudentCount > 0) {
                            GlassChip(
                                label = if (uiState.phase10HindiLabels) {
                                    "छोड़े या स्थानांतरित ($leftStudentCount)"
                                } else {
                                    "Left / TC issued ($leftStudentCount)"
                                },
                                selected = showLeftStudents,
                                onClick = { showLeftStudents = !showLeftStudents },
                                modifier = Modifier.testTag("fee_toggle_left_students_chip")
                            )
                        }
                        uiState.activeSchoolClassNames.forEach { cls ->
                            GlassChip(
                                label = cls,
                                selected = selectedClassChip.equals(cls, ignoreCase = true),
                                onClick = {
                                    selectedClassChip = if (selectedClassChip.equals(cls, ignoreCase = true)) null else cls
                                }
                            )
                        }
                    }

                    if (filteredPickerStudents.isEmpty()) {
                        Text(
                            text = p10Label(
                                uiState.phase10HindiLabels,
                                "खोज या फ़िल्टर से कोई छात्र नहीं मिला — खोज साफ़ करें या 'सभी कक्षाएँ' चुनें।",
                                "No matching students — clear search or choose All Classes."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = AppTheme.colors.textSecondary
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            filteredPickerStudents.forEach { st ->
                                val isSelected = currentStudent?.id == st.id
                                val stDocId = uiState.studentDocIdFor(st.id)
                                val stInactive = !StudentLifecycle.isActive(
                                    student = st,
                                    studentDocId = stDocId,
                                    tcIndex = tcIndex,
                                    schoolDocId = schoolDocId
                                )
                                val suffix = if (stInactive) {
                                    p10Label(uiState.phase10HindiLabels, " [छोड़ा/TC]", " [Left/TC]")
                                } else ""
                                GlassChip(
                                    label = "${st.name}$suffix (${st.className}-${st.section} • ${st.admNo})",
                                    selected = isSelected,
                                    onClick = { selectedStudentId = st.id },
                                    modifier = Modifier.testTag("fee_student_chip_${st.admNo}")
                                )
                            }
                        }
                        if (totalMatchingPickerCount > filteredPickerStudents.size) {
                            Text(
                                text = p10Label(
                                    uiState.phase10HindiLabels,
                                    "पहले ${filteredPickerStudents.size}/${totalMatchingPickerCount} छात्र दिख रहे हैं — नाम या प्रवेश संख्या से खोजें।",
                                    "Showing first ${filteredPickerStudents.size} of $totalMatchingPickerCount students — search by name or adm no. to narrow down."
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = AppTheme.colors.textSecondary
                            )
                        }
                    }
                }
            }

            if (!uiState.isInitialized && schoolStudents.isEmpty()) {
                item {
                    SkeletonList(count = 4)
                }
            } else if (currentStudent == null || account == null) {
                item {
                    EmptyState(
                        title = p10Label(uiState.phase10HindiLabels, "कोई छात्र चयनित नहीं", "No Student Selected"),
                        message = p10Label(
                            uiState.phase10HindiLabels,
                            "बकाया देखने व शुल्क संग्रह के लिए ऊपर से छात्र चुनें या जोड़ें।",
                            "Add or pick a student above to view dues and collect fees."
                        ),
                        icon = Icons.Default.Person
                    )
                }
            } else {
                val siblings = StudentRegisterEngine.findSiblingsForStudent(currentStudent, schoolStudents)

                // 2. Student Key Number Summary Card
                item {
                    StudentFeeAccountSummaryCard(
                        currentStudent = currentStudent,
                        account = account,
                        schoolName = uiState.activeSchool.name,
                        feeDueTemplate = structure.messageTemplates.feeDueTemplate,
                        siblings = siblings,
                        transportRoutes = uiState.transportRoutes,
                        canViewStudentRegister = uiState.canViewStudentRegister,
                        canViewTransport = uiState.canViewTransport,
                        onOpenStudentRegister = onOpenStudentRegister,
                        onOpenTransport = onOpenTransport,
                        onOpenStudentProfile = onOpenStudentProfile,
                        onGenerateStudentDuesSlipPdf = onGenerateStudentDuesSlipPdf,
                        onEmitMessage = onEmitMessage,
                        onQueueWhatsAppPrompt = { pendingWhatsAppSentPrompt = it },
                        schoolDocId = schoolDocId,
                        studentDocId = uiState.studentDocIdFor(currentStudent.id),
                        orgId = uiState.activeOrgId,
                        certificates = uiState.schoolCertificates,
                        tcIndex = tcIndex,
                        isHindi = uiState.phase10HindiLabels,
                        isStudentReadOnlyLeft = !isCurrentStudentActive,
                        overdueLateFineRupees = accountOverdueLateFineRupees,
                        onShareWhatsApp = onShareWhatsApp
                    )
                }

                // 2B. Policy-driven cards (rendered ONLY when school has configured active policies)
                if (policyEffective && !feePolicy.isAllOff) {
                    if (feePolicy.installmentPolicy.enabled && policyCalc?.installments?.isNotEmpty() == true) {
                        item {
                            val ovInstId = currentStudentOverride?.installmentPlanId.orEmpty()
                            val activeInstId = ovInstId.ifBlank { policyCalc.installments.firstOrNull()?.planId.orEmpty() }
                            InstallmentPlanQuickCard(
                                policy = feePolicy,
                                installments = policyCalc.installments,
                                assignedPlanId = activeInstId,
                                hasStudentOverride = ovInstId.isNotBlank(),
                                canEditFees = canCollectForCurrentStudent,
                                isHindi = uiState.phase10HindiLabels,
                                onApplyInstallmentMonths = { part ->
                                    val matchingCells = if (part.coveredMonths.isNotEmpty()) {
                                        account.allCells.filter { c ->
                                            c.isTickable && part.coveredMonths.any { m -> m.equals(c.monthCode, ignoreCase = true) }
                                        }
                                    } else {
                                        val targetRs = FeePolicyConfig.paiseToWholeRupees(part.remainingDuePaise, feePolicy.roundingMode)
                                        var running = 0
                                        account.allCells.filter { it.isTickable }.takeWhile { c ->
                                            val keep = running < targetRs
                                            if (keep) running += c.remainingDue
                                            keep
                                        }
                                    }
                                    matchingCells.forEach { c ->
                                        if (c.cellKey !in tickedCellKeys) tickedCellKeys.add(c.cellKey)
                                    }
                                },
                                onAssignStudentInstallmentPlan = { planId ->
                                    onAssignStudentPolicy(currentStudent, null, planId)
                                }
                            )
                        }
                    }

                    if (feePolicy.oneTimeAdmissionPolicy.enabled && canCollectForCurrentStudent) {
                        item {
                            OneTimeFeeHeadsSelectorCard(
                                policy = feePolicy,
                                statuses = oneTimeStatuses,
                                selectedHeadIds = selectedOneTimeHeadIds,
                                isHindi = uiState.phase10HindiLabels,
                                onToggleHead = { st ->
                                    if (st.state != OneTimeFeeCollectionState.ALREADY_PAID) {
                                        if (st.head.id in selectedOneTimeHeadIds) selectedOneTimeHeadIds.remove(st.head.id)
                                        else selectedOneTimeHeadIds.add(st.head.id)
                                    }
                                }
                            )
                        }
                    }

                    if (feePolicy.siblingDiscountPolicy.enabled && policyCalc?.siblingSuggestion != null && canCollectForCurrentStudent) {
                        item {
                            SiblingDiscountSuggestionCard(
                                policy = feePolicy,
                                suggestion = policyCalc.siblingSuggestion,
                                applyExplicitSibling = applyExplicitSibling,
                                confirmHeuristicSibling = confirmHeuristicSibling,
                                isHindi = uiState.phase10HindiLabels,
                                onApplyExplicitChange = { applyExplicitSibling = it },
                                onConfirmHeuristicChange = { confirmHeuristicSibling = it }
                            )
                        }
                    }

                    if (feePolicy.concessionPolicy.enabled && canCollectForCurrentStudent) {
                        item {
                            StudentConcessionPolicyCard(
                                policy = feePolicy,
                                assignedConcession = policyCalc?.appliedConcessionType,
                                canEditFees = canCollectForCurrentStudent,
                                isHindi = uiState.phase10HindiLabels,
                                onSelectConcessionType = { typeId ->
                                    onAssignStudentPolicy(currentStudent, typeId, null)
                                }
                            )
                        }
                    }
                }

                // 3. Monthly Fee Grid
                item {
                    MonthlyFeeGridCard(
                        currentStudent = currentStudent,
                        account = account,
                        monthOrder = structure.monthOrder,
                        tickedCellKeys = tickedCellKeys,
                        canEditFees = canCollectForCurrentStudent,
                        onClearTicked = { tickedCellKeys.clear() },
                        onToggleCell = { c ->
                            if (c.cellKey in tickedCellKeys) tickedCellKeys.remove(c.cellKey)
                            else tickedCellKeys.add(c.cellKey)
                        }
                    )
                }

                // 4. Optional Items Catalogue & Custom "Other Charges"
                if (canCollectForCurrentStudent) {
                    item {
                        OptionalItemsAndCustomChargesSection(
                            currentStudentClassName = currentStudent.className,
                            structure = structure,
                            selectedOptionalItems = selectedOptionalItems,
                            customCharges = customCharges,
                            customChargeName = customChargeName,
                            onCustomChargeNameChange = { customChargeName = it },
                            customChargeAmountText = customChargeAmountText,
                            onCustomChargeAmountTextChange = { customChargeAmountText = it },
                            customChargeMonth = customChargeMonth,
                            onCustomChargeMonthChange = { customChargeMonth = it },
                            customChargeAddToCatalogue = customChargeAddToCatalogue,
                            onCustomChargeAddToCatalogueChange = { customChargeAddToCatalogue = it }
                        )
                    }
                }

                if (policyEffective && feePolicy.lateFinePolicy.enabled && canCollectForCurrentStudent &&
                    ((policyCalc?.lateFineComputedRupees ?: 0) > 0 || waiveLateFine)
                ) {
                    item {
                        val canWaive = (feePolicy.lateFinePolicy.waivableByOwnerOrAdmin && uiState.isAdmin) ||
                            feePolicy.lateFinePolicy.allowFeeEditorWaive
                        LateFineSummaryAndWaiveCard(
                            policy = feePolicy,
                            lateFineComputedRupees = policyCalc?.lateFineComputedRupees ?: 0,
                            lateFineWaived = waiveLateFine,
                            waiveReason = lateFineWaiveReason,
                            canUserWaive = canWaive,
                            isHindi = uiState.phase10HindiLabels,
                            onRequestWaiveDialog = { showLateFineWaiveDialog = true },
                            onClearWaive = {
                                waiveLateFine = false
                                lateFineWaiveReason = ""
                            }
                        )
                    }
                }

                // 5. Concession & Payment Checkout Card
                if (canCollectForCurrentStudent) {
                    item {
                        ConcessionAndCheckoutCard(
                            structure = structure,
                            draftResult = draftResult,
                            isAdmin = uiState.isAdmin,
                            currentMemberName = uiState.currentMember?.name,
                            hasSelection = tickedCellKeys.isNotEmpty() ||
                                selectedOneTimeStatuses.isNotEmpty() ||
                                selectedOptionalItems.isNotEmpty() ||
                                customCharges.isNotEmpty(),
                            belowZeroWarnings = belowZeroWarnings,
                            allowBelowZeroStockOverride = allowBelowZeroStockOverride,
                            onAllowBelowZeroStockOverrideChange = { allowBelowZeroStockOverride = it },
                            concessionMode = concessionMode,
                            onConcessionModeChange = { concessionMode = it },
                            concessionInputText = concessionInputText,
                            onConcessionInputTextChange = { concessionInputText = it },
                            concessionTargetLineId = concessionTargetLineId,
                            onConcessionTargetLineIdChange = { concessionTargetLineId = it },
                            concessionRemark = concessionRemark,
                            onConcessionRemarkChange = { concessionRemark = it },
                            adminApprovalConfirmed = adminApprovalConfirmed,
                            onAdminApprovalConfirmedChange = { adminApprovalConfirmed = it },
                            partialPaymentCustomEnabled = partialPaymentCustomEnabled,
                            onPartialPaymentCustomEnabledChange = { partialPaymentCustomEnabled = it },
                            customAmountPaidText = customAmountPaidText,
                            onCustomAmountPaidTextChange = { customAmountPaidText = it },
                            paymentMode = paymentMode,
                            onPaymentModeChange = { paymentMode = it },
                            paymentModeRef = paymentModeRef,
                            onPaymentModeRefChange = { paymentModeRef = it },
                            receiptNote = receiptNote,
                            onReceiptNoteChange = { receiptNote = it },
                            policyCalculation = policyCalc,
                            isHindi = uiState.phase10HindiLabels,
                            onOpenUpiQrDialog = if (launchFlags.upiSlipQrEnabled) {
                                { showUpiQrDialog = true }
                            } else {
                                null
                            }
                        )
                    }
                }

                // 6. Student Account Receipts History (Issued & Cancelled) — always readable
                item {
                    StudentReceiptsHistoryCard(
                        currentStudent = currentStudent,
                        account = account,
                        session = session,
                        schoolName = uiState.activeSchool.name,
                        feeReceiptTemplate = structure.messageTemplates.feeReceiptTemplate,
                        canEditFees = canCollectForCurrentStudent,
                        onGenerateFeeReceiptPdf = onGenerateFeeReceiptPdf,
                        onEmitMessage = onEmitMessage,
                        onQueueWhatsAppPrompt = { pendingWhatsAppSentPrompt = it },
                        onCancelReceiptClick = { cancelingReceiptTarget = it },
                        onShareWhatsApp = onShareWhatsApp,
                        isHindi = uiState.phase10HindiLabels,
                        onPreviewReceipt = { previewReceiptTarget = it }
                    )
                }
            }
        }

        // Sticky Glass Action Bar for Collect Fees checkout
        if (currentStudent != null && account != null && canCollectForCurrentStudent) {
            val isDraftValid = draftResult != null &&
                draftResult.validationError == null &&
                draftResult.draftLines.isNotEmpty()
            val stockGatePassed = belowZeroWarnings.isEmpty() || (uiState.isAdmin && allowBelowZeroStockOverride)
            val approvalOk = !((draftResult?.requiresAdminApprovalForConcession == true) && !(uiState.isAdmin && adminApprovalConfirmed))

            StickyGlassActionBar(
                summaryText = if (isDraftValid) {
                    if (concAmt > 0) {
                        p10Label(
                            uiState.phase10HindiLabels,
                            "शुद्ध देय (छूट ${formatIndianRupees(concAmt)})",
                            "Net Payable (Conc. ${formatIndianRupees(concAmt)})"
                        )
                    } else {
                        val itemCount = draftResult?.draftLines?.size ?: 0
                        p10Label(
                            uiState.phase10HindiLabels,
                            "शुद्ध देय ($itemCount मद)",
                            "Net Payable ($itemCount items)"
                        )
                    }
                } else {
                    p10Label(
                        uiState.phase10HindiLabels,
                        "शुल्क लेने के लिए ऊपर मद चुनें",
                        "Tick fee items above to collect"
                    )
                },
                summaryValue = formatIndianRupees(netPayable)
            ) {
                GlassButton(
                    text = p10Label(
                        uiState.phase10HindiLabels,
                        "सहेजें व रसीद जारी करें (${formatIndianRupees(paidAmt)})",
                        "Save & Issue Receipt (${formatIndianRupees(paidAmt)})"
                    ),
                    leadingIcon = Icons.Default.ReceiptLong,
                    enabled = isDraftValid && stockGatePassed && approvalOk,
                    onClick = {
                        val draft = draftResult ?: return@GlassButton
                        val effectiveConcessionMode = if (concessionMode == ConcessionMode.NONE && draft.concessionAmount > 0) {
                            ConcessionMode.RUPEES
                        } else {
                            concessionMode
                        }
                        val effectiveConcessionInput = if (concessionMode == ConcessionMode.NONE && draft.concessionAmount > 0) {
                            draft.concessionAmount.toDouble()
                        } else {
                            concessionInputText.toDoubleOrNull() ?: 0.0
                        }
                        val effectiveRemark = if (draft.concessionAmount > 0 && concessionRemark.trim().isEmpty()) {
                            listOfNotNull(
                                if ((policyCalc?.siblingDiscountTotalRupees ?: 0) > 0) "Sibling discount" else null,
                                policyCalc?.appliedConcessionType?.name?.takeIf {
                                    it.isNotBlank() && (policyCalc.scholarshipConcessionTotalRupees > 0)
                                }
                            ).joinToString(" + ").ifBlank { "School fee policy discount" }
                        } else {
                            concessionRemark
                        }
                        val adminUid = when {
                            draft.requiresAdminApprovalForConcession && uiState.isAdmin && adminApprovalConfirmed ->
                                uiState.currentMember?.uid ?: currentUserId
                            draft.concessionAmount > 0 && (policyCalc?.combinedAutoDiscountPaise ?: 0L) > 0L && policyApprovedByOwner ->
                                policyUpdatedByOwnerMember?.let { it.uid.ifBlank { it.id } }
                                    ?: if (uiState.isOwner) (uiState.currentMember?.uid ?: currentUserId) else ""
                            else -> ""
                        }
                        val effectiveAdminName = if (adminUid.isNotBlank()) {
                            concessionApprovedByAdminName.ifBlank {
                                policyUpdatedByOwnerMember?.name.orEmpty().ifBlank { "Owner" }
                            }
                        } else {
                            concessionApprovedByAdminName
                        }
                        val combinedNote = listOfNotNull(
                            paymentModeRef.trim().takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                            receiptNote.trim().takeIf { it.isNotBlank() }
                        ).joinToString(" | ")
                        val concScope = if (concessionTargetLineId.isBlank()) {
                            ConcessionScope.WHOLE_RECEIPT
                        } else {
                            ConcessionScope.SINGLE_LINE
                        }
                        val isHi = uiState.phase10HindiLabels
                        val handleCallback: (Boolean, String?, FeeReceiptRecord?) -> Unit = { ok, err, issuedReceipt ->
                            if (ok && issuedReceipt != null) {
                                tickedCellKeys.clear()
                                selectedOneTimeHeadIds.clear()
                                selectedOptionalItems.clear()
                                customCharges.clear()
                                waiveLateFine = false
                                lateFineWaiveReason = ""
                                concessionMode = ConcessionMode.NONE
                                concessionInputText = ""
                                concessionRemark = ""
                                partialPaymentCustomEnabled = false
                                customAmountPaidText = ""
                                paymentModeRef = ""
                                receiptNote = ""
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                appFeedback?.showSuccess(
                                    if (isHi) {
                                        "रसीद ${issuedReceipt.receiptNumber} सफलतापूर्वक जारी हुई।"
                                    } else {
                                        "Fee receipt ${issuedReceipt.receiptNumber} saved."
                                    }
                                )
                                onGenerateFeeReceiptPdf(issuedReceipt)
                            } else if (!err.isNullOrBlank()) {
                                if (appFeedback != null) {
                                    appFeedback.showError(err)
                                } else {
                                    onEmitMessage(err)
                                }
                            }
                        }
                        val policyAction = onIssueFeeReceiptWithPolicy
                        if (policyAction != null) {
                            policyAction(
                                currentStudent,
                                draft,
                                effectiveConcessionMode,
                                concScope,
                                concessionTargetLineId,
                                effectiveConcessionInput,
                                effectiveRemark,
                                concessionGivenByName,
                                adminUid,
                                effectiveAdminName,
                                paymentMode,
                                combinedNote,
                                customCharges.toList(),
                                policyDraftResult?.policySnapshot,
                                handleCallback
                            )
                        } else {
                            onIssueFeeReceipt(
                                currentStudent,
                                draft,
                                effectiveConcessionMode,
                                concScope,
                                concessionTargetLineId,
                                effectiveConcessionInput,
                                effectiveRemark,
                                concessionGivenByName,
                                adminUid,
                                effectiveAdminName,
                                paymentMode,
                                combinedNote,
                                customCharges.toList(),
                                handleCallback
                            )
                        }
                    },
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("fee_issue_receipt_button")
                )
            }
        }
    }

    if (showLateFineWaiveDialog) {
        LateFineWaiveReasonDialog(
            fineRupees = policyCalc?.lateFineComputedRupees ?: 0,
            initialReason = lateFineWaiveReason,
            isHindi = uiState.phase10HindiLabels,
            onConfirmWaive = { reason ->
                waiveLateFine = true
                lateFineWaiveReason = reason
                showLateFineWaiveDialog = false
            },
            onDismiss = { showLateFineWaiveDialog = false }
        )
    }

    val activePreviewReceipt = previewReceiptTarget
    if (activePreviewReceipt != null) {
        FeeReceiptPreviewBottomSheet(
            receipt = activePreviewReceipt,
            schoolName = uiState.activeSchool.name,
            isHindi = uiState.phase10HindiLabels,
            orgId = uiState.activeOrgId,
            onPrintPdf = { onGenerateFeeReceiptPdf(activePreviewReceipt) },
            onDismiss = { previewReceiptTarget = null }
        )
    }

    // Cancel Receipt Mandatory Reason Dialog
    val activeCancelingReceipt = cancelingReceiptTarget
    if (activeCancelingReceipt != null) {
        CancelFeeReceiptDialog(
            target = activeCancelingReceipt,
            onDismiss = { cancelingReceiptTarget = null },
            onConfirmCancel = onCancelFeeReceipt,
            isHindi = uiState.phase10HindiLabels
        )
    }

    // Post-WhatsApp "Sent?" Confirmation Dialog
    val activeWhatsAppPrompt = pendingWhatsAppSentPrompt
    if (activeWhatsAppPrompt != null && currentStudent != null) {
        val (e164, msgType, msgBody) = activeWhatsAppPrompt
        val stuDocId = uiState.studentDocIdFor(currentStudent.id)
        val guardian = currentStudent.fatherName.ifBlank { currentStudent.motherName }.ifBlank { "Guardian" }
        FeeWhatsAppSentDialog(
            studentName = currentStudent.name,
            e164 = e164,
            msgTypeLabel = msgType.label,
            onDismiss = { pendingWhatsAppSentPrompt = null },
            isHindi = uiState.phase10HindiLabels,
            onConfirmSent = {
                if (stuDocId.isNotBlank()) {
                    onMarkFeeQueueMessageSent(
                        schoolDocId,
                        stuDocId,
                        currentStudent.name,
                        currentStudent.className,
                        currentStudent.section,
                        guardian,
                        e164,
                        msgType,
                        "${msgType.wireValue}_${LeaveSubDateUtils.todayIso()}",
                        msgBody
                    )
                }
                pendingWhatsAppSentPrompt = null
            }
        )
    }

    if (showUpiQrDialog && launchFlags.upiSlipQrEnabled) {
        val amountForQr = if (partialPaymentCustomEnabled) {
            customAmountPaidText.toIntOrNull() ?: netPayable
        } else {
            netPayable.takeIf { it > 0 } ?: (account?.totalRemainingDue ?: 0)
        }
        SchoolUpiPaymentDialog(
            orgId = uiState.activeOrg?.id.orEmpty(),
            schoolDocId = schoolDocId,
            schoolName = uiState.activeSchool.name,
            offlinePrefs = offlinePrefs,
            studentName = currentStudent?.name.orEmpty(),
            studentAdmNo = currentStudent?.admNo.orEmpty(),
            amountRupees = amountForQr,
            canConfigureUpi = uiState.isOwner || uiState.isAdmin || canEditFees,
            isHindi = uiState.phase10HindiLabels,
            onDismiss = { showUpiQrDialog = false }
        )
    }
}
