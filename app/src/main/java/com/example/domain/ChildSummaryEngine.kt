package com.example.domain

import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Parent Data Contract v1 — Pure Kotlin Child Summary Builder & Sanitizer.
 *
 * Zero Android / Firebase dependencies so every allow-list, PII-redaction, truncation,
 * hash-stability, and LEFT-window invariant is unit-testable on the JVM.
 *
 * Document path: `organisations/{orgId}/childSummaries/{childKey}`
 * (`childKey` = stable student Firestore docId).
 */
object ChildSummaryContract {
    const val SCHEMA_VERSION: Int = 1
    const val STATUS_ACTIVE: String = "ACTIVE"
    const val STATUS_LEFT: String = "LEFT"

    /** Days a LEFT child's summary stays readable (fees/receipts only) before stopping publication. */
    const val LEFT_READ_ONLY_WINDOW_DAYS: Int = LeavingHookContext.DEFAULT_READ_ONLY_WINDOW_DAYS
    const val MILLIS_PER_DAY: Long = LeavingHookContext.MILLIS_PER_DAY

    const val MAX_GUARDIANS_PER_CHILD: Int = 4
    const val MAX_ATTENDANCE_RECENT_DAYS: Int = 31
    const val MAX_RECENT_RECEIPTS: Int = 10
    const val MAX_PENDING_MONTHS: Int = 18
    const val MAX_INSTALLMENTS: Int = 12
    const val MAX_POLICY_NOTE_CHARS: Int = 120
    const val MAX_RESULTS: Int = 5
    const val MAX_RESULT_SUBJECTS: Int = 12
    const val MAX_NOTICES: Int = 10
    const val MAX_DIARY_ENTRIES: Int = 60
    const val MAX_CURRICULUM_SUBJECTS: Int = 12
    const val MAX_CURRICULUM_SUBJECT_CHARS: Int = 40
    const val MAX_CURRICULUM_CHAPTER_TITLE_CHARS: Int = 80
    const val MAX_LIBRARY_OPEN_LOANS: Int = 5
    const val MAX_LIBRARY_BOOK_TITLE_CHARS: Int = 80

    const val MAX_NOTICE_TITLE_CHARS: Int = 100
    const val MAX_NOTICE_BODY_CHARS: Int = 300
    const val MAX_DIARY_SUBJECT_CHARS: Int = 60
    const val MAX_DIARY_TEXT_CHARS: Int = 200

    const val DIARY_KIND_HOMEWORK: String = "HOMEWORK"
    const val DIARY_KIND_NOTE: String = "NOTE"

    /** Hard cap well under Firestore's 1 MiB limit and the 100 KB contract target. */
    const val MAX_DOCUMENT_BYTES: Int = 90_000

    /** Strict allow-list of top-level keys permitted in `childSummaries/{childKey}`. */
    val ALLOWED_TOP_LEVEL_KEYS: Set<String> = setOf(
        "schemaVersion",
        "orgId",
        "schoolId",
        "schoolDisplayName",
        "childKey",
        "childName",
        "className",
        "section",
        "rollNo",
        "photoUrl",
        "status",
        "readOnlyUntilMs",
        "guardianUids",
        "updatedAtMs",
        "publishedAtMs",
        "summaryHash",
        "truncated",
        "attendance",
        "fees",
        "results",
        "notices",
        "diary",
        "nextEvent",
        "transport",
        "curriculum",
        "library",
        "timetable",
        "calendar",
        "lastLinkCode",
        "studentRootId",
        "promotedFromChildKey",
        "promotedToChildKey"
    )

    val ALLOWED_ATTENDANCE_KEYS: Set<String> = setOf("monthIso", "present", "absent", "leave", "recentDays")
    val ALLOWED_ATTENDANCE_DAY_KEYS: Set<String> = setOf("date", "status")
    val ALLOWED_FEES_KEYS: Set<String> = setOf(
        "totalDue",
        "nextDueDate",
        "lastReceipts",
        "pendingMonths",
        "lateFinePaise",
        "nextInstallmentDueDate",
        "nextInstallmentAmountPaise",
        "installments",
        "policyNote"
    )
    val ALLOWED_RECEIPT_KEYS: Set<String> = setOf("receiptNo", "date", "amount", "mode")
    val ALLOWED_INSTALLMENT_KEYS: Set<String> = setOf("dueDate", "amountPaise", "paid")
    val ALLOWED_RESULT_KEYS: Set<String> = setOf("examName", "date", "totalObtained", "totalMax", "percent", "grade", "subjects")
    val ALLOWED_RESULT_SUBJECT_KEYS: Set<String> = setOf("name", "obtained", "max")
    val ALLOWED_NOTICE_KEYS: Set<String> = setOf("id", "title", "shortBody", "date", "pinned")
    val ALLOWED_DIARY_KEYS: Set<String> = setOf("id", "date", "subject", "shortText", "kind", "dueDate")
    val ALLOWED_NEXT_EVENT_KEYS: Set<String> = setOf("title", "date", "kind")
    val ALLOWED_TRANSPORT_KEYS: Set<String> = setOf(
        "busName",
        "busNumber",
        "stopName",
        "busKey",
        "stopId",
        "pickupOrder",
        "dropOrder",
        "shift",
        "pickupTime",
        "dropTime"
    )
    val ALLOWED_CURRICULUM_ITEM_KEYS: Set<String> = setOf(
        "subject",
        "completedChapters",
        "totalChapters",
        "percentDone",
        "nextChapterTitle",
        "nextPlannedEnd"
    )
    val ALLOWED_LIBRARY_KEYS: Set<String> = setOf(
        "openLoans",
        "openCount",
        "overdueCount",
        "pendingFinePaise"
    )
    val ALLOWED_LIBRARY_LOAN_KEYS: Set<String> = setOf("title", "dueDate", "overdue")
}

// =============================================================================
// TYPED COMPACT BLOCK MODELS (CONTRACT v1)
// =============================================================================

data class ChildSummaryAttendanceDay(
    val date: String,
    val status: String
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "date" to date.take(16),
        "status" to status.take(8)
    )
}

data class ChildSummaryAttendanceBlock(
    val monthIso: String = "",
    val present: Int = 0,
    val absent: Int = 0,
    val leave: Int = 0,
    val recentDays: List<ChildSummaryAttendanceDay> = emptyList()
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "monthIso" to monthIso.take(10),
        "present" to present.coerceAtLeast(0),
        "absent" to absent.coerceAtLeast(0),
        "leave" to leave.coerceAtLeast(0),
        "recentDays" to recentDays.take(ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS).map { it.toMap() }
    )
}

data class ChildSummaryReceiptItem(
    val receiptNo: String,
    val date: String,
    val amount: Int,
    val mode: String
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "receiptNo" to receiptNo.take(40),
        "date" to date.take(16),
        "amount" to amount.coerceAtLeast(0),
        "mode" to mode.take(20)
    )
}

data class ChildSummaryInstallmentItem(
    val dueDate: String,
    val amountPaise: Long,
    val paid: Boolean
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "dueDate" to dueDate.trim().take(20),
        "amountPaise" to amountPaise.coerceIn(0L, 1_000_000_000L),
        "paid" to paid
    )
}

data class ChildSummaryFeesBlock(
    val totalDue: Int = 0,
    val nextDueDate: String = "",
    val lastReceipts: List<ChildSummaryReceiptItem> = emptyList(),
    val pendingMonths: List<String> = emptyList(),
    val lateFinePaise: Long = 0L,
    val nextInstallmentDueDate: String = "",
    val nextInstallmentAmountPaise: Long = 0L,
    val installments: List<ChildSummaryInstallmentItem> = emptyList(),
    val policyNote: String = ""
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "totalDue" to totalDue.coerceAtLeast(0),
        "nextDueDate" to nextDueDate.take(16),
        "lastReceipts" to lastReceipts.take(ChildSummaryContract.MAX_RECENT_RECEIPTS).map { it.toMap() },
        "pendingMonths" to pendingMonths.take(ChildSummaryContract.MAX_PENDING_MONTHS).map { it.take(24) }
    ).apply {
        if (lateFinePaise > 0L) {
            put("lateFinePaise", lateFinePaise.coerceIn(0L, 1_000_000_000L))
        }
        val cleanInstDate = nextInstallmentDueDate.trim().take(20)
        if (cleanInstDate.isNotEmpty()) {
            put("nextInstallmentDueDate", cleanInstDate)
        }
        if (nextInstallmentAmountPaise > 0L) {
            put("nextInstallmentAmountPaise", nextInstallmentAmountPaise.coerceIn(0L, 1_000_000_000L))
        }
        if (installments.isNotEmpty()) {
            put("installments", installments.take(ChildSummaryContract.MAX_INSTALLMENTS).map { it.toMap() })
        }
        val cleanPolicyNote = policyNote.trim().take(ChildSummaryContract.MAX_POLICY_NOTE_CHARS)
        if (cleanPolicyNote.isNotEmpty()) {
            put("policyNote", cleanPolicyNote)
        }
    }
}

data class ChildSummaryResultSubject(
    val name: String,
    val obtained: Double,
    val max: Int
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "name" to name.take(48),
        "obtained" to obtained.coerceAtLeast(0.0),
        "max" to max.coerceAtLeast(0)
    )
}

