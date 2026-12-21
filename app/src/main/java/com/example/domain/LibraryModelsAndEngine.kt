package com.example.domain

import com.example.data.StudentEntity
import com.example.data.cloud.StableDocId
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private fun stableShortHash(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.take(6).joinToString("") { "%02x".format(it) }
}

/**
 * TASK M5 — Universal Library Module (Pure Kotlin Domain Layer).
 *
 * Design guarantees:
 * - Zero Android / Firebase dependencies (100% JVM unit-testable).
 * - Universal: every rule, limit, loan period, fine rate, grace period, cap, and charge mode is
 *   school-configurable with conservative defaults (fines OFF by default).
 * - Exact integer Long PAISE arithmetic throughout (zero Double/Float in money paths).
 * - Uses Asia/Kolkata (IST) calendar math with injectable clock (`nowMs: Long`).
 * - Uses the same `FeePolicyConfig.roundPaiseToWholeRupeePaise` rounding rule as Fees.
 * - Up to 50 physical copies embedded per book document (documented cap; overflow creates a
 *   linked volume/continuation book doc).
 */

object LibraryLimits {
    const val MAX_TITLE_LEN = 200
    const val MAX_AUTHOR_LEN = 120
    const val MAX_PUBLISHER_LEN = 120
    const val MAX_EDITION_LEN = 40
    const val MAX_ISBN_LEN = 32
    const val MAX_LANGUAGE_LEN = 40
    const val MAX_CATEGORY_LEN = 60
    const val MAX_SHELF_LEN = 60
    const val MAX_ACCESSION_LEN = 40
    const val MAX_NOTE_LEN = 240
    const val MAX_COPIES_PER_BOOK_DOC = 50
    const val MAX_PRICE_PAISE = 100_000_000L // ₹10,00,000
    const val MIN_LOAN_DAYS = 1
    const val MAX_LOAN_DAYS = 365
    const val MIN_BORROW_LIMIT = 1
    const val MAX_BORROW_LIMIT = 50
    const val MAX_RENEWALS = 10
    const val MAX_FINE_PER_DAY_PAISE = 100_000L // ₹1,000 / day
    const val MAX_FINE_GRACE_DAYS = 60
    const val MAX_FINE_CAP_PAISE = 10_000_000L // ₹1,00,000
    const val MAX_CHARGE_PERCENT = 500
    const val MAX_FIXED_CHARGE_PAISE = 10_000_000L
    const val MAX_ACCESSION_PREFIX_LEN = 16
}

enum class LibraryCopyStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    AVAILABLE("AVAILABLE", "Available", "उपलब्ध"),
    ISSUED("ISSUED", "Issued", "जारी"),
    DAMAGED("DAMAGED", "Damaged", "क्षतिग्रस्त"),
    LOST("LOST", "Lost", "गुम"),
    ARCHIVED("ARCHIVED", "Archived", "संग्रहीत");

    companion object {
        fun fromRaw(raw: String?): LibraryCopyStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: AVAILABLE
    }
}

enum class LibraryReturnCondition(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    GOOD("GOOD", "Good", "अच्छी स्थिति"),
    DAMAGED("DAMAGED", "Damaged", "क्षतिग्रस्त"),
    LOST("LOST", "Lost", "गुम");

    companion object {
        fun fromRaw(raw: String?): LibraryReturnCondition =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: GOOD
    }
}

enum class LibraryBorrowerType(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    STUDENT("STUDENT", "Student", "छात्र"),
    STAFF("STAFF", "Staff", "स्टाफ़");

    companion object {
        fun fromRaw(raw: String?): LibraryBorrowerType =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: STUDENT
    }
}

enum class LibraryLoanStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ISSUED("ISSUED", "Issued", "जारी"),
    RETURNED("RETURNED", "Returned", "वापस"),
    DAMAGED("DAMAGED", "Returned (Damaged)", "क्षतिग्रस्त वापस"),
    LOST("LOST", "Lost", "गुम");

    val isOpen: Boolean get() = this == ISSUED

    companion object {
        fun fromRaw(raw: String?): LibraryLoanStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ISSUED
    }
}

enum class LibraryFineStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    NONE("NONE", "No Fine", "कोई जुर्माना नहीं"),
    PENDING("PENDING", "Pending Due", "बकाया जुर्माना"),
    PAID("PAID", "Paid", "भुगतान हो गया"),
    WAIVED("WAIVED", "Waived", "माफ़ किया गया");

    companion object {
        fun fromRaw(raw: String?): LibraryFineStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class LibraryChargeMode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    PERCENT_OF_PRICE("PERCENT_OF_PRICE", "% of Book Price", "पुस्तक मूल्य का %"),
    FIXED_PAISE("FIXED_PAISE", "Fixed Amount", "निश्चित राशि");

    companion object {
        fun fromRaw(raw: String?): LibraryChargeMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: PERCENT_OF_PRICE
    }
}

// =============================================================================
// MODELS
// =============================================================================

data class LibraryCopyRecord(
    val accessionNumber: String,
    val status: LibraryCopyStatus = LibraryCopyStatus.AVAILABLE,
    val currentLoanId: String = "",
    val conditionNote: String = "",
    val addedDateIso: String = "",
    val archived: Boolean = false
) {
    val isAvailableToIssue: Boolean
        get() = !archived && status == LibraryCopyStatus.AVAILABLE && currentLoanId.isBlank()

    fun toMap(): Map<String, Any> = linkedMapOf(
        "accessionNumber" to accessionNumber.trim().take(LibraryLimits.MAX_ACCESSION_LEN),
        "status" to status.wireValue,
        "currentLoanId" to currentLoanId.trim().take(128),
        "conditionNote" to conditionNote.trim().take(120),
        "addedDateIso" to addedDateIso.trim().take(10),
        "archived" to archived
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): LibraryCopyRecord? {
            if (raw == null) return null
            val acc = (raw["accessionNumber"] as? String)?.trim().orEmpty()
            if (acc.isEmpty()) return null
            return LibraryCopyRecord(
                accessionNumber = acc,
                status = LibraryCopyStatus.fromRaw(raw["status"] as? String),
                currentLoanId = (raw["currentLoanId"] as? String)?.trim().orEmpty(),
                conditionNote = (raw["conditionNote"] as? String)?.trim().orEmpty(),
                addedDateIso = (raw["addedDateIso"] as? String)?.trim().orEmpty(),
                archived = (raw["archived"] as? Boolean) ?: false
            )
        }
    }
}

/**
 * Firestore document: `organisations/{orgId}/libraryBooks/{bookId}`
 * Stores up to [LibraryLimits.MAX_COPIES_PER_BOOK_DOC] (50) physical copies inline so Catalog +
 * Book Detail require only 1 cached query per school (zero per-copy subcollection reads).
 * `activeLoanByAccession` maps `accessionNumber -> activeLoanId` for rule-enforced double-issue prevention.
 */
