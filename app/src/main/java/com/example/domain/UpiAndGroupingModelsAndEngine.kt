package com.example.domain

import java.security.MessageDigest
import java.util.Locale

/**
 * School UPI / Bank payment details persisted per organisation + school branch.
 */
data class UpiPaymentConfig(
    val enabled: Boolean = false,
    val vpa: String = "",
    val payeeName: String = "",
    val bankAccountHint: String = "",
    val ifscCode: String = "",
    val includeAmountInQr: Boolean = true,
    val updatedAtMs: Long = 0L
) {
    val normalizedVpa: String
        get() = vpa.trim()

    val isValidForQr: Boolean
        get() = enabled && UpiPaymentEngine.isValidUpiVpa(normalizedVpa)
}

object UpiPaymentEngine {
    private val VPA_REGEX = Regex("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,32}$")
    private val IFSC_REGEX = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")

    fun isValidUpiVpa(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.length !in 5..97) return false
        if (clean.any { it.isWhitespace() || it.isISOControl() }) return false
        return VPA_REGEX.matches(clean)
    }

    fun isValidIfsc(raw: String): Boolean {
        val clean = raw.trim().uppercase(Locale.US)
        return clean.isEmpty() || IFSC_REGEX.matches(clean)
    }

    /**
     * Builds a compact NPCI `upi://pay` URI capped comfortably inside ISO QR v1..v8 capacity.
     */
    fun buildUpiPayUri(
        config: UpiPaymentConfig,
        amountRupees: Int,
        schoolNameFallback: String,
        studentAdmNo: String = "",
        transactionNote: String = ""
    ): String? {
        if (!isValidUpiVpa(config.normalizedVpa)) return null
        val vpa = config.normalizedVpa
        val payee = config.payeeName.trim().ifBlank { schoolNameFallback.trim() }.ifBlank { "School" }
            .replace(Regex("[\\r\\n]+"), " ")
            .take(40)
        val rawNote = buildString {
            if (transactionNote.isNotBlank()) {
                append(transactionNote.trim())
            } else {
                append("Fee")
                if (studentAdmNo.isNotBlank()) {
                    append(" ").append(studentAdmNo.trim())
                }
            }
        }
            .replace(Regex("[^a-zA-Z0-9 ._-]"), "")
            .trim()
            .take(40)

        return buildString {
            append("upi://pay?pa=").append(percentEncode(vpa))
            append("&pn=").append(percentEncode(payee))
            if (config.includeAmountInQr && amountRupees > 0) {
                append("&am=").append(amountRupees).append(".00")
            }
            append("&cu=INR")
            if (rawNote.isNotEmpty()) {
                append("&tn=").append(percentEncode(rawNote))
            }
        }
    }

    private fun percentEncode(input: String): String {
        val bytes = input.toByteArray(Charsets.UTF_8)
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val isUnreserved = (c in 'a'.code..'z'.code) ||
                (c in 'A'.code..'Z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            if (isUnreserved) {
                out.append(c.toChar())
            } else if (c == ' '.code) {
                out.append("%20")
            } else {
                out.append('%')
                out.append("0123456789ABCDEF"[c ushr 4])
                out.append("0123456789ABCDEF"[c and 0x0F])
            }
        }
        return out.toString()
    }
}

enum class VerifyDocType(val wireCode: String, val labelEn: String, val labelHi: String) {
    FEE_RECEIPT("RCP", "Fee Receipt", "शुल्क रसीद"),
    DUES_SLIP("DUE", "Fee Dues Slip", "बकाया स्लिप"),
    DEMAND_SLIP("DEM", "Demand Slip", "डिमांड स्लिप")
}

data class DocumentVerificationMatch(
    val docType: VerifyDocType,
    val referenceNumber: String,
    val studentName: String,
    val classSection: String,
    val admNo: String,
    val amountRupees: Int,
    val dateIso: String,
    val verifyCode: String,
    val statusLabelEn: String,
    val statusLabelHi: String,
    val isValid: Boolean
)

/**
 * Generates and verifies deterministic tamper-evident document verification codes (`VER-XXXXXXXX`)
 * offline from organisation, school, student admission no., document number, and amount.
 */
