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
