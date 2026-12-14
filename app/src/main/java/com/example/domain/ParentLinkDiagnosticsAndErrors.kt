package com.example.domain

import android.util.Log
import com.example.BuildConfig
import com.example.util.FirestoreOperationException
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Every Firestore operation in the Parent-linking flow (Main App + diagnostic checks).
 */
enum class ParentLinkOperation(
    val opVerb: String,
    val collectionLabel: String,
    val titleEn: String,
    val titleHi: String,
    val requiredEditModulesEn: String,
    val requiredEditModulesHi: String
) {
    READ_MEMBERSHIP(
        opVerb = "GET",
        collectionLabel = "members / organisations",
        titleEn = "Read membership & organisation",
        titleHi = "सदस्यता और संगठन पढ़ना",
        requiredEditModulesEn = "active organisation membership",
        requiredEditModulesHi = "सक्रिय संगठन सदस्यता"
    ),
    GET_SUMMARY(
        opVerb = "GET",
        collectionLabel = "childSummaries",
        titleEn = "Read child summary",
        titleHi = "छात्र सारांश पढ़ना",
        requiredEditModulesEn = "school access",
        requiredEditModulesHi = "विद्यालय एक्सेस"
    ),
    LIST_CODES(
        opVerb = "LIST",
        collectionLabel = "parentLinkCodes",
        titleEn = "List active link codes",
        titleHi = "सक्रिय लिंक कोड सूची पढ़ना",
        requiredEditModulesEn = "Students, Student Register, or Settings (view)",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर या सेटिंग्स (देखने की अनुमति)"
    ),
    BOOTSTRAP_SUMMARY(
        opVerb = "SET (CREATE)",
        collectionLabel = "childSummaries",
        titleEn = "Prepare parent summary",
        titleHi = "अभिभावक सारांश तैयार करना",
        requiredEditModulesEn = "Students, Student Register, Settings, Fees, Attendance, Marks, or Class Diary",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर, सेटिंग्स, शुल्क, उपस्थिति, अंक या डायरी"
    ),
    CREATE_CODE(
        opVerb = "SET (CREATE)",
        collectionLabel = "parentLinkCodes",
        titleEn = "Create parent link code",
        titleHi = "अभिभावक लिंक कोड बनाना",
        requiredEditModulesEn = "Students, Student Register, or Settings",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर या सेटिंग्स"
    ),
    REVOKE_CODE(
        opVerb = "UPDATE",
        collectionLabel = "parentLinkCodes",
        titleEn = "Revoke parent link code",
        titleHi = "अभिभावक लिंक कोड रद्द करना",
        requiredEditModulesEn = "Students, Student Register, or Settings",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर या सेटिंग्स"
    ),
    REVOKE_ALL_CODES(
        opVerb = "LIST + BATCH UPDATE",
        collectionLabel = "parentLinkCodes",
        titleEn = "Revoke all active link codes",
        titleHi = "सभी सक्रिय लिंक कोड रद्द करना",
        requiredEditModulesEn = "Students, Student Register, or Settings",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर या सेटिंग्स"
    ),
    REMOVE_GUARDIAN(
        opVerb = "UPDATE",
        collectionLabel = "childSummaries",
        titleEn = "Remove linked guardian",
        titleHi = "जुड़े अभिभावक को हटाना",
        requiredEditModulesEn = "Settings",
        requiredEditModulesHi = "सेटिंग्स"
    ),
    MANUAL_SYNC(
        opVerb = "SET / MERGE",
        collectionLabel = "childSummaries",
        titleEn = "Sync parent summary",
        titleHi = "अभिभावक सारांश सिंक करना",
        requiredEditModulesEn = "Students, Student Register, Settings, Fees, Attendance, Marks, or Class Diary",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर, सेटिंग्स, शुल्क, उपस्थिति, अंक या डायरी"
    ),
    PUBLISH_SUMMARY(
        opVerb = "BATCH SET / MERGE",
        collectionLabel = "childSummaries",
        titleEn = "Publish child summary batch",
        titleHi = "छात्र सारांश बैच सिंक करना",
        requiredEditModulesEn = "Students, Student Register, Settings, Fees, Attendance, Marks, or Class Diary",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर, सेटिंग्स, शुल्क, उपस्थिति, अंक या डायरी"
    ),
    MARK_SUMMARY_LEFT(
        opVerb = "UPDATE",
        collectionLabel = "childSummaries",
        titleEn = "Mark child summary LEFT",
        titleHi = "छात्र सारांश को LEFT चिह्नित करना",
        requiredEditModulesEn = "Students, Student Register, or Settings",
        requiredEditModulesHi = "छात्र, छात्र रजिस्टर या सेटिंग्स"
    ),
    COLLECTION_GROUP_VERIFY(
        opVerb = "COLLECTION_GROUP LIST",
        collectionLabel = "childSummaries",
        titleEn = "Verify collection-group query",
        titleHi = "कलेक्शन-ग्रुप क्वेरी जाँचना",
        requiredEditModulesEn = "guardian UID in guardianUids",
        requiredEditModulesHi = "guardianUids में अभिभावक UID"
    )
}

/**
 * Determinate step indicator shown while generating a link code when summary bootstrap is needed.
 */
enum class ParentLinkBootstrapStep(
    val stepNumber: Int,
    val totalSteps: Int,
    val labelEn: String,
    val labelHi: String
) {
    PREPARING_PARENT_DATA(
        stepNumber = 1,
        totalSteps = 2,
        labelEn = "Step 1/2: Preparing parent data…",
        labelHi = "चरण 1/2: अभिभावक डेटा तैयार हो रहा है…"
    ),
    CREATING_CODE(
        stepNumber = 2,
        totalSteps = 2,
        labelEn = "Step 2/2: Creating link code…",
        labelHi = "चरण 2/2: लिंक कोड बनाया जा रहा है…"
    );

    fun label(isHindi: Boolean): String = if (isHindi) labelHi else labelEn
}

/**
 * Optional inline recovery action attached to a mapped Parent-linking error.
 */
enum class ParentLinkRecoveryAction {
    NONE,
    CREATE_SUMMARY_NOW,
    OPEN_SELF_TEST
}

/**
 * Structured error produced by [ParentLinkErrorMapper].
 */
data class ParentLinkMappedError(
    val operation: ParentLinkOperation,
    val firestoreCodeName: String,
    val maskedPath: String,
    val messageEn: String,
    val messageHi: String,
    val hintEn: String,
    val hintHi: String,
    val recoveryAction: ParentLinkRecoveryAction = ParentLinkRecoveryAction.NONE
) {
    fun message(isHindi: Boolean): String = if (isHindi) messageHi else messageEn
    fun hint(isHindi: Boolean): String = if (isHindi) hintHi else hintEn
}

/**
 * Privacy-safe ID and path masking utilities (never emits more than first 4 characters of any ID).
 */
object ParentLinkPrivacyMasker {

    private val KNOWN_COLLECTION_SEGMENTS = setOf(
        "organisations",
        "members",
        "schools",
        "students",
        "childSummaries",
        "parentLinkCodes",
        "{path=**}"
    )

    /**
     * Masks an identifier to its first 4 characters followed by "…".
     * Empty or blank strings return "—".
     */
    fun maskId4(rawId: String?): String {
        val trimmed = rawId?.trim().orEmpty()
        if (trimmed.isEmpty()) return "—"
        val prefix = trimmed.take(4)
        return "${prefix}…"
    }

    /**
     * Masks every document ID segment in a Firestore path while keeping collection names intact.
     * Example: "organisations/org_12345678/childSummaries/student_98765"
     *       -> "organisations/org_…/childSummaries/stud…"
     */
    fun maskFirestorePath(rawPath: String?): String {
        val cleaned = rawPath?.trim()?.trimStart('/').orEmpty()
        if (cleaned.isEmpty()) return "—"
        val segments = cleaned.split('/').filter { it.isNotBlank() }
        return segments.mapIndexed { index, seg ->
            if (seg in KNOWN_COLLECTION_SEGMENTS || (index % 2 == 0 && seg.all { it.isLetter() })) {
                seg
            } else {
                maskId4(seg)
            }
        }.joinToString("/")
    }
}

/**
 * Lightweight exception carrying a Firestore error code name (e.g. "PERMISSION_DENIED")
 * so pure JVM unit tests can exercise [ParentLinkErrorMapper] without initializing
 * Android's SparseArray inside [FirebaseFirestoreException.Code].
 */
class ParentLinkCodedException(
    val codeName: String,
    message: String
) : RuntimeException(message)

/**
 * Maps Parent-linking failures into specific, actionable bilingual messages (Part 4).
 * Leaves the general [com.example.util.FirestoreErrorHandler] untouched for all other modules.
 */
object ParentLinkErrorMapper {

    const val DOMAIN_ERROR_SUMMARY_MISSING = "PARENT_SUMMARY_MISSING"
    const val DOMAIN_ERROR_CODE_EXPIRED = "PARENT_CODE_EXPIRED"
    const val DOMAIN_ERROR_CODE_REVOKED = "PARENT_CODE_REVOKED"
    const val DOMAIN_ERROR_CODE_USED_UP = "PARENT_CODE_USED_UP"
    const val DOMAIN_ERROR_GUARDIAN_LIMIT = "GUARDIAN_LIMIT_REACHED"
    const val DOMAIN_ERROR_STUDENT_LEFT = "STUDENT_HAS_LEFT"

