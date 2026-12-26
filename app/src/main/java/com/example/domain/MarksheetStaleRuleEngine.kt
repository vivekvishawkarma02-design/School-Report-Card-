package com.example.domain

import java.security.MessageDigest

enum class MarksheetStaleReason {
    NONE,
    MARKS_CHANGED,
    RULES_CHANGED,
    MARKS_AND_RULES_CHANGED
}

data class MarksheetStaleStatus(
    val isStale: Boolean,
    val reason: MarksheetStaleReason
)

/**
 * D5B-4: Extends marksheet staleness detection beyond marks hash so changes in grading rules,
 * class-group pass percentages, or Subject splits also mark issued cards as Outdated / "अद्यतन नहीं".
 */
object MarksheetStaleRuleEngine {

    fun computeCombinedRulesDigest(
        passPercent: Int,
        gradingConfig: AcademicGradingStructureConfig
    ): String {
        val raw = "pass=${passPercent.coerceIn(1, 100)}|${gradingConfig.rulesDigest()}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }

    fun evaluateStaleness(
        record: MarksheetRegisterRecord,
        liveSubjects: List<String>,
        liveMarksBySubjectAndKey: Map<Pair<String, String>, String>,
        staleRuleFlagEnabled: Boolean,
        storedRulesDigest: String?,
        currentRulesDigest: String
    ): MarksheetStaleStatus {
        if (!record.isIssued) return MarksheetStaleStatus(false, MarksheetStaleReason.NONE)
        val marksChanged = MarksheetRegisterEngine.hasMarksChangedSinceIssue(
            record = record,
            liveSubjects = liveSubjects,
            liveMarksBySubjectAndKey = liveMarksBySubjectAndKey
        )
        val rulesChanged = staleRuleFlagEnabled &&
            !storedRulesDigest.isNullOrBlank() &&
            storedRulesDigest != currentRulesDigest
        val reason = when {
            marksChanged && rulesChanged -> MarksheetStaleReason.MARKS_AND_RULES_CHANGED
            marksChanged -> MarksheetStaleReason.MARKS_CHANGED
            rulesChanged -> MarksheetStaleReason.RULES_CHANGED
            else -> MarksheetStaleReason.NONE
        }
        return MarksheetStaleStatus(
            isStale = reason != MarksheetStaleReason.NONE,
            reason = reason
        )
    }

    fun outdatedBadgeText(reason: MarksheetStaleReason, isHindi: Boolean): String = when (reason) {
        MarksheetStaleReason.RULES_CHANGED -> if (isHindi) {
            "अद्यतन नहीं: ग्रेडिंग/उत्तीर्ण नियम बदले हैं — पुनः जारी करें"
        } else {
            "Outdated: Grading or pass rules changed since issue — Re-issue recommended"
        }
        MarksheetStaleReason.MARKS_AND_RULES_CHANGED -> if (isHindi) {
            "अद्यतन नहीं: अंक व ग्रेडिंग नियम दोनों बदले हैं — पुनः जारी करें"
        } else {
            "Outdated: Marks and grading rules both changed since issue — Re-issue"
        }
        MarksheetStaleReason.MARKS_CHANGED -> if (isHindi) {
            "अद्यतन नहीं: अंक बदले गए हैं — पुनः जारी करें"
        } else {
            "Outdated: Marks changed after issue — Re-issue recommended"
        }
        MarksheetStaleReason.NONE -> ""
    }
}
