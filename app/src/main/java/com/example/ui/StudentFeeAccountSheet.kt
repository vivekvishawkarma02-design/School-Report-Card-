package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.FeeCellState
import com.example.domain.FeeHeadType
import com.example.domain.FeeMessageType
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PhoneValidationResult
import com.example.domain.SessionMonthCode
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.util.WhatsAppIntentLauncher
import com.example.util.WhatsAppLaunchResult
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentFeeGridCell
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentLifecycle
import com.example.ui.design.DesignTokens
import com.example.ui.design.ProgressRing
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.designsystem.StudentStatusChip
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.resolveStudentStatusBadge
import com.example.ui.theme.AppTheme
import kotlin.math.roundToInt
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@Composable
internal fun StudentFeeAccountSummaryCard(
    currentStudent: StudentEntity,
    account: StudentFeeAccountSummary,
    schoolName: String,
    feeDueTemplate: String,
    siblings: List<StudentEntity>,
    transportRoutes: List<TransportRouteRecord>,
    canViewStudentRegister: Boolean,
    canViewTransport: Boolean,
    onOpenStudentRegister: () -> Unit,
    onOpenTransport: () -> Unit,
    onOpenStudentProfile: (StudentEntity) -> Unit,
    onGenerateStudentDuesSlipPdf: (StudentEntity) -> Unit,
    onEmitMessage: (String) -> Unit,
    onQueueWhatsAppPrompt: (Triple<String, FeeMessageType, String>) -> Unit,
    schoolDocId: String = "",
    studentDocId: String = "",
    orgId: String = "",
    certificates: List<SchoolCertificateRecord> = emptyList(),
    tcIndex: StudentLifecycle.TcIssuedIndex? = null,
    isHindi: Boolean = false,
    isStudentReadOnlyLeft: Boolean = false,
    overdueLateFineRupees: Int = 0,
    onShareWhatsApp: ((WhatsAppShareRequest) -> Unit)? = null
) {
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context.applicationContext) }
    var showUpiQrDialog by remember { mutableStateOf(false) }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val transportHeaderLine = remember(currentStudent, transportRoutes, isHindi) {
        if (!currentStudent.usesTransport) {
            p10Label(isHindi, "कोई परिवहन नहीं", "No Transport")
        } else {
            val disp = TransportEngine.resolveDisplay(currentStudent, transportRoutes)
            val stopTxt = if (disp.stopName.isNotBlank()) " / ${disp.stopName}" else ""
            val startTxt = if (disp.effectiveStartMonth.isNotBlank()) " • ${p10Fmt(isHindi, "{0} से", "From {0}", disp.effectiveStartMonth)}" else ""
            val endTxt = if (disp.effectiveEndMonth.isNotBlank()) "–${disp.effectiveEndMonth}" else ""
            val ovTxt = if (currentStudent.transportFeeOverridden) p10Label(isHindi, " [संशोधित]", " [Overridden]") else ""
            "${p10Label(isHindi, "परिवहन", "Transport")}: ${disp.routeName}$stopTxt • ${p10Label(isHindi, disp.tripType.labelHi, disp.tripType.labelEn)}$startTxt$endTxt • ${formatIndianRupees(currentStudent.transportMonthlyAmount)}${p10Label(isHindi, "/माह", "/mo")}$ovTxt"
        }
    }

    val smsMessage = remember(account, schoolName, feeDueTemplate) {
        FeeReportsAndQueueEngine.fillMessageTemplate(
            template = feeDueTemplate,
            guardianName = currentStudent.fatherName.ifBlank { currentStudent.motherName },
            studentName = currentStudent.name,
            classSection = "${currentStudent.className}-${currentStudent.section}",
            amountRs = account.totalRemainingDue,
            monthsText = account.dueMonthsList.joinToString(", ").ifBlank { "Current Session" },
            schoolName = schoolName
        )
    }

    val paidFraction = remember(account.totalPaidOnGrid, account.totalScheduledFee) {
        if (account.totalScheduledFee <= 0) 1f
        else (account.totalPaidOnGrid.toFloat() / account.totalScheduledFee.toFloat()).coerceIn(0f, 1f)
    }
    val paidPercent = (paidFraction * 100f).roundToInt()

    KeyNumberSummaryCard(
        title = "${currentStudent.name} • ${p10Label(isHindi, "कक्षा", "Class")} ${currentStudent.className}-${currentStudent.section}",
        subtitle = "${p10Fmt(isHindi, "प्रवेश {0}", "Adm {0}", currentStudent.admNo)} • ${p10Label(isHindi, "पिता", "Father")}: ${currentStudent.fatherName.ifBlank { "—" }} • ${p10Label(isHindi, "मो.", "Mob")}: ${currentStudent.mobile.ifBlank { "—" }}",
        leadingIcon = Icons.Default.AccountBalanceWallet,
        keyLabel = p10Label(isHindi, "कुल शेष बकाया", "Total Remaining Due"),
        keyValue = formatIndianRupees(account.totalRemainingDue),
        badgeText = if (account.totalRemainingDue > 0) p10Label(isHindi, "बकाया", "Due") else p10Label(isHindi, "पूर्ण", "Settled"),
        isWarning = account.totalRemainingDue > 0,
        keyColor = if (account.totalRemainingDue > 0) colors.negativeAmount else colors.positiveAmount,
        details = buildList {
            add(
                SummaryDetailMetric(
                    label = p10Label(isHindi, "जमा राशि", "Paid on Grid"),
                    value = formatIndianRupees(account.totalPaidOnGrid),
                    accentColor = colors.positiveAmount
                )
            )
            add(
                SummaryDetailMetric(
                    label = p10Label(isHindi, "निर्धारित शुल्क", "Scheduled Fee"),
                    value = formatIndianRupees(account.totalScheduledFee)
                )
            )
            if (overdueLateFineRupees > 0) {
                add(
                    SummaryDetailMetric(
                        label = p10Label(isHindi, "अतिदेय विलंब शुल्क", "Overdue Late Fine"),
                        value = formatIndianRupees(overdueLateFineRupees),
                        accentColor = colors.warningMoneyDue
                    )
                )
            }
        },
        extraContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                ProgressRing(
                    progress = paidFraction,
                    label = "$paidPercent%",
                    subLabel = p10Label(isHindi, "जमा", "Paid"),
                    size = 68.dp,
                    strokeWidth = 6.dp,
                    tone = when {
                        account.totalRemainingDue <= 0 -> StatusTone.SUCCESS
                        paidPercent > 0 -> StatusTone.INFO
                        else -> StatusTone.WARNING
                    },
                    isHindi = isHindi
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val statusBadge = remember(currentStudent, studentDocId, certificates, tcIndex, schoolDocId) {
                        resolveStudentStatusBadge(
                            student = currentStudent,
                            studentDocId = studentDocId,
                            certificates = certificates,
                            tcIndex = tcIndex,
                            schoolDocId = schoolDocId
                        )
                    }
                    if (statusBadge != null) {
                        StudentStatusChip(
                            badge = statusBadge,
                            isHindi = isHindi
                        )
                    }
                    Text(
                        text = suiteUiFmt(isHindi, "सत्र संग्रह प्रगति: {0} / {1}", "Session collection progress: {0} / {1}", formatIndianRupees(account.totalPaidOnGrid), formatIndianRupees(account.totalScheduledFee)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
            if (isStudentReadOnlyLeft) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    icon = Icons.Default.Warning,
                    message = suiteUiStr(isHindi, "केवल देखने योग्य: यह छात्र विद्यालय छोड़ चुका है या स्थानांतरण प्रमाणपत्र जारी है। पुरानी रसीदें व बकाया देखा जा सकता है, पर नया शुल्क दर्ज करना बंद है।", "Read-only: This student has left / TC issued. Past receipts and dues remain viewable, but new fee entry is blocked."),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fee_left_student_readonly_banner")
                )
            }
            Text(
                text = transportHeaderLine,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.testTag("fee_student_transport_header_line")
            )
            if (siblings.isNotEmpty()) {
                Text(
                    text = p10Fmt(isHindi, "स्कूल में भाई-बहन: {0}", "Siblings in School: {0}", siblings.joinToString(", ") { "${it.name} (${it.className})" }),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondaryAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (currentStudent.usesTransport && account.transportWarnings.isNotEmpty()) {
                StatusMessageBox(
                    tone = StatusMessageTone.WARNING,
                    icon = Icons.Default.Warning,
                    title = p10Fmt(isHindi, "परिवहन सेटअप पर ध्यान दें: {0}", "Transport setup needs attention: {0}", account.transportWarnings.joinToString(" • ") { p10Label(isHindi, it.labelHi, it.labelEn) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fee_transport_warning_banner")
                ) {
                    AdaptiveActionRow(
                        actions = buildList {
                            if (canViewStudentRegister) {
                                add(
                                    AdaptiveActionItem(
                                        id = "fix_register",
                                        label = p10Label(isHindi, "रजिस्टर में सुधारें", "Fix in Register"),
                                        onClick = onOpenStudentRegister,
                                        variant = GlassButtonVariant.Secondary,
                                        testTag = "fee_fix_transport_register_btn"
                                    )
                                )
                            }
                            if (canViewTransport) {
                                add(
                                    AdaptiveActionItem(
                                        id = "fix_transport",
                                        label = p10Label(isHindi, "परिवहन खोलें", "Open Transport"),
                                        onClick = onOpenTransport,
                                        variant = GlassButtonVariant.Secondary,
                                        testTag = "fee_fix_transport_module_btn"
                                    )
                                )
                            }
                        }
                    )
                }
            }

            AdaptiveActionRow(
                actions = listOf(
                    AdaptiveActionItem(
                        id = "open_profile",
                        label = p10Label(isHindi, "प्रोफ़ाइल देखें", "View Profile"),
                        icon = Icons.Default.Person,
                        onClick = { onOpenStudentProfile(currentStudent) },
                        variant = GlassButtonVariant.Secondary,
                        testTag = "fee_student_open_profile_button"
                    ),
                    AdaptiveActionItem(
                        id = "dues_pdf",
                        label = p10Label(isHindi, "बकाया पर्ची (A5 PDF)", "Dues Slip (A5 PDF)"),
                        icon = Icons.Default.PictureAsPdf,
                        onClick = { onGenerateStudentDuesSlipPdf(currentStudent) },
                        variant = GlassButtonVariant.Secondary,
                        testTag = "fee_student_dues_slip_pdf_button"
                    ),
                    AdaptiveActionItem(
                        id = "dues_upi_qr",
                        label = suiteUiStr(isHindi, "UPI क्यूआर", "UPI QR"),
                        icon = Icons.Default.QrCode2,
                        onClick = { showUpiQrDialog = true },
                        variant = GlassButtonVariant.Secondary,
                        testTag = "fee_student_upi_qr_button"
                    ),
                    AdaptiveActionItem(
                        id = "dues_sms",
                        label = p10Label(isHindi, "SMS बकाया", "SMS Dues"),
                        icon = Icons.Default.Sms,
                        onClick = {
                            val norm = WhatsAppPhoneNormalizer.normalizeIndianMobile(
                                currentStudent.mobile.ifBlank { currentStudent.secondMobile }
                            )
                            val phoneTarget = (norm as? PhoneValidationResult.Valid)?.e164WithPlus ?: currentStudent.mobile
                            val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("smsto:${Uri.encode(phoneTarget)}")
                                putExtra("sms_body", smsMessage)
                            }
                            runCatching { context.startActivity(smsIntent) }
                        },
                        variant = GlassButtonVariant.Secondary,
                        testTag = "fee_student_dues_sms_button"
                    ),
                    AdaptiveActionItem(
                        id = "dues_whatsapp",
                        label = p10Label(isHindi, "WhatsApp बकाया", "WhatsApp Dues"),
                        icon = Icons.AutoMirrored.Filled.Send,
                        onClick = {
                            val rawPhone = currentStudent.mobile.ifBlank { currentStudent.secondMobile }
                            val guardian = currentStudent.fatherName.ifBlank { currentStudent.motherName }
                            if (onShareWhatsApp != null) {
                                onShareWhatsApp(
                                    WhatsAppShareRequest(
                                        schoolDocId = schoolDocId,
                                        studentDocId = studentDocId,
                                        studentName = currentStudent.name,
                                        className = currentStudent.className,
                                        section = currentStudent.section,
                                        guardianName = guardian,
                                        rawMobile = rawPhone,
                                        messageType = WhatsAppMessageType.FEE_DUE_REMINDER,
                                        contextDetail = LeaveSubDateUtils.todayIso(),
                                        initialMessage = smsMessage,
                                        sentConfirmTestTag = "send_queue_confirm_sent_button"
                                    )
                                )
                            } else {
                                when (val norm = WhatsAppPhoneNormalizer.normalizeIndianMobile(rawPhone)) {
                                    is PhoneValidationResult.Invalid -> onEmitMessage(norm.reason)
                                    is PhoneValidationResult.Valid -> {
                                        when (WhatsAppIntentLauncher.openWhatsAppChat(context, norm.waMeDigits, smsMessage)) {
                                            is WhatsAppLaunchResult.Launched ->
                                                onQueueWhatsAppPrompt(Triple(norm.e164WithPlus, FeeMessageType.FEE_DUE_REMINDER, smsMessage))
                                            is WhatsAppLaunchResult.NotInstalled ->
                                                onEmitMessage(p10Label(isHindi, "इस डिवाइस पर WhatsApp इंस्टॉल नहीं है।", "WhatsApp is not installed on this device."))
                                        }
                                    }
                                }
                            }
                        },
                        variant = GlassButtonVariant.Secondary,
                        testTag = "fee_student_dues_whatsapp_button"
                    )
                )
            )
        }
    )

    if (showUpiQrDialog) {
        SchoolUpiPaymentDialog(
            orgId = orgId,
            schoolDocId = schoolDocId,
            schoolName = schoolName,
            offlinePrefs = offlinePrefs,
            studentName = currentStudent.name,
            studentAdmNo = currentStudent.admNo,
            amountRupees = account.totalRemainingDue,
            canConfigureUpi = true,
            isHindi = isHindi,
            onDismiss = { showUpiQrDialog = false }
        )
    }
}

@Composable
internal fun MonthlyFeeGridCard(
    currentStudent: StudentEntity,
    account: StudentFeeAccountSummary,
    monthOrder: List<String>,
    tickedCellKeys: List<String>,
    canEditFees: Boolean,
    onClearTicked: () -> Unit,
    onToggleCell: (StudentFeeGridCell) -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    GlassCard(intensity = GlassIntensity.Regular) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val useStackedCards = maxWidth < 520.dp || fontScale > 1.15f

            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = p10Label(isHindi, "मासिक शुल्क ग्रिड", "Monthly Fee Grid"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = p10Label(isHindi, "वसूली के लिए कोई भी बकाया / आंशिक मद चुनें। जमा मद लॉक रहते हैं।", "Tick any Due / Partly Paid item to collect. Paid items are locked."),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    if (tickedCellKeys.isNotEmpty()) {
                        GlassButton(
                            text = p10Fmt(isHindi, "साफ़ करें ({0})", "Clear ({0})", tickedCellKeys.size),
                            onClick = onClearTicked,
                            variant = GlassButtonVariant.Text
                        )
                    }
                }

                account.previousSessionDueCell?.let { prevCell ->
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        tintOverride = if (prevCell.remainingDue > 0) colors.warningMoneyDueContainer else colors.positiveAmountContainer,
                        borderOverride = BorderStroke(
                            1.dp,
                            if (prevCell.remainingDue > 0) colors.warningMoneyDue.copy(alpha = 0.45f)
                            else colors.positiveAmount.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("previous_session_dues_row")
                    ) {
                        if (useStackedCards) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Text(
                                    text = prevCell.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (prevCell.remainingDue > 0) colors.warningMoneyDue else colors.positiveAmount
                                )
                                Text(
                                    text = if (prevCell.remainingDue > 0) {
                                        "Carried forward unpaid balance • Scheduled ${formatIndianRupees(prevCell.scheduledAmount)} • Paid ${formatIndianRupees(prevCell.paidAmount + prevCell.concessionAllocated)}"
                                    } else {
                                        "Previous session dues fully cleared (${formatIndianRupees(prevCell.scheduledAmount)})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                FeeGridTickableCell(
                                    cell = prevCell,
                                    isTicked = prevCell.cellKey in tickedCellKeys,
                                    enabled = canEditFees,
                                    showLabelPrefix = "Prev. Session Balance",
                                    onToggle = onToggleCell
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = prevCell.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (prevCell.remainingDue > 0) colors.warningMoneyDue else colors.positiveAmount
                                    )
                                    Text(
                                        text = if (prevCell.remainingDue > 0) {
                                            "Carried forward unpaid balance • Scheduled ${formatIndianRupees(prevCell.scheduledAmount)} • Paid ${formatIndianRupees(prevCell.paidAmount + prevCell.concessionAllocated)}"
                                        } else {
                                            "Previous session dues fully cleared (${formatIndianRupees(prevCell.scheduledAmount)})"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Box(modifier = Modifier.width(if (useStackedCards) 112.dp else 136.dp)) {
                                    FeeGridTickableCell(
                                        cell = prevCell,
                                        isTicked = prevCell.cellKey in tickedCellKeys,
                                        enabled = canEditFees,
                                        onToggle = onToggleCell
                                    )
                                }
                            }
                        }
                    }
                }

                account.stockDueCells.forEach { stockCell ->
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Subtle,
                        tintOverride = if (stockCell.remainingDue > 0) colors.warningMoneyDueContainer else colors.positiveAmountContainer,
                        borderOverride = BorderStroke(
                            1.dp,
                            if (stockCell.remainingDue > 0) colors.warningMoneyDue.copy(alpha = 0.45f)
                            else colors.positiveAmount.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stock_due_row_${stockCell.monthCode}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stockCell.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (stockCell.remainingDue > 0) colors.warningMoneyDue else colors.positiveAmount
                                )
                                Text(
                                    text = if (stockCell.remainingDue > 0) {
                                        "${stockCell.overrideRemark} • Scheduled ${formatIndianRupees(stockCell.scheduledAmount)} • Paid ${formatIndianRupees(stockCell.paidAmount + stockCell.concessionAllocated)}"
                                    } else {
                                        "Stock charge cleared (${formatIndianRupees(stockCell.scheduledAmount)})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            Box(modifier = Modifier.width(if (useStackedCards) 112.dp else 136.dp)) {
                                FeeGridTickableCell(
                                    cell = stockCell,
                                    isTicked = stockCell.cellKey in tickedCellKeys,
                                    enabled = canEditFees,
                                    onToggle = onToggleCell
                                )
                            }
                        }
                    }
                }

                val cellsByMonth = remember(account.allCells) {
                    account.allCells.groupBy { it.monthCode }
                }
                val showTransportColumn = remember(currentStudent.usesTransport, account.allCells) {
                    currentStudent.usesTransport || account.allCells.any { it.headType == FeeHeadType.TRANSPORT }
                }

                if (useStackedCards) {
                    // Stacked readable cards for narrow widths / large fonts
                    monthOrder.forEach { mCode ->
                        val monthCells = cellsByMonth[mCode].orEmpty()
                        val tuitionCell = monthCells.firstOrNull { it.headType == FeeHeadType.TUITION }
                        val transportCell = monthCells.firstOrNull { it.headType == FeeHeadType.TRANSPORT }
                        val examCells = monthCells.filter { it.headType.isExamHead }

                        if (tuitionCell != null || transportCell != null || examCells.isNotEmpty()) {
                            GlassSurface(
                                shape = RoundedCornerShape(radii.md),
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    Text(
                                        text = "${SessionMonthCode.fullLabelFor(mCode)} ($mCode)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    if (tuitionCell != null) {
                                        FeeGridTickableCell(
                                            cell = tuitionCell,
                                            isTicked = tuitionCell.cellKey in tickedCellKeys,
                                            enabled = canEditFees,
                                            showLabelPrefix = "Tuition Fee",
                                            onToggle = onToggleCell
                                        )
                                    }
                                    if (showTransportColumn && transportCell != null) {
                                        FeeGridTickableCell(
                                            cell = transportCell,
                                            isTicked = transportCell.cellKey in tickedCellKeys,
                                            enabled = canEditFees,
                                            showLabelPrefix = "Transport Fee",
                                            onToggle = onToggleCell
                                        )
                                    }
                                    examCells.forEach { exCell ->
                                        FeeGridTickableCell(
                                            cell = exCell,
                                            isTicked = exCell.cellKey in tickedCellKeys,
                                            enabled = canEditFees,
                                            showLabelPrefix = exCell.headType.shortLabel,
                                            onToggle = onToggleCell
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Wide multi-column table
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(radii.sm))
                            .padding(horizontal = spacing.sm, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p10Label(isHindi, "माह", "Month"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(68.dp)
                        )
                        Text(
                            text = p10Label(isHindi, "ट्यूशन शुल्क", "Tuition Fee"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (showTransportColumn) {
                            Text(
                                text = p10Label(isHindi, "परिवहन", "Transport"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = p10Label(isHindi, "परीक्षा शुल्क", "Exam Fee"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    monthOrder.forEach { mCode ->
                        val monthCells = cellsByMonth[mCode].orEmpty()
                        val tuitionCell = monthCells.firstOrNull { it.headType == FeeHeadType.TUITION }
                        val transportCell = monthCells.firstOrNull { it.headType == FeeHeadType.TRANSPORT }
                        val examCells = monthCells.filter { it.headType.isExamHead }

                        if (tuitionCell != null || transportCell != null || examCells.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.width(68.dp)) {
                                    Text(
                                        text = mCode,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = SessionMonthCode.fullLabelFor(mCode),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }

                                Box(modifier = Modifier.weight(1f)) {
                                    FeeGridTickableCell(
                                        cell = tuitionCell,
                                        isTicked = tuitionCell?.cellKey in tickedCellKeys,
                                        enabled = canEditFees,
                                        onToggle = onToggleCell
                                    )
                                }

                                if (showTransportColumn) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        FeeGridTickableCell(
                                            cell = transportCell,
                                            isTicked = transportCell?.cellKey in tickedCellKeys,
                                            enabled = canEditFees,
                                            onToggle = onToggleCell
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (examCells.isEmpty()) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(radii.sm),
                                            color = colors.solidSubtleSurface.copy(alpha = 0.45f)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text("—", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                            }
                                        }
                                    } else {
                                        examCells.forEach { exCell ->
                                            FeeGridTickableCell(
                                                cell = exCell,
                                                isTicked = exCell.cellKey in tickedCellKeys,
                                                enabled = canEditFees,
                                                showLabelPrefix = exCell.headType.shortLabel,
                                                onToggle = onToggleCell
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentReceiptsHistoryCard(
    currentStudent: StudentEntity,
    account: StudentFeeAccountSummary,
    session: String,
    schoolName: String,
    feeReceiptTemplate: String,
    canEditFees: Boolean,
    onGenerateFeeReceiptPdf: (FeeReceiptRecord) -> Unit,
    onEmitMessage: (String) -> Unit,
    onQueueWhatsAppPrompt: (Triple<String, FeeMessageType, String>) -> Unit,
    onCancelReceiptClick: (FeeReceiptRecord) -> Unit,
    onShareWhatsApp: ((WhatsAppShareRequest) -> Unit)? = null,
    isHindi: Boolean = false,
    onPreviewReceipt: ((FeeReceiptRecord) -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val issuedReceipts = remember(account.receipts) {
        account.receipts.filter { !it.isCancelled }
    }
    val cancelledReceipts = remember(account.receipts) {
        account.receipts.filter { it.isCancelled }
    }
    val allStudentReceipts = remember(account.receipts) {
        account.receipts.sortedByDescending { it.issuedAtMs }
    }

    GlassCard(intensity = GlassIntensity.Regular) {
        AdaptiveTitleText(
            text = p10Fmt(isHindi, "छात्र रसीद इतिहास ({0} जारी, {1} रद्द)", "Student Receipts History ({0} Issued, {1} Cancelled)", issuedReceipts.size, cancelledReceipts.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2
        )
        Text(
            text = p10Label(isHindi, "रसीदें कभी हटाई या संपादित नहीं की जातीं। सुधार हेतु कारण सहित रद्द कर नई रसीद जारी करें।", "Receipts are never deleted or edited. If a correction is needed, cancel with a mandatory reason and issue a new receipt."),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (allStudentReceipts.isEmpty()) {
            EmptyState(
                title = p10Label(isHindi, "अभी कोई रसीद नहीं", "No Receipts Yet"),
                message = p10Fmt(isHindi, "सत्र {1} में {0} के लिए कोई रसीद जारी नहीं हुई है।", "No receipts issued for {0} in session {1}.", currentStudent.name, session),
                icon = Icons.Default.ReceiptLong
            )
        } else {
            allStudentReceipts.forEach { rcp ->
                val isCancelled = rcp.status == FeeReceiptStatus.CANCELLED
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Subtle,
                    tintOverride = if (isCancelled) colors.negativeAmountContainer else null,
                    borderOverride = if (isCancelled) BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.4f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fee_receipt_card_${rcp.receiptNumber}")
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
                                text = "${rcp.receiptNumber} • ${formatIstDateDdMmmYyyy(rcp.receiptDateIso)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                textDecoration = if (isCancelled) TextDecoration.LineThrough else null,
                                modifier = Modifier.weight(1f)
                            )
                            StatusChip(
                                label = if (isCancelled) {
                                    p10Label(isHindi, "रद्द", "CANCELLED")
                                } else {
                                    "${formatIndianRupees(rcp.amountPaid)} (${localizePaymentMode(rcp.paymentMode, isHindi)})"
                                },
                                tone = if (isCancelled) StatusTone.ERROR else StatusTone.SUCCESS,
                                leadingIcon = if (isCancelled) Icons.Default.Cancel else Icons.Default.CheckCircle,
                                isHindi = isHindi
                            )
                        }

                        Text(
                            text = rcp.lineItems.joinToString(", ") {
                                "${it.title}: ${formatIndianRupees(it.paidAllocated)}"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (rcp.concessionAmount > 0) {
                            Text(
                                text = "${p10Label(isHindi, "छूट", "Concession")}: ${formatIndianRupees(rcp.concessionAmount)} (${rcp.concessionRemark}) by ${rcp.concessionGivenByName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.positiveAmount
                            )
                        }
                        rcp.policySnapshot?.takeIf { it.hasAnyPolicyEffect }?.let { snap ->
                            val parts = buildList {
                                if (snap.siblingDiscountPaise > 0L) add("Sibling Disc: ${formatIndianRupees(snap.siblingDiscountPaise / 100L)}")
                                if (snap.concessionPaise > 0L) {
                                    val cName = snap.concessionTypeName.ifBlank { "Scholarship" }
                                    add("$cName: ${formatIndianRupees(snap.concessionPaise / 100L)}")
                                }
                                if (snap.lateFineChargedPaise > 0L) add("Late Fine: ${formatIndianRupees(snap.lateFineChargedPaise / 100L)}")
                                if (snap.lateFineWaivedPaise > 0L) add("Fine Waived: ${formatIndianRupees(snap.lateFineWaivedPaise / 100L)}")
                                if (snap.refundableCautionPaise > 0L) add("Refundable Caution: ${formatIndianRupees(snap.refundableCautionPaise / 100L)}")
                            }
                            if (parts.isNotEmpty()) {
                                Text(
                                    text = parts.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                        Text(
                            text = "${p10Label(isHindi, "प्राप्तकर्ता", "Received by")}: ${rcp.receivedByName}" +
                                if (rcp.balanceDueOnReceipt > 0) {
                                    " • ${p10Label(isHindi, "शेष बकाया", "Balance remaining on items")}: ${formatIndianRupees(rcp.balanceDueOnReceipt)}"
                                } else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        if (isCancelled) {
                            Text(
                                text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "{0} द्वारा रद्द • कारण: {1}", "Cancelled by {0} • Reason: {1}", rcp.cancelledByName, rcp.cancelReason),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.negativeAmount
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            if (onPreviewReceipt != null) {
                                GlassButton(
                                    text = p10Label(isHindi, "रसीद देखें", "Preview"),
                                    onClick = { onPreviewReceipt(rcp) },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Visibility,
                                    modifier = Modifier.testTag("fee_receipt_preview_${rcp.receiptNumber}")
                                )
                            }
                            GlassButton(
                                text = p10Label(isHindi, "A5 रसीद PDF", "A5 Receipt PDF"),
                                onClick = { onGenerateFeeReceiptPdf(rcp) },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.PictureAsPdf,
                                modifier = Modifier.testTag("fee_receipt_pdf_${rcp.receiptNumber}")
                            )
                            if (!isCancelled) {
                                GlassButton(
                                    text = p10Label(isHindi, "WhatsApp रसीद", "WhatsApp Receipt"),
                                    onClick = {
                                        val guardian = rcp.fatherName.ifBlank { currentStudent.fatherName.ifBlank { currentStudent.motherName } }
                                        val baseMsg = FeeReportsAndQueueEngine.fillMessageTemplate(
                                            template = feeReceiptTemplate,
                                            guardianName = guardian,
                                            studentName = rcp.studentName,
                                            classSection = "${rcp.className}-${rcp.section}",
                                            amountRs = rcp.amountPaid,
                                            monthsText = rcp.paidMonthsSummary(),
                                            schoolName = schoolName
                                        )
                                        val snapSuffix = rcp.policySnapshot?.let { snap ->
                                            val extra = buildList {
                                                if (snap.lateFineChargedPaise > 0L) add("Late fine: ${com.example.ui.design.formatIndianRupees(snap.lateFineChargedPaise / 100L)}")
                                                if (snap.refundableCautionPaise > 0L) add("Refundable caution: ${com.example.ui.design.formatIndianRupees(snap.refundableCautionPaise / 100L)}")
                                            }
                                            if (extra.isNotEmpty()) " (${extra.joinToString(", ")})" else ""
                                        }.orEmpty()
                                        val msg = baseMsg + snapSuffix
                                        val rawPhone = currentStudent.mobile.ifBlank { currentStudent.secondMobile }
                                        if (onShareWhatsApp != null) {
                                            onShareWhatsApp(
                                                WhatsAppShareRequest(
                                                    schoolDocId = rcp.schoolId,
                                                    studentDocId = rcp.studentId,
                                                    studentName = rcp.studentName,
                                                    className = rcp.className,
                                                    section = rcp.section,
                                                    guardianName = guardian,
                                                    rawMobile = rawPhone,
                                                    messageType = WhatsAppMessageType.FEE_RECEIPT,
                                                    contextDetail = rcp.receiptNumber,
                                                    initialMessage = msg,
                                                    sentConfirmTestTag = "send_queue_confirm_sent_button"
                                                )
                                            )
                                        } else {
                                            when (val norm = WhatsAppPhoneNormalizer.normalizeIndianMobile(rawPhone)) {
                                                is PhoneValidationResult.Invalid -> onEmitMessage(norm.reason)
                                                is PhoneValidationResult.Valid -> {
                                                    when (WhatsAppIntentLauncher.openWhatsAppChat(context, norm.waMeDigits, msg)) {
                                                        is WhatsAppLaunchResult.Launched ->
                                                            onQueueWhatsAppPrompt(Triple(norm.e164WithPlus, FeeMessageType.FEE_RECEIPT, msg))
                                                        is WhatsAppLaunchResult.NotInstalled ->
                                                            onEmitMessage("WhatsApp is not installed on this device.")
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.AutoMirrored.Filled.Send
                                )
                            }
                            if (!isCancelled && canEditFees) {
                                GlassButton(
                                    text = p10Label(isHindi, "रसीद रद्द करें", "Cancel Receipt"),
                                    onClick = { onCancelReceiptClick(rcp) },
                                    variant = GlassButtonVariant.Secondary,
                                    isDestructive = true,
                                    leadingIcon = Icons.Default.Cancel,
                                    modifier = Modifier.testTag("fee_cancel_receipt_${rcp.receiptNumber}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FeeGridTickableCell(
    cell: StudentFeeGridCell?,
    isTicked: Boolean,
    enabled: Boolean,
    showLabelPrefix: String? = null,
    onToggle: (StudentFeeGridCell) -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    if (cell == null) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(radii.sm),
            color = colors.solidSubtleSurface.copy(alpha = 0.4f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("—", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
            }
        }
        return
    }

    val isPaid = cell.state == FeeCellState.PAID
    val isPartlyPaid = cell.state == FeeCellState.PARTLY_PAID
    val canTick = enabled && cell.isTickable && !isPaid

    val bgColor = when {
        isPaid -> colors.positiveAmountContainer
        isTicked -> MaterialTheme.colorScheme.primaryContainer
        isPartlyPaid -> colors.warningMoneyDueContainer
        else -> colors.solidSurface
    }
    val borderColor = when {
        isPaid -> colors.positiveAmount.copy(alpha = 0.65f)
        isTicked -> colors.primaryAccent
        isPartlyPaid -> colors.warningMoneyDue.copy(alpha = 0.65f)
        else -> colors.solidBorder
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(radii.sm))
            .background(bgColor)
            .border(if (isTicked) 2.dp else 1.dp, borderColor, RoundedCornerShape(radii.sm))
            .clickable(enabled = canTick) { onToggle(cell) }
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("fee_grid_cell_${cell.cellKey}"),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (!showLabelPrefix.isNullOrBlank()) {
                    Text(
                        text = showLabelPrefix,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (isPaid) {
                        formatIndianRupees(cell.scheduledAmount)
                    } else {
                        formatIndianRupees(cell.remainingDue)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isPaid -> colors.positiveAmount
                        isPartlyPaid -> colors.warningMoneyDue
                        else -> colors.textPrimary
                    }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (isPartlyPaid) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = null,
                            tint = colors.warningMoneyDue,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = when (cell.state) {
                            FeeCellState.PAID -> p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "जमा", "Paid")
                            FeeCellState.PARTLY_PAID -> p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "आंशिक ({0})", "Partly ({0})", formatIndianRupees(cell.paidAmount))
                            FeeCellState.DUE -> if (cell.overrideRemark.isNotBlank()) p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "बकाया*", "Due*") else p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "बकाया", "Due")
                            FeeCellState.NOT_APPLICABLE -> p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "लागू नहीं", "N/A")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (cell.state) {
                            FeeCellState.PAID -> colors.positiveAmount
                            FeeCellState.PARTLY_PAID -> colors.warningMoneyDue
                            else -> colors.textSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isPaid) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "जमा", "Paid"),
                    tint = colors.positiveAmount,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Checkbox(
                    checked = isTicked,
                    enabled = canTick,
                    onCheckedChange = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