object DocumentVerifyEngine {
    private const val PREFIX = "VER-"
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun computeVerifyCode(
        orgId: String,
        schoolDocId: String,
        docType: VerifyDocType,
        referenceNumber: String,
        admNo: String,
        amountRupees: Int
    ): String {
        val canonical = listOf(
            orgId.trim(),
            schoolDocId.trim(),
            docType.wireCode,
            referenceNumber.trim().uppercase(Locale.US),
            admNo.trim().uppercase(Locale.US),
            amountRupees.coerceAtLeast(0).toString()
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        val chars = CharArray(8) { idx ->
            val v = digest[idx].toInt() and 0xFF
            ALPHABET[v % ALPHABET.length]
        }
        return PREFIX + String(chars)
    }

    fun verifyReceiptQuery(
        rawQuery: String,
        orgId: String,
        schoolDocId: String,
        receipts: List<FeeReceiptRecord>
    ): DocumentVerificationMatch? {
        val q = rawQuery.trim()
        if (q.isBlank()) return null
        val matched = receipts.firstOrNull { r ->
            if (r.receiptNumber.equals(q, ignoreCase = true)) {
                true
            } else {
                val expectedCode = computeVerifyCode(
                    orgId = orgId,
                    schoolDocId = schoolDocId,
                    docType = VerifyDocType.FEE_RECEIPT,
                    referenceNumber = r.receiptNumber,
                    admNo = r.studentAdmNo,
                    amountRupees = r.amountPaid
                )
                expectedCode.equals(q, ignoreCase = true)
            }
        } ?: return null

        val code = computeVerifyCode(
            orgId = orgId,
            schoolDocId = schoolDocId,
            docType = VerifyDocType.FEE_RECEIPT,
            referenceNumber = matched.receiptNumber,
            admNo = matched.studentAdmNo,
            amountRupees = matched.amountPaid
        )
        return DocumentVerificationMatch(
            docType = VerifyDocType.FEE_RECEIPT,
            referenceNumber = matched.receiptNumber,
            studentName = matched.studentName,
            classSection = "${matched.className}-${matched.section}",
            admNo = matched.studentAdmNo,
            amountRupees = matched.amountPaid,
            dateIso = matched.receiptDateIso,
            verifyCode = code,
            statusLabelEn = if (matched.isCancelled) "Cancelled Receipt" else "Verified Paid Receipt",
            statusLabelHi = if (matched.isCancelled) "रद्द रसीद" else "सत्यापित भुगतान रसीद",
            isValid = !matched.isCancelled
        )
    }
}

enum class CircularTemplateKind(
    val id: String,
    val chipLabelEn: String,
    val chipLabelHi: String,
    val titleEn: String,
    val titleHi: String,
    val bodyEn: String,
    val bodyHi: String
) {
    HOLIDAY(
        id = "holiday",
        chipLabelEn = "Holiday",
        chipLabelHi = "अवकाश",
        titleEn = "School Holiday Notice",
        titleHi = "विद्यालय अवकाश सूचना",
        bodyEn = "Dear Parents, the school will remain closed on the scheduled holiday date. Regular classes will resume the next working day at normal timing.",
        bodyHi = "प्रिय अभिभावकगण, निर्धारित अवकाश तिथि को विद्यालय बंद रहेगा। अगले कार्यदिवस से कक्षाएँ अपने नियमित समय पर संचालित होंगी।"
    ),
    PTM(
        id = "ptm",
        chipLabelEn = "PTM",
        chipLabelHi = "अभिभावक बैठक",
        titleEn = "Parent-Teacher Meeting (PTM)",
        titleHi = "अभिभावक-शिक्षक बैठक (PTM) सूचना",
        bodyEn = "Dear Parents, a Parent-Teacher Meeting is scheduled to discuss academic progress, attendance, and upcoming assessments. Kindly attend with your ward's diary.",
        bodyHi = "प्रिय अभिभावकगण, छात्रों की शैक्षणिक प्रगति, उपस्थिति एवं आगामी परीक्षाओं पर चर्चा हेतु अभिभावक-शिक्षक बैठक आयोजित की जा रही है। कृपया समय पर उपस्थित हों।"
    ),
    EXAM_ALERT(
        id = "exam",
        chipLabelEn = "Exam Alert",
        chipLabelHi = "परीक्षा",
        titleEn = "Examination Schedule & Guidelines",
        titleHi = "परीक्षा समय-सारणी एवं आवश्यक निर्देश",
        bodyEn = "Dear Parents, upcoming examination schedules and admit card instructions are now live. Ensure students reach 15 minutes before reporting time with complete stationery.",
        bodyHi = "प्रिय अभिभावकगण, आगामी परीक्षाओं की समय-सारणी व प्रवेश-पत्र निर्देश जारी कर दिए गए हैं। कृपया सुनिश्चित करें कि छात्र समय से 15 मिनट पूर्व पूर्ण सामग्री सहित उपस्थित हों।"
    ),
    FEE_REMINDER(
        id = "fee",
        chipLabelEn = "Fee Reminder",
        chipLabelHi = "शुल्क सूचना",
        titleEn = "Monthly / Term Fee Deposit Reminder",
        titleHi = "मासिक / त्रैमासिक शुल्क जमा सूचना",
        bodyEn = "Dear Parents, kindly clear pending tuition/transport fees before the due date to avoid late fee charges. You may pay via School UPI QR or at the office counter.",
        bodyHi = "प्रिय अभिभावकगण, कृपया विलंब शुल्क से बचने हेतु देय तिथि से पहले लंबित विद्यालय/परिवहन शुल्क जमा कराएँ। आप स्कूल UPI QR या कार्यालय काउंटर पर भुगतान कर सकते हैं।"
    ),
    BUS_TIMING(
        id = "bus",
        chipLabelEn = "Bus Timing",
        chipLabelHi = "बस समय",
        titleEn = "School Transport Route & Timing Update",
        titleHi = "स्कूल बस रूट एवं समय सूचना",
        bodyEn = "Dear Parents, students using school transport are requested to report at their designated bus stop 5 minutes before the scheduled pickup time. Track live status in the Parent App.",
        bodyHi = "प्रिय अभिभावकगण, बस सुविधा लेने वाले सभी छात्र निर्धारित समय से 5 मिनट पहले अपने स्टॉप पर पहुँचें। लाइव बस स्थिति पैरेंट ऐप में देखें।"
    ),
    ONLINE_CLASS(
        id = "online_class",
        chipLabelEn = "Online Class",
        chipLabelHi = "ऑनलाइन कक्षा",
        titleEn = "Online Study Group / Live Class Schedule",
        titleHi = "ऑनलाइन अध्ययन समूह / लाइव कक्षा सूचना",
        bodyEn = "Dear Parents & Students, the verified live class link and study group notes have been published in Class Diary / Homework. Join on time using the Parent App link.",
        bodyHi = "प्रिय अभिभावक एवं छात्र, लाइव ऑनलाइन कक्षा का सुरक्षित लिंक एवं अध्ययन सामग्री क्लास डायरी / होमवर्क में साझा की गई है। समय पर जुड़ें।"
    )
}

/**
 * Sanitizes Zoom / Google Meet / Teams HTTPS URLs for Class Diary & Parent App sync.
 */
object OnlineClassLinkHelper {
    private const val PREFIX = "[Live Class]"
    private val URL_REGEX = Regex("https://[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(?:/[^\\s<>\"']*)?")

