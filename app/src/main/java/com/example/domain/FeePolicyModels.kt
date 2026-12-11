package com.example.domain

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlin.math.floor
import kotlin.math.roundToLong

// =============================================================================
// TASK 1-G-A: UNIVERSAL FEE POLICY ENGINE — DATA MODELS & SERIALIZATION
// Path: organisations/{orgId}/feePolicy/{schoolId}
// All rules default to OFF (enabled = false). All internal money amounts are in
// paise (Long, 1 Rupee = 100 paise) with explicit rounding modes.
// =============================================================================

enum class FeeRoundingMode(val wireValue: String, val labelEn: String, val labelHi: String) {
    NEAREST("NEAREST", "Nearest rupee", "निकटतम रुपया"),
    UP("UP", "Round up to next rupee", "अगले पूरे रुपये पर"),
    DOWN("DOWN", "Round down (ignore paise)", "नीचे पूरे रुपये पर (पैसे छोड़ें)");

    companion object {
        fun fromWire(raw: String?): FeeRoundingMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NEAREST
    }
}

enum class LateFineMode(val wireValue: String, val labelEn: String, val labelHi: String) {
    FLAT_ONCE("FLAT_ONCE", "Flat amount once after due date", "नियत तिथि के बाद एक बार निश्चित राशि"),
    PER_DAY("PER_DAY", "Fixed amount per day overdue", "प्रति विलंबित दिन निश्चित राशि"),
    PER_WEEK("PER_WEEK", "Fixed amount per week overdue", "प्रति विलंबित सप्ताह निश्चित राशि"),
    PER_MONTH("PER_MONTH", "Fixed amount per month overdue", "प्रति विलंबित माह निश्चित राशि"),
    PERCENT_ONCE("PERCENT_ONCE", "Percentage of overdue fee (once)", "बकाया शुल्क का प्रतिशत (एक बार)"),
    PERCENT_PER_MONTH("PERCENT_PER_MONTH", "Percentage of overdue fee per month", "प्रति माह बकाया शुल्क का प्रतिशत");

    val isPercentage: Boolean
        get() = this == PERCENT_ONCE || this == PERCENT_PER_MONTH

    companion object {
        fun fromWire(raw: String?): LateFineMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: FLAT_ONCE
    }
}

enum class LateFineCapMode(val wireValue: String, val labelEn: String, val labelHi: String) {
    NONE("NONE", "No maximum cap", "कोई अधिकतम सीमा नहीं"),
    FIXED_AMOUNT("FIXED_AMOUNT", "Fixed maximum amount", "निश्चित अधिकतम राशि"),
    PERCENT_OF_FEE("PERCENT_OF_FEE", "Percentage of overdue fee", "बकाया शुल्क का अधिकतम प्रतिशत");

