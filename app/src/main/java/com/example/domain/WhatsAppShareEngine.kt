package com.example.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Canonical unified WhatsApp share engine for Task Q1-a:
 * - Single Indian mobile normaliser (`+91XXXXXXXXXX` / `91XXXXXXXXXX` for wa.me)
 * - Bilingual template rendering with placeholders (`{student}`, `{guardian}`, `{class}`, `{amount}`, `{date}`, `{months}`, `{school}`, etc.)
 * - Privacy scrubber (redacts Aadhaar, PAN, and sensitive document numbers from WhatsApp messages & logs)
 * - Duplicate-send-today detector backed by `feeMessageSentLogs`
 * - One-by-one resumable guided bulk queue (`"3 / 40"`, Send, Sent?, Skip, Next, Resume)
 */
object WhatsAppPhoneNormalizer {

    /**
     * Canonical Indian mobile normaliser used across Fees, Import, Birthdays, Enquiries, PTM,
     * Attendance, Result Analysis, Class Diary, and Student Profile.
     *
     * Strips spaces, hyphens, parentheses, `+`, leading `0`, `091`, `0091`, and `91`.
     * Accepts valid 10-digit Indian mobile numbers starting with `[6-9]`.
     */
    fun normalizeIndianMobile(raw: String?): PhoneValidationResult {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return PhoneValidationResult.Invalid("Mobile number is missing")
        }
        val digitsOnly = trimmed.filter { it.isDigit() }
        val tenDigits = when {
            digitsOnly.length == 10 -> digitsOnly
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> digitsOnly.substring(1)
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> digitsOnly.substring(2)
            digitsOnly.length == 13 && (digitsOnly.startsWith("091") || digitsOnly.startsWith("910")) -> digitsOnly.substring(3)
            digitsOnly.length == 14 && (digitsOnly.startsWith("0091") || digitsOnly.startsWith("0910")) -> digitsOnly.substring(4)
            else -> return PhoneValidationResult.Invalid(
                "Must be a 10-digit Indian mobile number (found ${digitsOnly.length} digits)"
            )
        }
        if (tenDigits.length != 10 || tenDigits.first() !in '6'..'9') {
            return PhoneValidationResult.Invalid("Indian mobile number must start with 6, 7, 8, or 9")
        }
        return PhoneValidationResult.Valid(
            e164WithPlus = "+91$tenDigits",
            waMeDigits = "91$tenDigits",
            tenDigitNational = tenDigits
        )
    }

    fun normalizeOrNull(raw: String?): PhoneValidationResult.Valid? =
        normalizeIndianMobile(raw) as? PhoneValidationResult.Valid

    fun normalizeOrEmptyE164(raw: String?): String =
        normalizeOrNull(raw)?.e164WithPlus.orEmpty()

    fun maskMobileForLog(raw: String?): String {
        val valid = normalizeOrNull(raw)
        if (valid != null) {
            return "XXXXXX${valid.tenDigitNational.takeLast(4)}"
        }
        val digits = raw.orEmpty().filter { it.isDigit() }
        return when {
            digits.length >= 4 -> "XXXXXX${digits.takeLast(4)}"
            digits.isNotEmpty() -> "XXXXXX"
            else -> "—"
        }
    }

    fun buildWaMeUrl(waMeDigits: String, messageText: String): String {
        val sanitizedText = WhatsAppPrivacySanitizer.sanitizeOutgoingText(messageText)
        val encoded = percentEncodeUtf8(sanitizedText)
        return "https://wa.me/$waMeDigits?text=$encoded"
    }

    fun buildWaMeUrlFromRaw(rawMobile: String?, messageText: String): String? {
        val valid = normalizeOrNull(rawMobile) ?: return null
        return buildWaMeUrl(valid.waMeDigits, messageText)
    }

    private fun percentEncodeUtf8(input: String): String {
        val bytes = input.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val ch = b.toInt() and 0xFF
            val isUnreserved = (ch in 'A'.code..'Z'.code) ||
                (ch in 'a'.code..'z'.code) ||
                (ch in '0'.code..'9'.code) ||
                ch == '-'.code || ch == '_'.code || ch == '.'.code || ch == '~'.code
            if (isUnreserved) {
                sb.append(ch.toChar())
            } else {
                sb.append('%')
                sb.append(String.format(Locale.US, "%02X", ch))
            }
        }
        return sb.toString()
    }
}

