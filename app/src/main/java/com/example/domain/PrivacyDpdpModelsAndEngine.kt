package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * TASK M6 — Privacy & DPDP Readiness (Universal, School-Configurable)
 *
 * Pure Kotlin models and engines for:
 * - Part 1: School Privacy Profile, "What data we keep and why" inventory, HTML/PDF Privacy Notice
 * - Part 2: Per-student Consent Register, pending reports, WhatsApp reminders, bulk mark + undo,
 *           and explicit withdrawal effects (Parent App, Photo, WhatsApp, Warning)
 * - Part 3: Data-Principal Requests register, school-configured due dates, overdue counters
 * - Part 5: Incident / Breach Log register and editable "If something goes wrong" guidance
 *
 * IMPORTANT:
 * - Zero hard-coded legal periods or legal advice claims.
 * - Every editable legal/notice text includes a lawyer/CA review disclaimer.
 * - Never stores full ID numbers (Aadhaar/PAN/etc.), images, or signatures in consent/request/incident docs.
 * - Never puts any M6 data into `childSummaries`.
 */
object PrivacyDpdpNotices {
    const val LAWYER_CA_DISCLAIMER_EN: String =
        "Have your lawyer/CA approve this text before publishing or relying on it. This software helps organise school processes and is not legal advice."

    const val LAWYER_CA_DISCLAIMER_HI: String =
        "प्रकाशित करने या उपयोग करने से पहले कृपया इस पाठ की पुष्टि अपने वकील/CA से कराएँ। यह सॉफ़्टवेयर केवल स्कूल प्रक्रिया में सहायता करता है, कानूनी सलाह नहीं है।"

    const val FEE_RETENTION_CA_BANNER_EN: String =
        "Retention periods for accounts/fee records may be fixed by other laws — confirm with your CA."

    const val FEE_RETENTION_CA_BANNER_HI: String =
        "खातों और शुल्क रिकॉर्ड को रखने की अवधि अन्य कानूनों द्वारा तय हो सकती है — कृपया अपने CA से पुष्टि करें।"

    const val EXPORT_PERSONAL_DATA_REMINDER_EN: String =
        "Reminder: Exported files contain student and guardian personal data — store securely and share only with authorised persons."

    const val EXPORT_PERSONAL_DATA_REMINDER_HI: String =
        "सूचना: निर्यात की गई फ़ाइलों में छात्रों और अभिभावकों का व्यक्तिगत डेटा है — सुरक्षित रखें और केवल अधिकृत व्यक्तियों के साथ साझा करें।"

    const val DEFAULT_INCIDENT_GUIDANCE_EN: String =
        "1. Contain the issue immediately (revoke access, change passwords, or remove unintended links).\n" +
            "2. Record what happened, approximate affected students, and categories in this Incident Log.\n" +
            "3. Inform your school management, grievance officer, and legal/CA advisor to decide whether authority or parent notifications are required.\n" +
            "4. Keep all timestamps and containment steps documented here for follow-up."

    const val DEFAULT_INCIDENT_GUIDANCE_HI: String =
        "1. समस्या को तुरंत रोकें (एक्सेस हटाएँ, पासवर्ड बदलें या गलत लिंक रद्द करें)।\n" +
            "2. क्या हुआ, लगभग कितने छात्र प्रभावित हुए और कौन-सी श्रेणियाँ प्रभावित हैं — इस लॉग में दर्ज करें।\n" +
            "3. प्राधिकरण या अभिभावकों को सूचना देनी है या नहीं, इसके लिए प्रबंधन, शिकायत अधिकारी और अपने वकील/CA से तुरंत परामर्श करें।\n" +
            "4. सभी तिथियाँ और रोकथाम के कदम यहाँ दर्ज रखें।"

    const val MAX_FREE_TEXT_LEN: Int = 500
    const val MAX_NOTICE_SECTION_LEN: Int = 2000
    const val MAX_PURPOSES_PER_SCHOOL: Int = 25

    const val LIVE_BUS_NOTICE_OVERRIDE_KEY: String = "live_bus_location_notice"
    const val MAX_LIVE_BUS_NOTICE_LEN: Int = 300

    const val DEFAULT_LIVE_BUS_NOTICE_EN: String =
        "Live bus location is shared only during active trips (no GPS history). Daily boarding marks and trip summaries (counts/stop times only, no coordinates) auto-expire after ~8 days via TTL. Access stops on leave/unlink. Have lawyer/CA approve."

    const val DEFAULT_LIVE_BUS_NOTICE_HI: String =
        "लाइव बस स्थान केवल सक्रिय यात्रा में साझा होता है (कोई GPS इतिहास नहीं)। दैनिक बोर्डिंग मार्क और ट्रिप सारांश (बिना निर्देशांक) ~8 दिन में TTL से स्वतः हटते हैं। लिंक हटने पर एक्सेस बंद होता है। वकील/CA से अनुमोदन कराएँ।"
}

// =============================================================================
// PART 1 & 2 — CONSENT PURPOSES & SCHOOL PRIVACY PROFILE
// =============================================================================

enum class ConsentPurposeEffectKind(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    GENERAL("GENERAL", "General / Warning chip", "सामान्य / चेतावनी चिप"),
    PARENT_APP("PARENT_APP", "Parent app access", "अभिभावक ऐप एक्सेस"),
    PHOTO_USE("PHOTO_USE", "Photo use (ID card / exports / Parent app)", "फ़ोटो उपयोग (आईडी कार्ड / निर्यात / ऐप)"),
    WHATSAPP("WHATSAPP", "WhatsApp communication", "व्हाट्सऐप संवाद");

    companion object {
        fun fromRaw(raw: String?): ConsentPurposeEffectKind =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: GENERAL
    }
}

data class ConsentPurposeDefinition(
    val key: String = "",
    val nameEn: String = "",
    val nameHi: String = "",
    val descriptionEn: String = "",
    val descriptionHi: String = "",
    val requiredForAdmission: Boolean = false,
    val effectKind: ConsentPurposeEffectKind = ConsentPurposeEffectKind.GENERAL,
    val active: Boolean = true,
    val sortOrder: Int = 0
) {
    fun displayName(isHindi: Boolean): String =
        if (isHindi) nameHi.ifBlank { nameEn }.ifBlank { key } else nameEn.ifBlank { nameHi }.ifBlank { key }

    fun displayDescription(isHindi: Boolean): String =
        if (isHindi) descriptionHi.ifBlank { descriptionEn } else descriptionEn.ifBlank { descriptionHi }

    fun toMap(): Map<String, Any> = linkedMapOf(
        "key" to key.trim().take(48),
        "nameEn" to nameEn.trim().take(100),
        "nameHi" to nameHi.trim().take(100),
        "descriptionEn" to descriptionEn.trim().take(300),
        "descriptionHi" to descriptionHi.trim().take(300),
        "requiredForAdmission" to requiredForAdmission,
        "effectKind" to effectKind.wireValue,
        "active" to active,
        "sortOrder" to sortOrder.coerceIn(0, 999)
    )

    companion object {
        fun makeKey(rawName: String): String {
            val slug = rawName.trim().lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(36)
            return slug.ifBlank { "purpose_${System.currentTimeMillis() % 100000}" }
        }

        fun fromMap(map: Map<*, *>?): ConsentPurposeDefinition? {
            if (map == null) return null
            val key = (map["key"] as? String)?.trim().orEmpty()
            val nameEn = (map["nameEn"] as? String)?.trim().orEmpty()
            val nameHi = (map["nameHi"] as? String)?.trim().orEmpty()
            if (key.isBlank() || (nameEn.isBlank() && nameHi.isBlank())) return null
            return ConsentPurposeDefinition(
                key = key,
                nameEn = nameEn,
                nameHi = nameHi,
                descriptionEn = (map["descriptionEn"] as? String)?.trim().orEmpty(),
                descriptionHi = (map["descriptionHi"] as? String)?.trim().orEmpty(),
                requiredForAdmission = map["requiredForAdmission"] as? Boolean ?: false,
                effectKind = ConsentPurposeEffectKind.fromRaw(map["effectKind"] as? String),
                active = map["active"] as? Boolean ?: true,
                sortOrder = (map["sortOrder"] as? Number)?.toInt() ?: 0
            )
        }
    }
}

/**
 * Optional quick-start starter purposes — schools start with an EMPTY purpose list and
 * can either add their own purposes from scratch or click Quick-Start and edit any name/description.
 */
object ConsentPurposeQuickStart {
    fun starterPurposes(): List<ConsentPurposeDefinition> = listOf(
        ConsentPurposeDefinition(
            key = "admission_processing",
            nameEn = "Admission data processing",
            nameHi = "प्रवेश एवं शैक्षणिक डेटा प्रसंस्करण",
            descriptionEn = "Recording student & guardian details for admission, attendance, exams, and fee receipts.",
            descriptionHi = "प्रवेश, उपस्थिति, परीक्षा और शुल्क रसीद के लिए छात्र व अभिभावक विवरण सहेजना।",
            requiredForAdmission = true,
            effectKind = ConsentPurposeEffectKind.GENERAL,
            active = true,
            sortOrder = 0
        ),
        ConsentPurposeDefinition(
            key = "photo_use",
            nameEn = "Photo use on ID card / website",
            nameHi = "आईडी कार्ड / वेबसाइट पर फ़ोटो उपयोग",
            descriptionEn = "Using student photograph on school ID cards, report cards, exports, or parent summaries.",
            descriptionHi = "स्कूल आईडी कार्ड, रिपोर्ट कार्ड, निर्यात या अभिभावक सारांश में छात्र की फ़ोटो का उपयोग।",
            requiredForAdmission = false,
            effectKind = ConsentPurposeEffectKind.PHOTO_USE,
            active = true,
            sortOrder = 1
        ),
        ConsentPurposeDefinition(
            key = "whatsapp_comm",
            nameEn = "WhatsApp communication",
            nameHi = "व्हाट्सऐप संवाद व सूचनाएँ",
            descriptionEn = "Sending school notices, attendance updates, or fee reminders to guardian WhatsApp.",
            descriptionHi = "अभिभावक के व्हाट्सऐप पर स्कूल सूचनाएँ, उपस्थिति अपडेट या शुल्क अनुस्मारक भेजना।",
            requiredForAdmission = false,
            effectKind = ConsentPurposeEffectKind.WHATSAPP,
            active = true,
            sortOrder = 2
        ),
        ConsentPurposeDefinition(
            key = "parent_app_access",
            nameEn = "Parent app access",
            nameHi = "अभिभावक ऐप (Parent app) एक्सेस",
            descriptionEn = "Publishing a read-only child summary and guardian link code for the companion Parent app.",
            descriptionHi = "अभिभावक ऐप के लिए केवल-पढ़ने योग्य छात्र सारांश और लिंक कोड साझा करना।",
            requiredForAdmission = false,
            effectKind = ConsentPurposeEffectKind.PARENT_APP,
            active = true,
            sortOrder = 3
        ),
        ConsentPurposeDefinition(
            key = "transport_tracking",
            nameEn = "Transport tracking",
            nameHi = "स्कूल वाहन / परिवहन समन्वय",
            descriptionEn = "Recording bus route, stop assignment, and transport pickup coordination for the student.",
            descriptionHi = "छात्र के बस रूट, स्टॉप और परिवहन समन्वय की जानकारी सहेजना।",
            requiredForAdmission = false,
            effectKind = ConsentPurposeEffectKind.GENERAL,
            active = true,
            sortOrder = 4
        )
    )
}