    fun extractFirestoreCode(throwable: Throwable?): FirebaseFirestoreException.Code? {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 6) {
            if (current is FirebaseFirestoreException) return current.code
            current = current.cause
            depth++
        }
        return null
    }

    fun extractFirestoreCodeName(throwable: Throwable?): String? {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 6) {
            if (current is ParentLinkCodedException) return current.codeName
            if (current is FirebaseFirestoreException) return current.code.name
            current = current.cause
            depth++
        }
        return null
    }

    fun extractOperationWrapper(throwable: Throwable?): FirestoreOperationException? {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 6) {
            if (current is FirestoreOperationException) return current
            current = current.cause
            depth++
        }
        return null
    }

    /**
     * Debug-only single-line warning log with zero PII (only operation enum, masked path, and error code).
     */
    fun logDebugWarning(
        operation: ParentLinkOperation,
        rawPath: String,
        throwable: Throwable
    ) {
        if (!BuildConfig.DEBUG) return
        val fsCode = extractFirestoreCodeName(throwable)
            ?: extractDomainCode(throwable)
            ?: throwable::class.java.simpleName
        val masked = ParentLinkPrivacyMasker.maskFirestorePath(rawPath)
        runCatching {
            Log.w("ParentLink", "op=${operation.name} verb=${operation.opVerb} path=$masked code=$fsCode")
        }
    }

    private fun extractDomainCode(throwable: Throwable?): String? {
        val msg = throwable?.message.orEmpty()
        return when {
            msg.contains(DOMAIN_ERROR_SUMMARY_MISSING, ignoreCase = true) -> DOMAIN_ERROR_SUMMARY_MISSING
            msg.contains(DOMAIN_ERROR_CODE_EXPIRED, ignoreCase = true) -> DOMAIN_ERROR_CODE_EXPIRED
            msg.contains(DOMAIN_ERROR_CODE_REVOKED, ignoreCase = true) -> DOMAIN_ERROR_CODE_REVOKED
            msg.contains(DOMAIN_ERROR_CODE_USED_UP, ignoreCase = true) -> DOMAIN_ERROR_CODE_USED_UP
            msg.contains(DOMAIN_ERROR_GUARDIAN_LIMIT, ignoreCase = true) -> DOMAIN_ERROR_GUARDIAN_LIMIT
            msg.contains(DOMAIN_ERROR_STUDENT_LEFT, ignoreCase = true) ||
                msg.contains("has left the school", ignoreCase = true) -> DOMAIN_ERROR_STUDENT_LEFT
            else -> null
        }
    }

    fun mapError(
        operation: ParentLinkOperation,
        throwable: Throwable,
        accessProfile: MemberAccessProfile? = null,
        schoolDocId: String = "",
        rawPathOverride: String? = null
    ): ParentLinkMappedError {
        val wrapper = extractOperationWrapper(throwable)
        val rawPath = rawPathOverride ?: wrapper?.collectionPath.orEmpty()
        val maskedPath = ParentLinkPrivacyMasker.maskFirestorePath(rawPath)
        val fsCodeName = extractFirestoreCodeName(throwable)
        val domainCode = extractDomainCode(throwable)

        val isOwner = OrgAccessEvaluator.isOwner(accessProfile)
        val isOwnerOrAdmin = ParentBridgeAccessPolicy.isOwnerOrAdmin(accessProfile)
        val roleLabelEn = when (accessProfile?.role) {
            OrgRole.OWNER -> "Owner"
            OrgRole.OFFICE_OPERATOR -> if (isOwnerOrAdmin) "Admin" else "Office Staff"
            OrgRole.TEACHER -> "Teacher"
            OrgRole.DRIVER -> "Driver"
            OrgRole.HELPER -> "Helper"
            OrgRole.OTHER -> "Staff"
            null -> "Staff"
        }
        val roleLabelHi = when (accessProfile?.role) {
            OrgRole.OWNER -> "स्वामी (Owner)"
            OrgRole.OFFICE_OPERATOR -> if (isOwnerOrAdmin) "एडमिन (Admin)" else "कार्यालय स्टाफ़"
            OrgRole.TEACHER -> "शिक्षक (Teacher)"
            OrgRole.DRIVER -> "ड्राइवर (Driver)"
            OrgRole.HELPER -> "हेल्पर (Helper)"
            OrgRole.OTHER, null -> "स्टाफ़ (Staff)"
        }

        val callerHasExpectedPermission = if (accessProfile == null) {
            true
        } else {
            when (operation) {
                ParentLinkOperation.READ_MEMBERSHIP,
                ParentLinkOperation.GET_SUMMARY ->
                    schoolDocId.isBlank() || OrgAccessEvaluator.canAccessSchool(accessProfile, schoolDocId)
                ParentLinkOperation.LIST_CODES ->
                    ParentBridgeAccessPolicy.canListLinkCodes(accessProfile, schoolDocId)
                ParentLinkOperation.BOOTSTRAP_SUMMARY,
                ParentLinkOperation.MANUAL_SYNC,
                ParentLinkOperation.PUBLISH_SUMMARY,
                ParentLinkOperation.MARK_SUMMARY_LEFT ->
                    ParentBridgeAccessPolicy.canWriteChildSummary(accessProfile, schoolDocId)
                ParentLinkOperation.CREATE_CODE,
                ParentLinkOperation.REVOKE_CODE,
                ParentLinkOperation.REVOKE_ALL_CODES ->
                    ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(accessProfile, schoolDocId)
                ParentLinkOperation.REMOVE_GUARDIAN ->
                    ParentBridgeAccessPolicy.canRemoveGuardian(accessProfile, schoolDocId)
                ParentLinkOperation.COLLECTION_GROUP_VERIFY -> true
            }
        }

        // 1. Domain-specific errors first
        if (domainCode != null) {
            return mapDomainError(operation, domainCode, maskedPath)
        }

        // 2. Firestore exception codes
        return when (fsCodeName) {
            "PERMISSION_DENIED" -> {
                if (!callerHasExpectedPermission && !isOwner) {
                    ParentLinkMappedError(
                        operation = operation,
                        firestoreCodeName = "PERMISSION_DENIED",
                        maskedPath = maskedPath,
                        messageEn = "Your role ($roleLabelEn) does not have ${operation.requiredEditModulesEn} edit permission needed to ${operation.titleEn.lowercase(Locale.ROOT)}. Ask the Owner to grant ${operation.requiredEditModulesEn} access.",
                        messageHi = "आपकी भूमिका ($roleLabelHi) के पास '${operation.titleHi}' के लिए आवश्यक ${operation.requiredEditModulesHi} अनुमति नहीं है। कृपया Owner से ${operation.requiredEditModulesHi} अनुमति देने के लिए कहें।",
                        hintEn = "Role '$roleLabelEn' lacks ${operation.requiredEditModulesEn} access for this school.",
                        hintHi = "भूमिका '$roleLabelHi' के पास इस विद्यालय के लिए ${operation.requiredEditModulesHi} अनुमति नहीं है।"
                    )
                } else {
                    ParentLinkMappedError(
                        operation = operation,
                        firestoreCodeName = "PERMISSION_DENIED",
                        maskedPath = maskedPath,
                        messageEn = "Parent linking failed on ${operation.titleEn} (${operation.opVerb} ${operation.collectionLabel}): Firestore security rules rejected the request (PERMISSION_DENIED). If you are the Owner, ensure the latest firestore.rules are deployed or run 'Parent link check' in Settings → About.",
                        messageHi = "अभिभावक लिंकिंग '${operation.titleHi}' (${operation.opVerb} ${operation.collectionLabel}) पर विफल: Firestore सुरक्षा नियमों ने अनुरोध अस्वीकार किया (PERMISSION_DENIED)। यदि आप Owner हैं, तो नवीनतम firestore.rules डिप्लॉय करें या सेटिंग्स → ऐप जानकारी में 'अभिभावक-लिंक जाँच' चलाएँ।",
                        hintEn = if (isOwnerOrAdmin) {
                            "Check if firestore.rules with childSummaries & parentLinkCodes are deployed, or run 'Parent link check' to inspect the exact payload and membership doc."
                        } else {
                            "Verify that your membership document is active and includes this schoolId, and that firestore.rules are up to date."
                        },
                        hintHi = if (isOwnerOrAdmin) {
                            "जाँचें कि childSummaries व parentLinkCodes वाले नवीनतम firestore.rules डिप्लॉय हैं या नहीं, अथवा 'अभिभावक-लिंक जाँच' चलाकर सटीक कारण देखें।"
                        } else {
                            "जाँचें कि आपका सदस्यता दस्तावेज़ सक्रिय है और उसमें यह schoolId शामिल है, तथा firestore.rules अपडेटेड हैं।"
                        },
                        recoveryAction = if (isOwnerOrAdmin) ParentLinkRecoveryAction.OPEN_SELF_TEST else ParentLinkRecoveryAction.NONE
                    )
                }
            }

            "NOT_FOUND" -> {
                if (operation == ParentLinkOperation.GET_SUMMARY ||
                    operation == ParentLinkOperation.CREATE_CODE ||
                    operation == ParentLinkOperation.REMOVE_GUARDIAN ||
                    operation == ParentLinkOperation.MANUAL_SYNC
                ) {
                    ParentLinkMappedError(
                        operation = operation,
                        firestoreCodeName = "NOT_FOUND",
                        maskedPath = maskedPath,
                        messageEn = "Parent summary not created yet for this student (${operation.collectionLabel} NOT_FOUND). Tap 'Create summary now' to prepare parent data.",
                        messageHi = "इस छात्र का अभिभावक सारांश अभी तक नहीं बना है (${operation.collectionLabel} NOT_FOUND)। अभिभावक डेटा तैयार करने के लिए 'अभी सारांश बनाएँ' पर टैप करें।",
                        hintEn = "Write childSummaries/{childKey} before creating a link code or updating guardians.",
                        hintHi = "लिंक कोड बनाने या अभिभावक बदलने से पहले childSummaries/{childKey} तैयार करें।",
                        recoveryAction = ParentLinkRecoveryAction.CREATE_SUMMARY_NOW
                    )
                } else {
                    ParentLinkMappedError(
                        operation = operation,
                        firestoreCodeName = "NOT_FOUND",
                        maskedPath = maskedPath,
                        messageEn = "${operation.titleEn} failed: document not found in ${operation.collectionLabel} (NOT_FOUND). Refresh and try again.",
                        messageHi = "'${operation.titleHi}' विफल: ${operation.collectionLabel} में दस्तावेज़ नहीं मिला (NOT_FOUND)। ताज़ा करके पुनः प्रयास करें।",
                        hintEn = "The target document in ${operation.collectionLabel} does not exist.",
                        hintHi = "${operation.collectionLabel} में लक्षित दस्तावेज़ मौजूद नहीं है।"
                    )
                }
            }

            "UNAVAILABLE",
            "DEADLINE_EXCEEDED" -> {
                ParentLinkMappedError(
                    operation = operation,
                    firestoreCodeName = fsCodeName,
                    maskedPath = maskedPath,
                    messageEn = "No internet connection ($fsCodeName on ${operation.titleEn}). Creating, syncing, or revoking parent link codes requires an online connection.",
                    messageHi = "इंटरनेट कनेक्शन उपलब्ध नहीं है ('${operation.titleHi}' पर $fsCodeName)। अभिभावक लिंक कोड बनाने, सिंक करने या रद्द करने के लिए ऑनलाइन कनेक्शन आवश्यक है।",
                    hintEn = "Check Wi-Fi or mobile data and retry.",
                    hintHi = "वाई-फ़ाई या मोबाइल डेटा जाँचें और पुनः प्रयास करें।"
                )
            }

            "UNAUTHENTICATED" -> {
                ParentLinkMappedError(
                    operation = operation,
                    firestoreCodeName = "UNAUTHENTICATED",
                    maskedPath = maskedPath,
                    messageEn = "Your sign-in session has expired (UNAUTHENTICATED on ${operation.titleEn}). Please sign out and sign back in.",
                    messageHi = "आपका साइन-इन सत्र समाप्त हो गया है ('${operation.titleHi}' पर UNAUTHENTICATED)। कृपया साइन-आउट करके दोबारा साइन-इन करें।",
                    hintEn = "Re-authenticate with Google Sign-In.",
                    hintHi = "Google साइन-इन से दोबारा लॉग-इन करें।"
                )
            }

            "FAILED_PRECONDITION" -> {
                ParentLinkMappedError(
                    operation = operation,
                    firestoreCodeName = "FAILED_PRECONDITION",
                    maskedPath = maskedPath,
                    messageEn = "${operation.titleEn} failed (FAILED_PRECONDITION on ${operation.collectionLabel}): a required Firestore index or document precondition is missing.",
                    messageHi = "'${operation.titleHi}' विफल (${operation.collectionLabel} पर FAILED_PRECONDITION): आवश्यक Firestore इंडेक्स या शर्त पूरी नहीं हुई।",
                    hintEn = "Ensure firestore.indexes.json is deployed if running a composite or collection-group query.",
                    hintHi = "सुनिश्चित करें कि firestore.indexes.json डिप्लॉय किया गया है।"
                )
            }

            "RESOURCE_EXHAUSTED" -> {
                ParentLinkMappedError(
                    operation = operation,
                    firestoreCodeName = "RESOURCE_EXHAUSTED",
                    maskedPath = maskedPath,
                    messageEn = "${operation.titleEn} paused: Firestore quota or rate limit reached (RESOURCE_EXHAUSTED). Please wait a moment and try again.",
                    messageHi = "'${operation.titleHi}' रुका: Firestore कोटा या दर सीमा पूरी हो गई (RESOURCE_EXHAUSTED)। कृपया कुछ देर बाद पुनः प्रयास करें।",
                    hintEn = "Wait a few minutes before retrying.",
                    hintHi = "कुछ मिनट प्रतीक्षा करके पुनः प्रयास करें।"
                )
            }

            else -> {
                val msg = throwable.message.orEmpty()
                if (msg.contains("offline", ignoreCase = true) ||
                    msg.contains("network", ignoreCase = true) ||
                    msg.contains("Unable to resolve host", ignoreCase = true)
                ) {
                    ParentLinkMappedError(
                        operation = operation,
                        firestoreCodeName = "OFFLINE",
                        maskedPath = maskedPath,
                        messageEn = "No internet connection (${operation.titleEn}). Creating or revoking parent link codes requires an online connection.",
                        messageHi = "इंटरनेट कनेक्शन नहीं है ('${operation.titleHi}')। अभिभावक लिंक कोड बनाने या रद्द करने के लिए ऑनलाइन कनेक्शन आवश्यक है।",
                        hintEn = "Connect to the internet and try again.",
                        hintHi = "इंटरनेट से जुड़ें और पुनः प्रयास करें।"
                    )
                } else {
                    val codeLabel = fsCodeName ?: "ERROR"
                    ParentLinkMappedError(
                        operation = operation,
                        firestoreCodeName = codeLabel,
                        maskedPath = maskedPath,
                        messageEn = "${operation.titleEn} failed on ${operation.collectionLabel} ($codeLabel). Please refresh and try again.",
                        messageHi = "${operation.collectionLabel} पर '${operation.titleHi}' विफल ($codeLabel)। कृपया ताज़ा करें और पुनः प्रयास करें।",
                        hintEn = "Operation ${operation.opVerb} on $maskedPath returned $codeLabel.",
                        hintHi = "$maskedPath पर ${operation.opVerb} ऑपरेशन में $codeLabel प्राप्त हुआ।"
                    )
                }
            }
        }
    }

    fun mapDomainError(
        operation: ParentLinkOperation,
        domainCode: String,
        maskedPath: String
    ): ParentLinkMappedError {
        return when (domainCode) {
            DOMAIN_ERROR_SUMMARY_MISSING -> ParentLinkMappedError(
                operation = operation,
                firestoreCodeName = DOMAIN_ERROR_SUMMARY_MISSING,
                maskedPath = maskedPath,
                messageEn = "Parent summary not created yet for this student. Tap 'Create summary now' to prepare parent data.",
                messageHi = "इस छात्र का अभिभावक सारांश अभी तक नहीं बना है। डेटा तैयार करने के लिए 'अभी सारांश बनाएँ' पर टैप करें।",
                hintEn = "Tap 'Create summary now' to write childSummaries/{childKey}.",
                hintHi = "childSummaries/{childKey} बनाने के लिए 'अभी सारांश बनाएँ' पर टैप करें।",
                recoveryAction = ParentLinkRecoveryAction.CREATE_SUMMARY_NOW
            )

            DOMAIN_ERROR_CODE_EXPIRED -> ParentLinkMappedError(
                operation = operation,
                firestoreCodeName = DOMAIN_ERROR_CODE_EXPIRED,
                maskedPath = maskedPath,
                messageEn = "This parent link code has expired (valid for 7 days). Generate a new link code for the parent.",
                messageHi = "इस अभिभावक लिंक कोड की वैधता समाप्त हो गई है (7 दिन वैध)। कृपया अभिभावक के लिए नया लिंक कोड बनाएँ।",
                hintEn = "Generate a fresh 8-character code.",
                hintHi = "नया 8-अक्षरों का कोड बनाएँ।"
            )

            DOMAIN_ERROR_CODE_REVOKED -> ParentLinkMappedError(
                operation = operation,
                firestoreCodeName = DOMAIN_ERROR_CODE_REVOKED,
                maskedPath = maskedPath,
                messageEn = "This parent link code was revoked by the school. Generate a new code if the parent still needs to link.",
                messageHi = "यह अभिभावक लिंक कोड विद्यालय द्वारा रद्द किया जा चुका है। यदि अभिभावक को जुड़ना है तो नया कोड बनाएँ।",
                hintEn = "Revoked codes cannot be redeemed.",
                hintHi = "रद्द किए गए कोड का उपयोग नहीं किया जा सकता।"
            )

            DOMAIN_ERROR_CODE_USED_UP -> ParentLinkMappedError(
                operation = operation,
                firestoreCodeName = DOMAIN_ERROR_CODE_USED_UP,
                maskedPath = maskedPath,
                messageEn = "This parent link code has already reached its maximum uses. Generate a new code for additional guardians.",
                messageHi = "इस अभिभावक लिंक कोड की अधिकतम उपयोग सीमा पूरी हो चुकी है। अन्य अभिभावक को जोड़ने के लिए नया कोड बनाएँ।",
                hintEn = "Each code has a maxUses limit (1 to 4).",
                hintHi = "प्रत्येक कोड की एक अधिकतम उपयोग सीमा (1 से 4) होती है।"
            )

            DOMAIN_ERROR_GUARDIAN_LIMIT -> ParentLinkMappedError(
                operation = operation,
                firestoreCodeName = DOMAIN_ERROR_GUARDIAN_LIMIT,
                maskedPath = maskedPath,
                messageEn = "Maximum 4 guardians are already linked to this student (4/4). Remove an existing guardian before linking a new one.",
                messageHi = "इस छात्र से अधिकतम 4 अभिभावक पहले से जुड़े हैं (4/4)। नया अभिभावक जोड़ने से पहले किसी मौजूदा अभिभावक को हटाएँ।",
                hintEn = "Remove an unused guardian slot from the Student Profile card.",
                hintHi = "छात्र प्रोफ़ाइल कार्ड से किसी पुराने अभिभावक स्लॉट को हटाएँ।"
            )

            DOMAIN_ERROR_STUDENT_LEFT -> ParentLinkMappedError(
                operation = operation,
                firestoreCodeName = DOMAIN_ERROR_STUDENT_LEFT,
                maskedPath = maskedPath,
                messageEn = "This student has left the school (TC/drop/archived). New parent link codes cannot be issued for left students.",
                messageHi = "यह छात्र विद्यालय छोड़ चुका है (TC/ड्रॉप/आर्काइव)। विद्यालय छोड़ चुके छात्रों के लिए नया अभिभावक लिंक कोड जारी नहीं किया जा सकता।",
                hintEn = "Left students remain read-only for already-linked guardians for 30 days.",
                hintHi = "छोड़ चुके छात्रों का डेटा पहले से जुड़े अभिभावकों को 30 दिनों तक केवल पढ़ने के लिए दिखता है।"
            )

            else -> ParentLinkMappedError(
                operation = operation,
                firestoreCodeName = domainCode,
                maskedPath = maskedPath,
                messageEn = "${operation.titleEn} failed ($domainCode).",
                messageHi = "'${operation.titleHi}' विफल ($domainCode)।",
                hintEn = domainCode,
                hintHi = domainCode
            )
        }
    }
}

