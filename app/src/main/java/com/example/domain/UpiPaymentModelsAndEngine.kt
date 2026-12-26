package com.example.domain

import java.security.MessageDigest
import java.util.Locale

/**
 * School UPI / Bank payment details (`fees.upiId` configuration) persisted locally per
 * organisation + school branch.
 *
 * Strictly display/print only: renders static QR codes on Fee Demand Slips, Dues Slips,
 * and Checkout modals without processing payments or launching billing intents.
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
     * Returns null whenever the school's configured VPA is blank or invalid.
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
