package com.example.domain

import java.util.Locale

// =============================================================================
// 1. TEACHER OFFLINE QUIZ & PEDAGOGY CHALLENGE ENGINE
// =============================================================================

data class TeacherQuizQuestion(
    val id: String,
    val category: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

object TeacherOfflineQuizEngine {
    val questionBank: List<TeacherQuizQuestion> = listOf(
        TeacherQuizQuestion(
            id = "q_nep_5334",
            category = "NEP 2020",
            prompt = "Under NEP 2020, what is the curricular structure replacing 10+2?",
            options = listOf("5+3+3+4", "6+3+3", "4+4+4", "5+4+3"),
            correctIndex = 0,
            explanation = "5+3+3+4 covers Foundational (5), Preparatory (3), Middle (3), and Secondary (4)."
        ),
        TeacherQuizQuestion(
            id = "q_formative",
            category = "Pedagogy",
            prompt = "Which assessment type gives continuous feedback DURING a lesson rather than only at term-end?",
            options = listOf("Summative", "Formative", "Diagnostic only", "Rank-order"),
            correctIndex = 1,
            explanation = "Formative assessments monitor learning in real time so instruction can adapt immediately."
        ),
        TeacherQuizQuestion(
            id = "q_bloom_top",
            category = "Bloom's Taxonomy",
            prompt = "In revised Bloom's Taxonomy, which cognitive level represents the highest order skill?",
            options = listOf("Analyzing", "Applying", "Creating", "Understanding"),
            correctIndex = 2,
            explanation = "Creating (designing, inventing, constructing original work) sits at the top of revised Bloom's Taxonomy."
        ),
        TeacherQuizQuestion(
            id = "q_mental_math",
            category = "Quick Numeracy",
            prompt = "A batch scores 420 out of 500 in Mock Test 4. What is the percentage score?",
            options = listOf("82%", "84%", "86%", "88%"),
            correctIndex = 1,
            explanation = "420 / 500 = 84 / 100 = 84%."
        ),
        TeacherQuizQuestion(
            id = "q_coaching_retention",
            category = "Batch Coaching",
            prompt = "Which study interval technique boosts long-term recall best before board or competitive exams?",
            options = listOf("All-night cramming", "Passive re-reading", "Spaced repetition + active recall", "Copying notes verbatim"),
            correctIndex = 2,
            explanation = "Active recall combined with spaced intervals cements memory pathways far better than passive review."
        ),
        TeacherQuizQuestion(
            id = "q_inclusive",
            category = "Classroom",
            prompt = "When two students struggle with multi-step word problems offline, what is the best first intervention?",
            options = listOf("Scaffold steps visually & model one example", "Skip word problems", "Give double homework", "Compare marks aloud"),
            correctIndex = 0,
            explanation = "Visual scaffolding and worked examples build conceptual mastery without shaming learners."
        )
    )

    fun evaluateScore(answers: Map<String, Int>): Pair<Int, Int> {
        val total = questionBank.size
        val correct = questionBank.count { q -> answers[q.id] == q.correctIndex }
        return correct to total
    }
}

// =============================================================================
// 2. OWNER GRANULAR SUITE ACCESS MATRIX & COMMUNITY HUB ENGINE
// =============================================================================

enum class SuiteUiPattern(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String,
    val subtitleEn: String,
    val subtitleHi: String,
    val cardRadiusDp: Int,
    val borderWidthDp: Float,
    val isGlass: Boolean,
    val isPlayful: Boolean,
    val lightPrimaryHex: Long,
    val darkPrimaryHex: Long,
    val lightSurfaceHex: Long,
    val darkSurfaceHex: Long,
    val lightSubtleHex: Long,
    val darkSubtleHex: Long,
    val lightBorderHex: Long,
    val darkBorderHex: Long
) {
    AURORA_GLASS(
        wireValue = "AURORA_GLASS",
        labelEn = "Aurora Glass",
        labelHi = "ऑरोरा ग्लास",
        subtitleEn = "Frosted translucent glass depth & smooth pill cards",
        subtitleHi = "हल्का ग्लास और मुलायम पिल डिज़ाइन",
        cardRadiusDp = 18, borderWidthDp = 1.0f, isGlass = true, isPlayful = false,
        lightPrimaryHex = 0xFF0066FF, darkPrimaryHex = 0xFF60A5FA,
        lightSurfaceHex = 0xF0FFFFFF, darkSurfaceHex = 0xE6141B2D,
        lightSubtleHex = 0xDCF1F5F9, darkSubtleHex = 0xD81E293B,
        lightBorderHex = 0x8094A3B8, darkBorderHex = 0x6664748B
    ),
    CLEAN_PAPER(
        wireValue = "CLEAN_PAPER",
        labelEn = "Clean Paper",
        labelHi = "क्लीन पेपर",
        subtitleEn = "Ultra-crisp editorial monochrome ledger contrast",
        subtitleHi = "साफ़ और उच्च-कंट्रास्ट रीडिंग कार्ड",
        cardRadiusDp = 10, borderWidthDp = 1.25f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF0F172A, darkPrimaryHex = 0xFFE2E8F0,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF0F172A,
        lightSubtleHex = 0xFFF8FAFC, darkSubtleHex = 0xFF162032,
        lightBorderHex = 0xFF94A3B8, darkBorderHex = 0xFF475569
    ),
    ROYAL_CAMPUS(
        wireValue = "ROYAL_CAMPUS",
        labelEn = "Royal Campus",
        labelHi = "रॉयल कैंपस",
        subtitleEn = "Navy prestige with warm gold-trimmed borders",
        subtitleHi = "गोल्ड बॉर्डर और क्लासिक कैंपस थीम",
        cardRadiusDp = 14, borderWidthDp = 1.5f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF15437D, darkPrimaryHex = 0xFFD9B25F,
        lightSurfaceHex = 0xFFFFFCF3, darkSurfaceHex = 0xFF141D33,
        lightSubtleHex = 0xFFF8F1DE, darkSubtleHex = 0xFF1A2540,
        lightBorderHex = 0xFFB48228, darkBorderHex = 0xFFD9B25F
    ),
    CARTOON_POP(
        wireValue = "CARTOON_POP",
        labelEn = "Cartoon Pop",
        labelHi = "कार्टून पॉप",
        subtitleEn = "Playful rounded comic cards with bold vibrant outlines",
        subtitleHi = "चंचल गोल कार्ड और रंगीन कॉमिक आउटलाइन",
        cardRadiusDp = 24, borderWidthDp = 2.5f, isGlass = false, isPlayful = true,
        lightPrimaryHex = 0xFF7C3AED, darkPrimaryHex = 0xFFF472B6,
        lightSurfaceHex = 0xFFFFFBEB, darkSurfaceHex = 0xFF1E1B4B,
        lightSubtleHex = 0xFFFEF3C7, darkSubtleHex = 0xFF2E2A6E,
        lightBorderHex = 0xFF1E1B4B, darkBorderHex = 0xFFFDE047
    ),
    EMERALD_SCHOLAR(
        wireValue = "EMERALD_SCHOLAR",
        labelEn = "Emerald Scholar",
        labelHi = "एमरल्ड स्कॉलर",
        subtitleEn = "Calm botanical green & ivory academic palette",
        subtitleHi = "शांत हरित और आइवरी शैक्षणिक थीम",
        cardRadiusDp = 16, borderWidthDp = 1.25f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF047857, darkPrimaryHex = 0xFF34D399,
        lightSurfaceHex = 0xFFF2FBF7, darkSurfaceHex = 0xFF0B221B,
        lightSubtleHex = 0xFFE2F5EC, darkSubtleHex = 0xFF123026,
        lightBorderHex = 0xFF10B981, darkBorderHex = 0xFF059669
    ),
    SUNSET_TERRACOTTA(
        wireValue = "SUNSET_TERRACOTTA",
        labelEn = "Sunset Terracotta",
        labelHi = "सनसेट टेराकोटा",
        subtitleEn = "Warm saffron, sandstone & clay Indian tones",
        subtitleHi = "गर्म केसरिया और मिट्टी के सुंदर रंग",
        cardRadiusDp = 18, borderWidthDp = 1.25f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFFC2410C, darkPrimaryHex = 0xFFFB923C,
        lightSurfaceHex = 0xFFFFF7ED, darkSurfaceHex = 0xFF291A14,
        lightSubtleHex = 0xFFFFEDD5, darkSubtleHex = 0xFF3B231A,
        lightBorderHex = 0xFFEA580C, darkBorderHex = 0xFFF97316
    ),
    MIDNIGHT_CYBER(
        wireValue = "MIDNIGHT_CYBER",
        labelEn = "Midnight Cyber",
        labelHi = "मिडनाइट साइबर",
        subtitleEn = "Deep obsidian & crisp electric cyan futuristic accents",
        subtitleHi = "गहरा ओब्सीडियन और इलेक्ट्रिक स्यान फ़्यूचरिस्टिक लुक",
        cardRadiusDp = 12, borderWidthDp = 1.5f, isGlass = true, isPlayful = false,
        lightPrimaryHex = 0xFF0891B2, darkPrimaryHex = 0xFF22D3EE,
        lightSurfaceHex = 0xFFECFEFF, darkSurfaceHex = 0xFF0B1220,
        lightSubtleHex = 0xFFCFFAFE, darkSubtleHex = 0xFF111C33,
        lightBorderHex = 0xFF06B6D4, darkBorderHex = 0xFF22D3EE
    ),
    PASTEL_CLOUD(
        wireValue = "PASTEL_CLOUD",
        labelEn = "Pastel Cloud",
        labelHi = "पेस्टल क्लाउड",
        subtitleEn = "Airy lavender, soft sky & cloud-pill comfort",
        subtitleHi = "हल्का लैवेंडर और मुलायम बादल जैसा एहसास",
        cardRadiusDp = 22, borderWidthDp = 1.0f, isGlass = true, isPlayful = true,
        lightPrimaryHex = 0xFF6D28D9, darkPrimaryHex = 0xFFC4B5FD,
        lightSurfaceHex = 0xFFF5F3FF, darkSurfaceHex = 0xFF1D1830,
        lightSubtleHex = 0xFFEDE9FE, darkSubtleHex = 0xFF2A2246,
        lightBorderHex = 0xFFA78BFA, darkBorderHex = 0xFF8B5CF6
    ),
    CLASSIC_SLATE(
        wireValue = "CLASSIC_SLATE",
        labelEn = "Classic Slate",
        labelHi = "क्लासिक स्लेट",
        subtitleEn = "Executive graphite & cool steel precision",
        subtitleHi = "पेशेवर ग्रेफ़ाइट और स्टील ब्लू फिनिश",
        cardRadiusDp = 10, borderWidthDp = 1.0f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF334155, darkPrimaryHex = 0xFF94A3B8,
        lightSurfaceHex = 0xFFF8FAFC, darkSurfaceHex = 0xFF1E293B,
        lightSubtleHex = 0xFFF1F5F9, darkSubtleHex = 0xFF273449,
        lightBorderHex = 0xFF64748B, darkBorderHex = 0xFF475569
    ),
    WARM_PARCHMENT(
        wireValue = "WARM_PARCHMENT",
        labelEn = "Warm Parchment",
        labelHi = "वॉर्म पार्चमेंट",
        subtitleEn = "Eye-friendly sepia vintage library comfort",
        subtitleHi = "आँखों के लिए आरामदायक सेपिया लाइब्रेरी लुक",
        cardRadiusDp = 14, borderWidthDp = 1.5f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF92400E, darkPrimaryHex = 0xFFF59E0B,
        lightSurfaceHex = 0xFFFDF6E3, darkSurfaceHex = 0xFF261F17,
        lightSubtleHex = 0xFFF5E8C7, darkSubtleHex = 0xFF33291E,
        lightBorderHex = 0xFFB45309, darkBorderHex = 0xFFD97706
    );

    companion object {
        fun fromWire(raw: String?): SuiteUiPattern =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: AURORA_GLASS
    }
}

data class OwnerSuiteControlPolicy(
    val allowTeachersCommunityPost: Boolean = true,
    val allowCrossSchoolNetwork: Boolean = true,
    val allowParentCommunityAccess: Boolean = true,
    val allowParentVideoPtm: Boolean = true,
    val allowParentOnlineFeeGateway: Boolean = true,
    val allowParentOfflineChess: Boolean = true,
    val allowParentChildWiki: Boolean = true,
    val allowTransportCommunityChat: Boolean = true,
    val allowTransportOfflineGame: Boolean = true,
    val studyToolsEnabled: Boolean = true,
    val uiPattern: SuiteUiPattern = SuiteUiPattern.AURORA_GLASS,
    val announcementBanner: String = ""
)

enum class SuiteStudyResourceKind(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    STUDY_CARD("STUDY_CARD", "Study Card", "अध्ययन कार्ड"),
    QUIZ_PACK("QUIZ_PACK", "Quick Quiz", "त्वरित क्विज़"),
    POLL("POLL", "Live Poll", "लाइव पोल"),
    ROUTE_CHECKLIST("ROUTE_CHECKLIST", "Route Checklist", "रूट चेकलिस्ट");

    companion object {
        fun fromWire(raw: String?): SuiteStudyResourceKind =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: STUDY_CARD
    }
}

enum class SuiteTargetAudience(val wireValue: String, val labelEn: String) {
    ALL("ALL", "All Apps"),
    PARENT("PARENT", "Parent App"),
    TRANSPORT("TRANSPORT", "Transport App");

    companion object {
        fun fromWire(raw: String?): SuiteTargetAudience =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ALL
    }
}

data class SuiteStudyResource(
    val id: String,
    val kind: SuiteStudyResourceKind,
    val title: String,
    val subjectOrRoute: String,
    val targetAudience: SuiteTargetAudience,
    val body: String,
    val quizOptions: List<String> = emptyList(),
    val correctOptionIdx: Int = -1,
    val createdByName: String = "Principal Desk",
    val createdAtMs: Long = 0L
)

data class SuiteVideoRoomRecord(
    val id: String,
    val topic: String,
    val roomCode: String,
    val joinUrl: String,
    val targetRole: String = "ALL",
    val createdByName: String = "Principal Desk",
    val active: Boolean = true,
    val createdAtMs: Long = 0L
)

enum class SuiteCommunityChannel(
    val wireValue: String,
    val titleEn: String,
    val titleHi: String
) {
    CAMPUS_ANNOUNCEMENTS("campus", "Campus & Staff", "कैंपस व स्टाफ़"),
    BATCH_OR_CLASS_GROUP("group", "Class / Batch Groups", "कक्षा / बैच ग्रुप"),
    PARENT_DESK("parents", "Parent Desk Q&A", "अभिभावक डेस्क"),
    TRANSPORT_DISPATCH("transport", "Transport Dispatch", "ट्रांसपोर्ट डिस्पैच"),
    CROSS_SCHOOL_NETWORK("network", "Inter-School Forum", "अंतर-विद्यालय फ़ोरम");

    companion object {
        fun fromWire(raw: String?): SuiteCommunityChannel =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: CAMPUS_ANNOUNCEMENTS
    }
}

data class SuiteCommunityPost(
    val id: String,
    val channel: SuiteCommunityChannel,
    val groupTag: String,
    val authorName: String,
    val authorRole: String,
    val message: String,
    val likesCount: Int = 0,
    val isCrossSchool: Boolean = false,
    val createdAtLabel: String = "Today",
    val createdAtMs: Long = System.currentTimeMillis()
)

enum class SuiteCallMode(
    val wirePrefix: String,
    val labelEn: String,
    val labelHi: String
) {
    VIDEO_CALL("[Video Call]", "Video Call", "वीडियो कॉल"),
    AUDIO_CALL("[Audio Call]", "Audio Call", "ऑडियो कॉल"),
    LIVE_CLASS("[Live Class]", "Live Class", "लाइव क्लास");

    companion object {
        fun detectFromTopic(topic: String): SuiteCallMode = when {
            topic.contains("[Audio Call]", ignoreCase = true) -> AUDIO_CALL
            topic.contains("[Live Class]", ignoreCase = true) -> LIVE_CLASS
            else -> VIDEO_CALL
        }
    }
}

// =============================================================================
// 3. VIDEO CALL ROOM PLANNER & ON-DEVICE SCHOOL AI ASSISTANT
// =============================================================================

object VideoCallRoomPlanner {
    val socialHashtags: List<String> = listOf(
        "#Academic", "#CoachingRank", "#DPP", "#Sports", "#PTM", "#BusAlert"
    )

    fun buildMeetRoomUrl(orgCode: String, roomTopic: String): Pair<String, String> {
        val cleanOrg = orgCode.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "CAMPUS" }.take(10)
        val cleanTopic = roomTopic.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "LiveSession" }.take(16)
        val roomCode = "${cleanOrg}_${cleanTopic}_${(System.currentTimeMillis() / 1000L) % 10000}"
        return roomCode to "https://meet.jit.si/StudySuite_$roomCode"
    }

    fun buildTypedRoom(orgCode: String, mode: SuiteCallMode, rawTopic: String): Triple<String, String, String> {
        val displayTopic = "${mode.wirePrefix} ${rawTopic.trim().ifBlank { mode.labelEn }}".take(96)
        val prefixTag = when (mode) {
            SuiteCallMode.AUDIO_CALL -> "Audio"
            SuiteCallMode.LIVE_CLASS -> "Class"
            SuiteCallMode.VIDEO_CALL -> "Video"
        }
        val (roomCode, cleanUrl) = buildMeetRoomUrl(orgCode, "${prefixTag}_${rawTopic.trim()}")
        return Triple(displayTopic, roomCode, cleanUrl)
    }

    fun resolveLaunchUri(joinUrl: String, topic: String): String {
        val clean = joinUrl.trim()
        if (SuiteCallMode.detectFromTopic(topic) == SuiteCallMode.AUDIO_CALL && !clean.contains("#")) {
            return "$clean#config.startWithVideoMuted=true&config.prejoinPageEnabled=false"
        }
        return clean
    }

    fun buildExamScheduleCircularDraft(
        env: InstitutionEnvironment,
        schoolName: String,
        examTitles: List<String>
    ): Triple<String, String, String> {
        val label = when (env) {
            InstitutionEnvironment.COACHING -> "Mock Test & Rank Series Schedule"
            InstitutionEnvironment.ACADEMY -> "Academic Term Evaluation Schedule"
            InstitutionEnvironment.SCHOOL -> "School Assessment Timetable"
        }
        val listed = examTitles.distinct().take(4).joinToString("; ").ifBlank { "Upcoming Term / Weekly Assessments" }
        return Triple(
            "$label - $schoolName".take(80),
            if (env == InstitutionEnvironment.COACHING) "Batch Test Series" else "All Classes",
            "Updated exam schedule published: $listed. Check timetable and admit card rules in your Parent App."
        )
    }

    fun buildFeeReminderCircularDraft(
        schoolName: String,
        totalDuesRs: Int,
        studentsWithDues: Int,
        upiVpa: String
    ): Triple<String, String, String> {
        val vpaNote = if (upiVpa.isNotBlank()) "Official Campus UPI: $upiVpa." else "Generate official receipt from school desk or Parent App."
        return Triple(
            "Fee & Installment Notice - $schoolName".take(80),
            "Accounts & Fee Desk",
            "Fee reminder for $studentsWithDues student account(s) (Pending Rs. $totalDuesRs). $vpaNote View itemized fee ledger in Fees tab."
        )
    }

    fun buildDocumentChecklistCircularDraft(
        env: InstitutionEnvironment,
        schoolName: String
    ): Triple<String, String, String> {
        val docList = if (env == InstitutionEnvironment.COACHING) {
            "Aadhaar Copy, Passport Photo, Previous Marksheet, Target Exam Roll Form"
        } else {
            "Birth Certificate, Transfer Certificate (TC), Aadhaar ID, Passport Photos, Previous Report Card"
        }
        return Triple(
            "Document Verification Checklist".take(80),
            "Admissions Office",
            "Please keep verified copies submitted at $schoolName office: $docList."
        )
    }

    fun buildRouteChecklistCircularDraft(
        routesSummary: List<String>
    ): Triple<String, String, String> {
        val routeText = routesSummary.take(4).joinToString(" | ").ifBlank { "Active Campus Routes" }
        return Triple(
            "Daily Shuttle Verification Checklist",
            routeText.take(60),
            "Check brakes & tyre pressure, Verify first-aid kit, Keep GPS trip live across stops ($routeText), Confirm drop headcount."
        )
    }
}