/**
 * Explicit 5-state machine for the Student Profile "Parent app" card (Part 6).
 */
enum class ParentLinkCardState(
    val badgeEn: String,
    val badgeHi: String
) {
    NO_SUMMARY_YET(
        badgeEn = "No summary yet",
        badgeHi = "अभी सारांश नहीं बना"
    ),
    SUMMARY_READY_NOT_LINKED(
        badgeEn = "Summary ready, not linked",
        badgeHi = "सारांश तैयार • कोई अभिभावक जुड़ा नहीं"
    ),
    GUARDIANS_LINKED(
        badgeEn = "Guardians linked",
        badgeHi = "अभिभावक जुड़े हैं"
    ),
    CODE_ACTIVE(
        badgeEn = "Code active",
        badgeHi = "कोड सक्रिय"
    ),
    LEFT_READ_ONLY(
        badgeEn = "Left (read-only window)",
        badgeHi = "विद्यालय छोड़ा (केवल पढ़ने योग्य)"
    )
}

object ParentLinkCardStateResolver {

    /**
     * Pure state-machine resolver for the Student Profile "Parent app" card.
     */
    fun resolve(
        linkState: ChildParentLinkState?,
        isStudentActive: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): ParentLinkCardState {
        val status = linkState?.summaryStatus.orEmpty()
        if (!isStudentActive || status == ChildSummaryContract.STATUS_LEFT) {
            return ParentLinkCardState.LEFT_READ_ONLY
        }
        if (linkState == null || !linkState.summaryExists) {
            return ParentLinkCardState.NO_SUMMARY_YET
        }
        val activeCodes = linkState.activeCodes.filter { it.isUsable(nowMs) }
        if (activeCodes.isNotEmpty()) {
            return ParentLinkCardState.CODE_ACTIVE
        }
        if (linkState.guardianUids.isNotEmpty()) {
            return ParentLinkCardState.GUARDIANS_LINKED
        }
        return ParentLinkCardState.SUMMARY_READY_NOT_LINKED
    }

    /**
     * Formats [updatedAtMs] into a human-friendly bilingual "Last synced: 10 Dec 2026, 4:10 pm" label.
     */
    fun formatLastSyncedLabel(
        updatedAtMs: Long,
        isHindi: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (updatedAtMs <= 0L) {
            return if (isHindi) "अंतिम सिंक: अभी तक सिंक नहीं हुआ" else "Last synced: Never synced"
        }
        val sdf = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.ENGLISH).apply {
            this.timeZone = timeZone
        }
        val formatted = sdf.format(Date(updatedAtMs))
        return if (isHindi) {
            "अंतिम सिंक: $formatted"
        } else {
            "Last synced: $formatted"
        }
    }

    /**
     * Formats a code expiry timestamp into a short label like "17 Dec 2026".
     */
    fun formatShortDate(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (epochMs <= 0L) return "—"
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(epochMs))
    }
}

