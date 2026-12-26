package com.example.domain

import java.security.MessageDigest
import java.util.Locale
import kotlin.math.floor

/**
 * Configurable Grade boundary (e.g., A1 >= 91.0%).
 */
data class GradeBoundaryRule(
    val grade: String,
    val label: String,
    val minPercent: Double
)

/**
 * Configurable exam term weight definition (percentage contribution toward final cumulative total).
 */
data class ExamTermWeightRule(
    val examKey: String,
    val displayNameEn: String,
    val displayNameHi: String,
    val maxMarks: Int,
    val weightPercent: Int
)

/**
 * Optional Theory + Practical component split for a subject (zero hardcoded subject assumptions).
 */
data class SubjectComponentSplitRule(
    val subjectName: String,
    val theoryMaxMarks: Int,
    val practicalMaxMarks: Int,
    val minTheoryPassPercent: Int = 33,
    val minPracticalPassPercent: Int = 33
) {
    val totalMaxMarks: Int get() = (theoryMaxMarks.coerceAtLeast(0) + practicalMaxMarks.coerceAtLeast(0))
}

/**
 * Configurable grading, pass-percent per class group, term weights, and Theory+Practical splits
 * persisted per `(orgId, schoolDocId)` as JSON (preserving Room v7 schema & backwards compatibility).
 */
data class AcademicGradingStructureConfig(
    val enabled: Boolean = false,
    val defaultPassPercent: Int = 33,
    val passPercentByClassGroup: Map<String, Int> = emptyMap(),
    val gradeBoundaries: List<GradeBoundaryRule> = defaultGradeBoundaries(),
    val termWeights: List<ExamTermWeightRule> = defaultTermWeights(),
    val subjectSplits: List<SubjectComponentSplitRule> = emptyList(),
    val updatedAtMs: Long = 0L
) {
    fun rulesDigest(): String {
        val canonical = buildString {
            append(enabled).append('|')
            append(defaultPassPercent.coerceIn(1, 100)).append('|')
            passPercentByClassGroup.entries.sortedBy { it.key }.forEach { (k, v) ->
                append(k.trim().uppercase(Locale.US)).append('=').append(v.coerceIn(1, 100)).append(';')
            }
            append('|')
            gradeBoundaries.forEach { b ->
                append(b.grade.trim()).append(':').append(b.minPercent).append(';')
            }
            append('|')
            subjectSplits.sortedBy { it.subjectName.uppercase(Locale.US) }.forEach { s ->
                append(s.subjectName.trim().uppercase(Locale.US)).append(':')
                    .append(s.theoryMaxMarks).append('+').append(s.practicalMaxMarks)
                    .append('/').append(s.minTheoryPassPercent).append(',').append(s.minPracticalPassPercent).append(';')
            }
        }
        val bytes = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun defaultGradeBoundaries(): List<GradeBoundaryRule> = listOf(
            GradeBoundaryRule("A1", "Outstanding", 91.0),
            GradeBoundaryRule("A2", "Excellent", 81.0),
            GradeBoundaryRule("B1", "Very Good", 71.0),
            GradeBoundaryRule("B2", "Good", 61.0),
            GradeBoundaryRule("C1", "Satisfactory", 51.0),
            GradeBoundaryRule("C2", "Average", 41.0),
            GradeBoundaryRule("D", "Pass", 33.0),
            GradeBoundaryRule("E", "Need improvement", 0.0)
        )

        fun defaultTermWeights(): List<ExamTermWeightRule> = listOf(
            ExamTermWeightRule("UT1", "Unit Test 1", "प्रथम इकाई परीक्षा", 30, 15),
            ExamTermWeightRule("HALF_YEARLY", "Half-Yearly Exam", "अर्द्धवार्षिक परीक्षा", 70, 35),
            ExamTermWeightRule("UT2", "Unit Test 2", "द्वितीय इकाई परीक्षा", 30, 15),
            ExamTermWeightRule("ANNUAL", "Annual Exam", "वार्षिक परीक्षा", 70, 35)
        )
    }
}

enum class SplitEvaluationOutcome {
    PASS,
    FAIL,
    ABSENT,
    EXEMPT
}

data class SubjectSplitEvaluationResult(
    val subjectName: String,
    val theoryObtained: Double,
    val practicalObtained: Double,
    val totalObtained: Double,
    val totalMax: Int,
    val totalPercent: Double,
    val outcome: SplitEvaluationOutcome
)

object AcademicGradingEngine {

    fun isValidGradeScale(bands: List<GradeBoundaryRule>): Boolean {
        if (bands.size < 2) return false
        val cleaned = bands.filter { it.grade.isNotBlank() && it.minPercent.isFinite() }
        if (cleaned.size != bands.size) return false
        if (cleaned.map { it.grade.trim().uppercase(Locale.US) }.distinct().size != cleaned.size) return false
        for (i in 0 until cleaned.lastIndex) {
            if (cleaned[i].minPercent <= cleaned[i + 1].minPercent) return false
        }
        return cleaned.first().minPercent <= 100.0 && cleaned.last().minPercent == 0.0
    }

