package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.ChildSummaryTrigger
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OrgAccessEvaluator
import com.example.domain.PaymentMode
import com.example.domain.StockCatalogEngine
import com.example.domain.StockCategory
import com.example.domain.StockFeeChargeMode
import com.example.domain.StockInLineDraft
import com.example.domain.StockIssueLineDraft
import com.example.domain.StockItem
import com.example.domain.StockMoneyFormat
import com.example.domain.StockRecipientType
import com.example.domain.StockSettings
import com.example.domain.StockSupplier
import com.example.domain.StockTakeDraftRow
import com.example.domain.StockTransactionRecord
import com.example.domain.StockTransactionType
import com.example.domain.StockTransferRecord
import com.example.domain.StockTransferStatus
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentLifecycle
import com.example.domain.StudentStockDueCharge
import com.example.util.StockAndDocumentPdfGenerator
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

// ============================================================================
// UNIVERSAL STOCK VIEWMODEL ACTIONS (RBAC + FeedbackController + Fee Links)
// Zero Toast/Snackbar/Context imports — messages flow via emitMessage/FeedbackController.
// ============================================================================

fun SchoolViewModel.saveStockCategory(
    category: StockCategory,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = category.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to edit stock categories."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (category.name.trim().isEmpty()) {
        onResult(false, "Please enter a category name.")
        return
    }
    val exists = category.id.isNotBlank() && state.stockCategories.any { it.id == category.id }
    val clean = category.copy(schoolId = schoolDocId, name = category.name.trim())
    val res = stockCatalogRepo.saveStockCategory(orgId, clean, exists)
    res.onSuccess {
        emitMessage(if (exists) "Category updated." else "Category added.")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to save category.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.applyStockQuickStartCategories(
    selectedKeys: Set<String>,
    hindi: Boolean,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to create stock categories."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val existingNames = state.stockCategories
        .filter { it.schoolId == schoolDocId }
        .map { it.name.trim().lowercase() }
        .toSet()
    val nextSortStart = (state.stockCategories.filter { it.schoolId == schoolDocId }.maxOfOrNull { it.sortOrder } ?: -1) + 1
    val toCreate = StockCatalogEngine.quickStartCategoryTemplates
        .filter { it.key in selectedKeys }
        .mapIndexedNotNull { idx, opt ->
            val label = if (hindi) "${opt.nameEn} (${opt.nameHi})" else opt.nameEn
            if (label.lowercase() in existingNames || opt.nameEn.lowercase() in existingNames) return@mapIndexedNotNull null
            StockCategory(
                schoolId = schoolDocId,
                name = opt.nameEn,
                sortOrder = nextSortStart + idx,
                active = true
            )
        }
    if (toCreate.isEmpty()) {
        emitMessage("Selected categories already exist.")
        onResult(true, null)
        return
    }
    val res = stockCatalogRepo.createStockCategoriesBatch(orgId, schoolDocId, toCreate)
    res.onSuccess { count ->
        emitMessage("Added $count stock categories.")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to add categories.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.saveStockItem(
    item: StockItem,
    openingStockQty: Int = 0,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = item.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to edit stock items."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (item.name.trim().isEmpty()) {
        onResult(false, "Please enter an item name.")
        return
    }
    if (item.trackBySize && item.variants.isEmpty()) {
        onResult(false, "Add at least one size/variant or disable size tracking.")
        return
    }
    val exists = item.id.isNotBlank() && state.stockItems.any { it.id == item.id }
    val clean = item.copy(schoolId = schoolDocId, name = item.name.trim())
    val res = stockCatalogRepo.saveStockItem(
        orgId = orgId,
        item = clean,
        existsInCloud = exists,
        openingStockQty = if (exists) 0 else openingStockQty.coerceAtLeast(0),
        session = state.filter.session,
        dateIso = LeaveSubDateUtils.todayIso()
    )
    res.onSuccess {
        emitMessage(if (exists) "Item updated." else "Item added.")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to save stock item.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.saveStockSupplier(
    supplier: StockSupplier,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = supplier.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to manage suppliers."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (supplier.name.trim().isEmpty()) {
        onResult(false, "Please enter a supplier name.")
        return
    }
    val exists = supplier.id.isNotBlank() && state.stockSuppliers.any { it.id == supplier.id }
    val res = stockCatalogRepo.saveStockSupplier(orgId, supplier.copy(schoolId = schoolDocId), exists)
    res.onSuccess {
        emitMessage(if (exists) "Supplier updated." else "Supplier added.")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to save supplier.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.saveStockSettings(
    updated: StockSettings,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = updated.schoolId.ifBlank { state.activeSchoolDocId }
    val current = state.stockSettingsForSchool(schoolDocId)
    val changingNegativeFlag = current.allowNegativeStock != updated.allowNegativeStock
    if (changingNegativeFlag && !OrgAccessEvaluator.canEditModule(state.accessProfile, AppModule.SETTINGS)) {
        val msg = "Changing negative-stock policy requires Settings edit permission."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId) &&
        !OrgAccessEvaluator.canEditModule(state.accessProfile, AppModule.SETTINGS)
    ) {
        val msg = "You do not have permission to edit stock settings."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val exists = state.stockSettingsList.any { it.schoolId == schoolDocId }
    val res = stockCatalogRepo.saveStockSettings(orgId, updated.copy(schoolId = schoolDocId), exists)
    res.onSuccess {
        emitMessage("Stock settings saved.")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to save stock settings.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.recordMultiLineStockIn(
    lines: List<StockInLineDraft>,
    supplierId: String,
    supplierName: String,
    invoiceNo: String,
    dateIso: String,
    note: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to record stock purchases."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val validLines = lines.filter { it.quantity > 0 && it.itemId.isNotBlank() }
    if (validLines.isEmpty()) {
        onResult(false, "Add at least one item with quantity > 0.")
        return
    }
    val batchId = "sbin_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val txs = validLines.mapIndexed { idx, line ->
        val totalCostPaise = line.quantity.toLong() * line.unitCostPaise.coerceAtLeast(0L)
        StockTransactionRecord(
            id = "",
            schoolId = schoolDocId,
            session = state.filter.session,
            itemId = line.itemId,
            itemName = line.itemName,
            txType = StockTransactionType.STOCK_IN,
            dateIso = dateIso.ifBlank { LeaveSubDateUtils.todayIso() },
            quantityDelta = line.quantity,
            unitCostRs = StockMoneyFormat.paiseToWholeRupees(line.unitCostPaise),
            totalCostRs = StockMoneyFormat.paiseToWholeRupees(totalCostPaise),
            supplier = supplierName.trim(),
            reason = note.trim().ifBlank { "Stock purchase" },
            variantKey = line.variantKey,
            variantLabel = line.variantLabel,
            unitCostPaise = line.unitCostPaise,
            totalCostPaise = totalCostPaise,
            batchId = batchId,
            supplierId = supplierId,
            invoiceNo = invoiceNo.trim(),
            note = note.trim(),
            clientRequestId = "${batchId}_$idx"
        )
    }
    val res = stockCatalogRepo.recordTransactionsBatch(
        orgId = orgId,
        transactions = txs,
        auditAction = "STOCK_IN_BATCH",
        auditSummary = "Stock-In (${txs.size} lines, total qty +${txs.sumOf { it.quantityDelta }})"
    )
    res.onSuccess {
        emitMessage("Recorded Stock-In (${txs.size} item lines).")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to save Stock-In.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.recordStockIssueOrSale(
    recipientType: StockRecipientType,
    student: StudentEntity?,
    staffId: String,
    classKey: String,
    recipientName: String,
    lines: List<StockIssueLineDraft>,
    feeChargeMode: StockFeeChargeMode,
    paymentMode: PaymentMode,
    dateIso: String,
    note: String,
    onResult: (Boolean, String?, FeeReceiptRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to issue or sell stock."
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }
    if (recipientType == StockRecipientType.STUDENT) {
        if (student == null) {
            onResult(false, "Please select a student.", null)
            return
        }
        val activeCheck = StockCatalogEngine.validateStudentCanReceiveStock(student)
        if (activeCheck != null) {
            emitMessage(activeCheck.messageEn)
            onResult(false, activeCheck.messageEn, null)
            return
        }
    }
    if (feeChargeMode == StockFeeChargeMode.COLLECT_NOW &&
        !FeeAccessEvaluator.canEditFees(state.accessProfile, schoolDocId)
    ) {
        val msg = "Collecting payment now requires Fees edit permission."
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }

    val summaries = state.unifiedStockSummariesForSchool(schoolDocId, state.filter.session)
    val settings = state.stockSettingsForSchool(schoolDocId)
    val issues = StockCatalogEngine.validateIssueLines(
        lines = lines,
        summaries = summaries,
        allowNegativeStock = settings.allowNegativeStock
    )
    if (issues.isNotEmpty()) {
        val msg = issues.first().messageEn
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }

    val effectiveDate = dateIso.ifBlank { LeaveSubDateUtils.todayIso() }
    val batchId = "siss_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val txType = if (feeChargeMode == StockFeeChargeMode.COLLECT_NOW || feeChargeMode == StockFeeChargeMode.ADD_TO_FEE_DUES) {
        StockTransactionType.SALE
    } else {
        StockTransactionType.ISSUE
    }
    val studentDocId = student?.let { state.studentDocIdFor(it.id) }.orEmpty()
    val resolvedName = when (recipientType) {
        StockRecipientType.STUDENT -> student?.name.orEmpty()
        StockRecipientType.CLASS_SECTION -> classKey
        else -> recipientName.trim()
    }

    val txs = lines.mapIndexed { idx, line ->
        val totalPaise = line.lineTotalPaise
        val txId = "stx_${System.currentTimeMillis()}_${idx}_${UUID.randomUUID().toString().take(6)}"
        StockTransactionRecord(
            id = txId,
            schoolId = schoolDocId,
            session = state.filter.session,
            itemId = line.itemId,
            itemName = line.itemName,
            txType = txType,
            dateIso = effectiveDate,
            quantityDelta = -line.quantity,
            reason = note.trim().ifBlank { "${txType.englishLabel} to $resolvedName" },
            variantKey = line.variantKey,
            variantLabel = line.variantLabel,
            recipientType = recipientType,
            studentId = studentDocId,
            staffId = if (recipientType == StockRecipientType.STAFF) staffId else "",
            classKey = if (recipientType == StockRecipientType.CLASS_SECTION) classKey else student?.className.orEmpty(),
            recipientName = resolvedName,
            unitPricePaise = line.unitPricePaise,
            totalPaise = totalPaise,
            feeChargeMode = if (recipientType == StockRecipientType.STUDENT) feeChargeMode else StockFeeChargeMode.FREE,
            feeHeadId = line.feeHeadId,
            batchId = batchId,
            note = note.trim(),
            clientRequestId = "${batchId}_$idx"
        )
    }

    if (recipientType != StockRecipientType.STUDENT || feeChargeMode == StockFeeChargeMode.FREE) {
        val res = stockCatalogRepo.recordTransactionsBatch(
            orgId = orgId,
            transactions = txs,
            auditAction = "STOCK_ISSUED",
            auditSummary = "Issued ${txs.size} stock lines to $resolvedName"
        )
        res.onSuccess {
            emitMessage("Stock issued to $resolvedName.")
            onResult(true, null, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Unable to issue stock.")
            emitMessage(msg)
            onResult(false, msg, null)
        }
        return
    }

    // Student fee-linked issue (ADD_TO_FEE_DUES or COLLECT_NOW)
    val safeStudent = student ?: run {
        emitMessage("Please select a student before charging fees.")
        onResult(false, "Please select a student before charging fees.", null)
        return
    }
    val existingOverride = state.effectivePhase11FeeOverrides.firstOrNull {
        it.schoolId == schoolDocId &&
            it.session.equals(state.filter.session, ignoreCase = true) &&
            it.studentId == studentDocId
    }
    var updatedOverride: StudentFeeOverride? = null
    var receiptToIssue: FeeReceiptRecord? = null

    if (feeChargeMode == StockFeeChargeMode.ADD_TO_FEE_DUES) {
        val newCharges = lines.mapIndexedNotNull { idx, line ->
            val amtRs = StockMoneyFormat.paiseToWholeRupees(line.lineTotalPaise)
            if (amtRs <= 0) return@mapIndexedNotNull null
            StudentStockDueCharge(
                chargeId = "sc_${System.currentTimeMillis().toString().takeLast(6)}_$idx",
                itemId = line.itemId,
                itemName = line.itemName,
                variantLabel = line.variantLabel,
                quantity = line.quantity,
                amountRs = amtRs,
                dateIso = effectiveDate,
                stockTxId = txs[idx].id
            )
        }
        val base = existingOverride ?: StudentFeeOverride(
            id = StudentFeeOverride.makeDocId(schoolDocId, state.filter.session, studentDocId),
            schoolId = schoolDocId,
            session = state.filter.session,
            studentId = studentDocId,
            studentName = safeStudent.name,
            remark = "Stock charges added to fee dues"
        )
        updatedOverride = base.copy(
            studentName = safeStudent.name,
            stockDueCharges = (base.stockDueCharges + newCharges).takeLast(40),
            remark = base.remark.ifBlank { "Stock charges added to fee dues" }
        )
    } else if (feeChargeMode == StockFeeChargeMode.COLLECT_NOW) {
        val totalRs = lines.sumOf { StockMoneyFormat.paiseToWholeRupees(it.lineTotalPaise) }
        if (totalRs <= 0) {
            onResult(false, "Sale total must be greater than ${com.example.ui.design.formatIndianRupees(0)} for Collect Now.", null)
            return
        }
        val uid = state.currentMember?.uid ?: currentUserId
        val uname = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Stock Clerk"
        val deviceNode = offlinePrefs.getOrCreateDeviceNodeCode(currentUserId)
        val existingReceiptsForSchoolSession = state.feeReceiptsForSchoolSession(schoolDocId, state.filter.session)
        val maxObservedSeq = FeeCollectionEngine.maxObservedSequenceForNode(deviceNode, existingReceiptsForSchoolSession)
        val nextSeq = offlinePrefs.reserveNextReceiptSequence(
            orgId = orgId,
            schoolId = schoolDocId,
            session = state.filter.session,
            deviceNodeCode = deviceNode,
            existingReceiptsMaxSeq = maxObservedSeq
        )
        val receiptNo = FeeCollectionEngine.formatReceiptNumber(state.filter.session, deviceNode, nextSeq)
        val monthCode = currentSessionMonthCode()
        val receiptLines = lines.mapIndexed { idx, line ->
            val lineRs = StockMoneyFormat.paiseToWholeRupees(line.lineTotalPaise)
            val label = buildString {
                append(line.itemName)
                if (line.variantLabel.isNotBlank()) append(" (${line.variantLabel})")
            }
            FeeReceiptLineItem(
                lineId = "opt_${line.itemId}_${idx}",
                lineType = FeeLineItemType.OPTIONAL_ITEM,
                monthCode = monthCode,
                headKey = "OPTIONAL_${line.itemId}",
                title = label,
                quantity = line.quantity.coerceAtLeast(1),
                unitPrice = StockMoneyFormat.paiseToWholeRupees(line.unitPricePaise),
                lineGrossAmount = lineRs,
                concessionAllocated = 0,
                netPayableOnLine = lineRs,
                paidAllocated = lineRs,
                balanceDueAfterLine = 0,
                catalogueItemId = line.itemId,
                saveToCatalogue = false
            )
        }
        receiptToIssue = FeeReceiptRecord(
            id = FeeReceiptRecord.makeDocId(schoolDocId, state.filter.session, receiptNo),
            schoolId = schoolDocId,
            session = state.filter.session,
            receiptNumber = receiptNo,
            deviceNodeCode = deviceNode,
            sequenceNo = nextSeq,
            receiptDateIso = effectiveDate,
            studentId = studentDocId,
            studentName = safeStudent.name,
            studentAdmNo = safeStudent.admNo,
            fatherName = safeStudent.fatherName.ifBlank { safeStudent.motherName },
            className = safeStudent.className,
            section = safeStudent.section.uppercase().ifBlank { "A" },
            rollNo = safeStudent.rollNo.coerceAtLeast(1),
            lineItems = receiptLines,
            totalBeforeConcession = totalRs,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 0,
            netPayableAmount = totalRs,
            amountPaid = totalRs,
            balanceDueOnReceipt = 0,
            paymentMode = paymentMode,
            paymentNote = note.trim().ifBlank { "Stock sale" },
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = uid,
            receivedByName = uname,
            issuedAtMs = System.currentTimeMillis()
        )
    }

    val res = stockCatalogRepo.recordStudentStockIssueWithFeeLink(
        orgId = orgId,
        transactions = txs,
        feeChargeMode = feeChargeMode,
        updatedOverride = updatedOverride,
        overrideExistsInCloud = existingOverride != null,
        receiptToIssue = receiptToIssue,
        auditSummary = "Stock ${feeChargeMode.labelEn} for ${safeStudent.name} (${lines.size} items)"
    )
    res.onSuccess { (_, issuedReceipt) ->
        scheduleChildSummarySyncForStudent(
            student = safeStudent,
            studentDocId = studentDocId,
            schoolDocId = schoolDocId,
            trigger = ChildSummaryTrigger.FEES
        )
        val msg = when {
            issuedReceipt != null -> "Stock sold & Receipt ${issuedReceipt.receiptNumber} issued (${com.example.ui.design.formatIndianRupees(issuedReceipt.amountPaid)})."
            feeChargeMode == StockFeeChargeMode.ADD_TO_FEE_DUES -> "Stock issued & added to ${safeStudent.name}'s fee dues."
            else -> "Stock issued to ${safeStudent.name}."
        }
        emitMessage(msg)
        onResult(true, null, issuedReceipt)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to complete stock issue.")
        emitMessage(msg)
        onResult(false, msg, null)
    }
}

fun SchoolViewModel.recordStockReturnOrDamage(
    txType: StockTransactionType,
    itemId: String,
    itemName: String,
    variantKey: String,
    variantLabel: String,
    quantity: Int,
    reason: String,
    student: StudentEntity? = null,
    dateIso: String = LeaveSubDateUtils.todayIso(),
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to edit stock."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (quantity <= 0) {
        onResult(false, "Quantity must be greater than 0.")
        return
    }
    if (txType.requiresReason && reason.trim().isEmpty()) {
        onResult(false, "Please enter a reason.")
        return
    }
    val delta = if (txType == StockTransactionType.RETURN) quantity else -quantity
    if (delta < 0) {
        val summaries = state.unifiedStockSummariesForSchool(schoolDocId, state.filter.session)
        val settings = state.stockSettingsForSchool(schoolDocId)
        val issues = StockCatalogEngine.validateIssueLines(
            lines = listOf(StockIssueLineDraft(itemId, itemName, variantKey, variantLabel, quantity, 0L)),
            summaries = summaries,
            allowNegativeStock = settings.allowNegativeStock
        )
        if (issues.isNotEmpty()) {
            emitMessage(issues.first().messageEn)
            onResult(false, issues.first().messageEn)
            return
        }
    }
    val tx = StockTransactionRecord(
        id = "",
        schoolId = schoolDocId,
        session = state.filter.session,
        itemId = itemId,
        itemName = itemName,
        txType = txType,
        dateIso = dateIso,
        quantityDelta = delta,
        reason = reason.trim().ifBlank { txType.englishLabel },
        variantKey = variantKey,
        variantLabel = variantLabel,
        recipientType = if (student != null) StockRecipientType.STUDENT else StockRecipientType.NONE,
        studentId = student?.let { state.studentDocIdFor(it.id) }.orEmpty(),
        recipientName = student?.name.orEmpty()
    )
    val res = stockCatalogRepo.recordTransactionsBatch(
        orgId = orgId,
        transactions = listOf(tx),
        auditAction = "STOCK_${txType.wireValue}",
        auditSummary = "${txType.englishLabel}: $itemName (${if (delta > 0) "+$delta" else "$delta"})"
    )
    res.onSuccess {
        emitMessage("${txType.englishLabel} recorded.")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to record transaction.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.submitStockTakeVariances(
    rows: List<StockTakeDraftRow>,
    reason: String,
    dateIso: String = LeaveSubDateUtils.todayIso(),
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditStock(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission to record a stock-take."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val batchId = "stake_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val txs = StockCatalogEngine.buildStockTakeTransactions(
        schoolId = schoolDocId,
        session = state.filter.session,
        dateIso = dateIso,
        rows = rows,
        reason = reason.trim().ifBlank { "Physical stock-take count" },
        batchId = batchId
    )
    if (txs.isEmpty()) {
        emitMessage("No stock variances to record — all counts match system balances.")
        onResult(true, null)
        return
    }
    val res = stockCatalogRepo.recordTransactionsBatch(
        orgId = orgId,
        transactions = txs,
        auditAction = "STOCK_TAKE_POSTED",
        auditSummary = "Stock-Take posted: ${txs.size} variance adjustments"
    )
    res.onSuccess {
        emitMessage("Stock-Take saved (${txs.size} variance adjustments).")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to save Stock-Take.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.initiateInterSchoolStockTransfer(
    fromSchoolId: String,
    toSchoolId: String,
    item: StockItem,
    variantKey: String,
    quantity: Int,
    unitCostPaise: Long,
    note: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!OrgAccessEvaluator.isOwner(state.accessProfile)) {
        val msg = "Only the Organisation Owner can transfer stock between schools."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val summaries = state.unifiedStockSummariesForSchool(fromSchoolId, state.filter.session)
    val available = summaries.firstOrNull { it.item.id == item.id }?.let { s ->
        if (variantKey.isBlank()) s.currentStock
        else s.variantBalances.firstOrNull { it.variantKey.equals(variantKey, ignoreCase = true) }?.currentQty ?: 0
    } ?: 0
    val issue = StockCatalogEngine.validateTransferRequest(
        fromSchoolId = fromSchoolId,
        toSchoolId = toSchoolId,
        quantity = quantity,
        availableQty = available,
        allowNegativeStock = state.stockSettingsForSchool(fromSchoolId).allowNegativeStock
    )
    if (issue != null) {
        emitMessage(issue.messageEn)
        onResult(false, issue.messageEn)
        return
    }
    val groupId = "xgrp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val transfer = StockTransferRecord(
        fromSchoolId = fromSchoolId,
        toSchoolId = toSchoolId,
        itemId = item.id,
        itemName = item.name,
        variantKey = variantKey,
        quantity = quantity,
        unitCostPaise = unitCostPaise,
        transferGroupId = groupId,
        note = note.trim()
    )
    val res = stockCatalogRepo.createStockTransfer(orgId, transfer)
    res.onSuccess {
        emitMessage("Transfer created (Pending Acceptance).")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to create transfer.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.resolveInterSchoolStockTransfer(
    transfer: StockTransferRecord,
    accept: Boolean,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!OrgAccessEvaluator.isOwner(state.accessProfile)) {
        val msg = "Only the Organisation Owner can accept or cancel stock transfers."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (transfer.status != StockTransferStatus.PENDING) {
        onResult(false, "Transfer is already ${transfer.status.labelEn}.")
        return
    }
    var outTx: StockTransactionRecord? = null
    var inTx: StockTransactionRecord? = null
    var destItemToCreate: StockItem? = null

    if (accept) {
        val sourceItem = state.stockItems.firstOrNull { it.id == transfer.itemId }
        val existingDestItem = state.stockItems.firstOrNull {
            it.schoolId == transfer.toSchoolId && it.name.equals(transfer.itemName, ignoreCase = true)
        }
        val destItemId = existingDestItem?.id ?: StockItem.makeDocId(
            transfer.toSchoolId,
            "${transfer.itemName.take(24)}_${UUID.randomUUID().toString().take(6)}"
        )
        if (existingDestItem == null) {
            destItemToCreate = (sourceItem?.copy(
                id = destItemId,
                schoolId = transfer.toSchoolId,
                categoryId = "",
                legacyCatalogueItemId = ""
            ) ?: StockItem(
                id = destItemId,
                schoolId = transfer.toSchoolId,
                categoryId = "",
                name = transfer.itemName,
                defaultCostPaise = transfer.unitCostPaise
            ))
        }
        val (oTx, iTx) = StockCatalogEngine.buildPairedTransferTransactions(
            transfer = transfer,
            destinationItemId = destItemId,
            session = state.filter.session,
            dateIso = LeaveSubDateUtils.todayIso(),
            fromSchoolName = state.schoolNameByDocId(transfer.fromSchoolId),
            toSchoolName = state.schoolNameByDocId(transfer.toSchoolId)
        )
        outTx = oTx
        inTx = iTx
    }

    val res = stockCatalogRepo.resolveStockTransfer(
        orgId = orgId,
        transfer = transfer,
        accept = accept,
        outTx = outTx,
        inTx = inTx,
        destinationItemToCreate = destItemToCreate
    )
    res.onSuccess {
        emitMessage(if (accept) "Stock transfer accepted and posted to both schools." else "Stock transfer cancelled.")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Unable to update transfer.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.generateUniversalStockReportPdf(
    lowStockOnly: Boolean,
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val summaries = state.unifiedStockSummariesForSchool()
    val today = LeaveSubDateUtils.todayIso()
    viewModelScope.launch {
        val file = feedbackController.withLoading(
            message = if (state.phase10HindiLabels) {
                if (lowStockOnly) "कम स्टॉक PDF बन रही है…" else "स्टॉक रिपोर्ट PDF बन रही है…"
            } else {
                if (lowStockOnly) "Generating Low-Stock PDF…" else "Generating Stock Report PDF…"
            }
        ) {
            withContext(Dispatchers.IO) {
                runCatching {
                    StockAndDocumentPdfGenerator.generateUniversalStockSummaryPdf(
                        context = appContext,
                        school = state.activeSchool,
                        session = state.filter.session,
                        generatedDateIso = today,
                        summaries = summaries,
                        lowStockOnly = lowStockOnly
                    )
                }.getOrNull()
            }
        }
        if (file == null) emitMessage("Unable to generate stock PDF.")
        onReady(file)
    }
}

fun SchoolViewModel.generateUniversalStockLedgerPdf(
    filterDescription: String,
    transactions: List<StockTransactionRecord>,
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val today = LeaveSubDateUtils.todayIso()
    viewModelScope.launch {
        val file = feedbackController.withLoading(
            message = if (state.phase10HindiLabels) "स्टॉक खाता PDF बन रही है…" else "Generating Stock Ledger PDF…"
        ) {
            withContext(Dispatchers.IO) {
                runCatching {
                    StockAndDocumentPdfGenerator.generateStockLedgerPdf(
                        context = appContext,
                        school = state.activeSchool,
                        session = state.filter.session,
                        generatedDateIso = today,
                        filterDescription = filterDescription,
                        transactions = transactions
                    )
                }.getOrNull()
            }
        }
        if (file == null) emitMessage("Unable to generate stock ledger PDF.")
        onReady(file)
    }
}

fun SchoolViewModel.exportUniversalStockCsv(
    isLedger: Boolean,
    transactions: List<StockTransactionRecord> = emptyList(),
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val summaries = state.unifiedStockSummariesForSchool()
    val today = LeaveSubDateUtils.todayIso()
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val csv = if (isLedger) {
                    StockCatalogEngine.buildLedgerCsv(transactions)
                } else {
                    StockCatalogEngine.buildStockSummaryCsv(summaries)
                }
                val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                val f = File(dir, "${if (isLedger) "stock_ledger" else "stock_summary"}_${today.replace("-", "")}.csv")
                f.writeText(csv)
                f
            }.getOrNull()
        }
        if (file == null) emitMessage("Unable to export CSV.")
        onReady(file)
    }
}