object LocalSchoolAiAssistant {
    fun answerQuery(
        query: String,
        environment: InstitutionEnvironment,
        schoolName: String,
        studentCount: Int,
        classCount: Int,
        receiptCount: Int,
        pendingDuesRupees: Int
    ): String {
        val q = query.trim().lowercase(Locale.ROOT)
        val unitWord = when (environment) {
            InstitutionEnvironment.COACHING -> "batches"
            InstitutionEnvironment.ACADEMY -> "programs"
            InstitutionEnvironment.SCHOOL -> "classes"
        }
        return when {
            q.isBlank() ->
                "Ask me about students, fee dues, $unitWord, coaching mode, video calls, UPI fee slips, or offline quiz!"
            q.contains("fee") || q.contains("due") || q.contains("upi") || q.contains("pay") || q.contains("फ़ीस") ->
                "$schoolName has $receiptCount recorded receipts and approx. Rs. $pendingDuesRupees total pending dues. Configure UPI ID & 4 visual Fee Slip templates under Settings -> Fees, Cash Book & Transport."
            q.contains("coaching") || q.contains("batch") || q.contains("कोचिंग") || q.contains("बैच") ->
                "Active mode: ${environment.labelEn} across $classCount $unitWord ($studentCount students). Switch anytime from Home -> Mode & Batch Hub or Org Setup."
            q.contains("video") || q.contains("call") || q.contains("live") || q.contains("meet") ->
                "Use the Video Call Desk tab to generate an encrypted class/PTM room link and control Parent/Transport access via Owner Controls."
            q.contains("student") || q.contains("class") || q.contains("छात्र") || q.contains("कक्षा") ->
                "Total active learners: $studentCount across $classCount $unitWord in $schoolName. Open Quick Desk to inspect attendance, marks, and receipts in one view."
            q.contains("offline") || q.contains("quiz") || q.contains("chess") || q.contains("game") ->
                "When internet disconnects, Firebase sync pauses safely to preserve battery. Teachers can play the Pedagogy Quiz, Parents get Offline Chess + Child Wiki, and Drivers get Route Puzzle."
            else ->
                "Summary for $schoolName (${environment.labelEn}): $studentCount students across $classCount $unitWord, $receiptCount receipts, Rs. $pendingDuesRupees pending dues. Ask about fees, batches, AI helper, or video PTM!"
        }
    }
}
