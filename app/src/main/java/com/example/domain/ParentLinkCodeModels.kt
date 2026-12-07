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
    val updatedAtMs: Long = 0L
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

object ParentLinkCodeEngine {
    /** Ambiguity-free uppercase Crockford-style alphabet (excludes 0, O, 1, I). */
    const val CODE_ALPHABET: String = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val CODE_LENGTH: Int = 8
    const val LINK_CODE_TTL_DAYS: Int = 7
    const val LINK_CODE_TTL_MS: Long = LINK_CODE_TTL_DAYS.toLong() * 86_400_000L
    const val MAX_USES_PER_CODE: Int = 4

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
     * link code. Scrubbed via [WhatsAppPrivacySanitizer] so document numbers never appear.
     */
    fun buildShareMessage(
        schoolDisplayName: String,
        childName: String,
        classSection: String,
        code: String,
        expiryDisplayDate: String,
        isHindi: Boolean
    ): String {
        val raw = if (isHindi) {
            "नमस्ते,\n*$schoolDisplayName* के Parent App में *$childName* (कक्षा $classSection) को जोड़ने का कोड:\n\n" +
                "कोड: *$code*\n" +
                "वैधता: $expiryDisplayDate तक\n\n" +
                "कृपया Parent App खोलें और 'बच्चा जोड़ें' में यह कोड दर्ज करें। यह कोड किसी अनजान व्यक्ति से साझा न करें।"
        } else {
            "Hello,\nUse this code in the *$schoolDisplayName* Parent App to link *$childName* (Class $classSection):\n\n" +
                "Link Code: *$code*\n" +
                "Valid until: $expiryDisplayDate\n\n" +
                "Open the Parent App and enter this code under 'Link Child'. Please keep this code private."
        }
        return WhatsAppPrivacySanitizer.sanitizeOutgoingText(raw)
    }
}

enum class ChildSummaryTrigger {
    ATTENDANCE,
    FEES,
    RESULTS,
    NOTICE,
    DIARY,
    STUDENT_PROFILE,
    STUDENT_LEFT_OR_REJOIN,
    GUARDIAN_LINK,
    MANUAL_SYNC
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

    fun canGenerateOrRevokeLinkCode(profile: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (!OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        return profile.permissions.settings == AccessLevel.EDIT ||
            profile.permissions.students == AccessLevel.EDIT ||
            profile.permissions.studentRegister == AccessLevel.EDIT
    }

    fun canRemoveGuardian(profile: MemberAccessProfile?): Boolean = isOwnerOrAdmin(profile)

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
            ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN ->
                OrgAccessEvaluator.isOwner(profile)
            ChildSummaryTrigger.GUARDIAN_LINK ->
                canGenerateOrRevokeLinkCode(profile, schoolDocId)
            ChildSummaryTrigger.MANUAL_SYNC ->
                canRunManualParentSync(profile)
        }
    }
}