data class ChildSummaryResultItem(
    val examName: String,
    val date: String,
    val totalObtained: Double,
    val totalMax: Int,
    val percent: Double,
    val grade: String,
    val subjects: List<ChildSummaryResultSubject> = emptyList()
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "examName" to examName.take(60),
        "date" to date.take(16),
        "totalObtained" to totalObtained.coerceAtLeast(0.0),
        "totalMax" to totalMax.coerceAtLeast(0),
        "percent" to percent.coerceIn(0.0, 100.0),
        "grade" to grade.take(12)
    ).apply {
        if (subjects.isNotEmpty()) {
            put("subjects", subjects.take(ChildSummaryContract.MAX_RESULT_SUBJECTS).map { it.toMap() })
        }
    }
}

data class ChildSummaryNoticeItem(
    val id: String,
    val title: String,
    val shortBody: String,
    val date: String,
    val pinned: Boolean? = null
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "id" to id.take(80),
        "title" to ChildSummarySanitizer.safeTruncate(title, ChildSummaryContract.MAX_NOTICE_TITLE_CHARS),
        "shortBody" to ChildSummarySanitizer.safeTruncate(shortBody, ChildSummaryContract.MAX_NOTICE_BODY_CHARS),
        "date" to date.take(16)
    ).apply {
        if (pinned != null) {
            put("pinned", pinned)
        }
    }
}

data class ChildSummaryDiaryItem(
    val id: String,
    val date: String,
    val subject: String,
    val shortText: String,
    val kind: String? = null,
    val dueDate: String? = null
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "id" to id.take(80),
        "date" to date.take(16),
        "subject" to ChildSummarySanitizer.safeTruncate(subject, ChildSummaryContract.MAX_DIARY_SUBJECT_CHARS, addEllipsis = false),
        "shortText" to ChildSummarySanitizer.safeTruncate(shortText, ChildSummaryContract.MAX_DIARY_TEXT_CHARS)
    ).apply {
        val cleanKind = kind?.trim()?.uppercase(Locale.US)
        if (cleanKind == ChildSummaryContract.DIARY_KIND_HOMEWORK || cleanKind == ChildSummaryContract.DIARY_KIND_NOTE) {
            put("kind", cleanKind)
        }
        val cleanDue = dueDate?.trim()?.take(16)
        if (!cleanDue.isNullOrEmpty()) {
            put("dueDate", cleanDue)
        }
    }
}

data class ChildSummaryNextEvent(
    val title: String,
    val date: String,
    val kind: String
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "title" to ChildSummarySanitizer.safeTruncate(title, 100),
        "date" to date.take(16),
        "kind" to kind.take(24)
    )
}

data class ChildSummaryTransportBlock(
    val busName: String,
    val busNumber: String,
    val stopName: String,
    val busKey: String = "",
    val stopId: String? = null,
    val pickupOrder: Int? = null,
    val dropOrder: Int? = null,
    val shift: String? = null,
    val pickupTime: String? = null,
    val dropTime: String? = null
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "busName" to ChildSummarySanitizer.safeTruncate(busName, 80, addEllipsis = false),
        "busNumber" to busNumber.take(32),
        "stopName" to ChildSummarySanitizer.safeTruncate(stopName, 80, addEllipsis = false)
    ).apply {
        val cleanBusKey = busKey.trim().take(64)
        if (cleanBusKey.isNotEmpty()) {
            put("busKey", cleanBusKey)
        }
        val cleanStopId = stopId?.trim()?.take(64).orEmpty()
        if (cleanStopId.isNotEmpty()) {
            put("stopId", cleanStopId)
        }
        if (pickupOrder != null && pickupOrder in 0..99) {
            put("pickupOrder", pickupOrder)
        }
        if (dropOrder != null && dropOrder in 0..99) {
            put("dropOrder", dropOrder)
        }
        val cleanShift = shift?.trim()?.uppercase(Locale.US)
        if (cleanShift != null && cleanShift in ChildSummaryM17Contract.VALID_TRANSPORT_SHIFTS) {
            put("shift", cleanShift)
        }
        val cleanPickupTime = pickupTime?.trim()?.take(5)
        if (!cleanPickupTime.isNullOrEmpty() && ChildSummaryM17Contract.TIME_HHMM_REGEX.matches(cleanPickupTime)) {
            put("pickupTime", cleanPickupTime)
        }
        val cleanDropTime = dropTime?.trim()?.take(5)
        if (!cleanDropTime.isNullOrEmpty() && ChildSummaryM17Contract.TIME_HHMM_REGEX.matches(cleanDropTime)) {
            put("dropTime", cleanDropTime)
        }
    }
}

data class ChildSummaryCurriculumItem(
    val subject: String,
    val completedChapters: Int,
    val totalChapters: Int,
    val percentDone: Int,
    val nextChapterTitle: String? = null,
    val nextPlannedEnd: String? = null
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "subject" to ChildSummarySanitizer.safeTruncate(
            subject.trim(),
            ChildSummaryContract.MAX_CURRICULUM_SUBJECT_CHARS,
            addEllipsis = false
        ),
        "completedChapters" to completedChapters.coerceAtLeast(0),
        "totalChapters" to totalChapters.coerceAtLeast(0),
        "percentDone" to percentDone.coerceIn(0, 100)
    ).apply {
        val cleanNextTitle = nextChapterTitle?.trim()?.takeIf { it.isNotEmpty() }?.let {
            ChildSummarySanitizer.safeTruncate(it, ChildSummaryContract.MAX_CURRICULUM_CHAPTER_TITLE_CHARS)
        }
        if (!cleanNextTitle.isNullOrEmpty()) {
            put("nextChapterTitle", cleanNextTitle)
        }
        val cleanNextEnd = nextPlannedEnd?.trim()?.take(10)?.takeIf { CurriculumDateMath.isValidIsoDate(it) }
        if (!cleanNextEnd.isNullOrEmpty()) {
            put("nextPlannedEnd", cleanNextEnd)
        }
    }
}

data class ChildSummaryLibraryLoanItem(
    val title: String,
    val dueDate: String,
    val overdue: Boolean
) {
    fun toMap(): Map<String, Any> = linkedMapOf(
        "title" to ChildSummarySanitizer.safeTruncate(
            title.trim(),
            ChildSummaryContract.MAX_LIBRARY_BOOK_TITLE_CHARS
        ).ifBlank { "Book" },
        "dueDate" to dueDate.trim().take(10),
        "overdue" to overdue
    )
}

data class ChildSummaryLibraryBlock(
    val openLoans: List<ChildSummaryLibraryLoanItem> = emptyList(),
    val openCount: Int = 0,
    val overdueCount: Int = 0,
    val pendingFinePaise: Long = 0L
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "openLoans" to openLoans.take(ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS).map { it.toMap() },
        "openCount" to openCount.coerceAtLeast(0),
        "overdueCount" to overdueCount.coerceAtLeast(0)
    ).apply {
        if (pendingFinePaise > 0L) {
            put("pendingFinePaise", pendingFinePaise.coerceIn(0L, 1_000_000_000L))
        }
    }
}

data class ChildSummaryBuildInput(
    val orgId: String,
    val schoolDocId: String,
    val school: SchoolEntity?,
    val studentDocId: String,
    val student: StudentEntity,
    val session: String,
    val todayIso: String,
    val nowMs: Long,
    val existingGuardianUids: List<String> = emptyList(),
    val existingPhotoUrl: String? = null,
    val attendanceSheets: List<StudentAttendanceSheet> = emptyList(),
    val feeAccountSummary: StudentFeeAccountSummary? = null,
    val feeStructure: FeeStructureConfig? = null,
    val studentMarks: List<MarkEntity> = emptyList(),
    val subjectNames: List<String> = emptyList(),
    val passPercent: Int = 33,
    val schoolNotices: List<SchoolNoticeRecord> = emptyList(),
    val classDiaryEntries: List<ClassDiaryEntry> = emptyList(),
    val schoolCalendar: SchoolCalendarConfig? = null,
    val examSchedules: List<ExamScheduleRecord> = emptyList(),
    val transportRoutes: List<TransportRouteRecord> = emptyList(),
    val certificates: List<SchoolCertificateRecord> = emptyList(),
    val maxDocumentBytes: Int = ChildSummaryContract.MAX_DOCUMENT_BYTES,
    val feePolicy: FeePolicyConfig? = null,
    val feeOverride: StudentFeeOverride? = null,
    val suppressPhoto: Boolean = false,
    val feePolicyNote: String = "",
    val curriculumPlans: List<CurriculumPlanRecord> = emptyList(),
    val libraryBooks: List<LibraryBookRecord> = emptyList(),
    val libraryLoans: List<LibraryLoanRecord> = emptyList(),
    val aliasSet: NameAliasSet = NameAliasSet.EMPTY,
    val timetableCells: List<TimetableCell> = emptyList(),
    val periodStructure: SchoolPeriodStructure? = null,
    val parentMeetings: List<ParentMeetingRecord> = emptyList(),
    val lineageStudentDocIds: Set<String> = emptySet()
)

data class BuiltChildSummary(
    val childKey: String,
    val orgId: String,
    val schoolId: String,
    val status: String,
    val readOnlyUntilMs: Long,
    val summaryHash: String,
    val truncated: Boolean,
    val estimatedBytes: Int,
    val payload: Map<String, Any>
)

// =============================================================================
// PRIVACY SANITIZER & STRICT ALLOW-LIST FILTER
// =============================================================================