    companion object {
        fun fromWire(raw: String?): LateFineCapMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

data class LateFinePolicySpec(
    val enabled: Boolean = false,
    val mode: LateFineMode = LateFineMode.FLAT_ONCE,
    val amountPaise: Long = 0L,
    val percentBps: Int = 0, // 100 bps = 1.00%
    val graceDays: Int = 0,
    val defaultDueDayOfMonth: Int = 0, // 1..28 when enabled
    val dueDayByHead: Map<String, Int> = emptyMap(),
    val maxCapMode: LateFineCapMode = LateFineCapMode.NONE,
    val maxCapPaise: Long = 0L,
    val maxCapPercentBps: Int = 0,
    val includedHeads: List<String> = emptyList(),
    val excludedHeads: List<String> = emptyList(),
    val waivableByOwnerOrAdmin: Boolean = true,
    val allowFeeEditorWaive: Boolean = false,
    val compound: Boolean = false,
    val useSchoolHolidayCalendar: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "mode" to mode.wireValue,
        "amountPaise" to amountPaise,
        "percentBps" to percentBps,
        "graceDays" to graceDays,
        "defaultDueDayOfMonth" to defaultDueDayOfMonth,
        "dueDayByHead" to dueDayByHead,
        "maxCapMode" to maxCapMode.wireValue,
        "maxCapPaise" to maxCapPaise,
        "maxCapPercentBps" to maxCapPercentBps,
        "includedHeads" to includedHeads,
        "excludedHeads" to excludedHeads,
        "waivableByOwnerOrAdmin" to waivableByOwnerOrAdmin,
        "allowFeeEditorWaive" to allowFeeEditorWaive,
        "compound" to compound,
        "useSchoolHolidayCalendar" to useSchoolHolidayCalendar
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): LateFinePolicySpec {
            if (raw == null) return LateFinePolicySpec()
            val dueByHead = (raw["dueDayByHead"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                val key = k?.toString()?.trim().orEmpty()
                val day = (v as? Number)?.toInt()
                if (key.isNotBlank() && day != null) key to day else null
            }?.toMap().orEmpty()
            return LateFinePolicySpec(
                enabled = raw["enabled"] as? Boolean ?: false,
                mode = LateFineMode.fromWire(raw["mode"] as? String),
                amountPaise = (raw["amountPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                percentBps = (raw["percentBps"] as? Number)?.toInt()?.coerceIn(0, 100_000) ?: 0,
                graceDays = (raw["graceDays"] as? Number)?.toInt()?.coerceIn(0, 365) ?: 0,
                defaultDueDayOfMonth = (raw["defaultDueDayOfMonth"] as? Number)?.toInt()?.coerceIn(0, 28) ?: 0,
                dueDayByHead = dueByHead,
                maxCapMode = LateFineCapMode.fromWire(raw["maxCapMode"] as? String),
                maxCapPaise = (raw["maxCapPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                maxCapPercentBps = (raw["maxCapPercentBps"] as? Number)?.toInt()?.coerceIn(0, 100_000) ?: 0,
                includedHeads = (raw["includedHeads"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }.orEmpty(),
                excludedHeads = (raw["excludedHeads"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }.orEmpty(),
                waivableByOwnerOrAdmin = raw["waivableByOwnerOrAdmin"] as? Boolean ?: true,
                allowFeeEditorWaive = raw["allowFeeEditorWaive"] as? Boolean ?: false,
                compound = raw["compound"] as? Boolean ?: false,
                useSchoolHolidayCalendar = raw["useSchoolHolidayCalendar"] as? Boolean ?: false
            )
        }
    }
}

enum class InstallmentStatus(val wireValue: String, val labelEn: String, val labelHi: String) {
    UPCOMING("UPCOMING", "Upcoming", "आगामी"),
    DUE("DUE", "Due", "देय"),
    OVERDUE("OVERDUE", "Overdue", "अतिदेय (विलंबित)"),
    PARTIAL("PARTIAL", "Partly Paid", "आंशिक भुगतान"),
    PAID("PAID", "Paid", "भुगतान पूर्ण")
}

enum class PartialAllocationMode(val wireValue: String, val labelEn: String, val labelHi: String) {
    OLDEST_FIRST("OLDEST_FIRST", "Oldest installment first", "सबसे पुरानी किस्त पहले"),
    MANUAL_SELECTION("MANUAL_SELECTION", "Manual selection at counter", "काउंटर पर मैनुअल चयन");

    companion object {
        fun fromWire(raw: String?): PartialAllocationMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: OLDEST_FIRST
    }
}

data class InstallmentPartSpec(
    val partIndex: Int,
    val label: String,
    val shareBps: Int = 0, // 10000 bps = 100%
    val fixedAmountPaise: Long = 0L,
    val dueDateIso: String = "",
    val coveredMonths: List<String> = emptyList()
) {
    fun toMap(): Map<String, Any> = mapOf(
        "partIndex" to partIndex,
        "label" to label.trim(),
        "shareBps" to shareBps,
        "fixedAmountPaise" to fixedAmountPaise,
        "dueDateIso" to dueDateIso.trim(),
        "coveredMonths" to coveredMonths
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): InstallmentPartSpec? {
            if (raw == null) return null
            val idx = (raw["partIndex"] as? Number)?.toInt() ?: return null
            val lbl = (raw["label"] as? String)?.trim().orEmpty()
            if (lbl.isBlank()) return null
            return InstallmentPartSpec(
                partIndex = idx,
                label = lbl,
                shareBps = (raw["shareBps"] as? Number)?.toInt()?.coerceIn(0, 10_000) ?: 0,
                fixedAmountPaise = (raw["fixedAmountPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                dueDateIso = (raw["dueDateIso"] as? String)?.trim().orEmpty(),
                coveredMonths = (raw["coveredMonths"] as? List<*>)?.mapNotNull {
                    it?.toString()?.trim()?.uppercase()?.takeIf(String::isNotBlank)
                }.orEmpty()
            )
        }
    }
}

data class InstallmentPlanSpec(
    val id: String,
    val name: String,
    val parts: List<InstallmentPartSpec> = emptyList()
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.trim(),
        "name" to name.trim(),
        "parts" to parts.map { it.toMap() }
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): InstallmentPlanSpec? {
            if (raw == null) return null
            val id = (raw["id"] as? String)?.trim().orEmpty()
            val name = (raw["name"] as? String)?.trim().orEmpty()
            if (id.isBlank() || name.isBlank()) return null
            val parts = (raw["parts"] as? List<*>)?.mapNotNull {
                InstallmentPartSpec.fromMap(it as? Map<*, *>)
            }?.sortedBy { it.partIndex }.orEmpty()
            return InstallmentPlanSpec(id = id, name = name, parts = parts)
        }
    }
}

data class InstallmentPolicySpec(
    val enabled: Boolean = false,
    val plans: List<InstallmentPlanSpec> = emptyList(),
    val classPlanAssignments: Map<String, String> = emptyMap(),
    val studentPlanAssignments: Map<String, String> = emptyMap(),
    val partialAllocationMode: PartialAllocationMode = PartialAllocationMode.OLDEST_FIRST
) {
    fun toMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "plans" to plans.map { it.toMap() },
        "classPlanAssignments" to classPlanAssignments,
        "studentPlanAssignments" to studentPlanAssignments,
        "partialAllocationMode" to partialAllocationMode.wireValue
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): InstallmentPolicySpec {
            if (raw == null) return InstallmentPolicySpec()
            val plans = (raw["plans"] as? List<*>)?.mapNotNull {
                InstallmentPlanSpec.fromMap(it as? Map<*, *>)
            }.orEmpty()
            val classMap = (raw["classPlanAssignments"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                val cls = k?.toString()?.trim().orEmpty()
                val pid = v?.toString()?.trim().orEmpty()
                if (cls.isNotBlank() && pid.isNotBlank()) cls to pid else null
            }?.toMap().orEmpty()
            val stuMap = (raw["studentPlanAssignments"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                val sid = k?.toString()?.trim().orEmpty()
                val pid = v?.toString()?.trim().orEmpty()
                if (sid.isNotBlank() && pid.isNotBlank()) sid to pid else null
            }?.toMap().orEmpty()
            return InstallmentPolicySpec(
                enabled = raw["enabled"] as? Boolean ?: false,
                plans = plans,
                classPlanAssignments = classMap,
                studentPlanAssignments = stuMap,
                partialAllocationMode = PartialAllocationMode.fromWire(raw["partialAllocationMode"] as? String)
            )
        }
    }
}

data class ComputedInstallmentPart(
    val planId: String,
    val planName: String,
    val partIndex: Int,
    val label: String,
    val dueDateIso: String,
    val coveredMonths: List<String>,
    val scheduledPaise: Long,
    val discountPaise: Long,
    val netPayablePaise: Long,
    val paidPaise: Long,
    val remainingDuePaise: Long,
    val lateFinePaise: Long,
    val status: InstallmentStatus
)

enum class PolicyDiscountValueMode(val wireValue: String, val labelEn: String, val labelHi: String) {
    PERCENT("PERCENT", "Percentage (%)", "प्रतिशत (%)"),
    FLAT_PAISE("FLAT_PAISE", "Fixed Rupee Amount (₹)", "निश्चित राशि (₹)");

    companion object {
        fun fromWire(raw: String?): PolicyDiscountValueMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: PERCENT
    }
}

enum class SiblingDetectionMode(val wireValue: String, val labelEn: String, val labelHi: String) {
    EXPLICIT_AND_MOBILE_SUGGESTION(
        "EXPLICIT_AND_MOBILE_SUGGESTION",
        "Explicit sibling link + guardian mobile suggestion",
        "सिबलिंग लिंक + अभिभावक मोबाइल सुझाव"
    ),
    EXPLICIT_LINK_ONLY(
        "EXPLICIT_LINK_ONLY",
        "Explicit sibling link only",
        "केवल स्पष्ट सिबलिंग लिंक"
    ),
    SAME_GUARDIAN_MOBILE(
        "SAME_GUARDIAN_MOBILE",
        "Same guardian mobile (suggestion requires confirmation)",
        "समान अभिभावक मोबाइल (पुष्टि आवश्यक)"
    ),
    SAME_FATHER_AND_ADDRESS(
        "SAME_FATHER_AND_ADDRESS",
        "Same father name + address (suggestion requires confirmation)",
        "समान पिता का नाम व पता (पुष्टि आवश्यक)"
    );

    companion object {
        fun fromWire(raw: String?): SiblingDetectionMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) }
                ?: EXPLICIT_AND_MOBILE_SUGGESTION
    }
}

enum class SiblingRecipientOrder(val wireValue: String, val labelEn: String, val labelHi: String) {
    YOUNGER("YOUNGER", "Younger child(ren) receive discount", "छोटे भाई/बहन को छूट"),
    ELDER("ELDER", "Elder child(ren) receive discount", "बड़े भाई/बहन को छूट"),
    ALL_AFTER_FIRST("ALL_AFTER_FIRST", "All children after 1st child (by admission order)", "पहले बच्चे के बाद सभी को (प्रवेश क्रम से)");

    companion object {
        fun fromWire(raw: String?): SiblingRecipientOrder =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: YOUNGER
    }
}

enum class DiscountStackingMode(val wireValue: String, val labelEn: String, val labelHi: String) {
    STACK("STACK", "Stack both discounts (up to school cap)", "दोनों छूट जोड़ें (अधिकतम सीमा तक)"),
    BEST_OF("BEST_OF", "Apply whichever discount is higher (Best-of)", "जो छूट अधिक हो वही लागू करें"),
    FIRST_ONLY("FIRST_ONLY", "Sibling discount only if no scholarship", "केवल पहली लागू छूट");

    companion object {
        fun fromWire(raw: String?): DiscountStackingMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: BEST_OF
    }
}

data class SiblingDiscountTier(
    val siblingOrder: Int, // 2 = 2nd child, 3 = 3rd child, 4 = 4th+ child
    val mode: PolicyDiscountValueMode = PolicyDiscountValueMode.PERCENT,
    val percentBps: Int = 0,
    val flatAmountPaise: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "siblingOrder" to siblingOrder,
        "mode" to mode.wireValue,
        "percentBps" to percentBps,
        "flatAmountPaise" to flatAmountPaise
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): SiblingDiscountTier? {
            if (raw == null) return null
            val order = (raw["siblingOrder"] as? Number)?.toInt()?.coerceIn(2, 10) ?: return null
            return SiblingDiscountTier(
                siblingOrder = order,
                mode = PolicyDiscountValueMode.fromWire(raw["mode"] as? String),
                percentBps = (raw["percentBps"] as? Number)?.toInt()?.coerceIn(0, 10_000) ?: 0,
                flatAmountPaise = (raw["flatAmountPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            )
        }
    }
}

data class SiblingDiscountPolicySpec(
    val enabled: Boolean = false,
    val detectionMode: SiblingDetectionMode = SiblingDetectionMode.EXPLICIT_AND_MOBILE_SUGGESTION,
    val tiers: List<SiblingDiscountTier> = emptyList(),
    val applicableHeads: List<String> = emptyList(),
    val recipientOrder: SiblingRecipientOrder = SiblingRecipientOrder.YOUNGER,
    val stackingMode: DiscountStackingMode = DiscountStackingMode.BEST_OF
) {
    fun toMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "detectionMode" to detectionMode.wireValue,
        "tiers" to tiers.map { it.toMap() },
        "applicableHeads" to applicableHeads,
        "recipientOrder" to recipientOrder.wireValue,
        "stackingMode" to stackingMode.wireValue
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): SiblingDiscountPolicySpec {
            if (raw == null) return SiblingDiscountPolicySpec()
            val tiers = (raw["tiers"] as? List<*>)?.mapNotNull {
                SiblingDiscountTier.fromMap(it as? Map<*, *>)
            }?.sortedBy { it.siblingOrder }.orEmpty()
            return SiblingDiscountPolicySpec(
                enabled = raw["enabled"] as? Boolean ?: false,
                detectionMode = SiblingDetectionMode.fromWire(raw["detectionMode"] as? String),
                tiers = tiers,
                applicableHeads = (raw["applicableHeads"] as? List<*>)?.mapNotNull {
                    it?.toString()?.trim()?.takeIf(String::isNotBlank)
                }.orEmpty(),
                recipientOrder = SiblingRecipientOrder.fromWire(raw["recipientOrder"] as? String),
                stackingMode = DiscountStackingMode.fromWire(raw["stackingMode"] as? String)
            )
        }
    }
}

data class SiblingSuggestionInfo(
    val isExplicitlyLinked: Boolean,
    val isSuggestedByHeuristic: Boolean,
    val matchedSiblings: List<String>, // Student names for internal staff display only
    val matchedSiblingDocIds: List<String>,
    val computedSiblingOrder: Int, // 1 = 1st child, 2 = 2nd child, etc.
    val eligibleTier: SiblingDiscountTier?,
    val estimatedDiscountPaise: Long
)

data class ConcessionTypeSpec(
    val id: String,
    val name: String,
    val mode: PolicyDiscountValueMode = PolicyDiscountValueMode.PERCENT,
    val percentBps: Int = 0,
    val flatAmountPaise: Long = 0L,
    val applicableHeads: List<String> = emptyList(),
    val validitySession: String = "",
    val validFromDateIso: String = "",
    val validToDateIso: String = "",
    val requiresApproval: Boolean = true
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.trim(),
        "name" to name.trim(),
        "mode" to mode.wireValue,
        "percentBps" to percentBps,
        "flatAmountPaise" to flatAmountPaise,
        "applicableHeads" to applicableHeads,
        "validitySession" to validitySession.trim(),
        "validFromDateIso" to validFromDateIso.trim(),
        "validToDateIso" to validToDateIso.trim(),
        "requiresApproval" to requiresApproval
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): ConcessionTypeSpec? {
            if (raw == null) return null
            val id = (raw["id"] as? String)?.trim().orEmpty()
            val name = (raw["name"] as? String)?.trim().orEmpty()
            if (id.isBlank() || name.isBlank()) return null
            return ConcessionTypeSpec(
                id = id,
                name = name,
                mode = PolicyDiscountValueMode.fromWire(raw["mode"] as? String),
                percentBps = (raw["percentBps"] as? Number)?.toInt()?.coerceIn(0, 10_000) ?: 0,
                flatAmountPaise = (raw["flatAmountPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                applicableHeads = (raw["applicableHeads"] as? List<*>)?.mapNotNull {
                    it?.toString()?.trim()?.takeIf(String::isNotBlank)
                }.orEmpty(),
                validitySession = (raw["validitySession"] as? String)?.trim().orEmpty(),
                validFromDateIso = (raw["validFromDateIso"] as? String)?.trim().orEmpty(),
                validToDateIso = (raw["validToDateIso"] as? String)?.trim().orEmpty(),
                requiresApproval = raw["requiresApproval"] as? Boolean ?: true
            )
        }
    }
}

data class StudentConcessionAssignment(
    val studentId: String,
    val concessionTypeId: String,
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val reason: String = "",
    val documentRefId: String = "",
    val assignedDateIso: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "studentId" to studentId.trim(),
        "concessionTypeId" to concessionTypeId.trim(),
        "approvedByUid" to approvedByUid.trim(),
        "approvedByName" to approvedByName.trim(),
        "reason" to reason.trim(),
        "documentRefId" to documentRefId.trim(),
        "assignedDateIso" to assignedDateIso.trim()
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): StudentConcessionAssignment? {
            if (raw == null) return null
            val sid = (raw["studentId"] as? String)?.trim().orEmpty()
            val cid = (raw["concessionTypeId"] as? String)?.trim().orEmpty()
            if (sid.isBlank() || cid.isBlank()) return null
            return StudentConcessionAssignment(
                studentId = sid,
                concessionTypeId = cid,
                approvedByUid = (raw["approvedByUid"] as? String)?.trim().orEmpty(),
                approvedByName = (raw["approvedByName"] as? String)?.trim().orEmpty(),
                reason = (raw["reason"] as? String)?.trim().orEmpty(),
                documentRefId = (raw["documentRefId"] as? String)?.trim().orEmpty(),
                assignedDateIso = (raw["assignedDateIso"] as? String)?.trim().orEmpty()
            )
        }
    }
}