object WhatsAppPrivacySanitizer {
    private val AADHAAR_REGEX = Regex("""(?<!\d)\d{4}[\s-]?\d{4}[\s-]?\d{4}(?!\d)""")
    private val PAN_REGEX = Regex("""(?i)\b[A-Z]{5}\d{4}[A-Z]\b""")
    private val LABELED_DOC_REGEX = Regex(
        """(?i)\b(?:aadhaar|aadhar|uidai|pan\s*(?:no|number)?|passport|voter\s*id|driving\s*licen[cs]e|आधार|पैन)\b\s*[:#\-]?\s*[A-Z0-9\-\s]{4,20}"""
    )
    private val LOG_PHONE_REGEX = Regex("""(?<!\d)(?:\+?91[\s-]?)?([6-9]\d{5})(\d{4})(?!\d)""")
    private val PARENT_LINK_TOKEN_REGEX = Regex(
        """(?<![A-Za-z0-9_~-])[A-Za-z0-9_-]{1,128}~[ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjklmnpqrstuvwxyz23456789]{6,8}(?![A-Za-z0-9_~-])"""
    )

    private fun isAllowlistedParentLinkToken(candidate: String): Boolean {
        val sepIdx = candidate.indexOf(ParentLinkCodeEngine.LINK_TOKEN_SEPARATOR)
        if (sepIdx <= 0 || sepIdx != candidate.lastIndexOf(ParentLinkCodeEngine.LINK_TOKEN_SEPARATOR)) return false
        val orgPart = candidate.substring(0, sepIdx)
        val codePart = candidate.substring(sepIdx + 1)
        // Require at least one letter / '_' / '-' in orgId so a raw 12-digit Aadhaar cannot bypass redaction via "~CODE".
        return ParentLinkCodeEngine.isValidOrgId(orgPart) &&
            orgPart.any { it.isLetter() || it == '_' || it == '-' } &&
            ParentLinkCodeEngine.isValidCodeFormat(codePart)
    }

    private fun maskParentLinkTokens(raw: String): Pair<String, List<Pair<String, String>>> {
        if (!raw.contains(ParentLinkCodeEngine.LINK_TOKEN_SEPARATOR)) return raw to emptyList()
        val replacements = mutableListOf<Pair<String, String>>()
        val masked = PARENT_LINK_TOKEN_REGEX.replace(raw) { match ->
            val token = match.value
            if (!isAllowlistedParentLinkToken(token)) {
                token
            } else {
                val placeholder = "\uE000PLNK${replacements.size}\uE001"
                replacements.add(placeholder to token)
                placeholder
            }
        }
        return masked to replacements
    }

    private fun restoreParentLinkTokens(text: String, replacements: List<Pair<String, String>>): String {
        if (replacements.isEmpty()) return text
        var restored = text
        for ((placeholder, token) in replacements) {
            restored = restored.replace(placeholder, token)
        }
        return restored
    }

    fun containsSensitiveDocumentNumber(raw: String): Boolean {
        if (raw.isBlank()) return false
        val (masked, _) = maskParentLinkTokens(raw)
        return AADHAAR_REGEX.containsMatchIn(masked) ||
            PAN_REGEX.containsMatchIn(masked) ||
            LABELED_DOC_REGEX.containsMatchIn(masked)
    }

