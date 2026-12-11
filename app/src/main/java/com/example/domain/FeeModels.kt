package com.example.domain

import com.example.data.StudentEntity
import com.example.data.cloud.StableDocId
import java.util.Locale

/**
 * Student Register, Fee Structure, Receipts, Dues, Send Queue, and Notices domain models.
 */

// ============================================================================
// PART A: STUDENT REGISTER MODELS & HELPERS
// ============================================================================

enum class StudentRegisterStatus(val code: String, val label: String) {
    ACTIVE("ACTIVE", "Active"),
    LEFT("LEFT", "Left School"),
    ARCHIVED("ARCHIVED", "Archived");

    companion object {
        fun fromRaw(raw: String?): StudentRegisterStatus = when (StudentLifecycle.normalizeStatus(raw)) {
            StudentLifecycle.STATUS_LEFT -> LEFT
            StudentLifecycle.STATUS_ARCHIVED -> ARCHIVED
            else -> ACTIVE
        }
    }
}

enum class StudentRegisterStatusFilter(val label: String) {
    ACTIVE_ONLY("Active Only"),
    LEFT_ONLY("Left Only"),
    ARCHIVED_ONLY("Archived Only"),
    ALL("All Students")
}

enum class StudentTransportFilter(val label: String) {
    ALL("All"),
    TRANSPORT_USERS("Uses Transport"),
    NON_TRANSPORT("No Transport")
}

// ============================================================================
// PART B: FEE STRUCTURE MODELS (Per School and Session)
// ============================================================================

enum class SessionMonthCode(val code: String, val shortLabel: String, val fullLabel: String) {
    APR("APR", "Apr", "April"),
    MAY("MAY", "May", "May"),
    JUN("JUN", "Jun", "June"),
    JUL("JUL", "Jul", "July"),
    AUG("AUG", "Aug", "August"),
    SEP("SEP", "Sep", "September"),
    OCT("OCT", "Oct", "October"),
    NOV("NOV", "Nov", "November"),
    DEC("DEC", "Dec", "December"),
    JAN("JAN", "Jan", "January"),
    FEB("FEB", "Feb", "February"),
    MAR("MAR", "Mar", "March");

    companion object {
        const val PREV_DUE_CODE = "PREV"
        val defaultAprilToMarchOrder: List<String> = entries.map { it.code }
        val allCodesSet: Set<String> = entries.map { it.code }.toSet()

        fun fromCode(raw: String?): SessionMonthCode? =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) }

        fun shortLabelFor(code: String): String =
            if (code.equals("PREV", ignoreCase = true)) "Prev. Dues"
            else fromCode(code)?.shortLabel ?: code

        fun fullLabelFor(code: String): String =
            if (code.equals("PREV", ignoreCase = true)) "Previous Session"
            else fromCode(code)?.fullLabel ?: code
    }
}

enum class FeeHeadType(val key: String, val label: String, val shortLabel: String) {
    TUITION("TUITION", "Tuition Fee", "Tuition"),
    TRANSPORT("TRANSPORT", "Transport Fee", "Transport"),
    EXAM_UT1("EXAM_UT1", "UT-I Exam Fee", "UT-I"),
    EXAM_UT2("EXAM_UT2", "UT-II Exam Fee", "UT-II"),
    EXAM_HY("EXAM_HY", "Half-Yearly Exam Fee", "Half-Yearly"),
    EXAM_YEARLY("EXAM_YEARLY", "Yearly Exam Fee", "Yearly"),
    PREVIOUS_SESSION_DUE("PREV_DUE", "Previous session dues", "Prev. Dues"),
    STOCK_DUE("STOCK_DUE", "Stock / Material Due", "Stock");

    val wireKey: String
        get() = key

    val isExamHead: Boolean
        get() = this == EXAM_UT1 || this == EXAM_UT2 || this == EXAM_HY || this == EXAM_YEARLY