data class ConcessionPolicySpec(
    val enabled: Boolean = false,
    val types: List<ConcessionTypeSpec> = emptyList(),
    val studentAssignments: Map<String, StudentConcessionAssignment> = emptyMap(),
    val maxDiscountCapPercent: Int = 100
) {
    fun toMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "types" to types.map { it.toMap() },
        "studentAssignments" to studentAssignments.mapValues { (_, v) -> v.toMap() },
        "maxDiscountCapPercent" to maxDiscountCapPercent.coerceIn(1, 100)
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): ConcessionPolicySpec {
            if (raw == null) return ConcessionPolicySpec()
            val types = (raw["types"] as? List<*>)?.mapNotNull {
                ConcessionTypeSpec.fromMap(it as? Map<*, *>)
            }.orEmpty()
            val assignments = (raw["studentAssignments"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                val key = k?.toString()?.trim().orEmpty()
                val parsed = StudentConcessionAssignment.fromMap(v as? Map<*, *>)
                if (key.isNotBlank() && parsed != null) key to parsed else null
            }?.toMap().orEmpty()
            return ConcessionPolicySpec(
                enabled = raw["enabled"] as? Boolean ?: false,
                types = types,
                studentAssignments = assignments,
                maxDiscountCapPercent = (raw["maxDiscountCapPercent"] as? Number)?.toInt()?.coerceIn(1, 100) ?: 100
            )
        }
    }
}