object ChildSummarySanitizer {
    private val AADHAAR_REGEX = Regex("""(?<!\d)\d{4}[\s\-]?\d{4}[\s\-]?\d{4}(?!\d)""")
    private val PAN_REGEX = Regex("""(?i)\b[A-Z]{5}\d{4}[A-Z]\b""")
    private val LABELED_ID_REGEX = Regex(
        """(?i)\b(?:aadhaar|aadhar|uidai|pan\s*(?:no|number)?|passport|voter\s*id|driving\s*licen[cs]e|bank\s*a/?c|account\s*no|ifsc|आधार|पैन)\b\s*[:#\-]?\s*[A-Z0-9\-\s]{3,24}"""
    )
    private val PHONE_REGEX = Regex("""(?<!\d)(?:\+?91[\s\-]?|0)?[6-9]\d{4}[\s\-]?\d{5}(?!\d)""")
    private val GENERIC_LONG_DIGITS_REGEX = Regex("""(?<!\d)\d{10,16}(?!\d)""")
    private val SENSITIVE_INTERNAL_LINE_REGEX = Regex(
        """(?i)\b(?:staff\s*salary|basic\s*salary|net\s*salary|concession\s*reason|internal\s*remark|medical\s*note|blood\s*group|diagnosis|allergy|prescription|वेतन|सैलरी)\b[^\n;]*"""
    )

    /**
     * Scrubs Aadhaar, PAN, labelled identity/bank numbers, phone numbers, and
     * internal salary/concession/medical phrases from free text destined for `childSummaries`.
     */
    fun sanitizeFreeText(raw: String?, maxChars: Int): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || maxChars <= 0) return ""
        val cleaned = text
            .replace(SENSITIVE_INTERNAL_LINE_REGEX, "")
            .replace(LABELED_ID_REGEX, "")
            .replace(AADHAAR_REGEX, "")
            .replace(PAN_REGEX, "")
            .replace(PHONE_REGEX, "")
            .replace(GENERIC_LONG_DIGITS_REGEX, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return safeTruncate(cleaned, maxChars, addEllipsis = true)
    }

    /**
     * Grapheme/akshara-safe truncation bounded to [maxChars] UTF-16 code units.
     * Never splits:
     * - UTF-16 surrogate pairs (emojis / supplementary Unicode code points)
     * - Emoji ZWJ sequences (`\u200D`), variation selectors (`\uFE0E`/`\uFE0F`), skin-tone modifiers
     * - Unicode combining marks (`Mn`/`Mc`/`Me`, including Devanagari matras/nukta/anusvara)
     * - Devanagari halant/virama (`\u094D`) conjunct chains (e.g. `क्ष`, `त्र`, `ज्ञ`, `प्र`, `स्कू`)
     */
    fun safeTruncate(text: String, maxChars: Int, addEllipsis: Boolean = true): String {
        if (maxChars <= 0 || text.isEmpty()) return ""
        if (text.length <= maxChars) return text
        val budget = if (addEllipsis && maxChars > 1) maxChars - 1 else maxChars
        var i = 0
        var lastSafeEnd = 0
        val len = text.length
        while (i < len) {
            val clusterEnd = nextGraphemeClusterEnd(text, i)
            if (clusterEnd > budget) break
            lastSafeEnd = clusterEnd
            i = clusterEnd
        }
        val prefix = text.substring(0, lastSafeEnd).trimEnd()
        return if (addEllipsis && maxChars > 1) {
            if (prefix.isEmpty()) "…" else "$prefix…"
        } else {
            prefix
        }
    }

    private fun nextGraphemeClusterEnd(s: String, start: Int): Int {
        val len = s.length
        if (start >= len) return len
        var i = start + Character.charCount(s.codePointAt(start))
        while (i < len) {
            val cp = s.codePointAt(i)
            val charCount = Character.charCount(cp)
            val prevCp = s.codePointBefore(i)
            val type = Character.getType(cp)
            val isCombining = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            val isVariationOrJoiner = cp == 0x200D || cp == 0x200C || cp == 0xFE0E || cp == 0xFE0F
            val isEmojiSkinTone = cp in 0x1F3FB..0x1F3FF
            val followsDevanagariHalant = prevCp == 0x094D && cp in 0x0915..0x0939
            val followsZwj = prevCp == 0x200D
            if (isCombining || isVariationOrJoiner || isEmojiSkinTone || followsDevanagariHalant || followsZwj) {
                i += charCount
            } else {
                break
            }
        }
        return i
    }

    /** Only accepts clean `https://` photo URLs; drops `data:` / base64 / local paths. */
    fun sanitizePhotoUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > 512) return null
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        if (trimmed.contains(" ") || trimmed.contains("\n") || trimmed.contains("\r")) return null
        return trimmed
    }

    /**
     * Drops any key outside [ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS] and recursively
     * strips unknown keys from nested blocks so forbidden fields can NEVER leak out.
     */
    fun enforceAllowList(raw: Map<String, Any>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            if (k !in ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS) continue
            when (k) {
                "attendance" -> {
                    val m = v as? Map<*, *> ?: continue
                    out[k] = filterAttendanceMap(m)
                }
                "fees" -> {
                    val m = v as? Map<*, *> ?: continue
                    out[k] = filterFeesMap(m)
                }
                "results" -> {
                    val list = v as? List<*> ?: continue
                    out[k] = list.mapNotNull { item ->
                        (item as? Map<*, *>)?.let { filterResultMap(it) }
                    }
                }
                "notices" -> {
                    val list = v as? List<*> ?: continue
                    out[k] = list.mapNotNull { item ->
                        (item as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_NOTICE_KEYS) }
                    }
                }
                "diary" -> {
                    val list = v as? List<*> ?: continue
                    out[k] = list.mapNotNull { item ->
                        (item as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_DIARY_KEYS) }
                    }
                }
                "nextEvent" -> {
                    val m = v as? Map<*, *> ?: continue
                    val filtered = filterFlatMap(m, ChildSummaryContract.ALLOWED_NEXT_EVENT_KEYS)
                    if (filtered.isNotEmpty()) out[k] = filtered
                }
                "transport" -> {
                    val m = v as? Map<*, *> ?: continue
                    val filtered = filterFlatMap(m, ChildSummaryContract.ALLOWED_TRANSPORT_KEYS)
                    if (filtered.isNotEmpty()) out[k] = filtered
                }
                "curriculum" -> {
                    val list = v as? List<*> ?: continue
                    val filtered = list.mapNotNull { item ->
                        (item as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_CURRICULUM_ITEM_KEYS) }
                    }.take(ChildSummaryContract.MAX_CURRICULUM_SUBJECTS)
                    if (filtered.isNotEmpty()) out[k] = filtered
                }
                "library" -> {
                    val m = v as? Map<*, *> ?: continue
                    val filtered = filterLibraryMap(m)
                    if (filtered.isNotEmpty()) out[k] = filtered
                }
                "timetable" -> {
                    val m = v as? Map<*, *> ?: continue
                    val filtered = ChildSummaryM17Builder.filterTimetableMap(m)
                    if (filtered.isNotEmpty()) out[k] = filtered
                }
                "calendar" -> {
                    val list = v as? List<*> ?: continue
                    val filtered = ChildSummaryM17Builder.filterCalendarList(list)
                    if (filtered.isNotEmpty()) out[k] = filtered
                }
                else -> out[k] = v
            }
        }
        return out
    }

    private fun filterLibraryMap(raw: Map<*, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key !in ChildSummaryContract.ALLOWED_LIBRARY_KEYS || v == null) continue
            if (key == "openLoans") {
                val loans = (v as? List<*>).orEmpty().mapNotNull { item ->
                    (item as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_LIBRARY_LOAN_KEYS) }
                }.take(ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS)
                out[key] = loans
            } else {
                out[key] = v
            }
        }
        return out
    }

    private fun filterAttendanceMap(raw: Map<*, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key !in ChildSummaryContract.ALLOWED_ATTENDANCE_KEYS || v == null) continue
            if (key == "recentDays") {
                val days = (v as? List<*>).orEmpty().mapNotNull { d ->
                    (d as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_ATTENDANCE_DAY_KEYS) }
                }
                out[key] = days
            } else {
                out[key] = v
            }
        }
        return out
    }

    private fun filterFeesMap(raw: Map<*, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key !in ChildSummaryContract.ALLOWED_FEES_KEYS || v == null) continue
            when (key) {
                "lastReceipts" -> {
                    val receipts = (v as? List<*>).orEmpty().mapNotNull { r ->
                        (r as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_RECEIPT_KEYS) }
                    }
                    out[key] = receipts
                }
                "installments" -> {
                    val items = (v as? List<*>).orEmpty().mapNotNull { inst ->
                        (inst as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_INSTALLMENT_KEYS) }
                    }.take(ChildSummaryContract.MAX_INSTALLMENTS)
                    out[key] = items
                }
                "pendingMonths" -> {
                    out[key] = (v as? List<*>).orEmpty().mapNotNull { it as? String }
                }
                else -> out[key] = v
            }
        }
        return out
    }

    private fun filterResultMap(raw: Map<*, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key !in ChildSummaryContract.ALLOWED_RESULT_KEYS || v == null) continue
            if (key == "subjects") {
                val subs = (v as? List<*>).orEmpty().mapNotNull { sub ->
                    (sub as? Map<*, *>)?.let { filterFlatMap(it, ChildSummaryContract.ALLOWED_RESULT_SUBJECT_KEYS) }
                }.take(ChildSummaryContract.MAX_RESULT_SUBJECTS)
                if (subs.isNotEmpty()) out[key] = subs
            } else {
                out[key] = v
            }
        }
        return out
    }

    private fun filterFlatMap(raw: Map<*, *>, allowed: Set<String>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key in allowed && v != null) {
                out[key] = v
            }
        }
        return out
    }
}