    /**
     * Removes Aadhaar, PAN, and labelled identity-document numbers before opening WhatsApp
     * or persisting WhatsApp share previews, while keeping valid Parent App link tokens intact.
     */
    fun sanitizeOutgoingText(raw: String): String {
        if (raw.isEmpty()) return ""
        val (masked, replacements) = maskParentLinkTokens(raw)
        val cleaned = masked
            .replace(LABELED_DOC_REGEX, "[ID Redacted]")
            .replace(AADHAAR_REGEX, "[ID Redacted]")
            .replace(PAN_REGEX, "[ID Redacted]")
        return restoreParentLinkTokens(cleaned, replacements)
    }

    /**
     * Sanitizes message text before storing in `feeMessageSentLogs` or emitting to UI logs:
     * strips document IDs and masks embedded phone numbers while keeping valid Parent App link tokens intact.
     */
    fun maskSensitiveForLog(raw: String): String {
        if (raw.isEmpty()) return ""
        val (masked, replacements) = maskParentLinkTokens(raw)
        val docCleaned = masked
            .replace(LABELED_DOC_REGEX, "[ID Redacted]")
            .replace(AADHAAR_REGEX, "[ID Redacted]")
            .replace(PAN_REGEX, "[ID Redacted]")
            .replace(LOG_PHONE_REGEX) { match ->
                "XXXXXX${match.groupValues[2]}"
            }
        return restoreParentLinkTokens(docCleaned, replacements)
    }
}

