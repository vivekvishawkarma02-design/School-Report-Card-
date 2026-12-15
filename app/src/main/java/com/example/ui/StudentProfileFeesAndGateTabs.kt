package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.BirthdayPersonType
import com.example.domain.EntityLookup
import com.example.domain.FeeHeadType
import com.example.domain.FeeReceiptRecord
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.PromotionEngine
import com.example.domain.SchoolBirthdayConfig
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.TransportEngine
import com.example.domain.TransportResolvedDisplay
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

// =============================================================================
// TAB 2: FEES (STRICTLY VIEW-ONLY — Collect Fee opens Fee Management preselected)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentProfileFeesViewOnlyTab(
    student: StudentEntity,
    stuDocKey: String,
    schoolDocId: String,
    feeAccountSummary: StudentFeeAccountSummary?,
    uiState: SchoolUiState,
    isHindi: Boolean,
    onOpenFeeManagement: () -> Unit,
    onOpenFeeRegister: () -> Unit = {},
    onOpenReceiptPdf: (FeeReceiptRecord) -> Unit = {}
) {
    val account = feeAccountSummary ?: remember(student, uiState.feeStructures, uiState.studentFeeOverrides, uiState.feeReceipts) {
        uiState.computeStudentFeeAccount(student)
    }
    val override = remember(stuDocKey, schoolDocId, student.session, uiState.studentFeeOverrides) {
        uiState.feeOverrideForStudent(stuDocKey, schoolDocId, student.session)
    }
    val studentReceipts = remember(stuDocKey, schoolDocId, student.session, uiState.feeReceipts) {
        uiState.feeReceipts
            .filter {
                it.schoolId == schoolDocId &&
                    it.session.equals(student.session, ignoreCase = true) &&
                    it.studentId == stuDocKey
            }
            .sortedWith(
                compareByDescending<FeeReceiptRecord> { it.receiptDateIso }
                    .thenByDescending { it.sequenceNo }
            )
    }

    var showAllCells by rememberSaveable { mutableStateOf(false) }
    var showAllReceipts by rememberSaveable { mutableStateOf(false) }

    val bottomPadding = rememberScrollBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = bottomPadding)
            .testTag("profile_fees_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary actions: jump to Fee Management or Fee Register preselected to this student
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassButton(
                text = if (uiState.canEditFees) {
                    if (isHindi) "शुल्क जमा करें" else "Collect fee"
                } else {
                    if (isHindi) "शुल्क प्रबंधन में खोलें" else "Open in Fee Management"
                },
                onClick = onOpenFeeManagement,
                leadingIcon = Icons.Default.AccountBalanceWallet,
                variant = GlassButtonVariant.Primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_collect_fee_btn")
            )
            GlassButton(
                text = if (isHindi) "शुल्क रजिस्टर में रसीदें देखें" else "Open in Fee Register",
                onClick = onOpenFeeRegister,
                leadingIcon = Icons.Default.Description,
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_open_fee_register_btn")
            )
        }

        val appColors = AppTheme.colors

        // Summary Totals Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_fees_summary_card")
        ) {
            SectionHeader(
                title = if (isHindi) "शुल्क सारांश (केवल देखने हेतु)" else "Fee Summary (View-Only)"
            )
            Spacer(modifier = Modifier.height(8.dp))
            ProfileKeyValueRow(
                label = if (isHindi) "कुल निर्धारित शुल्क" else "Total Scheduled",
                value = formatIndianRupees(account.totalScheduledFee)
            )
            ProfileKeyValueRow(
                label = if (isHindi) "कुल जमा राशि" else "Total Paid",
                value = formatIndianRupees(account.totalPaidOnGrid)
            )
            if (account.totalConcessionOnGrid > 0) {
                ProfileKeyValueRow(
                    label = if (isHindi) "कुल छूट" else "Total Concession",
                    value = formatIndianRupees(account.totalConcessionOnGrid)
                )
            }
            val prevDuePaid = account.previousSessionDueCell?.paidAmount ?: 0
            if (prevDuePaid > 0) {
                ProfileKeyValueRow(
                    label = if (isHindi) "पिछला सत्र बकाया जमा" else "Previous Session Due Paid",
                    value = formatIndianRupees(prevDuePaid)
                )
            }
            ProfileKeyValueRow(
                label = if (isHindi) "कुल शेष बकाया" else "Total Remaining Due",
                value = formatIndianRupees(account.totalRemainingDue),
                highlightWarning = account.totalRemainingDue > 0
            )
        }

        // Concessions & Overrides (View-only)
        if (override != null && (override.cellOverrides.isNotEmpty() || override.previousSessionDueAmount > 0 || override.remark.isNotBlank())) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_fees_overrides_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "छूट व विशेष शुल्क नियम" else "Concessions & Overrides"
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (override.previousSessionDueAmount > 0) {
                    ProfileKeyValueRow(
                        label = override.previousSessionDueLabel.ifBlank { if (isHindi) "पिछले सत्र का बकाया" else "Previous Session Due" },
                        value = formatIndianRupees(override.previousSessionDueAmount)
                    )
                }
                if (override.remark.isNotBlank()) {
                    ProfileKeyValueRow(
                        label = if (isHindi) "टिप्पणी" else "Remark",
                        value = override.remark
                    )
                }
                override.cellOverrides.entries.take(5).forEach { (key, amt) ->
                    ProfileKeyValueRow(
                        label = key,
                        value = formatIndianRupees(amt)
                    )
                }
            }
        }

        // Monthly Fee Grid Summary (capped to 5 with See all)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_fees_grid_card")
        ) {
            val allCells = account.allCells
            SectionHeader(
                title = if (isHindi) "मासिक व मदवार शुल्क (${allCells.size})" else "Monthly & Head-wise Grid (${allCells.size})"
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (allCells.isEmpty()) {
                Text(
                    text = if (isHindi) "इस कक्षा के लिए अभी कोई शुल्क संरचना सेट नहीं है।" else "No fee structure configured for this class yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val visibleCells = if (showAllCells) allCells else allCells.take(5)
                visibleCells.forEach { cell ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${cell.headType.label} • ${cell.monthCode}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Scheduled ${formatIndianRupees(cell.scheduledAmount)} • Paid ${formatIndianRupees(cell.paidAmount)}" +
                                    if (cell.concessionAllocated > 0) " • Conc ${formatIndianRupees(cell.concessionAllocated)}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (cell.remainingDue > 0) "Due ${formatIndianRupees(cell.remainingDue)}" else cell.state.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (cell.remainingDue > 0) appColors.warningMoneyDue else appColors.positiveAmount
                        )
                    }
                }
                if (allCells.size > 5) {
                    GlassButton(
                        text = if (showAllCells) {
                            if (isHindi) "कम दिखाएँ" else "Show less"
                        } else {
                            if (isHindi) "सभी देखें (${allCells.size})" else "See all (${allCells.size})"
                        },
                        onClick = { showAllCells = !showAllCells },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("profile_fees_see_all_cells_btn")
                    )
                }
            }
        }

        // Receipts List (capped to 5 with See all)
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_fees_receipts_card")
        ) {
            SectionHeader(
                title = if (isHindi) "रसीदें (${studentReceipts.size})" else "Receipts (${studentReceipts.size})"
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (studentReceipts.isEmpty()) {
                Text(
                    text = if (isHindi) "इस सत्र में कोई शुल्क रसीद दर्ज नहीं है।" else "No fee receipts recorded for this student in this session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val visibleReceipts = if (showAllReceipts) studentReceipts else studentReceipts.take(5)
                visibleReceipts.forEach { receipt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm))
                            .clickable { onOpenReceiptPdf(receipt) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("profile_fee_receipt_row_${receipt.receiptNumber}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${receipt.receiptNumber} • ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(receipt.receiptDateIso, isHindi)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${receipt.paymentMode.label}" +
                                    if (receipt.isCancelled) " • CANCELLED" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (receipt.isCancelled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatIndianRupees(receipt.amountPaid),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (receipt.isCancelled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = if (isHindi) "रसीद PDF" else "Receipt PDF",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (studentReceipts.size > 5) {
                    GlassButton(
                        text = if (showAllReceipts) {
                            if (isHindi) "कम दिखाएँ" else "Show less"
                        } else {
                            if (isHindi) "सभी रसीदें देखें (${studentReceipts.size})" else "See all (${studentReceipts.size})"
                        },
                        onClick = { showAllReceipts = !showAllReceipts },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("profile_fees_see_all_receipts_btn")
                    )
                }
            }
        }
    }
}

// =============================================================================
// TAB 5: TRANSPORT (Route, Stop, Active Months, Transport Dues, Edit Transport)
// =============================================================================
@Composable
internal fun StudentProfileTransportTab(
    student: StudentEntity,
    transportDisplay: TransportResolvedDisplay?,
    feeAccountSummary: StudentFeeAccountSummary?,
    entityLookup: EntityLookup,
    uiState: SchoolUiState,
    isHindi: Boolean,
    onEditTransport: () -> Unit
) {
    val appColors = AppTheme.colors
    val resolved = transportDisplay ?: remember(student, uiState.transportRoutes, uiState.activeSchoolDocId) {
        TransportEngine.resolveDisplay(
            student = student,
            routes = uiState.transportRoutes.filter { it.schoolId == uiState.activeSchoolDocId }
        )
    }
    val resolvedRouteStop = remember(student, entityLookup) {
        entityLookup.resolveStudentTransport(student)
    }
    val routeValueText = if (resolvedRouteStop.isRouteRemoved) {
        resolvedRouteStop.routeNameWithStatus
    } else {
        resolved.routeName.ifBlank { student.transportRouteName.ifBlank { "—" } }
    }
    val stopValueText = if (resolvedRouteStop.isStopRemoved) {
        resolvedRouteStop.stopNameWithStatus
    } else {
        resolved.stopName.ifBlank { "—" }
    }
    val transportCells = remember(feeAccountSummary) {
        feeAccountSummary?.allCells?.filter { it.headType == FeeHeadType.TRANSPORT }.orEmpty()
    }
    val canEditTransportAssignment = uiState.canEditTransport || uiState.canEditStudentRegister
    var showAllTransportMonths by rememberSaveable { mutableStateOf(false) }

    val bottomPadding = rememberScrollBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = bottomPadding)
            .testTag("profile_transport_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canEditTransportAssignment) {
            GlassButton(
                text = if (isHindi) "परिवहन संपादित करें" else "Edit transport",
                onClick = onEditTransport,
                leadingIcon = Icons.Default.DirectionsBus,
                variant = GlassButtonVariant.Primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_edit_transport_btn")
            )
        }

        if (!student.usesTransport) {
            EmptyState(
                title = if (isHindi) "परिवहन सुविधा नहीं है" else "Not using school transport",
                message = if (isHindi) {
                    "इस छात्र के लिए स्कूल बस / वैन आवंटित नहीं है।"
                } else {
                    "This student is not currently assigned to any school transport route."
                },
                icon = Icons.Default.DirectionsBus,
                actionLabel = if (canEditTransportAssignment) {
                    if (isHindi) "परिवहन जोड़ें" else "Edit transport"
                } else null,
                onAction = if (canEditTransportAssignment) onEditTransport else null,
                modifier = Modifier.testTag("profile_transport_empty_state")
            )
        } else {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_transport_details_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "रूट व स्टॉप विवरण" else "Route & Stop Assignment"
                )
                Spacer(modifier = Modifier.height(8.dp))
                ProfileKeyValueRow(
                    label = if (isHindi) "रूट" else "Route",
                    value = routeValueText,
                    highlightWarning = resolvedRouteStop.isRouteRemoved
                )
                ProfileKeyValueRow(
                    label = if (isHindi) "स्टॉप" else "Stop",
                    value = stopValueText,
                    highlightWarning = resolvedRouteStop.isStopRemoved
                )
                ProfileKeyValueRow(
                    label = if (isHindi) "यात्रा प्रकार" else "Trip Type",
                    value = resolved.tripType.label(isHindi)
                )
                ProfileKeyValueRow(
                    label = if (isHindi) "मासिक परिवहन शुल्क" else "Effective Monthly Fee",
                    value = formatIndianRupees(resolved.effectiveMonthlyFeeRs) +
                        if (student.transportFeeOverridden) " (${if (isHindi) "विशेष दर" else "Override"})" else ""
                )
                ProfileKeyValueRow(
                    label = if (isHindi) "सक्रिय माह" else "Active Months",
                    value = "${student.transportStartMonth.ifBlank { "Start" }} → ${student.transportEndMonth.ifBlank { "Ongoing" }}"
                )
                if (student.transportOverrideRemark.isNotBlank()) {
                    ProfileKeyValueRow(
                        label = if (isHindi) "विशेष टिप्पणी" else "Override Remark",
                        value = student.transportOverrideRemark
                    )
                }
                if (resolved.route != null && !resolved.route.active) {
                    Text(
                        text = if (isHindi) "चेतावनी: चयनित रूट निष्क्रिय है।" else "Warning: Assigned route is currently inactive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = appColors.warningMoneyDue
                    )
                }
            }

            if (uiState.canViewFees) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_transport_dues_card")
                ) {
                    val totalTransportDue = transportCells.sumOf { it.remainingDue }
                    SectionHeader(
                        title = if (isHindi) {
                            "परिवहन शुल्क बकाया (${formatIndianRupees(totalTransportDue)})"
                        } else {
                            "Transport Fee Dues (${formatIndianRupees(totalTransportDue)})"
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (transportCells.isEmpty()) {
                        Text(
                            text = if (isHindi) "कोई परिवहन शुल्क मद निर्धारित नहीं है।" else "No transport fee rows generated in fee account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val visibleCells = if (showAllTransportMonths) transportCells else transportCells.take(5)
                        visibleCells.forEach { cell ->
                            ProfileKeyValueRow(
                                label = cell.monthCode,
                                value = "Scheduled ${formatIndianRupees(cell.scheduledAmount)} • Paid ${formatIndianRupees(cell.paidAmount)} • Due ${formatIndianRupees(cell.remainingDue)}",
                                highlightWarning = cell.remainingDue > 0
                            )
                        }
                        if (transportCells.size > 5) {
                            GlassButton(
                                text = if (showAllTransportMonths) {
                                    if (isHindi) "कम दिखाएँ" else "Show less"
                                } else {
                                    if (isHindi) "सभी माह देखें (${transportCells.size})" else "See all (${transportCells.size})"
                                },
                                onClick = { showAllTransportMonths = !showAllTransportMonths },
                                variant = GlassButtonVariant.Text,
                                modifier = Modifier.testTag("profile_transport_see_all_btn")
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// TAB 6: RECORDS (Certificates, Remarks & PTM, Gate Passes, Exam Seating &
// Admit Cards, Birthday & Wishes, Enquiry Origin, Promotion History)
// =============================================================================
@Composable
internal fun StudentProfileRecordsTab(
    student: StudentEntity,
    stuDocKey: String,
    schoolDocId: String,
    todayIso: String,
    entityLookup: EntityLookup,
    uiState: SchoolUiState,
    isHindi: Boolean,
    onOpenCertificates: () -> Unit,
    onOpenCertificatePdf: (SchoolCertificateRecord) -> Unit = {},
    onOpenRemarks: () -> Unit,
    onOpenGatePass: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenBirthdays: () -> Unit,
    onOpenEnquiry: () -> Unit,
    onOpenSessionPromotion: () -> Unit
) {
    // 1. Certificates
    val certificates = remember(stuDocKey, student.admNo, schoolDocId, uiState.schoolCertificates) {
        uiState.schoolCertificates.filter { cert ->
            cert.schoolId == schoolDocId && (
                cert.studentId == stuDocKey ||
                    cert.studentId == student.id.toString() ||
                    (student.admNo.isNotBlank() && cert.studentAdmNo.equals(student.admNo, ignoreCase = true))
                )
        }.sortedByDescending { it.issueDateIso }
    }

    // 2. Remarks & PTM
    val canViewRemarks = remember(student, uiState) { uiState.canViewRemarksForStudent(student) }
    val remarks = remember(stuDocKey, student.admNo, schoolDocId, uiState.studentRemarks, canViewRemarks) {
        if (!canViewRemarks) emptyList()
        else {
            val raw = uiState.studentRemarks.filter { r ->
                r.schoolId == schoolDocId && (
                    r.studentId == stuDocKey ||
                        r.studentId == student.id.toString() ||
                        (student.admNo.isNotBlank() && r.studentAdmNo.equals(student.admNo, ignoreCase = true))
                    )
            }
            if (uiState.activeOrg == null) raw.sortedByDescending { it.dateIso }
            else RemarksPtmAndGateEngine.filterRemarksForViewer(
                allRemarks = raw,
                member = uiState.accessProfile,
                teacherScope = uiState.effectiveOwnTeacherScope,
                schoolId = schoolDocId
            ).sortedByDescending { it.dateIso }
        }
    }
    val ptmMeetings = remember(stuDocKey, student.admNo, schoolDocId, uiState.parentMeetings, canViewRemarks) {
        if (!canViewRemarks) emptyList()
        else {
            uiState.parentMeetings.mapNotNull { meeting ->
                if (meeting.schoolId != schoolDocId) return@mapNotNull null
                val entry = meeting.entries.firstOrNull { e ->
                    e.studentId == stuDocKey ||
                        e.studentId == student.id.toString() ||
                        (student.admNo.isNotBlank() && e.studentAdmNo.equals(student.admNo, ignoreCase = true))
                }
                if (entry != null) meeting to entry else null
            }.sortedByDescending { it.first.dateIso }
        }
    }

    // 3. Gate Passes
    val gatePasses = remember(stuDocKey, student.admNo, schoolDocId, uiState.gatePasses) {
        uiState.gatePasses.filter { gp ->
            gp.schoolId == schoolDocId && (
                gp.studentId == stuDocKey ||
                    gp.studentId == student.id.toString() ||
                    (student.admNo.isNotBlank() && gp.studentAdmNo.equals(student.admNo, ignoreCase = true))
                )
        }.sortedByDescending { it.dateIso }
    }

    // 4. Exam Seating & Admit Cards
    val examSeatings = remember(stuDocKey, student.admNo, schoolDocId, student.session, uiState.examSeatings) {
        uiState.examSeatings
            .filter { it.schoolId == schoolDocId && it.session.equals(student.session, ignoreCase = true) }
            .flatMap { plan ->
                plan.allocations.filter { a ->
                    a.studentDocId == stuDocKey ||
                        a.studentDocId == student.id.toString() ||
                        (student.admNo.isNotBlank() && a.studentAdmNo.equals(student.admNo, ignoreCase = true))
                }.map { alloc -> plan to alloc }
            }
    }
    val examSchedulesForClass = remember(student.className, schoolDocId, student.session, uiState.examSchedules) {
        uiState.examSchedules.filter { sch ->
            sch.schoolId == schoolDocId &&
                sch.session.equals(student.session, ignoreCase = true) &&
                sch.entries.any { it.className.equals(student.className, ignoreCase = true) }
        }
    }

    // 5. Birthday & Wishes status
    val birthdayConfig = remember(schoolDocId, uiState.schoolBirthdayConfigs) {
        uiState.schoolBirthdayConfigs.firstOrNull { it.schoolId == schoolDocId }
            ?: SchoolBirthdayConfig.defaultForSchool(schoolDocId)
    }
    val isExcludedFromBirthday = remember(student, birthdayConfig) {
        birthdayConfig.isStudentExcluded(student)
    }
    val studentBirthdayWishes = remember(stuDocKey, student.id, student.admNo, schoolDocId, uiState.birthdayWishes) {
        val admKey = "adm:${student.admNo.trim()}"
        uiState.birthdayWishes.filter { w ->
            w.schoolId == schoolDocId &&
                w.personType == BirthdayPersonType.STUDENT && (
                    w.personId == stuDocKey ||
                        w.personId == student.id.toString() ||
                        w.personId.equals("stu_${student.id}", ignoreCase = true) ||
                        (student.admNo.isNotBlank() && w.personId.equals(admKey, ignoreCase = true))
                    )
        }.sortedByDescending { it.celebrationDateIso }
    }

    // 6. Enquiry Origin
    val linkedEnquiries = remember(stuDocKey, student.admNo, student.name, student.mobile, schoolDocId, uiState.admissionEnquiries) {
        val stuLast10 = student.mobile.filter { it.isDigit() }.takeLast(10)
        uiState.admissionEnquiries.filter { enq ->
            enq.schoolId == schoolDocId && (
                enq.convertedStudentDocId == stuDocKey ||
                    enq.convertedStudentDocId == student.id.toString() ||
                    (student.admNo.isNotBlank() && enq.convertedStudentAdmNo.equals(student.admNo, ignoreCase = true)) ||
                    (enq.childName.equals(student.name, ignoreCase = true) &&
                        stuLast10.isNotBlank() &&
                        enq.mobile.filter { it.isDigit() }.takeLast(10) == stuLast10)
                )
        }
    }

    // 7. Session Promotion History
    val sessionHistory = remember(student, uiState.allStudents, uiState.promotionRecords) {
        val schoolAllSessionStudents = uiState.allStudents.filter { it.schoolId == student.schoolId }
        val schoolProms = uiState.promotionRecords.filter { it.schoolId == schoolDocId }
        PromotionEngine.buildStudentSessionHistory(
            admNo = student.admNo,
            studentName = student.name,
            fatherName = student.fatherName,
            allStudentsInSchool = schoolAllSessionStudents,
            promotionRecordsInSchool = schoolProms
        )
    }

    var showAllCerts by rememberSaveable { mutableStateOf(false) }
    var showAllRemarks by rememberSaveable { mutableStateOf(false) }
    var showAllGatePasses by rememberSaveable { mutableStateOf(false) }
    var showAllHistory by rememberSaveable { mutableStateOf(false) }

    val bottomPadding = rememberScrollBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = bottomPadding)
            .testTag("profile_records_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Certificates Issued
        if (uiState.canViewCertificates) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_records_certificates_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "जारी प्रमाणपत्र (${certificates.size})" else "Certificates Issued (${certificates.size})"
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (certificates.isEmpty()) {
                    Text(
                        text = if (isHindi) "इस छात्र के लिए कोई प्रमाणपत्र जारी नहीं हुआ है।" else "No certificates issued for this student yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val visible = if (showAllCerts) certificates else certificates.take(5)
                    visible.forEach { cert ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm))
                                .clickable { onOpenCertificatePdf(cert) }
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                                .testTag("profile_records_cert_row_${cert.certificateNumber}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                ProfileKeyValueRow(
                                    label = "${cert.certificateType.englishTitle} (${cert.certificateNumber})",
                                    value = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(cert.issueDateIso, isHindi)} • ${cert.status.name}"
                                )
                            }
                            IconButton(
                                onClick = { onOpenCertificatePdf(cert) },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("profile_records_cert_pdf_btn_${cert.certificateNumber}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = if (isHindi) "प्रमाणपत्र PDF प्रिंट करें" else "Open / Reprint Certificate PDF",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (certificates.size > 5) {
                        GlassButton(
                            text = if (showAllCerts) "Show less" else "See all (${certificates.size})",
                            onClick = { showAllCerts = !showAllCerts },
                            variant = GlassButtonVariant.Text
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                GlassButton(
                    text = if (isHindi) "प्रमाणपत्र मॉड्यूल खोलें" else "Open Certificates",
                    onClick = onOpenCertificates,
                    leadingIcon = Icons.Default.Verified,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_records_open_certificates_btn")
                )
            }
        }

        // 2. Remarks & PTM
        if (canViewRemarks) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_records_remarks_ptm_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "टिप्पणियाँ (${remarks.size}) व PTM (${ptmMeetings.size})" else "Remarks (${remarks.size}) & PTM (${ptmMeetings.size})"
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (remarks.isEmpty() && ptmMeetings.isEmpty()) {
                    Text(
                        text = if (isHindi) "कोई छात्र टिप्पणी या PTM रिकॉर्ड दर्ज नहीं है।" else "No remarks or PTM notes recorded for this student.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val visibleRemarks = if (showAllRemarks) remarks else remarks.take(5)
                    visibleRemarks.forEach { rem ->
                        ProfileKeyValueRow(
                            label = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(rem.dateIso, isHindi)} • ${rem.category}",
                            value = rem.note + if (rem.isCancelled) " (Cancelled)" else ""
                        )
                    }
                    ptmMeetings.take(3).forEach { (meeting, entry) ->
                        ProfileKeyValueRow(
                            label = "PTM ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(meeting.dateIso, isHindi)} (${entry.status.labelEn})",
                            value = entry.discussionNote.ifBlank { entry.suggestionReason.ifBlank { meeting.title } }
                        )
                    }
                    if (remarks.size > 5) {
                        GlassButton(
                            text = if (showAllRemarks) "Show less" else "See all (${remarks.size})",
                            onClick = { showAllRemarks = !showAllRemarks },
                            variant = GlassButtonVariant.Text
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                GlassButton(
                    text = if (isHindi) "टिप्पणियाँ व PTM खोलें" else "Open Remarks & PTM",
                    onClick = onOpenRemarks,
                    leadingIcon = Icons.AutoMirrored.Filled.Assignment,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_records_open_remarks_btn")
                )
            }
        }

        // 3. Gate Passes / Early Leaves
        if (uiState.canViewGateModule) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_records_gate_passes_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "गेट पास / जल्दी छुट्टी (${gatePasses.size})" else "Gate Passes / Early Leaves (${gatePasses.size})"
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (gatePasses.isEmpty()) {
                    Text(
                        text = if (isHindi) "कोई गेट पास जारी नहीं किया गया है।" else "No gate passes issued for this student.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val visiblePasses = if (showAllGatePasses) gatePasses else gatePasses.take(5)
                    visiblePasses.forEach { gp ->
                        val resolvedPickup = if (!gp.isOneTimePickup && gp.pickupPersonId.isNotBlank()) {
                            entityLookup.resolveAuthorizedPickup(
                                pickupPersonId = gp.pickupPersonId,
                                storedName = gp.pickupPersonName,
                                storedRelation = gp.pickupRelation,
                                storedMobile = gp.pickupMobile
                            )
                        } else null
                        val pickupNameLabel = resolvedPickup?.displayNameWithStatus ?: gp.pickupPersonName
                        val pickupRelationLabel = resolvedPickup?.relation ?: gp.pickupRelation
                        ProfileKeyValueRow(
                            label = "${gp.passNumber} • ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(gp.dateIso, isHindi)} (${gp.leaveTime})",
                            value = "${gp.reason} • Picked by $pickupNameLabel ($pickupRelationLabel)"
                        )
                    }
                    if (gatePasses.size > 5) {
                        GlassButton(
                            text = if (showAllGatePasses) "Show less" else "See all (${gatePasses.size})",
                            onClick = { showAllGatePasses = !showAllGatePasses },
                            variant = GlassButtonVariant.Text
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                GlassButton(
                    text = if (isHindi) "गेट पास रजिस्टर खोलें" else "Open Gate Pass Register",
                    onClick = onOpenGatePass,
                    leadingIcon = Icons.Default.Badge,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_records_open_gate_pass_btn")
                )
            }
        }

        // 4. Exam Seating & Admit Cards
        if (uiState.canViewExams) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_records_exams_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "परीक्षा बैठक व प्रवेश पत्र" else "Exam Seating & Admit Card Info"
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (examSeatings.isEmpty() && examSchedulesForClass.isEmpty()) {
                    Text(
                        text = if (isHindi) "इस सत्र में अभी कोई परीक्षा कक्ष आवंटित नहीं है।" else "No exam seating allocation or schedule recorded for this student yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    examSeatings.take(5).forEach { (plan, alloc) ->
                        val examTitle = uiState.examSchedules.firstOrNull { it.id == plan.examId }?.title
                            ?: plan.examId
                        val liveRoom = uiState.examRooms.firstOrNull { it.id == alloc.roomId }
                        val roomLabel = when {
                            liveRoom != null -> liveRoom.roomName.ifBlank { alloc.roomName }
                            alloc.roomId.isNotBlank() && uiState.examRooms.isNotEmpty() ->
                                EntityLookup.formatRemovedLabel(alloc.roomName.ifBlank { alloc.roomId })
                            else -> alloc.roomName
                        }
                        ProfileKeyValueRow(
                            label = "$examTitle Seating",
                            value = "Room: $roomLabel • Seat #${alloc.seatNumber}"
                        )
                    }
                    examSchedulesForClass.take(4).forEach { sch ->
                        val paperCount = sch.entries.count { it.className.equals(student.className, ignoreCase = true) }
                        ProfileKeyValueRow(
                            label = "${sch.title} (${sch.examType.englishLabel})",
                            value = "$paperCount subject dates scheduled"
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                GlassButton(
                    text = if (isHindi) "परीक्षा व प्रवेश पत्र खोलें" else "Open Exams & Admit Cards",
                    onClick = onOpenExams,
                    leadingIcon = Icons.Default.EventNote,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_records_open_exams_btn")
                )
            }
        }

        // 5. Birthday & Wishes Status
        if (uiState.canViewBirthdays) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_records_birthdays_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "जन्मदिन व बधाई स्थिति" else "Birthday & Wishes Status"
                )
                Spacer(modifier = Modifier.height(6.dp))
                ProfileKeyValueRow(
                    label = if (isHindi) "जन्म तिथि" else "Date of Birth",
                    value = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(student.dob, isHindi)
                        .ifBlank { if (isHindi) "दर्ज नहीं" else "Not recorded" }
                )
                ProfileKeyValueRow(
                    label = if (isHindi) "जन्मदिन सूची स्थिति" else "Birthday List Status",
                    value = if (isExcludedFromBirthday) {
                        if (isHindi) "सूची से बाहर" else "Excluded from wishes"
                    } else {
                        if (isHindi) "सक्रिय" else "Included in wishes"
                    }
                )
                if (studentBirthdayWishes.isNotEmpty()) {
                    val lastWish = studentBirthdayWishes.first()
                    ProfileKeyValueRow(
                        label = if (isHindi) "अंतिम बधाई" else "Last Wish Sent",
                        value = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(lastWish.celebrationDateIso, isHindi)} by ${lastWish.wishedByName}"
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                GlassButton(
                    text = if (isHindi) "जन्मदिन मॉड्यूल खोलें" else "Open Birthdays",
                    onClick = onOpenBirthdays,
                    leadingIcon = Icons.Default.Cake,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_records_open_birthdays_btn")
                )
            }
        }

        // 6. Admission Enquiry Origin
        if (uiState.canViewEnquiry) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_records_enquiry_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "प्रवेश पूछताछ स्रोत" else "Admission Enquiry Origin"
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (linkedEnquiries.isEmpty()) {
                    Text(
                        text = if (isHindi) "सीधा प्रवेश (कोई पूर्व पूछताछ रिकॉर्ड लिंक नहीं है)।" else "Direct admission (no linked admission enquiry record).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    linkedEnquiries.take(3).forEach { enq ->
                        ProfileKeyValueRow(
                            label = if (isHindi) {
                                "पूछताछ ${formatIstDateDdMmmYyyy(enq.enquiryDateIso)} (${enq.source})"
                            } else {
                                "Enquiry on ${formatIstDateDdMmmYyyy(enq.enquiryDateIso)} (${enq.source})"
                            },
                            value = if (isHindi) {
                                "स्थिति: ${enq.status.hindiLabel} • कक्षा ${enq.classWanted}"
                            } else {
                                "Status: ${enq.status.englishLabel} • Class ${enq.classWanted}"
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                GlassButton(
                    text = if (isHindi) "प्रवेश पूछताछ खोलें" else "Open Admission Enquiries",
                    onClick = onOpenEnquiry,
                    leadingIcon = Icons.Default.ContactPhone,
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier.testTag("profile_records_open_enquiry_btn")
                )
            }
        }

        // 7. Session & Promotion History
        if (uiState.canViewSessionPromotion || uiState.canViewStudentRegister) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_records_promotion_history_card")
            ) {
                SectionHeader(
                    title = if (isHindi) "सत्र व प्रमोशन इतिहास (${sessionHistory.size})" else "Session & Promotion History (${sessionHistory.size})"
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (sessionHistory.isEmpty()) {
                    Text(
                        text = if (isHindi) "केवल वर्तमान सत्र (${student.session}) में दर्ज।" else "Recorded in current session (${student.session}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val visibleHistory = if (showAllHistory) sessionHistory else sessionHistory.take(5)
                    visibleHistory.forEach { entry ->
                        ProfileKeyValueRow(
                            label = "${entry.session} • Class ${entry.className}${if (entry.section.isNotBlank()) "-${entry.section}" else ""}",
                            value = entry.statusLabel +
                                if (entry.carriedForwardDueRs > 0) " • Carried Due ${formatIndianRupees(entry.carriedForwardDueRs)}" else ""
                        )
                    }
                    if (sessionHistory.size > 5) {
                        GlassButton(
                            text = if (showAllHistory) "Show less" else "See all (${sessionHistory.size})",
                            onClick = { showAllHistory = !showAllHistory },
                            variant = GlassButtonVariant.Text
                        )
                    }
                }
                if (uiState.canViewSessionPromotion) {
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassButton(
                        text = if (isHindi) "सत्र व प्रमोशन खोलें" else "Open Session & Promotion",
                        onClick = onOpenSessionPromotion,
                        leadingIcon = Icons.Default.School,
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier.testTag("profile_records_open_promotion_btn")
                    )
                }
            }
        }
    }
}
