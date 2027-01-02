package com.example.domain

import java.security.SecureRandom
import java.util.Locale

/**
 * Pure Kotlin domain models, code generator, validation, and role access policy
 * for Parent App Guardian Linking (`organisations/{orgId}/parentLinkCodes/{code}`)
 * and Child Summary publishing (`organisations/{orgId}/childSummaries/{childKey}`).
 */
data class ParentLinkCodeRecord(
    val code: String,
    val orgId: String,
    val schoolId: String,
    val childKey: String,
    val childName: String = "",
    val expiresAtMs: Long,
    val usesLeft: Int,
    val maxUses: Int = 1,
    val revoked: Boolean = false,
    val createdBy: String,
    val createdAtMs: Long
) {
    fun isUsable(nowMs: Long): Boolean =
        !revoked && usesLeft > 0 && expiresAtMs > nowMs

    /** Full shareable link token `<orgId>~<CODE>` required by the Parent app to resolve `orgId`. */
    val linkToken: String
        get() = if (ParentLinkCodeEngine.isValidOrgId(orgId) && ParentLinkCodeEngine.isValidCodeFormat(code)) {
            ParentLinkCodeEngine.buildLinkToken(orgId = orgId, code = code)
        } else {
            code.trim().uppercase(Locale.US)
        }

    fun toFirestoreMap(): Map<String, Any> = linkedMapOf(
        "code" to code.trim().uppercase(Locale.US),
        "orgId" to orgId.trim(),
        "schoolId" to schoolId.trim(),
        "childKey" to childKey.trim(),
        "expiresAtMs" to expiresAtMs,
        "usesLeft" to usesLeft.coerceIn(0, ParentLinkCodeEngine.MAX_USES_PER_CODE),
        "maxUses" to maxUses.coerceIn(1, ParentLinkCodeEngine.MAX_USES_PER_CODE),
        "revoked" to revoked,
        "createdBy" to createdBy.trim(),
        "createdAtMs" to createdAtMs.coerceAtLeast(0L)
    )

    companion object {
        fun fromMap(docId: String, raw: Map<String, Any>?): ParentLinkCodeRecord? {
            if (raw == null) return null
            val childKey = (raw["childKey"] as? String)?.trim().orEmpty()
            val orgId = (raw["orgId"] as? String)?.trim().orEmpty()
            val schoolId = (raw["schoolId"] as? String)?.trim().orEmpty()
            if (childKey.isEmpty() || orgId.isEmpty() || schoolId.isEmpty()) return null
            return ParentLinkCodeRecord(
                code = (raw["code"] as? String)?.trim()?.uppercase(Locale.US).orEmpty().ifBlank { docId },
                orgId = orgId,
                schoolId = schoolId,
                childKey = childKey,
                expiresAtMs = (raw["expiresAtMs"] as? Number)?.toLong() ?: 0L,
                usesLeft = (raw["usesLeft"] as? Number)?.toInt() ?: 0,
                maxUses = ((raw["maxUses"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                revoked = (raw["revoked"] as? Boolean) ?: false,
                createdBy = (raw["createdBy"] as? String).orEmpty(),
                createdAtMs = (raw["createdAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

/**
 * Lightweight view of a child's current Parent App linking state fetched on-demand
 * for a single student profile (0 full-collection listeners).
 */
data class ChildParentLinkState(
    val childKey: String,
    val guardianUids: List<String> = emptyList(),
    val activeCodes: List<ParentLinkCodeRecord> = emptyList(),
    val summaryExists: Boolean = false,
    val summaryStatus: String = ChildSummaryContract.STATUS_ACTIVE,
    val readOnlyUntilMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val publishedAtMs: Long = 0L,
    val estimatedBytes: Int = 0,
    val truncated: Boolean = false,
    val hasCurriculumBlock: Boolean = false,
    val hasLibraryBlock: Boolean = false,
    val lastError: ParentLinkMappedError? = null,
    val bootstrapStep: ParentLinkBootstrapStep? = null
) {
    val linkedCount: Int get() = guardianUids.size
    val canAddMoreGuardians: Boolean get() = guardianUids.size < ChildSummaryContract.MAX_GUARDIANS_PER_CHILD
}

enum class GuardianAddValidation {
    ALLOWED,
    ALREADY_LINKED,
    LIMIT_REACHED,
    INVALID_UID
}

data class ParsedParentLinkToken(
    val orgId: String?,
    val code: String
) {
    /** True when both organisation ID and short code are present (redeemable by the Parent app). */
    val isFullToken: Boolean get() = !orgId.isNullOrBlank()
}

object ParentLinkCodeEngine {
    /** Ambiguity-free uppercase Crockford-style alphabet (excludes 0, O, 1, I). */
    const val CODE_ALPHABET: String = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val CODE_LENGTH: Int = 8
    const val LINK_TOKEN_SEPARATOR: Char = '~'
    const val LINK_CODE_TTL_DAYS: Int = 7
    const val LINK_CODE_TTL_MS: Long = LINK_CODE_TTL_DAYS.toLong() * 86_400_000L
    const val MAX_USES_PER_CODE: Int = 4

    /** Mirrors `isValidId(id)` in `firestore.rules`: 1..128 chars of `[A-Za-z0-9_-]`. */
    private val ORG_ID_REGEX = Regex("^[A-Za-z0-9_\\-]{1,128}$")

    /** Zero-width, soft-hyphen, BOM, and directional formatting characters often inserted by messaging apps. */
    private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\u2066-\\u2069\\uFEFF\\u00AD]")

    private val secureRandom = SecureRandom()

    fun generateCode(length: Int = CODE_LENGTH, random: java.util.Random = secureRandom): String {
        val len = length.coerceIn(6, 8)
        val chars = CharArray(len)
        for (i in 0 until len) {
            chars[i] = CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)]
        }
        return String(chars)
    }

    fun isValidCodeFormat(raw: String?): Boolean {
        val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
        return clean.length in 6..8 && clean.all { it in CODE_ALPHABET }
    }

    fun isValidOrgId(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        return ORG_ID_REGEX.matches(clean)
    }

    /**
     * Builds the canonical shareable link token `<orgId>~<CODE>` (preserving case-sensitive `orgId`
     * and normalizing `CODE` to uppercase Crockford).
     */
    fun buildLinkToken(orgId: String, code: String): String {
        val cleanOrg = orgId.trim()
        val cleanCode = code.trim().uppercase(Locale.US)
        require(isValidOrgId(cleanOrg)) { "Invalid orgId for Parent link token." }
        require(isValidCodeFormat(cleanCode)) { "Invalid code for Parent link token." }
        return "$cleanOrg$LINK_TOKEN_SEPARATOR$cleanCode"
    }

    /**
     * Parses a pasted Parent link token (`<orgId>~<CODE>`) or legacy bare code (`<CODE>`).
     *
     * Tolerates leading/trailing whitespace, embedded spaces/newlines (e.g. wrapped copy from WhatsApp),
     * lowercase code characters, and zero-width / bidi formatting characters. Preserves `orgId` casing
     * (Firestore document IDs are case-sensitive) and normalizes `code` to uppercase Crockford.
     *
     * Returns `null` for malformed inputs (multiple separators, missing orgId/code, invalid orgId chars,
     * invalid code length or non-Crockford characters such as `0`, `O`, `1`, `I`).
     * For a valid legacy bare code with no `~`, returns `ParsedParentLinkToken(orgId = null, code = CODE)`.
     */
    fun parseLinkToken(text: String?): ParsedParentLinkToken? {
        if (text.isNullOrBlank()) return null
        val cleaned = buildString(text.length) {
            val noInvisible = INVISIBLE_CHARS_REGEX.replace(text, "")
            for (ch in noInvisible) {
                if (!ch.isWhitespace() && ch != '\u00A0') {
                    append(ch)
                }
            }
        }
        if (cleaned.isEmpty()) return null

        val firstSep = cleaned.indexOf(LINK_TOKEN_SEPARATOR)
        if (firstSep < 0) {
            val upperCode = cleaned.uppercase(Locale.US)
            return if (isValidCodeFormat(upperCode)) {
                ParsedParentLinkToken(orgId = null, code = upperCode)
            } else {
                null
            }
        }

        // Reject multiple '~' separators or empty side
        if (cleaned.lastIndexOf(LINK_TOKEN_SEPARATOR) != firstSep) return null
        val orgPart = cleaned.substring(0, firstSep)
        val codePart = cleaned.substring(firstSep + 1).uppercase(Locale.US)
        if (!isValidOrgId(orgPart) || !isValidCodeFormat(codePart)) return null

        return ParsedParentLinkToken(orgId = orgPart, code = codePart)
    }

    fun createLinkCode(
        orgId: String,
        schoolId: String,
        childKey: String,
        childName: String = "",
        createdByUid: String,
        nowMs: Long = System.currentTimeMillis(),
        maxUses: Int = 1,
        ttlMs: Long = LINK_CODE_TTL_MS,
        codeOverride: String? = null
    ): ParentLinkCodeRecord {
        val code = codeOverride?.trim()?.uppercase(Locale.US)?.takeIf { isValidCodeFormat(it) }
            ?: generateCode()
        val safeUses = maxUses.coerceIn(1, MAX_USES_PER_CODE)
        val safeTtl = ttlMs.coerceIn(60_000L, 30L * 86_400_000L)
        return ParentLinkCodeRecord(
            code = code,
            orgId = orgId.trim(),
            schoolId = schoolId.trim(),
            childKey = childKey.trim(),
            childName = childName.trim(),
            expiresAtMs = nowMs + safeTtl,
            usesLeft = safeUses,
            maxUses = safeUses,
            revoked = false,
            createdBy = createdByUid.trim(),
            createdAtMs = nowMs
        )
    }

    fun revokeCode(record: ParentLinkCodeRecord): ParentLinkCodeRecord =
        record.copy(revoked = true, usesLeft = 0)

    fun validateGuardianAddition(currentGuardianUids: List<String>, newUid: String): GuardianAddValidation {
        val cleanUid = newUid.trim()
        if (cleanUid.isEmpty() || cleanUid.length > 128) return GuardianAddValidation.INVALID_UID
        if (cleanUid in currentGuardianUids) return GuardianAddValidation.ALREADY_LINKED
        if (currentGuardianUids.size >= ChildSummaryContract.MAX_GUARDIANS_PER_CHILD) {
            return GuardianAddValidation.LIMIT_REACHED
        }
        return GuardianAddValidation.ALLOWED
    }

    /**
     * Builds a clean Hindi or English WhatsApp message for sharing a child's one-time Parent App
     * link token (`<orgId>~<CODE>`). Places the full token on its own line so a parent can copy it
     * with one long-press, and scrubs via [WhatsAppPrivacySanitizer] without mangling the token.
     */
    fun buildShareMessage(
        schoolDisplayName: String,
        childName: String,
        classSection: String,
        code: String,
        expiryDisplayDate: String,
        isHindi: Boolean,
        orgId: String = ""
    ): String {
        val tokenLine = when {
            isValidOrgId(orgId) && isValidCodeFormat(code) -> buildLinkToken(orgId = orgId, code = code)
            parseLinkToken(code)?.isFullToken == true -> {
                val parsed = parseLinkToken(code)!!
                buildLinkToken(orgId = parsed.orgId!!, code = parsed.code)
            }
            else -> code.trim().uppercase(Locale.US)
        }
        val raw = if (isHindi) {
            "नमस्ते,\n*$schoolDisplayName* के Parent App में *$childName* (कक्षा $classSection) को जोड़ने का कोड:\n\n" +
                "कोड:\n" +
                "$tokenLine\n" +
                "पूरा कोड कॉपी करें / Copy the full code\n" +
                "वैधता: $expiryDisplayDate तक\n\n" +
                "कृपया Parent App खोलें और 'बच्चा जोड़ें' में यह कोड दर्ज करें। यह कोड किसी अनजान व्यक्ति से साझा न करें।"
        } else {
            "Hello,\nUse this code in the *$schoolDisplayName* Parent App to link *$childName* (Class $classSection):\n\n" +
                "Link Code:\n" +
                "$tokenLine\n" +
                "पूरा कोड कॉपी करें / Copy the full code\n" +
                "Valid until: $expiryDisplayDate\n\n" +
                "Open the Parent App and enter this code under 'Link Child'. Please keep this code private."
        }
        return WhatsAppPrivacySanitizer.sanitizeOutgoingText(raw)
    }
}

enum class ChildSummaryTrigger(
    val labelEn: String,
    val labelHi: String
) {
    ATTENDANCE("Attendance saved", "उपस्थिति सहेजी गई"),
    FEES("Fees / policy updated", "फ़ीस / नियम अपडेट"),
    RESULTS("Marks updated", "अंक अपडेट"),
    NOTICE("Notice updated", "सूचना अपडेट"),
    DIARY("Diary / homework updated", "डायरी / गृहकार्य अपडेट"),
    STUDENT_PROFILE("Student profile updated", "छात्र प्रोफ़ाइल अपडेट"),
    TRANSPORT("Transport updated", "परिवहन अपडेट"),
    TIMETABLE("Timetable updated", "समय-सारणी अपडेट"),
    CALENDAR_EXAM("Calendar / exam updated", "कैलेंडर / परीक्षा अपडेट"),
    CURRICULUM("Curriculum / syllabus updated", "पाठ्यक्रम अपडेट"),
    LIBRARY("Library loan / fine updated", "पुस्तकालय ऋण / जुर्माना अपडेट"),
    STUDENT_LEFT_OR_REJOIN("Left / rejoin status", "विद्यालय छोड़ना / पुनः प्रवेश"),
    GUARDIAN_LINK("Guardian link / unlink", "अभिभावक लिंक / अनलिंक"),
    MANUAL_SYNC("Manual sync", "मैन्युअल सिंक");

    fun label(isHindi: Boolean): String = com.example.domain.i18n.suiteUiStr(isHindi, labelHi, labelEn)
}

/**
 * Role and module permission evaluator matching existing [OrgAccessEvaluator] + [MemberPermissions].
 * Note: This codebase models Org roles as `OWNER`, `OFFICE_OPERATOR`, `TEACHER`, `OTHER` with
 * granular per-module permissions (where Owner/Admin maps to `OWNER` or `settings == EDIT`).
 */
object ParentBridgeAccessPolicy {

    fun isOwnerOrAdmin(profile: MemberAccessProfile?): Boolean {
        if (profile == null) return false
        if (profile.status != MemberStatus.ACTIVE) return false
        return OrgAccessEvaluator.isOwner(profile) || profile.permissions.settings == AccessLevel.EDIT
    }

    fun canListLinkCodes(profile: MemberAccessProfile?, schoolDocId: String = ""): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (schoolDocId.isNotBlank() && !OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        return OrgAccessEvaluator.canViewModule(profile, AppModule.STUDENTS) ||
            OrgAccessEvaluator.canViewModule(profile, AppModule.STUDENT_REGISTER) ||
            OrgAccessEvaluator.canViewModule(profile, AppModule.SETTINGS)
    }

    fun canWriteChildSummary(profile: MemberAccessProfile?, schoolDocId: String = ""): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (schoolDocId.isNotBlank() && !OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        val p = profile.permissions
        val nonTeacher = profile.role != OrgRole.TEACHER
        return p.settings == AccessLevel.EDIT ||
            p.students == AccessLevel.EDIT ||
            p.studentRegister == AccessLevel.EDIT ||
            p.fees == AccessLevel.EDIT ||
            p.attendance == AccessLevel.EDIT ||
            p.marks == AccessLevel.EDIT ||
            p.classDiary == AccessLevel.EDIT ||
            (nonTeacher && (
                p.stock == AccessLevel.EDIT ||
                    p.exams == AccessLevel.EDIT ||
                    p.timetable == AccessLevel.EDIT ||
                    p.teachers == AccessLevel.EDIT
                ))
    }

    fun canGenerateOrRevokeLinkCode(profile: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (schoolDocId.isNotBlank() && !OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        return profile.permissions.settings == AccessLevel.EDIT ||
            profile.permissions.students == AccessLevel.EDIT ||
            profile.permissions.studentRegister == AccessLevel.EDIT
    }

    fun canRemoveGuardian(profile: MemberAccessProfile?, schoolDocId: String = ""): Boolean {
        if (!isOwnerOrAdmin(profile)) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        return schoolDocId.isBlank() || OrgAccessEvaluator.canAccessSchool(profile!!, schoolDocId)
    }

    fun canRunManualParentSync(profile: MemberAccessProfile?): Boolean = isOwnerOrAdmin(profile)

    fun canTriggerPublish(
        trigger: ChildSummaryTrigger,
        profile: MemberAccessProfile?,
        schoolDocId: String,
        className: String = "",
        section: String = "",
        teacherScope: TeacherAccessScope? = null
    ): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (schoolDocId.isNotBlank() && !OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        return when (trigger) {
            ChildSummaryTrigger.FEES ->
                profile.permissions.fees == AccessLevel.EDIT || profile.permissions.settings == AccessLevel.EDIT
            ChildSummaryTrigger.ATTENDANCE -> {
                if (profile.permissions.attendance != AccessLevel.EDIT) return false
                if (profile.role == OrgRole.TEACHER && teacherScope != null && className.isNotBlank()) {
                    val normSec = section.trim().uppercase(Locale.US).ifBlank { "A" }
                    teacherScope.isClassTeacherOf(schoolDocId, className, normSec)
                } else {
                    true
                }
            }
            ChildSummaryTrigger.RESULTS -> {
                if (profile.permissions.marks != AccessLevel.EDIT) return false
                if (profile.role == OrgRole.TEACHER && teacherScope != null && className.isNotBlank()) {
                    val normSec = section.trim().uppercase(Locale.US).ifBlank { "A" }
                    val prefix = "${schoolDocId.trim()}|${className.trim()}|$normSec|"
                    teacherScope.isClassTeacherOf(schoolDocId, className, normSec) ||
                        teacherScope.assignedClassSectionSubjects.any { it.startsWith(prefix, ignoreCase = true) }
                } else {
                    true
                }
            }
            ChildSummaryTrigger.DIARY ->
                profile.permissions.classDiary == AccessLevel.EDIT || profile.permissions.settings == AccessLevel.EDIT
            ChildSummaryTrigger.NOTICE ->
                profile.permissions.fees == AccessLevel.EDIT ||
                    profile.permissions.studentRegister == AccessLevel.EDIT ||
                    profile.permissions.settings == AccessLevel.EDIT
            ChildSummaryTrigger.STUDENT_PROFILE ->
                profile.permissions.students == AccessLevel.EDIT ||
                    profile.permissions.studentRegister == AccessLevel.EDIT ||
                    profile.permissions.settings == AccessLevel.EDIT
            ChildSummaryTrigger.TRANSPORT ->
                canWriteChildSummary(profile, schoolDocId)
            ChildSummaryTrigger.TIMETABLE ->
                canWriteChildSummary(profile, schoolDocId)
            ChildSummaryTrigger.CALENDAR_EXAM ->
                canWriteChildSummary(profile, schoolDocId)
            ChildSummaryTrigger.CURRICULUM ->
                CurriculumAccessEvaluator.canManageCurriculum(profile, schoolDocId) ||
                    (profile.role == OrgRole.TEACHER && canWriteChildSummary(profile, schoolDocId))
            ChildSummaryTrigger.LIBRARY ->
                LibraryAccessEvaluator.canManageLibrary(profile, schoolDocId) ||
                    LibraryAccessEvaluator.canCollectFineToCashBook(profile, schoolDocId)
            ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN ->
                OrgAccessEvaluator.isOwner(profile)
            ChildSummaryTrigger.GUARDIAN_LINK ->
                canGenerateOrRevokeLinkCode(profile, schoolDocId)
            ChildSummaryTrigger.MANUAL_SYNC ->
                canRunManualParentSync(profile)
        }
    }
}
