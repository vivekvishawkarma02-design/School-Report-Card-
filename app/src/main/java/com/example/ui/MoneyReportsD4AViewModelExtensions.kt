package com.example.ui

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.domain.CashBookEntryRecord
import com.example.domain.FeeHandoverReportEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeePolicyEngine
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SalaryPayoutCsvEngine
import com.example.domain.StudentLifecycle
import com.example.util.CashBookVoucherPdfGenerator
import com.example.util.FeeDemandSlipPdfGenerator
import com.example.util.FeeHandoverPdfGenerator
import com.example.util.PdfExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

// =============================================================================
// D4-A MONEY REPORTS VIEWMODEL EXTENSIONS (READ-ONLY, ZERO FIRESTORE WRITES)
// All exports enforce defense-in-depth permission checks returning empty/error
// when caller lacks module view/export permission.
// =============================================================================

fun SchoolViewModel.generateFeeHandoverPdfPreview(
    schoolDocId: String,
    startDateIso: String,
    endDateIso: String,
    cashierUidFilter: String? = null
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!state.canViewFees) {
        emitMessage(p10Label(isHindi, "अनुमति नहीं: फीस देखने का अधिकार आवश्यक है।", "Permission denied: Fees view required"))
        return
    }
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val report = FeeHandoverReportEngine.buildReport(
        receipts = state.feeReceipts,
        schoolId = schoolDocId,
        session = state.filter.session,
        startDateIso = startDateIso,
        endDateIso = endDateIso,
        cashierUidFilter = cashierUidFilter
    )
    launchDocumentPdfJob(
        title = suiteUiFmt(isHindi, "फीस हैंडओवर • {0} – {1}", "Fee Handover • {0} to {1}", startDateIso, endDateIso),
        sizeLabel = "A4 Portrait"
    ) {
        FeeHandoverPdfGenerator.generate(
            context = appContext,
            school = school,
            report = report,
            isHindi = isHindi,
            canExport = true
        ) ?: error("Fee handover PDF export failed")
    }
}

fun SchoolViewModel.exportFeeHandoverCsvToUri(
    destinationUri: Uri,
    schoolDocId: String,
    startDateIso: String,
    endDateIso: String,
    cashierUidFilter: String? = null,
    tallyFormat: Boolean = false
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!state.canViewFees) {
        emitMessage(p10Label(isHindi, "अनुमति नहीं: फीस देखने का अधिकार आवश्यक है।", "Permission denied: Fees view required"))
        return
    }
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val report = FeeHandoverReportEngine.buildReport(
        receipts = state.feeReceipts,
        schoolId = schoolDocId,
        session = state.filter.session,
        startDateIso = startDateIso,
        endDateIso = endDateIso,
        cashierUidFilter = cashierUidFilter
    )
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            val csv = if (tallyFormat) {
                FeeHandoverReportEngine.buildTallyVoucherCsv(report, canExport = true)
            } else {
                FeeHandoverReportEngine.buildStandardCsv(school.name, report, canExport = true)
            }
            if (csv.isEmpty()) false else PdfExportHelper.writeTextToUri(appContext, csv, destinationUri)
        }
        val kind = if (tallyFormat) p10Label(isHindi, "टैली/सीए वाउचर CSV", "Tally/CA Voucher CSV") else p10Label(isHindi, "फीस हैंडओवर CSV", "Fee Handover CSV")
        emitMessage(
            if (ok) p10Fmt(isHindi, "{0} एक्सपोर्ट हुई ({1} रसीदें)।", "Exported {0} ({1} receipts)", kind, report.activeReceipts.size)
            else p10Fmt(isHindi, "{0} एक्सपोर्ट विफल रहा।", "Failed to export {0}", kind)
        )
    }
}