data class LibraryBookRecord(
    val id: String = "",
    val schoolId: String = "",
    val title: String = "",
    val author: String = "",
    val publisher: String = "",
    val edition: String = "",
    val isbn: String = "",
    val language: String = "",
    val category: String = "",
    val shelfLocation: String = "",
    val pricePaise: Long = 0L,
    val copies: List<LibraryCopyRecord> = emptyList(),
    val activeLoanByAccession: Map<String, String> = emptyMap(),
    val archived: Boolean = false,
    val hasHistory: Boolean = false,
    val totalIssuesCount: Int = 0,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    val totalCopiesCount: Int get() = copies.count { !it.archived }
    val availableCopiesCount: Int get() = copies.count { it.isAvailableToIssue && !activeLoanByAccession.containsKey(it.accessionNumber) }
    val issuedCopiesCount: Int get() = copies.count { it.status == LibraryCopyStatus.ISSUED || activeLoanByAccession.containsKey(it.accessionNumber) }
    val lostOrDamagedCount: Int get() = copies.count { it.status == LibraryCopyStatus.DAMAGED || it.status == LibraryCopyStatus.LOST }

    fun toFirestoreMap(
        actorUid: String,
        actorName: String,
        nowMs: Long,
        updatedAtValue: Any,
        createdAtValue: Any? = null
    ): Map<String, Any> {
        val cleanCopies = copies.take(LibraryLimits.MAX_COPIES_PER_BOOK_DOC)
        val cleanActiveLoans = LinkedHashMap<String, String>()
        activeLoanByAccession.entries.take(LibraryLimits.MAX_COPIES_PER_BOOK_DOC).forEach { (k, v) ->
            val ck = k.trim().take(LibraryLimits.MAX_ACCESSION_LEN)
            val cv = v.trim().take(128)
            if (ck.isNotEmpty() && cv.isNotEmpty()) cleanActiveLoans[ck] = cv
        }
        val meta = linkedMapOf<String, Any>(
            "publisher" to publisher.trim().take(LibraryLimits.MAX_PUBLISHER_LEN),
            "edition" to edition.trim().take(LibraryLimits.MAX_EDITION_LEN),
            "isbn" to isbn.trim().take(LibraryLimits.MAX_ISBN_LEN),
            "language" to language.trim().take(LibraryLimits.MAX_LANGUAGE_LEN),
            "category" to category.trim().take(LibraryLimits.MAX_CATEGORY_LEN),
            "shelfLocation" to shelfLocation.trim().take(LibraryLimits.MAX_SHELF_LEN)
        )
        val map = linkedMapOf<String, Any>(
            "schoolId" to schoolId.trim().take(128),
            "title" to title.trim().take(LibraryLimits.MAX_TITLE_LEN),
            "author" to author.trim().take(LibraryLimits.MAX_AUTHOR_LEN),
            "pricePaise" to pricePaise.coerceIn(0L, LibraryLimits.MAX_PRICE_PAISE),
            "copies" to cleanCopies.map { it.toMap() },
            "activeLoanByAccession" to cleanActiveLoans,
            "archived" to archived,
            "hasHistory" to hasHistory,
            "totalIssuesCount" to totalIssuesCount.coerceAtLeast(0).toLong(),
            "meta" to meta,
            "updatedByUid" to actorUid,
            "updatedByName" to actorName.trim().ifBlank { "Staff" }.take(120),
            "clientEditedAtMs" to nowMs.coerceAtLeast(0L),
            "updatedAt" to updatedAtValue
        )
        if (createdAtValue != null) map["createdAt"] = createdAtValue
        return map
    }

    companion object {
        fun makeDocId(schoolId: String, title: String, author: String, suffix: String = ""): String {
            val base = listOf(schoolId, title, author, suffix)
                .filter { it.isNotBlank() }
                .joinToString("|")
                .lowercase(Locale.US)
            val hash = stableShortHash(base)
            return "lbook_${StableDocId.sanitizeSegment(schoolId).take(24)}_$hash"
        }

        fun fromMap(docId: String, raw: Map<String, Any?>?, hasPendingWrites: Boolean = false): LibraryBookRecord? {
            if (raw == null) return null
            val title = (raw["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return null
            val copiesRaw = (raw["copies"] as? List<*>).orEmpty()
            val copies = copiesRaw.mapNotNull { LibraryCopyRecord.fromMap(it as? Map<*, *>) }
            val activeLoans = LinkedHashMap<String, String>()
            (raw["activeLoanByAccession"] as? Map<*, *>)?.forEach { (k, v) ->
                val ks = (k as? String)?.trim().orEmpty()
                val vs = (v as? String)?.trim().orEmpty()
                if (ks.isNotEmpty() && vs.isNotEmpty()) activeLoans[ks] = vs
            }
            val meta = (raw["meta"] as? Map<*, *>).orEmpty()
            fun metaStr(key: String): String =
                ((meta[key] as? String) ?: (raw[key] as? String))?.trim().orEmpty()
            return LibraryBookRecord(
                id = docId,
                schoolId = (raw["schoolId"] as? String)?.trim().orEmpty(),
                title = title,
                author = (raw["author"] as? String)?.trim().orEmpty(),
                publisher = metaStr("publisher"),
                edition = metaStr("edition"),
                isbn = metaStr("isbn"),
                language = metaStr("language"),
                category = metaStr("category"),
                shelfLocation = metaStr("shelfLocation"),
                pricePaise = (raw["pricePaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                copies = copies,
                activeLoanByAccession = activeLoans,
                archived = (raw["archived"] as? Boolean) ?: false,
                hasHistory = (raw["hasHistory"] as? Boolean) ?: false,
                totalIssuesCount = (raw["totalIssuesCount"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                updatedByUid = (raw["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (raw["updatedByName"] as? String)?.trim().orEmpty(),
                clientEditedAtMs = (raw["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

/**
 * Firestore document: `organisations/{orgId}/libraryLoans/{loanId}`
 * Stores circulation history + fine settlement metadata. No PII beyond borrowerId/name/class/admNo
 * already stored in Student/Staff tables.
 */
data class LibraryLoanRecord(
    val id: String = "",
    val schoolId: String = "",
    val bookId: String = "",
    val bookTitle: String = "",
    val bookAuthor: String = "",
    val accessionNumber: String = "",
    val borrowerType: LibraryBorrowerType = LibraryBorrowerType.STUDENT,
    val borrowerId: String = "",
    val borrowerName: String = "",
    val borrowerClassName: String = "",
    val borrowerSection: String = "",
    val borrowerAdmNo: String = "",
    val issueDateIso: String = "",
    val dueDateIso: String = "",
    val renewCount: Int = 0,
    val status: LibraryLoanStatus = LibraryLoanStatus.ISSUED,
    val returnDateIso: String = "",
    val returnCondition: String = "",
    val fineDuePaise: Long = 0L,
    val finePaidPaise: Long = 0L,
    val fineStatus: LibraryFineStatus = LibraryFineStatus.NONE,
    val fineReceiptId: String = "",
    val fineReceiptNumber: String = "",
    val finePaidAtMs: Long = 0L,
    val fineWaiveReason: String = "",
    val issuedByUid: String = "",
    val issuedByName: String = "",
    val returnedByUid: String = "",
    val returnedByName: String = "",
    val note: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    val isOpen: Boolean get() = status == LibraryLoanStatus.ISSUED
    val hasPendingFine: Boolean get() = fineStatus == LibraryFineStatus.PENDING && fineDuePaise > 0L
    val isMoneyLinked: Boolean get() = fineDuePaise > 0L || finePaidPaise > 0L || fineReceiptId.isNotBlank()

    fun toMetaMap(actorUid: String, actorName: String): Map<String, Any> = linkedMapOf(
        "bookAuthor" to bookAuthor.trim().take(LibraryLimits.MAX_AUTHOR_LEN),
        "borrowerClassName" to borrowerClassName.trim().take(40),
        "borrowerSection" to borrowerSection.trim().take(16),
        "borrowerAdmNo" to borrowerAdmNo.trim().take(40),
        "returnDateIso" to returnDateIso.trim().take(10),
        "returnCondition" to returnCondition.trim().take(20),
        "fineReceiptNumber" to fineReceiptNumber.trim().take(60),
        "finePaidAtMs" to finePaidAtMs.coerceAtLeast(0L),
        "fineWaiveReason" to fineWaiveReason.trim().take(160),
        "issuedByUid" to issuedByUid.ifBlank { actorUid }.take(128),
        "issuedByName" to issuedByName.ifBlank { actorName }.trim().take(120),
        "returnedByUid" to returnedByUid.trim().take(128),
        "returnedByName" to returnedByName.trim().take(120),
        "note" to note.trim().take(LibraryLimits.MAX_NOTE_LEN)
    )

    fun toFirestoreMap(
        actorUid: String,
        actorName: String,
        nowMs: Long,
        updatedAtValue: Any,
        createdAtValue: Any? = null
    ): Map<String, Any> {
        val map = linkedMapOf<String, Any>(
            "schoolId" to schoolId.trim().take(128),
            "bookId" to bookId.trim().take(128),
            "bookTitle" to bookTitle.trim().take(LibraryLimits.MAX_TITLE_LEN),
            "accessionNumber" to accessionNumber.trim().take(LibraryLimits.MAX_ACCESSION_LEN),
            "borrowerType" to borrowerType.wireValue,
            "borrowerId" to borrowerId.trim().take(128),
            "borrowerName" to borrowerName.trim().take(120),
            "issueDateIso" to issueDateIso.trim().take(10),
            "dueDateIso" to dueDateIso.trim().take(10),
            "renewCount" to renewCount.coerceIn(0, LibraryLimits.MAX_RENEWALS).toLong(),
            "status" to status.wireValue,
            "fineDuePaise" to fineDuePaise.coerceIn(0L, LibraryLimits.MAX_FINE_CAP_PAISE),
            "finePaidPaise" to finePaidPaise.coerceIn(0L, LibraryLimits.MAX_FINE_CAP_PAISE),
            "fineStatus" to fineStatus.wireValue,
            "fineReceiptId" to fineReceiptId.trim().take(128),
            "meta" to toMetaMap(actorUid, actorName),
            "updatedByUid" to actorUid,
            "updatedByName" to actorName.trim().ifBlank { "Staff" }.take(120),
            "clientEditedAtMs" to nowMs.coerceAtLeast(0L),
            "updatedAt" to updatedAtValue
        )
        if (createdAtValue != null) map["createdAt"] = createdAtValue
        return map
    }

    companion object {
        /**
         * Deterministic loan doc ID for idempotent double-tap prevention:
         * combines school + accession + borrower + issueDate + explicit nonce/attempt token.
         */
        fun makeIdempotentDocId(
            schoolId: String,
            accessionNumber: String,
            borrowerId: String,
            issueDateIso: String,
            issueSlotIndex: Int
        ): String {
            val raw = "$schoolId|${accessionNumber.trim().uppercase(Locale.US)}|$borrowerId|$issueDateIso|$issueSlotIndex"
            return "lloan_${StableDocId.sanitizeSegment(schoolId).take(18)}_${stableShortHash(raw)}"
        }

        fun fromMap(docId: String, raw: Map<String, Any?>?, hasPendingWrites: Boolean = false): LibraryLoanRecord? {
            if (raw == null) return null
            val bookId = (raw["bookId"] as? String)?.trim().orEmpty()
            val acc = (raw["accessionNumber"] as? String)?.trim().orEmpty()
            if (bookId.isEmpty() || acc.isEmpty()) return null
            val meta = (raw["meta"] as? Map<*, *>).orEmpty()
            fun metaStr(key: String): String =
                ((meta[key] as? String) ?: (raw[key] as? String))?.trim().orEmpty()
            fun metaLong(key: String): Long =
                ((meta[key] as? Number) ?: (raw[key] as? Number))?.toLong()?.coerceAtLeast(0L) ?: 0L
            return LibraryLoanRecord(
                id = docId,
                schoolId = (raw["schoolId"] as? String)?.trim().orEmpty(),
                bookId = bookId,
                bookTitle = (raw["bookTitle"] as? String)?.trim().orEmpty(),
                bookAuthor = metaStr("bookAuthor"),
                accessionNumber = acc,
                borrowerType = LibraryBorrowerType.fromRaw(raw["borrowerType"] as? String),
                borrowerId = (raw["borrowerId"] as? String)?.trim().orEmpty(),
                borrowerName = (raw["borrowerName"] as? String)?.trim().orEmpty(),
                borrowerClassName = metaStr("borrowerClassName"),
                borrowerSection = metaStr("borrowerSection"),
                borrowerAdmNo = metaStr("borrowerAdmNo"),
                issueDateIso = (raw["issueDateIso"] as? String)?.trim().orEmpty(),
                dueDateIso = (raw["dueDateIso"] as? String)?.trim().orEmpty(),
                renewCount = (raw["renewCount"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                status = LibraryLoanStatus.fromRaw(raw["status"] as? String),
                returnDateIso = metaStr("returnDateIso"),
                returnCondition = metaStr("returnCondition"),
                fineDuePaise = (raw["fineDuePaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                finePaidPaise = (raw["finePaidPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                fineStatus = LibraryFineStatus.fromRaw(raw["fineStatus"] as? String),
                fineReceiptId = (raw["fineReceiptId"] as? String)?.trim().orEmpty(),
                fineReceiptNumber = metaStr("fineReceiptNumber"),
                finePaidAtMs = metaLong("finePaidAtMs"),
                fineWaiveReason = metaStr("fineWaiveReason"),
                issuedByUid = metaStr("issuedByUid"),
                issuedByName = metaStr("issuedByName"),
                returnedByUid = metaStr("returnedByUid"),
                returnedByName = metaStr("returnedByName"),
                note = metaStr("note"),
                updatedByUid = (raw["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (raw["updatedByName"] as? String)?.trim().orEmpty(),
                clientEditedAtMs = (raw["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

/**
 * Firestore document: `organisations/{orgId}/librarySettings/{schoolId}`
 * Defaults are intentionally conservative: Fines OFF (`finesEnabled = false`, `lateFinePerDayPaise = 0L`),
 * student 7 days / max 2 books, staff 14 days / max 5 books, max 1 renewal, overdue renewal OFF.
 */
data class LibrarySettingsRecord(
    val schoolId: String = "",
    val accessionPrefix: String = "LIB-",
    val nextAccessionNumber: Int = 1,
    val studentLoanDays: Int = 7,
    val staffLoanDays: Int = 14,
    val studentMaxBooks: Int = 2,
    val staffMaxBooks: Int = 5,
    val maxRenewals: Int = 1,
    val allowRenewWhenOverdue: Boolean = false,
    val finesEnabled: Boolean = false,
    val lateFinePerDayPaise: Long = 0L,
    val fineGraceDays: Int = 0,
    val fineCapPerBookPaise: Long = 0L,
    val damagedChargeMode: LibraryChargeMode = LibraryChargeMode.PERCENT_OF_PRICE,
    val damagedChargePercent: Int = 50,
    val damagedFixedChargePaise: Long = 0L,
    val lostChargeMode: LibraryChargeMode = LibraryChargeMode.PERCENT_OF_PRICE,
    val lostChargePercent: Int = 100,
    val lostFixedChargePaise: Long = 0L,
    val roundingMode: FeeRoundingMode = FeeRoundingMode.NEAREST,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L
) {
    fun sanitized(targetSchoolId: String = schoolId): LibrarySettingsRecord = copy(
        schoolId = targetSchoolId.trim().take(128),
        accessionPrefix = accessionPrefix.trim().ifBlank { "LIB-" }.take(LibraryLimits.MAX_ACCESSION_PREFIX_LEN),
        nextAccessionNumber = nextAccessionNumber.coerceIn(1, 9_999_999),
        studentLoanDays = studentLoanDays.coerceIn(LibraryLimits.MIN_LOAN_DAYS, LibraryLimits.MAX_LOAN_DAYS),
        staffLoanDays = staffLoanDays.coerceIn(LibraryLimits.MIN_LOAN_DAYS, LibraryLimits.MAX_LOAN_DAYS),
        studentMaxBooks = studentMaxBooks.coerceIn(LibraryLimits.MIN_BORROW_LIMIT, LibraryLimits.MAX_BORROW_LIMIT),
        staffMaxBooks = staffMaxBooks.coerceIn(LibraryLimits.MIN_BORROW_LIMIT, LibraryLimits.MAX_BORROW_LIMIT),
        maxRenewals = maxRenewals.coerceIn(0, LibraryLimits.MAX_RENEWALS),
        lateFinePerDayPaise = lateFinePerDayPaise.coerceIn(0L, LibraryLimits.MAX_FINE_PER_DAY_PAISE),
        fineGraceDays = fineGraceDays.coerceIn(0, LibraryLimits.MAX_FINE_GRACE_DAYS),
        fineCapPerBookPaise = fineCapPerBookPaise.coerceIn(0L, LibraryLimits.MAX_FINE_CAP_PAISE),
        damagedChargePercent = damagedChargePercent.coerceIn(0, LibraryLimits.MAX_CHARGE_PERCENT),
        damagedFixedChargePaise = damagedFixedChargePaise.coerceIn(0L, LibraryLimits.MAX_FIXED_CHARGE_PAISE),
        lostChargePercent = lostChargePercent.coerceIn(0, LibraryLimits.MAX_CHARGE_PERCENT),
        lostFixedChargePaise = lostFixedChargePaise.coerceIn(0L, LibraryLimits.MAX_FIXED_CHARGE_PAISE)
    )

    fun toFirestoreMap(actorUid: String, actorName: String, nowMs: Long, updatedAtValue: Any): Map<String, Any> {
        val s = sanitized()
        val cfg = linkedMapOf<String, Any>(
            "accessionPrefix" to s.accessionPrefix,
            "nextAccessionNumber" to s.nextAccessionNumber.toLong(),
            "damagedChargeMode" to s.damagedChargeMode.wireValue,
            "damagedChargePercent" to s.damagedChargePercent.toLong(),
            "damagedFixedChargePaise" to s.damagedFixedChargePaise,
            "lostChargeMode" to s.lostChargeMode.wireValue,
            "lostChargePercent" to s.lostChargePercent.toLong(),
            "lostFixedChargePaise" to s.lostFixedChargePaise,
            "roundingMode" to s.roundingMode.wireValue
        )
        return linkedMapOf(
            "schoolId" to s.schoolId,
            "studentLoanDays" to s.studentLoanDays.toLong(),
            "staffLoanDays" to s.staffLoanDays.toLong(),
            "studentMaxBooks" to s.studentMaxBooks.toLong(),
            "staffMaxBooks" to s.staffMaxBooks.toLong(),
            "maxRenewals" to s.maxRenewals.toLong(),
            "allowRenewWhenOverdue" to s.allowRenewWhenOverdue,
            "finesEnabled" to s.finesEnabled,
            "lateFinePerDayPaise" to s.lateFinePerDayPaise,
            "fineGraceDays" to s.fineGraceDays.toLong(),
            "fineCapPerBookPaise" to s.fineCapPerBookPaise,
            "cfg" to cfg,
            "updatedByUid" to actorUid,
            "updatedByName" to actorName.trim().ifBlank { "Staff" }.take(120),
            "clientEditedAtMs" to nowMs.coerceAtLeast(0L),
            "updatedAt" to updatedAtValue
        )
    }

    companion object {
        fun fromMap(schoolId: String, raw: Map<String, Any?>?): LibrarySettingsRecord {
            if (raw == null) return LibrarySettingsRecord(schoolId = schoolId)
            val cfg = (raw["cfg"] as? Map<*, *>).orEmpty()
            fun cfgStr(key: String): String? = (cfg[key] as? String) ?: (raw[key] as? String)
            fun cfgNum(key: String): Number? = (cfg[key] as? Number) ?: (raw[key] as? Number)
            return LibrarySettingsRecord(
                schoolId = (raw["schoolId"] as? String)?.trim()?.ifBlank { schoolId } ?: schoolId,
                accessionPrefix = cfgStr("accessionPrefix")?.trim()?.ifBlank { "LIB-" } ?: "LIB-",
                nextAccessionNumber = cfgNum("nextAccessionNumber")?.toInt() ?: 1,
                studentLoanDays = (raw["studentLoanDays"] as? Number)?.toInt() ?: 7,
                staffLoanDays = (raw["staffLoanDays"] as? Number)?.toInt() ?: 14,
                studentMaxBooks = (raw["studentMaxBooks"] as? Number)?.toInt() ?: 2,
                staffMaxBooks = (raw["staffMaxBooks"] as? Number)?.toInt() ?: 5,
                maxRenewals = (raw["maxRenewals"] as? Number)?.toInt() ?: 1,
                allowRenewWhenOverdue = (raw["allowRenewWhenOverdue"] as? Boolean) ?: false,
                finesEnabled = (raw["finesEnabled"] as? Boolean) ?: false,
                lateFinePerDayPaise = (raw["lateFinePerDayPaise"] as? Number)?.toLong() ?: 0L,
                fineGraceDays = (raw["fineGraceDays"] as? Number)?.toInt() ?: 0,
                fineCapPerBookPaise = (raw["fineCapPerBookPaise"] as? Number)?.toLong() ?: 0L,
                damagedChargeMode = LibraryChargeMode.fromRaw(cfgStr("damagedChargeMode")),
                damagedChargePercent = cfgNum("damagedChargePercent")?.toInt() ?: 50,
                damagedFixedChargePaise = cfgNum("damagedFixedChargePaise")?.toLong() ?: 0L,
                lostChargeMode = LibraryChargeMode.fromRaw(cfgStr("lostChargeMode")),
                lostChargePercent = cfgNum("lostChargePercent")?.toInt() ?: 100,
                lostFixedChargePaise = cfgNum("lostFixedChargePaise")?.toLong() ?: 0L,
                roundingMode = FeeRoundingMode.fromWire(cfgStr("roundingMode")),
                updatedByUid = (raw["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (raw["updatedByName"] as? String)?.trim().orEmpty(),
                clientEditedAtMs = (raw["clientEditedAtMs"] as? Number)?.toLong() ?: 0L
            ).sanitized(schoolId)
        }
    }
}

// =============================================================================
// IST DATE ENGINE (INJECTABLE CLOCK)
// =============================================================================

object LibraryDateEngine {
    val IST_TZ: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val ISO_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun todayIsoIst(nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(IST_TZ, Locale.US).apply { timeInMillis = nowMs }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun isValidIsoDate(dateIso: String): Boolean = parseEpochDay(dateIso) != null

    fun parseEpochDay(dateIso: String): Long? {
        val trimmed = dateIso.trim()
        if (!ISO_REGEX.matches(trimmed)) return null
        val parts = trimmed.split('-')
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        val cal = Calendar.getInstance(IST_TZ, Locale.US).apply {
            isLenient = false
            clear()
            set(y, m - 1, d, 0, 0, 0)
        }
        return try {
            if (cal.get(Calendar.YEAR) != y || cal.get(Calendar.MONTH) != m - 1 || cal.get(Calendar.DAY_OF_MONTH) != d) {
                null
            } else {
                // Convert local civil date to proleptic Gregorian epoch day cleanly via Howard Hinnant formula
                civilToEpochDay(y, m, d)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun addDaysIso(dateIso: String, days: Int): String {
        val base = parseEpochDay(dateIso) ?: return dateIso.trim()
        return epochDayToIso(base + days.toLong())
    }

    fun daysBetweenIso(fromIso: String, toIso: String): Int {
        val a = parseEpochDay(fromIso) ?: return 0
        val b = parseEpochDay(toIso) ?: return 0
        return (b - a).toInt()
    }

    fun overdueDays(dueDateIso: String, asOfDateIso: String): Int =
        daysBetweenIso(dueDateIso, asOfDateIso).coerceAtLeast(0)

    private fun civilToEpochDay(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = if (y >= 0L) y / 400L else (y - 399L) / 400L
        val yoe = y - era * 400L
        val mp = month.toLong() + if (month > 2) -3L else 9L
        val doy = (153L * mp + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    private fun epochDayToIso(z: Long): String {
        val zz = z + 719468L
        val era = (if (zz >= 0L) zz else zz - 146096L) / 146097L
        val doe = zz - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + if (mp < 10L) 3L else -9L
        val finalY = y + if (m <= 2L) 1L else 0L
        return String.format(Locale.US, "%04d-%02d-%02d", finalY, m, d)
    }
}

// =============================================================================
// ACCESSION NUMBER & DUPLICATE WARNING ENGINE
// =============================================================================

data class LibraryDuplicateWarning(
    val existingBookId: String,
    val existingTitle: String,
    val existingAuthor: String,
    val existingIsbn: String,
    val matchedByIsbn: Boolean
)

object LibraryAccessionEngine {

    fun normalizeAccession(raw: String): String =
        raw.trim().uppercase(Locale.US).replace(Regex("\\s+"), "-")

    fun normalizeIsbn(raw: String): String =
        raw.filter { it.isLetterOrDigit() }.uppercase(Locale.US)

    fun normalizeTextKey(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

    /**
     * Collects EVERY accession number ever used across active/archived books AND historical loans
     * so accession numbers are unique per school and NEVER reused.
     */
    fun collectAllUsedAccessions(
        books: List<LibraryBookRecord>,
        loans: List<LibraryLoanRecord> = emptyList()
    ): Set<String> {
        val used = HashSet<String>()
        books.forEach { b ->
            b.copies.forEach { c ->
                val norm = normalizeAccession(c.accessionNumber)
                if (norm.isNotEmpty()) used.add(norm)
            }
        }
        loans.forEach { l ->
            val norm = normalizeAccession(l.accessionNumber)
            if (norm.isNotEmpty()) used.add(norm)
        }
        return used
    }

    /**
     * Generates [count] unique accession numbers starting from [startNumber], skipping any
     * accession number already in [usedNormalizedAccessions]. Returns `(generatedList, nextNumberAfter)`.
     */
    fun generateUniqueAccessions(
        prefix: String,
        startNumber: Int,
        count: Int,
        usedNormalizedAccessions: Set<String>
    ): Pair<List<String>, Int> {
        val cleanPrefix = prefix.trim().ifBlank { "LIB-" }.take(LibraryLimits.MAX_ACCESSION_PREFIX_LEN)
        val out = mutableListOf<String>()
        val seen = HashSet(usedNormalizedAccessions)
        var seq = startNumber.coerceAtLeast(1)
        var guard = 0
        while (out.size < count.coerceIn(0, LibraryLimits.MAX_COPIES_PER_BOOK_DOC) && guard < 10_000) {
            val candidate = "$cleanPrefix${seq.toString().padStart(4, '0')}"
            val norm = normalizeAccession(candidate)
            seq++
            guard++
            if (norm !in seen) {
                seen.add(norm)
                out.add(candidate)
            }
        }
        return out to seq
    }

    fun validateAccessionList(
        accessions: List<String>,
        otherBooksUsedAccessions: Set<String>
    ): String? {
        if (accessions.isEmpty()) return "At least 1 physical copy with an accession number is required."
        if (accessions.size > LibraryLimits.MAX_COPIES_PER_BOOK_DOC) {
            return "Maximum ${LibraryLimits.MAX_COPIES_PER_BOOK_DOC} copies per book entry. Add additional copies as a Volume 2 entry."
        }
        val localSeen = HashSet<String>()
        for (raw in accessions) {
            val norm = normalizeAccession(raw)
            if (norm.isEmpty()) return "Accession number cannot be blank."
            if (norm.length > LibraryLimits.MAX_ACCESSION_LEN) return "Accession number '$raw' exceeds ${LibraryLimits.MAX_ACCESSION_LEN} characters."
            if (!localSeen.add(norm)) return "Duplicate accession number '$raw' within this book."
            if (norm in otherBooksUsedAccessions) return "Accession number '$raw' is already used in this school (accession numbers are never reused)."
        }
        return null
    }

    fun findDuplicateWarnings(
        title: String,
        author: String,
        isbn: String,
        existingBooks: List<LibraryBookRecord>,
        ignoreBookId: String = ""
    ): List<LibraryDuplicateWarning> {
        val normIsbn = normalizeIsbn(isbn)
        val normTitle = normalizeTextKey(title)
        val normAuthor = normalizeTextKey(author)
        if (normIsbn.isEmpty() && normTitle.isEmpty()) return emptyList()

        return existingBooks.mapNotNull { b ->
            if (ignoreBookId.isNotBlank() && b.id == ignoreBookId) return@mapNotNull null
            val isbnMatch = normIsbn.length >= 8 && normalizeIsbn(b.isbn) == normIsbn
            val titleAuthorMatch = normTitle.isNotEmpty() &&
                normalizeTextKey(b.title) == normTitle &&
                (normAuthor.isEmpty() || normalizeTextKey(b.author) == normAuthor)
            if (isbnMatch || titleAuthorMatch) {
                LibraryDuplicateWarning(
                    existingBookId = b.id,
                    existingTitle = b.title,
                    existingAuthor = b.author,
                    existingIsbn = b.isbn,
                    matchedByIsbn = isbnMatch
                )
            } else null
        }
    }
}

// =============================================================================
// CIRCULATION, FINE, CLEARANCE & REPORTS ENGINE
// =============================================================================

data class LibraryActionCheck(
    val allowed: Boolean,
    val errorEn: String = "",
    val errorHi: String = ""
)

data class LibraryFineBreakdown(
    val overdueDays: Int,
    val billableLateDays: Int,
    val lateFineRawPaise: Long,
    val lateFineAfterCapPaise: Long,
    val conditionChargePaise: Long,
    val totalRawPaise: Long,
    val finalRoundedPaise: Long
) {
    val finalWholeRupees: Int get() = (finalRoundedPaise / 100L).toInt()
}

data class LibraryHubSummary(
    val totalTitles: Int,
    val activeTitles: Int,
    val totalCopies: Int,
    val availableCopies: Int,
    val issuedCount: Int,
    val overdueCount: Int,
    val lostOrDamagedCopies: Int,
    val pendingFineLoansCount: Int,
    val totalPendingFinePaise: Long
)

data class LibraryOverdueItem(
    val loan: LibraryLoanRecord,
    val overdueDays: Int,
    val estimatedFinePaise: Long
)

data class LibraryBookReportRow(
    val book: LibraryBookRecord,
    val issueCount: Int,
    val activeIssuedCount: Int,
    val lostOrDamagedCount: Int
)

data class LibraryReportsSnapshot(
    val mostBorrowed: List<LibraryBookReportRow>,
    val neverBorrowed: List<LibraryBookReportRow>,
    val overdue: List<LibraryOverdueItem>,
    val lostOrDamagedBooks: List<LibraryBookReportRow>,
    val lostOrDamagedLoans: List<LibraryLoanRecord>
)

data class StudentLibraryClearanceSummary(
    val studentDocId: String,
    val heldLoans: List<LibraryLoanRecord>,
    val pendingFineLoans: List<LibraryLoanRecord>,
    val totalPendingFinePaise: Long
) {
    val hasWarning: Boolean get() = heldLoans.isNotEmpty() || totalPendingFinePaise > 0L
    val heldCount: Int get() = heldLoans.size
}

object LibraryMoneyFormat {
    fun formatPaise(paise: Long): String {
        val safe = paise.coerceAtLeast(0L)
        val rs = safe / 100L
        val rem = safe % 100L
        return if (rem == 0L) "₹$rs" else "₹$rs.${rem.toString().padStart(2, '0')}"
    }

    /** Exact string parser with zero Double/Float drift. */
    fun parseRupeesToPaise(input: String): Long? {
        val clean = input.trim().replace("₹", "").replace(",", "").trim()
        if (clean.isEmpty()) return 0L
        if (clean.startsWith("-")) return null
        val parts = clean.split('.')
        if (parts.size > 2) return null
        val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        val frac = if (parts.size == 2) {
            val rawFrac = parts[1]
            if (rawFrac.any { !it.isDigit() }) return null
            when (rawFrac.length) {
                0 -> 0L
                1 -> (rawFrac[0] - '0').toLong() * 10L
                else -> rawFrac.take(2).toLongOrNull() ?: return null
            }
        } else 0L
        if (whole > 1_000_000L) return null
        return whole * 100L + frac
    }
}

object LibraryPolicyEngine {

    fun isStudentEligibleToBorrow(student: StudentEntity): Boolean {
        val st = student.status.trim().uppercase(Locale.US)
        return st.isEmpty() || st == "ACTIVE"
    }

    fun isStudentStatusEligible(rawStatus: String?): Boolean {
        val st = rawStatus?.trim()?.uppercase(Locale.US).orEmpty()
        return st.isEmpty() || st == "ACTIVE"
    }

    fun computeDueDateIso(
        issueDateIso: String,
        borrowerType: LibraryBorrowerType,
        settings: LibrarySettingsRecord
    ): String {
        val s = settings.sanitized()
        val days = when (borrowerType) {
            LibraryBorrowerType.STUDENT -> s.studentLoanDays
            LibraryBorrowerType.STAFF -> s.staffLoanDays
        }
        return LibraryDateEngine.addDaysIso(issueDateIso, days)
    }

    fun maxBooksFor(borrowerType: LibraryBorrowerType, settings: LibrarySettingsRecord): Int {
        val s = settings.sanitized()
        return when (borrowerType) {
            LibraryBorrowerType.STUDENT -> s.studentMaxBooks
            LibraryBorrowerType.STAFF -> s.staffMaxBooks
        }
    }

    fun validateIssue(
        book: LibraryBookRecord?,
        accessionNumber: String,
        borrowerType: LibraryBorrowerType,
        borrowerId: String,
        studentStatus: String?,
        existingSchoolLoans: List<LibraryLoanRecord>,
        settings: LibrarySettingsRecord,
        lineageBorrowerIds: Set<String> = emptySet()
    ): LibraryActionCheck {
        if (book == null) {
            return LibraryActionCheck(false, "Book not found in catalog.", "पुस्तक सूची में नहीं मिली।")
        }
        if (book.archived) {
            return LibraryActionCheck(false, "This book is archived and cannot be issued.", "यह पुस्तक संग्रहीत है, इसे जारी नहीं किया जा सकता।")
        }
        val normAcc = LibraryAccessionEngine.normalizeAccession(accessionNumber)
        val copy = book.copies.firstOrNull { LibraryAccessionEngine.normalizeAccession(it.accessionNumber) == normAcc }
            ?: return LibraryActionCheck(false, "Accession number '$accessionNumber' not found.", "परिग्रहण संख्या '$accessionNumber' नहीं मिली।")

        if (copy.archived) {
            return LibraryActionCheck(false, "This copy is archived.", "यह प्रति संग्रहीत है।")
        }
        val alreadyLockedInBook = book.activeLoanByAccession.keys.any {
            LibraryAccessionEngine.normalizeAccession(it) == normAcc
        }
        val alreadyOpenLoan = existingSchoolLoans.any {
            it.isOpen && LibraryAccessionEngine.normalizeAccession(it.accessionNumber) == normAcc
        }
        if (copy.status != LibraryCopyStatus.AVAILABLE || copy.currentLoanId.isNotBlank() || alreadyLockedInBook || alreadyOpenLoan) {
            return LibraryActionCheck(
                false,
                "Copy '$accessionNumber' is not available (${copy.status.labelEn}). A copy cannot be issued twice.",
                "प्रति '$accessionNumber' उपलब्ध नहीं है (${copy.status.labelHi})। एक प्रति दो बार जारी नहीं की जा सकती।"
            )
        }
        if (borrowerId.isBlank()) {
            return LibraryActionCheck(false, "Please select a borrower.", "कृपया उधारकर्ता चुनें।")
        }
        if (borrowerType == LibraryBorrowerType.STUDENT && !isStudentStatusEligible(studentStatus)) {
            return LibraryActionCheck(
                false,
                "LEFT or archived students cannot borrow library books.",
                "विद्यालय छोड़ चुके (LEFT) या संग्रहीत छात्र पुस्तक उधार नहीं ले सकते।"
            )
        }
        val matchIds = if (borrowerType == LibraryBorrowerType.STUDENT && lineageBorrowerIds.isNotEmpty()) {
            lineageBorrowerIds + borrowerId
        } else {
            setOf(borrowerId)
        }
        val activeBorrowerLoans = existingSchoolLoans.count {
            it.isOpen && it.borrowerType == borrowerType && it.borrowerId in matchIds
        }
        val limit = maxBooksFor(borrowerType, settings)
        if (activeBorrowerLoans >= limit) {
            return LibraryActionCheck(
                false,
                "Borrowing limit reached ($activeBorrowerLoans / $limit books already held).",
                "पुस्तक सीमा पूरी हो चुकी है ($activeBorrowerLoans / $limit पुस्तकें पहले से जारी हैं)।"
            )
        }
        return LibraryActionCheck(true)
    }

    fun validateRenew(
        loan: LibraryLoanRecord,
        todayIso: String,
        settings: LibrarySettingsRecord
    ): LibraryActionCheck {
        val s = settings.sanitized()
        if (!loan.isOpen) {
            return LibraryActionCheck(false, "Only open loans can be renewed.", "केवल जारी पुस्तकों का नवीनीकरण हो सकता है।")
        }
        if (loan.renewCount >= s.maxRenewals) {
            return LibraryActionCheck(
                false,
                "Maximum renewals reached (${loan.renewCount} / ${s.maxRenewals}).",
                "अधिकतम नवीनीकरण पूरे हो चुके हैं (${loan.renewCount} / ${s.maxRenewals})।"
            )
        }
        val overdue = LibraryDateEngine.overdueDays(loan.dueDateIso, todayIso)
        if (overdue > 0 && !s.allowRenewWhenOverdue) {
            return LibraryActionCheck(
                false,
                "Overdue books ($overdue day(s) late) cannot be renewed under current library settings.",
                "अतिदेय पुस्तक ($overdue दिन विलंब) का नवीनीकरण वर्तमान नियमों में बंद है।"
            )
        }
        return LibraryActionCheck(true)
    }

    /**
     * Computes new due date on renewal: extends from `max(currentDueDate, todayIso)` by school loan days.
     */
    fun computeRenewedDueDateIso(
        loan: LibraryLoanRecord,
        todayIso: String,
        settings: LibrarySettingsRecord
    ): String {
        val dueDay = LibraryDateEngine.parseEpochDay(loan.dueDateIso)
        val todayDay = LibraryDateEngine.parseEpochDay(todayIso)
        val baseIso = if (dueDay != null && todayDay != null && todayDay > dueDay) todayIso else loan.dueDateIso
        return computeDueDateIso(baseIso, loan.borrowerType, settings)
    }

    /**
     * Pure integer Long PAISE fine calculator. Never negative. Zero Double/Float arithmetic.
     * Uses `FeePolicyConfig.roundPaiseToWholeRupeePaise` so fine rounding matches Fee Policy identically.
     */
    fun calculateReturnFine(
        loan: LibraryLoanRecord,
        bookPricePaise: Long,
        returnDateIso: String,
        returnCondition: LibraryReturnCondition,
        settings: LibrarySettingsRecord
    ): LibraryFineBreakdown {
        val s = settings.sanitized()
        val overdue = LibraryDateEngine.overdueDays(loan.dueDateIso, returnDateIso)
        val billableDays = (overdue - s.fineGraceDays).coerceAtLeast(0)

        if (!s.finesEnabled) {
            return LibraryFineBreakdown(
                overdueDays = overdue,
                billableLateDays = billableDays,
                lateFineRawPaise = 0L,
                lateFineAfterCapPaise = 0L,
                conditionChargePaise = 0L,
                totalRawPaise = 0L,
                finalRoundedPaise = 0L
            )
        }

        val lateRaw = if (s.lateFinePerDayPaise > 0L && billableDays > 0) {
            billableDays.toLong() * s.lateFinePerDayPaise
        } else 0L
        val lateCapped = if (s.fineCapPerBookPaise > 0L) {
            minOf(lateRaw, s.fineCapPerBookPaise)
        } else lateRaw

        val safeBookPrice = bookPricePaise.coerceIn(0L, LibraryLimits.MAX_PRICE_PAISE)
        val conditionCharge = when (returnCondition) {
            LibraryReturnCondition.GOOD -> 0L
            LibraryReturnCondition.DAMAGED -> when (s.damagedChargeMode) {
                LibraryChargeMode.PERCENT_OF_PRICE ->
                    (safeBookPrice * s.damagedChargePercent.toLong() + 50L) / 100L
                LibraryChargeMode.FIXED_PAISE -> s.damagedFixedChargePaise
            }
            LibraryReturnCondition.LOST -> when (s.lostChargeMode) {
                LibraryChargeMode.PERCENT_OF_PRICE ->
                    (safeBookPrice * s.lostChargePercent.toLong() + 50L) / 100L
                LibraryChargeMode.FIXED_PAISE -> s.lostFixedChargePaise
            }
        }.coerceAtLeast(0L)

        val totalRaw = (lateCapped + conditionCharge).coerceIn(0L, LibraryLimits.MAX_FINE_CAP_PAISE)
        val rounded = FeePolicyConfig.roundPaiseToWholeRupeePaise(totalRaw, s.roundingMode)
            .coerceIn(0L, LibraryLimits.MAX_FINE_CAP_PAISE)

        return LibraryFineBreakdown(
            overdueDays = overdue,
            billableLateDays = billableDays,
            lateFineRawPaise = lateRaw,
            lateFineAfterCapPaise = lateCapped,
            conditionChargePaise = conditionCharge,
            totalRawPaise = totalRaw,
            finalRoundedPaise = rounded
        )
    }

    fun computeHubSummary(
        books: List<LibraryBookRecord>,
        loans: List<LibraryLoanRecord>,
        todayIso: String
    ): LibraryHubSummary {
        val activeBooks = books.filter { !it.archived }
        val openLoans = loans.filter { it.isOpen }
        val overdueCount = openLoans.count { LibraryDateEngine.overdueDays(it.dueDateIso, todayIso) > 0 }
        val pendingFines = loans.filter { it.hasPendingFine }
        return LibraryHubSummary(
            totalTitles = books.size,
            activeTitles = activeBooks.size,
            totalCopies = activeBooks.sumOf { it.totalCopiesCount },
            availableCopies = activeBooks.sumOf { it.availableCopiesCount },
            issuedCount = openLoans.size,
            overdueCount = overdueCount,
            lostOrDamagedCopies = books.sumOf { it.lostOrDamagedCount },
            pendingFineLoansCount = pendingFines.size,
            totalPendingFinePaise = pendingFines.sumOf { it.fineDuePaise }
        )
    }

    fun computeOverdueList(
        loans: List<LibraryLoanRecord>,
        booksById: Map<String, LibraryBookRecord>,
        settings: LibrarySettingsRecord,
        todayIso: String,
        classFilter: String = "",
        borrowerTypeFilter: LibraryBorrowerType? = null,
        searchQuery: String = "",
        teacherAllowedClasses: Set<String>? = null
    ): List<LibraryOverdueItem> {
        val q = searchQuery.trim().lowercase(Locale.US)
        val normClassFilter = classFilter.trim().lowercase(Locale.US)
        val allowedNorm = teacherAllowedClasses?.map { it.trim().lowercase(Locale.US) }?.toSet()

        return loans.asSequence()
            .filter { it.isOpen }
            .mapNotNull { loan ->
                val overdue = LibraryDateEngine.overdueDays(loan.dueDateIso, todayIso)
                if (overdue <= 0) return@mapNotNull null
                if (allowedNorm != null) {
                    if (loan.borrowerType != LibraryBorrowerType.STUDENT) return@mapNotNull null
                    if (loan.borrowerClassName.trim().lowercase(Locale.US) !in allowedNorm) return@mapNotNull null
                }
                if (borrowerTypeFilter != null && loan.borrowerType != borrowerTypeFilter) return@mapNotNull null
                if (normClassFilter.isNotEmpty() && loan.borrowerClassName.trim().lowercase(Locale.US) != normClassFilter) {
                    return@mapNotNull null
                }
                if (q.isNotEmpty()) {
                    val matches = loan.borrowerName.lowercase(Locale.US).contains(q) ||
                        loan.bookTitle.lowercase(Locale.US).contains(q) ||
                        loan.accessionNumber.lowercase(Locale.US).contains(q) ||
                        loan.borrowerAdmNo.lowercase(Locale.US).contains(q)
                    if (!matches) return@mapNotNull null
                }
                val bookPrice = booksById[loan.bookId]?.pricePaise ?: 0L
                val estFine = calculateReturnFine(
                    loan = loan,
                    bookPricePaise = bookPrice,
                    returnDateIso = todayIso,
                    returnCondition = LibraryReturnCondition.GOOD,
                    settings = settings
                ).finalRoundedPaise
                LibraryOverdueItem(loan = loan, overdueDays = overdue, estimatedFinePaise = estFine)
            }
            .sortedWith(compareByDescending<LibraryOverdueItem> { it.overdueDays }.thenBy { it.loan.borrowerName.lowercase(Locale.US) })
            .toList()
    }

    fun computeReports(
        books: List<LibraryBookRecord>,
        loans: List<LibraryLoanRecord>,
        settings: LibrarySettingsRecord,
        todayIso: String
    ): LibraryReportsSnapshot {
        val loansByBookId = loans.groupBy { it.bookId }
        val booksById = books.associateBy { it.id }

        val rows = books.map { b ->
            val bookLoans = loansByBookId[b.id].orEmpty()
            val count = maxOf(b.totalIssuesCount, bookLoans.size)
            LibraryBookReportRow(
                book = b,
                issueCount = count,
                activeIssuedCount = bookLoans.count { it.isOpen },
                lostOrDamagedCount = b.lostOrDamagedCount
            )
        }
        val mostBorrowed = rows.filter { it.issueCount > 0 }
            .sortedWith(compareByDescending<LibraryBookReportRow> { it.issueCount }.thenBy { it.book.title.lowercase(Locale.US) })
        val neverBorrowed = rows.filter { !it.book.archived && it.issueCount == 0 }
            .sortedBy { it.book.title.lowercase(Locale.US) }
        val lostOrDamagedBooks = rows.filter { it.lostOrDamagedCount > 0 }
            .sortedByDescending { it.lostOrDamagedCount }
        val lostOrDamagedLoans = loans.filter {
            it.status == LibraryLoanStatus.DAMAGED || it.status == LibraryLoanStatus.LOST
        }.sortedByDescending { it.returnDateIso.ifBlank { it.issueDateIso } }

        val overdue = computeOverdueList(
            loans = loans,
            booksById = booksById,
            settings = settings,
            todayIso = todayIso
        )

        return LibraryReportsSnapshot(
            mostBorrowed = mostBorrowed,
            neverBorrowed = neverBorrowed,
            overdue = overdue,
            lostOrDamagedBooks = lostOrDamagedBooks,
            lostOrDamagedLoans = lostOrDamagedLoans
        )
    }

    /**
     * M7 TC / Leaving non-blocking clearance helper:
     * returns open books held + any pending library fines for one student.
     */
    fun computeStudentClearance(
        studentDocId: String,
        loans: List<LibraryLoanRecord>
    ): StudentLibraryClearanceSummary {
        if (studentDocId.isBlank()) {
            return StudentLibraryClearanceSummary("", emptyList(), emptyList(), 0L)
        }
        return computeStudentClearanceForLineage(
            studentDocIds = setOf(studentDocId),
            loans = loans,
            primaryStudentDocId = studentDocId
        )
    }

    /**
     * D6-2 Q9: Resolves open books and pending fines across a student's promoted lineage IDs
     * without duplicating `libraryLoans` documents across sessions.
     */
    fun computeStudentClearanceForLineage(
        studentDocIds: Set<String>,
        loans: List<LibraryLoanRecord>,
        primaryStudentDocId: String = studentDocIds.firstOrNull().orEmpty()
    ): StudentLibraryClearanceSummary {
        val cleanIds = studentDocIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (cleanIds.isEmpty()) {
            return StudentLibraryClearanceSummary("", emptyList(), emptyList(), 0L)
        }
        val studentLoans = loans.filter {
            it.borrowerType == LibraryBorrowerType.STUDENT && it.borrowerId.trim() in cleanIds
        }.distinctBy { it.id.ifBlank { "${it.borrowerId}|${it.accessionNumber}|${it.issueDateIso}" } }
        val held = studentLoans.filter { it.isOpen }
        val pendingFines = studentLoans.filter { it.hasPendingFine }
        return StudentLibraryClearanceSummary(
            studentDocId = primaryStudentDocId.ifBlank { cleanIds.first() },
            heldLoans = held,
            pendingFineLoans = pendingFines,
            totalPendingFinePaise = pendingFines.sumOf { it.fineDuePaise }
        )
    }

    fun buildOverdueReminderText(
        schoolName: String,
        item: LibraryOverdueItem,
        isHindi: Boolean
    ): String {
        val loan = item.loan
        val school = schoolName.ifBlank { "School Library" }
        val finePartEn = if (item.estimatedFinePaise > 0L) {
            " Estimated late fine: ${LibraryMoneyFormat.formatPaise(item.estimatedFinePaise)}."
        } else ""
        val finePartHi = if (item.estimatedFinePaise > 0L) {
            " अनुमानित विलंब शुल्क: ${LibraryMoneyFormat.formatPaise(item.estimatedFinePaise)}।"
        } else ""
        return if (isHindi) {
            "नमस्ते ${loan.borrowerName}, $school पुस्तकालय की पुस्तक \"${loan.bookTitle}\" (${loan.accessionNumber}) की वापसी तिथि ${loan.dueDateIso} थी (${item.overdueDays} दिन विलंब)।$finePartHi कृपया पुस्तक शीघ्र लौटाएँ।"
        } else {
            "Hello ${loan.borrowerName}, library book \"${loan.bookTitle}\" (${loan.accessionNumber}) from $school was due on ${loan.dueDateIso} (${item.overdueDays} day(s) overdue).$finePartEn Please return it soon."
        }
    }
}

// =============================================================================
// ROLE & PERMISSION EVALUATOR (USES EXISTING ROLE/PERMISSION SYSTEM)
// =============================================================================

object LibraryAccessEvaluator {
    /**
     * Full Library management (Add/Edit/Archive books, CSV import, Issue/Return/Renew, Settings):
     * - Owner
     * - Principal / Manager (`settings: edit`)
     * - Office Operator / Librarian / Custom Role with `stock: edit` (non-Teacher)
     */
    fun canManageLibrary(member: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        val m = member!!
        if (m.role == OrgRole.OWNER) return true
        if (!OrgAccessEvaluator.canAccessSchool(m, schoolDocId)) return false
        if (OrgAccessEvaluator.canEditModule(m, AppModule.SETTINGS)) return true
        return m.role != OrgRole.TEACHER && OrgAccessEvaluator.canEditModule(m, AppModule.STOCK)
    }

    /**
     * Read-only Library view:
     * - Managers above
     * - Teachers (read-only catalogue + own-class overdue)
     * - Staff with `stock`, `students`, `fees`, or `settings` view/edit (e.g., Fee Clerk, View-only)
     */
    fun canViewLibrary(member: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        val m = member!!
        if (m.role == OrgRole.OWNER) return true
        if (!OrgAccessEvaluator.canAccessSchool(m, schoolDocId)) return false
        if (m.role == OrgRole.TEACHER) return true
        return OrgAccessEvaluator.canViewModule(m, AppModule.STOCK) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.STUDENTS) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.FEES) ||
            OrgAccessEvaluator.canViewModule(m, AppModule.SETTINGS)
    }

    /**
     * Collecting student library fines directly via the existing `feeReceipts` + CashBook flow:
     * requires Owner or non-Teacher with `fees: edit` (matches `firestore.rules` `match /feeReceipts`).
     */
    fun canCollectFineToCashBook(member: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (!OrgAccessEvaluator.isActive(member)) return false
        val m = member!!
        if (m.role == OrgRole.OWNER) return true
        if (!OrgAccessEvaluator.canAccessSchool(m, schoolDocId)) return false
        return m.role != OrgRole.TEACHER && OrgAccessEvaluator.canEditModule(m, AppModule.FEES)
    }

    fun isTeacherOnlyScope(member: MemberAccessProfile?): Boolean =
        OrgAccessEvaluator.isActive(member) && member!!.role == OrgRole.TEACHER

    /**
     * Resolves a Teacher's assigned/class-teacher classes in [schoolDocId] so Overdue reminders
     * are automatically scoped to their own classes when read-only.
     */
    fun teacherAllowedClasses(
        member: MemberAccessProfile?,
        teacherScope: TeacherAccessScope?,
        schoolDocId: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        allSchoolClasses: List<String> = emptyList()
    ): Set<String>? {
        if (!isTeacherOnlyScope(member) || canManageLibrary(member, schoolDocId)) return null
        val assignedClasses = TeacherWorkloadAccessEvaluator
            .assignedSubjectTuplesForTeacher(member, teacherScope, schoolDocId)
            .map { it.first }
            .filter { it.isNotBlank() }
            .distinct()
        val candidateClasses = if (allSchoolClasses.isNotEmpty()) allSchoolClasses else assignedClasses
        val marksClasses = TeacherWorkloadAccessEvaluator.allowedClassesForMarks(
            member = member,
            teacherScope = teacherScope,
            schoolDocId = schoolDocId,
            allSchoolClasses = candidateClasses,
            aliasSet = aliasSet
        )
        val ctClasses = TeacherWorkloadAccessEvaluator.classTeacherSectionsForSchool(teacherScope, schoolDocId)
            .map { it.first }
            .filter { it.isNotBlank() }
        return (marksClasses + ctClasses).toSet()
    }
}

// =============================================================================
// BULK CSV IMPORT & FORMULA-SAFE CSV EXPORT ENGINE
// =============================================================================

data class LibraryCsvRowIssue(
    val rowNumber: Int,
    val message: String
)

data class LibraryCsvImportPreview(
    val booksToUpsert: List<LibraryBookRecord>,
    val addedCopiesCount: Int,
    val skippedExistingAccessionsCount: Int,
    val overflowSplitBooksCount: Int,
    val nextAccessionNumberAfter: Int,
    val errors: List<LibraryCsvRowIssue>
) {
    val hasValidRows: Boolean get() = booksToUpsert.isNotEmpty()
}

object LibraryCsvEngine {

    /**
     * RFC-4180 compliant CSV parser:
     * - Strips UTF-8 BOM (`\uFEFF`)
     * - Supports Hindi Devanagari & Unicode
     * - Supports quoted commas, escaped double-quotes (`""`), CRLF/LF, and skips blank lines
     */
    fun parseCsvRows(rawCsv: String): List<List<String>> {
        val cleaned = rawCsv.removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = cleaned.length
        while (i < n) {
            val ch = cleaned[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && cleaned[i + 1] == '"') {
                        cell.append('"')
                        i += 2
                    } else {
                        inQuotes = false
                        i++
                    }
                } else {
                    cell.append(ch)
                    i++
                }
            } else {
                when (ch) {
                    '"' -> {
                        inQuotes = true
                        i++
                    }
                    ',' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        i++
                    }
                    '\r' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                        currentRow.clear()
                        if (i + 1 < n && cleaned[i + 1] == '\n') i += 2 else i++
                    }
                    '\n' -> {
                        currentRow.add(cell.toString().trim())
                        cell.setLength(0)
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                        currentRow.clear()
                        i++
                    }
                    else -> {
                        cell.append(ch)
                        i++
                    }
                }
            }
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
        }
        return rows
    }

    /**
     * Parses a Library Catalog CSV into idempotent book upserts:
     * - Re-import by `accession_number` is strictly idempotent: existing accession numbers are
     *   preserved (never duplicated, never overwriting ISSUED state).
     * - Groups multiple copy rows with the same `(title, author, isbn)` into one book doc up to
     *   [LibraryLimits.MAX_COPIES_PER_BOOK_DOC] (50) copies; automatically splits >50 copies into
     *   continuation volume docs so Firestore size limits are never violated.
     */
    fun parseCatalogCsv(
        rawCsv: String,
        schoolId: String,
        existingBooks: List<LibraryBookRecord>,
        existingLoans: List<LibraryLoanRecord>,
        settings: LibrarySettingsRecord,
        todayIso: String
    ): LibraryCsvImportPreview {
        val rows = parseCsvRows(rawCsv)
        if (rows.isEmpty()) {
            return LibraryCsvImportPreview(
                booksToUpsert = emptyList(),
                addedCopiesCount = 0,
                skippedExistingAccessionsCount = 0,
                overflowSplitBooksCount = 0,
                nextAccessionNumberAfter = settings.nextAccessionNumber,
                errors = listOf(LibraryCsvRowIssue(1, "CSV file is empty."))
            )
        }

        val header = rows.first().map { normalizeHeader(it) }
        val colTitle = header.indexOfFirst { it in setOf("title", "book_title", "bookname", "book_name", "name") }
        val colAuthor = header.indexOfFirst { it in setOf("author", "author_name", "writer") }
        val colAccession = header.indexOfFirst { it in setOf("accession_number", "accession", "accession_no", "acc_no", "copy_code") }
        val colPublisher = header.indexOfFirst { it in setOf("publisher", "publication") }
        val colEdition = header.indexOfFirst { it in setOf("edition") }
        val colIsbn = header.indexOfFirst { it in setOf("isbn", "isbn_13", "isbn_10") }
        val colLanguage = header.indexOfFirst { it in setOf("language", "medium") }
        val colCategory = header.indexOfFirst { it in setOf("category", "subject_category", "subject", "genre") }
        val colShelf = header.indexOfFirst { it in setOf("shelf_location", "shelf", "rack", "location") }
        val colPrice = header.indexOfFirst { it in setOf("price_rupees", "price", "mrp", "cost_rupees") }
        val colCopies = header.indexOfFirst { it in setOf("copies", "copy_count", "quantity", "qty") }

        if (colTitle < 0 || colAuthor < 0) {
            return LibraryCsvImportPreview(
                booksToUpsert = emptyList(),
                addedCopiesCount = 0,
                skippedExistingAccessionsCount = 0,
                overflowSplitBooksCount = 0,
                nextAccessionNumberAfter = settings.nextAccessionNumber,
                errors = listOf(LibraryCsvRowIssue(1, "Missing required header columns: title, author."))
            )
        }

        val errors = mutableListOf<LibraryCsvRowIssue>()
        val usedAccessions = HashSet(LibraryAccessionEngine.collectAllUsedAccessions(existingBooks, existingLoans))
        val workingBooksById = LinkedHashMap<String, LibraryBookRecord>()
        existingBooks.forEach { workingBooksById[it.id] = it }

        // Index existing non-archived books by (title|author|isbn) for clean copy grouping
        val bookIdsByMetaKey = LinkedHashMap<String, MutableList<String>>()
        existingBooks.filter { !it.archived }.forEach { b ->
            val key = metaGroupKey(b.title, b.author, b.isbn)
            bookIdsByMetaKey.getOrPut(key) { mutableListOf() }.add(b.id)
        }

        var nextSeq = settings.nextAccessionNumber.coerceAtLeast(1)
        var addedCopies = 0
        var skippedExisting = 0
        var overflowSplits = 0
        val touchedBookIds = LinkedHashSet<String>()

        for (rIdx in 1 until rows.size) {
            val rowNum = rIdx + 1
            val r = rows[rIdx]
            fun cellAt(idx: Int): String = if (idx in r.indices) r[idx].trim() else ""

            val title = cellAt(colTitle)
            val author = cellAt(colAuthor)
            if (title.isEmpty()) {
                errors += LibraryCsvRowIssue(rowNum, "Title is required.")
                continue
            }
            if (title.length > LibraryLimits.MAX_TITLE_LEN) {
                errors += LibraryCsvRowIssue(rowNum, "Title exceeds ${LibraryLimits.MAX_TITLE_LEN} characters.")
                continue
            }
            if (author.isEmpty()) {
                errors += LibraryCsvRowIssue(rowNum, "Author is required.")
                continue
            }
            if (author.length > LibraryLimits.MAX_AUTHOR_LEN) {
                errors += LibraryCsvRowIssue(rowNum, "Author exceeds ${LibraryLimits.MAX_AUTHOR_LEN} characters.")
                continue
            }

            val publisher = cellAt(colPublisher).take(LibraryLimits.MAX_PUBLISHER_LEN)
            val edition = cellAt(colEdition).take(LibraryLimits.MAX_EDITION_LEN)
            val isbn = cellAt(colIsbn).take(LibraryLimits.MAX_ISBN_LEN)
            val language = cellAt(colLanguage).take(LibraryLimits.MAX_LANGUAGE_LEN)
            val category = cellAt(colCategory).take(LibraryLimits.MAX_CATEGORY_LEN)
            val shelf = cellAt(colShelf).take(LibraryLimits.MAX_SHELF_LEN)

            val rawPrice = cellAt(colPrice)
            val pricePaise = if (rawPrice.isEmpty()) 0L else {
                LibraryMoneyFormat.parseRupeesToPaise(rawPrice) ?: run {
                    errors += LibraryCsvRowIssue(rowNum, "Invalid price '$rawPrice'.")
                    continue
                }
            }
            if (pricePaise > LibraryLimits.MAX_PRICE_PAISE) {
                errors += LibraryCsvRowIssue(rowNum, "Price exceeds allowed maximum.")
                continue
            }

            val rawAcc = cellAt(colAccession)
            val rawCopies = cellAt(colCopies)
            val copyCount = if (rawAcc.isNotEmpty()) {
                1
            } else if (rawCopies.isEmpty()) {
                1
            } else {
                val parsed = rawCopies.toIntOrNull()
                if (parsed == null || parsed !in 1..200) {
                    errors += LibraryCsvRowIssue(rowNum, "Copies must be a number between 1 and 200 (got '$rawCopies').")
                    continue
                }
                parsed
            }

            val accessionsToAdd = mutableListOf<String>()
            if (rawAcc.isNotEmpty()) {
                val normAcc = LibraryAccessionEngine.normalizeAccession(rawAcc)
                if (normAcc.length > LibraryLimits.MAX_ACCESSION_LEN) {
                    errors += LibraryCsvRowIssue(rowNum, "Accession number '$rawAcc' exceeds ${LibraryLimits.MAX_ACCESSION_LEN} characters.")
                    continue
                }
                if (normAcc in usedAccessions) {
                    // Idempotent re-import: skip already imported accession number without duplicating or erroring
                    skippedExisting++
                    continue
                }
                usedAccessions.add(normAcc)
                accessionsToAdd.add(rawAcc.trim())
            } else {
                var remaining = copyCount
                while (remaining > 0) {
                    val batchSize = minOf(remaining, LibraryLimits.MAX_COPIES_PER_BOOK_DOC)
                    val (gen, updatedNext) = LibraryAccessionEngine.generateUniqueAccessions(
                        prefix = settings.accessionPrefix,
                        startNumber = nextSeq,
                        count = batchSize,
                        usedNormalizedAccessions = usedAccessions
                    )
                    nextSeq = updatedNext
                    gen.forEach { acc ->
                        usedAccessions.add(LibraryAccessionEngine.normalizeAccession(acc))
                        accessionsToAdd.add(acc)
                    }
                    remaining -= batchSize
                }
            }

            val groupKey = metaGroupKey(title, author, isbn)
            val bucketIds = bookIdsByMetaKey.getOrPut(groupKey) { mutableListOf() }

            for (acc in accessionsToAdd) {
                var targetId = bucketIds.firstOrNull { id ->
                    val b = workingBooksById[id]
                    b != null && b.copies.size < LibraryLimits.MAX_COPIES_PER_BOOK_DOC
                }
                if (targetId == null) {
                    val volumeIndex = bucketIds.size + 1
                    val suffix = if (volumeIndex == 1) "" else "vol_$volumeIndex"
                    if (volumeIndex > 1) overflowSplits++
                    val newId = LibraryBookRecord.makeDocId(schoolId, title, author, suffix.ifEmpty { isbn })
                    val finalTitle = if (volumeIndex == 1) title else "$title (Batch $volumeIndex)".take(LibraryLimits.MAX_TITLE_LEN)
                    val fresh = LibraryBookRecord(
                        id = newId,
                        schoolId = schoolId,
                        title = finalTitle,
                        author = author,
                        publisher = publisher,
                        edition = edition,
                        isbn = isbn,
                        language = language,
                        category = category,
                        shelfLocation = shelf,
                        pricePaise = pricePaise,
                        copies = emptyList()
                    )
                    workingBooksById[newId] = fresh
                    bucketIds.add(newId)
                    targetId = newId
                }
                val currentBook = workingBooksById[targetId]!!
                val newCopy = LibraryCopyRecord(
                    accessionNumber = acc,
                    status = LibraryCopyStatus.AVAILABLE,
                    addedDateIso = todayIso
                )
                workingBooksById[targetId] = currentBook.copy(
                    publisher = currentBook.publisher.ifBlank { publisher },
                    edition = currentBook.edition.ifBlank { edition },
                    isbn = currentBook.isbn.ifBlank { isbn },
                    language = currentBook.language.ifBlank { language },
                    category = currentBook.category.ifBlank { category },
                    shelfLocation = currentBook.shelfLocation.ifBlank { shelf },
                    pricePaise = if (currentBook.pricePaise > 0L) currentBook.pricePaise else pricePaise,
                    copies = currentBook.copies + newCopy
                )
                touchedBookIds.add(targetId)
                addedCopies++
            }
        }

        val upserts = touchedBookIds.mapNotNull { workingBooksById[it] }
        return LibraryCsvImportPreview(
            booksToUpsert = upserts,
            addedCopiesCount = addedCopies,
            skippedExistingAccessionsCount = skippedExisting,
            overflowSplitBooksCount = overflowSplits,
            nextAccessionNumberAfter = nextSeq,
            errors = errors
        )
    }

    fun exportBooksCsv(books: List<LibraryBookRecord>): String = buildString {
        appendLine("accession_number,title,author,publisher,edition,isbn,language,category,shelf_location,price_rupees,copy_status,book_archived")
        books.forEach { b ->
            val priceText = formatPaiseDecimal(b.pricePaise)
            if (b.copies.isEmpty()) {
                appendLine(
                    listOf(
                        "", b.title, b.author, b.publisher, b.edition, b.isbn,
                        b.language, b.category, b.shelfLocation, priceText,
                        "NO_COPIES", if (b.archived) "YES" else "NO"
                    ).joinToString(",") { csvCell(it) }
                )
            } else {
                b.copies.forEach { c ->
                    appendLine(
                        listOf(
                            c.accessionNumber, b.title, b.author, b.publisher, b.edition, b.isbn,
                            b.language, b.category, b.shelfLocation, priceText,
                            c.status.wireValue, if (b.archived) "YES" else "NO"
                        ).joinToString(",") { csvCell(it) }
                    )
                }
            }
        }
    }

    fun exportLoansCsv(loans: List<LibraryLoanRecord>): String = buildString {
        appendLine("loan_id,accession_number,book_title,borrower_type,borrower_name,class_section,adm_no,issue_date,due_date,renew_count,status,return_date,return_condition,fine_due_rupees,fine_paid_rupees,fine_status,receipt_number")
        loans.forEach { l ->
            val clsSec = listOf(l.borrowerClassName, l.borrowerSection).filter { it.isNotBlank() }.joinToString("-")
            appendLine(
                listOf(
                    l.id, l.accessionNumber, l.bookTitle, l.borrowerType.wireValue,
                    l.borrowerName, clsSec, l.borrowerAdmNo, l.issueDateIso, l.dueDateIso,
                    l.renewCount.toString(), l.status.wireValue, l.returnDateIso,
                    l.returnCondition, formatPaiseDecimal(l.fineDuePaise),
                    formatPaiseDecimal(l.finePaidPaise), l.fineStatus.wireValue, l.fineReceiptNumber
                ).joinToString(",") { csvCell(it) }
            )
        }
    }

    fun exportOverdueCsv(items: List<LibraryOverdueItem>): String = buildString {
        appendLine("accession_number,book_title,borrower_type,borrower_name,class_section,adm_no,issue_date,due_date,overdue_days,estimated_fine_rupees")
        items.forEach { item ->
            val l = item.loan
            val clsSec = listOf(l.borrowerClassName, l.borrowerSection).filter { it.isNotBlank() }.joinToString("-")
            appendLine(
                listOf(
                    l.accessionNumber, l.bookTitle, l.borrowerType.wireValue,
                    l.borrowerName, clsSec, l.borrowerAdmNo, l.issueDateIso, l.dueDateIso,
                    item.overdueDays.toString(), formatPaiseDecimal(item.estimatedFinePaise)
                ).joinToString(",") { csvCell(it) }
            )
        }
    }

    private fun formatPaiseDecimal(paise: Long): String {
        val safe = abs(paise)
        val rs = safe / 100L
        val rem = safe % 100L
        return if (rem == 0L) rs.toString() else "$rs.${rem.toString().padStart(2, '0')}"
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_')

    private fun metaGroupKey(title: String, author: String, isbn: String): String =
        "${LibraryAccessionEngine.normalizeTextKey(title)}|${LibraryAccessionEngine.normalizeTextKey(author)}|${LibraryAccessionEngine.normalizeIsbn(isbn)}"

    /** Formula-injection-safe CSV cell escaping (prefixes leading `=`, `+`, `-`, `@` with `'`). */
    private fun csvCell(raw: String): String {
        val trimmed = raw.replace("\r", " ").replace("\n", " ")
        val safe = if (trimmed.isNotEmpty() && trimmed[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$trimmed"
        } else trimmed
        return if (safe.contains(',') || safe.contains('"')) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else safe
    }
}