/**
 * Local schema check verifying that a [BuiltChildSummary.payload] satisfies every invariant in
 * `firestore.rules` (`o9` / `isValidChildSummaryPayload`) before sending it over the network.
 */
object ChildSummaryLocalSchemaValidator {

    val REQUIRED_TOP_LEVEL_KEYS = setOf(
        "schemaVersion",
        "orgId",
        "schoolId",
        "schoolDisplayName",
        "childKey",
        "childName",
        "className",
        "section",
        "rollNo",
        "status",
        "readOnlyUntilMs",
        "guardianUids",
        "updatedAtMs",
        "summaryHash",
        "truncated",
        "attendance",
        "fees",
        "results",
        "notices",
        "diary"
    )

    val OPTIONAL_TOP_LEVEL_KEYS = setOf(
        "photoUrl",
        "nextEvent",
        "transport",
        "curriculum",
        "library",
        "timetable",
        "calendar",
        "lastLinkCode",
        "publishedAtMs"
    )

    val ALLOWED_TOP_LEVEL_KEYS = REQUIRED_TOP_LEVEL_KEYS + OPTIONAL_TOP_LEVEL_KEYS

    data class ValidationResult(
        val valid: Boolean,
        val failureReasonEn: String = "",
        val failureReasonHi: String = ""
    )