enum class WhatsAppMessageType(
    val wireFeeType: FeeMessageType,
    val contextPrefix: String,
    val labelEn: String,
    val labelHi: String,
    val defaultTemplateEn: String,
    val defaultTemplateHi: String
) {
    FEE_DUE_REMINDER(
        wireFeeType = FeeMessageType.FEE_DUE_REMINDER,
        contextPrefix = "DUE",
        labelEn = "Fee Due Reminder",
        labelHi = "बकाया शुल्क रिमाइंडर",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_FEE_DUE_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {school} में {student} (कक्षा {class}) की {months} की फीस ₹{amount} बकाया है। कृपया शीघ्र जमा करें।"
    ),
    FEE_RECEIPT(
        wireFeeType = FeeMessageType.FEE_RECEIPT,
        contextPrefix = "RCP",
        labelEn = "Fee Receipt",
        labelHi = "शुल्क रसीद",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_FEE_RECEIPT_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {school} में {student} (कक्षा {class}) की {months} की फीस ₹{amount} प्राप्त हुई। धन्यवाद।"
    ),
    TRANSPORT_DUE_REMINDER(
        wireFeeType = FeeMessageType.TRANSPORT_DUE_REMINDER,
        contextPrefix = "TRN",
        labelEn = "Transport Due",
        labelHi = "परिवहन शुल्क बकाया",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_TRANSPORT_DUE_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {school} में {student} (कक्षा {class}) की {months} की वाहन फीस ₹{amount} बकाया है। कृपया शीघ्र जमा करें।"
    ),
    ATTENDANCE_ABSENT(
        wireFeeType = FeeMessageType.GENERAL,
        contextPrefix = "ABSENT",
        labelEn = "Absent Note",
        labelHi = "अनुपस्थिति सूचना",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_ABSENT_NOTE_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {student} (कक्षा {class}) दिनांक {date} को {school} में अनुपस्थित रहे। कृपया कक्षा शिक्षक को सूचित करें।"
    ),
    RESULT_MARKSHEET_READY(
        wireFeeType = FeeMessageType.GENERAL,
        contextPrefix = "RESULT",
        labelEn = "Result / Marksheet Ready",
        labelHi = "परिणाम / मार्कशीट तैयार",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_RESULT_READY_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {student} (कक्षा {class}) की {exam} परीक्षा परिणाम / मार्कशीट {school} में तैयार है। कृपया स्कूल से प्राप्त करें।"
    ),
    DIARY_HOMEWORK(
        wireFeeType = FeeMessageType.GENERAL,
        contextPrefix = "DIARY",
        labelEn = "Class Diary / Homework",
        labelHi = "कक्षा डायरी / गृहकार्य",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_DIARY_NOTE_TEMPLATE,
        defaultTemplateHi = "{school} • कक्षा {class} दैनिक डायरी ({date}): {homework}"
    ),
    BIRTHDAY_WISH(
        wireFeeType = FeeMessageType.GENERAL,
        contextPrefix = "BIRTHDAY",
        labelEn = "Birthday Wish",
        labelHi = "जन्मदिन शुभकामना",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_BIRTHDAY_TEMPLATE,
        defaultTemplateHi = "जन्मदिन की हार्दिक शुभकामनाएँ {student} (कक्षा {class})! {school} परिवार आपके उज्ज्वल भविष्य की कामना करता है।"
    ),
    ENQUIRY_FOLLOW_UP(
        wireFeeType = FeeMessageType.GENERAL,
        contextPrefix = "ENQUIRY",
        labelEn = "Enquiry Follow-up",
        labelHi = "प्रवेश पूछताछ",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_ENQUIRY_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {school} में {student} (कक्षा {class}) के प्रवेश पूछताछ के लिए धन्यवाद। कृपया स्कूल कार्यालय आएं या यहाँ उत्तर दें।"
    ),
    PTM_INVITE(
        wireFeeType = FeeMessageType.GENERAL,
        contextPrefix = "PTM",
        labelEn = "PTM Invitation",
        labelHi = "पीटीएम आमंत्रण",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_PTM_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {school} में {student} (कक्षा {class}) के लिए अभिभावक-शिक्षक बैठक (PTM) दिनांक {date} को है। कृपया समय पर पधारें।"
    ),
    GENERAL_ANNOUNCEMENT(
        wireFeeType = FeeMessageType.GENERAL,
        contextPrefix = "ANNOUNCE",
        labelEn = "General Announcement",
        labelHi = "सामान्य सूचना",
        defaultTemplateEn = FeeMessageTemplates.DEFAULT_GENERAL_TEMPLATE,
        defaultTemplateHi = "नमस्ते {guardian} जी, {school} की ओर से {student} (कक्षा {class}) के लिए महत्वपूर्ण सूचना ({date})।"
    );

    fun defaultTemplate(isHindi: Boolean): String = if (isHindi) defaultTemplateHi else defaultTemplateEn

    fun buildContextKey(detail: String): String {
        val clean = detail.trim().ifBlank { LeaveSubDateUtils.todayIso() }
        return if (clean.startsWith("$contextPrefix|", ignoreCase = true) ||
            clean.startsWith("${contextPrefix}_", ignoreCase = true)
        ) {
            clean.take(80)
        } else {
            "${contextPrefix}|$clean".take(80)
        }
    }

    companion object {
        fun fromLog(log: FeeMessageSentLog): WhatsAppMessageType {
            val ctx = log.contextKey.trim().uppercase(Locale.US)
            return when (log.messageType) {
                FeeMessageType.FEE_DUE_REMINDER -> FEE_DUE_REMINDER
                FeeMessageType.FEE_RECEIPT -> FEE_RECEIPT
                FeeMessageType.TRANSPORT_DUE_REMINDER -> TRANSPORT_DUE_REMINDER
                FeeMessageType.GENERAL -> entries.firstOrNull {
                    it.wireFeeType == FeeMessageType.GENERAL &&
                        (ctx.startsWith("${it.contextPrefix}|") || ctx.startsWith("${it.contextPrefix}_"))
                } ?: GENERAL_ANNOUNCEMENT
            }
        }
    }
}