enum class OneTimeStudentApplicability(val wireValue: String, val labelEn: String, val labelHi: String) {
    NEW_ONLY("NEW_ONLY", "New admissions only", "केवल नए प्रवेश वाले छात्र"),
    OLD_ONLY("OLD_ONLY", "Existing / promoted students only", "केवल पुराने / प्रमोटेड छात्र"),
    ALL("ALL", "All students", "सभी छात्र");

    companion object {
        fun fromWire(raw: String?): OneTimeStudentApplicability =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NEW_ONLY
    }
}

data class OneTimeFeeHeadSpec(
    val id: String,
    val name: String,
    val defaultAmountPaise: Long = 0L,
    val amountByClassPaise: Map<String, Long> = emptyMap(),
    val studentApplicability: OneTimeStudentApplicability = OneTimeStudentApplicability.NEW_ONLY,
    val refundable: Boolean = false
) {
    fun headKey(): String = "$ONE_TIME_HEAD_PREFIX${id.trim()}"

    fun resolveAmountPaiseForClass(className: String, aliasSet: NameAliasSet = NameAliasSet.EMPTY): Long {
        val trimCls = className.trim()
        amountByClassPaise[trimCls]?.let { return it }
        amountByClassPaise.entries.firstOrNull { (k, _) ->
            aliasSet.classesMatch(k, trimCls)
        }?.value?.let { return it }
        return defaultAmountPaise
    }

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.trim(),
        "name" to name.trim(),
        "defaultAmountPaise" to defaultAmountPaise,
        "amountByClassPaise" to amountByClassPaise,
        "studentApplicability" to studentApplicability.wireValue,
        "refundable" to refundable
    )

    companion object {
        const val ONE_TIME_HEAD_PREFIX = "ONETIME_"

        fun fromMap(raw: Map<*, *>?): OneTimeFeeHeadSpec? {
            if (raw == null) return null
            val id = (raw["id"] as? String)?.trim().orEmpty()
            val name = (raw["name"] as? String)?.trim().orEmpty()
            if (id.isBlank() || name.isBlank()) return null
            val byClass = (raw["amountByClassPaise"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                val cls = k?.toString()?.trim().orEmpty()
                val amt = (v as? Number)?.toLong()?.coerceAtLeast(0L)
                if (cls.isNotBlank() && amt != null) cls to amt else null
            }?.toMap().orEmpty()
            return OneTimeFeeHeadSpec(
                id = id,
                name = name,
                defaultAmountPaise = (raw["defaultAmountPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                amountByClassPaise = byClass,
                studentApplicability = OneTimeStudentApplicability.fromWire(raw["studentApplicability"] as? String),
                refundable = raw["refundable"] as? Boolean ?: false
            )
        }
    }
}

data class OneTimeAdmissionFeePolicySpec(
    val enabled: Boolean = false,
    val heads: List<OneTimeFeeHeadSpec> = emptyList()
) {
    fun toMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "heads" to heads.map { it.toMap() }
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): OneTimeAdmissionFeePolicySpec {
            if (raw == null) return OneTimeAdmissionFeePolicySpec()
            val heads = (raw["heads"] as? List<*>)?.mapNotNull {
                OneTimeFeeHeadSpec.fromMap(it as? Map<*, *>)
            }.orEmpty()
            return OneTimeAdmissionFeePolicySpec(
                enabled = raw["enabled"] as? Boolean ?: false,
                heads = heads
            )
        }
    }
}