    fun effectivePassPercent(
        config: AcademicGradingStructureConfig,
        classGroupKey: String,
        legacyPassPercent: Int = 33
    ): Int {
        if (!config.enabled) return legacyPassPercent.coerceIn(1, 100)
        val normalizedKey = classGroupKey.trim().uppercase(Locale.US)
        val overrideVal = config.passPercentByClassGroup.entries
            .firstOrNull { it.key.trim().uppercase(Locale.US) == normalizedKey }
            ?.value
        return (overrideVal ?: config.defaultPassPercent).coerceIn(1, 100)
    }

    /**
     * Evaluates grade strictly consistently with [effectivePassPercent] so FAIL and Grade D never contradict.
     * Supports decimal boundary equality cleanly (HALF_UP rounding to 2 decimals before comparison).
     */
    fun calculateGradeWithConfig(
        rawPercentage: Double,
        passPercent: Int,
        config: AcademicGradingStructureConfig
    ): GradeInfo {
        if (!rawPercentage.isFinite()) return GradeInfo("E", "Need improvement")
        val pct = ReportCalculations.roundTo2Decimals(rawPercentage.coerceIn(0.0, 100.0))
        val safePass = passPercent.coerceIn(1, 100)
        if (pct + 1e-6 < safePass.toDouble()) {
            return GradeInfo("E", "Need improvement")
        }
        if (!config.enabled || !isValidGradeScale(config.gradeBoundaries)) {
            return ReportCalculations.calculateGrade(floor(pct + 0.5 + 1e-9))
        }
        val match = config.gradeBoundaries.firstOrNull { pct + 1e-6 >= it.minPercent }
            ?: config.gradeBoundaries.last()
        return if (match.grade.equals("E", ignoreCase = true) && pct + 1e-6 >= safePass.toDouble()) {
            val abovePass = config.gradeBoundaries.lastOrNull { !it.grade.equals("E", ignoreCase = true) }
            if (abovePass != null) GradeInfo(abovePass.grade, abovePass.label) else GradeInfo("D", "Pass")
        } else {
            GradeInfo(match.grade, match.label)
        }
    }

    /**
     * Evaluates a single Theory + Practical subject entry with independent component pass minimums,
     * `0`, decimal scores, `"AB"` (Absent), and `"EX"` (Exempt).
     */
    fun evaluateTheoryPracticalSplit(
        rawTheory: String,
        rawPractical: String,
        rule: SubjectComponentSplitRule
    ): SubjectSplitEvaluationResult {
        val thStr = rawTheory.trim().uppercase(Locale.US)
        val prStr = rawPractical.trim().uppercase(Locale.US)

        val thEx = thStr == "EX"
        val prEx = prStr == "EX" || rule.practicalMaxMarks <= 0
        if (thEx && (prStr == "EX" || rule.practicalMaxMarks <= 0)) {
            return SubjectSplitEvaluationResult(rule.subjectName, 0.0, 0.0, 0.0, 0, 0.0, SplitEvaluationOutcome.EXEMPT)
        }

        val thAb = thStr == "AB" || thStr == "A"
        val prAb = (prStr == "AB" || prStr == "A") && rule.practicalMaxMarks > 0
        val thVal = if (thEx || thAb) 0.0 else ReportCalculations.numericMarkValue(thStr, rule.theoryMaxMarks)
        val prVal = if (prEx || prAb || rule.practicalMaxMarks <= 0) 0.0 else ReportCalculations.numericMarkValue(prStr, rule.practicalMaxMarks)

        val effThMax = if (thEx) 0 else rule.theoryMaxMarks.coerceAtLeast(0)
        val effPrMax = if (prEx || rule.practicalMaxMarks <= 0) 0 else rule.practicalMaxMarks.coerceAtLeast(0)
        val totalMax = effThMax + effPrMax
        val totalObt = ReportCalculations.roundTo2Decimals(thVal + prVal)
        val totalPct = ReportCalculations.calculatePercentage(totalObt, totalMax.toDouble())

        if (thAb || prAb) {
            return SubjectSplitEvaluationResult(
                subjectName = rule.subjectName,
                theoryObtained = thVal,
                practicalObtained = prVal,
                totalObtained = totalObt,
                totalMax = totalMax,
                totalPercent = totalPct,
                outcome = SplitEvaluationOutcome.ABSENT
            )
        }

        val thPassed = effThMax == 0 ||
            ReportCalculations.calculatePercentage(thVal, effThMax.toDouble()) + 1e-6 >= rule.minTheoryPassPercent.toDouble()
        val prPassed = effPrMax == 0 ||
            ReportCalculations.calculatePercentage(prVal, effPrMax.toDouble()) + 1e-6 >= rule.minPracticalPassPercent.toDouble()

        val outcome = if (thPassed && prPassed) SplitEvaluationOutcome.PASS else SplitEvaluationOutcome.FAIL
        return SubjectSplitEvaluationResult(
            subjectName = rule.subjectName,
            theoryObtained = thVal,
            practicalObtained = prVal,
            totalObtained = totalObt,
            totalMax = totalMax,
            totalPercent = totalPct,
            outcome = outcome
        )
    }
}
