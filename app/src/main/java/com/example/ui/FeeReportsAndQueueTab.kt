package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeHeadType
import com.example.domain.FeeMessageTemplates
import com.example.domain.FeeMessageType
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.domain.PhoneValidationResult
import com.example.domain.SendQueueGuardianRow
import com.example.domain.StudentDueCellBreakdown
import com.example.domain.StudentDuesListRow
import com.example.domain.TransportEngine
import com.example.domain.WhatsAppBulkQueueEngine
import com.example.domain.WhatsAppBulkQueueItem
import com.example.domain.WhatsAppBulkQueueState
import com.example.domain.WhatsAppMessageType
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.util.WhatsAppIntentLauncher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FeeReportSubView(val label: String) {
    DAY_COLLECTION("Day Collection"),
    DUES_LIST("Dues List"),
    CONCESSIONS("Concessions"),
    OPTIONAL_SALES("Optional Sales"),
    AUDIT_LOG("Audit Log")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeeReportsTab(
    viewModel: SchoolViewModel,
    initialSubViewIndex: Int? = null,
    onInitialSubViewConsumed: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val structure = remember(uiState.feeStructures, schoolDocId, session, uiState.activeSchoolClassNames) {
        uiState.feeStructureForSchool(schoolDocId, session)
    }

    var activeSubView by remember {
        mutableStateOf(
            initialSubViewIndex?.let { FeeReportSubView.entries.getOrNull(it) }
                ?: FeeReportSubView.DAY_COLLECTION
        )
    }
    LaunchedEffect(initialSubViewIndex) {
        val target = initialSubViewIndex?.let { FeeReportSubView.entries.getOrNull(it) }
        if (target != null) {
            activeSubView = target
            onInitialSubViewConsumed()
        }
    }

    var startDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var endDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }

    var duesClassFilter by remember { mutableStateOf<String?>(null) }
    var duesSectionFilter by remember { mutableStateOf<String?>(null) }
    var duesMonthFilter by remember { mutableStateOf<String?>(null) }
    var duesHeadFilter by remember { mutableStateOf<FeeHeadType?>(null) }
    var duesWithLateFineOnly by remember { mutableStateOf(false) }

    val isHindi = uiState.phase10HindiLabels
    val schoolPolicy = remember(uiState.feePolicies, schoolDocId) {
        uiState.feePolicyForSchool(schoolDocId)
    }
    val schoolCalendar = remember(uiState.schoolCalendars, schoolDocId, session) {
        uiState.calendarForSchool(schoolDocId, session)
    }
    val adsUiState by viewModel.adsUiState.collectAsStateWithLifecycle()
    val isFilteringDues = duesClassFilter != null ||
        duesSectionFilter != null ||
        duesMonthFilter != null ||
        duesHeadFilter != null ||
        duesWithLateFineOnly
    val duesNativeDecision = remember(adsUiState, activeSubView, isFilteringDues) {
        com.example.domain.NativeAdPlacementPolicy.evaluateEligibility(
            listKey = "fee_reports_dues",
            effectiveSubscription = adsUiState.effectiveSubscription,
            rewardedState = adsUiState.rewardedState,
            remoteConfig = adsUiState.remoteConfig,
            unitIds = adsUiState.unitIds,
            isOnline = adsUiState.isOnline,
            canRequestAdsFromConsent = adsUiState.canRequestAdsFromConsent,
            isSearchingOrFiltering = isFilteringDues || activeSubView != FeeReportSubView.DUES_LIST,
            isSelectionMode = false,
            firstInstallServerMs = adsUiState.firstInstallServerMs,
            serverNowMs = adsUiState.serverNowMs,
            debugBypassInstallGrace = adsUiState.unitIds.isDebugBuild && adsUiState.debugBypassInstallGrace
        )
    }
    val duesNativeAds = rememberNativeAdPool(
        listKey = "fee_reports_dues",
        targetCount = if (duesNativeDecision.allowed) com.example.domain.NativeAdPlacementPolicy.MAX_ADS_PER_LIST else 0,
        eligible = duesNativeDecision.allowed,
        canRequestAds = adsUiState.canRequestAdsFromConsent,
        unitIds = adsUiState.unitIds
    )

    val exportDuesCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportDuesListCsvToUri(
                destinationUri = uri,
                schoolDocId = schoolDocId,
                classNameFilter = duesClassFilter,
                sectionFilter = duesSectionFilter,
                monthCodeFilter = duesMonthFilter,
                headTypeFilter = duesHeadFilter
            )
        }
    }

    val activeStudentsWithDocIds = remember(uiState.allStudents, uiState.studentDocIdByLongId, uiState.activeSchool.id, session) {
        uiState.allStudents
            .filter {
                it.schoolId == uiState.activeSchool.id &&
                    it.session.equals(session, ignoreCase = true) &&
                    com.example.domain.StudentLifecycle.isActive(it)
            }
            .mapNotNull { st ->
                val docId = uiState.studentDocIdFor(st.id)
                if (docId.isBlank()) null else docId to st
            }
    }
    val overridesByStudentDocId = remember(uiState.studentFeeOverrides, schoolDocId, session) {
        uiState.studentFeeOverrides
            .filter { it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true) }
            .associateBy { it.studentId }
    }

    val reportsBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_fee_reports_tab"),
        contentPadding = PaddingValues(
            start = spacing.md,
            top = spacing.md,
            end = spacing.md,
            bottom = reportsBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                FeeReportSubView.entries.forEach { sub ->
                    GlassChip(
                        label = sub.label,
                        selected = activeSubView == sub,
                        onClick = { activeSubView = sub },
                        modifier = Modifier.testTag("fee_report_sub_${sub.name.lowercase()}")
                    )
                }
            }
        }

        when (activeSubView) {
            FeeReportSubView.DAY_COLLECTION -> {
                val summary = FeeReportsAndQueueEngine.buildDayCollectionRegister(
                    receipts = uiState.feeReceipts,
                    schoolId = schoolDocId,
                    session = session,
                    startDateIso = startDateIso,
                    endDateIso = endDateIso
                )
                item {
                    KeyNumberSummaryCard(
                        title = "Day Collection Register",
                        subtitle = "$startDateIso to $endDateIso",
                        leadingIcon = Icons.Default.AccountBalanceWallet,
                        keyLabel = "Total Net Collected",
                        keyValue = "Rs. ${summary.totalNetCollected}",
                        badgeText = "${summary.activeReceipts.size} Receipts",
                        keyColor = colors.positiveAmount,
                        details = buildList {
                            PaymentMode.entries.forEach { mode ->
                                add(SummaryDetailMetric(mode.label, "Rs. ${summary.totalByMode[mode] ?: 0}"))
                            }
                            add(SummaryDetailMetric("Concession", "Rs. ${summary.totalConcessionGiven}"))
                            if (summary.totalLateFineCollected > 0) {
                                add(SummaryDetailMetric(p10Label(isHindi, "विलंब शुल्क", "Late Fine"), "Rs. ${summary.totalLateFineCollected}"))
                            }
                            if (summary.totalOneTimeCollected > 0) {
                                add(SummaryDetailMetric(p10Label(isHindi, "एकमुश्त शुल्क", "One-Time"), "Rs. ${summary.totalOneTimeCollected}"))
                            }
                            if (summary.totalRefundableCautionCollected > 0) {
                                add(SummaryDetailMetric(p10Label(isHindi, "वापसी धरोहर", "Caution (Ref)"), "Rs. ${summary.totalRefundableCautionCollected}"))
                            }
                            add(SummaryDetailMetric("Cancelled", "${summary.cancelledReceipts.size}", accentColor = if (summary.cancelledReceipts.isNotEmpty()) colors.negativeAmount else null))
                        },
                        extraContent = {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        GlassTextField(
                                            value = startDateIso,
                                            onValueChange = { startDateIso = it },
                                            label = "From Date (YYYY-MM-DD)"
                                        )
                                        GlassTextField(
                                            value = endDateIso,
                                            onValueChange = { endDateIso = it },
                                            label = "To Date (YYYY-MM-DD)"
                                        )
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = startDateIso,
                                                onValueChange = { startDateIso = it },
                                                label = "From Date (YYYY-MM-DD)"
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = endDateIso,
                                                onValueChange = { endDateIso = it },
                                                label = "To Date (YYYY-MM-DD)"
                                            )
                                        }
                                    }
                                }
                            }
                            GlassButton(
                                text = "A4 PDF Report",
                                leadingIcon = Icons.Default.PictureAsPdf,
                                onClick = {
                                    viewModel.generateDayCollectionRegisterPdfPreview(
                                        schoolDocId = schoolDocId,
                                        startDateIso = startDateIso,
                                        endDateIso = endDateIso
                                    )
                                },
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("fee_report_day_collection_pdf_button")
                            )
                        }
                    )
                }

                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        AdaptiveTitleText(
                            text = "Issued Receipts (${summary.activeReceipts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (summary.activeReceipts.isEmpty()) {
                            EmptyState(
                                title = "No Issued Receipts",
                                message = "No receipts were issued in this date range.",
                                icon = Icons.Default.ReceiptLong
                            )
                        } else {
                            summary.activeReceipts.forEach { r ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${r.receiptNumber} • ${r.studentName} (${r.className}-${r.section})",
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(r.receiptDateIso)} • ${r.paymentMode.label} • Conc: Rs.${r.concessionAmount} • by ${r.receivedByName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Rs. ${r.amountPaid}",
                                            fontWeight = FontWeight.Bold,
                                            color = colors.positiveAmount
                                        )
                                        IconButton(onClick = { viewModel.generateFeeReceiptPdfPreview(r) }) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = "A5 Receipt PDF")
                                        }
                                    }
                                }
                                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
                            }
                        }

                        if (summary.cancelledReceipts.isNotEmpty()) {
                            Text(
                                "Cancelled Receipts Shown Separately (${summary.cancelledReceipts.size}):",
                                fontWeight = FontWeight.Bold,
                                color = colors.negativeAmount
                            )
                            summary.cancelledReceipts.forEach { r ->
                                Text(
                                    text = "${r.receiptNumber} • ${r.studentName} (${r.className}-${r.section}) • Rs.${r.amountPaid} • Reason: ${r.cancelReason} (by ${r.cancelledByName})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.negativeAmount
                                )
                            }
                        }
                    }
                }
            }

            FeeReportSubView.DUES_LIST -> {
                val duesRows = FeeReportsAndQueueEngine.buildDuesList(
                    studentsWithDocIds = activeStudentsWithDocIds,
                    schoolDocId = schoolDocId,
                    schoolName = uiState.activeSchool.name,
                    structure = structure,
                    overridesByStudentDocId = overridesByStudentDocId,
                    receipts = uiState.feeReceipts,
                    classNameFilter = duesClassFilter,
                    sectionFilter = duesSectionFilter,
                    monthFilter = duesMonthFilter,
                    feeHeadFilter = duesHeadFilter,
                    policy = schoolPolicy,
                    todayIso = LeaveSubDateUtils.todayIso(),
                    schoolCalendar = schoolCalendar,
                    withLateFineOnly = duesWithLateFineOnly
                )
                val grandTotalDue = duesRows.sumOf { it.totalDueAmount }
                val totalLateFineDue = duesRows.sumOf { it.lateFineAmount }
                val grandTotalWithLateFine = duesRows.sumOf { it.totalWithLateFineAmount }

                item {
                    KeyNumberSummaryCard(
                        title = "Dues List Report",
                        subtitle = "${duesRows.size} Students matching filter",
                        leadingIcon = Icons.Default.Warning,
                        keyLabel = if (totalLateFineDue > 0) "Total Dues (Incl. Fine ₹$grandTotalWithLateFine)" else "Total Outstanding Dues",
                        keyValue = "Rs. $grandTotalDue",
                        isWarning = grandTotalDue > 0,
                        keyColor = if (grandTotalDue > 0) colors.negativeAmount else colors.positiveAmount,
                        details = if (totalLateFineDue > 0) {
                            listOf(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "विलंब शुल्क (अनुमानित)", "Est. Late Fine"),
                                    value = "Rs. $totalLateFineDue"
                                ),
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "कुल देय", "With Late Fine"),
                                    value = "Rs. $grandTotalWithLateFine"
                                )
                            )
                        } else emptyList(),
                        extraContent = {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                GlassButton(
                                    text = "Export CSV",
                                    leadingIcon = Icons.Default.Download,
                                    onClick = { exportDuesCsvLauncher.launch("fee_dues_${session}.csv") },
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("fee_report_dues_csv_button")
                                )
                                GlassButton(
                                    text = "A4 Dues PDF",
                                    leadingIcon = Icons.Default.PictureAsPdf,
                                    onClick = {
                                        viewModel.generateDuesListPdfPreview(
                                            schoolDocId = schoolDocId,
                                            classNameFilter = duesClassFilter,
                                            sectionFilter = duesSectionFilter,
                                            monthCodeFilter = duesMonthFilter,
                                            headTypeFilter = duesHeadFilter
                                        )
                                    },
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("fee_report_dues_pdf_button")
                                )
                            }
                        }
                    )
                }

                item {
                    CollapsibleGlassSection(
                        title = "Filter Dues List",
                        subtitle = listOfNotNull(
                            duesClassFilter ?: "All Classes",
                            duesMonthFilter ?: "All Months",
                            duesHeadFilter?.shortLabel ?: "All Heads"
                        ).joinToString(" • "),
                        initiallyExpanded = false
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = "All Classes",
                                selected = duesClassFilter == null,
                                onClick = { duesClassFilter = null }
                            )
                            uiState.activeSchoolClassNames.forEach { cls ->
                                GlassChip(
                                    label = cls,
                                    selected = duesClassFilter.equals(cls, ignoreCase = true),
                                    onClick = {
                                        duesClassFilter = if (duesClassFilter.equals(cls, ignoreCase = true)) null else cls
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = "All Months",
                                selected = duesMonthFilter == null,
                                onClick = { duesMonthFilter = null }
                            )
                            structure.monthOrder.forEach { mCode ->
                                GlassChip(
                                    label = mCode,
                                    selected = duesMonthFilter.equals(mCode, ignoreCase = true),
                                    onClick = {
                                        duesMonthFilter = if (duesMonthFilter.equals(mCode, ignoreCase = true)) null else mCode
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = "All Heads",
                                selected = duesHeadFilter == null,
                                onClick = { duesHeadFilter = null }
                            )
                            FeeHeadType.entries.forEach { ht ->
                                GlassChip(
                                    label = ht.shortLabel,
                                    selected = duesHeadFilter == ht,
                                    onClick = { duesHeadFilter = if (duesHeadFilter == ht) null else ht }
                                )
                            }
                            if (schoolPolicy.lateFinePolicy.enabled) {
                                GlassChip(
                                    label = p10Label(isHindi, "विलंब शुल्क सहित", "With late fine"),
                                    selected = duesWithLateFineOnly,
                                    onClick = { duesWithLateFineOnly = !duesWithLateFineOnly },
                                    modifier = Modifier.testTag("fee_report_dues_late_fine_chip")
                                )
                            }
                        }
                    }
                }

                if (duesRows.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No Pending Dues",
                            message = "All matching students are paid up for the selected filters.",
                            icon = Icons.Default.CheckCircle
                        )
                    }
                } else {
                    val interleavedDues = com.example.domain.NativeAdPlacementPolicy.interleave(
                        items = duesRows,
                        isEligible = duesNativeDecision.allowed && duesNativeAds.isNotEmpty(),
                        isSearchingOrFiltering = isFilteringDues,
                        isSelectionMode = false
                    )
                    items(
                        count = interleavedDues.size,
                        key = { idx ->
                            when (val entry = interleavedDues[idx]) {
                                is com.example.domain.NativeInterleavedRow.Content -> "due_${entry.item.studentDocId}"
                                is com.example.domain.NativeInterleavedRow.NativeAdSlot -> "native_due_ad_${entry.slotIndex}"
                            }
                        }
                    ) { idx ->
                        when (val entry = interleavedDues[idx]) {
                            is com.example.domain.NativeInterleavedRow.NativeAdSlot -> {
                                val ad = duesNativeAds.getOrNull(entry.slotIndex)
                                if (ad != null) {
                                    NativeListAdCard(
                                        nativeAd = ad,
                                        isHindi = isHindi,
                                        testTag = "fee_dues_native_ad_${entry.slotIndex}"
                                    )
                                }
                            }
                            is com.example.domain.NativeInterleavedRow.Content -> {
                        val row = entry.item
                        val prevSessionDue = row.dueByHead[FeeHeadType.PREVIOUS_SESSION_DUE] ?: 0
                        val tuitionDue = row.dueByHead[FeeHeadType.TUITION] ?: 0
                        val transportDue = row.dueByHead[FeeHeadType.TRANSPORT] ?: 0
                        val examDue = FeeHeadType.examHeads.sumOf { row.dueByHead[it] ?: 0 }
                        val dueMonthsLabel = row.dueMonths.joinToString(", ").ifBlank { "Current Session" }
                        val msgText = FeeReportsAndQueueEngine.fillMessageTemplate(
                            template = structure.messageTemplates.feeDueTemplate,
                            guardianName = row.student.fatherName.ifBlank { row.student.motherName },
                            studentName = row.student.name,
                            classSection = "${row.student.className}-${row.student.section}",
                            amountRs = row.totalDueAmount,
                            monthsText = dueMonthsLabel,
                            schoolName = uiState.activeSchool.name
                        )

                        GlassCard(intensity = GlassIntensity.Regular) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${row.student.name} (${row.student.className}-${row.student.section}, Adm ${row.student.admNo})",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "Due: Rs. ${row.totalDueAmount}",
                                    fontWeight = FontWeight.Bold,
                                    color = colors.negativeAmount
                                )
                            }
                            val breakdownLine = buildString {
                                if (prevSessionDue > 0) append("Prev. Session: Rs.$prevSessionDue • ")
                                append("Tuition: Rs.$tuitionDue • Transport: Rs.$transportDue • Exam: Rs.$examDue")
                                if (row.lateFineAmount > 0) {
                                    append(" • Late Fine: Rs.${row.lateFineAmount} (With Fine: Rs.${row.totalWithLateFineAmount})")
                                }
                            }
                            Text(breakdownLine, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Months Due: $dueMonthsLabel • Guardian Mob: ${row.student.mobile.ifBlank { "—" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassButton(
                                    text = "A5 Dues Slip",
                                    onClick = { viewModel.generateStudentDuesSlipPdfPreview(row.student) },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.PictureAsPdf
                                )
                                GlassButton(
                                    text = "Copy Message",
                                    onClick = {
                                        copyTextToClipboard(context, "Fee Dues Reminder", msgText)
                                        viewModel.emitMessage("Copied dues message for ${row.student.name}")
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.ContentCopy
                                )
                                GlassButton(
                                    text = "SMS",
                                    onClick = {
                                        val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("smsto:${Uri.encode(row.student.mobile)}")
                                            putExtra("sms_body", msgText)
                                        }
                                        runCatching { context.startActivity(smsIntent) }
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Sms
                                )
                                GlassButton(
                                    text = "WhatsApp",
                                    onClick = {
                                        val guardian = row.student.fatherName.ifBlank { row.student.motherName }
                                        waController.share(
                                            WhatsAppShareRequest(
                                                schoolDocId = schoolDocId,
                                                studentDocId = row.studentDocId,
                                                studentName = row.student.name,
                                                className = row.student.className,
                                                section = row.student.section,
                                                guardianName = guardian,
                                                rawMobile = row.student.mobile.ifBlank { row.student.secondMobile },
                                                messageType = WhatsAppMessageType.FEE_DUE_REMINDER,
                                                contextDetail = LeaveSubDateUtils.todayIso(),
                                                initialMessage = msgText,
                                                sentConfirmTestTag = "send_queue_confirm_sent_button"
                                            )
                                        )
                                    },
                                    variant = GlassButtonVariant.Primary,
                                    leadingIcon = Icons.AutoMirrored.Filled.Send,
                                    modifier = Modifier.testTag("fee_report_dues_whatsapp_${row.student.admNo}")
                                )
                            }
                        }
                            }
                        }
                    }
                }
            }

            FeeReportSubView.CONCESSIONS -> {
                val concRows = FeeReportsAndQueueEngine.buildConcessionReport(
                    receipts = uiState.feeReceipts,
                    schoolId = schoolDocId,
                    session = session
                )
                val totalConc = concRows.sumOf { it.concessionAmount }

                item {
                    KeyNumberSummaryCard(
                        title = "Concession Report",
                        subtitle = "${concRows.size} Receipts with concession",
                        leadingIcon = Icons.Default.LocalOffer,
                        keyLabel = "Total Concession Granted",
                        keyValue = "Rs. $totalConc",
                        keyColor = colors.positiveAmount,
                        extraContent = {
                            GlassButton(
                                text = "A4 PDF Report",
                                leadingIcon = Icons.Default.PictureAsPdf,
                                onClick = { viewModel.generateConcessionReportPdfPreview(schoolDocId) },
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("fee_report_concession_pdf_button")
                            )
                        }
                    )
                }

                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        if (concRows.isEmpty()) {
                            EmptyState(
                                title = "No Concessions Recorded",
                                message = "No concessions have been granted for this session.",
                                icon = Icons.Default.LocalOffer
                            )
                        } else {
                            concRows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${row.studentName} (${row.className}-${row.section}) • ${row.receiptNumber}",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Remark: ${row.remark} • Given by: ${row.givenByName}" +
                                                if (row.approvedByAdminName.isNotBlank()) " • Approved by: ${row.approvedByAdminName}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text(
                                        "Rs. ${row.concessionAmount}",
                                        fontWeight = FontWeight.Bold,
                                        color = colors.positiveAmount
                                    )
                                }
                                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }

            FeeReportSubView.OPTIONAL_SALES -> {
                val salesRows = FeeReportsAndQueueEngine.buildOptionalItemSalesReport(
                    receipts = uiState.feeReceipts,
                    schoolId = schoolDocId,
                    session = session
                )
                val totalRevenue = salesRows.sumOf { it.totalNetCollected }

                item {
                    KeyNumberSummaryCard(
                        title = "Optional-Item Sales Report",
                        subtitle = "${salesRows.size} Catalogue items sold",
                        leadingIcon = Icons.Default.ShoppingBag,
                        keyLabel = "Total Sales Revenue",
                        keyValue = "Rs. $totalRevenue",
                        extraContent = {
                            GlassButton(
                                text = "A4 PDF Report",
                                leadingIcon = Icons.Default.PictureAsPdf,
                                onClick = { viewModel.generateOptionalSalesReportPdfPreview(schoolDocId) },
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("fee_report_optional_sales_pdf_button")
                            )
                        }
                    )
                }

                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        if (salesRows.isEmpty()) {
                            EmptyState(
                                title = "No Optional Sales Yet",
                                message = "Catalogue and custom item sales appear here once collected.",
                                icon = Icons.Default.ShoppingBag
                            )
                        } else {
                            salesRows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(row.itemName, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Quantity Sold: ${row.totalQuantitySold} • Receipts: ${row.receiptCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text("Rs. ${row.totalNetCollected}", fontWeight = FontWeight.Bold)
                                }
                                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }

            FeeReportSubView.AUDIT_LOG -> {
                val logs = uiState.feeAuditLogs.filter { it.schoolId == schoolDocId }
                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        AdaptiveTitleText(
                            text = "Fee Audit Log (${logs.size} Entries)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (logs.isEmpty()) {
                            EmptyState(
                                title = "Audit Log Empty",
                                message = "Fee changes, receipts, and cancellations are logged here.",
                                icon = Icons.Default.History
                            )
                        } else {
                            val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }
                            logs.forEach { log ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${log.action} • ${log.summary}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
                                        authorUid = log.actorUid,
                                        storedName = log.actorName,
                                        deletedUserUids = uiState.deletedUserUids
                                    )
                                    Text(
                                        text = "By $actorLabel at ${fmt.format(Date(log.clientCreatedAtMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
                            }
                            if (uiState.hasMoreFeeAuditLogs) {
                                GlassButton(
                                    text = if (uiState.isLoadingMoreFeeAuditLogs) "Loading..." else "Load more",
                                    onClick = { viewModel.loadMoreFeeAuditLogs() },
                                    enabled = !uiState.isLoadingMoreFeeAuditLogs,
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// PART D2: SEND QUEUE & NOTICES TAB
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeeSendQueueAndNoticesTab(
    viewModel: SchoolViewModel,
    initialMessageType: FeeMessageType? = null,
    initialMonthFilter: String? = null,
    initialRouteIdFilter: String? = null,
    initialOpenTemplatesDialog: Boolean = false,
    onJumpConsumed: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEditFees = FeeAccessEvaluator.canEditFees(uiState.accessProfile, schoolDocId) || uiState.canEditFees

    val structure = remember(uiState.feeStructures, schoolDocId, session, uiState.activeSchoolClassNames) {
        uiState.feeStructureForSchool(schoolDocId, session)
    }
    val schoolRoutes = remember(uiState.transportRoutes, schoolDocId) {
        uiState.transportRoutes.filter { it.schoolId == schoolDocId }.sortedBy { it.routeName.lowercase() }
    }

    var showNoticesMode by remember { mutableStateOf(false) }

    var queueMessageType by remember {
        mutableStateOf(
            if (initialMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                FeeMessageType.TRANSPORT_DUE_REMINDER
            } else {
                FeeMessageType.FEE_DUE_REMINDER
            }
        )
    }
    var filterClass by remember { mutableStateOf<String?>(null) }
    var filterMonth by remember { mutableStateOf(initialMonthFilter) }
    var filterRouteId by remember { mutableStateOf(initialRouteIdFilter) }
    var minDueAmountText by remember { mutableStateOf("1") }
    var showPendingOnly by remember { mutableStateOf(false) }
    var showEditTemplatesDialog by remember { mutableStateOf(initialOpenTemplatesDialog) }

    LaunchedEffect(initialMessageType, initialMonthFilter, initialRouteIdFilter, initialOpenTemplatesDialog) {
        if (initialMessageType != null || initialMonthFilter != null || initialRouteIdFilter != null || initialOpenTemplatesDialog) {
            showNoticesMode = false
            if (initialMessageType != null) queueMessageType = initialMessageType
            if (initialMonthFilter != null) filterMonth = initialMonthFilter
            filterRouteId = initialRouteIdFilter
            if (initialOpenTemplatesDialog) showEditTemplatesDialog = true
            onJumpConsumed()
        }
    }

    var pendingReturnSentRow by remember { mutableStateOf<SendQueueGuardianRow?>(null) }
    var bulkQueueState by remember { mutableStateOf<WhatsAppBulkQueueState?>(null) }

    var noticeTitle by remember { mutableStateOf("") }
    var noticeDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var noticeBody by remember { mutableStateOf("") }

    val activeStudentsWithDocIds = remember(uiState.allStudents, uiState.studentDocIdByLongId, uiState.activeSchool.id, session) {
        uiState.allStudents
            .filter {
                it.schoolId == uiState.activeSchool.id &&
                    it.session.equals(session, ignoreCase = true) &&
                    com.example.domain.StudentLifecycle.isActive(it)
            }
            .mapNotNull { st ->
                val docId = uiState.studentDocIdFor(st.id)
                if (docId.isBlank()) null else docId to st
            }
    }
    val overridesByStudentDocId = remember(uiState.studentFeeOverrides, schoolDocId, session) {
        uiState.studentFeeOverrides
            .filter { it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true) }
            .associateBy { it.studentId }
    }

    val allQueueRowsUnfilteredBySent = remember(
        activeStudentsWithDocIds,
        overridesByStudentDocId,
        uiState.feeReceipts,
        structure,
        uiState.activeSchool.name,
        uiState.feeMessageSentLogs,
        schoolRoutes,
        queueMessageType,
        filterClass,
        filterMonth,
        filterRouteId,
        minDueAmountText
    ) {
        val minDue = (minDueAmountText.toIntOrNull() ?: 1).coerceAtLeast(1)
        if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
            val targetMonth = filterMonth ?: currentSessionMonthCode().let { cur ->
                if (structure.monthOrder.any { it.equals(cur, ignoreCase = true) }) cur
                else structure.monthOrder.firstOrNull() ?: "APR"
            }
            val tDues = TransportEngine.computeTransportDuesForMonth(
                monthCode = targetMonth,
                studentsWithDocIds = activeStudentsWithDocIds,
                routes = schoolRoutes,
                structure = structure,
                overridesByStudentDocId = overridesByStudentDocId,
                receipts = uiState.feeReceipts,
                routeIdFilter = filterRouteId,
                classNameFilter = filterClass
            )
            val mappedRows = tDues.rows
                .filter { it.dueRs >= minDue }
                .map { row ->
                    StudentDuesListRow(
                        schoolDocId = schoolDocId,
                        schoolName = uiState.activeSchool.name,
                        studentDocId = row.studentDocId,
                        student = row.student,
                        dueBreakdowns = listOf(
                            StudentDueCellBreakdown(
                                monthCode = row.monthCode,
                                headType = FeeHeadType.TRANSPORT,
                                label = "${row.routeName} (${row.monthCode})",
                                dueAmount = row.dueRs
                            )
                        ),
                        dueByHead = mapOf(FeeHeadType.TRANSPORT to row.dueRs),
                        dueMonths = listOf(row.monthCode),
                        totalDueAmount = row.dueRs
                    )
                }
            FeeReportsAndQueueEngine.buildSendQueue(
                duesRows = mappedRows,
                schoolName = uiState.activeSchool.name,
                templates = structure.messageTemplates,
                messageType = FeeMessageType.TRANSPORT_DUE_REMINDER,
                contextDateOrMonthKey = targetMonth,
                sentLogs = uiState.feeMessageSentLogs.filter {
                    it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
                },
                showPendingOnly = false
            )
        } else {
            val duesRows = FeeReportsAndQueueEngine.buildDuesList(
                studentsWithDocIds = activeStudentsWithDocIds,
                schoolDocId = schoolDocId,
                schoolName = uiState.activeSchool.name,
                structure = structure,
                overridesByStudentDocId = overridesByStudentDocId,
                receipts = uiState.feeReceipts,
                classNameFilter = filterClass,
                monthFilter = filterMonth,
                minimumDueAmount = minDue
            )
            val ctxKey = filterMonth ?: LeaveSubDateUtils.todayIso().take(7)
            FeeReportsAndQueueEngine.buildSendQueue(
                duesRows = duesRows,
                schoolName = uiState.activeSchool.name,
                templates = structure.messageTemplates,
                messageType = FeeMessageType.FEE_DUE_REMINDER,
                contextDateOrMonthKey = ctxKey,
                sentLogs = uiState.feeMessageSentLogs.filter {
                    it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
                },
                showPendingOnly = false
            )
        }
    }

    val displayedQueueRows = remember(allQueueRowsUnfilteredBySent, showPendingOnly) {
        if (showPendingOnly) allQueueRowsUnfilteredBySent.filter { !it.isSent } else allQueueRowsUnfilteredBySent
    }
    val totalMatchingCount = allQueueRowsUnfilteredBySent.size
    val sentCount = allQueueRowsUnfilteredBySent.count { it.isSent }
    val pendingCount = totalMatchingCount - sentCount
    val invalidPhoneCount = allQueueRowsUnfilteredBySent.count { it.phoneValidation is PhoneValidationResult.Invalid }

    val schoolNotices = remember(uiState.schoolNotices, schoolDocId) {
        uiState.schoolNotices.filter { it.schoolId == schoolDocId }
    }

    val queueBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_send_queue_and_notices_tab"),
        contentPadding = PaddingValues(
            start = spacing.md,
            top = spacing.md,
            end = spacing.md,
            bottom = queueBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassChip(
                    label = "Send Queue ($pendingCount/$sentCount)",
                    selected = !showNoticesMode,
                    onClick = { showNoticesMode = false },
                    modifier = Modifier.testTag("phase9_mode_send_queue")
                )
                GlassChip(
                    label = "Notice Maker (${schoolNotices.size})",
                    selected = showNoticesMode,
                    onClick = { showNoticesMode = true },
                    modifier = Modifier.testTag("phase9_mode_notice_maker")
                )
            }
        }

        if (!showNoticesMode) {
            item {
                KeyNumberSummaryCard(
                    title = "Guardian WhatsApp Queue",
                    subtitle = "Opens WhatsApp with guardian +91 & prefilled reminder",
                    leadingIcon = Icons.AutoMirrored.Filled.Send,
                    keyLabel = "Pending Reminders",
                    keyValue = "$pendingCount Pending",
                    isWarning = pendingCount > 0,
                    details = listOf(
                        SummaryDetailMetric("Total", "$totalMatchingCount"),
                        SummaryDetailMetric("Sent", "$sentCount", accentColor = colors.positiveAmount),
                        SummaryDetailMetric("Invalid Mobile", "$invalidPhoneCount", accentColor = if (invalidPhoneCount > 0) colors.negativeAmount else null)
                    ),
                    extraContent = {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                Text("Pending Only", style = MaterialTheme.typography.labelLarge)
                                Switch(
                                    checked = showPendingOnly,
                                    onCheckedChange = { showPendingOnly = it },
                                    modifier = Modifier.testTag("send_queue_pending_only_switch")
                                )
                            }
                            val hasValidTargets = displayedQueueRows.any { it.phoneValidation is PhoneValidationResult.Valid }
                            if (hasValidTargets) {
                                val hasPaused = bulkQueueState?.hasResumableProgress == true
                                GlassButton(
                                    text = if (hasPaused) {
                                        "Resume Queue (${bulkQueueState?.progressLabel(uiState.phase10HindiLabels)})"
                                    } else {
                                        "Guided Queue (${displayedQueueRows.count { !it.isSent }})"
                                    },
                                    leadingIcon = Icons.AutoMirrored.Filled.Send,
                                    onClick = {
                                        val paused = bulkQueueState
                                        if (paused != null && paused.hasResumableProgress) {
                                            bulkQueueState = WhatsAppBulkQueueEngine.resumeQueue(paused)
                                        } else {
                                            val waType = if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                                WhatsAppMessageType.TRANSPORT_DUE_REMINDER
                                            } else {
                                                WhatsAppMessageType.FEE_DUE_REMINDER
                                            }
                                            val items = displayedQueueRows.map { r ->
                                                WhatsAppBulkQueueItem(
                                                    id = "${r.studentDocId}_${r.contextKey}",
                                                    studentDocId = r.studentDocId,
                                                    studentName = r.student.name,
                                                    classSection = "${r.student.className}-${r.student.section}",
                                                    guardianName = r.guardianName,
                                                    rawMobile = r.rawMobile,
                                                    messageType = waType,
                                                    contextKey = r.contextKey,
                                                    messageText = r.messageText,
                                                    alreadySentBeforeStart = r.isSent
                                                )
                                            }
                                            bulkQueueState = WhatsAppBulkQueueEngine.startQueue(
                                                titleEn = if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                                    "Transport Due WhatsApp Queue"
                                                } else {
                                                    "Fee Due WhatsApp Queue"
                                                },
                                                titleHi = if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                                    "परिवहन शुल्क व्हाट्सएप कतार"
                                                } else {
                                                    "बकाया शुल्क व्हाट्सएप कतार"
                                                },
                                                items = items,
                                                skipAlreadySent = showPendingOnly
                                            )
                                        }
                                    },
                                    variant = GlassButtonVariant.Primary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("send_queue_start_guided_btn")
                                )
                            }
                            if (uiState.isOwner || canEditFees) {
                                GlassButton(
                                    text = if (uiState.isOwner) "Edit Templates" else "View Templates",
                                    leadingIcon = Icons.Default.Edit,
                                    onClick = { showEditTemplatesDialog = true },
                                    variant = GlassButtonVariant.Secondary,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("send_queue_edit_templates_button")
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = "All Fee Dues",
                                selected = queueMessageType == FeeMessageType.FEE_DUE_REMINDER,
                                onClick = {
                                    queueMessageType = FeeMessageType.FEE_DUE_REMINDER
                                    filterRouteId = null
                                },
                                modifier = Modifier.testTag("send_queue_type_fee")
                            )
                            GlassChip(
                                label = "Transport Dues",
                                selected = queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER,
                                onClick = { queueMessageType = FeeMessageType.TRANSPORT_DUE_REMINDER },
                                modifier = Modifier.testTag("send_queue_type_transport")
                            )
                        }

                        if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER && schoolRoutes.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = "All Routes",
                                    selected = filterRouteId == null,
                                    onClick = { filterRouteId = null }
                                )
                                schoolRoutes.forEach { rt ->
                                    GlassChip(
                                        label = rt.routeName,
                                        selected = filterRouteId == rt.id,
                                        onClick = { filterRouteId = if (filterRouteId == rt.id) null else rt.id }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = "All Classes",
                                selected = filterClass == null,
                                onClick = { filterClass = null }
                            )
                            uiState.activeSchoolClassNames.forEach { cls ->
                                GlassChip(
                                    label = cls,
                                    selected = filterClass.equals(cls, ignoreCase = true),
                                    onClick = {
                                        filterClass = if (filterClass.equals(cls, ignoreCase = true)) null else cls
                                    }
                                )
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        GlassChip(
                                            label = "All Months",
                                            selected = filterMonth == null,
                                            onClick = { filterMonth = null }
                                        )
                                        structure.monthOrder.forEach { mCode ->
                                            GlassChip(
                                                label = mCode,
                                                selected = filterMonth.equals(mCode, ignoreCase = true),
                                                onClick = {
                                                    filterMonth = if (filterMonth.equals(mCode, ignoreCase = true)) null else mCode
                                                }
                                            )
                                        }
                                    }
                                    GlassTextField(
                                        value = minDueAmountText,
                                        onValueChange = { minDueAmountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                        label = "Min Due (Rs.)",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.testTag("send_queue_min_due_input")
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        GlassChip(
                                            label = "All Months",
                                            selected = filterMonth == null,
                                            onClick = { filterMonth = null }
                                        )
                                        structure.monthOrder.forEach { mCode ->
                                            GlassChip(
                                                label = mCode,
                                                selected = filterMonth.equals(mCode, ignoreCase = true),
                                                onClick = {
                                                    filterMonth = if (filterMonth.equals(mCode, ignoreCase = true)) null else mCode
                                                }
                                            )
                                        }
                                    }
                                    Box(modifier = Modifier.weight(0.8f)) {
                                        GlassTextField(
                                            value = minDueAmountText,
                                            onValueChange = { minDueAmountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            label = "Min Due (Rs.)",
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.testTag("send_queue_min_due_input")
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            }

            if (displayedQueueRows.isEmpty()) {
                item {
                    EmptyState(
                        title = "Queue is Clear",
                        message = "No students match the current due reminder filters.",
                        icon = Icons.Default.CheckCircle
                    )
                }
            } else {
                items(displayedQueueRows.size, key = { idx -> displayedQueueRows[idx].studentDocId }) { idx ->
                    val row = displayedQueueRows[idx]
                    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }
                    val validPhone = row.phoneValidation as? PhoneValidationResult.Valid
                    val invalidPhone = row.phoneValidation as? PhoneValidationResult.Invalid

                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        modifier = Modifier.testTag("send_queue_row_${row.student.admNo}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${row.student.name} (${row.student.className}-${row.student.section})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Guardian: ${row.guardianName} • Due: Rs. ${row.dueAmount} (${row.dueMonthsSummary})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.negativeAmount
                                )
                            }
                            if (row.isSent && row.sentLog != null) {
                                Surface(
                                    shape = RoundedCornerShape(radii.pill),
                                    color = colors.positiveAmountContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = spacing.sm, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = "Sent",
                                            tint = colors.positiveAmount,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Sent ${fmt.format(Date(row.sentLog.sentAtMs))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.positiveAmount,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (validPhone != null) {
                            Text(
                                text = "Mobile: ${validPhone.e164WithPlus}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = colors.negativeAmount,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = invalidPhone?.reason ?: "Invalid mobile number",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.negativeAmount,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Text(
                            text = row.messageText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = "Copy",
                                onClick = {
                                    copyTextToClipboard(context, "Fee Reminder", row.messageText)
                                    viewModel.emitMessage("Copied message for ${row.student.name}")
                                },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.ContentCopy
                            )
                            GlassButton(
                                text = "SMS",
                                onClick = {
                                    val targetMob = validPhone?.e164WithPlus ?: row.student.mobile
                                    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("smsto:${Uri.encode(targetMob)}")
                                        putExtra("sms_body", row.messageText)
                                    }
                                    runCatching { context.startActivity(smsIntent) }
                                },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Sms
                            )
                            GlassButton(
                                text = if (row.isSent) "Resend on WhatsApp" else "Send on WhatsApp",
                                leadingIcon = Icons.AutoMirrored.Filled.Send,
                                enabled = validPhone != null && !row.waMeUrl.isNullOrBlank(),
                                onClick = {
                                    val waType = if (row.messageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                        WhatsAppMessageType.TRANSPORT_DUE_REMINDER
                                    } else {
                                        WhatsAppMessageType.FEE_DUE_REMINDER
                                    }
                                    waController.share(
                                        WhatsAppShareRequest(
                                            schoolDocId = schoolDocId,
                                            studentDocId = row.studentDocId,
                                            studentName = row.student.name,
                                            className = row.student.className,
                                            section = row.student.section,
                                            guardianName = row.guardianName,
                                            rawMobile = validPhone?.e164WithPlus ?: row.rawMobile,
                                            messageType = waType,
                                            contextDetail = row.contextKey,
                                            initialMessage = row.messageText,
                                            sentConfirmTestTag = "send_queue_confirm_sent_button"
                                        )
                                    )
                                },
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("send_queue_whatsapp_button_${row.student.admNo}")
                            )
                        }
                    }
                }
            }
            if (uiState.hasMoreFeeMessageSentLogs) {
                item(key = "fee_message_sent_logs_load_more") {
                    GlassButton(
                        text = if (uiState.isLoadingMoreFeeMessageSentLogs) "Loading..." else "Load older sent logs",
                        onClick = { viewModel.loadMoreFeeMessageSentLogs() },
                        enabled = !uiState.isLoadingMoreFeeMessageSentLogs,
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Notice Maker Screen
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    AdaptiveTitleText(
                        text = "School Notice Maker",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Write a school notice to copy or share with class groups on WhatsApp, and keep a history of past notices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                GlassTextField(
                                    value = noticeTitle,
                                    onValueChange = { noticeTitle = it },
                                    label = "Notice Title *",
                                    placeholder = "e.g., Holiday Notice / PTM",
                                    modifier = Modifier.testTag("notice_maker_title_input")
                                )
                                GlassTextField(
                                    value = noticeDateIso,
                                    onValueChange = { noticeDateIso = it },
                                    label = "Date (optional)"
                                )
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Box(modifier = Modifier.weight(1.4f)) {
                                    GlassTextField(
                                        value = noticeTitle,
                                        onValueChange = { noticeTitle = it },
                                        label = "Notice Title *",
                                        placeholder = "e.g., Holiday Notice / PTM",
                                        modifier = Modifier.testTag("notice_maker_title_input")
                                    )
                                }
                                Box(modifier = Modifier.weight(0.9f)) {
                                    GlassTextField(
                                        value = noticeDateIso,
                                        onValueChange = { noticeDateIso = it },
                                        label = "Date (optional)"
                                    )
                                }
                            }
                        }
                    }

                    GlassTextField(
                        value = noticeBody,
                        onValueChange = { noticeBody = it },
                        label = "Notice Text *",
                        singleLine = false,
                        maxLines = 6,
                        modifier = Modifier.testTag("notice_maker_body_input")
                    )

                    val formattedNoticeText = remember(uiState.activeSchool.name, noticeTitle, noticeDateIso, noticeBody) {
                        buildString {
                            appendLine("*${uiState.activeSchool.name.uppercase()}*")
                            if (noticeTitle.isNotBlank()) appendLine("*Notice: ${noticeTitle.trim()}*")
                            if (noticeDateIso.isNotBlank()) appendLine("Date: ${noticeDateIso.trim()}")
                            appendLine()
                            append(noticeBody.trim())
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassButton(
                            text = "Copy Notice",
                            leadingIcon = Icons.Default.ContentCopy,
                            enabled = noticeBody.isNotBlank(),
                            onClick = {
                                copyTextToClipboard(context, noticeTitle.ifBlank { "School Notice" }, formattedNoticeText)
                                viewModel.emitMessage("Notice copied to clipboard")
                            },
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("notice_maker_copy_button")
                        )

                        GlassButton(
                            text = "Share Notice",
                            leadingIcon = Icons.Default.Share,
                            enabled = noticeBody.isNotBlank(),
                            onClick = {
                                waController.share(
                                    WhatsAppShareRequest(
                                        schoolDocId = schoolDocId,
                                        studentName = noticeTitle.ifBlank { "School Notice" },
                                        messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                        contextDetail = noticeDateIso.ifBlank { LeaveSubDateUtils.todayIso() },
                                        initialMessage = formattedNoticeText,
                                        allowDirectShareWithoutPhone = true,
                                        promptSentConfirmation = false
                                    )
                                )
                            },
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("notice_maker_share_button")
                        )

                        if (canEditFees) {
                            GlassButton(
                                text = "Save to History",
                                leadingIcon = Icons.Default.Save,
                                enabled = noticeTitle.isNotBlank() && noticeBody.isNotBlank(),
                                onClick = {
                                    viewModel.saveSchoolNotice(
                                        schoolDocId = schoolDocId,
                                        title = noticeTitle,
                                        bodyText = noticeBody,
                                        noticeDateIso = noticeDateIso
                                    ) { ok, _ ->
                                        if (ok) {
                                            noticeTitle = ""
                                            noticeBody = ""
                                        }
                                    }
                                },
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("notice_maker_save_button")
                            )
                        }
                    }
                }
            }

            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    AdaptiveTitleText(
                        text = "Past Notices History (${schoolNotices.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (schoolNotices.isEmpty()) {
                        EmptyState(
                            title = "No Saved Notices",
                            message = "Save notices above to keep a reusable history.",
                            icon = Icons.Default.Campaign
                        )
                    } else {
                        schoolNotices.forEach { notice ->
                            val fullText = "*${uiState.activeSchool.name.uppercase()}*\n*Notice: ${notice.title}*\nDate: ${notice.noticeDateIso}\n\n${notice.bodyText}"
                            GlassSurface(
                                shape = RoundedCornerShape(radii.md),
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(spacing.md),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${notice.title} (${notice.noticeDateIso})",
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (canEditFees && uiState.isAdmin) {
                                            IconButton(onClick = { viewModel.deleteSchoolNotice(notice.id) }) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Delete notice",
                                                    tint = colors.negativeAmount
                                                )
                                            }
                                        }
                                    }
                                    Text(notice.bodyText, style = MaterialTheme.typography.bodySmall)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        GlassButton(
                                            text = "Copy",
                                            onClick = {
                                                copyTextToClipboard(context, notice.title, fullText)
                                                viewModel.emitMessage("Copied '${notice.title}'")
                                            },
                                            variant = GlassButtonVariant.Secondary,
                                            leadingIcon = Icons.Default.ContentCopy
                                        )
                                        GlassButton(
                                            text = "Share",
                                            onClick = {
                                                waController.share(
                                                    WhatsAppShareRequest(
                                                        schoolDocId = schoolDocId,
                                                        studentName = notice.title,
                                                        messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                                        contextDetail = notice.noticeDateIso.ifBlank { LeaveSubDateUtils.todayIso() },
                                                        initialMessage = fullText,
                                                        allowDirectShareWithoutPhone = true,
                                                        promptSentConfirmation = false
                                                    )
                                                )
                                            },
                                            variant = GlassButtonVariant.Secondary,
                                            leadingIcon = Icons.Default.Share
                                        )
                                        GlassButton(
                                            text = "Load in Editor",
                                            onClick = {
                                                noticeTitle = notice.title
                                                noticeDateIso = notice.noticeDateIso
                                                noticeBody = notice.bodyText
                                            },
                                            variant = GlassButtonVariant.Secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingReturnSentRow != null) {
        val row = pendingReturnSentRow!!
        val e164 = (row.phoneValidation as? PhoneValidationResult.Valid)?.e164WithPlus ?: row.rawMobile
        GlassDialog(
            onDismissRequest = { pendingReturnSentRow = null },
            title = "Sent?",
            confirmLabel = "Yes, Mark Sent",
            dismissLabel = "Not Yet",
            confirmTestTag = "send_queue_confirm_sent_button",
            onConfirm = {
                viewModel.markFeeQueueMessageSent(
                    schoolDocId = schoolDocId,
                    studentDocId = row.studentDocId,
                    studentName = row.student.name,
                    className = row.student.className,
                    section = row.student.section,
                    guardianName = row.guardianName,
                    guardianMobileE164 = e164,
                    messageType = row.messageType,
                    contextKey = row.contextKey,
                    messageText = row.messageText
                )
                pendingReturnSentRow = null
            }
        ) {
            Text(
                "Did you send the WhatsApp fee reminder to ${row.guardianName} ($e164) for ${row.student.name}? Mark as Sent to record the date and time.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    val activeBulkQueue = bulkQueueState
    if (activeBulkQueue != null && activeBulkQueue.isActive) {
        WhatsAppBulkQueueDialog(
            queueState = activeBulkQueue,
            sentLogs = uiState.feeMessageSentLogs,
            isHindi = uiState.phase10HindiLabels,
            onUpdateState = { bulkQueueState = it },
            onMarkItemSent = { item, finalText ->
                viewModel.logWhatsAppMessageSent(
                    schoolDocId = schoolDocId,
                    studentDocId = item.studentDocId,
                    studentName = item.studentName,
                    className = item.classSection.substringBefore("-"),
                    section = item.classSection.substringAfter("-", ""),
                    guardianName = item.guardianName,
                    rawMobile = item.rawMobile,
                    messageType = item.messageType,
                    contextDetail = item.contextKey,
                    messageText = finalText
                )
            },
            onDismiss = { bulkQueueState = null }
        )
    }

    if (showEditTemplatesDialog) {
        SchoolWhatsAppTemplatesDialog(
            initialTemplates = structure.messageTemplates,
            isOwner = uiState.isOwner,
            isHindi = uiState.phase10HindiLabels,
            onSaveTemplates = { updatedTemplates, onDone ->
                viewModel.saveOwnerWhatsAppTemplates(
                    schoolDocId = schoolDocId,
                    session = session,
                    templates = updatedTemplates
                ) { ok, _ -> onDone(ok) }
            },
            onDismiss = { showEditTemplatesDialog = false }
        )
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    WhatsAppIntentLauncher.copyToClipboard(context, label, text)
}