    fun validate(
        orgId: String,
        childKey: String,
        payload: Map<String, Any>
    ): ValidationResult {
        val keys = payload.keys
        val missing = REQUIRED_TOP_LEVEL_KEYS - keys
        if (missing.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Missing required childSummary keys: ${missing.sorted().joinToString(", ")}",
                failureReasonHi = "childSummary में आवश्यक फ़ील्ड अनुपस्थित हैं: ${missing.sorted().joinToString(", ")}"
            )
        }
        val extra = keys - ALLOWED_TOP_LEVEL_KEYS
        if (extra.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Disallowed top-level keys in childSummary: ${extra.sorted().joinToString(", ")}",
                failureReasonHi = "childSummary में अमान्य फ़ील्ड: ${extra.sorted().joinToString(", ")}"
            )
        }
        if ((payload["schemaVersion"] as? Number)?.toLong() != 1L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "schemaVersion must be 1",
                failureReasonHi = "schemaVersion 1 होना चाहिए"
            )
        }
        if (payload["orgId"] != orgId) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "payload.orgId does not match active orgId",
                failureReasonHi = "payload.orgId सक्रिय orgId से मेल नहीं खाता"
            )
        }
        if (payload["childKey"] != childKey) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "payload.childKey does not match student doc ID",
                failureReasonHi = "payload.childKey छात्र ID से मेल नहीं खाता"
            )
        }
        val schoolId = payload["schoolId"] as? String
        if (schoolId.isNullOrBlank()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "payload.schoolId is blank",
                failureReasonHi = "payload.schoolId खाली है"
            )
        }
        val status = payload["status"] as? String
        val readOnlyUntilMs = (payload["readOnlyUntilMs"] as? Number)?.toLong() ?: -1L
        if (status != ChildSummaryContract.STATUS_ACTIVE && status != ChildSummaryContract.STATUS_LEFT) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Invalid status: $status",
                failureReasonHi = "अमान्य स्थिति: $status"
            )
        }
        if (status == ChildSummaryContract.STATUS_ACTIVE && readOnlyUntilMs != 0L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "ACTIVE summary requires readOnlyUntilMs == 0",
                failureReasonHi = "ACTIVE सारांश में readOnlyUntilMs == 0 होना चाहिए"
            )
        }
        if (status == ChildSummaryContract.STATUS_LEFT && readOnlyUntilMs <= 0L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "LEFT summary requires readOnlyUntilMs > 0",
                failureReasonHi = "LEFT सारांश में readOnlyUntilMs > 0 आवश्यक है"
            )
        }
        val guardians = payload["guardianUids"] as? List<*>
        if (guardians == null || guardians.size > ChildSummaryContract.MAX_GUARDIANS_PER_CHILD) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "guardianUids must be a list of at most 4 UIDs",
                failureReasonHi = "guardianUids में अधिकतम 4 UID हो सकते हैं"
            )
        }
        val updatedAtMs = (payload["updatedAtMs"] as? Number)?.toLong() ?: 0L
        if (updatedAtMs < 1577836800000L) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "updatedAtMs ($updatedAtMs) must be >= 1577836800000 (2020-01-01)",
                failureReasonHi = "updatedAtMs ($updatedAtMs) >= 1577836800000 होना चाहिए"
            )
        }
        if ("publishedAtMs" in payload) {
            val publishedAtMs = (payload["publishedAtMs"] as? Number)?.toLong() ?: 0L
            if (publishedAtMs < 1577836800000L) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "publishedAtMs ($publishedAtMs) must be >= 1577836800000 (2020-01-01)",
                    failureReasonHi = "publishedAtMs ($publishedAtMs) >= 1577836800000 होना चाहिए"
                )
            }
        }
        val attendance = payload["attendance"] as? Map<*, *>
        if (attendance != null) {
            val extraAtt = attendance.keys.mapNotNull { it as? String }.toSet() - ChildSummaryContract.ALLOWED_ATTENDANCE_KEYS
            if (extraAtt.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed attendance keys: ${extraAtt.sorted().joinToString(", ")}",
                    failureReasonHi = "attendance में अमान्य फ़ील्ड: ${extraAtt.sorted().joinToString(", ")}"
                )
            }
            val recentDays = attendance["recentDays"] as? List<*>
            if (recentDays != null && recentDays.size > ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "attendance.recentDays (${recentDays.size}) exceeds ${ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS}",
                    failureReasonHi = "attendance.recentDays (${recentDays.size}) सीमा ${ChildSummaryContract.MAX_ATTENDANCE_RECENT_DAYS} से अधिक है"
                )
            }
        }
        val fees = payload["fees"] as? Map<*, *>
        if (fees != null) {
            val extraFees = fees.keys.mapNotNull { it as? String }.toSet() - ChildSummaryContract.ALLOWED_FEES_KEYS
            if (extraFees.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed fees keys: ${extraFees.sorted().joinToString(", ")}",
                    failureReasonHi = "fees में अमान्य फ़ील्ड: ${extraFees.sorted().joinToString(", ")}"
                )
            }
            val lastReceipts = fees["lastReceipts"] as? List<*>
            if (lastReceipts != null && lastReceipts.size > ChildSummaryContract.MAX_RECENT_RECEIPTS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "fees.lastReceipts (${lastReceipts.size}) exceeds ${ChildSummaryContract.MAX_RECENT_RECEIPTS}",
                    failureReasonHi = "fees.lastReceipts (${lastReceipts.size}) सीमा ${ChildSummaryContract.MAX_RECENT_RECEIPTS} से अधिक है"
                )
            }
            val installments = fees["installments"] as? List<*>
            if (installments != null && installments.size > ChildSummaryContract.MAX_INSTALLMENTS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "fees.installments (${installments.size}) exceeds ${ChildSummaryContract.MAX_INSTALLMENTS}",
                    failureReasonHi = "fees.installments (${installments.size}) सीमा ${ChildSummaryContract.MAX_INSTALLMENTS} से अधिक है"
                )
            }
            val policyNote = fees["policyNote"] as? String
            if (policyNote != null && policyNote.length > ChildSummaryContract.MAX_POLICY_NOTE_CHARS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "fees.policyNote length (${policyNote.length}) exceeds ${ChildSummaryContract.MAX_POLICY_NOTE_CHARS}",
                    failureReasonHi = "fees.policyNote की लंबाई ${ChildSummaryContract.MAX_POLICY_NOTE_CHARS} से अधिक है"
                )
            }
        }
        val results = payload["results"] as? List<*>
        if (results != null && results.size > ChildSummaryContract.MAX_RESULTS) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "results (${results.size}) exceeds ${ChildSummaryContract.MAX_RESULTS}",
                failureReasonHi = "results (${results.size}) सीमा ${ChildSummaryContract.MAX_RESULTS} से अधिक है"
            )
        }
        if ("curriculum" in payload) {
            val curriculum = payload["curriculum"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "curriculum must be a list",
                    failureReasonHi = "curriculum एक सूची होनी चाहिए"
                )
            if (curriculum.size > ChildSummaryContract.MAX_CURRICULUM_SUBJECTS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "curriculum (${curriculum.size}) exceeds ${ChildSummaryContract.MAX_CURRICULUM_SUBJECTS}",
                    failureReasonHi = "curriculum (${curriculum.size}) सीमा ${ChildSummaryContract.MAX_CURRICULUM_SUBJECTS} से अधिक है"
                )
            }
            for ((idx, entry) in curriculum.withIndex()) {
                val map = entry as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "curriculum[$idx] must be a map",
                        failureReasonHi = "curriculum[$idx] अमान्य प्रविष्टि है"
                    )
                val entryKeys = map.keys.mapNotNull { it as? String }.toSet()
                val extraCurr = entryKeys - ChildSummaryContract.ALLOWED_CURRICULUM_ITEM_KEYS
                if (extraCurr.isNotEmpty()) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Disallowed curriculum[$idx] keys: ${extraCurr.sorted().joinToString(", ")}",
                        failureReasonHi = "curriculum[$idx] में अमान्य फ़ील्ड: ${extraCurr.sorted().joinToString(", ")}"
                    )
                }
                val subj = map["subject"] as? String
                val completed = (map["completedChapters"] as? Number)?.toInt() ?: -1
                val total = (map["totalChapters"] as? Number)?.toInt() ?: -1
                val pct = (map["percentDone"] as? Number)?.toInt() ?: -1
                if (subj.isNullOrBlank() || subj.length > ChildSummaryContract.MAX_CURRICULUM_SUBJECT_CHARS ||
                    completed < 0 || total < 0 || pct !in 0..100
                ) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Invalid curriculum[$idx] values",
                        failureReasonHi = "curriculum[$idx] में अमान्य मान हैं"
                    )
                }
                val nextTitle = map["nextChapterTitle"] as? String
                if (nextTitle != null && nextTitle.length > ChildSummaryContract.MAX_CURRICULUM_CHAPTER_TITLE_CHARS) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "curriculum[$idx].nextChapterTitle exceeds ${ChildSummaryContract.MAX_CURRICULUM_CHAPTER_TITLE_CHARS}",
                        failureReasonHi = "curriculum[$idx].nextChapterTitle सीमा से अधिक है"
                    )
                }
                val nextEnd = map["nextPlannedEnd"] as? String
                if (nextEnd != null && !CurriculumDateMath.isValidIsoDate(nextEnd)) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "curriculum[$idx].nextPlannedEnd must be yyyy-MM-dd",
                        failureReasonHi = "curriculum[$idx].nextPlannedEnd दिनांक yyyy-MM-dd होना चाहिए"
                    )
                }
            }
        }
        if ("library" in payload) {
            val library = payload["library"] as? Map<*, *>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "library must be a map",
                    failureReasonHi = "library एक ऑब्जेक्ट होना चाहिए"
                )
            val libKeys = library.keys.mapNotNull { it as? String }.toSet()
            val extraLib = libKeys - ChildSummaryContract.ALLOWED_LIBRARY_KEYS
            if (extraLib.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed library keys: ${extraLib.sorted().joinToString(", ")}",
                    failureReasonHi = "library में अमान्य फ़ील्ड: ${extraLib.sorted().joinToString(", ")}"
                )
            }
            val openLoans = library["openLoans"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "library.openLoans must be a list",
                    failureReasonHi = "library.openLoans एक सूची होनी चाहिए"
                )
            if (openLoans.size > ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "library.openLoans (${openLoans.size}) exceeds ${ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS}",
                    failureReasonHi = "library.openLoans (${openLoans.size}) सीमा ${ChildSummaryContract.MAX_LIBRARY_OPEN_LOANS} से अधिक है"
                )
            }
            val openCount = (library["openCount"] as? Number)?.toInt() ?: -1
            val overdueCount = (library["overdueCount"] as? Number)?.toInt() ?: -1
            if (openCount < 0 || overdueCount < 0 || overdueCount > openCount) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "library counts invalid (openCount=$openCount, overdueCount=$overdueCount)",
                    failureReasonHi = "library गणना अमान्य है"
                )
            }
            if ("pendingFinePaise" in library) {
                val fine = (library["pendingFinePaise"] as? Number)?.toLong() ?: -1L
                if (fine < 0L || fine > 1_000_000_000L) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "library.pendingFinePaise ($fine) out of range",
                        failureReasonHi = "library.pendingFinePaise ($fine) अमान्य है"
                    )
                }
            }
            for ((idx, loanEntry) in openLoans.withIndex()) {
                val lm = loanEntry as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "library.openLoans[$idx] must be a map",
                        failureReasonHi = "library.openLoans[$idx] अमान्य प्रविष्टि है"
                    )
                val loanKeys = lm.keys.mapNotNull { it as? String }.toSet()
                val extraLoan = loanKeys - ChildSummaryContract.ALLOWED_LIBRARY_LOAN_KEYS
                if (extraLoan.isNotEmpty()) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Disallowed library.openLoans[$idx] keys: ${extraLoan.sorted().joinToString(", ")}",
                        failureReasonHi = "library.openLoans[$idx] में अमान्य फ़ील्ड"
                    )
                }
                val title = lm["title"] as? String
                val dueDate = lm["dueDate"] as? String
                val overdue = lm["overdue"] as? Boolean
                if (title.isNullOrBlank() || title.length > ChildSummaryContract.MAX_LIBRARY_BOOK_TITLE_CHARS ||
                    dueDate == null || !LibraryDateEngine.isValidIsoDate(dueDate) || overdue == null
                ) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Invalid library.openLoans[$idx] values",
                        failureReasonHi = "library.openLoans[$idx] में अमान्य मान हैं"
                    )
                }
            }
        }
        val diary = payload["diary"] as? List<*>
        if (diary != null && diary.size > ChildSummaryContract.MAX_DIARY_ENTRIES) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "diary (${diary.size}) exceeds ${ChildSummaryContract.MAX_DIARY_ENTRIES}",
                failureReasonHi = "diary (${diary.size}) सीमा ${ChildSummaryContract.MAX_DIARY_ENTRIES} से अधिक है"
            )
        }
        if ("transport" in payload) {
            val tr = payload["transport"] as? Map<*, *>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport must be a map",
                    failureReasonHi = "transport एक ऑब्जेक्ट होना चाहिए"
                )
            val extraTr = tr.keys.mapNotNull { it as? String }.toSet() - ChildSummaryContract.ALLOWED_TRANSPORT_KEYS
            if (extraTr.isNotEmpty()) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "Disallowed transport keys: ${extraTr.sorted().joinToString(", ")}",
                    failureReasonHi = "transport में अमान्य फ़ील्ड: ${extraTr.sorted().joinToString(", ")}"
                )
            }
            val stopId = tr["stopId"] as? String
            if (stopId != null && stopId.length > 64) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.stopId exceeds 64 chars",
                    failureReasonHi = "transport.stopId 64 अक्षरों से अधिक है"
                )
            }
            val pickupOrder = (tr["pickupOrder"] as? Number)?.toInt()
            if ("pickupOrder" in tr && (pickupOrder == null || pickupOrder !in 0..99)) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.pickupOrder must be 0..99",
                    failureReasonHi = "transport.pickupOrder 0..99 होना चाहिए"
                )
            }
            val dropOrder = (tr["dropOrder"] as? Number)?.toInt()
            if ("dropOrder" in tr && (dropOrder == null || dropOrder !in 0..99)) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.dropOrder must be 0..99",
                    failureReasonHi = "transport.dropOrder 0..99 होना चाहिए"
                )
            }
            val shift = tr["shift"] as? String
            if ("shift" in tr && (shift == null || shift !in ChildSummaryM17Contract.VALID_TRANSPORT_SHIFTS)) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.shift must be MORNING, EVENING, or BOTH",
                    failureReasonHi = "transport.shift अमान्य है"
                )
            }
            val pickupTime = tr["pickupTime"] as? String
            if ("pickupTime" in tr && (pickupTime == null || !ChildSummaryM17Contract.TIME_HHMM_REGEX.matches(pickupTime))) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.pickupTime must be HH:mm or empty",
                    failureReasonHi = "transport.pickupTime HH:mm होना चाहिए"
                )
            }
            val dropTime = tr["dropTime"] as? String
            if ("dropTime" in tr && (dropTime == null || !ChildSummaryM17Contract.TIME_HHMM_REGEX.matches(dropTime))) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "transport.dropTime must be HH:mm or empty",
                    failureReasonHi = "transport.dropTime HH:mm होना चाहिए"
                )
            }
        }
        if ("timetable" in payload) {
            val tt = payload["timetable"] as? Map<*, *>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable must be a map",
                    failureReasonHi = "timetable एक ऑब्जेक्ट होना चाहिए"
                )
            val ttKeys = tt.keys.mapNotNull { it as? String }.toSet()
            val extraTt = ttKeys - ChildSummaryM17Contract.ALLOWED_TIMETABLE_KEYS
            if (extraTt.isNotEmpty() || "updatedAtMs" !in ttKeys || "days" !in ttKeys) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable must contain only updatedAtMs and days",
                    failureReasonHi = "timetable में केवल updatedAtMs और days होने चाहिए"
                )
            }
            val ttUpdated = (tt["updatedAtMs"] as? Number)?.toLong() ?: 0L
            if (ttUpdated < 1577836800000L) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable.updatedAtMs invalid",
                    failureReasonHi = "timetable.updatedAtMs अमान्य है"
                )
            }
            val days = tt["days"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable.days must be a list",
                    failureReasonHi = "timetable.days एक सूची होनी चाहिए"
                )
            if (days.size > ChildSummaryM17Contract.MAX_TIMETABLE_DAYS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "timetable.days (${days.size}) exceeds ${ChildSummaryM17Contract.MAX_TIMETABLE_DAYS}",
                    failureReasonHi = "timetable.days सीमा से अधिक है"
                )
            }
            for ((dIdx, dayItem) in days.withIndex()) {
                val dm = dayItem as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "timetable.days[$dIdx] must be a map",
                        failureReasonHi = "timetable.days[$dIdx] अमान्य है"
                    )
                val dmKeys = dm.keys.mapNotNull { it as? String }.toSet()
                if (dmKeys != ChildSummaryM17Contract.ALLOWED_TIMETABLE_DAY_KEYS) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "timetable.days[$dIdx] has invalid keys",
                        failureReasonHi = "timetable.days[$dIdx] में अमान्य फ़ील्ड"
                    )
                }
                val dayNum = (dm["day"] as? Number)?.toInt() ?: -1
                val periods = dm["periods"] as? List<*>
                if (dayNum !in 1..7 || periods == null || periods.size > ChildSummaryM17Contract.MAX_TIMETABLE_PERIODS_PER_DAY) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "timetable.days[$dIdx] has invalid day or periods count",
                        failureReasonHi = "timetable.days[$dIdx] अमान्य है"
                    )
                }
                for ((pIdx, pItem) in periods.withIndex()) {
                    val pm = pItem as? Map<*, *>
                        ?: return ValidationResult(
                            valid = false,
                            failureReasonEn = "timetable.days[$dIdx].periods[$pIdx] must be a map",
                            failureReasonHi = "timetable पीरियड अमान्य है"
                        )
                    val pKeys = pm.keys.mapNotNull { it as? String }.toSet()
                    val extraP = pKeys - ChildSummaryM17Contract.ALLOWED_TIMETABLE_PERIOD_KEYS
                    if (extraP.isNotEmpty() || "n" !in pKeys || "subject" !in pKeys || "time" !in pKeys) {
                        return ValidationResult(
                            valid = false,
                            failureReasonEn = "timetable period has disallowed/missing keys: ${extraP.sorted().joinToString(", ")}",
                            failureReasonHi = "timetable पीरियड में अमान्य फ़ील्ड"
                        )
                    }
                    val n = (pm["n"] as? Number)?.toInt() ?: -1
                    val subj = pm["subject"] as? String
                    val time = pm["time"] as? String
                    if (n !in 1..ChildSummaryM17Contract.MAX_TIMETABLE_PERIOD_NUMBER ||
                        subj == null || subj.length > ChildSummaryM17Contract.MAX_TIMETABLE_SUBJECT_CHARS ||
                        time == null || time.length > ChildSummaryM17Contract.MAX_TIMETABLE_TIME_CHARS ||
                        ("breakAfter" in pm && pm["breakAfter"] !is Boolean)
                    ) {
                        return ValidationResult(
                            valid = false,
                            failureReasonEn = "timetable.days[$dIdx].periods[$pIdx] values out of range",
                            failureReasonHi = "timetable पीरियड मान अमान्य हैं"
                        )
                    }
                }
            }
        }
        if ("calendar" in payload) {
            val cal = payload["calendar"] as? List<*>
                ?: return ValidationResult(
                    valid = false,
                    failureReasonEn = "calendar must be a list",
                    failureReasonHi = "calendar एक सूची होनी चाहिए"
                )
            if (cal.size > ChildSummaryM17Contract.MAX_CALENDAR_ITEMS) {
                return ValidationResult(
                    valid = false,
                    failureReasonEn = "calendar (${cal.size}) exceeds ${ChildSummaryM17Contract.MAX_CALENDAR_ITEMS}",
                    failureReasonHi = "calendar (${cal.size}) सीमा ${ChildSummaryM17Contract.MAX_CALENDAR_ITEMS} से अधिक है"
                )
            }
            for ((idx, item) in cal.withIndex()) {
                val cm = item as? Map<*, *>
                    ?: return ValidationResult(
                        valid = false,
                        failureReasonEn = "calendar[$idx] must be a map",
                        failureReasonHi = "calendar[$idx] अमान्य प्रविष्टि है"
                    )
                val cKeys = cm.keys.mapNotNull { it as? String }.toSet()
                val extraC = cKeys - ChildSummaryM17Contract.ALLOWED_CALENDAR_ITEM_KEYS
                if (extraC.isNotEmpty() || "dateIso" !in cKeys || "title" !in cKeys || "kind" !in cKeys) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "calendar[$idx] has invalid keys",
                        failureReasonHi = "calendar[$idx] में अमान्य फ़ील्ड"
                    )
                }
                val dateIso = cm["dateIso"] as? String
                val endDateIso = cm["endDateIso"] as? String
                val title = cm["title"] as? String
                val kind = cm["kind"] as? String
                if (dateIso == null || !ChildSummaryM17Contract.ISO_DATE_REGEX.matches(dateIso) ||
                    ("endDateIso" in cm && (endDateIso == null || !ChildSummaryM17Contract.ISO_DATE_REGEX.matches(endDateIso) || endDateIso < dateIso)) ||
                    title.isNullOrBlank() || title.length > ChildSummaryM17Contract.MAX_CALENDAR_TITLE_CHARS ||
                    kind == null || kind !in ChildSummaryM17Contract.VALID_CALENDAR_KINDS
                ) {
                    return ValidationResult(
                        valid = false,
                        failureReasonEn = "Invalid calendar[$idx] values",
                        failureReasonHi = "calendar[$idx] में अमान्य मान हैं"
                    )
                }
            }
        }
        val sizeBytes = ChildSummaryEngine.estimateUtf8DocumentBytes(payload)
        if (sizeBytes > ChildSummaryContract.MAX_DOCUMENT_BYTES) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Payload size ($sizeBytes B) exceeds ${ChildSummaryContract.MAX_DOCUMENT_BYTES} B cap",
                failureReasonHi = "डेटा आकार ($sizeBytes B) ${ChildSummaryContract.MAX_DOCUMENT_BYTES} B सीमा से अधिक है"
            )
        }
        return ValidationResult(valid = true)
    }
}

