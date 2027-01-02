package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.CashBookEntryRecord
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.LeaveSubDateUtils
import com.example.domain.StudentFeeOverride
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VehicleDocExpiryStatus
import com.example.ui.design.DesignTokens
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

private enum class VehiclesTabSection(val labelEn: String, val labelHi: String) {
    ALL("All", "सभी"),
    DOCS("Vehicle Docs", "दस्तावेज़"),
    EXPENSES("Expenses", "खर्च"),
    SUMMARY("Monthly P&L", "मासिक लाभ/हानि");

    fun label(isHindi: Boolean): String = suiteUiStr(isHindi, labelHi, labelEn)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransportVehiclesTab(
    uiState: SchoolUiState,
    isHindi: Boolean,
    allRoutesForSchool: List<TransportRouteRecord>,
    studentsWithDocIds: List<Pair<String, StudentEntity>>,
    structure: FeeStructureConfig,
    overridesByStudentDocId: Map<String, StudentFeeOverride>,
    receipts: List<FeeReceiptRecord>,
    viewModel: SchoolViewModel,
    initialOpenCategoriesDialog: Boolean = false,
    onJumpConsumed: () -> Unit = {},
    onPreviewPhotoBase64: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val schoolDocId = uiState.activeSchoolDocId
    val todayIso = remember { LeaveSubDateUtils.todayIso() }
    val canEditTransport = uiState.canEditTransport
    val canLogOrModifyExpense = canEditTransport || uiState.canEditCashBook
    val transportSettings = remember(uiState.transportSettingsList, schoolDocId) {
        uiState.transportSettingsForSchool(schoolDocId)
    }
    val cashBookSettings = remember(uiState.cashBookSettingsList, schoolDocId) {
        uiState.cashBookSettingsForSchool(schoolDocId)
    }

    var activeSection by remember { mutableStateOf(VehiclesTabSection.ALL) }
    var docFilter by remember { mutableStateOf<VehicleDocExpiryStatus?>(null) }

    var showDocDialog by remember { mutableStateOf(false) }
    var editingDoc by remember { mutableStateOf<TransportVehicleDocumentRecord?>(null) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<CashBookEntryRecord?>(null) }
    var cancelingExpenseTarget by remember { mutableStateOf<CashBookEntryRecord?>(null) }
    var showCategoriesDialog by remember { mutableStateOf(initialOpenCategoriesDialog && canEditTransport) }

    LaunchedEffect(initialOpenCategoriesDialog, canEditTransport) {
        if (initialOpenCategoriesDialog) {
            if (canEditTransport) {
                showCategoriesDialog = true
            }
            onJumpConsumed()
        }
    }

    val defaultMonth = remember(structure.monthOrder) {
        val cur = currentSessionMonthCode()
        if (structure.monthOrder.any { it.equals(cur, ignoreCase = true) }) cur
        else structure.monthOrder.firstOrNull() ?: "APR"
    }
    var summaryMonthCode by remember(defaultMonth) { mutableStateOf(defaultMonth) }

    val schoolDocs = remember(uiState.transportVehicleDocuments, schoolDocId, todayIso) {
        uiState.transportVehicleDocuments
            .filter { it.schoolId == schoolDocId }
            .sortedWith(compareBy<TransportVehicleDocumentRecord> {
                when (it.statusForDate(todayIso)) {
                    VehicleDocExpiryStatus.EXPIRED -> 0
                    VehicleDocExpiryStatus.EXPIRING_SOON -> 1
                    VehicleDocExpiryStatus.VALID -> 2
                }
            }.thenBy { it.expiryDateIso })
    }
    val filteredDocs = remember(schoolDocs, docFilter, todayIso) {
        if (docFilter == null) schoolDocs else schoolDocs.filter { it.statusForDate(todayIso) == docFilter }
    }

    val schoolTransportExpenses = remember(uiState.cashBookEntries, schoolDocId) {
        uiState.cashBookEntries
            .filter { it.schoolId == schoolDocId && it.isTransportExpense }
            .sortedWith(compareByDescending<CashBookEntryRecord> { it.dateIso }.thenByDescending { it.createdAtMs })
    }

    val yearMonthIso = remember(uiState.filter.session, summaryMonthCode) {
        TransportEngine.yearMonthForSessionMonth(uiState.filter.session, summaryMonthCode)
    }

    val monthlyReport = remember(
        schoolDocId,
        uiState.activeSchool.name,
        uiState.filter.session,
        summaryMonthCode,
        yearMonthIso,
        allRoutesForSchool,
        studentsWithDocIds,
        structure,
        overridesByStudentDocId,
        receipts,
        uiState.cashBookEntries
    ) {
        TransportEngine.computeMonthlyProfitLossReport(
            schoolId = schoolDocId,
            schoolName = uiState.activeSchool.name,
            session = uiState.filter.session,
            monthCode = summaryMonthCode,
            yearMonthIso = yearMonthIso,
            routes = allRoutesForSchool,
            studentsWithDocIds = studentsWithDocIds,
            structure = structure,
            overridesByStudentDocId = overridesByStudentDocId,
            receipts = receipts,
            cashBookEntries = uiState.cashBookEntries
        )
    }

    val scrollBottomPad = rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("transport_vehicles_list"),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.lg,
            end = DesignTokens.Spacing.lg,
            top = DesignTokens.Spacing.md,
            bottom = scrollBottomPad
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                VehiclesTabSection.entries.forEach { sec ->
                    GlassChip(
                        label = sec.label(isHindi),
                        selected = activeSection == sec,
                        onClick = { activeSection = sec }
                    )
                }
            }
        }

        // SECTION 1: VEHICLE DOCUMENTS & COMPLIANCE
        if (activeSection == VehiclesTabSection.ALL || activeSection == VehiclesTabSection.DOCS) {
            item {
                val expiredCnt = schoolDocs.count { it.statusForDate(todayIso) == VehicleDocExpiryStatus.EXPIRED }
                val expiringCnt = schoolDocs.count { it.statusForDate(todayIso) == VehicleDocExpiryStatus.EXPIRING_SOON }
                val validCnt = schoolDocs.count { it.statusForDate(todayIso) == VehicleDocExpiryStatus.VALID }

                GlassCard(intensity = GlassIntensity.Regular) {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "वाहन दस्तावेज़ और वैधता", "Vehicle Documents & Compliance"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassChip(
                            label = "${p10Label(isHindi, "सभी", "All")} (${schoolDocs.size})",
                            selected = docFilter == null,
                            onClick = { docFilter = null }
                        )
                        GlassChip(
                            label = "${VehicleDocExpiryStatus.EXPIRED.label(isHindi)} ($expiredCnt)",
                            selected = docFilter == VehicleDocExpiryStatus.EXPIRED,
                            onClick = { docFilter = if (docFilter == VehicleDocExpiryStatus.EXPIRED) null else VehicleDocExpiryStatus.EXPIRED },
                            isWarning = expiredCnt > 0
                        )
                        GlassChip(
                            label = "${VehicleDocExpiryStatus.EXPIRING_SOON.label(isHindi)} ($expiringCnt)",
                            selected = docFilter == VehicleDocExpiryStatus.EXPIRING_SOON,
                            onClick = { docFilter = if (docFilter == VehicleDocExpiryStatus.EXPIRING_SOON) null else VehicleDocExpiryStatus.EXPIRING_SOON },
                            isWarning = expiringCnt > 0
                        )
                        GlassChip(
                            label = "${VehicleDocExpiryStatus.VALID.label(isHindi)} ($validCnt)",
                            selected = docFilter == VehicleDocExpiryStatus.VALID,
                            onClick = { docFilter = if (docFilter == VehicleDocExpiryStatus.VALID) null else VehicleDocExpiryStatus.VALID }
                        )
                    }
                    if (canEditTransport) {
                        GlassButton(
                            text = p10Label(isHindi, "वाहन दस्तावेज़ जोड़ें", "Add Vehicle Document"),
                            onClick = { editingDoc = null; showDocDialog = true },
                            variant = GlassButtonVariant.Primary,
                            leadingIcon = Icons.Default.Add,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transport_add_doc_button")
                        )
                    }
                }
            }

            if (filteredDocs.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई दस्तावेज़ नहीं", "No Documents"),
                        message = p10Label(isHindi, "कोई वाहन दस्तावेज़ दर्ज नहीं है।", "No vehicle documents in this filter."),
                        icon = Icons.Default.DirectionsBus
                    )
                }
            } else {
                items(filteredDocs, key = { it.id }) { doc ->
                    val status = doc.statusForDate(todayIso)
                    val daysLeft = doc.daysRemainingFrom(todayIso)
                    val linkedRoute = allRoutesForSchool.firstOrNull { it.id == doc.routeId }
                    val (bgCol, txtCol) = when (status) {
                        VehicleDocExpiryStatus.EXPIRED -> colors.negativeAmountContainer to colors.negativeAmount
                        VehicleDocExpiryStatus.EXPIRING_SOON -> colors.warningMoneyDueContainer to colors.warningMoneyDue
                        VehicleDocExpiryStatus.VALID -> colors.positiveAmountContainer to colors.positiveAmount
                    }
                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        borderOverride = BorderStroke(1.dp, txtCol.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${doc.docType.label(isHindi)} • ${doc.vehicleNumber.ifBlank { linkedRoute?.vehicleNumber ?: "-" }}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = buildString {
                                        if (linkedRoute != null) append("${linkedRoute.routeName} • ")
                                        append("${p10Label(isHindi, "समाप्ति", "Expiry")}: ${formatIstDateDdMmmYyyy(doc.expiryDateIso)}")
                                        if (doc.documentNumber.isNotBlank()) append(" • No: ${doc.documentNumber}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.sm))
                            Surface(color = bgCol, shape = RoundedCornerShape(radii.pill)) {
                                Text(
                                    text = if (daysLeft < 0) "${status.label(isHindi)} (${suiteUiFmt(isHindi, "{0} दिन पहले", "{0}d ago", -daysLeft)})"
                                    else "${status.label(isHindi)} (${daysLeft}d)",
                                    color = txtCol,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                                )
                            }
                        }
                        if (doc.note.isNotBlank()) {
                            Text(doc.note, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            if (doc.photoBase64.isNotBlank()) {
                                GlassButton(
                                    text = p10Label(isHindi, "फोटो देखें", "View Photo"),
                                    onClick = { onPreviewPhotoBase64(doc.docType.labelEn, doc.photoBase64) },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Image
                                )
                            }
                            if (canEditTransport) {
                                GlassButton(
                                    text = p10Label(isHindi, "बदलें", "Edit"),
                                    onClick = { editingDoc = doc; showDocDialog = true },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Edit
                                )
                                GlassButton(
                                    text = p10Label(isHindi, "हटाएँ", "Delete"),
                                    onClick = { viewModel.deleteTransportVehicleDocument(doc) },
                                    variant = GlassButtonVariant.Secondary,
                                    isDestructive = true,
                                    leadingIcon = Icons.Default.Delete
                                )
                            }
                        }
                    }
                }
            }
        }

        // SECTION 2: CASH BOOK LINKED TRANSPORT EXPENSES
        if (activeSection == VehiclesTabSection.ALL || activeSection == VehiclesTabSection.EXPENSES) {
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "वाहन खर्च (सीधे रोकड़ बही से जुड़े)", "Vehicle Expenses (Cash Book Linked)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "यहाँ दर्ज हर खर्च सीधे Cash Book में सेव होता है — दो बार लिखने या दोहरी गिनती की आवश्यकता नहीं।",
                            "Every entry writes once directly into Cash Book tagged with vehicle & category (zero duplicate records)."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        if (canLogOrModifyExpense) {
                            GlassButton(
                                text = p10Label(isHindi, "खर्च दर्ज करें", "Add Expense"),
                                onClick = { editingExpense = null; showExpenseDialog = true },
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier.testTag("transport_add_expense_button")
                            )
                        }
                        if (canEditTransport) {
                            GlassButton(
                                text = suiteUiFmt(isHindi, "श्रेणियाँ ({0})", "Categories ({0})", transportSettings.expenseCategories.size),
                                onClick = { showCategoriesDialog = true },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Category
                            )
                        }
                    }
                }
            }

            if (schoolTransportExpenses.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई खर्च नहीं", "No Expenses"),
                        message = p10Label(isHindi, "अभी कोई वाहन खर्च दर्ज नहीं है।", "No transport expenses recorded yet."),
                        icon = Icons.Default.DirectionsBus
                    )
                }
            } else {
                items(schoolTransportExpenses, key = { it.id }) { exp ->
                    val routeName = allRoutesForSchool.firstOrNull { it.id == exp.transportRouteId }?.routeName
                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        tintOverride = if (exp.isCancelled) colors.negativeAmountContainer.copy(alpha = 0.45f) else null
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = (exp.transportCategory.ifBlank { exp.category }) + if (exp.isCancelled) " [CANCELLED]" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (exp.isCancelled) colors.negativeAmount else colors.textPrimary
                                )
                                Text(
                                    text = "${exp.dateIso} • ${exp.paymentMode.label}" +
                                        (routeName?.let { " • $it" }.orEmpty()) +
                                        (exp.vehicleNumber.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.sm))
                            Text(
                                text = formatIndianRupees(exp.amount),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (exp.isCancelled) colors.textSecondary else colors.negativeAmount,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (exp.note.isNotBlank()) Text(exp.note, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                        if (exp.approvedByAdminName.isNotBlank()) {
                            Text(
                                suiteUiFmt(isHindi, "मालिक द्वारा स्वीकृत: {0}", "Owner Approved: {0}", exp.approvedByAdminName),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.positiveAmount
                            )
                        }
                        if (exp.isCancelled) {
                            Text(
                                suiteUiFmt(isHindi, "रद्द करने का कारण: {0}", "Cancel Reason: {0}", exp.cancelReason),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.negativeAmount
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            if (exp.billPhotoBase64.isNotBlank()) {
                                GlassButton(
                                    text = p10Label(isHindi, "बिल फोटो", "Bill Photo"),
                                    onClick = { onPreviewPhotoBase64(suiteUiFmt(isHindi, "बिल फोटो ({0})", "Bill Photo ({0})", exp.dateIso), exp.billPhotoBase64) },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Image
                                )
                            }
                            if (canLogOrModifyExpense && !exp.isCancelled) {
                                GlassButton(
                                    text = p10Label(isHindi, "बदलें", "Edit"),
                                    onClick = { editingExpense = exp; showExpenseDialog = true },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Edit
                                )
                                GlassButton(
                                    text = p10Label(isHindi, "रद्द करें", "Cancel"),
                                    onClick = { cancelingExpenseTarget = exp },
                                    variant = GlassButtonVariant.Secondary,
                                    isDestructive = true,
                                    leadingIcon = Icons.Default.Block
                                )
                            }
                        }
                    }
                }
            }
        }

        // SECTION 3: MONTHLY INCOME VS COST & PROFIT/LOSS
        if (activeSection == VehiclesTabSection.ALL || activeSection == VehiclesTabSection.SUMMARY) {
            item {
                val netPos = monthlyReport.netProfitOrLossRs >= 0
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "मासिक आय बनाम खर्च सारांश", "Monthly Income vs Expense P&L"),
                    keyValue = if (netPos) "+${formatIndianRupees(monthlyReport.netProfitOrLossRs)}" else "-${formatIndianRupees(-monthlyReport.netProfitOrLossRs)}",
                    keyLabel = suiteUiFmt(isHindi, "शुद्ध लाभ/हानि ({0})", "Net P/L ({0})", summaryMonthCode),
                    leadingIcon = Icons.Default.DirectionsBus,
                    isWarning = !netPos,
                    keyColor = if (netPos) colors.positiveAmount else colors.negativeAmount,
                    details = listOf(
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "प्राप्त आय", "Collected"),
                            value = formatIndianRupees(monthlyReport.totalCollectedIncomeRs),
                            accentColor = colors.positiveAmount
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "खर्च", "Expenses"),
                            value = formatIndianRupees(monthlyReport.totalExpenseRs),
                            accentColor = colors.negativeAmount
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "अपेक्षित / बकाया", "Exp / Due"),
                            value = "${formatIndianRupees(monthlyReport.totalExpectedIncomeRs)} / ${formatIndianRupees(monthlyReport.totalDuesRs)}"
                        )
                    ),
                    extraContent = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            structure.monthOrder.forEach { m ->
                                GlassChip(
                                    label = m,
                                    selected = summaryMonthCode.equals(m, ignoreCase = true),
                                    onClick = { summaryMonthCode = m }
                                )
                            }
                        }
                        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                        monthlyReport.vehicleRows.forEach { row ->
                            val rowPos = row.profitOrLossRs >= 0
                            val grossBase = maxOf(row.collectedIncomeRs + row.duesRs, row.expenseRs, 1)
                            val collectedFraction = (row.collectedIncomeRs.toFloat() / grossBase.toFloat()).coerceIn(0f, 1f)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f, fill = false)
                                            .padding(end = 8.dp)
                                    ) {
                                        Text(
                                            "${row.routeName} (${row.vehicleNumber})",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            maxLines = 2
                                        )
                                        Text(
                                            "${p10Label(isHindi, "जमा", "Collected")} ${formatIndianRupees(row.collectedIncomeRs)} (${p10Label(isHindi, "बकाया", "Due")} ${formatIndianRupees(row.duesRs)}) • ${p10Label(isHindi, "खर्च", "Exp")} ${formatIndianRupees(row.expenseRs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text(
                                        text = if (rowPos) "+${formatIndianRupees(row.profitOrLossRs)}" else "-${formatIndianRupees(-row.profitOrLossRs)}",
                                        fontWeight = FontWeight.Bold,
                                        color = if (rowPos) colors.positiveAmount else colors.negativeAmount
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { collectedFraction },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = if (rowPos) colors.positiveAmount else colors.negativeAmount,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))
                        }
                        if (monthlyReport.unallocatedExpensesRs > 0) {
                            Text(
                                text = "${p10Label(isHindi, "सामान्य वाहन खर्च", "General Vehicle Expenses")}: -${formatIndianRupees(monthlyReport.unallocatedExpensesRs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.negativeAmount
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = p10Label(isHindi, "मासिक सारांश A4 PDF", "Monthly Summary PDF"),
                                onClick = { viewModel.generateTransportMonthlySummaryPdf(monthlyReport) },
                                variant = GlassButtonVariant.Primary,
                                leadingIcon = Icons.Default.PictureAsPdf,
                                modifier = Modifier.testTag("transport_monthly_summary_pdf_button")
                            )
                            GlassButton(
                                text = p10Label(isHindi, "CSV साझा करें", "Share CSV"),
                                onClick = {
                                    val csvText = TransportEngine.buildMonthlySummaryCsv(monthlyReport)
                                    val fileName = "Transport_${monthlyReport.monthCode}_${monthlyReport.yearMonthIso}.csv"
                                    scope.launch {
                                        val file = withContext(Dispatchers.IO) {
                                            val dir = java.io.File(context.cacheDir, "reports").apply { mkdirs() }
                                            java.io.File(dir, fileName).apply { writeText(csvText) }
                                        }
                                        com.example.util.WhatsAppIntentLauncher.shareViaOtherApps(
                                            context = context,
                                            file = file,
                                            mimeType = "text/csv",
                                            chooserTitle = "Share Transport CSV"
                                        )
                                    }
                                },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Share
                            )
                        }
                    }
                )
            }
        }
    }

    if (showDocDialog) {
        VehicleDocumentEditorDialog(
            existing = editingDoc,
            routes = allRoutesForSchool,
            isHindi = isHindi,
            onDismiss = { showDocDialog = false },
            onSave = { route, vehNo, docType, docNum, expiry, photo, note, setErr ->
                viewModel.saveTransportVehicleDocument(
                    existing = editingDoc,
                    route = route,
                    vehicleNumber = vehNo,
                    docType = docType,
                    documentNumber = docNum,
                    expiryDateIso = expiry,
                    photoBase64 = photo,
                    note = note
                ) { ok, err ->
                    if (ok) showDocDialog = false else setErr(err ?: "Unable to save document")
                }
            }
        )
    }

    if (showExpenseDialog) {
        val activeAdmins = remember(uiState.orgMembers) {
            uiState.orgMembers.filter {
                it.memberStatus == com.example.domain.MemberStatus.ACTIVE &&
                    it.orgRole == com.example.domain.OrgRole.OWNER
            }
        }
        TransportExpenseEditorDialog(
            existing = editingExpense,
            routes = allRoutesForSchool,
            categories = transportSettings.expenseCategories,
            isAdmin = uiState.isAdmin,
            approvalLimitRs = cashBookSettings.expenseApprovalLimitRs,
            activeAdmins = activeAdmins,
            isHindi = isHindi,
            onDismiss = { showExpenseDialog = false },
            onSave = { dateIso, route, vehNo, cat, amt, mode, note, photo, editReason, approverUid, approverName, approvalNote, setErr ->
                val curEdit = editingExpense
                if (curEdit == null) {
                    viewModel.addTransportExpenseToCashBook(
                        dateIso = dateIso,
                        route = route,
                        vehicleNumber = vehNo,
                        transportCategory = cat,
                        amount = amt,
                        paymentMode = mode,
                        note = note,
                        billPhotoBase64 = photo,
                        approvedByAdminUid = approverUid,
                        approvedByAdminName = approverName,
                        approvalNote = approvalNote
                    ) { ok, err ->
                        if (ok) showExpenseDialog = false else setErr(err ?: "Unable to save expense")
                    }
                } else {
                    viewModel.editTransportExpenseInCashBook(
                        original = curEdit,
                        route = route,
                        vehicleNumber = vehNo,
                        transportCategory = cat,
                        newAmount = amt,
                        newPaymentMode = mode,
                        newNote = note,
                        newBillPhotoBase64 = photo,
                        editReason = editReason,
                        approvedByAdminUid = approverUid,
                        approvedByAdminName = approverName,
                        approvalNote = approvalNote
                    ) { ok, err ->
                        if (ok) showExpenseDialog = false else setErr(err ?: "Unable to update expense")
                    }
                }
            }
        )
    }

    cancelingExpenseTarget?.let { target ->
        CancelTransportExpenseDialog(
            entry = target,
            isHindi = isHindi,
            onDismiss = { cancelingExpenseTarget = null },
            onConfirmCancel = { reason, setErr ->
                viewModel.cancelTransportExpenseInCashBook(target, reason) { ok, err ->
                    if (ok) cancelingExpenseTarget = null else setErr(err ?: "Unable to cancel")
                }
            }
        )
    }

    if (showCategoriesDialog) {
        TransportExpenseCategoriesDialog(
            currentCategories = transportSettings.expenseCategories,
            isHindi = isHindi,
            onDismiss = { showCategoriesDialog = false },
            onSave = { cats, setErr ->
                viewModel.saveTransportExpenseCategories(cats) { ok, err ->
                    if (ok) showCategoriesDialog = false else setErr(err ?: "Unable to save")
                }
            }
        )
    }
}
