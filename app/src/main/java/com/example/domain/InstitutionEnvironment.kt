package com.example.domain

/**
 * Institutional operating environment selectable during organisation/campus setup
 * or switched anytime per campus:
 * - [SCHOOL]: K-12 schools with classes, sections, houses/clubs, and report cards.
 * - [COACHING]: Coaching institutes / academies with batches, tracks, and test series.
 */
enum class InstitutionEnvironment(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    SCHOOL("school", "School (K-12)", "स्कूल (K-12)"),
    COACHING("coaching", "Coaching / Academy", "कोचिंग / एकेडमी");

    companion object {
        fun fromWire(raw: String?): InstitutionEnvironment? = when (raw?.trim()?.lowercase()) {
            "school" -> SCHOOL
            "coaching" -> COACHING
            else -> null
        }
    }
}

data class InstitutionTerminology(
    val environment: InstitutionEnvironment,
    val campusSingularEn: String,
    val campusSingularHi: String,
    val campusPluralEn: String,
    val unitSingularEn: String,
    val unitSingularHi: String,
    val unitPluralEn: String,
    val unitPluralHi: String,
    val subUnitLabelEn: String,
    val subUnitLabelHi: String,
    val groupSectionLabelEn: String,
    val groupSectionLabelHi: String,
    val assessmentLabelEn: String,
    val assessmentLabelHi: String,
    val reportLabelEn: String,
    val reportLabelHi: String,
    val educatorLabelEn: String,
    val educatorLabelHi: String
)

data class CoachingBatchGroupSummary(
    val groupName: String,
    val unitNames: List<String>,
    val studentCount: Int
)

/**
 * Default batch and track structure seeded for Coaching / Test-Prep organisations.
 * Uses the standard [DefaultGroupTemplate] schema so both Room and Firestore rules
 * store batch tracks without requiring extra top-level schema keys.
 */
object CoachingTemplate {
    val allCoachingBatchGroups: List<DefaultGroupTemplate> = listOf(
        DefaultGroupTemplate(
            key = "coaching_foundation",
            name = "Foundation Track (8-10)",
            shortLabel = "Foundation",
            defaultClasses = listOf("Foundation 8", "Foundation 9", "Foundation 10"),
            defaultSubjects = listOf("Mathematics", "Science", "English", "Reasoning", "Mock Test")
        ),
        DefaultGroupTemplate(
            key = "coaching_jee",
            name = "Engineering / JEE Batches",
            shortLabel = "JEE",
            defaultClasses = listOf("JEE Morning Batch", "JEE Evening Batch", "JEE Dropper Batch"),
            defaultSubjects = listOf("Physics", "Chemistry", "Mathematics", "Grand Test")
        ),
        DefaultGroupTemplate(
            key = "coaching_neet",
            name = "Medical / NEET Batches",
            shortLabel = "NEET",
            defaultClasses = listOf("NEET Target Batch", "NEET Class 11", "NEET Class 12"),
            defaultSubjects = listOf("Physics", "Chemistry", "Biology", "NEET Test Series")
        ),
        DefaultGroupTemplate(
            key = "coaching_competitive",
            name = "Competitive & Test Series",
            shortLabel = "Test Series",
            defaultClasses = listOf("SSC / Govt Target", "Weekend Test Series", "Revision Crash Batch"),
            defaultSubjects = listOf("Quant", "Reasoning", "English", "General Awareness")
        )
    )
}

object InstitutionEnvironmentResolver {
    fun resolve(
        localOverride: InstitutionEnvironment?,
        classGroupTemplateKeys: List<String>
    ): InstitutionEnvironment {
        if (localOverride != null) return localOverride
        val hasCoachingKey = classGroupTemplateKeys.any {
            it.trim().startsWith("coaching_", ignoreCase = true)
        }
        return if (hasCoachingKey) InstitutionEnvironment.COACHING else InstitutionEnvironment.SCHOOL
    }

    fun terminology(environment: InstitutionEnvironment): InstitutionTerminology = when (environment) {
        InstitutionEnvironment.SCHOOL -> InstitutionTerminology(
            environment = InstitutionEnvironment.SCHOOL,
            campusSingularEn = "School",
            campusSingularHi = "स्कूल",
            campusPluralEn = "Schools",
            unitSingularEn = "Class",
            unitSingularHi = "कक्षा",
            unitPluralEn = "Classes",
            unitPluralHi = "कक्षाएँ",
            subUnitLabelEn = "Section",
            subUnitLabelHi = "सेक्शन",
            groupSectionLabelEn = "Houses & Clubs",
            groupSectionLabelHi = "हाउस व क्लब",
            assessmentLabelEn = "Exam & Marks",
            assessmentLabelHi = "परीक्षा व अंक",
            reportLabelEn = "Report Card",
            reportLabelHi = "रिपोर्ट कार्ड",
            educatorLabelEn = "Teacher",
            educatorLabelHi = "शिक्षक"
        )
        InstitutionEnvironment.COACHING -> InstitutionTerminology(
            environment = InstitutionEnvironment.COACHING,
            campusSingularEn = "Coaching Centre",
            campusSingularHi = "कोचिंग सेंटर",
            campusPluralEn = "Coaching Centres",
            unitSingularEn = "Batch",
            unitSingularHi = "बैच",
            unitPluralEn = "Batches",
            unitPluralHi = "बैच",
            subUnitLabelEn = "Track / Slot",
            subUnitLabelHi = "ट्रैक / स्लॉट",
            groupSectionLabelEn = "Batch Tracks",
            groupSectionLabelHi = "बैच ट्रैक",
            assessmentLabelEn = "Test Series & Scores",
            assessmentLabelHi = "टेस्ट सीरीज़ व स्कोर",
            reportLabelEn = "Progress Card",
            reportLabelHi = "प्रोग्रेस कार्ड",
            educatorLabelEn = "Faculty",
            educatorLabelHi = "फ़ैकल्टी"
        )
    }

    fun buildBatchGroupSummaries(
        groupNameToUnits: List<Pair<String, List<String>>>,
        studentUnitNames: List<String>
    ): List<CoachingBatchGroupSummary> {
        val countsByUnit = studentUnitNames
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
        return groupNameToUnits.map { (groupName, units) ->
            val totalStudents = units.sumOf { unit ->
                countsByUnit[unit.trim().lowercase()] ?: 0
            }
            CoachingBatchGroupSummary(
                groupName = groupName,
                unitNames = units,
                studentCount = totalStudents
            )
        }
    }
}