/**
 * 7-step Self-Test models and runner (Part 3).
 */
enum class ParentLinkSelfTestStepId(
    val code: String,
    val titleEn: String,
    val titleHi: String,
    val operation: ParentLinkOperation
) {
    STEP_A_SESSION_MEMBERSHIP(
        code = "a",
        titleEn = "(a) Check session & membership",
        titleHi = "(a) सत्र व सदस्यता जाँचें",
        operation = ParentLinkOperation.READ_MEMBERSHIP
    ),
    STEP_B_READ_CHILD_SUMMARY(
        code = "b",
        titleEn = "(b) Read childSummary",
        titleHi = "(b) छात्र सारांश (childSummary) पढ़ें",
        operation = ParentLinkOperation.GET_SUMMARY
    ),
    STEP_C_BUILD_WRITE_CHILD_SUMMARY(
        code = "c",
        titleEn = "(c) Build & write childSummary",
        titleHi = "(c) छात्र सारांश बनाएँ व लिखें",
        operation = ParentLinkOperation.BOOTSTRAP_SUMMARY
    ),
    STEP_D_QUERY_PARENT_LINK_CODES(
        code = "d",
        titleEn = "(d) Query parentLinkCodes for child",
        titleHi = "(d) छात्र के parentLinkCodes खोजें",
        operation = ParentLinkOperation.LIST_CODES
    ),
    STEP_E_CREATE_TEMP_CODE(
        code = "e",
        titleEn = "(e) Create 10-min test link code",
        titleHi = "(e) 10-मिनट का परीक्षण लिंक कोड बनाएँ",
        operation = ParentLinkOperation.CREATE_CODE
    ),
    STEP_F_REVOKE_TEMP_CODE(
        code = "f",
        titleEn = "(f) Revoke temporary test link code",
        titleHi = "(f) परीक्षण लिंक कोड तुरंत रद्द करें",
        operation = ParentLinkOperation.REVOKE_CODE
    ),
    STEP_G_COLLECTION_GROUP_CHECK(
        code = "g",
        titleEn = "(g) Collection-group query check",
        titleHi = "(g) कलेक्शन-ग्रुप क्वेरी जाँच",
        operation = ParentLinkOperation.COLLECTION_GROUP_VERIFY
    );

    fun title(isHindi: Boolean): String = if (isHindi) titleHi else titleEn
}

enum class ParentLinkSelfTestStatus {
    PENDING,
    RUNNING,
    PASSED,
    FAILED,
    SKIPPED
}

data class ParentLinkSelfTestStepResult(
    val step: ParentLinkSelfTestStepId,
    val status: ParentLinkSelfTestStatus = ParentLinkSelfTestStatus.PENDING,
    val firestoreOp: String = step.operation.opVerb,
    val maskedPath: String = "",
    val detailEn: String = "",
    val detailHi: String = "",
    val errorCode: String = "",
    val errorMessage: String = "",
    val hintEn: String = "",
    val hintHi: String = "",
    val readsUsed: Int = 0,
    val writesUsed: Int = 0
) {
    fun detail(isHindi: Boolean): String = if (isHindi) detailHi else detailEn
    fun hint(isHindi: Boolean): String = if (isHindi) hintHi else hintEn
}

data class ParentLinkSelfTestReport(
    val maskedUserUid: String,
    val maskedOrgId: String,
    val maskedSchoolId: String,
    val maskedChildKey: String,
    val roleLabel: String,
    val modulePermissionsSummary: String,
    val steps: List<ParentLinkSelfTestStepResult>,
    val totalReads: Int,
    val totalWrites: Int,
    val revokeCleanupFailedLoudWarning: Boolean = false,
    val isRunning: Boolean = false,
    val completedAtMs: Long = 0L
) {
    val allPassedOrSkipped: Boolean
        get() = !isRunning &&
            steps.isNotEmpty() &&
            steps.all { it.status == ParentLinkSelfTestStatus.PASSED || it.status == ParentLinkSelfTestStatus.SKIPPED } &&
            !revokeCleanupFailedLoudWarning

    val firstFailedStep: ParentLinkSelfTestStepResult?
        get() = steps.firstOrNull { it.status == ParentLinkSelfTestStatus.FAILED }

    /**
     * Generates a privacy-safe text report with all IDs masked to first 4 chars and zero PII.
     */
    fun toPrivacySafeText(isHindi: Boolean): String {
        val header = if (isHindi) {
            "अभिभावक-लिंक जाँच रिपोर्ट (गोपनीयता-सुरक्षित)"
        } else {
            "Parent Link Self-Test Report (Privacy-Safe)"
        }
        val statusLine = when {
            isRunning -> if (isHindi) "स्थिति: जाँच चल रही है…" else "Status: RUNNING…"
            allPassedOrSkipped -> if (isHindi) "स्थिति: सभी चरण सफल (ALL PASSED)" else "Status: ALL PASSED"
            else -> if (isHindi) "स्थिति: विफलता मिली (FAILED)" else "Status: FAILED"
        }
        val sb = StringBuilder()
        sb.appendLine("=== $header ===")
        sb.appendLine(statusLine)
        sb.appendLine("User: $maskedUserUid | Org: $maskedOrgId | School: $maskedSchoolId | Child: $maskedChildKey")
        sb.appendLine("Role: $roleLabel | Modules: $modulePermissionsSummary")
        sb.appendLine("Firestore Ops: Reads=$totalReads, Writes=$totalWrites")
        if (revokeCleanupFailedLoudWarning) {
            sb.appendLine("WARNING: Temporary test code revocation failed! Please revoke manually from Student Profile.")
        }
        sb.appendLine("---")
        steps.forEach { s ->
            val badge = when (s.status) {
                ParentLinkSelfTestStatus.PASSED -> "[PASS]"
                ParentLinkSelfTestStatus.FAILED -> "[FAIL]"
                ParentLinkSelfTestStatus.SKIPPED -> "[SKIP]"
                ParentLinkSelfTestStatus.RUNNING -> "[RUN ]"
                ParentLinkSelfTestStatus.PENDING -> "[PEND]"
            }
            sb.appendLine("$badge ${s.step.title(isHindi)} | Op=${s.firestoreOp} | Path=${s.maskedPath} (R:${s.readsUsed}/W:${s.writesUsed})")
            val d = s.detail(isHindi)
            if (d.isNotBlank()) {
                sb.appendLine("   Detail: $d")
            }
            if (s.status == ParentLinkSelfTestStatus.FAILED) {
                sb.appendLine("   Code: ${s.errorCode.ifBlank { "ERROR" }}")
                if (s.errorMessage.isNotBlank()) {
                    sb.appendLine("   Error: ${s.errorMessage}")
                }
                val h = s.hint(isHindi)
                if (h.isNotBlank()) {
                    sb.appendLine("   Hint: $h")
                }
            }
        }
        return sb.toString().trim()
    }
}

/**
 * Abstraction over the live Firestore operations for the 7-step Self-Test so it can run both
 * against real Firestore on the phone and against a deterministic fake in JVM unit/UI tests.
 */
interface ParentLinkSelfTestBackend {
    data class StepAMembershipOutcome(
        val userUid: String,
        val orgId: String,
        val schoolId: String,
        val memberDocExists: Boolean,
        val memberStatus: String,
        val roleLabel: String,
        val moduleSummary: String,
        val orgDocExists: Boolean
    )

    data class StepBReadSummaryOutcome(
        val exists: Boolean,
        val status: String,
        val guardianUids: List<String>,
        val updatedAtMs: Long
    )

    data class StepCWriteSummaryOutcome(
        val payloadByteSize: Int,
        val mergedPreservingGuardians: Boolean
    )

    data class StepDQueryCodesOutcome(
        val totalMatchingCodes: Int,
        val activeCodesCount: Int
    )

    data class StepECreateTempCodeOutcome(
        val code: String,
        val verifiedOnServer: Boolean,
        val expiresAtMs: Long
    )

    suspend fun runStepACheckMembership(orgId: String, schoolId: String, userUid: String): StepAMembershipOutcome
    suspend fun runStepBReadSummary(orgId: String, childKey: String): StepBReadSummaryOutcome
    suspend fun runStepCBuildAndWriteSummary(
        orgId: String,
        schoolId: String,
        childKey: String,
        existingSummaryExists: Boolean,
        existingGuardians: List<String>
    ): StepCWriteSummaryOutcome
    suspend fun runStepDQueryCodes(orgId: String, childKey: String): StepDQueryCodesOutcome
    suspend fun runStepECreateTempCode(
        orgId: String,
        schoolId: String,
        childKey: String,
        userUid: String
    ): StepECreateTempCodeOutcome
    suspend fun runStepFRevokeTempCode(orgId: String, code: String)
    suspend fun runStepGCollectionGroupCheck(userUid: String): Int

    fun currentTotalReads(): Int
    fun currentTotalWrites(): Int
}