data class WhatsAppTemplateValues(
    val student: String = "",
    val guardian: String = "",
    val classSection: String = "",
    val section: String = "",
    val rollNo: String = "",
    val amount: String = "",
    val date: String = "",
    val months: String = "",
    val school: String = "",
    val exam: String = "",
    val subject: String = "",
    val homework: String = "",
    val age: String = "",
    val percentage: String = "",
    val serial: String = "",
    val route: String = ""
)

object WhatsAppTemplateRenderer {

    fun templateFor(
        templates: FeeMessageTemplates,
        type: WhatsAppMessageType,
        isHindi: Boolean,
        customOverride: String? = null
    ): String {
        if (!customOverride.isNullOrBlank()) return customOverride
        val configured = when (type) {
            WhatsAppMessageType.FEE_DUE_REMINDER -> templates.feeDueTemplate
            WhatsAppMessageType.FEE_RECEIPT -> templates.feeReceiptTemplate
            WhatsAppMessageType.TRANSPORT_DUE_REMINDER -> templates.transportDueTemplate
            WhatsAppMessageType.ATTENDANCE_ABSENT -> templates.absentNoteTemplate
            WhatsAppMessageType.RESULT_MARKSHEET_READY -> templates.resultReadyTemplate
            WhatsAppMessageType.DIARY_HOMEWORK -> templates.diaryNoteTemplate
            WhatsAppMessageType.BIRTHDAY_WISH -> templates.birthdayTemplate
            WhatsAppMessageType.ENQUIRY_FOLLOW_UP -> templates.enquiryTemplate
            WhatsAppMessageType.PTM_INVITE -> templates.ptmTemplate
            WhatsAppMessageType.GENERAL_ANNOUNCEMENT -> templates.generalTemplate
        }
        val clean = configured.trim()
        val isEnglishDefault = clean == type.defaultTemplateEn.trim()
        return if (clean.isEmpty() || (isHindi && isEnglishDefault)) {
            type.defaultTemplate(isHindi = true)
        } else {
            clean
        }
    }

    fun render(
        template: String,
        values: WhatsAppTemplateValues,
        isHindi: Boolean = false
    ): String {
        val resolvedStudent = values.student.trim().ifBlank { suiteUiStr(isHindi, "छात्र", "Student") }
        val resolvedGuardian = values.guardian.trim().ifBlank { suiteUiStr(isHindi, "अभिभावक", "Guardian") }
        val resolvedClass = values.classSection.trim().ifBlank { "—" }
        val resolvedSchool = values.school.trim().ifBlank { "School" }
        val resolvedDate = values.date.trim().ifBlank { LeaveSubDateUtils.todayIso() }

        val replaced = template
            .replace("{student}", resolvedStudent, ignoreCase = true)
            .replace("{studentName}", resolvedStudent, ignoreCase = true)
            .replace("{child}", resolvedStudent, ignoreCase = true)
            .replace("{childName}", resolvedStudent, ignoreCase = true)
            .replace("{name}", resolvedStudent, ignoreCase = true)
            .replace("{guardian}", resolvedGuardian, ignoreCase = true)
            .replace("{father}", resolvedGuardian, ignoreCase = true)
            .replace("{parent}", resolvedGuardian, ignoreCase = true)
            .replace("{class}", resolvedClass, ignoreCase = true)
            .replace("{className}", resolvedClass, ignoreCase = true)
            .replace("{section}", values.section.trim(), ignoreCase = true)
            .replace("{roll}", values.rollNo.trim(), ignoreCase = true)
            .replace("{amount}", values.amount.trim().ifBlank { "0" }, ignoreCase = true)
            .replace("{date}", resolvedDate, ignoreCase = true)
            .replace("{months}", values.months.trim().ifBlank { suiteUiStr(isHindi, "वर्तमान सत्र", "Current Session") }, ignoreCase = true)
            .replace("{school}", resolvedSchool, ignoreCase = true)
            .replace("{schoolName}", resolvedSchool, ignoreCase = true)
            .replace("{exam}", values.exam.trim(), ignoreCase = true)
            .replace("{subject}", values.subject.trim(), ignoreCase = true)
            .replace("{homework}", values.homework.trim(), ignoreCase = true)
            .replace("{age}", values.age.trim(), ignoreCase = true)
            .replace("{percentage}", values.percentage.trim(), ignoreCase = true)
            .replace("{serial}", values.serial.trim(), ignoreCase = true)
            .replace("{route}", values.route.trim(), ignoreCase = true)
            .replace(Regex(" {2,}"), " ")
            .trim()

        return WhatsAppPrivacySanitizer.sanitizeOutgoingText(replaced)
    }