enum class OneTimeFeeCollectionState(val wireValue: String, val labelEn: String, val labelHi: String) {
    NOT_APPLICABLE("NOT_APPLICABLE", "Not applicable", "लागू नहीं"),
    DUE("DUE", "Due (Collect once)", "देय (एक बार लें)"),
    PARTIAL("PARTIAL", "Partly paid", "आंशिक भुगतान"),
    ALREADY_PAID("ALREADY_PAID", "Already paid", "भुगतान हो चुका है")
}

data class ComputedOneTimeFeeHeadStatus(
    val head: OneTimeFeeHeadSpec,
    val headKey: String,
    val isApplicableToStudent: Boolean,
    val scheduledPaise: Long,
    val paidPaise: Long,
    val remainingPaise: Long,
    val state: OneTimeFeeCollectionState,
    val paidInReceiptNumbers: List<String> = emptyList()
)

data class ReceiptPolicySnapshot(
    val policyVersion: Int = 1,
    val policyEffectiveFromIso: String = "",
    val basePaise: Long = 0L,
    val siblingDiscountPaise: Long = 0L,
    val concessionPaise: Long = 0L,
    val concessionTypeId: String = "",
    val concessionTypeName: String = "",
    val lateFineComputedPaise: Long = 0L,
    val lateFineChargedPaise: Long = 0L,
    val lateFineWaivedPaise: Long = 0L,
    val lateFineWaiveReason: String = "",
    val lateFineWaivedByUid: String = "",
    val lateFineWaivedByName: String = "",
    val oneTimeHeadIds: List<String> = emptyList(),
    val oneTimeTotalPaise: Long = 0L,
    val refundableCautionPaise: Long = 0L,
    val installmentPlanId: String = ""
) {
    val hasAnyPolicyEffect: Boolean
        get() = siblingDiscountPaise > 0L ||
            concessionPaise > 0L ||
            lateFineComputedPaise > 0L ||
            lateFineChargedPaise > 0L ||
            lateFineWaivedPaise > 0L ||
            oneTimeHeadIds.isNotEmpty() ||
            refundableCautionPaise > 0L ||
            installmentPlanId.isNotBlank()

    fun toMap(): Map<String, Any> = mapOf(
        "policyVersion" to policyVersion,
        "policyEffectiveFromIso" to policyEffectiveFromIso.trim(),
        "basePaise" to basePaise,
        "siblingDiscountPaise" to siblingDiscountPaise,
        "concessionPaise" to concessionPaise,
        "concessionTypeId" to concessionTypeId.trim(),
        "concessionTypeName" to concessionTypeName.trim(),
        "lateFineComputedPaise" to lateFineComputedPaise,
        "lateFineChargedPaise" to lateFineChargedPaise,
        "lateFineWaivedPaise" to lateFineWaivedPaise,
        "lateFineWaiveReason" to lateFineWaiveReason.trim(),
        "lateFineWaivedByUid" to lateFineWaivedByUid.trim(),
        "lateFineWaivedByName" to lateFineWaivedByName.trim(),
        "oneTimeHeadIds" to oneTimeHeadIds,
        "oneTimeTotalPaise" to oneTimeTotalPaise,
        "refundableCautionPaise" to refundableCautionPaise,
        "installmentPlanId" to installmentPlanId.trim()
    )

    companion object {
        fun fromMap(raw: Map<*, *>?): ReceiptPolicySnapshot? {
            if (raw == null || raw.isEmpty()) return null
            return ReceiptPolicySnapshot(
                policyVersion = (raw["policyVersion"] as? Number)?.toInt() ?: 1,
                policyEffectiveFromIso = (raw["policyEffectiveFromIso"] as? String)?.trim().orEmpty(),
                basePaise = (raw["basePaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                siblingDiscountPaise = (raw["siblingDiscountPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                concessionPaise = (raw["concessionPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                concessionTypeId = (raw["concessionTypeId"] as? String)?.trim().orEmpty(),
                concessionTypeName = (raw["concessionTypeName"] as? String)?.trim().orEmpty(),
                lateFineComputedPaise = (raw["lateFineComputedPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                lateFineChargedPaise = (raw["lateFineChargedPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                lateFineWaivedPaise = (raw["lateFineWaivedPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                lateFineWaiveReason = (raw["lateFineWaiveReason"] as? String)?.trim().orEmpty(),
                lateFineWaivedByUid = (raw["lateFineWaivedByUid"] as? String)?.trim().orEmpty(),
                lateFineWaivedByName = (raw["lateFineWaivedByName"] as? String)?.trim().orEmpty(),
                oneTimeHeadIds = (raw["oneTimeHeadIds"] as? List<*>)?.mapNotNull {
                    it?.toString()?.trim()?.takeIf(String::isNotBlank)
                }.orEmpty(),
                oneTimeTotalPaise = (raw["oneTimeTotalPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                refundableCautionPaise = (raw["refundableCautionPaise"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                installmentPlanId = (raw["installmentPlanId"] as? String)?.trim().orEmpty()
            )
        }
    }
}

/**
 * Root document stored at `organisations/{orgId}/feePolicy/{schoolId}`.
 * Every rule group defaults to `enabled = false` (`ALL_OFF`).
 */
data class FeePolicyConfig(
    val id: String,
    val schoolId: String,
    val schemaVersion: Int = 1,
    val policyRevision: Int = 1,
    val effectiveFromDateIso: String = "",
    val roundingMode: FeeRoundingMode = FeeRoundingMode.NEAREST,
    val lateFinePolicy: LateFinePolicySpec = LateFinePolicySpec(),
    val installmentPolicy: InstallmentPolicySpec = InstallmentPolicySpec(),
    val siblingDiscountPolicy: SiblingDiscountPolicySpec = SiblingDiscountPolicySpec(),
    val concessionPolicy: ConcessionPolicySpec = ConcessionPolicySpec(),
    val oneTimeAdmissionPolicy: OneTimeAdmissionFeePolicySpec = OneTimeAdmissionFeePolicySpec(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val clientEditedAtMs: Long = 0L,
    val hasPendingWrites: Boolean = false,
    val parentPolicyNote: String = ""
) {
    val isAllOff: Boolean
        get() = !lateFinePolicy.enabled &&
            !installmentPolicy.enabled &&
            !siblingDiscountPolicy.enabled &&
            !concessionPolicy.enabled &&
            !oneTimeAdmissionPolicy.enabled

    fun toFirestoreMap(includeCreatedAt: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "schoolId" to schoolId.trim(),
            "schemaVersion" to schemaVersion,
            "policyRevision" to policyRevision.coerceAtLeast(1),
            "effectiveFromDateIso" to effectiveFromDateIso.trim(),
            "roundingMode" to roundingMode.wireValue,
            "lateFinePolicy" to lateFinePolicy.toMap(),
            "installmentPolicy" to installmentPolicy.toMap(),
            "siblingDiscountPolicy" to siblingDiscountPolicy.toMap(),
            "concessionPolicy" to concessionPolicy.toMap(),
            "oneTimeAdmissionPolicy" to oneTimeAdmissionPolicy.toMap(),
            "updatedByUid" to updatedByUid.trim(),
            "updatedByName" to updatedByName.trim(),
            "clientEditedAtMs" to clientEditedAtMs,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) {
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val LATE_FINE_HEAD_KEY = "LATE_FINE"

        fun docId(schoolId: String): String = schoolId.trim()

        fun allOff(schoolId: String): FeePolicyConfig = FeePolicyConfig(
            id = docId(schoolId),
            schoolId = schoolId.trim()
        )

        fun defaultOff(schoolId: String): FeePolicyConfig = allOff(schoolId)

        fun buildDefault(schoolId: String): FeePolicyConfig = allOff(schoolId)

        fun fromMap(id: String, raw: Map<String, Any?>, hasPendingWrites: Boolean = false): FeePolicyConfig {
            val schoolId = (raw["schoolId"] as? String)?.trim().orEmpty().ifBlank { id }
            val editedMs = (raw["clientEditedAtMs"] as? Number)?.toLong()
                ?: (raw["updatedAt"] as? Timestamp)?.toDate()?.time
                ?: 0L
            return FeePolicyConfig(
                id = id,
                schoolId = schoolId,
                schemaVersion = (raw["schemaVersion"] as? Number)?.toInt() ?: 1,
                policyRevision = (raw["policyRevision"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1,
                effectiveFromDateIso = (raw["effectiveFromDateIso"] as? String)?.trim().orEmpty(),
                roundingMode = FeeRoundingMode.fromWire(raw["roundingMode"] as? String),
                lateFinePolicy = LateFinePolicySpec.fromMap(raw["lateFinePolicy"] as? Map<*, *>),
                installmentPolicy = InstallmentPolicySpec.fromMap(raw["installmentPolicy"] as? Map<*, *>),
                siblingDiscountPolicy = SiblingDiscountPolicySpec.fromMap(raw["siblingDiscountPolicy"] as? Map<*, *>),
                concessionPolicy = ConcessionPolicySpec.fromMap(raw["concessionPolicy"] as? Map<*, *>),
                oneTimeAdmissionPolicy = OneTimeAdmissionFeePolicySpec.fromMap(raw["oneTimeAdmissionPolicy"] as? Map<*, *>),
                updatedByUid = (raw["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (raw["updatedByName"] as? String)?.trim().orEmpty(),
                clientEditedAtMs = editedMs,
                hasPendingWrites = hasPendingWrites,
                parentPolicyNote = (raw["parentPolicyNote"] as? String)?.trim().orEmpty()
            )
        }

        fun rupeesToPaise(rupees: Int): Long = rupees.toLong() * 100L

        fun rupeesToPaise(rupees: Long): Long = rupees * 100L

        fun roundPaiseToWholeRupeePaise(paise: Long, mode: FeeRoundingMode): Long {
            if (paise <= 0L) return 0L
            val rem = paise % 100L
            if (rem == 0L) return paise
            val base = (paise / 100L) * 100L
            return when (mode) {
                FeeRoundingMode.NEAREST -> if (rem >= 50L) base + 100L else base
                FeeRoundingMode.UP -> base + 100L
                FeeRoundingMode.DOWN -> base
            }
        }

        fun paiseToWholeRupees(paise: Long, mode: FeeRoundingMode = FeeRoundingMode.NEAREST): Int =
            (roundPaiseToWholeRupeePaise(paise, mode) / 100L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    }
}

data class FeePolicyLineEvaluation(
    val lineId: String,
    val headKey: String,
    val title: String,
    val monthCode: String,
    val dueDateIso: String,
    val basePaise: Long,
    val siblingDiscountPaise: Long,
    val scholarshipConcessionPaise: Long,
    val netBeforeFinePaise: Long,
    val overdueDays: Int,
    val lateFinePaise: Long,
    val totalNetWithFinePaise: Long,
    val isRefundableOneTime: Boolean = false
) {
    val baseRupees: Int get() = (basePaise / 100L).toInt()
    val siblingDiscountRupees: Int get() = (siblingDiscountPaise / 100L).toInt()
    val scholarshipConcessionRupees: Int get() = (scholarshipConcessionPaise / 100L).toInt()
    val netBeforeFineRupees: Int get() = (netBeforeFinePaise / 100L).toInt()
    val lateFineRupees: Int get() = (lateFinePaise / 100L).toInt()
    val totalNetWithFineRupees: Int get() = (totalNetWithFinePaise / 100L).toInt()
}

data class FeePolicyCalculationResult(
    val policyVersion: Int,
    val policyEffectiveFromIso: String,
    val roundingMode: FeeRoundingMode,
    val lineEvaluations: List<FeePolicyLineEvaluation>,
    val baseTotalPaise: Long,
    val siblingDiscountTotalPaise: Long,
    val scholarshipConcessionTotalPaise: Long,
    val combinedAutoDiscountPaise: Long,
    val manualReceiptConcessionPaise: Long,
    val totalDiscountPaise: Long,
    val netFeeBeforeFinePaise: Long,
    val lateFineComputedPaise: Long,
    val lateFineWaivedPaise: Long,
    val lateFineChargedPaise: Long,
    val oneTimeFeeTotalPaise: Long,
    val refundableCautionTotalPaise: Long,
    val netPayableTotalPaise: Long,
    val amountPaidAllocatedPaise: Long,
    val balanceRemainingPaise: Long,
    val siblingSuggestion: SiblingSuggestionInfo? = null,
    val siblingDiscountApplied: Boolean = false,
    val appliedConcessionType: ConcessionTypeSpec? = null,
    val installments: List<ComputedInstallmentPart> = emptyList(),
    val oneTimeFeeStatuses: List<ComputedOneTimeFeeHeadStatus> = emptyList()
) {
    val baseTotalRupees: Int get() = (baseTotalPaise / 100L).toInt()
    val siblingDiscountTotalRupees: Int get() = (siblingDiscountTotalPaise / 100L).toInt()
    val scholarshipConcessionTotalRupees: Int get() = (scholarshipConcessionTotalPaise / 100L).toInt()
    val combinedAutoDiscountRupees: Int get() = (combinedAutoDiscountPaise / 100L).toInt()
    val totalDiscountRupees: Int get() = (totalDiscountPaise / 100L).toInt()
    val netFeeBeforeFineRupees: Int get() = (netFeeBeforeFinePaise / 100L).toInt()
    val lateFineComputedRupees: Int get() = (lateFineComputedPaise / 100L).toInt()
    val lateFineWaivedRupees: Int get() = (lateFineWaivedPaise / 100L).toInt()
    val lateFineChargedRupees: Int get() = (lateFineChargedPaise / 100L).toInt()
    val oneTimeFeeTotalRupees: Int get() = (oneTimeFeeTotalPaise / 100L).toInt()
    val refundableCautionTotalRupees: Int get() = (refundableCautionTotalPaise / 100L).toInt()
    val netPayableTotalRupees: Int get() = (netPayableTotalPaise / 100L).toInt()
    val amountPaidAllocatedRupees: Int get() = (amountPaidAllocatedPaise / 100L).toInt()
    val balanceRemainingRupees: Int get() = (balanceRemainingPaise / 100L).toInt()
}

data class FeePolicyValidationIssue(
    val sectionKey: String,
    val fieldKey: String,
    val messageEn: String,
    val messageHi: String,
    val isBlocking: Boolean = true
)