/**
 * Executes the 7-step Parent-linking self-test sequentially, updating [onProgress] after each step
 * and guaranteeing cleanup of the temporary 10-minute test code created in step (e).
 */
object ParentLinkSelfTestRunner {

    const val TEMP_TEST_CODE_TTL_MS: Long = 10L * 60L * 1000L // 10 minutes

    fun canRunSelfTest(
        accessProfile: MemberAccessProfile?,
        schoolDocId: String = ""
    ): Boolean = ParentBridgeAccessPolicy.isOwnerOrAdmin(accessProfile)

    suspend fun execute(
        orgId: String,
        schoolId: String,
        childKey: String,
        userUid: String,
        accessProfile: MemberAccessProfile?,
        backend: ParentLinkSelfTestBackend,
        nowMs: Long = System.currentTimeMillis(),
        onProgress: (ParentLinkSelfTestReport) -> Unit = {}
    ): ParentLinkSelfTestReport {
        val maskedUid = ParentLinkPrivacyMasker.maskId4(userUid)
        val maskedOrg = ParentLinkPrivacyMasker.maskId4(orgId)
        val maskedSch = ParentLinkPrivacyMasker.maskId4(schoolId)
        val maskedChild = ParentLinkPrivacyMasker.maskId4(childKey)

        val steps = ParentLinkSelfTestStepId.entries.map { stepId ->
            ParentLinkSelfTestStepResult(
                step = stepId,
                status = ParentLinkSelfTestStatus.PENDING,
                maskedPath = defaultMaskedPathForStep(stepId, maskedOrg, maskedUid, maskedChild)
            )
        }.toMutableList()

        val initialReads = backend.currentTotalReads()
        val initialWrites = backend.currentTotalWrites()
        var roleLabel = accessProfile?.role?.name ?: "Staff"
        var moduleSummary = formatAccessProfileModules(accessProfile)
        var revokeCleanupFailed = false

        fun snapshotReport(running: Boolean): ParentLinkSelfTestReport {
            return ParentLinkSelfTestReport(
                maskedUserUid = maskedUid,
                maskedOrgId = maskedOrg,
                maskedSchoolId = maskedSch,
                maskedChildKey = maskedChild,
                roleLabel = roleLabel,
                modulePermissionsSummary = moduleSummary,
                steps = steps.toList(),
                totalReads = (backend.currentTotalReads() - initialReads).coerceAtLeast(0),
                totalWrites = (backend.currentTotalWrites() - initialWrites).coerceAtLeast(0),
                revokeCleanupFailedLoudWarning = revokeCleanupFailed,
                isRunning = running,
                completedAtMs = if (running) 0L else nowMs
            )
        }

        fun updateStep(index: Int, updater: (ParentLinkSelfTestStepResult) -> ParentLinkSelfTestStepResult) {
            steps[index] = updater(steps[index])
            onProgress(snapshotReport(running = true))
        }

        // Guard: Owner/Admin only
        if (!ParentBridgeAccessPolicy.isOwnerOrAdmin(accessProfile)) {
            updateStep(0) {
                it.copy(
                    status = ParentLinkSelfTestStatus.FAILED,
                    errorCode = "OWNER_ADMIN_ONLY",
                    errorMessage = "Parent link self-test is restricted to Owner / Admin roles.",
                    hintEn = "Sign in as the school Owner or an Admin with Settings edit access.",
                    hintHi = "विद्यालय के Owner या Settings संपादन अनुमति वाले Admin के रूप में साइन-इन करें।"
                )
            }
            return snapshotReport(running = false)
        }

        var summaryExistsFromStepB = false
        var summaryGuardiansFromStepB: List<String> = emptyList()
        var createdTempCode: String? = null

        // --- STEP (a): Check session & membership ---
        val rA0 = backend.currentTotalReads()
        val wA0 = backend.currentTotalWrites()
        val rawPathA = "organisations/$orgId/members/$userUid"
        updateStep(0) { it.copy(status = ParentLinkSelfTestStatus.RUNNING) }
        val stepAPassed = try {
            if (userUid.isBlank() || orgId.isBlank() || schoolId.isBlank() || childKey.isBlank()) {
                throw IllegalStateException("Missing active session IDs (uid/orgId/schoolId/childKey).")
            }
            val outcomeA = backend.runStepACheckMembership(orgId, schoolId, userUid)
            roleLabel = outcomeA.roleLabel.ifBlank { roleLabel }
            moduleSummary = outcomeA.moduleSummary.ifBlank { moduleSummary }
            if (!outcomeA.memberDocExists || !outcomeA.memberStatus.equals("active", ignoreCase = true)) {
                updateStep(0) {
                    it.copy(
                        status = ParentLinkSelfTestStatus.FAILED,
                        readsUsed = (backend.currentTotalReads() - rA0).coerceAtLeast(0),
                        writesUsed = (backend.currentTotalWrites() - wA0).coerceAtLeast(0),
                        errorCode = "MEMBER_INACTIVE_OR_MISSING",
                        errorMessage = "Membership document exists=${outcomeA.memberDocExists}, status='${outcomeA.memberStatus}'.",
                        hintEn = "Firestore rules require /organisations/{orgId}/members/{uid} to exist with status == 'active'.",
                        hintHi = "Firestore नियमों के लिए /organisations/{orgId}/members/{uid} का status == 'active' के साथ होना आवश्यक है।"
                    )
                }
                false
            } else {
                updateStep(0) {
                    it.copy(
                        status = ParentLinkSelfTestStatus.PASSED,
                        readsUsed = (backend.currentTotalReads() - rA0).coerceAtLeast(0),
                        writesUsed = (backend.currentTotalWrites() - wA0).coerceAtLeast(0),
                        detailEn = "Active member ($roleLabel) • Modules: $moduleSummary",
                        detailHi = "सक्रिय सदस्य ($roleLabel) • अनुमतियाँ: $moduleSummary"
                    )
                }
                true
            }
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.READ_MEMBERSHIP, rawPathA, t)
            val mapped = ParentLinkErrorMapper.mapError(
                operation = ParentLinkOperation.READ_MEMBERSHIP,
                throwable = t,
                accessProfile = accessProfile,
                schoolDocId = schoolId,
                rawPathOverride = rawPathA
            )
            updateStep(0) {
                it.copy(
                    status = ParentLinkSelfTestStatus.FAILED,
                    readsUsed = (backend.currentTotalReads() - rA0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wA0).coerceAtLeast(0),
                    errorCode = mapped.firestoreCodeName,
                    errorMessage = t.message.orEmpty().take(180),
                    hintEn = mapped.hintEn,
                    hintHi = mapped.hintHi
                )
            }
            false
        }

        if (!stepAPassed) {
            return snapshotReport(running = false)
        }