fun SchoolViewModel.generateFeeDemandSlips4UpPdfPreview(
    schoolDocId: String,
    classNameFilter: String?,
    sectionFilter: String?,
    monthCodeFilter: String?,
    headTypeFilter: FeeHeadType?,
    withLateFineOnly: Boolean = false
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!state.canViewFees) {
        emitMessage(p10Label(isHindi, "अनुमति नहीं: फीस देखने का अधिकार आवश्यक है।", "Permission denied: Fees view required"))
        return
    }
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val struct = state.feeStructureForSchool(schoolDocId, state.filter.session)
    val studentsWithDocIds = state.allStudents
        .filter {
            it.schoolId == schLongId &&
                it.session.equals(state.filter.session, ignoreCase = true) &&
                StudentLifecycle.isActive(it)
        }
        .mapNotNull { st ->
            val docId = state.studentDocIdFor(st.id)
            if (docId.isBlank()) null else docId to st
        }
    val overridesMap = state.studentFeeOverrides
        .filter { it.schoolId == schoolDocId && it.session.equals(state.filter.session, ignoreCase = true) }
        .associateBy { it.studentId }
    val policy = state.feePolicyForSchool(schoolDocId)
    val calendar = state.calendarForSchool(schoolDocId, state.filter.session)
    val todayIso = LeaveSubDateUtils.todayIso()
    val rows = FeeReportsAndQueueEngine.buildDuesList(
        studentsWithDocIds = studentsWithDocIds,
        schoolDocId = schoolDocId,
        schoolName = school.name,
        structure = struct,
        overridesByStudentDocId = overridesMap,
        receipts = state.feeReceipts,
        classNameFilter = classNameFilter,
        sectionFilter = sectionFilter,
        monthFilter = monthCodeFilter,
        feeHeadFilter = headTypeFilter,
        policy = policy,
        todayIso = todayIso,
        schoolCalendar = calendar,
        withLateFineOnly = withLateFineOnly
    )
    // Pull due date strictly from existing FeePolicyEngine if late-fine policy enabled
    val dueDateIso = if (policy.lateFinePolicy.enabled && !monthCodeFilter.isNullOrBlank()) {
        FeePolicyEngine.resolveMonthlyHeadDueDateIso(
            session = state.filter.session,
            monthCode = monthCodeFilter,
            headKey = (headTypeFilter ?: FeeHeadType.TUITION).wireKey,
            lateFineSpec = policy.lateFinePolicy
        )
    } else {
        ""
    }
    val filterTitle = listOfNotNull(
        classNameFilter?.takeIf { it.isNotBlank() }?.let { "Class $it" },
        sectionFilter?.takeIf { it.isNotBlank() }?.let { "Sec $it" }
    ).joinToString(" • ").ifBlank { suiteUiStr(isHindi, "सभी कक्षाएँ", "All Classes") }

    val orgId = state.activeOrg?.id.orEmpty()
    val savedUpiCfg = if (com.example.data.cloud.LaunchSuiteFeatureFlags.isUpiSlipQrEnabled()) {
        offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId).takeIf { it.isValidForQr }
    } else {
        null
    }
    val savedSlipDesign = offlinePrefs.loadFeeSlipDesignSettings(orgId, schoolDocId)
    launchDocumentPdfJob(
        title = suiteUiFmt(isHindi, "4-अप डिमांड स्लिप • {0} ({1})", "4-up Demand Slips • {0} ({1})", filterTitle, rows.size),
        sizeLabel = "A4 4-up"
    ) {
        FeeDemandSlipPdfGenerator.generate(
            context = appContext,
            request = FeeDemandSlipPdfGenerator.Request(
                school = school,
                session = state.filter.session,
                asOfDateIso = todayIso,
                dueDateIso = dueDateIso,
                rows = rows,
                isHindi = isHindi,
                upiConfig = savedUpiCfg,
                orgId = orgId,
                schoolDocId = schoolDocId,
                designSettings = savedSlipDesign
            ),
            canExport = true
        ) ?: error("Demand slip PDF export failed")
    }
}

fun SchoolViewModel.generateCashBookPaymentVoucherPdfPreview(
    entry: CashBookEntryRecord
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (!state.canViewCashBook) {
        emitMessage(p10Label(isHindi, "अनुमति नहीं: रोकड़ बही देखने का अधिकार आवश्यक है।", "Permission denied: Cash Book view required"))
        return
    }
    val school = state.schoolRecordsByDocId[entry.schoolId]?.toSchoolEntity() ?: state.activeSchool
    launchDocumentPdfJob(
        title = suiteUiFmt(isHindi, "भुगतान वाउचर • {0}", "Payment Voucher • {0}", entry.category),
        sizeLabel = "A5 Landscape"
    ) {
        CashBookVoucherPdfGenerator.generate(
            context = appContext,
            school = school,
            entry = entry,
            isHindi = isHindi,
            canExport = true
        ) ?: error("Payment voucher PDF export failed")
    }
}

/**
 * Generates and saves Bank NEFT/IMPS Payout CSV for ready-to-pay (`PENDING`) staff records.
 * Strictly gated behind `canViewSalary`. Never logs bank details or PII.
 */
fun SchoolViewModel.exportSalaryBankPayoutCsvFile(
    yearMonth: String,
    onReady: (File) -> Unit
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.canViewSalary) {
        emitMessage(p10Label(hi, "अनुमति नहीं: वेतन देखने का अधिकार आवश्यक है।", "Permission denied: Salary view required"))
        return
    }
    val schoolDocId = state.activeSchoolDocId
    val schoolName = state.activeSchool.name
    val result = SalaryPayoutCsvEngine.buildPayoutCsv(
        records = state.salaryMonthlyRecords,
        schoolId = schoolDocId,
        yearMonth = yearMonth,
        schoolName = schoolName,
        canExportSalary = true
    )
    if (result.csvContent.isEmpty()) {
        emitMessage(p10Label(hi, "कोई वेतन भुगतान CSV नहीं बनी।", "No salary payout CSV generated"))
        return
    }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            val dir = File(appContext.cacheDir, "reports").apply { mkdirs() }
            File(dir, "Salary_NEFT_Payout_${yearMonth}.csv").apply {
                writeText(result.csvContent, Charsets.UTF_8)
            }
        }
        emitMessage(
            p10Fmt(
                hi,
                "बैंक भुगतान CSV तैयार ({0} स्टाफ) • नोट: बैंक खाता व आईएफएससी डेटा उपलब्ध नहीं",
                "Bank payout CSV ready ({0} staff) • Note: Bank A/C & IFSC data not found",
                result.rows.size
            )
        )
        onReady(file)
    }
}
