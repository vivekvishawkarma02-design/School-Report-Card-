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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.example.domain.FeeReceiptRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.domain.SelectedOptionalSaleDraft
import com.example.domain.StockEngine
import com.example.domain.StudentLifecycle
import com.example.domain.StudentRegisterEngine
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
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
        onShareWhatsApp = { waController.share(it) }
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
    onShareWhatsApp: ((WhatsAppShareRequest) -> Unit)? = null
) {
    val spacing = AppTheme.spacing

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

    val filteredPickerStudents = remember(schoolStudents, searchQuery, selectedClassChip, showLeftStudents, tcIndex, schoolDocId, preselectedStudent?.id) {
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
        }.take(30)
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

    // Selection states for Collect Fees
    val tickedCellKeys = remember(currentStudent?.id) { mutableStateListOf<String>() }
    val selectedOptionalItems = remember(currentStudent?.id) { mutableStateListOf<SelectedOptionalSaleDraft>() }
    val customCharges = remember(currentStudent?.id) { mutableStateListOf<CustomFeeChargeDraft>() }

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
    var pendingWhatsAppSentPrompt by remember { mutableStateOf<Triple<String, FeeMessageType, String>?>(null) }

    val draftResult = remember(
        account,
        tickedCellKeys.toList(),
        selectedOptionalItems.toList(),
        customCharges.toList(),
        concessionMode,
        concessionInputText,
        concessionTargetLineId,
        concessionRemark,
        partialPaymentCustomEnabled,
        customAmountPaidText,
        structure.maxConcessionPercentWithoutAdminApproval,
        uiState.accessProfile,
        uiState.isAdmin,
        adminApprovalConfirmed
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
            FeeCollectionEngine.computePaymentDraft(
                selectedGridCells = selectedCells,
                selectedOptionalItems = selectedOptionalItems.toList(),
                customCharges = customCharges.toList(),
                concessionMode = concessionMode,
                concessionScope = scope,
                concessionTargetLineId = concessionTargetLineId,
                concessionInputValue = concessionInputText.toDoubleOrNull() ?: 0.0,
                concessionRemark = concessionRemark,
                amountPaidInput = customAmt,
                maxConcessionPercentWithoutAdmin = structure.maxConcessionPercentWithoutAdminApproval,
                actorMember = uiState.accessProfile,
                hasExplicitAdminApproval = uiState.isAdmin && adminApprovalConfirmed
            )
        }
    }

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
                .fillMaxWidth(),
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
                        text = "Select Student to Collect Fees",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                    GlassTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "Search Student",
                        placeholder = "Name, admission no., or mobile…",
                        leadingIcon = Icons.Default.Search,
                        trailingIcon = if (searchQuery.isNotBlank()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        } else null,
                        modifier = Modifier.testTag("fee_collect_student_search")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassChip(
                            label = "All Classes",
                            selected = selectedClassChip == null,
                            onClick = { selectedClassChip = null }
                        )
                        if (leftStudentCount > 0) {
                            GlassChip(
                                label = if (uiState.phase10HindiLabels) {
                                    "छोड़े / TC ($leftStudentCount)"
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
                            val suffix = if (stInactive) " [Left/TC]" else ""
                            GlassChip(
                                label = "${st.name}$suffix (${st.className}-${st.section} • ${st.admNo})",
                                selected = isSelected,
                                onClick = { selectedStudentId = st.id },
                                modifier = Modifier.testTag("fee_student_chip_${st.admNo}")
                            )
                        }
                    }
                }
            }

            if (currentStudent == null || account == null) {
                item {
                    EmptyState(
                        title = "No Student Selected",
                        message = "Add or pick a student above to view dues and collect fees.",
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
                        certificates = uiState.schoolCertificates,
                        tcIndex = tcIndex,
                        isHindi = uiState.phase10HindiLabels,
                        isStudentReadOnlyLeft = !isCurrentStudentActive,
                        onShareWhatsApp = onShareWhatsApp
                    )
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

                // 5. Concession & Payment Checkout Card
                if (canCollectForCurrentStudent) {
                    item {
                        ConcessionAndCheckoutCard(
                            structure = structure,
                            draftResult = draftResult,
                            isAdmin = uiState.isAdmin,
                            currentMemberName = uiState.currentMember?.name,
                            hasSelection = tickedCellKeys.isNotEmpty() || selectedOptionalItems.isNotEmpty() || customCharges.isNotEmpty(),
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
                            onReceiptNoteChange = { receiptNote = it }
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
                        onShareWhatsApp = onShareWhatsApp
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
                    if (concAmt > 0) "Net Payable (Conc. Rs. $concAmt)" else "Net Payable (${draftResult!!.draftLines.size} items)"
                } else {
                    "Tick fee items above to collect"
                },
                summaryValue = "Rs. $netPayable"
            ) {
                GlassButton(
                    text = "Save & Issue Receipt (Rs. $paidAmt)",
                    leadingIcon = Icons.Default.ReceiptLong,
                    enabled = isDraftValid && stockGatePassed && approvalOk,
                    onClick = {
                        val draft = draftResult ?: return@GlassButton
                        val adminUid = if (draft.requiresAdminApprovalForConcession && uiState.isAdmin && adminApprovalConfirmed) {
                            uiState.currentMember?.uid ?: currentUserId
                        } else ""
                        val combinedNote = listOfNotNull(
                            paymentModeRef.trim().takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                            receiptNote.trim().takeIf { it.isNotBlank() }
                        ).joinToString(" | ")
                        val concScope = if (concessionTargetLineId.isBlank()) {
                            ConcessionScope.WHOLE_RECEIPT
                        } else {
                            ConcessionScope.SINGLE_LINE
                        }
                        onIssueFeeReceipt(
                            currentStudent,
                            draft,
                            concessionMode,
                            concScope,
                            concessionTargetLineId,
                            concessionInputText.toDoubleOrNull() ?: 0.0,
                            concessionRemark,
                            concessionGivenByName,
                            adminUid,
                            concessionApprovedByAdminName,
                            paymentMode,
                            combinedNote,
                            customCharges.toList()
                        ) { ok, err, issuedReceipt ->
                            if (ok && issuedReceipt != null) {
                                tickedCellKeys.clear()
                                selectedOptionalItems.clear()
                                customCharges.clear()
                                concessionMode = ConcessionMode.NONE
                                concessionInputText = ""
                                concessionRemark = ""
                                partialPaymentCustomEnabled = false
                                customAmountPaidText = ""
                                paymentModeRef = ""
                                receiptNote = ""
                                onGenerateFeeReceiptPdf(issuedReceipt)
                            } else if (!err.isNullOrBlank()) {
                                onEmitMessage(err)
                            }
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

    // Cancel Receipt Mandatory Reason Dialog
    if (cancelingReceiptTarget != null) {
        CancelFeeReceiptDialog(
            target = cancelingReceiptTarget!!,
            onDismiss = { cancelingReceiptTarget = null },
            onConfirmCancel = onCancelFeeReceipt
        )
    }

    // Post-WhatsApp "Sent?" Confirmation Dialog
    if (pendingWhatsAppSentPrompt != null && currentStudent != null) {
        val (e164, msgType, msgBody) = pendingWhatsAppSentPrompt!!
        val stuDocId = uiState.studentDocIdFor(currentStudent.id)
        val guardian = currentStudent.fatherName.ifBlank { currentStudent.motherName }.ifBlank { "Guardian" }
        FeeWhatsAppSentDialog(
            studentName = currentStudent.name,
            e164 = e164,
            msgTypeLabel = msgType.label,
            onDismiss = { pendingWhatsAppSentPrompt = null },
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
}