// =============================================================================
// CHILD SUMMARY ENGINE (PURE KOTLIN)
// =============================================================================

object ChildSummaryEngine {

    /**
     * Computes `readOnlyUntilMs` = leaving date (end of day UTC) + [ChildSummaryContract.LEFT_READ_ONLY_WINDOW_DAYS] days.
     * Falls back to `fallbackNowMs + 30 days` if `leftDateIso` is blank or malformed.
     */
    fun computeReadOnlyUntilMs(leftDateIso: String?, fallbackNowMs: Long): Long {
        val baseMs = parseIsoDateEndOfDayUtcMs(leftDateIso) ?: fallbackNowMs.coerceAtLeast(0L)
        return baseMs + ChildSummaryContract.LEFT_READ_ONLY_WINDOW_DAYS.toLong() * ChildSummaryContract.MILLIS_PER_DAY
    }

    /**
     * Returns true if a student should currently have a summary published:
     * - Archived students: NEVER published.
     * - Active students: ALWAYS eligible.
     * - Left students: eligible ONLY while `nowMs <= readOnlyUntilMs` (and callers publish the LEFT
     *   transition snapshot once, then stop publishing heavy blocks).
     */
    fun shouldPublishSummary(
        student: StudentEntity,
        studentDocId: String,
        schoolDocId: String,
        certificates: List<SchoolCertificateRecord>,
        nowMs: Long
    ): Boolean {
        if (StudentLifecycle.isArchived(student)) return false
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(certificates)
        val isActive = StudentLifecycle.isActive(
            student = student,
            studentDocId = studentDocId,
            tcIndex = tcIndex,
            schoolDocId = schoolDocId
        )
        if (isActive) return true
        val effectiveLeftDate = student.leftDate.ifBlank {
            certificates.firstOrNull {
                !it.isCancelled &&
                    it.certificateType == CertificateType.TC &&
                    (it.studentId == studentDocId || it.studentAdmNo.equals(student.admNo, ignoreCase = true))
            }?.issueDateIso.orEmpty()
        }
        val untilMs = computeReadOnlyUntilMs(effectiveLeftDate, fallbackNowMs = nowMs)
        return nowMs <= untilMs
    }

    fun isWithinLeftReadOnlyWindow(readOnlyUntilMs: Long, nowMs: Long): Boolean =
        readOnlyUntilMs > 0L && nowMs <= readOnlyUntilMs

    /**
     * Builds a sanitized, allow-list-filtered, size-capped Parent Data Contract v1 summary document.
     */
    fun buildSummary(input: ChildSummaryBuildInput): BuiltChildSummary {
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(input.certificates)
        val isActive = StudentLifecycle.isActive(
            student = input.student,
            studentDocId = input.studentDocId,
            tcIndex = tcIndex,
            schoolDocId = input.schoolDocId
        )
        val status = if (isActive) ChildSummaryContract.STATUS_ACTIVE else ChildSummaryContract.STATUS_LEFT
        val effectiveLeftDate = if (isActive) "" else input.student.leftDate.ifBlank {
            input.certificates.firstOrNull {
                !it.isCancelled &&
                    it.certificateType == CertificateType.TC &&
                    (it.studentId == input.studentDocId || it.studentAdmNo.equals(input.student.admNo, ignoreCase = true))
            }?.issueDateIso.orEmpty()
        }
        val readOnlyUntilMs = if (isActive) {
            0L
        } else {
            computeReadOnlyUntilMs(effectiveLeftDate, fallbackNowMs = input.nowMs)
        }

        val schoolFullName = ChildSummarySanitizer.sanitizeFreeText(
            input.school?.name?.trim()?.takeIf { it.isNotEmpty() } ?: "School",
            maxChars = 120
        ).ifBlank { "School" }
        val childName = ChildSummarySanitizer.sanitizeFreeText(input.student.name, maxChars = 100)
            .ifBlank { input.student.admNo.ifBlank { "Student" } }
        val className = ChildSummarySanitizer.sanitizeFreeText(input.student.className, maxChars = 40)
        val section = ChildSummarySanitizer.sanitizeFreeText(
            input.student.section.trim().uppercase(Locale.US).ifBlank { "A" },
            maxChars = 12
        )
        val cleanGuardians = input.existingGuardianUids
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= 128 }
            .distinct()
            .take(ChildSummaryContract.MAX_GUARDIANS_PER_CHILD)

        // Fees block is kept for BOTH ACTIVE and LEFT (during 30-day window) so parents can still view dues/receipts.
        val feesBlock = buildFeesBlock(
            feeAccount = input.feeAccountSummary,
            feeStructure = input.feeStructure,
            todayIso = input.todayIso,
            student = input.student,
            studentDocId = input.studentDocId,
            session = input.session,
            feePolicy = input.feePolicy,
            feeOverride = input.feeOverride,
            schoolCalendar = input.schoolCalendar,
            feePolicyNote = input.feePolicyNote
        )

        // For LEFT children, stop updating heavy blocks (attendance, results, notices, diary, nextEvent, transport).
        var attendanceBlock = if (isActive) {
            buildAttendanceBlock(
                studentDocId = input.studentDocId,
                schoolDocId = input.schoolDocId,
                session = input.session,
                student = input.student,
                todayIso = input.todayIso,
                sheets = input.attendanceSheets,
                schoolCalendar = input.schoolCalendar
            )
        } else {
            ChildSummaryAttendanceBlock()
        }

        var resultsList = if (isActive) {
            buildResultsBlock(
                studentId = input.student.id,
                marks = input.studentMarks,
                subjectNames = input.subjectNames,
                passPercent = input.passPercent,
                examSchedules = input.examSchedules,
                schoolDocId = input.schoolDocId,
                session = input.session
            )
        } else {
            emptyList()
        }

        var noticesList = if (isActive) {
            buildNoticesBlock(
                schoolDocId = input.schoolDocId,
                notices = input.schoolNotices
            )
        } else {
            emptyList()
        }

        var diaryList = if (isActive) {
            buildDiaryBlock(
                schoolDocId = input.schoolDocId,
                session = input.session,
                className = input.student.className,
                section = input.student.section,
                entries = input.classDiaryEntries
            )
        } else {
            emptyList()
        }

        val nextEvent = if (isActive) {
            buildNextEvent(
                schoolCalendar = input.schoolCalendar,
                examSchedules = input.examSchedules,
                schoolDocId = input.schoolDocId,
                session = input.session,
                className = input.student.className,
                todayIso = input.todayIso
            )
        } else {
            null
        }

        val transportBlock = if (isActive) {
            ChildSummaryM17Builder.buildTransportBlock(
                student = input.student,
                schoolDocId = input.schoolDocId,
                routes = input.transportRoutes
            )
        } else {
            null
        }

        val (curriculumList, curriculumTruncated) = if (isActive) {
            buildCurriculumBlock(
                schoolDocId = input.schoolDocId,
                session = input.session,
                className = input.student.className,
                subjectNames = input.subjectNames,
                plans = input.curriculumPlans,
                todayIso = input.todayIso,
                aliasSet = input.aliasSet
            )
        } else {
            null to false
        }

        val (libraryBlock, libraryTruncated) = if (isActive) {
            buildLibraryBlock(
                schoolDocId = input.schoolDocId,
                studentDocId = input.studentDocId,
                books = input.libraryBooks,
                loans = input.libraryLoans,
                todayIso = input.todayIso,
                lineageStudentDocIds = input.lineageStudentDocIds
            )
        } else {
            null to false
        }

        val timetableBlock = if (isActive) {
            ChildSummaryM17Builder.buildTimetableBlock(
                schoolDocId = input.schoolDocId,
                session = input.session,
                className = input.student.className,
                section = input.student.section,
                timetableCells = input.timetableCells,
                periodStructure = input.periodStructure,
                nowMs = input.nowMs,
                aliasSet = input.aliasSet
            )
        } else {
            null
        }

        val (calendarList, calendarTruncated) = if (isActive) {
            ChildSummaryM17Builder.buildCalendarBlock(
                schoolDocId = input.schoolDocId,
                session = input.session,
                className = input.student.className,
                section = input.student.section,
                schoolCalendar = input.schoolCalendar,
                examSchedules = input.examSchedules,
                parentMeetings = input.parentMeetings,
                todayIso = input.todayIso,
                aliasSet = input.aliasSet
            )
        } else {
            null to false
        }

        val cleanPhotoUrl = if (input.suppressPhoto) {
            null
        } else {
            ChildSummarySanitizer.sanitizePhotoUrl(input.existingPhotoUrl)
        }

        var truncated = curriculumTruncated || libraryTruncated || calendarTruncated
        var workingFees = feesBlock
        var workingNextEvent = nextEvent
        var workingTransport = transportBlock
        var workingCurriculum = curriculumList
        var workingLibrary = libraryBlock
        var workingTimetable = timetableBlock
        var workingCalendar = calendarList