    fun sanitizeMeetingUrl(raw: String): String? {
        val clean = raw.trim()
        if (clean.isEmpty() || clean.length > 240) return null
        if (!clean.startsWith("https://", ignoreCase = true)) return null
        if (clean.any { it.isWhitespace() || it.isISOControl() }) return null
        val normalized = "https://" + clean.substring(8)
        return URL_REGEX.find(normalized)?.value?.takeIf { it.length == normalized.length }
    }

    fun extractMeetingUrl(note: String): String? =
        URL_REGEX.find(note)?.value

    fun stripMeetingLine(note: String): String {
        return note.lines()
            .filterNot { it.trim().startsWith(PREFIX, ignoreCase = true) || URL_REGEX.matches(it.trim()) }
            .joinToString("\n")
            .trim()
    }

    fun mergeNoteAndMeetingUrl(baseNote: String, rawMeetingUrl: String): String {
        val cleanBase = stripMeetingLine(baseNote)
        val cleanUrl = sanitizeMeetingUrl(rawMeetingUrl) ?: return cleanBase
        return if (cleanBase.isBlank()) {
            "$PREFIX $cleanUrl"
        } else {
            "$cleanBase\n$PREFIX $cleanUrl"
        }
    }
}

enum class SchoolHouseOption(val id: String, val labelEn: String, val labelHi: String) {
    NONE("none", "Unassigned", "अनिर्धारित"),
    RED("red", "Red House (Shivaji)", "रेड हाउस (शिवाजी)"),
    BLUE("blue", "Blue House (Tagore)", "ब्लू हाउस (टैगोर)"),
    GREEN("green", "Green House (Raman)", "ग्रीन हाउस (रमन)"),
    YELLOW("yellow", "Yellow House (Teresa)", "येलो हाउस (टेरेसा)");

    companion object {
        fun fromId(id: String?): SchoolHouseOption =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class SchoolClubOption(val id: String, val labelEn: String, val labelHi: String) {
    SCIENCE("science", "Science & Robotics", "विज्ञान व रोबोटिक्स"),
    CODING("coding", "Coding & Digital", "कोडिंग व डिजिटल"),
    SPORTS("sports", "Sports & Athletics", "खेलकूद व एथलेटिक्स"),
    ECO("eco", "Eco & Nature", "प्रकृति एवं इको क्लब"),
    DEBATE("debate", "Literary & Debate", "साहित्य व वाद-विवाद");

    companion object {
        fun fromId(id: String?): SchoolClubOption? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
}

data class StudentGroupingRecord(
    val studentKey: String,
    val houseId: String = SchoolHouseOption.NONE.id,
    val clubIds: List<String> = emptyList(),
    val updatedAtMs: Long = 0L
)
