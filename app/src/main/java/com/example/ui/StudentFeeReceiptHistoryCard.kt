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
