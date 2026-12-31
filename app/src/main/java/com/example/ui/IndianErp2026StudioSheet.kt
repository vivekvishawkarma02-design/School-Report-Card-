package com.example.ui

import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ApaarUdiseRow
import com.example.domain.FeedbackEffectSpec
import com.example.domain.FeedbackEffectsCatalog
import com.example.domain.HolisticProgressInput
import com.example.domain.IndianErp2026ModulesEngine
import com.example.domain.StudentRiskAlert
import com.example.domain.StudentRiskInput
import com.example.domain.TeacherAvailabilitySlot
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSheet
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun IndianErp2026StudioSheet(
    schoolName: String,
    sessionLabel: String,
    isHindi: Boolean,
    realTeacherSlots: List<TeacherAvailabilitySlot> = emptyList(),
    realRiskAlerts: List<StudentRiskAlert> = emptyList(),
    realApaarRows: List<ApaarUdiseRow> = emptyList(),
    onTriggerEffect: (FeedbackEffectSpec) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) } // 0=APAAR/UDISE+, 1=NEP 360 HPC, 2=Smart Proxy, 3=OTP Gate, 4=Radar & UPI

    // Tab 0: APAAR/PEN (start from real synced student when available, never fictional names)
    var studentName by remember(realApaarRows) { mutableStateOf(realApaarRows.firstOrNull()?.studentName.orEmpty()) }
    var className by remember(realApaarRows) { mutableStateOf(realApaarRows.firstOrNull()?.className.orEmpty()) }
    var apaarInput by remember { mutableStateOf("") }
    var penInput by remember { mutableStateOf("") }
    var consentChecked by remember { mutableStateOf(false) }

    // Tab 1: NEP 360 HPC
    var cognitive by remember { mutableStateOf("") }
    var socio by remember { mutableStateOf("") }
    var cocurr by remember { mutableStateOf("") }
    var reflection by remember { mutableStateOf("") }

    // Tab 2: Smart Proxy
    var reqSubject by remember { mutableStateOf("") }
    var proxyNotice by remember { mutableStateOf("") }

    // Tab 3: OTP Gate Pass
    var gateStudent by remember(realApaarRows) { mutableStateOf(realApaarRows.firstOrNull()?.studentName.orEmpty()) }
    var gateOtp by remember { mutableStateOf("") }

    // Tab 4: Radar & UPI
    var attPct by remember { mutableStateOf("") }
    var priorScore by remember { mutableStateOf("") }
    var latestScore by remember { mutableStateOf("") }
    var overdueDays by remember { mutableStateOf("") }
    var upiId by remember { mutableStateOf("") }
    var upiAmt by remember { mutableStateOf("") }
    var upiOutput by remember { mutableStateOf("") }

    GlassSheet(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "ERP 2026 टूल्स (APAAR · HPC · UPI)", "ERP 2026 Suite (APAAR · HPC · Proxy · OTP · UPI)")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(label = "APAAR/UDISE+", selected = tab == 0, leadingIcon = Icons.Default.Badge, onClick = { tab = 0 })
                GlassChip(label = "NEP 360° HPC", selected = tab == 1, leadingIcon = Icons.Default.Print, onClick = { tab = 1 })
                GlassChip(label = suiteUiStr(isHindi, "स्मार्ट प्रॉक्सी", "Smart Proxy"), selected = tab == 2, leadingIcon = Icons.Default.SwapHoriz, onClick = { tab = 2 })
                GlassChip(label = suiteUiStr(isHindi, "OTP गेट पास", "OTP Gate Pass"), selected = tab == 3, leadingIcon = Icons.Default.Lock, onClick = { tab = 3 })
                GlassChip(label = suiteUiStr(isHindi, "रडार व UPI", "Radar & UPI"), selected = tab == 4, leadingIcon = Icons.Default.Insights, onClick = { tab = 4 })
            }
            HorizontalDivider()

            when (tab) {
                0 -> {
                    val row = ApaarUdiseRow("S1", studentName, className, apaarInput, penInput, consentChecked)
                    val validation = IndianErp2026ModulesEngine.validateApaarAndPen(row)
                    if (realApaarRows.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            realApaarRows.take(6).forEach { candidate ->
                                GlassChip(
                                    label = candidate.studentName,
                                    selected = studentName == candidate.studentName,
                                    onClick = {
                                        studentName = candidate.studentName
                                        className = candidate.className
                                    }
                                )
                            }
                        }
                    }
                    GlassTextField(value = studentName, onValueChange = { studentName = it }, label = suiteUiStr(isHindi, "छात्र नाम", "Student Name"))
                    GlassTextField(value = className, onValueChange = { className = it }, label = suiteUiStr(isHindi, "कक्षा", "Class"))
                    GlassTextField(value = apaarInput, onValueChange = { apaarInput = it.filter(Char::isDigit).take(12) }, label = suiteUiStr(isHindi, "APAAR आईडी (12 अंक)", "APAAR ID (12 Digits)"))
                    GlassTextField(value = penInput, onValueChange = { penInput = it.filter(Char::isDigit).take(11) }, label = suiteUiStr(isHindi, "PEN (11 अंक)", "PEN (11 Digits)"))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
                        Text(
                            text = suiteUiStr(isHindi, "अभिभावक की डिजिटल APAAR सहमति प्राप्त", "Parent digital APAAR consent obtained"),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    StatusMessageBox(
                        tone = if (validation.readyForUdiseExport) StatusMessageTone.SUCCESS else StatusMessageTone.NEUTRAL,
                        message = suiteUiStr(isHindi, validation.messageHi, validation.messageEn),
                        modifier = Modifier.fillMaxWidth()
                    )
                    var csvShareError by remember { mutableStateOf(false) }
                    GlassButton(
                        text = suiteUiStr(isHindi, "UDISE+ CSV एक्सपोर्ट (BOM सुरक्षित)", "Share UDISE+ Safe CSV"),
                        leadingIcon = Icons.Default.Share,
                        onClick = {
                            val csv = IndianErp2026ModulesEngine.exportUdiseApaarCsv(listOf(row))
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "APAAR_UDISE_Export.csv")
                                putExtra(Intent.EXTRA_TEXT, csv)
                            }
                            runCatching { context.startActivity(Intent.createChooser(share, null)) }
                                .onSuccess {
                                    csvShareError = false
                                    onTriggerEffect(FeedbackEffectsCatalog.find("REPORT_CARD", "EXPORTED"))
                                }
                                .onFailure { csvShareError = true }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (csvShareError) {
                        StatusMessageBox(
                            tone = StatusMessageTone.WARNING,
                            message = suiteUiStr(isHindi, "CSV साझा करने के लिए कोई ऐप उपलब्ध नहीं है।", "No app available to share CSV.")
                        )
                    }
                }

                1 -> {
                    val hpc = HolisticProgressInput(
                        schoolName = schoolName,
                        studentName = studentName,
                        classOrBatch = className,
                        sessionLabel = sessionLabel,
                        cognitiveScore = cognitive.toIntOrNull() ?: 0,
                        socioEmotionalScore = socio.toIntOrNull() ?: 0,
                        coCurricularScore = cocurr.toIntOrNull() ?: 0,
                        selfReflection = reflection,
                        peerAppreciation = "",
                        teacherRemark = ""
                    )
                    val (avg, band) = IndianErp2026ModulesEngine.computeHolisticBand(hpc)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassTextField(value = cognitive, onValueChange = { cognitive = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "संज्ञानात्मक", "Cognitive"), modifier = Modifier.weight(1f))
                        GlassTextField(value = socio, onValueChange = { socio = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "सामाजिक-भावनात्मक", "SEL"), modifier = Modifier.weight(1f))
                        GlassTextField(value = cocurr, onValueChange = { cocurr = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "सह-पाठ्यचर्या", "Co-Curr"), modifier = Modifier.weight(1f))
                    }
                    GlassTextField(value = reflection, onValueChange = { reflection = it.take(300) }, label = suiteUiStr(isHindi, "छात्र स्व-मूल्यांकन", "Student Self-Reflection"), singleLine = false)
                    Text(suiteUiFmt(isHindi, "PARAKH 360° सूचकांक: {0} / 100 · {1}", "PARAKH 360° Index: {0} / 100 · {1}", avg, band), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    GlassButton(
                        text = suiteUiStr(isHindi, "A4 होलिस्टिक कार्ड प्रिंट करें", "Print A4 Holistic Card"),
                        leadingIcon = Icons.Default.Print,
                        onClick = {
                            val html = IndianErp2026ModulesEngine.buildHolisticProgressHtml(hpc, isHindi = isHindi)
                            printErpHtml(context, "HPC_${studentName.ifBlank { "Student" }}", html)
                            onTriggerEffect(FeedbackEffectsCatalog.find("REPORT_CARD", "PRINTED"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                2 -> {
                    GlassTextField(value = reqSubject, onValueChange = { reqSubject = it }, label = suiteUiStr(isHindi, "अनुपस्थित शिक्षक का विषय", "Absent Teacher's Subject"))
                    Text(
                        text = suiteUiStr(isHindi, "निष्पक्ष लोड संतुलन (डबल-बुकिंग के बिना) — आपके मौजूदा टाइमटेबल/छुट्टी रिकॉर्ड के साथ।", "Fair-load balancer (zero double-booking) designed as a helper over existing leaves & substitutions."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GlassButton(
                        text = suiteUiStr(isHindi, "सर्वश्रेष्ठ प्रॉक्सी सुझाएं", "Recommend Fairest Proxy"),
                        leadingIcon = Icons.Default.SwapHoriz,
                        onClick = {
                            if (realTeacherSlots.isEmpty()) {
                                proxyNotice = suiteUiStr(
                                    isHindi,
                                    "अभी शिक्षक व टाइमटेबल डेटा सिंक नहीं हुआ है। कृपया पहले शिक्षक जोड़ें।",
                                    "No teachers or timetable synced yet. Add teachers first to recommend a fair proxy."
                                )
                            } else {
                                val pick = IndianErp2026ModulesEngine.recommendProxyTeacher(reqSubject, realTeacherSlots)
                                proxyNotice = if (pick != null) {
                                    suiteUiFmt(
                                        isHindi,
                                        "सुझाया गया प्रॉक्सी: {0} ({1}, आज की प्रॉक्सी: {2})",
                                        "Recommended proxy: {0} ({1}, today's proxies: {2})",
                                        pick.teacherName,
                                        pick.subjectSpecialty.ifBlank { suiteUiStr(isHindi, "सामान्य", "General") },
                                        pick.proxiesAssignedToday
                                    )
                                } else {
                                    suiteUiStr(isHindi, "इस पीरियड में कोई खाली शिक्षक उपलब्ध नहीं है।", "No free teacher available for this period.")
                                }
                                onTriggerEffect(FeedbackEffectsCatalog.find("TIMETABLE", "GENERATED"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (proxyNotice.isNotBlank()) {
                        StatusMessageBox(
                            tone = StatusMessageTone.INFO,
                            message = proxyNotice,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                3 -> {
                    GlassTextField(value = gateStudent, onValueChange = { gateStudent = it }, label = suiteUiStr(isHindi, "छात्र नाम", "Student Name"))
                    Text(
                        text = suiteUiStr(isHindi, "मौजूदा गेट पास मॉड्यूल के लिए सुरक्षित 6-अंकीय OTP जनरेटर।", "SecureRandom 6-digit early-exit OTP helper complementing existing GatePassRecord storage."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GlassButton(
                        text = suiteUiStr(isHindi, "नया 6-अंकीय OTP बनाएं", "Generate 6-Digit Exit OTP"),
                        leadingIcon = Icons.Default.Lock,
                        onClick = {
                            gateOtp = IndianErp2026ModulesEngine.generateGatePassOtp()
                            onTriggerEffect(FeedbackEffectsCatalog.find("SECURITY", "GENERATED"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (gateOtp.isNotBlank()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(suiteUiFmt(isHindi, "गेट निकास OTP · {0}", "Gate Exit OTP · {0}", gateStudent), style = MaterialTheme.typography.labelLarge)
                                Text(gateOtp, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = suiteUiStr(isHindi, "केवल अधिकृत अभिभावक सत्यापन पर ही निकास दें।", "Release student only after guardian shows matching OTP."),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                else -> {
                    val alert = IndianErp2026ModulesEngine.evaluateStudentRisk(
                        StudentRiskInput(
                            studentName = studentName,
                            attendancePercent = attPct.toIntOrNull() ?: 100,
                            priorExamPercent = priorScore.toIntOrNull() ?: 0,
                            latestExamPercent = latestScore.toIntOrNull() ?: 0,
                            overdueFeeDays = overdueDays.toIntOrNull() ?: 0
                        )
                    )
                    if (realRiskAlerts.isNotEmpty()) {
                        Text(
                            text = suiteUiFmt(isHindi, "सक्रिय छात्र जोखिम ({0})", "Live Student Risk Alerts ({0})", realRiskAlerts.size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        realRiskAlerts.take(5).forEach { liveAlert ->
                            val rList = if (liveAlert.reasonsHi.size == liveAlert.reasonsEn.size) {
                                liveAlert.reasonsEn.mapIndexed { i, en -> suiteUiStr(isHindi, liveAlert.reasonsHi[i], en) }
                            } else if (isHindi) {
                                liveAlert.reasonsHi
                            } else {
                                liveAlert.reasonsEn
                            }
                            StatusMessageBox(
                                tone = if (liveAlert.severity == "HIGH") StatusMessageTone.DANGER else StatusMessageTone.WARNING,
                                message = "${liveAlert.severity} · ${liveAlert.studentName} — ${rList.joinToString(" · ")}",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        HorizontalDivider()
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GlassTextField(value = attPct, onValueChange = { attPct = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "उपस्थिति %", "Att %"), modifier = Modifier.weight(1f))
                            GlassTextField(value = priorScore, onValueChange = { priorScore = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "पिछला %", "Prev %"), modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GlassTextField(value = latestScore, onValueChange = { latestScore = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "नया %", "New %"), modifier = Modifier.weight(1f))
                            GlassTextField(value = overdueDays, onValueChange = { overdueDays = it.filter(Char::isDigit).take(3) }, label = suiteUiStr(isHindi, "बकाया दिन", "Due days"), modifier = Modifier.weight(1f))
                        }
                    }
                    val reasons = if (alert.reasonsHi.size == alert.reasonsEn.size) {
                        alert.reasonsEn.mapIndexed { i, en -> suiteUiStr(isHindi, alert.reasonsHi[i], en) }
                    } else if (isHindi) {
                        alert.reasonsHi
                    } else {
                        alert.reasonsEn
                    }
                    StatusMessageBox(
                        tone = if (alert.severity == "HIGH") StatusMessageTone.DANGER else StatusMessageTone.INFO,
                        message = suiteUiFmt(
                            isHindi,
                            "प्रारंभिक चेतावनी: {0} — {1}",
                            "Early Warning: {0} — {1}",
                            alert.severity,
                            reasons.ifEmpty { listOf(suiteUiStr(isHindi, "स्वस्थ", "Healthy")) }.joinToString(" · ")
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider()
                    GlassTextField(value = upiId, onValueChange = { upiId = it }, label = suiteUiStr(isHindi, "स्कूल भारत UPI आईडी (name@bank)", "School Bharat UPI ID (name@bank)"))
                    GlassTextField(value = upiAmt, onValueChange = { upiAmt = it.filter(Char::isDigit).take(6) }, label = suiteUiStr(isHindi, "राशि (₹)", "Amount (₹)"))
                    GlassButton(
                        text = suiteUiStr(isHindi, "UPI भुगतान लिंक तैयार करें", "Build Bharat UPI Payment URI"),
                        leadingIcon = Icons.Default.QrCode2,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            IndianErp2026ModulesEngine.buildBharatUpiUri(upiId, schoolName, upiAmt.toIntOrNull() ?: 0, "Fee - $studentName")
                                .onSuccess { uri ->
                                    upiOutput = uri
                                    onTriggerEffect(FeedbackEffectsCatalog.find("FEES", "GENERATED"))
                                }
                                .onFailure { err ->
                                    upiOutput = err.message ?: suiteUiStr(isHindi, "अमान्य UPI", "Invalid UPI")
                                }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (upiOutput.isNotBlank()) {
                        Text(upiOutput, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = suiteUiStr(isHindi, "नोट: यह भुगतान की पुष्टि नहीं है; रसीद केवल बैंक/स्कूल सत्यापन के बाद जारी करें।", "Note: Building a UPI link does not confirm payment; verify bank settlement before issuing a Paid receipt."),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun printErpHtml(context: Context, jobName: String, html: String) {
    runCatching {
        val webView = WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = view.createPrintDocumentAdapter(jobName)
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .build()
                pm.print(jobName, adapter, attrs)
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
