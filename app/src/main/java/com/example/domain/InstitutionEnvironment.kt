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
    val labelHi: String,
    val cloudWireValue: String = wireValue
) {
    SCHOOL("school", "School (K-12)", "स्कूल कक्षा 1-12", cloudWireValue = "school"),
    ACADEMY("academy", "Academic Institute", "एकेडमिक इंस्टीट्यूट", cloudWireValue = "coaching"),
    COACHING("coaching", "Coaching Centre", "कोचिंग सेंटर", cloudWireValue = "coaching");

    companion object {
        fun fromWire(raw: String?): InstitutionEnvironment? = when (raw?.trim()?.lowercase()) {
            "school" -> SCHOOL
            "academy", "academic" -> ACADEMY
            "coaching" -> COACHING
            else -> null
        }
    }
}

enum class SuiteFeatureModule(
    val wireKey: String,
    val labelEn: String,
    val labelHi: String
) {
    MARKS_EXAMS("marks", "Exams & Test Series", "परीक्षा व टेस्ट सीरीज़"),
    ATTENDANCE("attendance", "Attendance Register", "उपस्थिति रजिस्टर"),
    HOMEWORK_DPP("homework", "Homework & DPP", "होमवर्क व अभ्यास पत्र"),
    FEES_UPI("fees", "Fee Ledger & UPI QR", "फ़ीस बही व यूपीआई क्यूआर"),
    TRANSPORT_SHUTTLE("transport", "Bus & Shuttle Tracking", "बस व शटल ट्रैकिंग"),
    MESSENGER_SOCIAL("messenger", "Messenger & Social Feed", "मैसेंजर व सोशल फ़ीड"),
    CALLS_LIVE_CLASS("calls", "Audio, Video & Live Class", "ऑडियो, वीडियो व लाइव क्लास");

    companion object {
        fun defaultModulesFor(env: InstitutionEnvironment): Set<SuiteFeatureModule> = when (env) {
            InstitutionEnvironment.SCHOOL -> entries.toSet()
            InstitutionEnvironment.ACADEMY -> entries.toSet()
            InstitutionEnvironment.COACHING -> setOf(
                MARKS_EXAMS,
                ATTENDANCE,
                HOMEWORK_DPP,
                FEES_UPI,
                MESSENGER_SOCIAL,
                CALLS_LIVE_CLASS,
                TRANSPORT_SHUTTLE
            )
        }

        fun serialize(modules: Set<SuiteFeatureModule>): String =
            modules.joinToString(",") { it.wireKey }

        fun parse(raw: String?): Set<SuiteFeatureModule> {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank()) return entries.toSet()
            val mapped = clean.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.wireKey.equals(token.trim(), ignoreCase = true) } }
                .toSet()
            return mapped.ifEmpty { entries.toSet() }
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

object AcademyTemplate {
    val allAcademyGroups: List<DefaultGroupTemplate> = listOf(
        DefaultGroupTemplate(
            key = "academy_junior",
            name = "Junior Academic Wing (6-8)",
            shortLabel = "Junior Wing",
            defaultClasses = listOf("Academy Year 6", "Academy Year 7", "Academy Year 8"),
            defaultSubjects = listOf("Mathematics", "Science", "English", "Social Studies", "Computer Lab")
        ),
        DefaultGroupTemplate(
            key = "academy_senior",
            name = "Senior Academic Wing (9-12)",
            shortLabel = "Senior Wing",
            defaultClasses = listOf("Academy Year 9", "Academy Year 10", "Academy Year 11", "Academy Year 12"),
            defaultSubjects = listOf("Physics", "Chemistry", "Biology", "Mathematics", "English Core")
        ),
        DefaultGroupTemplate(
            key = "academy_practical",
            name = "Skill & Practical Labs",
            shortLabel = "Labs",
            defaultClasses = listOf("Practical & Viva Group", "Honours Seminar"),
            defaultSubjects = listOf("Project Evaluation", "Practical Assessment", "Oral / Viva")
        )
    )
}

object InstitutionEnvironmentResolver {
    fun resolve(
        localOverride: InstitutionEnvironment?,
        classGroupTemplateKeys: List<String>
    ): InstitutionEnvironment {
        val hasAcademyKey = classGroupTemplateKeys.any {
            it.trim().startsWith("academy_", ignoreCase = true)
        }
        val hasCoachingKey = classGroupTemplateKeys.any {
            it.trim().startsWith("coaching_", ignoreCase = true)
        }
        if (localOverride != null) {
            if (localOverride == InstitutionEnvironment.COACHING && hasAcademyKey && !hasCoachingKey) {
                return InstitutionEnvironment.ACADEMY
            }
            return localOverride
        }
        if (hasAcademyKey) return InstitutionEnvironment.ACADEMY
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
        InstitutionEnvironment.ACADEMY -> InstitutionTerminology(
            environment = InstitutionEnvironment.ACADEMY,
            campusSingularEn = "Academic Institute",
            campusSingularHi = "एकेडमिक इंस्टीट्यूट",
            campusPluralEn = "Academic Institutes",
            unitSingularEn = "Program",
            unitSingularHi = "प्रोग्राम",
            unitPluralEn = "Programs",
            unitPluralHi = "प्रोग्राम",
            subUnitLabelEn = "Semester / Division",
            subUnitLabelHi = "सेमेस्टर / डिवीज़न",
            groupSectionLabelEn = "Academic Wings",
            groupSectionLabelHi = "एकेडमिक विंग",
            assessmentLabelEn = "Academic Evaluations",
            assessmentLabelHi = "शैक्षणिक मूल्यांकन",
            reportLabelEn = "Academic Transcript",
            reportLabelHi = "शैक्षणिक प्रतिलिपि",
            educatorLabelEn = "Lecturer / Faculty",
            educatorLabelHi = "लेक्चरर / फ़ैकल्टी"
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