    companion object {
        val examHeads: List<FeeHeadType> = listOf(EXAM_UT1, EXAM_UT2, EXAM_HY, EXAM_YEARLY)
        val regularHeads: List<FeeHeadType> = listOf(TUITION, TRANSPORT, EXAM_UT1, EXAM_UT2, EXAM_HY, EXAM_YEARLY)

        fun fromKey(raw: String?): FeeHeadType? =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class ExamFeeHeadConfig(
    val examHeadKey: String, // EXAM_UT1, EXAM_UT2, EXAM_HY, EXAM_YEARLY
    val monthCode: String,   // Month in which this exam fee falls (e.g. JUL, OCT, DEC, FEB)
    val amountByClass: Map<String, Int> = emptyMap()
) {
    fun amountForClass(className: String, aliasSet: NameAliasSet = NameAliasSet.EMPTY): Int {
        val direct = amountByClass[className]
        if (direct != null) return direct.coerceAtLeast(0)
        val matchedKey = amountByClass.keys.firstOrNull { it.equals(className, ignoreCase = true) }
        if (matchedKey != null) return (amountByClass[matchedKey] ?: 0).coerceAtLeast(0)
        val viaAlias = aliasSet.findByClassNameKey(amountByClass, className)
        return (viaAlias ?: 0).coerceAtLeast(0)
    }

    fun toMap(): Map<String, Any> = mapOf(
        "examHeadKey" to examHeadKey,
        "monthCode" to monthCode,
        "amountByClass" to amountByClass.mapValues { it.value.coerceAtLeast(0).toLong() }
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): ExamFeeHeadConfig? {
            if (raw == null) return null
            val key = (raw["examHeadKey"] as? String)?.trim().orEmpty()
            if (FeeHeadType.fromKey(key) == null) return null
            val month = (raw["monthCode"] as? String)?.trim()?.uppercase(Locale.US).orEmpty().ifBlank { "JUL" }
            val rawAmounts = raw["amountByClass"] as? Map<*, *>
            val parsedAmounts = rawAmounts?.entries?.mapNotNull { (k, v) ->
                val cls = (k as? String)?.trim().orEmpty()
                val amt = (v as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
                if (cls.isNotEmpty()) cls to amt else null
            }?.toMap().orEmpty()
            return ExamFeeHeadConfig(
                examHeadKey = key,
                monthCode = month,
                amountByClass = parsedAmounts
            )
        }
    }
}

data class OptionalFeeCatalogueItem(
    val id: String,
    val name: String,
    val price: Int,
    val classFilter: List<String> = emptyList(), // Empty = applies to all classes
    val hidden: Boolean = false,
    // Phase 11 unified Stock fields (optional defaults keep 100% Phase 9 backward compatibility)
    val unit: String = "pcs",
    val openingStock: Int = 0,
    val lowStockLevel: Int = 5
) {
    fun appliesToClass(className: String, aliasSet: NameAliasSet = NameAliasSet.EMPTY): Boolean {
        if (classFilter.isEmpty()) return true
        return classFilter.any { it.equals(className, ignoreCase = true) || aliasSet.classesMatch(it, className) }
    }

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name.trim().take(80),
        "price" to price.coerceAtLeast(0).toLong(),
        "classFilter" to classFilter.map { it.trim().take(40) }.filter { it.isNotEmpty() },
        "hidden" to hidden,
        "unit" to unit.trim().ifBlank { "pcs" }.take(24),
        "openingStock" to openingStock.coerceAtLeast(0).toLong(),
        "lowStockLevel" to lowStockLevel.coerceAtLeast(0).toLong()
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): OptionalFeeCatalogueItem? {
            if (raw == null) return null
            val id = (raw["id"] as? String)?.trim().orEmpty()
            val name = (raw["name"] as? String)?.trim().orEmpty()
            if (id.isEmpty() || name.isEmpty()) return null
            val price = (raw["price"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
            val classes = (raw["classFilter"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            val hidden = (raw["hidden"] as? Boolean) ?: false
            val unit = (raw["unit"] as? String)?.trim().orEmpty().ifBlank { "pcs" }
            val openingStock = (raw["openingStock"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
            val lowStockLevel = (raw["lowStockLevel"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 5
            return OptionalFeeCatalogueItem(
                id = id,
                name = name,
                price = price,
                classFilter = classes,
                hidden = hidden,
                unit = unit,
                openingStock = openingStock,
                lowStockLevel = lowStockLevel
            )
        }
    }
}

data class FeeMessageTemplates(
    val feeDueTemplate: String = DEFAULT_FEE_DUE_TEMPLATE,
    val feeReceiptTemplate: String = DEFAULT_FEE_RECEIPT_TEMPLATE,
    val generalTemplate: String = DEFAULT_GENERAL_TEMPLATE,
    val transportDueTemplate: String = DEFAULT_TRANSPORT_DUE_TEMPLATE,
    val absentNoteTemplate: String = DEFAULT_ABSENT_NOTE_TEMPLATE,
    val resultReadyTemplate: String = DEFAULT_RESULT_READY_TEMPLATE,
    val diaryNoteTemplate: String = DEFAULT_DIARY_NOTE_TEMPLATE,
    val birthdayTemplate: String = DEFAULT_BIRTHDAY_TEMPLATE,
    val enquiryTemplate: String = DEFAULT_ENQUIRY_TEMPLATE,
    val ptmTemplate: String = DEFAULT_PTM_TEMPLATE
) {
    fun toMap(): Map<String, Any> = mapOf(
        "feeDueTemplate" to feeDueTemplate.trim().ifBlank { DEFAULT_FEE_DUE_TEMPLATE }.take(500),
        "feeReceiptTemplate" to feeReceiptTemplate.trim().ifBlank { DEFAULT_FEE_RECEIPT_TEMPLATE }.take(500),
        "generalTemplate" to generalTemplate.trim().ifBlank { DEFAULT_GENERAL_TEMPLATE }.take(500),
        "transportDueTemplate" to transportDueTemplate.trim().ifBlank { DEFAULT_TRANSPORT_DUE_TEMPLATE }.take(500),
        "absentNoteTemplate" to absentNoteTemplate.trim().ifBlank { DEFAULT_ABSENT_NOTE_TEMPLATE }.take(500),
        "resultReadyTemplate" to resultReadyTemplate.trim().ifBlank { DEFAULT_RESULT_READY_TEMPLATE }.take(500),
        "diaryNoteTemplate" to diaryNoteTemplate.trim().ifBlank { DEFAULT_DIARY_NOTE_TEMPLATE }.take(500),
        "birthdayTemplate" to birthdayTemplate.trim().ifBlank { DEFAULT_BIRTHDAY_TEMPLATE }.take(500),
        "enquiryTemplate" to enquiryTemplate.trim().ifBlank { DEFAULT_ENQUIRY_TEMPLATE }.take(500),
        "ptmTemplate" to ptmTemplate.trim().ifBlank { DEFAULT_PTM_TEMPLATE }.take(500)
    )

    companion object {
        const val DEFAULT_FEE_DUE_TEMPLATE =
            "Dear {guardian}, fee of Rs. {amount} for {student} (Class {class}) for {months} is due at {school}. Kindly pay at the earliest."
        const val DEFAULT_FEE_RECEIPT_TEMPLATE =
            "Dear {guardian}, received Rs. {amount} for {student} (Class {class}) towards {months} at {school}. Thank you."
        const val DEFAULT_GENERAL_TEMPLATE =
            "Dear {guardian}, important update for {student} (Class {class}) from {school} ({date})."
        const val DEFAULT_TRANSPORT_DUE_TEMPLATE =
            "Dear {guardian}, school transport fee of Rs. {amount} for {student} (Class {class}) for {months} is due at {school}. Kindly clear at the earliest."
        const val DEFAULT_ABSENT_NOTE_TEMPLATE =
            "Dear {guardian}, {student} (Class {class}) was marked absent on {date} at {school}. Please send a note to the class teacher."
        const val DEFAULT_RESULT_READY_TEMPLATE =
            "Dear {guardian}, {exam} result / marksheet for {student} (Class {class}) is ready at {school}. Please collect it from the school office."
        const val DEFAULT_DIARY_NOTE_TEMPLATE =
            "{school} • Class {class} Daily Diary ({date}): {homework}"
        const val DEFAULT_BIRTHDAY_TEMPLATE =
            "Happy Birthday {student} (Class {class})! Wishing you joy and bright success — {school}."
        const val DEFAULT_ENQUIRY_TEMPLATE =
            "Namaste {guardian}, thank you for your admission enquiry for {student} (Class {class}) at {school}. Please visit the office or reply here."
        const val DEFAULT_PTM_TEMPLATE =
            "Dear {guardian}, Parent-Teacher Meeting for {student} (Class {class}) at {school} is scheduled on {date}. Kindly attend."

        fun fromMap(raw: Map<*, *>?): FeeMessageTemplates {
            if (raw == null) return FeeMessageTemplates()
            return FeeMessageTemplates(
                feeDueTemplate = (raw["feeDueTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_FEE_DUE_TEMPLATE },
                feeReceiptTemplate = (raw["feeReceiptTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_FEE_RECEIPT_TEMPLATE },
                generalTemplate = (raw["generalTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_GENERAL_TEMPLATE },
                transportDueTemplate = (raw["transportDueTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_TRANSPORT_DUE_TEMPLATE },
                absentNoteTemplate = (raw["absentNoteTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_ABSENT_NOTE_TEMPLATE },
                resultReadyTemplate = (raw["resultReadyTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_RESULT_READY_TEMPLATE },
                diaryNoteTemplate = (raw["diaryNoteTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_DIARY_NOTE_TEMPLATE },
                birthdayTemplate = (raw["birthdayTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_BIRTHDAY_TEMPLATE },
                enquiryTemplate = (raw["enquiryTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_ENQUIRY_TEMPLATE },
                ptmTemplate = (raw["ptmTemplate"] as? String)?.trim().orEmpty().ifBlank { DEFAULT_PTM_TEMPLATE }
            )
        }
    }
}

/**
 * Fee Structure per school and session (`organisations/{orgId}/feeStructures/{schoolId}_{session}`).
 *
 * - [monthOrder]: ordered list of session months (default April to March).
 * - [chargedTuitionMonths]: months in which tuition is charged (allows skipping vacation month).
 * - [chargedTransportMonths]: months in which transport is charged (allows skipping vacation month).
 * - [tuitionByClassAndMonth]: className -> (monthCode -> amount in Rs). Also supports a class base rate via `"ALL"` key.
 * - [examFees]: list of 4 exam fee configs (`EXAM_UT1`, `EXAM_UT2`, `EXAM_HY`, `EXAM_YEARLY`).
 * - [optionalCatalogue]: optional items (Tie, Belt, Books, Diary, Dress, etc.) — never charged automatically.
 * - [frozenPastCellAmountsByClass]: when the fee structure is changed mid-session and the user chooses
 *   "Keep past unpaid dues unchanged", previous class amounts for those `"${className}|${monthCode}|${headKey}"`
 *   keys are preserved here so past unpaid dues keep their old amount while future months use the new structure.
 * - [maxConcessionPercentWithoutAdminApproval]: default 20%.
 */
data class FeeStructureConfig(
    val id: String = "",
    val schoolId: String,
    val session: String,
    val monthOrder: List<String> = SessionMonthCode.defaultAprilToMarchOrder,
    val chargedTuitionMonths: List<String> = SessionMonthCode.defaultAprilToMarchOrder,
    val chargedTransportMonths: List<String> = SessionMonthCode.defaultAprilToMarchOrder,
    val tuitionByClassAndMonth: Map<String, Map<String, Int>> = emptyMap(),
    val examFees: List<ExamFeeHeadConfig> = defaultExamFees(),
    val optionalCatalogue: List<OptionalFeeCatalogueItem> = defaultOptionalCatalogue(),
    val frozenPastCellAmountsByClass: Map<String, Int> = emptyMap(),
    val maxConcessionPercentWithoutAdminApproval: Int = 20,
    val messageTemplates: FeeMessageTemplates = FeeMessageTemplates(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun rawClassTuitionForMonth(
        className: String,
        monthCode: String,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): Int {
        val classMap = tuitionByClassAndMonth[className]
            ?: tuitionByClassAndMonth.entries.firstOrNull { it.key.equals(className, ignoreCase = true) }?.value
            ?: aliasSet.findByClassNameKey(tuitionByClassAndMonth, className)
            ?: return 0
        val specific = classMap[monthCode.uppercase(Locale.US)]
        if (specific != null) return specific.coerceAtLeast(0)
        return (classMap["DEFAULT"] ?: classMap.values.firstOrNull() ?: 0).coerceAtLeast(0)
    }

    fun frozenKey(className: String, monthCode: String, headType: FeeHeadType): String =
        "${className.trim().lowercase(Locale.US)}|${monthCode.trim().uppercase(Locale.US)}|${headType.key}"

    fun scheduledClassAmountForCell(
        className: String,
        monthCode: String,
        headType: FeeHeadType,
        aliasSet: NameAliasSet = NameAliasSet.EMPTY
    ): Int {
        val mCode = monthCode.trim().uppercase(Locale.US)
        val fKey = frozenKey(className, mCode, headType)
        val frozen = frozenPastCellAmountsByClass[fKey]
            ?: aliasSet.equivalentClassNames(className).firstNotNullOfOrNull { eqCls ->
                frozenPastCellAmountsByClass[frozenKey(eqCls, mCode, headType)]
            }
        if (frozen != null) return frozen.coerceAtLeast(0)

        return when (headType) {
            FeeHeadType.TUITION -> {
                if (chargedTuitionMonths.none { it.equals(mCode, ignoreCase = true) }) 0
                else rawClassTuitionForMonth(className, mCode, aliasSet)
            }
            FeeHeadType.TRANSPORT -> 0 // Transport comes from student's own transportMonthlyAmount
            FeeHeadType.EXAM_UT1, FeeHeadType.EXAM_UT2, FeeHeadType.EXAM_HY, FeeHeadType.EXAM_YEARLY -> {
                val cfg = examFees.firstOrNull { it.examHeadKey.equals(headType.key, ignoreCase = true) }
                if (cfg != null && cfg.monthCode.equals(mCode, ignoreCase = true)) {
                    cfg.amountForClass(className, aliasSet)
                } else 0
            }
            FeeHeadType.PREVIOUS_SESSION_DUE, FeeHeadType.STOCK_DUE -> 0
        }
    }

    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "monthOrder" to monthOrder.map { it.uppercase(Locale.US) }.filter { it in SessionMonthCode.allCodesSet }
            .ifEmpty { SessionMonthCode.defaultAprilToMarchOrder },
        "chargedTuitionMonths" to chargedTuitionMonths.map { it.uppercase(Locale.US) }.filter { it in SessionMonthCode.allCodesSet },
        "chargedTransportMonths" to chargedTransportMonths.map { it.uppercase(Locale.US) }.filter { it in SessionMonthCode.allCodesSet },
        "tuitionByClassAndMonth" to tuitionByClassAndMonth.mapValues { (_, mMap) ->
            mMap.mapValues { (_, amt) -> amt.coerceAtLeast(0).toLong() }
        },
        "examFees" to examFees.map { it.toMap() },
        "optionalCatalogue" to optionalCatalogue.take(150).map { it.toMap() },
        "frozenPastCellAmountsByClass" to frozenPastCellAmountsByClass.mapValues { it.value.coerceAtLeast(0).toLong() },
        "maxConcessionPercentWithoutAdminApproval" to maxConcessionPercentWithoutAdminApproval.coerceIn(0, 100).toLong(),
        "messageTemplates" to messageTemplates.toMap(),
        "updatedByUid" to uid,
        "updatedByName" to editorName.take(120),
        "clientEditedAtMs" to nowMs
    )

    companion object {
        fun makeDocId(schoolId: String, session: String): String =
            "fstr_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(session)}"

        fun defaultExamFees(classes: List<String> = emptyList()): List<ExamFeeHeadConfig> {
            val zeroMap = classes.associateWith { 0 }
            return listOf(
                ExamFeeHeadConfig(FeeHeadType.EXAM_UT1.key, "JUL", zeroMap),
                ExamFeeHeadConfig(FeeHeadType.EXAM_HY.key, "OCT", zeroMap),
                ExamFeeHeadConfig(FeeHeadType.EXAM_UT2.key, "DEC", zeroMap),
                ExamFeeHeadConfig(FeeHeadType.EXAM_YEARLY.key, "FEB", zeroMap)
            )
        }

        fun defaultOptionalCatalogue(): List<OptionalFeeCatalogueItem> = listOf(
            OptionalFeeCatalogueItem(id = "cat_tie", name = "Tie", price = 60),
            OptionalFeeCatalogueItem(id = "cat_belt", name = "Belt", price = 80),
            OptionalFeeCatalogueItem(id = "cat_diary", name = "School Diary", price = 100),
            OptionalFeeCatalogueItem(id = "cat_idcard", name = "ID Card", price = 50),
            OptionalFeeCatalogueItem(id = "cat_books", name = "Book Set", price = 1200),
            OptionalFeeCatalogueItem(id = "cat_dress", name = "Uniform / Dress", price = 850)
        )

        fun buildDefault(schoolId: String, session: String, classNames: List<String> = emptyList()): FeeStructureConfig {
            val tuitionMap = classNames.associateWith {
                SessionMonthCode.defaultAprilToMarchOrder.associateWith { 500 }
            }
            return FeeStructureConfig(
                id = makeDocId(schoolId, session),
                schoolId = schoolId,
                session = session,
                tuitionByClassAndMonth = tuitionMap,
                examFees = defaultExamFees(classNames),
                optionalCatalogue = defaultOptionalCatalogue()
            )
        }

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): FeeStructureConfig? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val session = (data["session"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || session.isEmpty()) return null

            val monthOrder = (data["monthOrder"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.uppercase(Locale.US) }
                ?.filter { it in SessionMonthCode.allCodesSet }
                ?.distinct()
                ?.takeIf { it.isNotEmpty() }
                ?: SessionMonthCode.defaultAprilToMarchOrder

            val chargedTuition = (data["chargedTuitionMonths"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.uppercase(Locale.US) }
                ?.filter { it in SessionMonthCode.allCodesSet }
                ?.distinct()
                ?: monthOrder

            val chargedTransport = (data["chargedTransportMonths"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.uppercase(Locale.US) }
                ?.filter { it in SessionMonthCode.allCodesSet }
                ?.distinct()
                ?: monthOrder

            val rawTuition = data["tuitionByClassAndMonth"] as? Map<*, *>
            val parsedTuition = rawTuition?.entries?.mapNotNull { (clsKey, mVal) ->
                val cls = (clsKey as? String)?.trim().orEmpty()
                val mMap = (mVal as? Map<*, *>)?.entries?.mapNotNull { (mk, mv) ->
                    val mc = (mk as? String)?.trim()?.uppercase(Locale.US).orEmpty()
                    val amt = (mv as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
                    if (mc.isNotEmpty()) mc to amt else null
                }?.toMap().orEmpty()
                if (cls.isNotEmpty()) cls to mMap else null
            }?.toMap().orEmpty()

            val parsedExams = (data["examFees"] as? List<*>)
                ?.mapNotNull { ExamFeeHeadConfig.fromMap(it as? Map<*, *>) }
                ?.takeIf { it.isNotEmpty() }
                ?: defaultExamFees()

            val parsedCatalogue = (data["optionalCatalogue"] as? List<*>)
                ?.mapNotNull { OptionalFeeCatalogueItem.fromMap(it as? Map<*, *>) }
                ?: defaultOptionalCatalogue()

            val rawFrozen = data["frozenPastCellAmountsByClass"] as? Map<*, *>
            val parsedFrozen = rawFrozen?.entries?.mapNotNull { (k, v) ->
                val ks = (k as? String)?.trim().orEmpty()
                val amt = (v as? Number)?.toInt()?.coerceAtLeast(0)
                if (ks.isNotEmpty() && amt != null) ks to amt else null
            }?.toMap().orEmpty()

            val maxConc = ((data["maxConcessionPercentWithoutAdminApproval"] as? Number)?.toInt() ?: 20).coerceIn(0, 100)
            val templates = FeeMessageTemplates.fromMap(data["messageTemplates"] as? Map<*, *>)

            return FeeStructureConfig(
                id = docId,
                schoolId = schoolId,
                session = session,
                monthOrder = monthOrder,
                chargedTuitionMonths = chargedTuition,
                chargedTransportMonths = chargedTransport,
                tuitionByClassAndMonth = parsedTuition,
                examFees = parsedExams,
                optionalCatalogue = parsedCatalogue,
                frozenPastCellAmountsByClass = parsedFrozen,
                maxConcessionPercentWithoutAdminApproval = maxConc,
                messageTemplates = templates,
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

/**
 * Per-student fee amount overrides with mandatory remark (`organisations/{orgId}/studentFeeOverrides/{id}`).
 * - [cellOverrides]: key = `"${monthCode}|${headKey}"` (e.g. `"JUL|TUITION"` or `"ALL|TUITION"` or `"ALL|TRANSPORT"`) -> overridden amount in Rs (`>= 0`).
 * - [remark]: mandatory explanation (e.g. "Staff ward tuition rate", "Custom transport point").
 */
data class StudentFeeOverride(
    val id: String = "",
    val schoolId: String,
    val session: String,
    val studentId: String,
    val studentName: String = "",
    val cellOverrides: Map<String, Int> = emptyMap(),
    val remark: String = "",
    val previousSessionDueAmount: Int = 0,
    val previousSessionDueLabel: String = "",
    val concessionTypeId: String = "",
    val installmentPlanId: String = "",
    val stockDueCharges: List<StudentStockDueCharge> = emptyList(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false
) {
    fun overrideFor(monthCode: String, headType: FeeHeadType): Int? {
        val m = monthCode.trim().uppercase(Locale.US)
        val specificKey = "$m|${headType.key}"
        val allMonthsKey = "ALL|${headType.key}"
        return cellOverrides[specificKey] ?: cellOverrides[allMonthsKey]
    }

    fun toFirestoreMap(uid: String, editorName: String, nowMs: Long): Map<String, Any> = buildMap {
        put("schoolId", schoolId)
        put("session", session.trim().take(30))
        put("studentId", studentId)
        put("studentName", studentName.trim().take(120))
        put("cellOverrides", cellOverrides.mapValues { it.value.coerceAtLeast(0).toLong() })
        put("remark", remark.trim().take(300))
        if (previousSessionDueAmount > 0 || previousSessionDueLabel.isNotBlank()) {
            put("previousSessionDueAmount", previousSessionDueAmount.coerceAtLeast(0).toLong())
            put("previousSessionDueLabel", previousSessionDueLabel.trim().take(120))
        }
        if (concessionTypeId.isNotBlank()) {
            put("concessionTypeId", concessionTypeId.trim().take(64))
        }
        if (installmentPlanId.isNotBlank()) {
            put("installmentPlanId", installmentPlanId.trim().take(64))
        }
        if (stockDueCharges.isNotEmpty()) {
            put("stockDueCharges", stockDueCharges.take(40).map { it.toMap() })
        }
        put("updatedByUid", uid)
        put("updatedByName", editorName.take(120))
        put("clientEditedAtMs", nowMs)
    }

    companion object {
        fun makeDocId(schoolId: String, session: String, studentDocId: String): String =
            "fovr_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(session)}_${StableDocId.sanitizeSegment(studentDocId)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): StudentFeeOverride? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val session = (data["session"] as? String)?.trim().orEmpty()
            val studentId = (data["studentId"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || session.isEmpty() || studentId.isEmpty()) return null
            val rawCells = data["cellOverrides"] as? Map<*, *>
            val parsedCells = rawCells?.entries?.mapNotNull { (k, v) ->
                val ks = (k as? String)?.trim()?.uppercase(Locale.US).orEmpty()
                val amt = (v as? Number)?.toInt()?.coerceAtLeast(0)
                if (ks.isNotEmpty() && amt != null) ks to amt else null
            }?.toMap().orEmpty()
            return StudentFeeOverride(
                id = docId,
                schoolId = schoolId,
                session = session,
                studentId = studentId,
                studentName = (data["studentName"] as? String).orEmpty(),
                cellOverrides = parsedCells,
                remark = (data["remark"] as? String).orEmpty(),
                previousSessionDueAmount = ((data["previousSessionDueAmount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                previousSessionDueLabel = (data["previousSessionDueLabel"] as? String).orEmpty(),
                concessionTypeId = (data["concessionTypeId"] as? String)?.trim().orEmpty(),
                installmentPlanId = (data["installmentPlanId"] as? String)?.trim().orEmpty(),
                stockDueCharges = (data["stockDueCharges"] as? List<*>)
                    ?.mapNotNull { StudentStockDueCharge.fromMap(it) }
                    .orEmpty(),
                updatedByUid = (data["updatedByUid"] as? String).orEmpty(),
                updatedByName = (data["updatedByName"] as? String).orEmpty(),
                clientEditedAtMs = (data["clientEditedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

// ============================================================================
// PART C: COLLECT FEES, GRID CELLS, RECEIPTS & CANCELLATION MODELS
// ============================================================================

enum class FeeCellState(val label: String) {
    PAID("Paid"),
    PARTLY_PAID("Partly Paid"),
    DUE("Due"),
    NOT_APPLICABLE("N/A")
}

data class StudentFeeGridCell(
    val monthCode: String,
    val headType: FeeHeadType,
    val label: String,
    val scheduledAmount: Int,
    val paidAmount: Int,
    val concessionAllocated: Int,
    val remainingDue: Int,
    val state: FeeCellState,
    val isOverriddenForStudent: Boolean = false,
    val overrideRemark: String = ""
) {
    val cellKey: String get() = "${monthCode.uppercase(Locale.US)}|${headType.key}"
    val isTickable: Boolean get() = (state == FeeCellState.DUE || state == FeeCellState.PARTLY_PAID) && remainingDue > 0
}

data class StudentFeeMonthRow(
    val monthCode: String,
    val monthLabel: String,
    val tuitionCell: StudentFeeGridCell,
    val transportCell: StudentFeeGridCell?, // null when student does not use transport
    val examCells: List<StudentFeeGridCell>
) {
    fun allApplicableCells(): List<StudentFeeGridCell> = buildList {
        if (tuitionCell.state != FeeCellState.NOT_APPLICABLE) add(tuitionCell)
        if (transportCell != null && transportCell.state != FeeCellState.NOT_APPLICABLE) add(transportCell)
        addAll(examCells.filter { it.state != FeeCellState.NOT_APPLICABLE })
    }
}

enum class FeeLineItemType(val wireValue: String) {
    GRID_CELL("GRID_CELL"),
    OPTIONAL_ITEM("OPTIONAL_ITEM"),
    CUSTOM_CHARGE("CUSTOM_CHARGE"),
    ONE_TIME_ADMISSION("ONE_TIME_ADMISSION"),
    LATE_FINE("LATE_FINE");

    companion object {
        fun fromRaw(raw: String?): FeeLineItemType =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: GRID_CELL
    }
}

data class FeeReceiptLineItem(
    val lineId: String,
    val lineType: FeeLineItemType,
    val monthCode: String,
    val headKey: String, // e.g. TUITION, TRANSPORT, EXAM_UT1, OPTIONAL_cat_tie, CUSTOM, ONETIME_<id>, LATE_FINE
    val title: String,
    val quantity: Int = 1,
    val unitPrice: Int,
    val lineGrossAmount: Int, // quantity * unitPrice (or due amount being settled on this cell)
    val concessionAllocated: Int = 0,
    val netPayableOnLine: Int = (lineGrossAmount - concessionAllocated).coerceAtLeast(0),
    val paidAllocated: Int = netPayableOnLine,
    val balanceDueAfterLine: Int = (netPayableOnLine - paidAllocated).coerceAtLeast(0),
    val catalogueItemId: String = "",
    val saveToCatalogue: Boolean = false
) {
    val gridCellKey: String?
        get() = if (lineType == FeeLineItemType.GRID_CELL) "${monthCode.uppercase(Locale.US)}|$headKey" else null

    val cellKey: String
        get() = "${monthCode.uppercase(Locale.US)}|$headKey"

    fun toMap(): Map<String, Any> = mapOf(
        "lineId" to lineId,
        "lineType" to lineType.wireValue,
        "monthCode" to monthCode.uppercase(Locale.US),
        "headKey" to headKey,
        "title" to title.trim().take(120),
        "quantity" to quantity.coerceAtLeast(1).toLong(),
        "unitPrice" to unitPrice.coerceAtLeast(0).toLong(),
        "lineGrossAmount" to lineGrossAmount.coerceAtLeast(0).toLong(),
        "concessionAllocated" to concessionAllocated.coerceAtLeast(0).toLong(),
        "netPayableOnLine" to netPayableOnLine.coerceAtLeast(0).toLong(),
        "paidAllocated" to paidAllocated.coerceAtLeast(0).toLong(),
        "balanceDueAfterLine" to balanceDueAfterLine.coerceAtLeast(0).toLong(),
        "catalogueItemId" to catalogueItemId.take(64),
        "saveToCatalogue" to saveToCatalogue
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): FeeReceiptLineItem? {
            if (raw == null) return null
            val lineId = (raw["lineId"] as? String)?.trim().orEmpty()
            val title = (raw["title"] as? String)?.trim().orEmpty()
            if (lineId.isEmpty() || title.isEmpty()) return null
            val lineType = FeeLineItemType.fromRaw(raw["lineType"] as? String)
            val monthCode = (raw["monthCode"] as? String)?.trim()?.uppercase(Locale.US).orEmpty().ifBlank { "APR" }
            val headKey = (raw["headKey"] as? String)?.trim().orEmpty().ifBlank { "TUITION" }
            val qty = ((raw["quantity"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
            val unitPrice = ((raw["unitPrice"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val gross = ((raw["lineGrossAmount"] as? Number)?.toInt() ?: (qty * unitPrice)).coerceAtLeast(0)
            val conc = ((raw["concessionAllocated"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val net = ((raw["netPayableOnLine"] as? Number)?.toInt() ?: (gross - conc).coerceAtLeast(0)).coerceAtLeast(0)
            val paid = ((raw["paidAllocated"] as? Number)?.toInt() ?: net).coerceAtLeast(0)
            val bal = ((raw["balanceDueAfterLine"] as? Number)?.toInt() ?: (net - paid).coerceAtLeast(0)).coerceAtLeast(0)
            return FeeReceiptLineItem(
                lineId = lineId,
                lineType = lineType,
                monthCode = monthCode,
                headKey = headKey,
                title = title,
                quantity = qty,
                unitPrice = unitPrice,
                lineGrossAmount = gross,
                concessionAllocated = conc,
                netPayableOnLine = net,
                paidAllocated = paid,
                balanceDueAfterLine = bal,
                catalogueItemId = (raw["catalogueItemId"] as? String).orEmpty(),
                saveToCatalogue = (raw["saveToCatalogue"] as? Boolean) ?: false
            )
        }
    }
}

enum class ConcessionMode(val wireValue: String, val label: String) {
    NONE("NONE", "No Concession"),
    RUPEES("RUPEES", "Amount (₹)"),
    PERCENTAGE("PERCENTAGE", "Percent (%)");

    companion object {
        fun fromRaw(raw: String?): ConcessionMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class ConcessionScope(val wireValue: String, val label: String) {
    WHOLE_RECEIPT("WHOLE_RECEIPT", "On Whole Receipt"),
    SINGLE_LINE("SINGLE_LINE", "On Selected Line");

    companion object {
        fun fromRaw(raw: String?): ConcessionScope =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: WHOLE_RECEIPT
    }
}

enum class PaymentMode(val wireValue: String, val label: String) {
    CASH("CASH", "Cash"),
    UPI("UPI", "UPI"),
    CHEQUE("CHEQUE", "Cheque"),
    OTHER("OTHER", "Other");

    companion object {
        fun fromRaw(raw: String?): PaymentMode =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: CASH
    }
}

enum class FeeReceiptStatus(val wireValue: String, val label: String) {
    ISSUED("ISSUED", "Issued"),
    CANCELLED("CANCELLED", "Cancelled");

    companion object {
        fun fromRaw(raw: String?): FeeReceiptStatus =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: ISSUED
    }
}

data class FeeReceiptRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val receiptNumber: String,
    val deviceNodeCode: String,
    val sequenceNo: Int,
    val receiptDateIso: String, // YYYY-MM-DD
    val studentId: String,
    val studentName: String,
    val studentAdmNo: String,
    val fatherName: String,
    val className: String,
    val section: String,
    val rollNo: Int,
    val lineItems: List<FeeReceiptLineItem>,
    val totalBeforeConcession: Int,
    val concessionMode: ConcessionMode,
    val concessionScope: ConcessionScope,
    val concessionTargetLineId: String = "",
    val concessionInputValue: Double = 0.0,
    val concessionAmount: Int = 0,
    val concessionRemark: String = "",
    val concessionGivenByUid: String = "",
    val concessionGivenByName: String = "",
    val concessionApprovedByAdminUid: String = "",
    val concessionApprovedByAdminName: String = "",
    val netPayableAmount: Int,
    val amountPaid: Int,
    val balanceDueOnReceipt: Int,
    val paymentMode: PaymentMode,
    val paymentNote: String = "",
    val status: FeeReceiptStatus = FeeReceiptStatus.ISSUED,
    val receivedByUid: String,
    val receivedByName: String,
    val issuedAtMs: Long,
    val cancelledAtMs: Long = 0L,
    val cancelledByUid: String = "",
    val cancelledByName: String = "",
    val cancelReason: String = "",
    val policySnapshot: ReceiptPolicySnapshot? = null,
    val hasPendingWrites: Boolean = false
) {
    val isCancelled: Boolean get() = status == FeeReceiptStatus.CANCELLED

    fun paidMonthsSummary(): String {
        val months = lineItems.map { SessionMonthCode.shortLabelFor(it.monthCode) }.distinct()
        return months.joinToString(", ").ifBlank { "-" }
    }

    fun toCreateFirestoreMap(): Map<String, Any> = buildMap {
        put("schoolId", schoolId)
        put("session", session.trim().take(30))
        put("receiptNumber", receiptNumber.trim().take(60))
        put("deviceNodeCode", deviceNodeCode.trim().take(12))
        put("sequenceNo", sequenceNo.coerceAtLeast(1).toLong())
        put("receiptDateIso", receiptDateIso.trim().take(10))
        put("studentId", studentId)
        put("studentName", studentName.trim().take(120))
        put("studentAdmNo", studentAdmNo.trim().take(60))
        put("fatherName", fatherName.trim().take(120))
        put("className", className.trim().take(40))
        put("section", section.trim().uppercase(Locale.US).ifBlank { "A" }.take(10))
        put("rollNo", rollNo.coerceIn(1, 9999).toLong())
        put("lineItems", lineItems.map { it.toMap() })
        put("totalBeforeConcession", totalBeforeConcession.coerceAtLeast(0).toLong())
        put("concessionMode", concessionMode.wireValue)
        put("concessionScope", concessionScope.wireValue)
        put("concessionTargetLineId", concessionTargetLineId.take(64))
        put("concessionInputValue", concessionInputValue.coerceAtLeast(0.0))
        put("concessionAmount", concessionAmount.coerceAtLeast(0).toLong())
        put("concessionRemark", concessionRemark.trim().take(300))
        put("concessionGivenByUid", concessionGivenByUid.take(128))
        put("concessionGivenByName", concessionGivenByName.trim().take(120))
        put("concessionApprovedByAdminUid", concessionApprovedByAdminUid.take(128))
        put("concessionApprovedByAdminName", concessionApprovedByAdminName.trim().take(120))
        put("netPayableAmount", netPayableAmount.coerceAtLeast(0).toLong())
        put("amountPaid", amountPaid.coerceAtLeast(0).toLong())
        put("balanceDueOnReceipt", balanceDueOnReceipt.coerceAtLeast(0).toLong())
        put("paymentMode", paymentMode.wireValue)
        put("paymentNote", paymentNote.trim().take(240))
        put("status", FeeReceiptStatus.ISSUED.wireValue)
        put("receivedByUid", receivedByUid)
        put("receivedByName", receivedByName.trim().take(120))
        put("issuedAtMs", issuedAtMs.coerceAtLeast(0L))
        put("cancelledAtMs", 0L)
        put("cancelledByUid", "")
        put("cancelledByName", "")
        put("cancelReason", "")
        if (policySnapshot != null) {
            put("policySnapshot", policySnapshot.toMap())
        }
    }

    companion object {
        fun makeDocId(schoolId: String, session: String, receiptNumber: String): String =
            "frcp_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(session)}_${StableDocId.sanitizeSegment(receiptNumber)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): FeeReceiptRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val session = (data["session"] as? String)?.trim().orEmpty()
            val receiptNumber = (data["receiptNumber"] as? String)?.trim().orEmpty()
            val studentId = (data["studentId"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || session.isEmpty() || receiptNumber.isEmpty() || studentId.isEmpty()) return null

            val lines = (data["lineItems"] as? List<*>)
                ?.mapNotNull { FeeReceiptLineItem.fromMap(it as? Map<*, *>) }
                .orEmpty()

            return FeeReceiptRecord(
                id = docId,
                schoolId = schoolId,
                session = session,
                receiptNumber = receiptNumber,
                deviceNodeCode = (data["deviceNodeCode"] as? String).orEmpty().ifBlank { "A1" },
                sequenceNo = ((data["sequenceNo"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                receiptDateIso = (data["receiptDateIso"] as? String).orEmpty().ifBlank { "2026-04-01" },
                studentId = studentId,
                studentName = (data["studentName"] as? String).orEmpty(),
                studentAdmNo = (data["studentAdmNo"] as? String).orEmpty(),
                fatherName = (data["fatherName"] as? String).orEmpty(),
                className = (data["className"] as? String).orEmpty(),
                section = (data["section"] as? String).orEmpty().ifBlank { "A" },
                rollNo = ((data["rollNo"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                lineItems = lines,
                totalBeforeConcession = ((data["totalBeforeConcession"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                concessionMode = ConcessionMode.fromRaw(data["concessionMode"] as? String),
                concessionScope = ConcessionScope.fromRaw(data["concessionScope"] as? String),
                concessionTargetLineId = (data["concessionTargetLineId"] as? String).orEmpty(),
                concessionInputValue = (data["concessionInputValue"] as? Number)?.toDouble() ?: 0.0,
                concessionAmount = ((data["concessionAmount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                concessionRemark = (data["concessionRemark"] as? String).orEmpty(),
                concessionGivenByUid = (data["concessionGivenByUid"] as? String).orEmpty(),
                concessionGivenByName = (data["concessionGivenByName"] as? String).orEmpty(),
                concessionApprovedByAdminUid = (data["concessionApprovedByAdminUid"] as? String).orEmpty(),
                concessionApprovedByAdminName = (data["concessionApprovedByAdminName"] as? String).orEmpty(),
                netPayableAmount = ((data["netPayableAmount"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                amountPaid = ((data["amountPaid"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                balanceDueOnReceipt = ((data["balanceDueOnReceipt"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                paymentMode = PaymentMode.fromRaw(data["paymentMode"] as? String),
                paymentNote = (data["paymentNote"] as? String).orEmpty(),
                status = FeeReceiptStatus.fromRaw(data["status"] as? String),
                receivedByUid = (data["receivedByUid"] as? String).orEmpty(),
                receivedByName = (data["receivedByName"] as? String).orEmpty(),
                issuedAtMs = (data["issuedAtMs"] as? Number)?.toLong() ?: 0L,
                cancelledAtMs = (data["cancelledAtMs"] as? Number)?.toLong() ?: 0L,
                cancelledByUid = (data["cancelledByUid"] as? String).orEmpty(),
                cancelledByName = (data["cancelledByName"] as? String).orEmpty(),
                cancelReason = (data["cancelReason"] as? String).orEmpty(),
                policySnapshot = ReceiptPolicySnapshot.fromMap(data["policySnapshot"] as? Map<*, *>),
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class StudentFeeAccountSummary(
    val studentDocId: String,
    val student: StudentEntity,
    val usesTransport: Boolean,
    val monthRows: List<StudentFeeMonthRow>,
    val allCells: List<StudentFeeGridCell>,
    val totalScheduledFee: Int,
    val totalPaidOnGrid: Int,
    val totalConcessionOnGrid: Int,
    val totalRemainingDue: Int,
    val dueMonthsList: List<String>,
    val receipts: List<FeeReceiptRecord>,
    val activeOverride: StudentFeeOverride?,
    val previousSessionDueCell: StudentFeeGridCell? = null,
    val stockDueCells: List<StudentFeeGridCell> = emptyList(),
    val transportWarnings: List<TransportStudentAttentionFlag> = emptyList()
)

data class SelectedOptionalSaleDraft(
    val catalogueItem: OptionalFeeCatalogueItem,
    val monthCode: String,
    val quantity: Int = 1,
    val unitPrice: Int = catalogueItem.price
) {
    val totalAmount: Int get() = (quantity.coerceAtLeast(1) * unitPrice.coerceAtLeast(0)).coerceAtLeast(0)
}

data class CustomFeeChargeDraft(
    val id: String,
    val name: String,
    val amount: Int,
    val monthCode: String,
    val addToCatalogue: Boolean = false
)

data class FeePaymentDraftComputation(
    val draftLines: List<FeeReceiptLineItem>,
    val totalBeforeConcession: Int,
    val concessionAmount: Int,
    val effectiveConcessionPercent: Double,
    val requiresAdminApprovalForConcession: Boolean,
    val netPayableAmount: Int,
    val amountPaid: Int,
    val balanceDueAfterPayment: Int,
    val allocatedLines: List<FeeReceiptLineItem>,
    val validationError: String? = null
)

// ============================================================================
// PART D & PART D2: REPORTS, SEND QUEUE, PHONE NORMALISATION & NOTICES MODELS
// ============================================================================

data class DayCollectionRegisterSummary(
    val startDateIso: String,
    val endDateIso: String,
    val activeReceipts: List<FeeReceiptRecord>,
    val cancelledReceipts: List<FeeReceiptRecord>,
    val totalByMode: Map<PaymentMode, Int>,
    val totalGrossBeforeConcession: Int,
    val totalConcessionGiven: Int,
    val totalNetCollected: Int,
    val totalLateFineCollected: Int = 0,
    val totalOneTimeCollected: Int = 0,
    val totalRefundableCautionCollected: Int = 0
)

data class StudentDueCellBreakdown(
    val monthCode: String,
    val headType: FeeHeadType,
    val label: String,
    val dueAmount: Int
)

data class StudentDuesListRow(
    val schoolDocId: String,
    val schoolName: String,
    val studentDocId: String,
    val student: StudentEntity,
    val dueBreakdowns: List<StudentDueCellBreakdown>,
    val dueByHead: Map<FeeHeadType, Int>,
    val dueMonths: List<String>,
    val totalDueAmount: Int,
    val lateFineAmount: Int = 0,
    val totalWithLateFineAmount: Int = totalDueAmount + lateFineAmount
)

data class ConcessionReportRow(
    val receiptId: String,
    val receiptNumber: String,
    val receiptDateIso: String,
    val studentName: String,
    val studentAdmNo: String,
    val className: String,
    val section: String,
    val totalBeforeConcession: Int,
    val concessionAmount: Int,
    val concessionMode: ConcessionMode,
    val concessionScope: ConcessionScope,
    val remark: String,
    val givenByName: String,
    val approvedByAdminName: String
)

data class OptionalItemSalesRow(
    val itemKey: String,
    val itemName: String,
    val totalQuantitySold: Int,
    val totalGrossAmount: Int,
    val totalNetCollected: Int,
    val receiptCount: Int
)

sealed interface PhoneValidationResult {
    data class Valid(
        val e164WithPlus: String, // e.g. "+919839100001"
        val waMeDigits: String,   // e.g. "919839100001"
        val tenDigitNational: String // e.g. "9839100001"
    ) : PhoneValidationResult

    data class Invalid(val reason: String) : PhoneValidationResult
}

enum class FeeMessageType(val wireValue: String, val label: String) {
    FEE_DUE_REMINDER("FEE_DUE_REMINDER", "Fee Due Reminder"),
    FEE_RECEIPT("FEE_RECEIPT", "Fee Receipt Text"),
    GENERAL("GENERAL", "General Message"),
    TRANSPORT_DUE_REMINDER("TRANSPORT_DUE_REMINDER", "Transport Due Reminder");

    companion object {
        fun fromRaw(raw: String?): FeeMessageType =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: FEE_DUE_REMINDER
    }
}

data class FeeMessageSentLog(
    val id: String,
    val schoolId: String,
    val session: String,
    val studentId: String,
    val studentName: String,
    val className: String,
    val section: String,
    val guardianName: String,
    val normalizedMobile: String,
    val messageType: FeeMessageType,
    val contextKey: String, // e.g. "DUE_2026-11" or "RCP_RCP-2627-A1-0001" or "GEN_2026-11-23"
    val messageText: String,
    val channel: String, // "WHATSAPP" or "SMS"
    val sentByUid: String,
    val sentByName: String,
    val sentAtMs: Long,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "studentId" to studentId,
        "studentName" to studentName.trim().take(120),
        "className" to className.trim().take(40),
        "section" to section.trim().uppercase(Locale.US).ifBlank { "A" }.take(10),
        "guardianName" to guardianName.trim().take(120),
        "normalizedMobile" to normalizedMobile.trim().take(24),
        "messageType" to messageType.wireValue,
        "contextKey" to contextKey.trim().take(80),
        "messageText" to messageText.trim().take(600),
        "channel" to channel.trim().take(20),
        "sentByUid" to sentByUid,
        "sentByName" to sentByName.trim().take(120),
        "sentAtMs" to sentAtMs.coerceAtLeast(0L)
    )

    companion object {
        fun makeDeterministicId(
            schoolId: String,
            session: String,
            studentDocId: String,
            messageType: FeeMessageType,
            contextKey: String
        ): String =
            "fmsg_${StableDocId.sanitizeSegment(schoolId)}_${StableDocId.sanitizeSegment(session)}_${StableDocId.sanitizeSegment(studentDocId)}_${messageType.wireValue}_${StableDocId.sanitizeSegment(contextKey)}"

        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): FeeMessageSentLog? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val session = (data["session"] as? String)?.trim().orEmpty()
            val studentId = (data["studentId"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || session.isEmpty() || studentId.isEmpty()) return null
            return FeeMessageSentLog(
                id = docId,
                schoolId = schoolId,
                session = session,
                studentId = studentId,
                studentName = (data["studentName"] as? String).orEmpty(),
                className = (data["className"] as? String).orEmpty(),
                section = (data["section"] as? String).orEmpty().ifBlank { "A" },
                guardianName = (data["guardianName"] as? String).orEmpty(),
                normalizedMobile = (data["normalizedMobile"] as? String).orEmpty(),
                messageType = FeeMessageType.fromRaw(data["messageType"] as? String),
                contextKey = (data["contextKey"] as? String).orEmpty(),
                messageText = (data["messageText"] as? String).orEmpty(),
                channel = (data["channel"] as? String).orEmpty().ifBlank { "WHATSAPP" },
                sentByUid = (data["sentByUid"] as? String).orEmpty(),
                sentByName = (data["sentByName"] as? String).orEmpty(),
                sentAtMs = (data["sentAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

data class SendQueueGuardianRow(
    val schoolDocId: String,
    val schoolName: String,
    val studentDocId: String,
    val student: StudentEntity,
    val guardianName: String,
    val rawMobile: String,
    val phoneValidation: PhoneValidationResult,
    val dueAmount: Int,
    val dueMonthsSummary: String,
    val messageType: FeeMessageType,
    val contextKey: String,
    val messageText: String,
    val waMeUrl: String?,
    val sentLog: FeeMessageSentLog?
) {
    val isSent: Boolean get() = sentLog != null
}

data class SchoolNoticeRecord(
    val id: String,
    val schoolId: String,
    val title: String,
    val bodyText: String,
    val noticeDateIso: String,
    val createdByUid: String,
    val createdByName: String,
    val createdAtMs: Long,
    val hasPendingWrites: Boolean = false,
    val pinned: Boolean = false
) {
    fun formattedShareText(schoolName: String): String = buildString {
        if (schoolName.isNotBlank()) {
            appendLine("*$schoolName*")
        }
        appendLine("*Notice: ${title.trim()}*")
        if (noticeDateIso.isNotBlank()) {
            appendLine("Date: $noticeDateIso")
        }
        appendLine()
        append(bodyText.trim())
    }

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "title" to title.trim().take(140),
        "bodyText" to bodyText.trim().take(2000),
        "noticeDateIso" to noticeDateIso.trim().take(20),
        "createdByUid" to createdByUid,
        "createdByName" to createdByName.trim().take(120),
        "createdAtMs" to createdAtMs.coerceAtLeast(0L)
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): SchoolNoticeRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val title = (data["title"] as? String)?.trim().orEmpty()
            val bodyText = (data["bodyText"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || title.isEmpty()) return null
            return SchoolNoticeRecord(
                id = docId,
                schoolId = schoolId,
                title = title,
                bodyText = bodyText,
                noticeDateIso = (data["noticeDateIso"] as? String).orEmpty(),
                createdByUid = (data["createdByUid"] as? String).orEmpty(),
                createdByName = (data["createdByName"] as? String).orEmpty(),
                createdAtMs = (data["createdAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites,
                pinned = (data["pinned"] as? Boolean) ?: false
            )
        }
    }
}

data class FeeAuditLogRecord(
    val id: String,
    val schoolId: String,
    val session: String,
    val action: String, // e.g. RECEIPT_ISSUED, RECEIPT_CANCELLED, STRUCTURE_UPDATED, STUDENT_OVERRIDE_SAVED
    val targetId: String,
    val studentId: String = "",
    val studentName: String = "",
    val summary: String,
    val actorUid: String,
    val actorName: String,
    val clientCreatedAtMs: Long,
    val hasPendingWrites: Boolean = false
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "schoolId" to schoolId,
        "session" to session.trim().take(30),
        "action" to action.trim().take(60),
        "targetId" to targetId.trim().take(128),
        "studentId" to studentId.trim().take(128),
        "studentName" to studentName.trim().take(120),
        "summary" to summary.trim().take(400),
        "actorUid" to actorUid,
        "actorName" to actorName.trim().take(120),
        "clientCreatedAtMs" to clientCreatedAtMs.coerceAtLeast(0L)
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?, hasPendingWrites: Boolean = false): FeeAuditLogRecord? {
            if (data == null) return null
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val action = (data["action"] as? String)?.trim().orEmpty()
            if (schoolId.isEmpty() || action.isEmpty()) return null
            return FeeAuditLogRecord(
                id = docId,
                schoolId = schoolId,
                session = (data["session"] as? String).orEmpty(),
                action = action,
                targetId = (data["targetId"] as? String).orEmpty(),
                studentId = (data["studentId"] as? String).orEmpty(),
                studentName = (data["studentName"] as? String).orEmpty(),
                summary = (data["summary"] as? String).orEmpty(),
                actorUid = (data["actorUid"] as? String).orEmpty(),
                actorName = (data["actorName"] as? String).orEmpty(),
                clientCreatedAtMs = (data["clientCreatedAtMs"] as? Number)?.toLong() ?: 0L,
                hasPendingWrites = hasPendingWrites
            )
        }
    }
}

// ============================================================================
// TASK R1: SCHOOL-WIDE FEE REGISTER MODELS
// ============================================================================

enum class FeeRegisterStatusFilter(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ALL("ALL", "All Statuses", "सभी"),
    ACTIVE_ONLY("ACTIVE_ONLY", "Active Only", "सक्रिय"),
    CANCELLED_ONLY("CANCELLED_ONLY", "Cancelled Only", "रद्द")
}

enum class FeeRegisterTypeFilter(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ALL("ALL", "All Types", "सभी मद"),
    TUITION("TUITION", "Tuition", "ट्यूशन"),
    TRANSPORT("TRANSPORT", "Transport", "परिवहन"),
    ONE_TIME("ONE_TIME", "One-Time / Adm.", "एकमुश्त / प्रवेश"),
    LATE_FINE("LATE_FINE", "Late Fine", "विलंब शुल्क"),
    OTHER("OTHER", "Other / Exam", "अन्य / परीक्षा")
}

enum class FeeRegisterDatePreset(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ALL_DATES("ALL_DATES", "All Dates", "सभी तिथियाँ"),
    TODAY("TODAY", "Today", "आज"),
    THIS_WEEK("THIS_WEEK", "This Week", "इस सप्ताह"),
    THIS_MONTH("THIS_MONTH", "This Month", "इस माह"),
    CUSTOM_RANGE("CUSTOM_RANGE", "Date Range", "तिथि सीमा")
}

data class FeeRegisterRow(
    val receipt: FeeReceiptRecord,
    val resolvedStudentName: String,
    val resolvedClassSection: String,
    val resolvedFatherName: String,
    val resolvedLivePhone: String,
    val feeTypes: Set<FeeRegisterTypeFilter>
)

data class FeeRegisterSummary(
    val rows: List<FeeRegisterRow>,
    val activeReceipts: List<FeeReceiptRecord>,
    val cancelledReceipts: List<FeeReceiptRecord>,
    val totalRowCount: Int,
    val activeCount: Int,
    val cancelledCount: Int,
    val totalGrossBeforeConcession: Int,
    val totalConcessionGiven: Int,
    val totalNetCollected: Int,
    val totalCancelledAmount: Int,
    val totalByMode: Map<PaymentMode, Int>,
    val effectiveFromDateIso: String? = null,
    val effectiveToDateIso: String? = null,
    val totalLateFineCollected: Int = 0,
    val totalOneTimeCollected: Int = 0,
    val totalRefundableCautionCollected: Int = 0
)