/**
 * Firestore document: `organisations/{orgId}/privacyProfile/{schoolId}`
 * School-editable privacy & DPDP governance profile. No hard-coded legal periods.
 */
data class SchoolPrivacyProfile(
    val schoolId: String = "",
    val dataControllerName: String = "",
    val grievanceOfficerName: String = "",
    val grievanceOfficerPhone: String = "",
    val grievanceOfficerEmail: String = "",
    val grievanceOfficerAddress: String = "",
    val grievanceOfficeHours: String = "",
    /** School-set response time promise in days. 0 = not configured by school yet (never hard-coded). */
    val responseTimePromiseDays: Int = 0,
    val dpoName: String = "",
    val dpoEmail: String = "",
    val dpoPhone: String = "",
    val noticeVersion: String = "1.0",
    val noticeEffectiveDateIso: String = "",
    val languages: List<String> = listOf("en", "hi"),
    val noticeIntroText: String = "",
    val noticeRightsText: String = "",
    val noticeSharingText: String = "",
    val noticeSecurityText: String = "",
    val incidentGuidanceText: String = "",
    val categoryPurposeOverrides: Map<String, String> = emptyMap(),
    val requireConsentBeforeAdmissionComplete: Boolean = false,
    /** Empty by default so every school defines or quick-starts its own purposes. */
    val consentPurposes: List<ConsentPurposeDefinition> = emptyList(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedAtMs: Long = 0L
) {
    val hasGrievanceContact: Boolean
        get() = grievanceOfficerName.isNotBlank() ||
            grievanceOfficerPhone.isNotBlank() ||
            grievanceOfficerEmail.isNotBlank()

    fun activePurposes(): List<ConsentPurposeDefinition> =
        consentPurposes
            .filter { it.active }
            .sortedWith(compareBy<ConsentPurposeDefinition> { it.sortOrder }.thenBy { it.nameEn.lowercase(Locale.US) })

    fun effectiveIncidentGuidance(isHindi: Boolean): String =
        incidentGuidanceText.trim().ifBlank {
            if (isHindi) PrivacyDpdpNotices.DEFAULT_INCIDENT_GUIDANCE_HI
            else PrivacyDpdpNotices.DEFAULT_INCIDENT_GUIDANCE_EN
        }

    fun effectiveLiveBusNotice(isHindi: Boolean): String =
        categoryPurposeOverrides[PrivacyDpdpNotices.LIVE_BUS_NOTICE_OVERRIDE_KEY]
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: if (isHindi) PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_HI
            else PrivacyDpdpNotices.DEFAULT_LIVE_BUS_NOTICE_EN

    fun toFirestoreMap(actorUid: String, actorName: String, nowMs: Long): Map<String, Any> = linkedMapOf(
        "schoolId" to schoolId.trim(),
        "dataControllerName" to dataControllerName.trim().take(160),
        "grievanceOfficerName" to grievanceOfficerName.trim().take(120),
        "grievanceOfficerPhone" to grievanceOfficerPhone.trim().take(40),
        "grievanceOfficerEmail" to grievanceOfficerEmail.trim().take(160),
        "grievanceOfficerAddress" to grievanceOfficerAddress.trim().take(300),
        "grievanceOfficeHours" to grievanceOfficeHours.trim().take(120),
        "responseTimePromiseDays" to responseTimePromiseDays.coerceIn(0, 365),
        "dpoName" to dpoName.trim().take(120),
        "dpoEmail" to dpoEmail.trim().take(160),
        "dpoPhone" to dpoPhone.trim().take(40),
        "noticeVersion" to noticeVersion.trim().ifBlank { "1.0" }.take(24),
        "noticeEffectiveDateIso" to noticeEffectiveDateIso.trim().take(20),
        "languages" to languages.map { it.trim().take(12) }.filter { it.isNotEmpty() }.distinct().take(6),
        "noticeIntroText" to noticeIntroText.trim().take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN),
        "noticeRightsText" to noticeRightsText.trim().take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN),
        "noticeSharingText" to noticeSharingText.trim().take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN),
        "noticeSecurityText" to noticeSecurityText.trim().take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN),
        "incidentGuidanceText" to incidentGuidanceText.trim().take(PrivacyDpdpNotices.MAX_NOTICE_SECTION_LEN),
        "categoryPurposeOverrides" to categoryPurposeOverrides.entries
            .take(20)
            .associate { (k, v) -> k.trim().take(48) to v.trim().take(300) },
        "requireConsentBeforeAdmissionComplete" to requireConsentBeforeAdmissionComplete,
        "consentPurposes" to consentPurposes.take(PrivacyDpdpNotices.MAX_PURPOSES_PER_SCHOOL).map { it.toMap() },
        "updatedByUid" to actorUid,
        "updatedByName" to actorName.trim().take(120),
        "updatedAtMs" to nowMs
    )

    companion object {
        fun fromMap(docId: String, map: Map<String, Any?>?): SchoolPrivacyProfile {
            if (map == null) return SchoolPrivacyProfile(schoolId = docId)
            val rawPurposes = (map["consentPurposes"] as? List<*>)
                ?.mapNotNull { ConsentPurposeDefinition.fromMap(it as? Map<*, *>) }
                .orEmpty()
            val rawOverrides = (map["categoryPurposeOverrides"] as? Map<*, *>)
                ?.entries
                ?.mapNotNull { (k, v) ->
                    val key = k as? String ?: return@mapNotNull null
                    val value = v as? String ?: return@mapNotNull null
                    key to value
                }
                ?.toMap()
                .orEmpty()
            val langs = (map["languages"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                ?.distinct()
                .orEmpty()
                .ifEmpty { listOf("en", "hi") }

            return SchoolPrivacyProfile(
                schoolId = (map["schoolId"] as? String)?.trim()?.ifBlank { docId } ?: docId,
                dataControllerName = (map["dataControllerName"] as? String)?.trim().orEmpty(),
                grievanceOfficerName = (map["grievanceOfficerName"] as? String)?.trim().orEmpty(),
                grievanceOfficerPhone = (map["grievanceOfficerPhone"] as? String)?.trim().orEmpty(),
                grievanceOfficerEmail = (map["grievanceOfficerEmail"] as? String)?.trim().orEmpty(),
                grievanceOfficerAddress = (map["grievanceOfficerAddress"] as? String)?.trim().orEmpty(),
                grievanceOfficeHours = (map["grievanceOfficeHours"] as? String)?.trim().orEmpty(),
                responseTimePromiseDays = (map["responseTimePromiseDays"] as? Number)?.toInt()?.coerceIn(0, 365) ?: 0,
                dpoName = (map["dpoName"] as? String)?.trim().orEmpty(),
                dpoEmail = (map["dpoEmail"] as? String)?.trim().orEmpty(),
                dpoPhone = (map["dpoPhone"] as? String)?.trim().orEmpty(),
                noticeVersion = (map["noticeVersion"] as? String)?.trim()?.ifBlank { "1.0" } ?: "1.0",
                noticeEffectiveDateIso = (map["noticeEffectiveDateIso"] as? String)?.trim().orEmpty(),
                languages = langs,
                noticeIntroText = (map["noticeIntroText"] as? String)?.trim().orEmpty(),
                noticeRightsText = (map["noticeRightsText"] as? String)?.trim().orEmpty(),
                noticeSharingText = (map["noticeSharingText"] as? String)?.trim().orEmpty(),
                noticeSecurityText = (map["noticeSecurityText"] as? String)?.trim().orEmpty(),
                incidentGuidanceText = (map["incidentGuidanceText"] as? String)?.trim().orEmpty(),
                categoryPurposeOverrides = rawOverrides,
                requireConsentBeforeAdmissionComplete = map["requireConsentBeforeAdmissionComplete"] as? Boolean ?: false,
                consentPurposes = rawPurposes,
                updatedByUid = (map["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (map["updatedByName"] as? String)?.trim().orEmpty(),
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

// =============================================================================
// PART 1.2 — "WHAT DATA WE KEEP AND WHY" (12 REAL CATEGORIES)
// =============================================================================

enum class DataCategoryKey(
    val id: String,
    val labelEn: String,
    val labelHi: String,
    val defaultPurposeEn: String,
    val defaultPurposeHi: String,
    val whoCanSeeEn: String,
    val whoCanSeeHi: String,
    val sharedWithParentAppFields: List<String>,
    val retentionCategoryId: String
) {
    STUDENT_IDENTITY(
        id = "student_identity",
        labelEn = "Student identity",
        labelHi = "छात्र की पहचान",
        defaultPurposeEn = "Admission register, class roll, report cards, and statutory school records.",
        defaultPurposeHi = "प्रवेश पंजिका, कक्षा रोल नंबर, रिपोर्ट कार्ड और विद्यालय रिकॉर्ड।",
        whoCanSeeEn = "Owner, Admin, authorised Teachers & Office staff",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, अधिकृत शिक्षक व कार्यालय स्टाफ",
        sharedWithParentAppFields = listOf("childName", "className", "section", "rollNo", "status"),
        retentionCategoryId = "left_student_identity_contact"
    ),
    CONTACT_AND_GUARDIAN(
        id = "contact_guardian",
        labelEn = "Guardian contact & address",
        labelHi = "अभिभावक संपर्क व पता",
        defaultPurposeEn = "Parent communication, emergency contact, and official notices.",
        defaultPurposeHi = "अभिभावक संवाद, आपातकालीन संपर्क और आधिकारिक सूचनाएँ।",
        whoCanSeeEn = "Owner, Admin, Student Register & Fee staff",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, छात्र पंजी व शुल्क स्टाफ",
        sharedWithParentAppFields = emptyList(),
        retentionCategoryId = "left_student_identity_contact"
    ),
    ATTENDANCE(
        id = "attendance",
        labelEn = "Attendance records",
        labelHi = "उपस्थिति रिकॉर्ड",
        defaultPurposeEn = "Daily presence tracking, term attendance summaries, and report cards.",
        defaultPurposeHi = "दैनिक उपस्थिति, सत्र उपस्थिति सारांश और रिपोर्ट कार्ड।",
        whoCanSeeEn = "Owner, Admin, assigned Class Teachers",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, अधिकृत कक्षा शिक्षक",
        sharedWithParentAppFields = listOf("attendance"),
        retentionCategoryId = "attendance"
    ),
    MARKS_AND_RESULTS(
        id = "marks_results",
        labelEn = "Exam marks & report cards",
        labelHi = "परीक्षा अंक व रिपोर्ट कार्ड",
        defaultPurposeEn = "Academic evaluation, co-scholastic grading, marksheets, and promotion.",
        defaultPurposeHi = "शैक्षणिक मूल्यांकन, अंकपत्र और कक्षा पदोन्नति।",
        whoCanSeeEn = "Owner, Admin, assigned Subject/Class Teachers",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, अधिकृत विषय/कक्षा शिक्षक",
        sharedWithParentAppFields = listOf("results"),
        retentionCategoryId = "marks"
    ),
    FEES_AND_RECEIPTS(
        id = "fees_receipts",
        labelEn = "Fees, dues & receipts",
        labelHi = "शुल्क, बकाया व रसीदें",
        defaultPurposeEn = "Fee billing, receipts, concessions, and school accounting books.",
        defaultPurposeHi = "शुल्क बिलिंग, रसीद, छूट और विद्यालय लेखा बही।",
        whoCanSeeEn = "Owner, Admin, Fee Clerk",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, शुल्क क्लर्क",
        sharedWithParentAppFields = listOf("fees"),
        retentionCategoryId = "fee_records"
    ),
    UDISE_EXTRA_INFO(
        id = "udise_info",
        labelEn = "UDISE+ / statutory student info",
        labelHi = "UDISE+ / वैधानिक छात्र जानकारी",
        defaultPurposeEn = "Government UDISE+ reporting, PEN/APAAR, scholarship & welfare tracking (Aadhaar last-4 only; never full 12-digit Aadhaar).",
        defaultPurposeHi = "सरकारी UDISE+ रिपोर्टिंग, PEN/APAAR और छात्रवृत्ति ट्रैकिंग (केवल आधार के अंतिम 4 अंक; पूरा 12-अंकीय आधार कभी नहीं)।",
        whoCanSeeEn = "Owner, Admin, authorised Student Register staff",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, अधिकृत छात्र पंजी स्टाफ",
        sharedWithParentAppFields = emptyList(),
        retentionCategoryId = "udise_extra_info"
    ),
    DOCUMENTS_CHECKLIST(
        id = "documents_checklist",
        labelEn = "Student documents checklist",
        labelHi = "छात्र दस्तावेज़ चेकलिस्ट",
        defaultPurposeEn = "Tracking whether required admission documents were verified or returned (metadata only — no scans or ID numbers stored).",
        defaultPurposeHi = "आवश्यक प्रवेश दस्तावेज़ प्राप्त या वापस होने की स्थिति का ट्रैकिंग (केवल स्थिति; कोई स्कैन या आईडी नंबर नहीं)।",
        whoCanSeeEn = "Owner, Admin, Student Register staff",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, छात्र पंजी स्टाफ",
        sharedWithParentAppFields = emptyList(),
        retentionCategoryId = "documents_checklist"
    ),
    PHOTOS(
        id = "photos",
        labelEn = "Student photographs",
        labelHi = "छात्र फ़ोटो",
        defaultPurposeEn = "School ID cards, student profile, and report cards (hidden if photo consent is withdrawn).",
        defaultPurposeHi = "स्कूल आईडी कार्ड, छात्र प्रोफ़ाइल और रिपोर्ट कार्ड (फ़ोटो सहमति वापस लेने पर छुपाई जाती है)।",
        whoCanSeeEn = "Owner, Admin, authorised school staff",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, अधिकृत विद्यालय स्टाफ",
        sharedWithParentAppFields = listOf("photoUrl"),
        retentionCategoryId = "photos"
    ),
    TRANSPORT(
        id = "transport",
        labelEn = "School transport assignment",
        labelHi = "स्कूल परिवहन विवरण",
        defaultPurposeEn = "Bus route allocation, stop details (with optional map coordinates), busKey assignment, and transport fee coordination.",
        defaultPurposeHi = "बस रूट आवंटन, स्टॉप विवरण (वैकल्पिक मानचित्र निर्देशांक सहित), busKey आवंटन और वाहन शुल्क समन्वय।",
        whoCanSeeEn = "Owner, Admin, Transport & Fee staff",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, परिवहन व शुल्क स्टाफ",
        sharedWithParentAppFields = listOf("transport"),
        retentionCategoryId = "left_student_identity_contact"
    ),
    STOCK_ISSUES(
        id = "stock_issues",
        labelEn = "Books, uniform & stock issues",
        labelHi = "पुस्तक, यूनिफ़ॉर्म व स्टॉक निर्गम",
        defaultPurposeEn = "Recording school items issued or sold to students and inventory tracking.",
        defaultPurposeHi = "छात्रों को जारी पुस्तक/यूनिफ़ॉर्म/स्टेशनरी और इन्वेंटरी रिकॉर्ड।",
        whoCanSeeEn = "Owner, Admin, Stock & Fee staff",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, स्टॉक व शुल्क स्टाफ",
        sharedWithParentAppFields = emptyList(),
        retentionCategoryId = "stock_issues"
    ),
    STAFF_DATA(
        id = "staff_data",
        labelEn = "Staff & teacher records",
        labelHi = "शिक्षक व स्टाफ विवरण",
        defaultPurposeEn = "Role-based access, timetable scheduling, teacher attendance, and payroll (Owner-gated).",
        defaultPurposeHi = "रोल-आधारित एक्सेस, समय-सारणी, शिक्षक उपस्थिति और वेतन प्रबंधन।",
        whoCanSeeEn = "Owner, Admin (salary is Owner-gated)",
        whoCanSeeHi = "स्वामी, व्यवस्थापक (वेतन स्वामी-नियंत्रित)",
        sharedWithParentAppFields = emptyList(),
        retentionCategoryId = "request_log"
    ),
    PARENT_APP_LINK(
        id = "parent_app_link",
        labelEn = "Parent app link & summaries",
        labelHi = "अभिभावक ऐप लिंक व सारांश",
        defaultPurposeEn = "Allowing linked guardians to view their own child's summary via one-time link codes.",
        defaultPurposeHi = "वन-टाइम लिंक कोड के माध्यम से अभिभावक को केवल अपने बच्चे का सारांश दिखाना।",
        whoCanSeeEn = "Owner, Admin, Student staff & linked Guardians (read-only summary only)",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, अधिकृत स्टाफ व लिंक किए गए अभिभावक (केवल सारांश)",
        sharedWithParentAppFields = listOf("childKey", "guardianUids"),
        retentionCategoryId = "parent_app_link_data"
    ),
    DRIVER_APP_LINK(
        id = "driver_app_link",
        labelEn = "Transport driver app link, bus summary, live trip & boarding",
        labelHi = "ड्राइवर ऐप लिंक, बस सारांश, लाइव यात्रा व बोर्डिंग",
        defaultPurposeEn = "Showing bus stops, active students, childKeys allowlist, and vehicle expiry dates to the linked driver; maintaining guardian UIDs (busViewers); sharing transient live bus location (busLive — no GPS history); and recording daily boarding marks (childBusStatus) & trip summaries (busTrips — counts/stop timestamps only, no coordinates) auto-expiring in ~8 days via TTL.",
        defaultPurposeHi = "केवल संबंधित बस के लिंक ड्राइवर को स्टॉप, सक्रिय छात्र, childKeys सूची और वाहन अंतिम तिथियाँ दिखाना; busViewers बनाए रखना; चालू यात्रा का लाइव स्थान (कोई GPS इतिहास नहीं) साझा करना; तथा ~8 दिन में TTL से स्वतः हटने वाले दैनिक बोर्डिंग मार्क (childBusStatus) व ट्रिप सारांश (busTrips, बिना निर्देशांक) सहेजना।",
        whoCanSeeEn = "Owner, Admin, Transport staff & linked Driver / eligible Guardians for that bus/child only",
        whoCanSeeHi = "स्वामी, व्यवस्थापक, परिवहन स्टाफ व केवल उस बस/छात्र के लिंक ड्राइवर / अधिकृत अभिभावक",
        sharedWithParentAppFields = emptyList(),
        retentionCategoryId = "driver_app_link_data"
    )
}

data class DataCategoryInventoryRow(
    val key: DataCategoryKey,
    val labelEn: String,
    val labelHi: String,
    val purposeText: String,
    val isCustomPurpose: Boolean,
    val whoCanSeeEn: String,
    val whoCanSeeHi: String,
    val retentionSummaryEn: String,
    val retentionSummaryHi: String,
    val sharedWithParentApp: Boolean,
    val parentAppAllowedFields: List<String>
)

object DataCategoryInventoryBuilder {
    /**
     * Pure builder for the "What data we keep and why" table covering all 12 real app categories.
     * Guarantees every `parentAppAllowedFields` item is strictly inside [ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS]
     * and never includes any forbidden/PII/internal fields.
     */
    fun build(
        profile: SchoolPrivacyProfile,
        retentionSettings: SchoolRetentionSettings = SchoolRetentionSettings(schoolId = profile.schoolId),
        isHindi: Boolean = false
    ): List<DataCategoryInventoryRow> {
        return DataCategoryKey.entries.map { cat ->
            val override = profile.categoryPurposeOverrides[cat.id]?.trim().orEmpty()
            val purpose = if (override.isNotBlank()) {
                override
            } else {
                suiteUiStr(isHindi, cat.defaultPurposeHi, cat.defaultPurposeEn)
            }
            val retCat = RetentionCategory.fromId(cat.retentionCategoryId)
            val rule = retCat?.let { retentionSettings.ruleFor(it) }
            val (retEn, retHi) = if (rule != null && rule.mode == RetentionRuleMode.FLAG_AFTER_YEARS && rule.years > 0) {
                "Flag for review ${rule.years} yr(s) after leaving (manual Owner erasure only)" to
                    "स्कूल छोड़ने के ${rule.years} वर्ष बाद समीक्षा हेतु चिह्नित (केवल स्वामी द्वारा)"
            } else {
                "Keep (no automatic deletion)" to "सुरक्षित रखें (स्वतः विलोपन बंद)"
            }
            val verifiedParentFields = cat.sharedWithParentAppFields.filter {
                it in ChildSummaryContract.ALLOWED_TOP_LEVEL_KEYS
            }
            DataCategoryInventoryRow(
                key = cat,
                labelEn = cat.labelEn,
                labelHi = cat.labelHi,
                purposeText = purpose,
                isCustomPurpose = override.isNotBlank(),
                whoCanSeeEn = cat.whoCanSeeEn,
                whoCanSeeHi = cat.whoCanSeeHi,
                retentionSummaryEn = retEn,
                retentionSummaryHi = retHi,
                sharedWithParentApp = verifiedParentFields.isNotEmpty(),
                parentAppAllowedFields = verifiedParentFields
            )
        }
    }
}

data class PrivacyNoticeSection(
    val titleEn: String,
    val titleHi: String,
    val body: String,
    val isEditableBySchool: Boolean = true
)

object PrivacyNoticeTemplateRenderer {
    fun buildSections(
        profile: SchoolPrivacyProfile,
        schoolDisplayName: String,
        retentionSettings: SchoolRetentionSettings = SchoolRetentionSettings(schoolId = profile.schoolId),
        isHindi: Boolean = false
    ): List<PrivacyNoticeSection> {
        val controller = profile.dataControllerName.ifBlank { schoolDisplayName.ifBlank { "[School / Trust Name — edit in Privacy Profile]" } }
        val effectiveDate = profile.noticeEffectiveDateIso.ifBlank { "[Effective Date — set in Privacy Profile]" }
        val responsePromise = if (profile.responseTimePromiseDays > 0) {
            suiteUiFmt(isHindi, "{0} दिन", "{0} days", profile.responseTimePromiseDays)
        } else {
            suiteUiStr(isHindi, "[स्कूल द्वारा निर्धारित की जाने वाली अवधि]", "[Set response period in Privacy Profile]")
        }
        val intro = profile.noticeIntroText.ifBlank {
            suiteUiFmt(isHindi, "{0} अपने छात्रों, अभिभावकों और स्टाफ के व्यक्तिगत डेटा की गोपनीयता का सम्मान करता है। यह सूचना बताती है कि विद्यालय इस स्कूल प्रबंधन ऐप के माध्यम से कौन-सा डेटा क्यों रखता है और अभिभावकों के क्या अधिकार हैं।", "{0} respects the privacy of students, parents/guardians, and staff. This notice explains what personal data the school records using this school management app, why it is kept, and how parents/guardians can exercise their rights.", controller)
        }
        val rights = profile.noticeRightsText.ifBlank {
            suiteUiFmt(isHindi, "अभिभावक/डेटा प्रिंसिपल अपने बच्चे के रिकॉर्ड की प्रति (Data Copy), त्रुटि सुधार, सहमति वापसी, लागू होने पर डेटा विलोपन/अनामीकरण, तथा शिकायत निवारण के लिए नीचे दिए गए शिकायत अधिकारी से संपर्क कर सकते हैं। लक्षित उत्तर अवधि: {0}।", "Parents/guardians (data principals) may contact the school's Grievance Officer below to request a copy of their child's records, correction of inaccurate details, withdrawal of consent, erasure/anonymisation where permitted by applicable law, or grievance redressal. Target response time set by school: {0}.", responsePromise)
        }
        val sharing = profile.noticeSharingText.ifBlank {
            suiteUiStr(isHindi, "विद्यालय छात्रों का व्यक्तिगत डेटा किसी विज्ञापन नेटवर्क को नहीं भेजता। अभिभावक ऐप (Parent app) में केवल सीमित, केवल-पढ़ने योग्य सारांश तभी साझा होता है जब अभिभावक लिंक कोड के माध्यम से जुड़ते हैं और अभिभावक ऐप सहमति सक्रिय हो। यदि विद्यालय ट्रांसपोर्ट ड्राइवर ऐप उपयोग करता है, तो केवल उस बस के लिंक किए गए ड्राइवर को स्टॉप और आवंटित छात्रों का नाम/कक्षा (बिना फ़ोन नंबर, पता, शुल्क या लाइसेंस/दस्तावेज़ नंबर के) केवल पढ़ने के लिए दिखता है।", "The school does not send student or guardian personal data to advertising networks or behavioural trackers. If the optional companion Parent app is enabled with consent, only a minimal read-only summary is shared with linked guardians. If the optional Transport Driver app is linked to a bus, only the assigned driver sees that bus's stops, student name/class/section, and vehicle document expiry dates (read-only — never phone numbers, addresses, fees, or driver licence/document numbers).")
        }
        val security = profile.noticeSecurityText.ifBlank {
            suiteUiStr(isHindi, "डेटा रोल-आधारित अनुमतियों और क्लाउड सुरक्षा नियमों के अंतर्गत सुरक्षित रखा जाता है। पूरा 12-अंकीय आधार नंबर इस ऐप में कभी सहेजा नहीं जाता। किसी भी बैकअप या निर्यात को केवल अधिकृत स्टाफ द्वारा सुरक्षित रखा जाना चाहिए।", "School records are protected with role-based staff access controls and cloud security rules. Full 12-digit Aadhaar numbers are never stored in this app. Exported files and backups are handled only by authorised school personnel.")
        }
        val grievanceText = buildString {
            appendLine(suiteUiFmt(isHindi, "डेटा नियंत्रक (स्कूल/ट्रस्ट): {0}", "Data Controller (School / Trust): {0}", controller))
            appendLine(suiteUiFmt(isHindi, "सूचना संस्करण: {0} | प्रभावी तिथि: {1}", "Notice Version: {0} | Effective Date: {1}", profile.noticeVersion, effectiveDate))
            appendLine(if (isHindi) "शिकायत अधिकारी: ${profile.grievanceOfficerName.ifBlank { "[नाम दर्ज करें]" }}" else "Grievance Officer: ${profile.grievanceOfficerName.ifBlank { "[Set name]" }}")
            if (profile.grievanceOfficerPhone.isNotBlank()) appendLine("Phone: ${profile.grievanceOfficerPhone}")
            if (profile.grievanceOfficerEmail.isNotBlank()) appendLine("Email: ${profile.grievanceOfficerEmail}")
            if (profile.grievanceOfficerAddress.isNotBlank()) appendLine("Address: ${profile.grievanceOfficerAddress}")
            if (profile.grievanceOfficeHours.isNotBlank()) appendLine("Office hours: ${profile.grievanceOfficeHours}")
            if (profile.dpoName.isNotBlank() || profile.dpoEmail.isNotBlank()) {
                appendLine("DPO (optional): ${profile.dpoName} ${profile.dpoEmail} ${profile.dpoPhone}".trim())
            }
            val policyRef = if (LegalConfig.isConfiguredUrl(LegalConfig.PRIVACY_POLICY_URL)) {
                "${LegalConfig.PRIVACY_POLICY_URL} (${LegalConfig.CONTACT_EMAIL_PLACEHOLDER})"
            } else {
                LegalConfig.CONTACT_EMAIL_PLACEHOLDER
            }
            appendLine("App platform policy reference: $policyRef")
        }.trim()

        val inventoryRows = DataCategoryInventoryBuilder.build(profile, retentionSettings, isHindi = isHindi)
        val inventorySummary = inventoryRows.joinToString("\n") { row ->
            val parentTag = if (row.sharedWithParentApp) {
                "Parent app: ${row.parentAppAllowedFields.joinToString(", ")}"
            } else {
                "Parent app: No"
            }
            "• ${if (isHindi) row.labelHi else row.labelEn}: ${row.purposeText} [${if (isHindi) row.retentionSummaryHi else row.retentionSummaryEn}; $parentTag]"
        }

        return listOf(
            PrivacyNoticeSection(
                titleEn = "Important Note (School-Editable Notice)",
                titleHi = "महत्वपूर्ण सूचना (स्कूल द्वारा संपादनीय)",
                body = if (isHindi) PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_HI else PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN,
                isEditableBySchool = false
            ),
            PrivacyNoticeSection(
                titleEn = "1. Overview & Data Controller",
                titleHi = "1. परिचय एवं डेटा नियंत्रक",
                body = intro
            ),
            PrivacyNoticeSection(
                titleEn = "2. What Data We Keep and Why",
                titleHi = "2. हम कौन-सा डेटा क्यों रखते हैं",
                body = inventorySummary
            ),
            PrivacyNoticeSection(
                titleEn = "3. Your Rights (Access, Correction, Consent Withdrawal, Erasure & Grievance)",
                titleHi = "3. आपके अधिकार (डेटा-प्रति, सुधार, सहमति वापसी, विलोपन और शिकायत)",
                body = rights
            ),
            PrivacyNoticeSection(
                titleEn = "4. Sharing, Companion Parent App, Live Bus Location & No Child Ad-Tracking",
                titleHi = "4. डेटा साझाकरण, अभिभावक ऐप, लाइव बस स्थान व विज्ञापन-रहित गोपनीयता",
                body = buildString {
                    appendLine(sharing)
                    appendLine()
                    appendLine(suiteUiStr(isHindi, "लाइव बस स्थान सूचना (स्कूल द्वारा संपादनीय):", "Live Bus Location Notice (School-Editable):"))
                    append(profile.effectiveLiveBusNotice(isHindi))
                }
            ),
            PrivacyNoticeSection(
                titleEn = "5. Security & Safeguards",
                titleHi = "5. सुरक्षा और बचाव उपाय",
                body = security
            ),
            PrivacyNoticeSection(
                titleEn = "6. Grievance Officer & Contact Details",
                titleHi = "6. शिकायत अधिकारी व संपर्क विवरण",
                body = grievanceText
            )
        )
    }

    fun renderHtml(
        profile: SchoolPrivacyProfile,
        schoolDisplayName: String,
        retentionSettings: SchoolRetentionSettings = SchoolRetentionSettings(schoolId = profile.schoolId),
        isHindi: Boolean = false
    ): String {
        val controller = escapeHtml(profile.dataControllerName.ifBlank { schoolDisplayName.ifBlank { "School Name" } })
        val effective = escapeHtml(profile.noticeEffectiveDateIso.ifBlank { "[Set effective date]" })
        val version = escapeHtml(profile.noticeVersion.ifBlank { "1.0" })
        val sections = buildSections(profile, schoolDisplayName, retentionSettings, isHindi = isHindi)
        val rows = DataCategoryInventoryBuilder.build(profile, retentionSettings, isHindi = isHindi)

        return buildString {
            appendLine("<!DOCTYPE html>")
            val htmlLang = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value.let {
                if (it != com.example.domain.RegionalLanguageRegistry.DEFAULT_CODE) it else if (isHindi) "hi" else "en"
            }
            appendLine("<html lang=\"$htmlLang\">")
            appendLine("<head>")
            appendLine("  <meta charset=\"UTF-8\" />")
            appendLine("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />")
            appendLine("  <title>${suiteUiStr(isHindi, "गोपनीयता सूचना", "Privacy Notice")} — $controller</title>")
            appendLine("  <style>")
            appendLine("    body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #1f2937; max-width: 860px; margin: 0 auto; padding: 24px 16px 48px; line-height: 1.6; }")
            appendLine("    h1 { color: #0f4c81; margin-bottom: 4px; }")
            appendLine("    h2 { color: #0f4c81; border-bottom: 1px solid #d1d5db; padding-bottom: 4px; margin-top: 28px; }")
            appendLine("    .meta { color: #4b5563; font-size: 0.92rem; margin-bottom: 16px; }")
            appendLine("    .disclaimer { background: #fffbeb; border: 1px solid #f59e0b; border-radius: 8px; padding: 12px 14px; margin: 16px 0; font-size: 0.92rem; }")
            appendLine("    .editable-tag { display: inline-block; font-size: 0.75rem; background: #e0f2fe; color: #0369a1; border-radius: 4px; padding: 2px 6px; margin-left: 8px; vertical-align: middle; }")
            appendLine("    table { width: 100%; border-collapse: collapse; margin-top: 12px; font-size: 0.9rem; }")
            appendLine("    th, td { border: 1px solid #d1d5db; padding: 8px 10px; text-align: left; vertical-align: top; }")
            appendLine("    th { background: #f3f4f6; }")
            appendLine("    p { white-space: pre-line; }")
            appendLine("  </style>")
            appendLine("</head>")
            appendLine("<body>")
            appendLine("  <h1>${suiteUiStr(isHindi, "गोपनीयता सूचना", "Privacy Notice")} — $controller</h1>")
            appendLine("  <div class=\"meta\">${suiteUiStr(isHindi, "संस्करण", "Version")} $version &bull; ${suiteUiStr(isHindi, "प्रभावी तिथि", "Effective Date")}: $effective &bull; ${suiteUiStr(isHindi, "भाषाएँ", "Languages")}: ${escapeHtml(profile.languages.joinToString(", "))}</div>")
            appendLine("  <div class=\"disclaimer\"><strong>${suiteUiStr(isHindi, "प्रकाशित करने से पहले समीक्षा करें:", "Review before publishing:")}</strong> ${escapeHtml(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_EN)}<br/>${escapeHtml(PrivacyDpdpNotices.LAWYER_CA_DISCLAIMER_HI)}</div>")
            sections.drop(1).forEach { sec ->
                val title = escapeHtml(suiteUiStr(isHindi, sec.titleHi, sec.titleEn))
                val badge = if (sec.isEditableBySchool) "<span class=\"editable-tag\">${suiteUiStr(isHindi, "स्कूल द्वारा संपादनीय", "School-editable")}</span>" else ""
                appendLine("  <h2>$title$badge</h2>")
                if (sec.titleEn.startsWith("2.")) {
                    appendLine("  <table>")
                    appendLine("    <thead><tr><th>${suiteUiStr(isHindi, "डेटा श्रेणी", "Data Category")}</th><th>${suiteUiStr(isHindi, "उद्देश्य (स्कूल संपादनीय)", "Purpose (School-Editable)")}</th><th>${suiteUiStr(isHindi, "कौन देख सकता है", "Who Can See")}</th><th>${suiteUiStr(isHindi, "संग्रहण अवधि", "Retention")}</th><th>${suiteUiStr(isHindi, "अभिभावक ऐप के साथ साझा", "Shared with Parent App")}</th></tr></thead>")
                    appendLine("    <tbody>")
                    rows.forEach { r ->
                        val sharedText = if (r.sharedWithParentApp) "${suiteUiStr(isHindi, "हाँ", "Yes")} (${r.parentAppAllowedFields.joinToString(", ")})" else suiteUiStr(isHindi, "नहीं", "No")
                        appendLine(
                            "      <tr>" +
                                "<td>${escapeHtml(suiteUiStr(isHindi, r.labelHi, r.labelEn))}</td>" +
                                "<td>${escapeHtml(r.purposeText)}</td>" +
                                "<td>${escapeHtml(suiteUiStr(isHindi, r.whoCanSeeHi, r.whoCanSeeEn))}</td>" +
                                "<td>${escapeHtml(suiteUiStr(isHindi, r.retentionSummaryHi, r.retentionSummaryEn))}</td>" +
                                "<td>${escapeHtml(sharedText)}</td>" +
                                "</tr>"
                        )
                    }
                    appendLine("    </tbody>")
                    appendLine("  </table>")
                } else {
                    appendLine("  <p>${escapeHtml(sec.body)}</p>")
                }
            }
            appendLine("</body>")
            appendLine("</html>")
        }
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}

// =============================================================================
// PART 2 — PER-STUDENT CONSENT REGISTER
// =============================================================================

enum class ConsentChannel(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    PAPER_FORM("PAPER_FORM", "Paper form", "कागज़ी फ़ॉर्म"),
    IN_PERSON("IN_PERSON", "In person", "व्यक्तिगत रूप से"),
    WHATSAPP("WHATSAPP", "WhatsApp", "व्हाट्सऐप"),
    APP("APP", "App", "ऐप");

    companion object {
        fun fromRaw(raw: String?): ConsentChannel =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: PAPER_FORM
    }
}

enum class ConsentStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    PENDING("PENDING", "Pending", "लंबित"),
    GIVEN("GIVEN", "Given", "सहमति प्राप्त"),
    WITHDRAWN("WITHDRAWN", "Withdrawn", "वापस ली गई");

    companion object {
        fun fromRaw(raw: String?): ConsentStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

/**
 * Single consent entry for one purpose on a student's `consentRecords/{studentId}` doc.
 * Strictly stores guardian name + relation only — NO ID numbers, NO images/signatures.
 */
data class ConsentEntry(
    val purposeKey: String = "",
    val status: ConsentStatus = ConsentStatus.PENDING,
    val givenByName: String = "",
    val givenByRelation: String = "",
    val consentDateIso: String = "",
    val channel: ConsentChannel = ConsentChannel.PAPER_FORM,
    val noticeVersionAccepted: String = "",
    val withdrawalDateIso: String = "",
    val withdrawalReason: String = "",
    val recordedByUid: String = "",
    val updatedAtMs: Long = 0L,
    val carriedFromSession: String = "",
    val carriedFromStudentId: String = ""
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "purposeKey" to purposeKey.trim().take(48),
        "status" to status.wireValue,
        "givenByName" to givenByName.trim().take(100),
        "givenByRelation" to givenByRelation.trim().take(40),
        "consentDateIso" to consentDateIso.trim().take(20),
        "channel" to channel.wireValue,
        "noticeVersionAccepted" to noticeVersionAccepted.trim().take(24),
        "withdrawalDateIso" to withdrawalDateIso.trim().take(20),
        "withdrawalReason" to withdrawalReason.trim().take(240),
        "recordedByUid" to recordedByUid.trim().take(128),
        "updatedAtMs" to updatedAtMs.coerceAtLeast(0L)
    ).apply {
        if (carriedFromSession.isNotBlank()) {
            put("carriedFromSession", carriedFromSession.trim().take(30))
        }
        if (carriedFromStudentId.isNotBlank()) {
            put("carriedFromStudentId", carriedFromStudentId.trim().take(128))
        }
    }

    companion object {
        fun fromMap(purposeKey: String, map: Map<*, *>?): ConsentEntry {
            if (map == null) return ConsentEntry(purposeKey = purposeKey)
            return ConsentEntry(
                purposeKey = (map["purposeKey"] as? String)?.trim()?.ifBlank { purposeKey } ?: purposeKey,
                status = ConsentStatus.fromRaw(map["status"] as? String),
                givenByName = (map["givenByName"] as? String)?.trim().orEmpty(),
                givenByRelation = (map["givenByRelation"] as? String)?.trim().orEmpty(),
                consentDateIso = (map["consentDateIso"] as? String)?.trim().orEmpty(),
                channel = ConsentChannel.fromRaw(map["channel"] as? String),
                noticeVersionAccepted = (map["noticeVersionAccepted"] as? String)?.trim().orEmpty(),
                withdrawalDateIso = (map["withdrawalDateIso"] as? String)?.trim().orEmpty(),
                withdrawalReason = (map["withdrawalReason"] as? String)?.trim().orEmpty(),
                recordedByUid = (map["recordedByUid"] as? String)?.trim().orEmpty(),
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L,
                carriedFromSession = (map["carriedFromSession"] as? String)?.trim().orEmpty(),
                carriedFromStudentId = (map["carriedFromStudentId"] as? String)?.trim().orEmpty()
            )
        }
    }
}

/**
 * Firestore document: `organisations/{orgId}/consentRecords/{studentId}`
 */
data class StudentConsentRecord(
    val studentId: String = "",
    val schoolId: String = "",
    val entries: Map<String, ConsentEntry> = emptyMap(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedAtMs: Long = 0L
) {
    fun entryFor(purposeKey: String): ConsentEntry =
        entries[purposeKey] ?: ConsentEntry(purposeKey = purposeKey, status = ConsentStatus.PENDING)

    fun toFirestoreMap(actorUid: String, actorName: String, nowMs: Long): Map<String, Any> = linkedMapOf(
        "studentId" to studentId.trim(),
        "schoolId" to schoolId.trim(),
        "entries" to entries.entries.take(PrivacyDpdpNotices.MAX_PURPOSES_PER_SCHOOL)
            .associate { (k, v) -> k.trim().take(48) to v.toMap() },
        "updatedByUid" to actorUid,
        "updatedByName" to actorName.trim().take(120),
        "updatedAtMs" to nowMs
    )

    companion object {
        fun fromMap(docId: String, map: Map<String, Any?>?): StudentConsentRecord? {
            if (map == null) return null
            val rawEntries = (map["entries"] as? Map<*, *>).orEmpty()
            val parsedEntries = LinkedHashMap<String, ConsentEntry>()
            rawEntries.forEach { (k, v) ->
                val key = (k as? String)?.trim().orEmpty()
                val vMap = v as? Map<*, *>
                if (key.isNotBlank() && vMap != null) {
                    parsedEntries[key] = ConsentEntry.fromMap(key, vMap)
                }
            }
            return StudentConsentRecord(
                studentId = (map["studentId"] as? String)?.trim()?.ifBlank { docId } ?: docId,
                schoolId = (map["schoolId"] as? String)?.trim().orEmpty(),
                entries = parsedEntries,
                updatedByUid = (map["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (map["updatedByName"] as? String)?.trim().orEmpty(),
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

data class ConsentValidationResult(
    val isValid: Boolean,
    val errorEn: String = "",
    val errorHi: String = ""
)

data class ConsentCompletenessSummary(
    val totalActivePurposes: Int,
    val givenCount: Int,
    val withdrawnCount: Int,
    val pendingCount: Int,
    val pendingPurposeNamesEn: List<String>,
    val pendingPurposeNamesHi: List<String>
) {
    val completionRatio: Float
        get() = if (totalActivePurposes <= 0) 1f else (givenCount.toFloat() / totalActivePurposes.toFloat()).coerceIn(0f, 1f)

    val hasAnyPending: Boolean get() = pendingCount > 0
}

data class ConsentWithdrawalEffect(
    val purposeKey: String,
    val purposeNameEn: String,
    val purposeNameHi: String,
    val revokeParentAppAccess: Boolean = false,
    val hideStudentPhoto: Boolean = false,
    val disableWhatsAppShare: Boolean = false,
    val showGeneralWarningChip: Boolean = false
)

data class ClassPendingConsentRow(
    val studentDocId: String,
    val studentName: String,
    val className: String,
    val section: String,
    val admNo: String,
    val guardianMobile: String,
    val givenCount: Int,
    val totalPurposes: Int,
    val pendingPurposesEn: List<String>,
    val pendingPurposesHi: List<String>
)

data class BulkConsentUndoSnapshot(
    val purposeKey: String,
    val purposeLabel: String,
    val previousRecordsByStudentId: Map<String, StudentConsentRecord?>,
    val affectedStudentIds: List<String>,
    val createdAtMs: Long = System.currentTimeMillis()
)

object ConsentRegisterEngine {
    private val LONG_DIGIT_ID_REGEX = Regex("""(?<!\d)\d{11,16}(?!\d)""")

    fun validateNoSensitiveIdNumbers(text: String, fieldLabelEn: String = "Text", fieldLabelHi: String = "पाठ"): ConsentValidationResult {
        if (text.isBlank()) return ConsentValidationResult(isValid = true)
        if (WhatsAppPrivacySanitizer.containsSensitiveDocumentNumber(text) || LONG_DIGIT_ID_REGEX.containsMatchIn(text)) {
            return ConsentValidationResult(
                isValid = false,
                errorEn = "$fieldLabelEn must not contain Aadhaar, PAN, or government ID numbers.",
                errorHi = "$fieldLabelHi में आधार, पैन या सरकारी आईडी नंबर दर्ज न करें।"
            )
        }
        return ConsentValidationResult(isValid = true)
    }

    fun validateConsentEntry(entry: ConsentEntry): ConsentValidationResult {
        if (entry.purposeKey.isBlank()) {
            return ConsentValidationResult(false, "Purpose key is required.", "उद्देश्य चुनना आवश्यक है।")
        }
        if (entry.status == ConsentStatus.GIVEN && entry.givenByName.trim().isEmpty()) {
            return ConsentValidationResult(
                false,
                "Please enter father/mother/guardian name.",
                "कृपया पिता/माता/अभिभावक का नाम दर्ज करें।"
            )
        }
        val nameCheck = validateNoSensitiveIdNumbers(entry.givenByName, "Guardian name", "अभिभावक नाम")
        if (!nameCheck.isValid) return nameCheck
        val reasonCheck = validateNoSensitiveIdNumbers(entry.withdrawalReason, "Withdrawal reason", "वापसी का कारण")
        if (!reasonCheck.isValid) return reasonCheck
        if (entry.withdrawalReason.length > 240) {
            return ConsentValidationResult(false, "Withdrawal reason must be 240 characters or fewer.", "वापसी का कारण 240 अक्षरों से कम रखें।")
        }
        return ConsentValidationResult(true)
    }

    fun evaluateCompleteness(
        purposes: List<ConsentPurposeDefinition>,
        record: StudentConsentRecord?
    ): ConsentCompletenessSummary {
        val active = purposes.filter { it.active }
        if (active.isEmpty()) {
            return ConsentCompletenessSummary(0, 0, 0, 0, emptyList(), emptyList())
        }
        var given = 0
        var withdrawn = 0
        val pendingEn = mutableListOf<String>()
        val pendingHi = mutableListOf<String>()
        active.forEach { p ->
            when (record?.entries?.get(p.key)?.status ?: ConsentStatus.PENDING) {
                ConsentStatus.GIVEN -> given++
                ConsentStatus.WITHDRAWN -> withdrawn++
                ConsentStatus.PENDING -> {
                    pendingEn += p.displayName(isHindi = false)
                    pendingHi += p.displayName(isHindi = true)
                }
            }
        }
        return ConsentCompletenessSummary(
            totalActivePurposes = active.size,
            givenCount = given,
            withdrawnCount = withdrawn,
            pendingCount = pendingEn.size,
            pendingPurposeNamesEn = pendingEn,
            pendingPurposeNamesHi = pendingHi
        )
    }

    fun hasPendingConsent(
        purposes: List<ConsentPurposeDefinition>,
        record: StudentConsentRecord?
    ): Boolean = evaluateCompleteness(purposes, record).hasAnyPending

    fun hasMissingRequiredAdmissionConsent(
        profile: SchoolPrivacyProfile,
        selectedGivenPurposeKeys: Set<String>
    ): List<ConsentPurposeDefinition> {
        if (!profile.requireConsentBeforeAdmissionComplete) return emptyList()
        return profile.activePurposes().filter { it.requiredForAdmission && it.key !in selectedGivenPurposeKeys }
    }

    fun isEffectWithdrawn(
        purposes: List<ConsentPurposeDefinition>,
        record: StudentConsentRecord?,
        effectKind: ConsentPurposeEffectKind
    ): Boolean {
        if (record == null) return false
        return purposes.any { p ->
            p.effectKind == effectKind && record.entries[p.key]?.status == ConsentStatus.WITHDRAWN
        }
    }

    fun isPhotoConsentWithdrawn(
        purposes: List<ConsentPurposeDefinition>,
        record: StudentConsentRecord?
    ): Boolean = isEffectWithdrawn(purposes, record, ConsentPurposeEffectKind.PHOTO_USE)

    fun isWhatsAppConsentWithdrawn(
        purposes: List<ConsentPurposeDefinition>,
        record: StudentConsentRecord?
    ): Boolean = isEffectWithdrawn(purposes, record, ConsentPurposeEffectKind.WHATSAPP)

    fun isParentAppConsentWithdrawn(
        purposes: List<ConsentPurposeDefinition>,
        record: StudentConsentRecord?
    ): Boolean = isEffectWithdrawn(purposes, record, ConsentPurposeEffectKind.PARENT_APP)

    fun activeWarningWithdrawnPurposes(
        purposes: List<ConsentPurposeDefinition>,
        record: StudentConsentRecord?
    ): List<ConsentPurposeDefinition> {
        if (record == null) return emptyList()
        return purposes.filter { p ->
            p.effectKind == ConsentPurposeEffectKind.GENERAL &&
                record.entries[p.key]?.status == ConsentStatus.WITHDRAWN
        }
    }

    /**
     * Explicit, unit-tested withdrawal effect planner:
     * - PARENT_APP -> revokes all active link codes & removes linked guardians
     * - PHOTO_USE  -> hides photo in profile, ID cards, exports & drops `photoUrl` in `ChildSummaryEngine`
     * - WHATSAPP   -> disables WhatsApp share buttons for that student with an explanatory `StatusChip`
     * - GENERAL    -> shows a clear warning chip on the student profile
     */
    fun planWithdrawalEffect(
        purposes: List<ConsentPurposeDefinition>,
        withdrawnPurposeKey: String
    ): ConsentWithdrawalEffect {
        val purpose = purposes.firstOrNull { it.key == withdrawnPurposeKey }
        val kind = purpose?.effectKind ?: inferEffectKindFromKey(withdrawnPurposeKey)
        val nameEn = purpose?.displayName(isHindi = false) ?: withdrawnPurposeKey
        val nameHi = purpose?.displayName(isHindi = true) ?: withdrawnPurposeKey
        return ConsentWithdrawalEffect(
            purposeKey = withdrawnPurposeKey,
            purposeNameEn = nameEn,
            purposeNameHi = nameHi,
            revokeParentAppAccess = kind == ConsentPurposeEffectKind.PARENT_APP,
            hideStudentPhoto = kind == ConsentPurposeEffectKind.PHOTO_USE,
            disableWhatsAppShare = kind == ConsentPurposeEffectKind.WHATSAPP,
            showGeneralWarningChip = kind == ConsentPurposeEffectKind.GENERAL
        )
    }

    private fun inferEffectKindFromKey(key: String): ConsentPurposeEffectKind {
        val norm = key.lowercase(Locale.US)
        return when {
            norm.contains("parent_app") || norm.contains("parentapp") -> ConsentPurposeEffectKind.PARENT_APP
            norm.contains("photo") -> ConsentPurposeEffectKind.PHOTO_USE
            norm.contains("whatsapp") -> ConsentPurposeEffectKind.WHATSAPP
            else -> ConsentPurposeEffectKind.GENERAL
        }
    }

    fun buildClassPendingReport(
        students: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        purposes: List<ConsentPurposeDefinition>,
        recordsByStudentId: Map<String, StudentConsentRecord>,
        classFilter: String = ""
    ): List<ClassPendingConsentRow> {
        val activePurposes = purposes.filter { it.active }
        if (activePurposes.isEmpty()) return emptyList()
        return students
            .filter { st ->
                classFilter.isBlank() || st.className.equals(classFilter.trim(), ignoreCase = true)
            }
            .mapNotNull { st ->
                val docId = studentDocIdByLongId[st.id] ?: st.id.toString()
                val summary = evaluateCompleteness(activePurposes, recordsByStudentId[docId])
                if (!summary.hasAnyPending) return@mapNotNull null
                ClassPendingConsentRow(
                    studentDocId = docId,
                    studentName = st.name,
                    className = st.className,
                    section = st.section,
                    admNo = st.admNo,
                    guardianMobile = st.mobile,
                    givenCount = summary.givenCount,
                    totalPurposes = summary.totalActivePurposes,
                    pendingPurposesEn = summary.pendingPurposeNamesEn,
                    pendingPurposesHi = summary.pendingPurposeNamesHi
                )
            }
            .sortedWith(compareBy<ClassPendingConsentRow> { it.className }.thenBy { it.section }.thenBy { it.studentName.lowercase(Locale.US) })
    }

    fun buildClassPendingCsv(rows: List<ClassPendingConsentRow>): String = buildString {
        append('\uFEFF')
        appendLine("Admission No,Student Name,Class,Section,Given,Total Purposes,Pending Purposes")
        rows.forEach { r ->
            appendLine(
                listOf(
                    csvCell(r.admNo),
                    csvCell(r.studentName),
                    csvCell(r.className),
                    csvCell(r.section),
                    r.givenCount.toString(),
                    r.totalPurposes.toString(),
                    csvCell(r.pendingPurposesEn.joinToString("; "))
                ).joinToString(",")
            )
        }
    }

    /**
     * Builds a guardian WhatsApp reminder listing pending purposes by NAME only, sanitized via [WhatsAppPrivacySanitizer].
     */
    fun buildWhatsAppPendingReminder(
        studentName: String,
        schoolName: String,
        pendingPurposeNames: List<String>,
        grievanceContactLine: String = "",
        isHindi: Boolean = false
    ): String {
        val cleanNames = pendingPurposeNames.map { it.trim() }.filter { it.isNotEmpty() }
        val bulletList = cleanNames.joinToString("\n") { "• $it" }
        val raw = if (isHindi) {
            buildString {
                appendLine("नमस्ते,")
                appendLine("$schoolName में छात्र $studentName के लिए निम्नलिखित सहमतियाँ लंबित हैं:")
                appendLine(bulletList)
                appendLine("कृपया स्कूल कार्यालय में या सहमति फ़ॉर्म पर अपनी सहमति दर्ज कराएँ।")
                if (grievanceContactLine.isNotBlank()) appendLine("संपर्क: $grievanceContactLine")
            }.trim()
        } else {
            buildString {
                appendLine("Hello,")
                appendLine("For student $studentName at $schoolName, the following parent/guardian consents are currently pending:")
                appendLine(bulletList)
                appendLine("Please submit your signed consent form at the school office or reply as instructed by the school.")
                if (grievanceContactLine.isNotBlank()) appendLine("Contact: $grievanceContactLine")
            }.trim()
        }
        return WhatsAppPrivacySanitizer.sanitizeOutgoingText(raw)
    }

    private fun csvCell(raw: String): String {
        val safe = raw.replace("\"", "\"\"")
        val prefix = if (safe.startsWith("=") || safe.startsWith("+") || safe.startsWith("-") || safe.startsWith("@")) "'" else ""
        return "\"$prefix$safe\""
    }
}

// =============================================================================
// PART 3 — DATA-PRINCIPAL REQUESTS
// =============================================================================

enum class DataPrincipalRequestType(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    ACCESS_COPY("ACCESS_COPY", "Data Copy (Access)", "डेटा-प्रति (Access Copy)"),
    CORRECTION("CORRECTION", "Correction", "डेटा सुधार (Correction)"),
    ERASURE("ERASURE", "Erasure / Anonymise", "विलोपन / अनामीकरण (Erasure)"),
    WITHDRAW_CONSENT("WITHDRAW_CONSENT", "Withdraw Consent", "सहमति वापसी"),
    GRIEVANCE("GRIEVANCE", "Grievance", "शिकायत (Grievance)"),
    OTHER("OTHER", "Other", "अन्य");

    companion object {
        fun fromRaw(raw: String?): DataPrincipalRequestType =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: OTHER
    }
}

enum class DataPrincipalRequestStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    OPEN("OPEN", "Open", "खुला"),
    IN_PROGRESS("IN_PROGRESS", "In Progress", "प्रगति पर"),
    DONE("DONE", "Done", "पूर्ण"),
    REJECTED("REJECTED", "Rejected", "अस्वीकृत");

    val isClosed: Boolean get() = this == DONE || this == REJECTED

    companion object {
        fun fromRaw(raw: String?): DataPrincipalRequestStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: OPEN
    }
}

/**
 * Firestore document: `organisations/{orgId}/dataRequests/{id}`
 */
data class DataPrincipalRequestRecord(
    val id: String = "",
    val schoolId: String = "",
    val type: DataPrincipalRequestType = DataPrincipalRequestType.ACCESS_COPY,
    val studentId: String = "",
    val studentDisplayName: String = "",
    val requestedByName: String = "",
    val requestedByRelation: String = "",
    val receivedDateIso: String = "",
    val channel: ConsentChannel = ConsentChannel.IN_PERSON,
    val details: String = "",
    val dueDateIso: String = "",
    val status: DataPrincipalRequestStatus = DataPrincipalRequestStatus.OPEN,
    val resolutionNote: String = "",
    val handledByUid: String = "",
    val handledByName: String = "",
    val closedDateIso: String = "",
    val updatedAtMs: Long = 0L
) {
    fun toFirestoreMap(actorUid: String, actorName: String, nowMs: Long): Map<String, Any> = linkedMapOf(
        "schoolId" to schoolId.trim(),
        "type" to type.wireValue,
        "studentId" to studentId.trim().take(128),
        "studentDisplayName" to studentDisplayName.trim().take(120),
        "requestedByName" to requestedByName.trim().take(120),
        "requestedByRelation" to requestedByRelation.trim().take(40),
        "receivedDateIso" to receivedDateIso.trim().take(20),
        "channel" to channel.wireValue,
        "details" to details.trim().take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN),
        "dueDateIso" to dueDateIso.trim().take(20),
        "status" to status.wireValue,
        "resolutionNote" to resolutionNote.trim().take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN),
        "handledByUid" to handledByUid.ifBlank { actorUid }.take(128),
        "handledByName" to handledByName.ifBlank { actorName }.trim().take(120),
        "closedDateIso" to closedDateIso.trim().take(20),
        "updatedAtMs" to nowMs
    )

    companion object {
        fun fromMap(docId: String, map: Map<String, Any?>?): DataPrincipalRequestRecord? {
            if (map == null) return null
            return DataPrincipalRequestRecord(
                id = docId,
                schoolId = (map["schoolId"] as? String)?.trim().orEmpty(),
                type = DataPrincipalRequestType.fromRaw(map["type"] as? String),
                studentId = (map["studentId"] as? String)?.trim().orEmpty(),
                studentDisplayName = (map["studentDisplayName"] as? String)?.trim().orEmpty(),
                requestedByName = (map["requestedByName"] as? String)?.trim().orEmpty(),
                requestedByRelation = (map["requestedByRelation"] as? String)?.trim().orEmpty(),
                receivedDateIso = (map["receivedDateIso"] as? String)?.trim().orEmpty(),
                channel = ConsentChannel.fromRaw(map["channel"] as? String),
                details = (map["details"] as? String)?.trim().orEmpty(),
                dueDateIso = (map["dueDateIso"] as? String)?.trim().orEmpty(),
                status = DataPrincipalRequestStatus.fromRaw(map["status"] as? String),
                resolutionNote = (map["resolutionNote"] as? String)?.trim().orEmpty(),
                handledByUid = (map["handledByUid"] as? String)?.trim().orEmpty(),
                handledByName = (map["handledByName"] as? String)?.trim().orEmpty(),
                closedDateIso = (map["closedDateIso"] as? String)?.trim().orEmpty(),
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

data class DataRequestCounters(
    val openCount: Int = 0,
    val overdueCount: Int = 0,
    val closedCount: Int = 0,
    val totalCount: Int = 0
)

object DataRequestEngine {
    /**
     * Computes `receivedDateIso + responseTimePromiseDays`.
     * Returns empty string when the school has NOT set a response-time promise (`<= 0`) — never uses a hard-coded legal period!
     */
    fun computeDueDateIso(receivedDateIso: String, responseTimePromiseDays: Int): String {
        if (responseTimePromiseDays <= 0) return ""
        val epochDay = parseIsoToEpochDay(receivedDateIso) ?: return ""
        return formatEpochDayToIso(epochDay + responseTimePromiseDays.toLong())
    }

    fun isOverdue(record: DataPrincipalRequestRecord, todayIso: String): Boolean {
        if (record.status.isClosed) return false
        val dueDay = parseIsoToEpochDay(record.dueDateIso) ?: return false
        val todayDay = parseIsoToEpochDay(todayIso) ?: return false
        return dueDay < todayDay
    }

    fun counters(records: List<DataPrincipalRequestRecord>, todayIso: String): DataRequestCounters {
        var open = 0
        var overdue = 0
        var closed = 0
        records.forEach { r ->
            if (r.status.isClosed) {
                closed++
            } else {
                open++
                if (isOverdue(r, todayIso)) overdue++
            }
        }
        return DataRequestCounters(openCount = open, overdueCount = overdue, closedCount = closed, totalCount = records.size)
    }

    fun validate(record: DataPrincipalRequestRecord): ConsentValidationResult {
        if (record.requestedByName.trim().isEmpty()) {
            return ConsentValidationResult(false, "Requester name is required.", "अनुरोधकर्ता का नाम आवश्यक है।")
        }
        if (record.receivedDateIso.trim().isEmpty() || parseIsoToEpochDay(record.receivedDateIso) == null) {
            return ConsentValidationResult(false, "Valid received date (YYYY-MM-DD) is required.", "सही प्राप्ति तिथि (YYYY-MM-DD) दर्ज करें।")
        }
        if (record.details.length > PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) {
            return ConsentValidationResult(false, "Details must be 500 characters or fewer.", "विवरण 500 अक्षरों से कम होना चाहिए।")
        }
        if (record.resolutionNote.length > PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) {
            return ConsentValidationResult(false, "Resolution note must be 500 characters or fewer.", "समाधान टिप्पणी 500 अक्षरों से कम होनी चाहिए।")
        }
        val dCheck = ConsentRegisterEngine.validateNoSensitiveIdNumbers(record.details, "Request details", "अनुरोध विवरण")
        if (!dCheck.isValid) return dCheck
        val rCheck = ConsentRegisterEngine.validateNoSensitiveIdNumbers(record.resolutionNote, "Resolution note", "समाधान टिप्पणी")
        if (!rCheck.isValid) return rCheck
        return ConsentValidationResult(true)
    }

    internal fun parseIsoToEpochDay(iso: String): Long? {
        val clean = iso.trim()
        if (clean.length < 10) return null
        val parts = clean.substring(0, 10).split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (y !in 1900..2200 || m !in 1..12 || d !in 1..31) return null
        return civilToEpochDay(y, m, d)
    }

    internal fun formatEpochDayToIso(epochDay: Long): String {
        val (y, m, d) = epochDayToCivil(epochDay)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    // Howard Hinnant civil-from-days / days-from-civil (100% pure JVM, zero timezone drift)
    private fun civilToEpochDay(year: Int, month: Int, day: Int): Long {
        val y = if (month <= 2) year - 1 else year
        val era = if (y >= 0) y / 400 else (y - 399) / 400
        val yoe = (y - era * 400).toLong()
        val doy = ((153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1).toLong()
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    private fun epochDayToCivil(z: Long): Triple<Int, Int, Int> {
        val shifted = z + 719468L
        val era = if (shifted >= 0) shifted / 146097L else (shifted - 146096L) / 146097L
        val doe = shifted - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = (doy - (153L * mp + 2L) / 5L + 1L).toInt()
        val m = (mp + if (mp < 10L) 3L else -9L).toInt()
        val finalY = (y + if (m <= 2) 1L else 0L).toInt()
        return Triple(finalY, m, d)
    }
}

// =============================================================================
// PART 5 — INCIDENT / BREACH LOG
// =============================================================================

enum class IncidentStatus(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    OPEN("OPEN", "Open", "खुला"),
    CONTAINED("CONTAINED", "Contained", "नियंत्रित"),
    CLOSED("CLOSED", "Closed", "बंद");

    companion object {
        fun fromRaw(raw: String?): IncidentStatus =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: OPEN
    }
}

/**
 * Firestore document: `organisations/{orgId}/incidentLog/{id}`
 */
data class IncidentLogRecord(
    val id: String = "",
    val schoolId: String = "",
    val discoveredDateIso: String = "",
    val whatHappened: String = "",
    val affectedCategories: List<String> = emptyList(),
    val approxStudentCount: Int = 0,
    val containmentSteps: String = "",
    val reportedToAuthority: Boolean = false,
    val authorityReportedDateIso: String = "",
    val reportedToParents: Boolean = false,
    val parentsReportedDateIso: String = "",
    val status: IncidentStatus = IncidentStatus.OPEN,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedAtMs: Long = 0L
) {
    fun toFirestoreMap(actorUid: String, actorName: String, nowMs: Long): Map<String, Any> = linkedMapOf(
        "schoolId" to schoolId.trim(),
        "discoveredDateIso" to discoveredDateIso.trim().take(20),
        "whatHappened" to whatHappened.trim().take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN),
        "affectedCategories" to affectedCategories.map { it.trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(15),
        "approxStudentCount" to approxStudentCount.coerceIn(0, 1000000),
        "containmentSteps" to containmentSteps.trim().take(PrivacyDpdpNotices.MAX_FREE_TEXT_LEN),
        "reportedToAuthority" to reportedToAuthority,
        "authorityReportedDateIso" to if (reportedToAuthority) authorityReportedDateIso.trim().take(20) else "",
        "reportedToParents" to reportedToParents,
        "parentsReportedDateIso" to if (reportedToParents) parentsReportedDateIso.trim().take(20) else "",
        "status" to status.wireValue,
        "updatedByUid" to actorUid,
        "updatedByName" to actorName.trim().take(120),
        "updatedAtMs" to nowMs
    )

    companion object {
        fun fromMap(docId: String, map: Map<String, Any?>?): IncidentLogRecord? {
            if (map == null) return null
            val cats = (map["affectedCategories"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                .orEmpty()
            return IncidentLogRecord(
                id = docId,
                schoolId = (map["schoolId"] as? String)?.trim().orEmpty(),
                discoveredDateIso = (map["discoveredDateIso"] as? String)?.trim().orEmpty(),
                whatHappened = (map["whatHappened"] as? String)?.trim().orEmpty(),
                affectedCategories = cats,
                approxStudentCount = (map["approxStudentCount"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                containmentSteps = (map["containmentSteps"] as? String)?.trim().orEmpty(),
                reportedToAuthority = map["reportedToAuthority"] as? Boolean ?: false,
                authorityReportedDateIso = (map["authorityReportedDateIso"] as? String)?.trim().orEmpty(),
                reportedToParents = map["reportedToParents"] as? Boolean ?: false,
                parentsReportedDateIso = (map["parentsReportedDateIso"] as? String)?.trim().orEmpty(),
                status = IncidentStatus.fromRaw(map["status"] as? String),
                updatedByUid = (map["updatedByUid"] as? String)?.trim().orEmpty(),
                updatedByName = (map["updatedByName"] as? String)?.trim().orEmpty(),
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

object IncidentLogValidator {
    fun validate(record: IncidentLogRecord): ConsentValidationResult {
        if (DataRequestEngine.parseIsoToEpochDay(record.discoveredDateIso) == null) {
            return ConsentValidationResult(false, "Valid discovered date (YYYY-MM-DD) is required.", "सही पता चलने की तिथि (YYYY-MM-DD) दर्ज करें।")
        }
        if (record.whatHappened.trim().isEmpty()) {
            return ConsentValidationResult(false, "Summary of what happened is required.", "क्या हुआ, इसका संक्षिप्त विवरण आवश्यक है।")
        }
        if (record.whatHappened.length > PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) {
            return ConsentValidationResult(false, "Incident description must be 500 characters or fewer.", "विवरण 500 अक्षरों से कम रखें।")
        }
        if (record.containmentSteps.length > PrivacyDpdpNotices.MAX_FREE_TEXT_LEN) {
            return ConsentValidationResult(false, "Containment steps must be 500 characters or fewer.", "रोकथाम के कदम 500 अक्षरों से कम रखें।")
        }
        val wCheck = ConsentRegisterEngine.validateNoSensitiveIdNumbers(record.whatHappened, "Incident description", "घटना विवरण")
        if (!wCheck.isValid) return wCheck
        val cCheck = ConsentRegisterEngine.validateNoSensitiveIdNumbers(record.containmentSteps, "Containment steps", "रोकथाम के कदम")
        if (!cCheck.isValid) return cCheck
        return ConsentValidationResult(true)
    }
}
