package com.example.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.FeeHandoverReportEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.domain.WhatsAppMessageType
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateLocalized
import com.example.ui.design.formatIstDateTime
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.WhatsAppIntentLauncher

private enum class FeeReportSubView(val en: String, val hi: String) {
    DAY_COLLECTION("Day Collection", "दैनिक संग्रह"),
    DUES_LIST("Dues List", "बकाया सूची"),
    CONCESSIONS("Concessions", "छूट रिपोर्ट"),
    OPTIONAL_SALES("Optional Sales", "अतिरिक्त बिक्री"),
    AUDIT_LOG("Audit Log", "ऑडिट लॉग")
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
    val isHindi = uiState.phase10HindiLabels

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
    val exportHandoverCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportFeeHandoverCsvToUri(
                destinationUri = uri,
                schoolDocId = schoolDocId,
                startDateIso = startDateIso,
                endDateIso = endDateIso,
                tallyFormat = false
            )
        }
    }
    val exportTallyCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportFeeHandoverCsvToUri(
                destinationUri = uri,
                schoolDocId = schoolDocId,
                startDateIso = startDateIso,
                endDateIso = endDateIso,
                tallyFormat = true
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

    val reportsBottomPadding = rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_fee_reports_tab"),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            end = DesignTokens.Spacing.screenHorizontal,
            bottom = reportsBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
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
                        label = p10Label(isHindi, sub.hi, sub.en),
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
                        title = p10Label(isHindi, "दैनिक संग्रह रजिस्टर", "Day Collection Register"),
                        subtitle = "${formatIstDateLocalized(startDateIso, isHindi)} – ${formatIstDateLocalized(endDateIso, isHindi)}",
                        leadingIcon = Icons.Default.AccountBalanceWallet,
                        keyLabel = p10Label(isHindi, "कुल शुद्ध संग्रह", "Total Net Collected"),
                        keyValue = formatIndianRupees(summary.totalNetCollected),
                        badgeText = p10Label(isHindi, "${summary.activeReceipts.size} रसीदें", "${summary.activeReceipts.size} Receipts"),
                        keyColor = semanticColorsFor(StatusTone.SUCCESS).content,
                        details = buildList {
                            PaymentMode.entries.forEach { mode ->
                                add(SummaryDetailMetric(mode.label, formatIndianRupees(summary.totalByMode[mode] ?: 0)))
                            }
                            add(SummaryDetailMetric(p10Label(isHindi, "छूट", "Concession"), formatIndianRupees(summary.totalConcessionGiven)))
                            if (summary.totalLateFineCollected > 0) {
                                add(SummaryDetailMetric(p10Label(isHindi, "विलंब शुल्क", "Late Fine"), formatIndianRupees(summary.totalLateFineCollected)))
                            }
                            if (summary.totalOneTimeCollected > 0) {
                                add(SummaryDetailMetric(p10Label(isHindi, "एकमुश्त शुल्क", "One-Time"), formatIndianRupees(summary.totalOneTimeCollected)))
                            }
                            if (summary.totalRefundableCautionCollected > 0) {
                                add(SummaryDetailMetric(p10Label(isHindi, "वापसी धरोहर", "Caution (Ref)"), formatIndianRupees(summary.totalRefundableCautionCollected)))
                            }
                            add(
                                SummaryDetailMetric(
                                    p10Label(isHindi, "रद्द रसीदें", "Cancelled"),
                                    "${summary.cancelledReceipts.size}",
                                    accentColor = if (summary.cancelledReceipts.isNotEmpty()) semanticColorsFor(StatusTone.ERROR).content else null
                                )
                            )
                        },
                        extraContent = {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                                if (tight) {
                                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        GlassTextField(
                                            value = startDateIso,
                                            onValueChange = { startDateIso = it },
                                            label = p10Label(isHindi, "प्रारंभ तिथि", "From Date"),
                                            placeholder = if (isHindi) "उदा. 2026-04-01" else "e.g. 2026-04-01"
                                        )
                                        GlassTextField(
                                            value = endDateIso,
                                            onValueChange = { endDateIso = it },
                                            label = p10Label(isHindi, "अंतिम तिथि", "To Date"),
                                            placeholder = if (isHindi) "उदा. 2026-04-30" else "e.g. 2026-04-30"
                                        )
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = startDateIso,
                                                onValueChange = { startDateIso = it },
                                                label = p10Label(isHindi, "प्रारंभ तिथि", "From Date"),
                                                placeholder = if (isHindi) "उदा. 2026-04-01" else "e.g. 2026-04-01"
                                            )
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            GlassTextField(
                                                value = endDateIso,
                                                onValueChange = { endDateIso = it },
                                                label = p10Label(isHindi, "अंतिम तिथि", "To Date"),
                                                placeholder = if (isHindi) "उदा. 2026-04-30" else "e.g. 2026-04-30"
                                            )
                                        }
                                    }
                                }
                            }
                            PrimaryButton(
                                text = p10Label(isHindi, "A4 PDF रिपोर्ट", "A4 PDF Report"),
                                leadingIcon = Icons.Default.PictureAsPdf,
                                isHindi = isHindi,
                                onClick = {
                                    viewModel.generateDayCollectionRegisterPdfPreview(
                                        schoolDocId = schoolDocId,
                                        startDateIso = startDateIso,
                                        endDateIso = endDateIso
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("fee_report_day_collection_pdf_button")
                            )
                        }
                    )
                }

                if (uiState.canViewFees) {
                    item {
                        val handoverReport = remember(uiState.feeReceipts, schoolDocId, session, startDateIso, endDateIso) {
                            FeeHandoverReportEngine.buildReport(
                                receipts = uiState.feeReceipts,
                                schoolId = schoolDocId,
                                session = session,
                                startDateIso = startDateIso,
                                endDateIso = endDateIso
                            )
                        }
                        FeeHandoverCard(
                            report = handoverReport,
                            isHindi = isHindi,
                            onExportPdf = {
                                viewModel.generateFeeHandoverPdfPreview(
                                    schoolDocId = schoolDocId,
                                    startDateIso = startDateIso,
                                    endDateIso = endDateIso
                                )
                            },
                            onExportStandardCsv = {
                                exportHandoverCsvLauncher.launch("fee_handover_${startDateIso}_${endDateIso}.csv")
                            },
                            onExportTallyCsv = {
                                exportTallyCsvLauncher.launch("fee_tally_vouchers_${startDateIso}_${endDateIso}.csv")
                            }
                        )
                    }
                }

                item {
                    InfoCard {
                        AdaptiveTitleText(
                            text = p10Label(
                                isHindi,
                                "जारी रसीदें (${summary.activeReceipts.size})",
                                "Issued Receipts (${summary.activeReceipts.size})"
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (summary.activeReceipts.isEmpty()) {
                            DesignEmptyState(
                                title = p10Label(isHindi, "कोई रसीद जारी नहीं हुई", "No Issued Receipts"),
                                message = p10Label(
                                    isHindi,
                                    "इस तिथि सीमा में कोई रसीद जारी नहीं की गई।",
                                    "No receipts were issued in this date range."
                                ),
                                icon = Icons.Default.ReceiptLong,
                                isHindi = isHindi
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
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = isHindi)
                                        )
                                        Text(
                                            "${formatIstDateLocalized(r.receiptDateIso, isHindi)} • ${r.paymentMode.label} • ${p10Label(isHindi, "छूट", "Conc")}: ${formatIndianRupees(r.concessionAmount)} • ${r.receivedByName}",
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                                            color = colors.textSecondary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            formatIndianRupees(r.amountPaid),
                                            fontWeight = FontWeight.Bold,
                                            color = semanticColorsFor(StatusTone.SUCCESS).content
                                        )
                                        IconButton(
                                            onClick = { viewModel.generateFeeReceiptPdfPreview(r) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = p10Label(isHindi, "रसीद पीडीएफ़", "A5 Receipt PDF"))
                                        }
                                    }
                                }
                                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
                            }
                        }

                        if (summary.cancelledReceipts.isNotEmpty()) {
                            val errContent = semanticColorsFor(StatusTone.ERROR).content
                            Text(
                                p10Label(
                                    isHindi,
                                    "रद्द की गई रसीदें (${summary.cancelledReceipts.size}):",
                                    "Cancelled Receipts Shown Separately (${summary.cancelledReceipts.size}):"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = errContent
                            )
                            summary.cancelledReceipts.forEach { r ->
                                Text(
                                    text = "${r.receiptNumber} • ${r.studentName} (${r.className}-${r.section}) • ${formatIndianRupees(r.amountPaid)} • ${p10Label(isHindi, "कारण", "Reason")}: ${r.cancelReason} (${r.cancelledByName})",
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                                    color = errContent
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
                        title = p10Label(isHindi, "बकाया सूची रिपोर्ट", "Dues List Report"),
                        subtitle = p10Label(isHindi, "${duesRows.size} छात्र मेल खाते हैं", "${duesRows.size} Students matching filter"),
                        leadingIcon = Icons.Default.Warning,
                        keyLabel = if (totalLateFineDue > 0) {
                            p10Label(isHindi, "कुल बकाया (विलंब शुल्क सहित ${formatIndianRupees(grandTotalWithLateFine)})", "Total Dues (Incl. Fine ${formatIndianRupees(grandTotalWithLateFine)})")
                        } else {
                            p10Label(isHindi, "कुल बकाया राशि", "Total Outstanding Dues")
                        },
                        keyValue = formatIndianRupees(grandTotalDue),
                        isWarning = grandTotalDue > 0,
                        keyColor = if (grandTotalDue > 0) semanticColorsFor(StatusTone.ERROR).content else semanticColorsFor(StatusTone.SUCCESS).content,
                        details = if (totalLateFineDue > 0) {
                            listOf(
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "विलंब शुल्क (अनुमानित)", "Est. Late Fine"),
                                    value = formatIndianRupees(totalLateFineDue)
                                ),
                                SummaryDetailMetric(
                                    label = p10Label(isHindi, "कुल देय", "With Late Fine"),
                                    value = formatIndianRupees(grandTotalWithLateFine)
                                )
                            )
                        } else emptyList(),
                        extraContent = {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SecondaryButton(
                                    text = p10Label(isHindi, "CSV निर्यात", "Export CSV"),
                                    leadingIcon = Icons.Default.Download,
                                    isHindi = isHindi,
                                    onClick = { exportDuesCsvLauncher.launch("fee_dues_${session}.csv") },
                                    modifier = Modifier.testTag("fee_report_dues_csv_button")
                                )
                                PrimaryButton(
                                    text = p10Label(isHindi, "A4 बकाया PDF", "A4 Dues PDF"),
                                    leadingIcon = Icons.Default.PictureAsPdf,
                                    isHindi = isHindi,
                                    onClick = {
                                        viewModel.generateDuesListPdfPreview(
                                            schoolDocId = schoolDocId,
                                            classNameFilter = duesClassFilter,
                                            sectionFilter = duesSectionFilter,
                                            monthCodeFilter = duesMonthFilter,
                                            headTypeFilter = duesHeadFilter
                                        )
                                    },
                                    modifier = Modifier.testTag("fee_report_dues_pdf_button")
                                )
                                if (uiState.canViewFees) {
                                    SecondaryButton(
                                        text = p10Label(isHindi, "4-अप डिमांड स्लिप", "4-up Demand Slips"),
                                        leadingIcon = Icons.Default.PictureAsPdf,
                                        isHindi = isHindi,
                                        onClick = {
                                            viewModel.generateFeeDemandSlips4UpPdfPreview(
                                                schoolDocId = schoolDocId,
                                                classNameFilter = duesClassFilter,
                                                sectionFilter = duesSectionFilter,
                                                monthCodeFilter = duesMonthFilter,
                                                headTypeFilter = duesHeadFilter,
                                                withLateFineOnly = duesWithLateFineOnly
                                            )
                                        },
                                        modifier = Modifier.testTag("fee_report_demand_slips_4up_button")
                                    )
                                }
                            }
                        }
                    )
                }

                item {
                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "बकाया फ़िल्टर", "Filter Dues List"),
                        subtitle = listOfNotNull(
                            duesClassFilter ?: p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
                            duesMonthFilter ?: p10Label(isHindi, "सभी माह", "All Months"),
                            duesHeadFilter?.shortLabel ?: p10Label(isHindi, "सभी मद", "All Heads")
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
                                label = p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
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
                                label = p10Label(isHindi, "सभी माह", "All Months"),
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
                                label = p10Label(isHindi, "सभी मद", "All Heads"),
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
                        DesignEmptyState(
                            title = p10Label(isHindi, "कोई बकाया नहीं", "No Pending Dues"),
                            message = p10Label(
                                isHindi,
                                "चयनित फ़िल्टर के लिए सभी छात्रों का शुल्क जमा है।",
                                "All matching students are paid up for the selected filters."
                            ),
                            icon = Icons.Default.CheckCircle,
                            isHindi = isHindi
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
                                val dueMonthsLabel = row.dueMonths.joinToString(", ").ifBlank { p10Label(isHindi, "वर्तमान सत्र", "Current Session") }
                                val msgText = FeeReportsAndQueueEngine.fillMessageTemplate(
                                    template = structure.messageTemplates.feeDueTemplate,
                                    guardianName = row.student.fatherName.ifBlank { row.student.motherName },
                                    studentName = row.student.name,
                                    classSection = "${row.student.className}-${row.student.section}",
                                    amountRs = row.totalDueAmount,
                                    monthsText = dueMonthsLabel,
                                    schoolName = uiState.activeSchool.name
                                )

                                InfoCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${row.student.name} (${row.student.className}-${row.student.section}, Adm ${row.student.admNo})",
                                            fontWeight = FontWeight.Bold,
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = isHindi),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            p10Label(isHindi, "बकाया: ${formatIndianRupees(row.totalDueAmount)}", "Due: ${formatIndianRupees(row.totalDueAmount)}"),
                                            fontWeight = FontWeight.Bold,
                                            color = semanticColorsFor(StatusTone.ERROR).content
                                        )
                                    }
                                    val breakdownLine = buildString {
                                        if (prevSessionDue > 0) append("${p10Label(isHindi, "पिछला सत्र", "Prev. Session")}: ${formatIndianRupees(prevSessionDue)} • ")
                                        append("${p10Label(isHindi, "ट्यूशन", "Tuition")}: ${formatIndianRupees(tuitionDue)} • ${p10Label(isHindi, "परिवहन", "Transport")}: ${formatIndianRupees(transportDue)} • ${p10Label(isHindi, "परीक्षा", "Exam")}: ${formatIndianRupees(examDue)}")
                                        if (row.lateFineAmount > 0) {
                                            append(" • ${p10Label(isHindi, "विलंब शुल्क", "Late Fine")}: ${formatIndianRupees(row.lateFineAmount)} (${p10Label(isHindi, "कुल", "With Fine")}: ${formatIndianRupees(row.totalWithLateFineAmount)})")
                                        }
                                    }
                                    Text(
                                        breakdownLine,
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi)
                                    )
                                    Text(
                                        p10Label(
                                            isHindi,
                                            "बकाया माह: $dueMonthsLabel • मोबाइल: ${row.student.mobile.ifBlank { "—" }}",
                                            "Months Due: $dueMonthsLabel • Guardian Mob: ${row.student.mobile.ifBlank { "—" }}"
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                                        color = colors.textSecondary
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        SecondaryButton(
                                            text = p10Label(isHindi, "A5 बकाया पर्ची", "A5 Dues Slip"),
                                            leadingIcon = Icons.Default.PictureAsPdf,
                                            isHindi = isHindi,
                                            onClick = { viewModel.generateStudentDuesSlipPdfPreview(row.student) }
                                        )
                                        SecondaryButton(
                                            text = p10Label(isHindi, "संदेश कॉपी", "Copy Message"),
                                            leadingIcon = Icons.Default.ContentCopy,
                                            isHindi = isHindi,
                                            onClick = {
                                                WhatsAppIntentLauncher.copyToClipboard(context, "Fee Dues Reminder", msgText)
                                                viewModel.emitMessage(
                                                    p10Label(
                                                        isHindi,
                                                        "${row.student.name} के लिए बकाया संदेश कॉपी हुआ",
                                                        "Copied dues message for ${row.student.name}"
                                                    )
                                                )
                                            }
                                        )
                                        SecondaryButton(
                                            text = "SMS",
                                            leadingIcon = Icons.Default.Sms,
                                            isHindi = isHindi,
                                            onClick = {
                                                val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                                    data = Uri.parse("smsto:${Uri.encode(row.student.mobile)}")
                                                    putExtra("sms_body", msgText)
                                                }
                                                runCatching { context.startActivity(smsIntent) }
                                            }
                                        )
                                        PrimaryButton(
                                            text = "WhatsApp",
                                            leadingIcon = Icons.AutoMirrored.Filled.Send,
                                            isHindi = isHindi,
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
                        title = p10Label(isHindi, "छूट रिपोर्ट", "Concession Report"),
                        subtitle = p10Label(isHindi, "छूट वाली ${concRows.size} रसीदें", "${concRows.size} Receipts with concession"),
                        leadingIcon = Icons.Default.LocalOffer,
                        keyLabel = p10Label(isHindi, "कुल दी गई छूट", "Total Concession Granted"),
                        keyValue = formatIndianRupees(totalConc),
                        keyColor = semanticColorsFor(StatusTone.SUCCESS).content,
                        extraContent = {
                            PrimaryButton(
                                text = p10Label(isHindi, "A4 PDF रिपोर्ट", "A4 PDF Report"),
                                leadingIcon = Icons.Default.PictureAsPdf,
                                isHindi = isHindi,
                                onClick = { viewModel.generateConcessionReportPdfPreview(schoolDocId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("fee_report_concession_pdf_button")
                            )
                        }
                    )
                }

                item {
                    InfoCard {
                        if (concRows.isEmpty()) {
                            DesignEmptyState(
                                title = p10Label(isHindi, "कोई छूट दर्ज नहीं", "No Concessions Recorded"),
                                message = p10Label(
                                    isHindi,
                                    "इस सत्र के लिए अभी तक कोई छूट नहीं दी गई है।",
                                    "No concessions have been granted for this session."
                                ),
                                icon = Icons.Default.LocalOffer,
                                isHindi = isHindi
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
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = isHindi),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Remark: ${row.remark} • Given by: ${row.givenByName}" +
                                                if (row.approvedByAdminName.isNotBlank()) " • Approved by: ${row.approvedByAdminName}" else "",
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text(
                                        formatIndianRupees(row.concessionAmount),
                                        fontWeight = FontWeight.Bold,
                                        color = semanticColorsFor(StatusTone.SUCCESS).content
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
                        title = p10Label(isHindi, "अतिरिक्त सामग्री बिक्री रिपोर्ट", "Optional-Item Sales Report"),
                        subtitle = p10Label(isHindi, "${salesRows.size} कैटलॉग आइटम बिके", "${salesRows.size} Catalogue items sold"),
                        leadingIcon = Icons.Default.ShoppingBag,
                        keyLabel = p10Label(isHindi, "कुल बिक्री राजस्व", "Total Sales Revenue"),
                        keyValue = formatIndianRupees(totalRevenue),
                        extraContent = {
                            PrimaryButton(
                                text = p10Label(isHindi, "A4 PDF रिपोर्ट", "A4 PDF Report"),
                                leadingIcon = Icons.Default.PictureAsPdf,
                                isHindi = isHindi,
                                onClick = { viewModel.generateOptionalSalesReportPdfPreview(schoolDocId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("fee_report_optional_sales_pdf_button")
                            )
                        }
                    )
                }

                item {
                    InfoCard {
                        if (salesRows.isEmpty()) {
                            DesignEmptyState(
                                title = p10Label(isHindi, "कोई अतिरिक्त बिक्री नहीं", "No Optional Sales Yet"),
                                message = p10Label(
                                    isHindi,
                                    "वसूली के बाद कैटलॉग और अतिरिक्त आइटम की बिक्री यहाँ दिखेगी।",
                                    "Catalogue and custom item sales appear here once collected."
                                ),
                                icon = Icons.Default.ShoppingBag,
                                isHindi = isHindi
                            )
                        } else {
                            salesRows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            row.itemName,
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = isHindi),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            p10Label(
                                                isHindi,
                                                "बिकी मात्रा: ${row.totalQuantitySold} • रसीदें: ${row.receiptCount}",
                                                "Quantity Sold: ${row.totalQuantitySold} • Receipts: ${row.receiptCount}"
                                            ),
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text(formatIndianRupees(row.totalNetCollected), fontWeight = FontWeight.Bold)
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
                    InfoCard {
                        AdaptiveTitleText(
                            text = p10Label(
                                isHindi,
                                "शुल्क ऑडिट लॉग (${logs.size} प्रविष्टियाँ)",
                                "Fee Audit Log (${logs.size} Entries)"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (logs.isEmpty()) {
                            DesignEmptyState(
                                title = p10Label(isHindi, "ऑडिट लॉग खाली है", "Audit Log Empty"),
                                message = p10Label(
                                    isHindi,
                                    "शुल्क परिवर्तन, रसीदें और रद्दीकरण यहाँ दर्ज होते हैं।",
                                    "Fee changes, receipts, and cancellations are logged here."
                                ),
                                icon = Icons.Default.History,
                                isHindi = isHindi
                            )
                        } else {
                            logs.forEach { log ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${log.action} • ${log.summary}",
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val actorLabel = com.example.domain.AuthorDisplayHelper.resolveAuthorName(
                                        authorUid = log.actorUid,
                                        storedName = log.actorName,
                                        deletedUserUids = uiState.deletedUserUids
                                    )
                                    val timeStr = formatIstDateTime(log.clientCreatedAtMs, isHindi)
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "$actorLabel द्वारा • $timeStr",
                                            "By $actorLabel • $timeStr"
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                                        color = colors.textSecondary
                                    )
                                }
                                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.45f))
                            }
                            if (uiState.hasMoreFeeAuditLogs) {
                                SecondaryButton(
                                    text = if (uiState.isLoadingMoreFeeAuditLogs) {
                                        p10Label(isHindi, "लोड हो रहा है...", "Loading...")
                                    } else {
                                        p10Label(isHindi, "और लोड करें", "Load more")
                                    },
                                    onClick = { viewModel.loadMoreFeeAuditLogs() },
                                    enabled = !uiState.isLoadingMoreFeeAuditLogs,
                                    isHindi = isHindi,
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
