package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.UpiPaymentConfig
import com.example.domain.UpiPaymentEngine
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.util.CompactQrEncoder
import com.example.util.CompactQrMatrix

@Composable
fun QrCodeCanvasBox(
    matrix: CompactQrMatrix,
    modifier: Modifier = Modifier,
    boxSize: Dp = 180.dp,
    quietModules: Int = 2
) {
    val radii = AppTheme.radii
    val darkColor = MaterialTheme.colorScheme.onSurface
    val lightColor = MaterialTheme.colorScheme.surface
    Surface(
        shape = RoundedCornerShape(radii.md),
        color = lightColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.size(boxSize)
    ) {
        Canvas(
            modifier = Modifier
                .size(boxSize)
                .clip(RoundedCornerShape(radii.md))
        ) {
            drawRect(color = lightColor, topLeft = Offset.Zero, size = size)
            val totalModules = matrix.size + (2 * quietModules)
            val step = size.minDimension / totalModules.toFloat()
            val xOff = (size.width - (step * totalModules)) / 2f
            val yOff = (size.height - (step * totalModules)) / 2f
            for (r in 0 until matrix.size) {
                for (c in 0 until matrix.size) {
                    if (matrix.get(r, c)) {
                        drawRect(
                            color = darkColor,
                            topLeft = Offset(xOff + (c + quietModules) * step, yOff + (r + quietModules) * step),
                            size = Size(step + 0.5f, step + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Info-only UPI QR modal displaying the school's configured VPA for scanning.
 * Never initiates payment processing or launches external payment intents.
 */
@Composable
fun SchoolUpiPaymentDialog(
    orgId: String,
    schoolDocId: String,
    schoolName: String,
    offlinePrefs: OfflinePrefsStore,
    studentName: String = "",
    studentAdmNo: String = "",
    amountRupees: Int = 0,
    canConfigureUpi: Boolean = true,
    isHindi: Boolean = false,
    onDismiss: () -> Unit,
    onSavedConfig: (UpiPaymentConfig) -> Unit = {}
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var savedCfg by remember(orgId, schoolDocId) {
        mutableStateOf(offlinePrefs.loadUpiPaymentConfig(orgId, schoolDocId))
    }
    var editMode by remember { mutableStateOf(!savedCfg.isValidForQr && canConfigureUpi) }
    var vpaInput by remember(savedCfg) { mutableStateOf(savedCfg.vpa) }
    var payeeInput by remember(savedCfg, schoolName) { mutableStateOf(savedCfg.payeeName.ifBlank { schoolName }) }
    var bankHintInput by remember(savedCfg) { mutableStateOf(savedCfg.bankAccountHint) }
    var ifscInput by remember(savedCfg) { mutableStateOf(savedCfg.ifscCode) }
    var includeAmount by remember(savedCfg) { mutableStateOf(savedCfg.includeAmountInQr) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val qrUri = remember(savedCfg, amountRupees, schoolName, studentAdmNo) {
        if (!savedCfg.isValidForQr) {
            null
        } else {
            UpiPaymentEngine.buildUpiPayUri(
                config = savedCfg,
                amountRupees = amountRupees,
                schoolNameFallback = schoolName,
                studentAdmNo = studentAdmNo
            )
        }
    }
    val qrMatrix = remember(qrUri) { qrUri?.let { CompactQrEncoder.encodeText(it) } }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्कूल UPI भुगतान QR", "School UPI Payment QR"),
        icon = Icons.Default.QrCode2,
        confirmLabel = if (editMode && canConfigureUpi) {
            p10Label(isHindi, "UPI सेटिंग सेव करें", "Save UPI QR")
        } else {
            p10Label(isHindi, "बंद करें", "Done")
        },
        onConfirm = {
            if (editMode && canConfigureUpi) {
                val cleanVpa = vpaInput.trim()
                val cleanIfsc = ifscInput.trim().uppercase()
                if (!UpiPaymentEngine.isValidUpiVpa(cleanVpa)) {
                    errorMsg = p10Label(
                        isHindi,
                        "सही UPI ID डालें (उदा. schoolname@sbi)",
                        "Enter a valid UPI ID (e.g. schoolname@sbi)"
                    )
                } else if (!UpiPaymentEngine.isValidIfsc(cleanIfsc)) {
                    errorMsg = p10Label(
                        isHindi,
                        "IFSC कोड 11 अक्षर/अंकों का होना चाहिए (जैसे SBIN0001234)",
                        "IFSC must be 11 characters (e.g. SBIN0001234)"
                    )
                } else {
                    val updated = UpiPaymentConfig(
                        enabled = true,
                        vpa = cleanVpa,
                        payeeName = payeeInput.trim().ifBlank { schoolName },
                        bankAccountHint = bankHintInput.trim(),
                        ifscCode = cleanIfsc,
                        includeAmountInQr = includeAmount
                    )
                    offlinePrefs.saveUpiPaymentConfig(orgId, schoolDocId, updated)
                    savedCfg = updated
                    editMode = false
                    errorMsg = null
                    onSavedConfig(updated)
                }
            } else {
                onDismiss()
            }
        },
        dismissLabel = if (editMode && canConfigureUpi) p10Label(isHindi, "रद्द करें", "Cancel") else null,
        onDismiss = if (editMode && canConfigureUpi) ({ editMode = false }) else onDismiss,
        confirmTestTag = "school_upi_confirm_btn"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!editMode && qrMatrix != null) {
                QrCodeCanvasBox(
                    matrix = qrMatrix,
                    boxSize = 184.dp,
                    modifier = Modifier.testTag("school_upi_qr_canvas")
                )
                if (studentName.isNotBlank()) {
                    Text(
                        text = buildString {
                            append(studentName)
                            if (studentAdmNo.isNotBlank()) append(" ($studentAdmNo)")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
                if (amountRupees > 0) {
                    StatusChip(
                        label = p10Label(
                            isHindi,
                            "भुगतान राशि: ${formatIndianRupees(amountRupees)}",
                            "Amount: ${formatIndianRupees(amountRupees)}"
                        ),
                        tone = StatusTone.INFO,
                        isHindi = isHindi
                    )
                }
                Text(
                    text = "UPI ID: ${savedCfg.normalizedVpa}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primaryAccent
                )
                if (savedCfg.bankAccountHint.isNotBlank() || savedCfg.ifscCode.isNotBlank()) {
                    Text(
                        text = listOfNotNull(
                            savedCfg.bankAccountHint.takeIf { it.isNotBlank() },
                            savedCfg.ifscCode.takeIf { it.isNotBlank() }?.let { "IFSC: $it" }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = p10Label(
                        isHindi,
                        "अभिभावक किसी भी UPI ऐप (GPay, PhonePe, Paytm, BHIM) से यह QR स्कैन कर सकते हैं। डिमांड व बकाया PDF पर भी यही QR प्रिंट होगा।",
                        "Parents can scan with GPay, PhonePe, Paytm, or BHIM. This QR is also embedded automatically on Fee Demand & Dues Slip PDFs."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (canConfigureUpi) {
                    GlassButton(
                        text = p10Label(isHindi, "UPI विवरण बदलें", "Edit UPI Details"),
                        variant = GlassButtonVariant.Secondary,
                        onClick = { editMode = true },
                        modifier = Modifier.testTag("school_upi_edit_btn")
                    )
                }
            } else if (!editMode) {
                Text(
                    text = p10Label(
                        isHindi,
                        "इस विद्यालय के लिए अभी कोई UPI ID सेट नहीं है।",
                        "No school UPI ID configured yet."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Text(
                    text = p10Label(
                        isHindi,
                        "अपना स्कूल UPI ID दर्ज करें ताकि काउंटर संग्रह, 4-up डिमांड स्लिप और बकाया रसीद PDF में स्वचालित QR प्रिंट हो।",
                        "Save your school UPI ID so Cash/UPI counter checkout, 4-up Demand Slips, and Dues PDFs show a scannable school QR automatically."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                GlassTextField(
                    value = vpaInput,
                    onValueChange = { vpaInput = it; errorMsg = null },
                    label = p10Label(isHindi, "स्कूल UPI ID (VPA) *", "School UPI ID (VPA) *"),
                    placeholder = "schoolname@sbi",
                    singleLine = true,
                    modifier = Modifier.testTag("school_upi_vpa_input")
                )
                GlassTextField(
                    value = payeeInput,
                    onValueChange = { payeeInput = it; errorMsg = null },
                    label = p10Label(isHindi, "प्राप्तकर्ता नाम", "Payee Name"),
                    singleLine = true
                )
                GlassTextField(
                    value = bankHintInput,
                    onValueChange = { bankHintInput = it; errorMsg = null },
                    label = p10Label(isHindi, "बैंक नाम / खाता अंतिम 4 अंक (वैकल्पिक)", "Bank Name / A/C Hint (Optional)"),
                    singleLine = true
                )
                GlassTextField(
                    value = ifscInput,
                    onValueChange = { ifscInput = it.uppercase(); errorMsg = null },
                    label = p10Label(isHindi, "IFSC कोड (वैकल्पिक)", "IFSC Code (Optional)"),
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = includeAmount,
                        onCheckedChange = { includeAmount = it }
                    )
                    Text(
                        text = p10Label(isHindi, "QR में बकाया राशि पहले से भरें", "Pre-fill due amount inside QR"),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
                errorMsg?.let { err ->
                    Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
                }
                if (savedCfg.isValidForQr) {
                    SecondaryButton(
                        text = p10Label(isHindi, "QR प्रीव्यू देखें", "Back to QR Preview"),
                        leadingIcon = Icons.Default.QrCode2,
                        isHindi = isHindi,
                        onClick = { editMode = false }
                    )
                }
            }
        }
    }
}
