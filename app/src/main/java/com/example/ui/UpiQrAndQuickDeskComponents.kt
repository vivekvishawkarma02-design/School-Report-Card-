package com.example.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AppModule
import com.example.domain.DocumentVerifyEngine
import com.example.domain.SchoolClubOption
import com.example.domain.SchoolHouseOption
import com.example.domain.StudentGroupingRecord
import com.example.domain.UpiPaymentConfig
import com.example.domain.UpiPaymentEngine
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.util.CompactQrEncoder
import com.example.util.CompactQrMatrix
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr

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
                        label = suiteUiFmt(isHindi, "भुगतान राशि: {0}", "Amount: {0}", formatIndianRupees(amountRupees)),
                        tone = StatusTone.INFO,
                        isHindi = isHindi
                    )
                }
                Text(
                    text = p10Fmt(isHindi, "UPI आईडी: {0}", "UPI ID: {0}", savedCfg.normalizedVpa),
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
                    label = p10Label(isHindi, "स्कूल UPI ID *", "School UPI ID (VPA) *"),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentQuickDeskDialog(
    uiState: SchoolUiState,
    offlinePrefs: OfflinePrefsStore,
    initialStudent: StudentEntity? = null,
    isHindi: Boolean = uiState.phase10HindiLabels,
    onCollectFee: (StudentEntity) -> Unit,
    onOpenStudentProfile: (StudentEntity) -> Unit,
    onOpenTransport: () -> Unit,
    onOpenGatePass: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val spacing = AppTheme.spacing
    val orgId = uiState.activeOrg?.id.orEmpty()
    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val students = uiState.sessionStudents
    val launchFlags by LaunchSuiteFeatureFlags.state.collectAsStateWithLifecycle()
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Student Desk, 1 = Verify Document
    var searchQuery by remember { mutableStateOf("") }
    var selectedStudent by remember(initialStudent) {
        mutableStateOf(initialStudent ?: students.firstOrNull())
    }
    var verifyQuery by remember { mutableStateOf("") }
    var groupings by remember(orgId, schoolDocId) {
        mutableStateOf(offlinePrefs.loadStudentGroupings(orgId, schoolDocId))
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "वन-टैप छात्र डेस्क व सत्यापन", "1-Tap Student Desk & Verify"),
        icon = Icons.Default.VerifiedUser,
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = null,
        confirmTestTag = "quick_desk_close_btn"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassChip(
                    label = if (launchFlags.housesClubsEnabled) {
                        p10Label(isHindi, "छात्र डेस्क व समूह", "Student Desk & Groups")
                    } else {
                        p10Label(isHindi, "छात्र डेस्क", "Student Desk")
                    },
                    selected = activeTab == 0,
                    leadingIcon = Icons.Default.Person,
                    onClick = { activeTab = 0 },
                    modifier = Modifier.testTag("quick_desk_tab_student")
                )
                GlassChip(
                    label = p10Label(isHindi, "रसीद / स्लिप जांच", "Verify Receipt / Slip"),
                    selected = activeTab == 1,
                    leadingIcon = Icons.Default.VerifiedUser,
                    onClick = { activeTab = 1 },
                    modifier = Modifier.testTag("quick_desk_tab_verify")
                )
            }

            if (activeTab == 1) {
                GlassTextField(
                    value = verifyQuery,
                    onValueChange = { verifyQuery = it },
                    label = p10Label(isHindi, "रसीद नं. या VER-कोड लिखें", "Enter Receipt No. or VER-XXXXXXXX"),
                    placeholder = "RCP-001 or VER-...",
                    leadingIcon = Icons.Default.Search,
                    singleLine = true,
                    modifier = Modifier.testTag("quick_desk_verify_input")
                )
                val match = remember(verifyQuery, orgId, schoolDocId, uiState.feeReceipts, uiState.cashBookFeeReceipts) {
                    DocumentVerifyEngine.verifyReceiptQuery(
                        rawQuery = verifyQuery,
                        orgId = orgId,
                        schoolDocId = schoolDocId,
                        receipts = uiState.feeReceipts.ifEmpty { uiState.cashBookFeeReceipts }
                    )
                }
                if (verifyQuery.isBlank()) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "किसी भी शुल्क रसीद या डिमांड स्लिप का सत्यापन कोड या रसीद संख्या डालकर ऑफ़लाइन प्रामाणिकता जांचें।",
                            "Verify any fee receipt offline using its receipt number or printed VER-XXXXXXXX checksum code."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else if (match == null) {
                    StatusChip(
                        label = p10Label(isHindi, "कोई मेल खाती रसीद नहीं मिली", "No matching receipt found"),
                        tone = StatusTone.WARNING,
                        isHindi = isHindi
                    )
                } else {
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Regular,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_desk_verify_result")
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            StatusChip(
                                label = p10Label(isHindi, match.statusLabelHi, match.statusLabelEn),
                                tone = if (match.isValid) StatusTone.SUCCESS else StatusTone.ERROR,
                                leadingIcon = Icons.Default.CheckCircle,
                                isHindi = isHindi
                            )
                            Text(
                                text = p10Fmt(isHindi, "{0} ({1}) • प्रवेश {2}", "{0} ({1}) • Adm {2}", match.studentName, match.classSection, match.admNo),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${match.referenceNumber} • ${formatIndianRupees(match.amountRupees)} • ${match.dateIso}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Text(
                                text = p10Fmt(isHindi, "कोड: {0}", "Code: {0}", match.verifyCode),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primaryAccent
                            )
                        }
                    }
                }
            } else {
                GlassTextField(
                    value = searchQuery,
                    onValueChange = { q ->
                        searchQuery = q
                        val clean = q.trim()
                        if (clean.isNotEmpty()) {
                            students.firstOrNull {
                                it.name.contains(clean, ignoreCase = true) ||
                                    it.admNo.equals(clean, ignoreCase = true) ||
                                    it.mobile.contains(clean)
                            }?.let { selectedStudent = it }
                        }
                    },
                    label = p10Label(isHindi, "छात्र चुनें (नाम / प्रवेश नं.)", "Quick pick student (Name / Adm No.)"),
                    leadingIcon = Icons.Default.Search,
                    singleLine = true,
                    modifier = Modifier.testTag("quick_desk_student_search")
                )

                val st = selectedStudent
                if (st == null) {
                    Text(
                        text = p10Label(isHindi, "सक्रिय छात्र उपलब्ध नहीं हैं।", "No active student selected."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else {
                    val feeAccount = remember(st, uiState.feeStructures, uiState.feeReceipts, uiState.studentFeeOverrides) {
                        uiState.computeStudentFeeAccount(st)
                    }
                    val stuDocKey = uiState.studentDocIdFor(st.id).ifBlank { st.admNo.ifBlank { st.id.toString() } }
                    val loansCount = remember(stuDocKey, schoolDocId, uiState.libraryLoansBySchool) {
                        uiState.libraryLoansForSchool(schoolDocId).count {
                            it.borrowerId == stuDocKey && it.isOpen
                        }
                    }
                    val attendancePct = remember(stuDocKey, uiState.studentAttendanceSheets, schoolDocId, session) {
                        val sheets = uiState.studentAttendanceSheets.filter {
                            (schoolDocId.isBlank() || it.schoolId == schoolDocId) &&
                                (session.isBlank() || it.session.equals(session, ignoreCase = true))
                        }
                        var weighted = 0.0
                        var totalDays = 0
                        sheets.forEach { sheet ->
                            sheet.entries[stuDocKey]?.let { entry ->
                                weighted += entry.status.weight
                                totalDays += 1
                            }
                        }
                        if (totalDays > 0) ((weighted / totalDays.toDouble()) * 100.0).toInt().coerceIn(0, 100) else null
                    }
                    val examAvgPct = remember(st.id, uiState.allMarks) {
                        val vals = uiState.allMarks.filter { it.studentId == st.id }
                            .mapNotNull { it.rawValue.trim().toDoubleOrNull()?.takeIf { v -> v.isFinite() && v >= 0.0 } }
                        if (vals.isNotEmpty()) (vals.sum() / vals.size.toDouble()).toInt().coerceIn(0, 100) else null
                    }
                    val grouping = groupings[stuDocKey] ?: StudentGroupingRecord(studentKey = stuDocKey)
                    val quickContext = LocalContext.current
                    val quickFeedback = com.example.ui.feedback.LocalFeedbackController.current

                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Regular,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_desk_student_summary")
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AdaptiveTitleText(
                                text = "${st.name} (${st.className}-${st.section})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = p10Fmt(isHindi, "प्रवेश: {0} • रोल: {1} • सत्र: {2}", "Adm: {0} • Roll: {1} • Session: {2}", st.admNo.ifBlank { "-" }, st.rollNo, session),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                StatusChip(
                                    label = if (feeAccount.totalRemainingDue > 0) {
                                        suiteUiFmt(isHindi, "बकाया: {0}", "Due: {0}", formatIndianRupees(feeAccount.totalRemainingDue))
                                    } else {
                                        p10Label(isHindi, "शुल्क पूर्ण", "Fees Clear")
                                    },
                                    tone = if (feeAccount.totalRemainingDue > 0) StatusTone.WARNING else StatusTone.SUCCESS,
                                    leadingIcon = Icons.Default.Payments,
                                    isHindi = isHindi
                                )
                                StatusChip(
                                    label = if (st.usesTransport) {
                                        st.transportRouteName.ifBlank { p10Label(isHindi, "बस सक्रिय", "Bus Active") }
                                    } else {
                                        p10Label(isHindi, "बस नहीं", "No Bus")
                                    },
                                    tone = if (st.usesTransport) StatusTone.INFO else StatusTone.NEUTRAL,
                                    leadingIcon = Icons.Default.DirectionsBus,
                                    isHindi = isHindi
                                )
                                StatusChip(
                                    label = suiteUiFmt(isHindi, "पुस्तकालय: {0}", "Library Loans: {0}", loansCount),
                                    tone = if (loansCount > 0) StatusTone.INFO else StatusTone.NEUTRAL,
                                    leadingIcon = Icons.Default.LocalLibrary,
                                    isHindi = isHindi
                                )
                                if (attendancePct != null) {
                                    StatusChip(
                                        label = suiteUiFmt(isHindi, "उपस्थिति: {0}%", "Att: {0}%", attendancePct),
                                        tone = if (attendancePct >= 75) StatusTone.SUCCESS else StatusTone.WARNING,
                                        leadingIcon = Icons.Default.EventAvailable,
                                        isHindi = isHindi
                                    )
                                }
                                if (examAvgPct != null) {
                                    StatusChip(
                                        label = suiteUiFmt(isHindi, "अंक औसत: {0}%", "Marks Avg: {0}%", examAvgPct),
                                        tone = if (examAvgPct >= 60) StatusTone.SUCCESS else StatusTone.INFO,
                                        leadingIcon = Icons.Default.School,
                                        isHindi = isHindi
                                    )
                                }
                            }

                            if (launchFlags.housesClubsEnabled) {
                                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))

                                Text(
                                    text = p10Label(isHindi, "हाउस व क्लब समूह", "House & Club Group"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    SchoolHouseOption.entries.forEach { house ->
                                        GlassChip(
                                            label = suiteUiStr(isHindi, house.labelHi, house.labelEn),
                                            selected = grouping.houseId == house.id,
                                            onClick = {
                                                val updated = grouping.copy(houseId = house.id)
                                                offlinePrefs.saveStudentGrouping(orgId, schoolDocId, updated)
                                                groupings = offlinePrefs.loadStudentGroupings(orgId, schoolDocId)
                                            },
                                            modifier = Modifier.testTag("quick_desk_house_${house.id}")
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    SchoolClubOption.entries.forEach { club ->
                                        val selected = club.id in grouping.clubIds
                                        GlassChip(
                                            label = suiteUiStr(isHindi, club.labelHi, club.labelEn),
                                            selected = selected,
                                            leadingIcon = Icons.Default.Groups,
                                            onClick = {
                                                val nextClubs = if (selected) grouping.clubIds - club.id else grouping.clubIds + club.id
                                                val updated = grouping.copy(clubIds = nextClubs)
                                                offlinePrefs.saveStudentGrouping(orgId, schoolDocId, updated)
                                                groupings = offlinePrefs.loadStudentGroupings(orgId, schoolDocId)
                                            },
                                            modifier = Modifier.testTag("quick_desk_club_${club.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        if (uiState.canEditFees || uiState.canViewFees) {
                            GlassButton(
                                text = p10Label(isHindi, "फीस खोलें", "Collect Fee"),
                                leadingIcon = Icons.Default.Payments,
                                variant = GlassButtonVariant.Primary,
                                onClick = { onDismiss(); onCollectFee(st) },
                                modifier = Modifier.testTag("quick_desk_collect_btn")
                            )
                        }
                        GlassButton(
                            text = p10Label(isHindi, "पूरी प्रोफ़ाइल", "Full Profile"),
                            variant = GlassButtonVariant.Secondary,
                            onClick = { onDismiss(); onOpenStudentProfile(st) }
                        )
                        GlassButton(
                            text = p10Label(isHindi, "सारांश भेजें", "Share Summary"),
                            leadingIcon = Icons.Default.Share,
                            variant = GlassButtonVariant.Secondary,
                            onClick = {
                                val summaryText = buildString {
                                    appendLine("${st.name} (${st.className}-${st.section}, ${com.example.domain.i18n.suiteUiFmt(isHindi, "रोल {0}", "Roll {0}", st.rollNo)})")
                                    if (st.admNo.isNotBlank()) appendLine(com.example.domain.i18n.suiteUiFmt(isHindi, "प्रवेश सं.: {0}", "Adm No: {0}", st.admNo))
                                    attendancePct?.let { appendLine(com.example.domain.i18n.suiteUiFmt(isHindi, "उपस्थिति: {0}%", "Attendance: {0}%", it)) }
                                    examAvgPct?.let { appendLine(com.example.domain.i18n.suiteUiFmt(isHindi, "अंक औसत: {0}%", "Marks Avg: {0}%", it)) }
                                    appendLine(
                                        if (feeAccount.totalRemainingDue > 0)
                                            com.example.domain.i18n.suiteUiFmt(isHindi, "बकाया शुल्क: {0}", "Fee Due: {0}", formatIndianRupees(feeAccount.totalRemainingDue))
                                        else
                                            com.example.domain.i18n.suiteUiStr(isHindi, "शुल्क: चुकता", "Fees: Clear")
                                    )
                                    val busStatus = if (st.usesTransport) st.transportRouteName.ifBlank { com.example.domain.i18n.suiteUiStr(isHindi, "सक्रिय", "Active") } else com.example.domain.i18n.suiteUiStr(isHindi, "लागू नहीं", "Not subscribed")
                                    appendLine(com.example.domain.i18n.suiteUiFmt(isHindi, "बस: {0}", "Bus: {0}", busStatus))
                                }.trim()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Student Progress - ${st.name}")
                                    putExtra(Intent.EXTRA_TEXT, summaryText)
                                }
                                runCatching { quickContext.startActivity(Intent.createChooser(intent, null)) }
                                    .onFailure {
                                        quickFeedback.showError(com.example.domain.i18n.suiteUiStr(isHindi, "सारांश साझा करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share summary."))
                                    }
                            },
                            modifier = Modifier.testTag("quick_desk_share_btn")
                        )
                        if (uiState.canViewTransport) {
                            GlassButton(
                                text = p10Label(isHindi, "ट्रांसपोर्ट", "Transport"),
                                leadingIcon = Icons.Default.DirectionsBus,
                                variant = GlassButtonVariant.Secondary,
                                onClick = { onDismiss(); onOpenTransport() }
                            )
                        }
                        if (uiState.canView(AppModule.GATE)) {
                            GlassButton(
                                text = p10Label(isHindi, "गेट पास", "Gate Pass"),
                                variant = GlassButtonVariant.Secondary,
                                onClick = { onDismiss(); onOpenGatePass() }
                            )
                        }
                    }
                }
            }
        }
    }
}
