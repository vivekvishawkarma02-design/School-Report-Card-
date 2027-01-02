package com.example.domain

import java.net.URLEncoder
import java.security.SecureRandom

/**
 * Companion 2026 Indian School ERP Engine (zero duplication with existing core tables):
 * 1) APAAR ID (12-digit) / PEN (11-digit) & UDISE+ readiness validation + safe CSV export
 * 2) NEP 2020 360-degree Holistic Progress Card (HPC) scoring + A4 HTML output
 * 3) Fair-load Smart Substitution proxy recommender (plugs into existing leaves/substitutions)
 * 4) SecureRandom 6-digit OTP Digital Gate Pass helper (plugs into existing gatePasses)
 * 5) Early Warning Student Radar + Dynamic Bharat UPI QR payload builder
 */
data class ApaarUdiseRow(
    val studentId: String,
    val studentName: String,
    val className: String,
    val apaarId: String,
    val penId: String,
    val parentConsentGiven: Boolean
)

data class ApaarValidationResult(
    val apaarValid: Boolean,
    val penValid: Boolean,
    val readyForUdiseExport: Boolean,
    val messageEn: String,
    val messageHi: String
)

data class HolisticProgressInput(
    val schoolName: String,
    val studentName: String,
    val classOrBatch: String,
    val sessionLabel: String,
    val cognitiveScore: Int,       // 0..100
    val socioEmotionalScore: Int,  // 0..100
    val coCurricularScore: Int,    // 0..100
    val selfReflection: String,
    val peerAppreciation: String,
    val teacherRemark: String
)

data class TeacherAvailabilitySlot(
    val teacherName: String,
    val subjectSpecialty: String,
    val isAbsent: Boolean,
    val isBusyThisPeriod: Boolean,
    val proxiesAssignedToday: Int
)

data class StudentRiskInput(
    val studentName: String,
    val attendancePercent: Int,
    val priorExamPercent: Int,
    val latestExamPercent: Int,
    val overdueFeeDays: Int
)

data class StudentRiskAlert(
    val studentName: String,
    val severity: String, // HIGH, MEDIUM, LOW
    val reasonsEn: List<String>,
    val reasonsHi: List<String>
)

object IndianErp2026ModulesEngine {

    private val apaarRegex = Regex("^\\d{12}$")
    private val penRegex = Regex("^\\d{11}$")
    private val upiIdRegex = Regex("^[A-Za-z0-9._-]{2,64}@[A-Za-z]{2,32}$")
    private val secureRandom = SecureRandom()

    fun validateApaarAndPen(row: ApaarUdiseRow): ApaarValidationResult {
        val cleanApaar = row.apaarId.filter(Char::isDigit)
        val cleanPen = row.penId.filter(Char::isDigit)
        val apaarOk = apaarRegex.matches(cleanApaar)
        val penOk = penRegex.matches(cleanPen)
        val ready = apaarOk && penOk && row.parentConsentGiven
        val msgEn = when {
            ready -> "Ready for APAAR & UDISE+ export"
            !row.parentConsentGiven -> "Waiting for parent digital consent"
            !apaarOk -> "APAAR ID must be 12 digits"
            else -> "PEN must be 11 digits"
        }
        val msgHi = when {
            ready -> "APAAR व UDISE+ एक्सपोर्ट के लिए तैयार"
            !row.parentConsentGiven -> "अभिभावक की डिजिटल सहमति लंबित"
            !apaarOk -> "APAAR ID ठीक 12 अंकों की होनी चाहिए"
            else -> "PEN ठीक 11 अंकों का होना चाहिए"
        }
        return ApaarValidationResult(apaarOk, penOk, ready, msgEn, msgHi)
    }

