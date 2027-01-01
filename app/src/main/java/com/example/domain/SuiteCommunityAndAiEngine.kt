package com.example.domain

import java.util.Locale

// =============================================================================
// OWNER GRANULAR SUITE ACCESS MATRIX & COMMUNITY HUB ENGINE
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
        labelEn = "Apple Liquid Glass",
        labelHi = "एप्पल लिक्विड ग्लास",
        subtitleEn = "Cupertino floating capsule dock, frosted depth & inset grouped cards",
        subtitleHi = "क्यूपर्टिनो फ्लोटिंग पिल डॉक, फ्रॉस्टेड ग्लास और ग्रुप कार्ड",
        cardRadiusDp = 20, borderWidthDp = 1.0f, isGlass = true, isPlayful = false,
        lightPrimaryHex = 0xFF0066CC, darkPrimaryHex = 0xFF60A5FA,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF121B2E,
        lightSubtleHex = 0xFFEAF1FA, darkSubtleHex = 0xFF1A2640,
        lightBorderHex = 0xFF94A3B8, darkBorderHex = 0xFF475569
    ),
    CLEAN_PAPER(
        wireValue = "CLEAN_PAPER",
        labelEn = "Classic Vintage Register",
        labelHi = "क्लासिक विंटेज रजिस्टर",
        subtitleEn = "Matte ledger paper, serif masthead, double ink rules & docked bar",
        subtitleHi = "पुराने जमाने की बही-खाता शैली, सेरिफ़ शीर्षक और डबल बॉर्डर",
        cardRadiusDp = 4, borderWidthDp = 1.5f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF1B365D, darkPrimaryHex = 0xFFE6D3A3,
        lightSurfaceHex = 0xFFFAF6EE, darkSurfaceHex = 0xFF1D1A16,
        lightSubtleHex = 0xFFEFE8D8, darkSubtleHex = 0xFF26221C,
        lightBorderHex = 0xFF5C5343, darkBorderHex = 0xFF7A705E
    ),
    ROYAL_CAMPUS(
        wireValue = "ROYAL_CAMPUS",
        labelEn = "Android Material Expressive",
        labelHi = "एंड्रॉइड एक्सप्रेसिव",
        subtitleEn = "Material 3 tonal containers, squircle badges & expressive docked nav",
        subtitleHi = "मटेरियल 3 टोनल कंटेनर, स्क्वर्कल बैज और डॉक्ड नेविगेशन बार",
        cardRadiusDp = 24, borderWidthDp = 1.0f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF1D4ED8, darkPrimaryHex = 0xFF93C5FD,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF151E32,
        lightSubtleHex = 0xFFE8EFFC, darkSubtleHex = 0xFF1D2842,
        lightBorderHex = 0xFF93C5FD, darkBorderHex = 0xFF3B82F6
    ),
    CARTOON_POP(
        wireValue = "CARTOON_POP",
        labelEn = "Cartoon Comic Pop",
        labelHi = "कार्टून कॉमिक पॉप",
        subtitleEn = "Bold comic ink outlines, hard 2D offset shadows & yellow pop dock",
        subtitleHi = "बोल्ड कॉमिक आउटलाइन, 2D ऑफ़सेट शैडो और पॉप डॉक स्टाइल",
        cardRadiusDp = 22, borderWidthDp = 2.25f, isGlass = false, isPlayful = true,
        lightPrimaryHex = 0xFF6D28D9, darkPrimaryHex = 0xFFF472B6,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF201B3B,
        lightSubtleHex = 0xFFFEF08A, darkSubtleHex = 0xFF2D2654,
        lightBorderHex = 0xFF18181B, darkBorderHex = 0xFFFDE047
    ),
    EMERALD_SCHOLAR(
        wireValue = "EMERALD_SCHOLAR",
        labelEn = "Bento Grid Studio",
        labelHi = "बेंटो ग्रिड स्टूडियो",
        subtitleEn = "Asymmetric Bento mosaic tiles, botanical emerald & studio dot header",
        subtitleHi = "बेंटो मोज़ेक टाइल लेआउट और ताज़ा बॉटैनिकल स्टूडियो डिज़ाइन",
        cardRadiusDp = 22, borderWidthDp = 1.25f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF047857, darkPrimaryHex = 0xFF34D399,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF0F261E,
        lightSubtleHex = 0xFFE1F5EB, darkSubtleHex = 0xFF153429,
        lightBorderHex = 0xFF6EE7B7, darkBorderHex = 0xFF10B981
    ),
    SUNSET_TERRACOTTA(
        wireValue = "SUNSET_TERRACOTTA",
        labelEn = "Horizon Split Deck",
        labelHi = "होराइज़न स्प्लिट डेक",
        subtitleEn = "Left terracotta spine accent cards, notch bottom bar & warm clay canvas",
        subtitleHi = "बायाँ टेराकोटा स्पाइन स्ट्राइप कार्ड और क्लीन नॉच बार",
        cardRadiusDp = 16, borderWidthDp = 1.25f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFFC2410C, darkPrimaryHex = 0xFFFB923C,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF261610,
        lightSubtleHex = 0xFFFFEAD7, darkSubtleHex = 0xFF341F17,
        lightBorderHex = 0xFFEA580C, darkBorderHex = 0xFFF97316
    ),
    MIDNIGHT_CYBER(
        wireValue = "MIDNIGHT_CYBER",
        labelEn = "Command Telemetry HUD",
        labelHi = "कमांड टेलीमेट्री HUD",
        subtitleEn = "Chamfered cut corners, cyan HUD corner brackets & monospace telemetry",
        subtitleHi = "कट-कॉर्नर फ्रेम, स्यान HUD ब्रैकेट और मोनोस्पेस रीडआउट",
        cardRadiusDp = 14, borderWidthDp = 1.5f, isGlass = true, isPlayful = false,
        lightPrimaryHex = 0xFF0369A1, darkPrimaryHex = 0xFF22D3EE,
        lightSurfaceHex = 0xFFF5FBFE, darkSurfaceHex = 0xFF0A1424,
        lightSubtleHex = 0xFFDCF2FA, darkSubtleHex = 0xFF101E33,
        lightBorderHex = 0xFF0284C7, darkBorderHex = 0xFF06B6D4
    ),
    PASTEL_CLOUD(
        wireValue = "PASTEL_CLOUD",
        labelEn = "Soft Montessori Clay",
        labelHi = "सॉफ्ट मोंटेसरी क्ले",
        subtitleEn = "Extra-plush 28dp pillow cards, spacious breathing layout & cloud capsule",
        subtitleHi = "मुलायम 28dp पिलो कार्ड, खुली जगह और क्लाउड पिल नेविगेशन",
        cardRadiusDp = 28, borderWidthDp = 1.25f, isGlass = true, isPlayful = true,
        lightPrimaryHex = 0xFF6D28D9, darkPrimaryHex = 0xFFC4B5FD,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF1D1733,
        lightSubtleHex = 0xFFEFEBFF, darkSubtleHex = 0xFF261F42,
        lightBorderHex = 0xFFC4B5FD, darkBorderHex = 0xFF8B5CF6
    ),
    CLASSIC_SLATE(
        wireValue = "CLASSIC_SLATE",
        labelEn = "Swiss Editorial Minimal",
        labelHi = "स्विस एडिटोरियल मिनिमल",
        subtitleEn = "Monochrome newspaper grid, sharp hairline rules & red editorial accent",
        subtitleHi = "मोनोक्रोम न्यूज़पेपर कॉलम, शार्प हेयरलाइन और रेड एक्सेंट",
        cardRadiusDp = 4, borderWidthDp = 1.0f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFFB91C1C, darkPrimaryHex = 0xFFF87171,
        lightSurfaceHex = 0xFFFFFFFF, darkSurfaceHex = 0xFF14171C,
        lightSubtleHex = 0xFFF1F3F5, darkSubtleHex = 0xFF1C2028,
        lightBorderHex = 0xFF1F2937, darkBorderHex = 0xFF64748B
    ),
    WARM_PARCHMENT(
        wireValue = "WARM_PARCHMENT",
        labelEn = "Academic Campus Folio",
        labelHi = "एकेडमिक कैंपस फोलियो",
        subtitleEn = "Top leather ribbon band, classic serif headings & sepia index bar",
        subtitleHi = "ऊपरी रिबन पट्टी, सेरिफ़ शीर्षक और सेपिया कैंपस इंडेक्स",
        cardRadiusDp = 12, borderWidthDp = 1.5f, isGlass = false, isPlayful = false,
        lightPrimaryHex = 0xFF7C2D12, darkPrimaryHex = 0xFFFBBF24,
        lightSurfaceHex = 0xFFFFFDF5, darkSurfaceHex = 0xFF261D13,
        lightSubtleHex = 0xFFF5E7C4, darkSubtleHex = 0xFF322619,
        lightBorderHex = 0xFFB45309, darkBorderHex = 0xFFD97706
    );

    companion object {
        /**
         * The 5 distinct flagship UI architectures surfaced in user-facing theme pickers.
         * Legacy enum constants stay defined so saved preferences and Firestore documents remain valid.
         */
        val flagshipPatterns: List<SuiteUiPattern> = listOf(
            AURORA_GLASS,
            CLEAN_PAPER,
            CLASSIC_SLATE,
            MIDNIGHT_CYBER,
            WARM_PARCHMENT
        )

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
    val allowTransportOfflineGame: Boolean = false,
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

enum class SuiteTargetAudience(val wireValue: String, val labelEn: String, val labelHi: String) {
    ALL("ALL", "All Apps", "सभी ऐप्स"),
    PARENT("PARENT", "Parent App", "अभिभावक ऐप"),
    TRANSPORT("TRANSPORT", "Transport App", "परिवहन ऐप");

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