        // --- STEP (b): Read childSummary ---
        val rB0 = backend.currentTotalReads()
        val wB0 = backend.currentTotalWrites()
        val rawPathB = "organisations/$orgId/childSummaries/$childKey"
        updateStep(1) { it.copy(status = ParentLinkSelfTestStatus.RUNNING) }
        val stepBPassed = try {
            val outcomeB = backend.runStepBReadSummary(orgId, childKey)
            summaryExistsFromStepB = outcomeB.exists
            summaryGuardiansFromStepB = outcomeB.guardianUids
            updateStep(1) {
                it.copy(
                    status = ParentLinkSelfTestStatus.PASSED,
                    readsUsed = (backend.currentTotalReads() - rB0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wB0).coerceAtLeast(0),
                    detailEn = if (outcomeB.exists) {
                        "Document exists (status=${outcomeB.status}, guardians=${outcomeB.guardianUids.size}/4)"
                    } else {
                        "Read allowed (document not created yet; will create in step c)"
                    },
                    detailHi = if (outcomeB.exists) {
                        "दस्तावेज़ मौजूद है (status=${outcomeB.status}, अभिभावक=${outcomeB.guardianUids.size}/4)"
                    } else {
                        "पढ़ने की अनुमति सफल (दस्तावेज़ अभी नहीं बना; चरण c में बनाया जाएगा)"
                    }
                )
            }
            true
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.GET_SUMMARY, rawPathB, t)
            val mapped = ParentLinkErrorMapper.mapError(
                operation = ParentLinkOperation.GET_SUMMARY,
                throwable = t,
                accessProfile = accessProfile,
                schoolDocId = schoolId,
                rawPathOverride = rawPathB
            )
            updateStep(1) {
                it.copy(
                    status = ParentLinkSelfTestStatus.FAILED,
                    readsUsed = (backend.currentTotalReads() - rB0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wB0).coerceAtLeast(0),
                    errorCode = mapped.firestoreCodeName,
                    errorMessage = t.message.orEmpty().take(180),
                    hintEn = mapped.hintEn,
                    hintHi = mapped.hintHi
                )
            }
            false
        }

        if (!stepBPassed) {
            return snapshotReport(running = false)
        }

        // --- STEP (c): Build & write childSummary ---
        val rC0 = backend.currentTotalReads()
        val wC0 = backend.currentTotalWrites()
        val rawPathC = "organisations/$orgId/childSummaries/$childKey"
        updateStep(2) {
            it.copy(
                status = ParentLinkSelfTestStatus.RUNNING,
                firestoreOp = if (summaryExistsFromStepB) "SET (MERGE_FIELDS)" else "SET (CREATE)"
            )
        }
        val stepCPassed = try {
            val outcomeC = backend.runStepCBuildAndWriteSummary(
                orgId = orgId,
                schoolId = schoolId,
                childKey = childKey,
                existingSummaryExists = summaryExistsFromStepB,
                existingGuardians = summaryGuardiansFromStepB
            )
            updateStep(2) {
                it.copy(
                    status = ParentLinkSelfTestStatus.PASSED,
                    readsUsed = (backend.currentTotalReads() - rC0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wC0).coerceAtLeast(0),
                    detailEn = "Wrote valid summary (${outcomeC.payloadByteSize} B, mergePreservingGuardians=${outcomeC.mergedPreservingGuardians})",
                    detailHi = "सारांश सफलतापूर्वक लिखा गया (${outcomeC.payloadByteSize} B, mergePreservingGuardians=${outcomeC.mergedPreservingGuardians})"
                )
            }
            true
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.BOOTSTRAP_SUMMARY, rawPathC, t)
            val mapped = ParentLinkErrorMapper.mapError(
                operation = ParentLinkOperation.BOOTSTRAP_SUMMARY,
                throwable = t,
                accessProfile = accessProfile,
                schoolDocId = schoolId,
                rawPathOverride = rawPathC
            )
            updateStep(2) {
                it.copy(
                    status = ParentLinkSelfTestStatus.FAILED,
                    readsUsed = (backend.currentTotalReads() - rC0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wC0).coerceAtLeast(0),
                    errorCode = mapped.firestoreCodeName,
                    errorMessage = t.message.orEmpty().take(180),
                    hintEn = mapped.hintEn,
                    hintHi = mapped.hintHi
                )
            }
            false
        }

        if (!stepCPassed) {
            return snapshotReport(running = false)
        }

        // --- STEP (d): Query parentLinkCodes for child ---
        val rD0 = backend.currentTotalReads()
        val wD0 = backend.currentTotalWrites()
        val rawPathD = "organisations/$orgId/parentLinkCodes"
        updateStep(3) { it.copy(status = ParentLinkSelfTestStatus.RUNNING) }
        val stepDPassed = try {
            val outcomeD = backend.runStepDQueryCodes(orgId, childKey)
            updateStep(3) {
                it.copy(
                    status = ParentLinkSelfTestStatus.PASSED,
                    readsUsed = (backend.currentTotalReads() - rD0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wD0).coerceAtLeast(0),
                    detailEn = "Query succeeded (${outcomeD.activeCodesCount} active / ${outcomeD.totalMatchingCodes} total code doc(s))",
                    detailHi = "क्वेरी सफल (${outcomeD.activeCodesCount} सक्रिय / कुल ${outcomeD.totalMatchingCodes} कोड दस्तावेज़)"
                )
            }
            true
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.LIST_CODES, rawPathD, t)
            val mapped = ParentLinkErrorMapper.mapError(
                operation = ParentLinkOperation.LIST_CODES,
                throwable = t,
                accessProfile = accessProfile,
                schoolDocId = schoolId,
                rawPathOverride = rawPathD
            )
            updateStep(3) {
                it.copy(
                    status = ParentLinkSelfTestStatus.FAILED,
                    readsUsed = (backend.currentTotalReads() - rD0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wD0).coerceAtLeast(0),
                    errorCode = mapped.firestoreCodeName,
                    errorMessage = t.message.orEmpty().take(180),
                    hintEn = mapped.hintEn,
                    hintHi = mapped.hintHi
                )
            }
            false
        }

        if (!stepDPassed) {
            return snapshotReport(running = false)
        }

        // --- STEP (e): Create temporary 10-minute test link code ---
        val rE0 = backend.currentTotalReads()
        val wE0 = backend.currentTotalWrites()
        var rawPathE = "organisations/$orgId/parentLinkCodes/test"
        updateStep(4) { it.copy(status = ParentLinkSelfTestStatus.RUNNING) }
        try {
            val outcomeE = backend.runStepECreateTempCode(
                orgId = orgId,
                schoolId = schoolId,
                childKey = childKey,
                userUid = userUid
            )
            createdTempCode = outcomeE.code
            rawPathE = "organisations/$orgId/parentLinkCodes/${outcomeE.code}"
            val maskedCode = ParentLinkPrivacyMasker.maskId4(outcomeE.code)
            updateStep(4) {
                it.copy(
                    status = if (outcomeE.verifiedOnServer) {
                        ParentLinkSelfTestStatus.PASSED
                    } else {
                        ParentLinkSelfTestStatus.FAILED
                    },
                    maskedPath = "organisations/$maskedOrg/parentLinkCodes/$maskedCode",
                    readsUsed = (backend.currentTotalReads() - rE0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wE0).coerceAtLeast(0),
                    detailEn = "Created & verified 10-min test code (code=$maskedCode)",
                    detailHi = "10-मिनट का परीक्षण कोड बनाया और सत्यापित किया गया (code=$maskedCode)",
                    errorCode = if (outcomeE.verifiedOnServer) "" else "VERIFY_READBACK_EMPTY",
                    errorMessage = if (outcomeE.verifiedOnServer) "" else "Code write succeeded but read-back returned empty."
                )
            }
        } catch (t: Throwable) {
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.CREATE_CODE, rawPathE, t)
            val mapped = ParentLinkErrorMapper.mapError(
                operation = ParentLinkOperation.CREATE_CODE,
                throwable = t,
                accessProfile = accessProfile,
                schoolDocId = schoolId,
                rawPathOverride = rawPathE
            )
            updateStep(4) {
                it.copy(
                    status = ParentLinkSelfTestStatus.FAILED,
                    readsUsed = (backend.currentTotalReads() - rE0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wE0).coerceAtLeast(0),
                    errorCode = mapped.firestoreCodeName,
                    errorMessage = t.message.orEmpty().take(180),
                    hintEn = mapped.hintEn,
                    hintHi = mapped.hintHi
                )
            }
            return snapshotReport(running = false)
        }

        // --- STEP (f): Revoke temporary test link code (ALWAYS runs if step e created a code) ---
        val codeToRevoke = createdTempCode.orEmpty()
        val maskedCode = ParentLinkPrivacyMasker.maskId4(codeToRevoke)
        val rawPathF = "organisations/$orgId/parentLinkCodes/$codeToRevoke"
        val rF0 = backend.currentTotalReads()
        val wF0 = backend.currentTotalWrites()
        updateStep(5) {
            it.copy(
                status = ParentLinkSelfTestStatus.RUNNING,
                maskedPath = "organisations/$maskedOrg/parentLinkCodes/$maskedCode"
            )
        }
        try {
            backend.runStepFRevokeTempCode(orgId, codeToRevoke)
            updateStep(5) {
                it.copy(
                    status = ParentLinkSelfTestStatus.PASSED,
                    readsUsed = (backend.currentTotalReads() - rF0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wF0).coerceAtLeast(0),
                    detailEn = "Revoked temporary test code (revoked=true, usesLeft=0, code=$maskedCode)",
                    detailHi = "परीक्षण कोड तुरंत रद्द कर दिया गया (revoked=true, usesLeft=0, code=$maskedCode)"
                )
            }
        } catch (t: Throwable) {
            revokeCleanupFailed = true
            ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.REVOKE_CODE, rawPathF, t)
            val mapped = ParentLinkErrorMapper.mapError(
                operation = ParentLinkOperation.REVOKE_CODE,
                throwable = t,
                accessProfile = accessProfile,
                schoolDocId = schoolId,
                rawPathOverride = rawPathF
            )
            updateStep(5) {
                it.copy(
                    status = ParentLinkSelfTestStatus.FAILED,
                    readsUsed = (backend.currentTotalReads() - rF0).coerceAtLeast(0),
                    writesUsed = (backend.currentTotalWrites() - wF0).coerceAtLeast(0),
                    errorCode = mapped.firestoreCodeName,
                    errorMessage = "LOUD WARNING: Test code ($maskedCode) was created but could not be revoked automatically: ${t.message.orEmpty().take(140)}",
                    hintEn = "Open the student's 'Parent app' card and tap 'Revoke' on the test code (or it will auto-expire in 10 minutes). ${mapped.hintEn}",
                    hintHi = "छात्र के 'अभिभावक ऐप' कार्ड से परीक्षण कोड को मैन्युअल रूप से रद्द करें (या यह 10 मिनट में स्वतः समाप्त हो जाएगा)। ${mapped.hintHi}"
                )
            }
        }

        // --- STEP (g): Collection-group query check ---
        val rG0 = backend.currentTotalReads()
        val wG0 = backend.currentTotalWrites()
        val rawPathG = "{path=**}/childSummaries"
        if (userUid !in summaryGuardiansFromStepB) {
            updateStep(6) {
                it.copy(
                    status = ParentLinkSelfTestStatus.SKIPPED,
                    detailEn = "Skipped — parent-app step (current staff UID $maskedUid is not in guardianUids of this child)",
                    detailHi = "छोड़ दिया गया — यह अभिभावक-ऐप का चरण है (वर्तमान स्टाफ़ UID $maskedUid इस छात्र के guardianUids में नहीं है)"
                )
            }
        } else {
            updateStep(6) { it.copy(status = ParentLinkSelfTestStatus.RUNNING) }
            try {
                val count = backend.runStepGCollectionGroupCheck(userUid)
                updateStep(6) {
                    it.copy(
                        status = ParentLinkSelfTestStatus.PASSED,
                        readsUsed = (backend.currentTotalReads() - rG0).coerceAtLeast(0),
                        writesUsed = (backend.currentTotalWrites() - wG0).coerceAtLeast(0),
                        detailEn = "Collection-group query succeeded ($count linked child summary doc(s) found)",
                        detailHi = "कलेक्शन-ग्रुप क्वेरी सफल ($count जुड़े छात्र सारांश मिले)"
                    )
                }
            } catch (t: Throwable) {
                ParentLinkErrorMapper.logDebugWarning(ParentLinkOperation.COLLECTION_GROUP_VERIFY, rawPathG, t)
                val mapped = ParentLinkErrorMapper.mapError(
                    operation = ParentLinkOperation.COLLECTION_GROUP_VERIFY,
                    throwable = t,
                    accessProfile = accessProfile,
                    schoolDocId = schoolId,
                    rawPathOverride = rawPathG
                )
                updateStep(6) {
                    it.copy(
                        status = ParentLinkSelfTestStatus.FAILED,
                        readsUsed = (backend.currentTotalReads() - rG0).coerceAtLeast(0),
                        writesUsed = (backend.currentTotalWrites() - wG0).coerceAtLeast(0),
                        errorCode = mapped.firestoreCodeName,
                        errorMessage = t.message.orEmpty().take(180),
                        hintEn = mapped.hintEn,
                        hintHi = mapped.hintHi
                    )
                }
            }
        }

        val finalReport = snapshotReport(running = false)
        onProgress(finalReport)
        return finalReport
    }

    private fun defaultMaskedPathForStep(
        stepId: ParentLinkSelfTestStepId,
        maskedOrg: String,
        maskedUid: String,
        maskedChild: String
    ): String {
        return when (stepId) {
            ParentLinkSelfTestStepId.STEP_A_SESSION_MEMBERSHIP ->
                "organisations/$maskedOrg/members/$maskedUid"
            ParentLinkSelfTestStepId.STEP_B_READ_CHILD_SUMMARY,
            ParentLinkSelfTestStepId.STEP_C_BUILD_WRITE_CHILD_SUMMARY ->
                "organisations/$maskedOrg/childSummaries/$maskedChild"
            ParentLinkSelfTestStepId.STEP_D_QUERY_PARENT_LINK_CODES ->
                "organisations/$maskedOrg/parentLinkCodes?childKey=$maskedChild"
            ParentLinkSelfTestStepId.STEP_E_CREATE_TEMP_CODE,
            ParentLinkSelfTestStepId.STEP_F_REVOKE_TEMP_CODE ->
                "organisations/$maskedOrg/parentLinkCodes/code…"
            ParentLinkSelfTestStepId.STEP_G_COLLECTION_GROUP_CHECK ->
                "{path=**}/childSummaries?guardianUids∋$maskedUid"
        }
    }

    fun formatAccessProfileModules(profile: MemberAccessProfile?): String {
        if (profile == null) return "none"
        if (OrgAccessEvaluator.isOwner(profile)) return "OWNER (all modules edit)"
        val p = profile.permissions
        return "settings=${p.settings.wireValue}, students=${p.students.wireValue}, studentRegister=${p.studentRegister.wireValue}, fees=${p.fees.wireValue}, attendance=${p.attendance.wireValue}"
    }
}