        fun assemble(isTruncated: Boolean, hashValue: String): Map<String, Any> {
            val raw = LinkedHashMap<String, Any>()
            raw["schemaVersion"] = ChildSummaryContract.SCHEMA_VERSION
            raw["orgId"] = input.orgId.trim()
            raw["schoolId"] = input.schoolDocId.trim()
            raw["schoolDisplayName"] = schoolFullName
            raw["childKey"] = input.studentDocId.trim()
            raw["childName"] = childName
            raw["className"] = className
            raw["section"] = section
            raw["rollNo"] = input.student.rollNo.coerceAtLeast(0)
            if (cleanPhotoUrl != null) {
                raw["photoUrl"] = cleanPhotoUrl
            }
            raw["status"] = status
            raw["readOnlyUntilMs"] = readOnlyUntilMs
            raw["guardianUids"] = cleanGuardians
            raw["updatedAtMs"] = input.nowMs.coerceAtLeast(0L)
            raw["publishedAtMs"] = input.nowMs.coerceAtLeast(0L)
            raw["summaryHash"] = hashValue
            raw["truncated"] = isTruncated
            raw["attendance"] = attendanceBlock.toMap()
            raw["fees"] = workingFees.toMap()
            raw["results"] = resultsList.map { it.toMap() }
            raw["notices"] = noticesList.map { it.toMap() }
            raw["diary"] = diaryList.map { it.toMap() }
            workingNextEvent?.let { ev ->
                raw["nextEvent"] = ev.toMap()
            }
            workingTransport?.let { tr ->
                raw["transport"] = tr.toMap()
            }
            workingCurriculum?.takeIf { it.isNotEmpty() }?.let { curr ->
                raw["curriculum"] = curr.map { it.toMap() }
            }
            workingLibrary?.let { lib ->
                raw["library"] = lib.toMap()
            }
            workingTimetable?.let { tt ->
                raw["timetable"] = tt.toMap()
            }
            workingCalendar?.takeIf { it.isNotEmpty() }?.let { cal ->
                raw["calendar"] = cal.map { it.toMap() }
            }
            return ChildSummarySanitizer.enforceAllowList(raw)
        }

        // Enforce hard byte cap (M17 trimming order: oldest diary > 20 -> calendar > 10 -> timetable kept -> notices/diary/attendance/results -> curriculum/library -> emergency floor)
        val cap = input.maxDocumentBytes.coerceAtLeast(1_024)
        var candidate = assemble(isTruncated = truncated, hashValue = "0".repeat(64))
        var estimatedBytes = estimateUtf8DocumentBytes(candidate)