    fun exportUdiseApaarCsv(rows: List<ApaarUdiseRow>): String {
        fun csvCell(raw: String): String {
            val safe = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                "'$raw"
            } else {
                raw
            }
            return "\"${safe.replace("\"", "\"\"")}\""
        }
        return buildString {
            append('\uFEFF')
            appendLine("StudentID,Name,Class,APAAR_12,PEN_11,ParentConsent,Ready")
            rows.forEach { r ->
                val v = validateApaarAndPen(r)
                appendLine(
                    listOf(
                        csvCell(r.studentId),
                        csvCell(r.studentName),
                        csvCell(r.className),
                        csvCell(r.apaarId.filter(Char::isDigit)),
                        csvCell(r.penId.filter(Char::isDigit)),
                        csvCell(if (r.parentConsentGiven) "YES" else "NO"),
                        csvCell(if (v.readyForUdiseExport) "READY" else "PENDING")
                    ).joinToString(",")
                )
            }
        }.trimEnd('\r', '\n')
    }

    fun computeHolisticBand(input: HolisticProgressInput): Pair<Int, String> {
        val avg = (
            input.cognitiveScore.coerceIn(0, 100) +
                input.socioEmotionalScore.coerceIn(0, 100) +
                input.coCurricularScore.coerceIn(0, 100)
            ) / 3
        val band = when {
            avg >= 85 -> "Stream (Proficient)"
            avg >= 70 -> "Mountain (Progressing)"
            else -> "Beginner (Emerging)"
        }
        return avg to band
    }

    fun buildHolisticProgressHtml(input: HolisticProgressInput, isHindi: Boolean = false): String {
        val (avg, band) = computeHolisticBand(input)
        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
        return """
            <!DOCTYPE html>
            <html>
            <head><meta charset="UTF-8"/>
            <style>
              @page { size: A4 portrait; margin: 12mm; }
              body { font-family: Arial, sans-serif; color: #0f172a; line-height: 1.5; }
              .card { border: 2px solid #15437d; border-radius: 8px; padding: 16px; }
              h1 { margin: 0; font-size: 20px; color: #15437d; text-align: center; }
              .sub { text-align: center; color: #475569; margin-bottom: 12px; }
              table { width: 100%; border-collapse: collapse; margin: 12px 0; }
              th, td { border: 1px solid #94a3b8; padding: 8px; text-align: left; }
              th { background: #eff6ff; }
            </style></head>
            <body>
              <div class="card">
                <h1>${esc(input.schoolName.ifBlank { com.example.domain.i18n.suiteUiStr(isHindi, "विद्यालय", "School") })} — ${com.example.domain.i18n.suiteUiStr(isHindi, "NEP 2020 समग्र प्रगति कार्ड", "NEP 2020 Holistic Progress Card")}</h1>
                <div class="sub">${esc(input.sessionLabel)} · ${esc(input.studentName)} · ${esc(input.classOrBatch)}</div>
                <table>
                  <tr><th>${com.example.domain.i18n.suiteUiStr(isHindi, "क्षेत्र (PARAKH 360°)", "Domain (PARAKH 360°)")}</th><th>${com.example.domain.i18n.suiteUiStr(isHindi, "अंक / 100", "Score / 100")}</th></tr>
                  <tr><td>${com.example.domain.i18n.suiteUiStr(isHindi, "संज्ञानात्मक एवं शैक्षणिक दक्षता", "Cognitive & Academic Mastery")}</td><td>${input.cognitiveScore.coerceIn(0, 100)}</td></tr>
                  <tr><td>${com.example.domain.i18n.suiteUiStr(isHindi, "सामाजिक-भावनात्मक एवं मूल्य", "Socio-Emotional & Values")}</td><td>${input.socioEmotionalScore.coerceIn(0, 100)}</td></tr>
                  <tr><td>${com.example.domain.i18n.suiteUiStr(isHindi, "सह-पाठ्यचर्या, कला एवं खेल", "Co-Curricular, Art & Sports")}</td><td>${input.coCurricularScore.coerceIn(0, 100)}</td></tr>
                  <tr><th>${com.example.domain.i18n.suiteUiStr(isHindi, "समग्र सूचकांक", "Overall Holistic Index")}</th><th>$avg / 100 · ${esc(band)}</th></tr>
                </table>
                <p><b>${com.example.domain.i18n.suiteUiStr(isHindi, "छात्र स्व-आकलन:", "Student Self-Reflection:")}</b> ${esc(input.selfReflection.ifBlank { "—" })}</p>
                <p><b>${com.example.domain.i18n.suiteUiStr(isHindi, "सहपाठी प्रशंसा:", "Peer Appreciation:")}</b> ${esc(input.peerAppreciation.ifBlank { "—" })}</p>
                <p><b>${com.example.domain.i18n.suiteUiStr(isHindi, "शिक्षक टिप्पणी:", "Teacher Remark:")}</b> ${esc(input.teacherRemark.ifBlank { "—" })}</p>
              </div>
            </body></html>
        """.trimIndent()
    }

    /** Picks the fairest free teacher for substitution (zero double-booking). */
    fun recommendProxyTeacher(
        requiredSubject: String,
        candidates: List<TeacherAvailabilitySlot>
    ): TeacherAvailabilitySlot? {
        val eligible = candidates.filter { !it.isAbsent && !it.isBusyThisPeriod }
        if (eligible.isEmpty()) return null
        return eligible.minWithOrNull(
            compareBy<TeacherAvailabilitySlot> {
                if (it.subjectSpecialty.equals(requiredSubject.trim(), ignoreCase = true)) 0 else 1
            }.thenBy { it.proxiesAssignedToday }
                .thenBy { it.teacherName }
        )
    }

    fun generateGatePassOtp(random: SecureRandom = secureRandom): String =
        "%06d".format(random.nextInt(1_000_000))

    fun evaluateStudentRisk(input: StudentRiskInput): StudentRiskAlert {
        val reasonsEn = mutableListOf<String>()
        val reasonsHi = mutableListOf<String>()
        val att = input.attendancePercent.coerceIn(0, 100)
        val drop = input.priorExamPercent - input.latestExamPercent
        if (att < 75) {
            reasonsEn += "Low attendance ($att%)"
            reasonsHi += "कम उपस्थिति ($att%)"
        }
        if (drop >= 15) {
            reasonsEn += "Score drop (-$drop%)"
            reasonsHi += "अंकों में गिरावट (-$drop%)"
        }
        if (input.overdueFeeDays > 30) {
            reasonsEn += "Fee overdue (${input.overdueFeeDays} days)"
            reasonsHi += "फ़ीस बकाया (${input.overdueFeeDays} दिन)"
        }
        val sev = when {
            reasonsEn.size >= 2 || att < 60 -> "HIGH"
            reasonsEn.size == 1 -> "MEDIUM"
            else -> "LOW"
        }
        return StudentRiskAlert(input.studentName, sev, reasonsEn, reasonsHi)
    }

    /** Builds a clean NPCI Bharat UPI deep-link URI (never marks payment paid by itself). */
    fun buildBharatUpiUri(
        payeeVpa: String,
        payeeName: String,
        amountInr: Int,
        transactionNote: String
    ): Result<String> = runCatching {
        val vpa = payeeVpa.trim()
        require(upiIdRegex.matches(vpa)) { "Invalid UPI ID format (expected name@bank)" }
        require(amountInr in 1..500_000) { "Amount must be between ₹1 and ₹5,00,000" }
        val pn = URLEncoder.encode(payeeName.trim().ifBlank { "School Fee Desk" }.take(60), "UTF-8")
        val tn = URLEncoder.encode(transactionNote.trim().ifBlank { "Fee Reminder" }.take(60), "UTF-8")
        "upi://pay?pa=$vpa&pn=$pn&am=$amountInr.00&cu=INR&tn=$tn"
    }
}
