package com.example.domain

import java.util.Locale

/**
 * Persisted Exam Publish / Lock state for a single `(orgId, schoolDocId, session)` scope.
 * Client-side UI + ViewModel enforcement here; server-side Firestore `marks` rule enforcement
 * is rules-dependent / separate work ("rules-निर्भर, अलग काम") because `firestore.rules` is frozen
 * in this branch.
 */
data class ExamPublishLockRecord(
    val examKey: String,
    val className: String = "",
    val section: String = "",
    val isLocked: Boolean = false,
    val updatedAtMs: Long = 0L,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val note: String = ""
)

data class ExamUnlockAuditEntry(
    val examKey: String,
    val className: String = "",
    val section: String = "",
    val action: String, // "LOCKED" | "UNLOCKED"
    val reason: String,
    val actorUid: String,
    val actorName: String,
    val timestampMs: Long
)

data class ExamLockTransitionResult(
    val allowed: Boolean,
    val errorEn: String? = null,
    val errorHi: String? = null,
    val updatedLocks: List<ExamPublishLockRecord> = emptyList(),
    val auditEntry: ExamUnlockAuditEntry? = null
)

object ExamPublishLockEngine {

    const val ACTION_LOCKED = "LOCKED"
    const val ACTION_UNLOCKED = "UNLOCKED"

    private fun normalize(value: String): String = value.trim().uppercase(Locale.US)

    fun matchesScope(
        record: ExamPublishLockRecord,
        examKey: String,
        className: String,
        section: String
    ): Boolean {
        if (!record.isLocked) return false
        if (normalize(record.examKey) != normalize(examKey)) return false
        val recClass = normalize(record.className)
        if (recClass.isNotEmpty() && recClass != normalize(className)) return false
        val recSec = normalize(record.section)
        if (recSec.isNotEmpty() && recSec != normalize(section)) return false
        return true
    }

    fun isExamScopeLocked(
        locks: List<ExamPublishLockRecord>,
        examType: ExamType,
        className: String,
        section: String
    ): Boolean = locks.any { matchesScope(it, examType.name, className, section) }

    fun matchingExamTypesForComponent(componentKey: String?): List<ExamType> = when (componentKey?.trim()?.uppercase(Locale.US)) {
        MarkComponent.T1_UT.key -> listOf(ExamType.UT1, ExamType.HALF_YEARLY)
        MarkComponent.T2_UT.key -> listOf(ExamType.UT2, ExamType.ANNUAL)
        MarkComponent.T1_IA.key, MarkComponent.T1_EXAM.key -> listOf(ExamType.HALF_YEARLY)
        MarkComponent.T2_IA.key, MarkComponent.T2_EXAM.key -> listOf(ExamType.ANNUAL)
        else -> emptyList()
    }

    fun isComponentLocked(
        locks: List<ExamPublishLockRecord>,
        componentKey: String?,
        className: String,
        section: String,
        explicitExam: ExamType? = null
    ): Boolean {
        if (locks.none { it.isLocked }) return false
        if (explicitExam != null && isExamScopeLocked(locks, explicitExam, className, section)) {
            return true
        }
        val candidates = matchingExamTypesForComponent(componentKey)
        return candidates.any { exam -> isExamScopeLocked(locks, exam, className, section) }
    }

    fun lockScope(
        existingLocks: List<ExamPublishLockRecord>,
        isOwnerOrAdmin: Boolean,
        examType: ExamType,
        className: String,
        section: String,
        actorUid: String,
        actorName: String,
        note: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): ExamLockTransitionResult {
        if (!isOwnerOrAdmin) {
            return ExamLockTransitionResult(
                allowed = false,
                errorEn = "Only the school Owner or Admin can publish and lock exam marks.",
                errorHi = "केवल स्कूल स्वामी या एडमिन ही परीक्षा अंक प्रकाशित व लॉक कर सकते हैं।"
            )
        }
        val cleanClass = className.trim()
        val cleanSection = section.trim()
        val filtered = existingLocks.filterNot {
            normalize(it.examKey) == normalize(examType.name) &&
                normalize(it.className) == normalize(cleanClass) &&
                normalize(it.section) == normalize(cleanSection)
        }
        val newRec = ExamPublishLockRecord(
            examKey = examType.name,
            className = cleanClass,
            section = cleanSection,
            isLocked = true,
            updatedAtMs = nowMs,
            updatedByUid = actorUid,
            updatedByName = actorName,
            note = note.trim()
        )
        val entry = ExamUnlockAuditEntry(
            examKey = examType.name,
            className = cleanClass,
            section = cleanSection,
            action = ACTION_LOCKED,
            reason = note.trim().ifBlank { "Published & locked marks entry" },
            actorUid = actorUid,
            actorName = actorName,
            timestampMs = nowMs
        )
        return ExamLockTransitionResult(
            allowed = true,
            updatedLocks = filtered + newRec,
            auditEntry = entry
        )
    }

    fun unlockScope(
        existingLocks: List<ExamPublishLockRecord>,
        isOwnerOrAdmin: Boolean,
        examType: ExamType,
        className: String,
        section: String,
        reason: String,
        actorUid: String,
        actorName: String,
        nowMs: Long = System.currentTimeMillis()
    ): ExamLockTransitionResult {
        if (!isOwnerOrAdmin) {
            return ExamLockTransitionResult(
                allowed = false,
                errorEn = "Only the school Owner or Admin can unlock published marks.",
                errorHi = "केवल स्कूल स्वामी या एडमिन ही प्रकाशित अंक अनलॉक कर सकते हैं।"
            )
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return ExamLockTransitionResult(
                allowed = false,
                errorEn = "A non-blank reason (at least 3 characters) is required to unlock marks.",
                errorHi = "अंक अनलॉक करने के लिए कम-से-कम 3 अक्षरों का कारण लिखना अनिवार्य है।"
            )
        }
        val cleanClass = className.trim()
        val cleanSection = section.trim()
        val updated = existingLocks.filterNot {
            matchesScope(it, examType.name, cleanClass, cleanSection) ||
                (normalize(it.examKey) == normalize(examType.name) &&
                    normalize(it.className) == normalize(cleanClass) &&
                    normalize(it.section) == normalize(cleanSection))
        }
        val entry = ExamUnlockAuditEntry(
            examKey = examType.name,
            className = cleanClass,
            section = cleanSection,
            action = ACTION_UNLOCKED,
            reason = cleanReason,
            actorUid = actorUid,
            actorName = actorName,
            timestampMs = nowMs
        )
        return ExamLockTransitionResult(
            allowed = true,
            updatedLocks = updated,
            auditEntry = entry
        )
    }
}