        if (estimatedBytes > cap) {
            truncated = true
            // Step 0a: Drop oldest diary entries beyond 20 first (diary is sorted newest-first)
            while (estimatedBytes > cap && diaryList.size > ChildSummaryM17Contract.DIARY_TRIM_STEP1_LIMIT) {
                diaryList = diaryList.dropLast(1)
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            // Step 0b: Trim calendar from 20 down to 10 farthest items (keep timetable intact)
            while (estimatedBytes > cap && (workingCalendar?.size ?: 0) > ChildSummaryM17Contract.MIN_CALENDAR_ITEMS_ON_TRIM) {
                workingCalendar = workingCalendar?.dropLast(1)
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            // Step 1: Drop oldest diary & notice items (lists are sorted newest-first)
            while (estimatedBytes > cap && (diaryList.size > 2 || noticesList.size > 2)) {
                if (diaryList.size > 2) diaryList = diaryList.dropLast(1)
                if (noticesList.size > 2) noticesList = noticesList.dropLast(1)
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            // Step 2: Drop oldest attendance days & oldest receipts & oldest result subject breakdowns
            while (estimatedBytes > cap && attendanceBlock.recentDays.size > 14) {
                attendanceBlock = attendanceBlock.copy(recentDays = attendanceBlock.recentDays.dropLast(1))
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            while (estimatedBytes > cap && workingFees.lastReceipts.size > 5) {
                workingFees = workingFees.copy(lastReceipts = workingFees.lastReceipts.dropLast(1))
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            if (estimatedBytes > cap && resultsList.any { it.subjects.isNotEmpty() }) {
                resultsList = resultsList.map { it.copy(subjects = emptyList()) }
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            // Step 3: Trim remaining notices & diary to compact single entries (grapheme-safe)
            if (estimatedBytes > cap && (noticesList.isNotEmpty() || diaryList.isNotEmpty())) {
                noticesList = noticesList.take(1).map {
                    it.copy(shortBody = ChildSummarySanitizer.safeTruncate(it.shortBody, 60))
                }
                diaryList = diaryList.take(1).map {
                    it.copy(shortText = ChildSummarySanitizer.safeTruncate(it.shortText, 60))
                }
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            // Step 4: Drop remaining notices/diary, trim recentDays -> 7, receipts -> 2, results -> 1, compact curriculum/library (timetable still kept)
            if (estimatedBytes > cap) {
                noticesList = emptyList()
                diaryList = emptyList()
                attendanceBlock = attendanceBlock.copy(recentDays = attendanceBlock.recentDays.take(7))
                workingFees = workingFees.copy(
                    lastReceipts = workingFees.lastReceipts.take(2),
                    installments = workingFees.installments.take(3),
                    policyNote = ""
                )
                resultsList = resultsList.take(1)
                workingNextEvent = null
                workingCurriculum = workingCurriculum?.take(6)?.map {
                    it.copy(nextChapterTitle = null, nextPlannedEnd = null)
                }
                workingLibrary = workingLibrary?.let { lib ->
                    lib.copy(openLoans = lib.openLoans.take(3))
                }
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
            // Step 5: Emergency floor so document always fits safely under cap
            if (estimatedBytes > cap) {
                attendanceBlock = attendanceBlock.copy(recentDays = emptyList())
                workingFees = workingFees.copy(
                    lastReceipts = emptyList(),
                    installments = emptyList(),
                    pendingMonths = workingFees.pendingMonths.take(3)
                )
                resultsList = emptyList()
                workingTransport = null
                workingCurriculum = null
                workingCalendar = null
                workingTimetable = null
                workingLibrary = workingLibrary?.let { lib ->
                    if (lib.openCount == 0 && lib.pendingFinePaise <= 0L) null
                    else lib.copy(openLoans = emptyList())
                }
                candidate = assemble(isTruncated = true, hashValue = "0".repeat(64))
                estimatedBytes = estimateUtf8DocumentBytes(candidate)
            }
        }

        val stableHash = computeStableContentHash(candidate)
        val finalPayload = assemble(isTruncated = truncated, hashValue = stableHash)
        val finalBytes = estimateUtf8DocumentBytes(finalPayload)

        return BuiltChildSummary(
            childKey = input.studentDocId.trim(),
            orgId = input.orgId.trim(),
            schoolId = input.schoolDocId.trim(),
            status = status,
            readOnlyUntilMs = readOnlyUntilMs,
            summaryHash = stableHash,
            truncated = truncated,
            estimatedBytes = finalBytes,
            payload = finalPayload
        )
    }

    /**
     * Deterministic SHA-256 hash of summary content, intentionally EXCLUDING volatile metadata
     * (`updatedAtMs`, `publishedAtMs`, `summaryHash`, `guardianUids`, `lastLinkCode`) so unchanged
     * rebuilds skip Firestore writes.
     */
    fun computeStableContentHash(payload: Map<String, Any>): String {
        val canonical = StringBuilder()
        appendCanonical(
            canonical,
            payload.filterKeys {
                it != "updatedAtMs" &&
                    it != "publishedAtMs" &&
                    it != "summaryHash" &&
                    it != "guardianUids" &&
                    it != "lastLinkCode"
            }
        )
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toString().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun estimateUtf8DocumentBytes(payload: Map<String, Any>): Int {
        val sb = StringBuilder()
        appendCanonical(sb, payload)
        // Add conservative Firestore field-name & protobuf framing overhead (~15% + 256 B)
        val utf8Bytes = sb.toString().toByteArray(Charsets.UTF_8).size
        return utf8Bytes + (utf8Bytes / 6) + 256
    }

    // -------------------------------------------------------------------------
    // BLOCK BUILDERS
    // -------------------------------------------------------------------------

    private fun buildAttendanceBlock(
        studentDocId: String,
        schoolDocId: String,
        session: String,
        student: StudentEntity,
        todayIso: String,
        sheets: List<StudentAttendanceSheet>,
        schoolCalendar: SchoolCalendarConfig? = null
    ): ChildSummaryAttendanceBlock {
        val currentMonthPrefix = todayIso.take(7) // YYYY-MM
        val admIso = StudentAttendanceEngine.normalizeStudentDateToIso(student.admissionDate)
        val leftIso = if (StudentLifecycle.isLeft(student)) {
            StudentAttendanceEngine.normalizeStudentDateToIso(student.leftDate)
        } else {
            null
        }

        // Deduplicate sheets by calendar date across sections (keeps latest edit when a student transferred sections)
        val latestByDate = linkedMapOf<String, StudentAttendanceSheet>()
        for (sheet in sheets) {
            if (sheet.schoolId != schoolDocId ||
                (session.isNotBlank() && !sheet.session.equals(session, ignoreCase = true)) ||
                !sheet.entries.containsKey(studentDocId)
            ) {
                continue
            }
            if (admIso != null && sheet.date < admIso) continue
            if (leftIso != null && sheet.date > leftIso) continue
            if (schoolCalendar != null && !SchoolCalendarEngine.isWorkingDay(schoolCalendar, sheet.date)) continue

            val prev = latestByDate[sheet.date]
            if (prev == null ||
                sheet.clientEditedAtMs > prev.clientEditedAtMs ||
                (sheet.clientEditedAtMs == prev.clientEditedAtMs && sheet.id > prev.id)
            ) {
                latestByDate[sheet.date] = sheet
            }
        }

        val (present, absent, leave) = if (schoolCalendar != null && currentMonthPrefix.length == 7) {
            val year = currentMonthPrefix.substringBefore("-").toIntOrNull()
            val month = currentMonthPrefix.substringAfter("-").toIntOrNull()
            if (year != null && month != null && month in 1..12) {
                val monthStart = "$currentMonthPrefix-01"
                val maxDay = SchoolCalendarEngine.daysInMonth(year, month)
                val monthEnd = String.format(Locale.US, "%s-%02d", currentMonthPrefix, maxDay)
                val comp = StudentAttendanceEngine.computeStudentAttendanceForRange(
                    studentDocId = studentDocId,
                    schoolId = schoolDocId,
                    session = session,
                    calendar = schoolCalendar,
                    sheets = sheets,
                    startDate = monthStart,
                    endDate = monthEnd,
                    admissionDateRaw = student.admissionDate,
                    leftDateRaw = student.leftDate,
                    isLeft = StudentLifecycle.isLeft(student)
                )
                Triple(comp.roundedDaysPresent, comp.absentCount, comp.leaveCount)
            } else {
                Triple(0, 0, 0)
            }
        } else {
            var weighted = 0.0
            var absCount = 0
            var lvCount = 0
            for ((date, sheet) in latestByDate) {
                if (currentMonthPrefix.length != 7 || !date.startsWith(currentMonthPrefix)) continue
                val entry = sheet.entries[studentDocId] ?: continue
                when (entry.status) {
                    StudentAttendanceStatus.ABSENT -> absCount++
                    StudentAttendanceStatus.LEAVE -> lvCount++
                    else -> Unit
                }
                weighted += entry.status.weight
            }
            Triple(StudentAttendanceEngine.roundWeightedDays(weighted, 0), absCount, lvCount)
        }

        val days = latestByDate.values
            .sortedByDescending { it.date }
            .take(ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS)
            .mapNotNull { sheet ->
                val entry = sheet.entries[studentDocId] ?: return@mapNotNull null
                ChildSummaryAttendanceDay(date = sheet.date, status = entry.status.code)
            }

        return ChildSummaryAttendanceBlock(
            monthIso = currentMonthPrefix,
            present = present,
            absent = absent,
            leave = leave,
            recentDays = days
        )
    }

    private fun buildFeesBlock(
        feeAccount: StudentFeeAccountSummary?,
        feeStructure: FeeStructureConfig?,
        todayIso: String,
        student: StudentEntity? = null,
        studentDocId: String = "",
        session: String = "",
        feePolicy: FeePolicyConfig? = null,
        feeOverride: StudentFeeOverride? = null,
        schoolCalendar: SchoolCalendarConfig? = null,
        feePolicyNote: String = ""
    ): ChildSummaryFeesBlock {
        if (feeAccount == null) return ChildSummaryFeesBlock()
        val recentReceipts = feeAccount.receipts
            .filter { !it.isCancelled }
            .sortedWith(compareByDescending<FeeReceiptRecord> { it.receiptDateIso }.thenByDescending { it.issuedAtMs })
            .take(ChildSummaryContract.MAX_RECENT_RECEIPTS)
            .map { r ->
                ChildSummaryReceiptItem(
                    receiptNo = ChildSummarySanitizer.sanitizeFreeText(r.receiptNumber, 40),
                    date = r.receiptDateIso.take(16),
                    amount = r.amountPaid.coerceAtLeast(0),
                    mode = r.paymentMode.name
                )
            }
        val pendingMonths = feeAccount.dueMonthsList
            .map { ChildSummarySanitizer.sanitizeFreeText(it, 24) }
            .filter { it.isNotBlank() }
            .take(ChildSummaryContract.MAX_PENDING_MONTHS)
        val lateFinePaise = FeePolicyEngine.computeAccountOverdueLateFinePaise(
            policy = feePolicy,
            student = student,
            session = session,
            account = feeAccount,
            todayIso = todayIso,
            schoolCalendar = schoolCalendar
        )
        val lateFineRupees = FeePolicyConfig.paiseToWholeRupees(
            lateFinePaise,
            feePolicy?.roundingMode ?: FeeRoundingMode.NEAREST
        )
        val totalDueWithFine = (feeAccount.totalRemainingDue + lateFineRupees).coerceAtLeast(0)

        var nextInstallmentDue = ""
        var nextInstallmentAmountPaise = 0L
        val installmentItems = ArrayList<ChildSummaryInstallmentItem>()
        if (feePolicy != null && feePolicy.installmentPolicy.enabled && student != null) {
            val parts = FeePolicyEngine.computeInstallmentSchedule(
                policy = feePolicy,
                student = student,
                studentDocId = studentDocId,
                account = feeAccount,
                asOfDateIso = todayIso,
                override = feeOverride,
                schoolCalendar = schoolCalendar
            )
            val nextPart = parts.firstOrNull {
                it.status == InstallmentStatus.OVERDUE ||
                    it.status == InstallmentStatus.PARTIAL ||
                    it.status == InstallmentStatus.DUE
            }
            if (nextPart != null) {
                nextInstallmentDue = nextPart.dueDateIso
                nextInstallmentAmountPaise = (nextPart.remainingDuePaise + nextPart.lateFinePaise).coerceAtLeast(0L)
            }
            parts.take(ChildSummaryContract.MAX_INSTALLMENTS).forEach { part ->
                val partAmountPaise = (part.netPayablePaise + part.lateFinePaise).coerceAtLeast(0L)
                installmentItems.add(
                    ChildSummaryInstallmentItem(
                        dueDate = part.dueDateIso.take(20),
                        amountPaise = partAmountPaise,
                        paid = part.status == InstallmentStatus.PAID
                    )
                )
            }
        }

        val cleanPolicyNote = ChildSummarySanitizer.sanitizeFreeText(
            feePolicyNote.ifBlank { feePolicy?.parentPolicyNote.orEmpty() },
            ChildSummaryContract.MAX_POLICY_NOTE_CHARS
        )

        val defaultDueDay = if (feePolicy?.lateFinePolicy?.enabled == true) {
            feePolicy.lateFinePolicy.defaultDueDayOfMonth.coerceIn(1, 28)
        } else {
            10
        }
        val nextDueDate = when {
            nextInstallmentDue.isNotBlank() -> nextInstallmentDue
            totalDueWithFine > 0 -> computeNextDueDateIso(todayIso, defaultDueDay)
            else -> ""
        }
        return ChildSummaryFeesBlock(
            totalDue = totalDueWithFine,
            nextDueDate = nextDueDate,
            lastReceipts = recentReceipts,
            pendingMonths = pendingMonths,
            lateFinePaise = lateFinePaise.coerceAtLeast(0L),
            nextInstallmentDueDate = nextInstallmentDue,
            nextInstallmentAmountPaise = nextInstallmentAmountPaise.coerceAtLeast(0L),
            installments = installmentItems,
            policyNote = cleanPolicyNote
        )
    }

    private fun computeNextDueDateIso(todayIso: String, dueDayOfMonth: Int): String {
        if (todayIso.length < 10) return ""
        val parts = todayIso.substring(0, 10).split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return ""
        val month = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: return ""
        val day = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(1, 31) ?: return ""
        val clampedDueDay = dueDayOfMonth.coerceIn(1, 28)
        return if (day <= clampedDueDay) {
            String.format(Locale.US, "%04d-%02d-%02d", year, month, clampedDueDay)
        } else {
            val nextMonth = if (month == 12) 1 else month + 1
            val nextYear = if (month == 12) year + 1 else year
            String.format(Locale.US, "%04d-%02d-%02d", nextYear, nextMonth, clampedDueDay)
        }
    }

    private fun buildResultsBlock(
        studentId: Long,
        marks: List<MarkEntity>,
        subjectNames: List<String>,
        passPercent: Int,
        examSchedules: List<ExamScheduleRecord>,
        schoolDocId: String,
        session: String
    ): List<ChildSummaryResultItem> {
        if (marks.isEmpty()) return emptyList()
        val effectiveSubjects = if (subjectNames.isNotEmpty()) {
            subjectNames
        } else {
            marks.map { it.subjectName }.distinct()
        }
        if (effectiveSubjects.isEmpty()) return emptyList()

        val canonicalSubjectByLower = effectiveSubjects.associateBy { it.trim().lowercase(Locale.US) }
        val marksBySubjectAndKey = marks.associate { mark ->
            val matchedSubj = canonicalSubjectByLower[mark.subjectName.trim().lowercase(Locale.US)] ?: mark.subjectName.trim()
            (matchedSubj to mark.componentKey) to mark.rawValue
        }
        val items = ArrayList<ChildSummaryResultItem>()

        // Evaluate available exams in reverse chronological academic order (Annual -> Term-2 -> Half-Yearly -> UT2 -> UT1)
        val perf = ReportCalculations.calculateStudentPerformance(
            studentId = studentId,
            subjects = effectiveSubjects,
            marksBySubjectAndKey = marksBySubjectAndKey,
            passPercent = passPercent
        )
        if (perf.hasAnyAnnualMarks && perf.overallMax > 0) {
            val annualSubjects = perf.subjects
                .filter { it.grandMax > 0 && (it.t1HasAnyEntry || it.t2HasAnyEntry) }
                .take(ChildSummaryContract.MAX_RESULT_SUBJECTS)
                .map { s ->
                    ChildSummaryResultSubject(
                        name = ChildSummarySanitizer.sanitizeFreeText(s.subjectName, 48).ifBlank { s.subjectName.take(48) },
                        obtained = s.grandTotal,
                        max = s.grandMax
                    )
                }
            items.add(
                ChildSummaryResultItem(
                    examName = ExamType.ANNUAL.label,
                    date = resolveScheduleDate(examSchedules, schoolDocId, session, ExamType.ANNUAL.label),
                    totalObtained = perf.overallTotal,
                    totalMax = perf.overallMax,
                    percent = perf.overallPercentage,
                    grade = perf.overallGrade,
                    subjects = annualSubjects
                )
            )
        }

        if (items.size < ChildSummaryContract.MAX_RESULTS && perf.subjects.any { it.t2HasAnyEntry } && perf.term2Max > 0) {
            val t2Subjects = perf.subjects
                .filter { it.t2HasAnyEntry && it.t2Max > 0 }
                .take(ChildSummaryContract.MAX_RESULT_SUBJECTS)
                .map { s ->
                    ChildSummaryResultSubject(
                        name = ChildSummarySanitizer.sanitizeFreeText(s.subjectName, 48).ifBlank { s.subjectName.take(48) },
                        obtained = s.t2Total,
                        max = s.t2Max
                    )
                }
            items.add(
                ChildSummaryResultItem(
                    examName = "Term-2",
                    date = resolveScheduleDate(examSchedules, schoolDocId, session, ExamType.ANNUAL.label),
                    totalObtained = perf.term2Total,
                    totalMax = perf.term2Max,
                    percent = perf.term2Percentage,
                    grade = perf.term2Grade,
                    subjects = t2Subjects
                )
            )
        }

        if (items.size < ChildSummaryContract.MAX_RESULTS && perf.subjects.any { it.t1HasAnyEntry } && perf.term1Max > 0) {
            val t1Subjects = perf.subjects
                .filter { it.t1HasAnyEntry && it.t1Max > 0 }
                .take(ChildSummaryContract.MAX_RESULT_SUBJECTS)
                .map { s ->
                    ChildSummaryResultSubject(
                        name = ChildSummarySanitizer.sanitizeFreeText(s.subjectName, 48).ifBlank { s.subjectName.take(48) },
                        obtained = s.t1Total,
                        max = s.t1Max
                    )
                }
            items.add(
                ChildSummaryResultItem(
                    examName = ExamType.HALF_YEARLY.label,
                    date = resolveScheduleDate(examSchedules, schoolDocId, session, ExamType.HALF_YEARLY.label),
                    totalObtained = perf.term1Total,
                    totalMax = perf.term1Max,
                    percent = perf.term1Percentage,
                    grade = perf.term1Grade,
                    subjects = t1Subjects
                )
            )
        }

        for (examType in listOf(ExamType.UT2, ExamType.UT1)) {
            if (items.size >= ChildSummaryContract.MAX_RESULTS) break
            val report = ReportCalculations.calculateSingleExamReport(
                examType = examType,
                subjects = effectiveSubjects,
                marksBySubjectAndKey = marksBySubjectAndKey,
                passPercent = passPercent
            )
            if (report.rows.any { it.hasEntry } && report.totalMax > 0) {
                val examSubjects = report.rows
                    .filter { it.hasEntry && it.maxMarks > 0 }
                    .take(ChildSummaryContract.MAX_RESULT_SUBJECTS)
                    .map { r ->
                        ChildSummaryResultSubject(
                            name = ChildSummarySanitizer.sanitizeFreeText(r.subjectName, 48).ifBlank { r.subjectName.take(48) },
                            obtained = r.obtained,
                            max = r.maxMarks
                        )
                    }
                items.add(
                    ChildSummaryResultItem(
                        examName = examType.label,
                        date = resolveScheduleDate(examSchedules, schoolDocId, session, examType.label),
                        totalObtained = report.totalObtained,
                        totalMax = report.totalMax,
                        percent = report.percentage,
                        grade = report.grade,
                        subjects = examSubjects
                    )
                )
            }
        }
        return items.take(ChildSummaryContract.MAX_RESULTS)
    }

    private fun resolveScheduleDate(
        examSchedules: List<ExamScheduleRecord>,
        schoolDocId: String,
        session: String,
        examLabel: String
    ): String {
        return examSchedules
            .filter {
                it.schoolId == schoolDocId &&
                    (session.isBlank() || it.session.equals(session, ignoreCase = true)) &&
                    (it.title.contains(examLabel, ignoreCase = true) ||
                        it.examType.englishLabel.contains(examLabel, ignoreCase = true))
            }
            .flatMap { it.entries }
            .map { it.dateIso }
            .filter { it.isNotBlank() }
            .maxOrNull()
            .orEmpty()
    }

    private fun buildNoticesBlock(
        schoolDocId: String,
        notices: List<SchoolNoticeRecord>
    ): List<ChildSummaryNoticeItem> {
        return notices
            .filter { it.schoolId == schoolDocId }
            .sortedWith(
                compareByDescending<SchoolNoticeRecord> { it.pinned }
                    .thenByDescending { it.noticeDateIso }
                    .thenByDescending { it.createdAtMs }
            )
            .take(ChildSummaryContract.MAX_NOTICES)
            .mapNotNull { n ->
                val title = ChildSummarySanitizer.sanitizeFreeText(n.title, ChildSummaryContract.MAX_NOTICE_TITLE_CHARS)
                val body = ChildSummarySanitizer.sanitizeFreeText(n.bodyText, ChildSummaryContract.MAX_NOTICE_BODY_CHARS)
                if (title.isBlank() && body.isBlank()) return@mapNotNull null
                ChildSummaryNoticeItem(
                    id = n.id.take(80),
                    title = title,
                    shortBody = body,
                    date = n.noticeDateIso.take(16),
                    pinned = if (n.pinned) true else null
                )
            }
    }

    private fun buildDiaryBlock(
        schoolDocId: String,
        session: String,
        className: String,
        section: String,
        entries: List<ClassDiaryEntry>
    ): List<ChildSummaryDiaryItem> {
        val normSec = section.trim().uppercase(Locale.US).ifBlank { "A" }
        val isoDateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        return entries
            .filter { entry ->
                entry.schoolId == schoolDocId &&
                    (session.isBlank() || entry.session.equals(session, ignoreCase = true)) &&
                    entry.className.equals(className.trim(), ignoreCase = true) &&
                    entry.section.trim().uppercase(Locale.US).ifBlank { "A" } == normSec
            }
            .sortedWith(compareByDescending<ClassDiaryEntry> { it.dateIso }.thenByDescending { it.updatedAtMs })
            .take(ChildSummaryContract.MAX_DIARY_ENTRIES)
            .mapNotNull { e ->
                val combined = buildList {
                    if (e.homework.isNotBlank()) add("HW: ${e.homework.trim()}")
                    if (e.classwork.isNotBlank()) add("CW: ${e.classwork.trim()}")
                    if (e.note.isNotBlank()) add(e.note.trim())
                }.joinToString(" • ")
                val shortText = ChildSummarySanitizer.sanitizeFreeText(combined, ChildSummaryContract.MAX_DIARY_TEXT_CHARS)
                val subject = ChildSummarySanitizer.sanitizeFreeText(e.subjectName, ChildSummaryContract.MAX_DIARY_SUBJECT_CHARS)
                if (subject.isBlank() && shortText.isBlank()) return@mapNotNull null
                val kind = if (e.homework.isNotBlank()) {
                    ChildSummaryContract.DIARY_KIND_HOMEWORK
                } else {
                    ChildSummaryContract.DIARY_KIND_NOTE
                }
                val cleanDueDate = e.dueDateIso.trim().take(10).takeIf { isoDateRegex.matches(it) }
                ChildSummaryDiaryItem(
                    id = e.id.take(80),
                    date = e.dateIso.take(16),
                    subject = subject,
                    shortText = shortText,
                    kind = kind,
                    dueDate = cleanDueDate
                )
            }
    }

    private fun buildNextEvent(
        schoolCalendar: SchoolCalendarConfig?,
        examSchedules: List<ExamScheduleRecord>,
        schoolDocId: String,
        session: String,
        className: String,
        todayIso: String
    ): ChildSummaryNextEvent? {
        val candidates = ArrayList<ChildSummaryNextEvent>()
        if (schoolCalendar != null) {
            schoolCalendar.holidays
                .filter { it.startDate >= todayIso }
                .forEach { h ->
                    val title = ChildSummarySanitizer.sanitizeFreeText(h.name, 100)
                    if (title.isNotBlank()) {
                        candidates.add(ChildSummaryNextEvent(title = title, date = h.startDate, kind = h.kind.wireValue))
                    }
                }
            schoolCalendar.halfWorkingDays
                .filter { it.date >= todayIso }
                .forEach { hw ->
                    val title = ChildSummarySanitizer.sanitizeFreeText(hw.name, 100)
                    if (title.isNotBlank()) {
                        candidates.add(ChildSummaryNextEvent(title = title, date = hw.date, kind = "HALF_DAY"))
                    }
                }
        }
        examSchedules
            .filter {
                it.schoolId == schoolDocId &&
                    (session.isBlank() || it.session.equals(session, ignoreCase = true))
            }
            .forEach { sched ->
                val classEntries = sched.entries.filter {
                    it.dateIso >= todayIso &&
                        (className.isBlank() || it.className.isBlank() || it.className.equals(className.trim(), ignoreCase = true))
                }
                val earliest = classEntries.minByOrNull { it.dateIso }
                if (earliest != null) {
                    val examTitle = sched.title.ifBlank { sched.examType.englishLabel }
                    val title = ChildSummarySanitizer.sanitizeFreeText(
                        "$examTitle (${earliest.subjectName})",
                        100
                    )
                    if (title.isNotBlank()) {
                        candidates.add(ChildSummaryNextEvent(title = title, date = earliest.dateIso, kind = "EXAM"))
                    }
                }
            }
        return candidates.minWithOrNull(compareBy<ChildSummaryNextEvent> { it.date }.thenBy { it.title })
    }

    /**
     * M9: Builds class-level curriculum progress for the child's current class and session using
     * [CurriculumProgressEngine.evaluatePlan] as the single source of truth.
     * Excludes teacher names, teacher notes, and other classes; omits block when class has no plan.
     */
    private fun buildCurriculumBlock(
        schoolDocId: String,
        session: String,
        className: String,
        subjectNames: List<String>,
        plans: List<CurriculumPlanRecord>,
        todayIso: String,
        aliasSet: NameAliasSet
    ): Pair<List<ChildSummaryCurriculumItem>?, Boolean> {
        val cleanClass = className.trim()
        if (cleanClass.isEmpty() || plans.isEmpty()) return null to false

        val matched = plans.filter { plan ->
            plan.schoolId == schoolDocId &&
                (session.isBlank() || plan.session.equals(session, ignoreCase = true)) &&
                aliasSet.classesMatch(plan.className, cleanClass)
        }
        if (matched.isEmpty()) return null to false

        // Deduplicate by normalized subject name (keeping the most recently edited / richer plan)
        val bySubject = LinkedHashMap<String, CurriculumPlanRecord>()
        for (plan in matched) {
            val key = plan.subjectName.trim().lowercase(Locale.US)
            if (key.isEmpty()) continue
            val prev = bySubject[key]
            if (prev == null ||
                plan.clientEditedAtMs > prev.clientEditedAtMs ||
                (plan.clientEditedAtMs == prev.clientEditedAtMs && plan.chapters.size > prev.chapters.size)
            ) {
                bySubject[key] = plan
            }
        }
        if (bySubject.isEmpty()) return null to false

        val subjectOrder = subjectNames.mapIndexed { idx, s -> s.trim().lowercase(Locale.US) to idx }.toMap()
        val sortedPlans = bySubject.values.sortedWith(
            compareBy<CurriculumPlanRecord> { subjectOrder[it.subjectName.trim().lowercase(Locale.US)] ?: Int.MAX_VALUE }
                .thenBy { it.subjectName.trim().lowercase(Locale.US) }
        )
        val wasCapped = sortedPlans.size > ChildSummaryContract.MAX_CURRICULUM_SUBJECTS

        val items = sortedPlans
            .take(ChildSummaryContract.MAX_CURRICULUM_SUBJECTS)
            .mapNotNull { plan ->
                val cleanSubject = ChildSummarySanitizer.sanitizeFreeText(
                    plan.subjectName,
                    ChildSummaryContract.MAX_CURRICULUM_SUBJECT_CHARS
                ).ifBlank {
                    ChildSummarySanitizer.safeTruncate(
                        plan.subjectName.trim(),
                        ChildSummaryContract.MAX_CURRICULUM_SUBJECT_CHARS,
                        addEllipsis = false
                    )
                }
                if (cleanSubject.isBlank()) return@mapNotNull null

                val progress = CurriculumProgressEngine.evaluatePlan(
                    plan = plan,
                    todayIso = todayIso
                )
                val orderedChapters = plan.chapters.sortedBy { it.order }
                val nextChapter = orderedChapters.firstOrNull { it.status == ChapterStatus.IN_PROGRESS }
                    ?: orderedChapters.firstOrNull { it.status != ChapterStatus.COMPLETED }

                val nextTitle = nextChapter?.title
                    ?.let { ChildSummarySanitizer.sanitizeFreeText(it, ChildSummaryContract.MAX_CURRICULUM_CHAPTER_TITLE_CHARS) }
                    ?.takeIf { it.isNotBlank() }
                val nextPlannedEnd = nextChapter?.plannedEndDate
                    ?.trim()
                    ?.take(10)
                    ?.takeIf { CurriculumDateMath.isValidIsoDate(it) }

                ChildSummaryCurriculumItem(
                    subject = cleanSubject,
                    completedChapters = progress.completedChapters,
                    totalChapters = progress.totalChapters,
                    percentDone = progress.completedPercent,
                    nextChapterTitle = nextTitle,
                    nextPlannedEnd = nextPlannedEnd
                )
            }

        return if (items.isEmpty()) (null to false) else (items to wasCapped)
    }

    /**
     * M9: Builds THIS child's library open loans & pending fine summary using
     * [LibraryPolicyEngine.computeStudentClearance] and [LibraryDateEngine.overdueDays] (IST).
     * Never includes accession numbers, borrower lists, or other children's loans; omits block when
     * `openCount == 0 && pendingFinePaise == 0L`.
     */
    private fun buildLibraryBlock(
        schoolDocId: String,
        studentDocId: String,
        books: List<LibraryBookRecord>,
        loans: List<LibraryLoanRecord>,
        todayIso: String,
        lineageStudentDocIds: Set<String> = emptySet()
    ): Pair<ChildSummaryLibraryBlock?, Boolean> {
        if (studentDocId.isBlank() || loans.isEmpty()) return null to false

        val schoolLoans = loans.filter { it.schoolId == schoolDocId }
        if (schoolLoans.isEmpty()) return null to false

        val clearance = if (lineageStudentDocIds.isNotEmpty()) {
            LibraryPolicyEngine.computeStudentClearanceForLineage(
                studentDocIds = lineageStudentDocIds + studentDocId,
                loans = schoolLoans,
                primaryStudentDocId = studentDocId
            )
        } else {
            LibraryPolicyEngine.computeStudentClearance(
                studentDocId = studentDocId,
                loans = schoolLoans
            )
        }
        val openCount = clearance.heldLoans.size
        val pendingFinePaise = clearance.totalPendingFinePaise.coerceIn(0L, 1_000_000_000L)
        if (openCount == 0 && pendingFinePaise <= 0L) return null to false

        val booksById = books
            .filter { it.schoolId == schoolDocId }
            .associateBy { it.id }

        val fallbackDueDate = todayIso.trim().take(10)
            .takeIf { LibraryDateEngine.isValidIsoDate(it) }
            ?: LibraryDateEngine.todayIsoIst()

        val sortedHeld = clearance.heldLoans.sortedWith(
            compareBy<LibraryLoanRecord> { it.dueDateIso.ifBlank { "9999-99-99" } }
                .thenBy { it.issueDateIso }
                .thenBy { it.id }
        )
        val overdueCount = sortedHeld.count { loan ->
            LibraryDateEngine.overdueDays(loan.dueDateIso, fallbackDueDate) > 0
        }
        val wasCapped = sortedHeld.size > ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS

        val openLoanItems = sortedHeld
            .take(ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS)
            .map { loan ->
                val liveTitle = booksById[loan.bookId]?.title?.takeIf { it.isNotBlank() } ?: loan.bookTitle
                val cleanTitle = ChildSummarySanitizer.sanitizeFreeText(
                    liveTitle,
                    ChildSummaryContract.MAX_LIBRARY_BOOK_TITLE_CHARS
                ).ifBlank { "Book" }
                val cleanDue = loan.dueDateIso.trim().take(10)
                    .takeIf { LibraryDateEngine.isValidIsoDate(it) }
                    ?: fallbackDueDate
                val isOverdue = LibraryDateEngine.overdueDays(cleanDue, fallbackDueDate) > 0
                ChildSummaryLibraryLoanItem(
                    title = cleanTitle,
                    dueDate = cleanDue,
                    overdue = isOverdue
                )
            }

        return ChildSummaryLibraryBlock(
            openLoans = openLoanItems,
            openCount = openCount,
            overdueCount = overdueCount,
            pendingFinePaise = pendingFinePaise
        ) to wasCapped
    }

    private fun parseIsoDateEndOfDayUtcMs(iso: String?): Long? {
        val clean = iso?.trim().orEmpty()
        if (clean.length < 10) return null
        val parts = clean.substring(0, 10).split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        val d = parts[2].toIntOrNull()?.takeIf { it in 1..31 } ?: return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(y, m - 1, d, 23, 59, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    private fun appendCanonical(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Map<*, *> -> {
                sb.append('{')
                val sortedKeys = value.keys.mapNotNull { it as? String }.sorted()
                sortedKeys.forEachIndexed { idx, key ->
                    if (idx > 0) sb.append(',')
                    sb.append('"').append(key).append("\":")
                    appendCanonical(sb, value[key])
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                value.forEachIndexed { idx, item ->
                    if (idx > 0) sb.append(',')
                    appendCanonical(sb, item)
                }
                sb.append(']')
            }
            is String -> {
                sb.append('"').append(value).append('"')
            }
            else -> sb.append(value.toString())
        }
    }
}