    fun renderForType(
        templates: FeeMessageTemplates,
        type: WhatsAppMessageType,
        values: WhatsAppTemplateValues,
        isHindi: Boolean,
        customOverride: String? = null
    ): String {
        val rawTpl = templateFor(templates, type, isHindi, customOverride)
        return render(rawTpl, values, isHindi)
    }
}

data class DuplicateSendWarning(
    val previousLog: FeeMessageSentLog,
    val countSentToday: Int,
    val messageEn: String,
    val messageHi: String
)

object DuplicateSendDetector {

    fun findDuplicateSentToday(
        sentLogs: List<FeeMessageSentLog>,
        studentId: String,
        messageType: WhatsAppMessageType,
        todayIso: String = LeaveSubDateUtils.todayIso(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DuplicateSendWarning? {
        if (studentId.isBlank() || sentLogs.isEmpty()) return null
        val (dayStartMs, dayEndMs) = dayRangeMs(todayIso, timeZone)
        val matchesToday = sentLogs.filter { log ->
            log.studentId == studentId &&
                WhatsAppMessageType.fromLog(log) == messageType &&
                log.sentAtMs in dayStartMs until dayEndMs
        }.sortedByDescending { it.sentAtMs }

        val latest = matchesToday.firstOrNull() ?: return null
        return DuplicateSendWarning(
            previousLog = latest,
            countSentToday = matchesToday.size,
            messageEn = "Already sent '${messageType.labelEn}' to ${latest.studentName.ifBlank { "this student" }} today (${matchesToday.size}x). Send again?",
            messageHi = "${latest.studentName.ifBlank { "इस छात्र" }} को आज पहले ही '${messageType.labelHi}' (${matchesToday.size} बार) भेजा जा चुका है। क्या फिर भेजना है?"
        )
    }

    private fun dayRangeMs(isoDate: String, timeZone: TimeZone): Pair<Long, Long> {
        val parts = isoDate.trim().split("-")
        if (parts.size != 3) {
            val now = System.currentTimeMillis()
            return (now - 86_400_000L) to (now + 86_400_000L)
        }
        val y = parts[0].toIntOrNull() ?: 2026
        val m = ((parts[1].toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        val d = (parts[2].toIntOrNull() ?: 1).coerceIn(1, 31)
        val cal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
        return start to cal.timeInMillis
    }
}

data class WhatsAppBulkQueueItem(
    val id: String,
    val studentDocId: String,
    val studentName: String,
    val classSection: String,
    val guardianName: String,
    val rawMobile: String,
    val messageType: WhatsAppMessageType,
    val contextKey: String,
    val messageText: String,
    val alreadySentBeforeStart: Boolean = false
) {
    val phoneValidation: PhoneValidationResult
        get() = WhatsAppPhoneNormalizer.normalizeIndianMobile(rawMobile)
}

data class WhatsAppBulkQueueState(
    val titleEn: String,
    val titleHi: String,
    val items: List<WhatsAppBulkQueueItem> = emptyList(),
    val currentIndex: Int = 0,
    val sentIds: Set<String> = emptySet(),
    val skippedIds: Set<String> = emptySet(),
    val isActive: Boolean = false,
    val awaitingSentConfirmation: Boolean = false
) {
    val totalCount: Int get() = items.size
    val currentItem: WhatsAppBulkQueueItem? get() = items.getOrNull(currentIndex)
    val completedCount: Int get() = sentIds.size + skippedIds.size
    val remainingCount: Int get() = (items.size - currentIndex).coerceAtLeast(0)
    val isFinished: Boolean get() = items.isNotEmpty() && currentIndex >= items.size
    val hasResumableProgress: Boolean
        get() = !isActive && items.isNotEmpty() && currentIndex in 0 until items.size &&
            (completedCount > 0 || currentIndex > 0)

    fun progressLabel(isHindi: Boolean): String {
        if (items.isEmpty()) return "0 / 0"
        val displayIdx = (currentIndex + 1).coerceAtMost(items.size)
        return suiteUiFmt(isHindi, "{0} / {1} ({0} में से)", "{0} of {1}", displayIdx, items.size)
    }
}

object WhatsAppBulkQueueEngine {
    fun startQueue(
        titleEn: String,
        titleHi: String,
        items: List<WhatsAppBulkQueueItem>,
        skipAlreadySent: Boolean = true
    ): WhatsAppBulkQueueState {
        val preSent = if (skipAlreadySent) items.filter { it.alreadySentBeforeStart }.map { it.id }.toSet() else emptySet()
        val firstIndex = items.indexOfFirst { it.id !in preSent }.let { if (it >= 0) it else items.size }
        return WhatsAppBulkQueueState(
            titleEn = titleEn,
            titleHi = titleHi,
            items = items,
            currentIndex = firstIndex,
            sentIds = preSent,
            skippedIds = emptySet(),
            isActive = items.isNotEmpty(),
            awaitingSentConfirmation = false
        )
    }

    fun resumeQueue(state: WhatsAppBulkQueueState): WhatsAppBulkQueueState =
        state.copy(isActive = true, awaitingSentConfirmation = false)

    fun pauseQueue(state: WhatsAppBulkQueueState): WhatsAppBulkQueueState =
        state.copy(isActive = false, awaitingSentConfirmation = false)

    fun markLaunched(state: WhatsAppBulkQueueState): WhatsAppBulkQueueState =
        state.copy(awaitingSentConfirmation = true)

    fun markCurrentSentAndAdvance(state: WhatsAppBulkQueueState): WhatsAppBulkQueueState {
        val cur = state.currentItem ?: return state.copy(awaitingSentConfirmation = false)
        val nextSent = state.sentIds + cur.id
        return advanceToNextPending(
            state.copy(sentIds = nextSent, awaitingSentConfirmation = false),
            fromIndex = state.currentIndex + 1
        )
    }

    fun skipCurrentAndAdvance(state: WhatsAppBulkQueueState): WhatsAppBulkQueueState {
        val cur = state.currentItem ?: return state.copy(awaitingSentConfirmation = false)
        val nextSkipped = state.skippedIds + cur.id
        return advanceToNextPending(
            state.copy(skippedIds = nextSkipped, awaitingSentConfirmation = false),
            fromIndex = state.currentIndex + 1
        )
    }

    fun cancelSentPromptStayOnCurrent(state: WhatsAppBulkQueueState): WhatsAppBulkQueueState =
        state.copy(awaitingSentConfirmation = false)

    fun advanceNextWithoutMarking(state: WhatsAppBulkQueueState): WhatsAppBulkQueueState =
        advanceToNextPending(state.copy(awaitingSentConfirmation = false), fromIndex = state.currentIndex + 1)

    private fun advanceToNextPending(
        state: WhatsAppBulkQueueState,
        fromIndex: Int
    ): WhatsAppBulkQueueState {
        var idx = fromIndex
        while (idx < state.items.size) {
            val id = state.items[idx].id
            if (id !in state.sentIds && id !in state.skippedIds) {
                return state.copy(currentIndex = idx)
            }
            idx++
        }
        return state.copy(currentIndex = state.items.size)
    }
}
