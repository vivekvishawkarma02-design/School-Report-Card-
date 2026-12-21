package com.example.domain

import java.security.MessageDigest

/**
 * TASK D6-1 — Pure Kotlin planner for Option D (Phase 1) Session Promotion Continuity.
 *
 * Zero Android / Firebase dependencies so carry-forward, detach ordering, undo reversal,
 * idempotency, DETAINED / LEFT / PASSED_OUT, late-promoted students, and section/roll changes
 * are all deterministically unit-testable on the JVM.
 *
 * Safety invariant (two-phase write order):
 *   - Forward promotion:
 *       Phase 1: WRITE new `childSummaries/{newChildKey}` with carried `guardianUids`,
 *                immutable `studentRootId`, and `promotedFromChildKey = oldChildKey`.
 *       Phase 2: DETACH old `childSummaries/{oldChildKey}` (`guardianUids = []`,
 *                `promotedToChildKey = newChildKey`).
 *     If Phase 1 fails mid-way, parent keeps access via old doc.
 *     If Phase 2 fails mid-way, parent keeps access via new doc and re-run resumes cleanly.
 *   - Undo / Rollback:
 *       Phase 1: RESTORE old `childSummaries/{oldChildKey}` (`guardianUids = new.guardianUids`,
 *                `promotedToChildKey = ""`).
 *       Phase 2: CLEAR new `childSummaries/{newChildKey}` (`guardianUids = []`).
 */
enum class ContinuityDisposition {
    /** New doc must be created/updated with carried UIDs, then old doc detached. */
    CARRY_AND_DETACH,

    /** New doc already holds all carried UIDs from a prior partial run; only detach old doc. */
    DETACH_ONLY,

    /** Student is LEFT / PASSED_OUT / NEEDS_REVIEW: no new card, existing link untouched. */
    SKIP_NON_CARRY,

    /** Old doc has no linked guardians (or does not exist yet): nothing to carry. */
    SKIP_NO_GUARDIANS,

    /** Already carried and detached cleanly (idempotent re-run). */
    SKIP_ALREADY_CARRIED
}

/**
 * Minimal snapshot of an existing `organisations/{orgId}/childSummaries/{childKey}` document.
 */
data class ExistingChildSummarySnapshot(
    val childKey: String,
    val orgId: String,
    val schoolId: String,
    val studentRootId: String = "",
    val promotedFromChildKey: String = "",
    val promotedToChildKey: String = "",
    val guardianUids: List<String> = emptyList(),
    val rawPayload: Map<String, Any> = emptyMap()
) {
    val cleanGuardianUids: List<String>
        get() = guardianUids
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= 128 }
            .distinct()
            .take(ChildSummaryContract.MAX_GUARDIANS_PER_CHILD)
}

/**
 * Input describing one student transition row (from `NewSessionStudentPlan` or `PromotionRecord`).
 */
data class PromotionContinuityInputRow(
    val oldChildKey: String,
    val newChildKey: String,
    val decision: PromotionDecision,
    val toClassName: String,
    val toSection: String,
    val toRollNo: Int,
    val childName: String = "",
    val schoolDisplayName: String = ""
)

data class PromotionContinuityPlanItem(
    val oldChildKey: String,
    val newChildKey: String,
    val studentRootId: String,
    val decision: PromotionDecision,
    val disposition: ContinuityDisposition,
    val carriedGuardianUids: List<String>,
    val newSummaryPayload: Map<String, Any>,
    val oldDetachUpdate: Map<String, Any>,
    val needsNewWrite: Boolean,
    val needsOldDetach: Boolean
)

data class PromotionContinuityPlan(
    val items: List<PromotionContinuityPlanItem>
) {
    val carryAndDetachItems: List<PromotionContinuityPlanItem>
        get() = items.filter { it.disposition == ContinuityDisposition.CARRY_AND_DETACH }

    val detachOnlyItems: List<PromotionContinuityPlanItem>
        get() = items.filter { it.disposition == ContinuityDisposition.DETACH_ONLY }

    val itemsNeedingNewWrite: List<PromotionContinuityPlanItem>
        get() = items.filter { it.needsNewWrite }

    val itemsNeedingOldDetach: List<PromotionContinuityPlanItem>
        get() = items.filter { it.needsOldDetach }

    val skippedNonCarryCount: Int
        get() = items.count { it.disposition == ContinuityDisposition.SKIP_NON_CARRY }

    val skippedNoGuardiansCount: Int
        get() = items.count { it.disposition == ContinuityDisposition.SKIP_NO_GUARDIANS }

    val skippedAlreadyCarriedCount: Int
        get() = items.count { it.disposition == ContinuityDisposition.SKIP_ALREADY_CARRIED }

    /** Chunks Phase 1 (new doc writes) strictly below Firestore's 500-op batch limit. */
    fun chunkedNewWrites(maxOpsPerBatch: Int = PromotionContinuityPlanner.MAX_BATCH_OPS): List<List<PromotionContinuityPlanItem>> =
        itemsNeedingNewWrite.chunked(maxOpsPerBatch.coerceIn(1, PromotionContinuityPlanner.MAX_BATCH_OPS))

    /** Chunks Phase 2 (old doc detaches) strictly below Firestore's 500-op batch limit. */
    fun chunkedOldDetaches(maxOpsPerBatch: Int = PromotionContinuityPlanner.MAX_BATCH_OPS): List<List<PromotionContinuityPlanItem>> =
        itemsNeedingOldDetach.chunked(maxOpsPerBatch.coerceIn(1, PromotionContinuityPlanner.MAX_BATCH_OPS))
}

data class PromotionUndoContinuityItem(
    val oldChildKey: String,
    val newChildKey: String,
    val restoredGuardianUids: List<String>,
    val restoreOldUpdate: Map<String, Any>,
    val clearNewUpdate: Map<String, Any>,
    val needsOldRestore: Boolean,
    val needsNewClear: Boolean
)

data class PromotionUndoContinuityPlan(
    val items: List<PromotionUndoContinuityItem>
) {
    val itemsNeedingOldRestore: List<PromotionUndoContinuityItem>
        get() = items.filter { it.needsOldRestore }

    val itemsNeedingNewClear: List<PromotionUndoContinuityItem>
        get() = items.filter { it.needsNewClear }

    fun chunkedOldRestores(maxOpsPerBatch: Int = PromotionContinuityPlanner.MAX_BATCH_OPS): List<List<PromotionUndoContinuityItem>> =
        itemsNeedingOldRestore.chunked(maxOpsPerBatch.coerceIn(1, PromotionContinuityPlanner.MAX_BATCH_OPS))

    fun chunkedNewClears(maxOpsPerBatch: Int = PromotionContinuityPlanner.MAX_BATCH_OPS): List<List<PromotionUndoContinuityItem>> =
        itemsNeedingNewClear.chunked(maxOpsPerBatch.coerceIn(1, PromotionContinuityPlanner.MAX_BATCH_OPS))
}

object PromotionContinuityPlanner {
    const val MAX_BATCH_OPS: Int = 400
    const val MAX_KEY_CHARS: Int = 128
    private const val STUDENT_ROOT_PREFIX: String = "sroot_"

    /**
     * Owner decisions (#1 & #4):
     * - PROMOTED, PROMOTED_BY_GRACE, DETAINED -> CARRY
     * - LEFT, PASSED_OUT, NEEDS_REVIEW -> DO NOT CARRY (existing link stays untouched; no new card)
     */
    fun shouldCarryDecision(decision: PromotionDecision): Boolean = when (decision) {
        PromotionDecision.PROMOTED,
        PromotionDecision.PROMOTED_BY_GRACE,
        PromotionDecision.DETAINED -> true

        PromotionDecision.LEFT,
        PromotionDecision.PASSED_OUT,
        PromotionDecision.NEEDS_REVIEW -> false
    }

    /**
     * Returns the immutable `studentRootId` for a student across sessions.
     * - If the student already has a `studentRootId` on the old doc, preserve it verbatim.
     * - Otherwise derive a deterministic, idempotent ID from the original `oldChildKey`.
     */
    fun resolveStudentRootId(
        existingOldRootId: String?,
        oldChildKey: String
    ): String {
        val existing = existingOldRootId?.trim().orEmpty()
        if (existing.isNotEmpty()) return existing.take(MAX_KEY_CHARS)
        val sanitized = sanitizeSegment(oldChildKey.trim()).ifBlank { "unknown" }
        return (STUDENT_ROOT_PREFIX + sanitized).take(MAX_KEY_CHARS)
    }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    /**
     * Builds an idempotent, two-phase carry-forward plan for any batch of promotions
     * (full-school April 1 rollover OR single late-promoted student — Owner decision #5).
     * Section and roll changes (Owner decision #3) preserve links because matching is strictly
     * keyed by `oldChildKey -> newChildKey`.
     */
    fun buildCarryPlan(
        orgId: String,
        schoolId: String,
        rows: List<PromotionContinuityInputRow>,
        existingByChildKey: Map<String, ExistingChildSummarySnapshot>,
        nowMs: Long
    ): PromotionContinuityPlan {
        val safeNowMs = nowMs.coerceAtLeast(1_577_836_800_000L)
        val seenPairs = HashSet<String>()
        val planItems = mutableListOf<PromotionContinuityPlanItem>()

        for (row in rows) {
            val oldKey = row.oldChildKey.trim()
            val newKey = row.newChildKey.trim()
            if (oldKey.isEmpty() || newKey.isEmpty() || oldKey == newKey) continue
            if (!seenPairs.add("$oldKey->$newKey")) continue

            if (!shouldCarryDecision(row.decision)) {
                planItems.add(
                    PromotionContinuityPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        studentRootId = "",
                        decision = row.decision,
                        disposition = ContinuityDisposition.SKIP_NON_CARRY,
                        carriedGuardianUids = emptyList(),
                        newSummaryPayload = emptyMap(),
                        oldDetachUpdate = emptyMap(),
                        needsNewWrite = false,
                        needsOldDetach = false
                    )
                )
                continue
            }

            val oldSnap = existingByChildKey[oldKey]
            val newSnap = existingByChildKey[newKey]

            // Cross-school / cross-org safety guard (mirrors rules P0)
            if (oldSnap != null && (oldSnap.orgId != orgId || oldSnap.schoolId != schoolId)) {
                planItems.add(
                    PromotionContinuityPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        studentRootId = "",
                        decision = row.decision,
                        disposition = ContinuityDisposition.SKIP_NO_GUARDIANS,
                        carriedGuardianUids = emptyList(),
                        newSummaryPayload = emptyMap(),
                        oldDetachUpdate = emptyMap(),
                        needsNewWrite = false,
                        needsOldDetach = false
                    )
                )
                continue
            }

            val rootId = resolveStudentRootId(
                existingOldRootId = oldSnap?.studentRootId,
                oldChildKey = oldKey
            )

            // Idempotency check: if already detached AND new doc already holds links pointing to oldKey
            if (oldSnap != null &&
                oldSnap.cleanGuardianUids.isEmpty() &&
                oldSnap.promotedToChildKey == newKey &&
                newSnap != null &&
                newSnap.promotedFromChildKey == oldKey &&
                newSnap.cleanGuardianUids.isNotEmpty()
            ) {
                planItems.add(
                    PromotionContinuityPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        studentRootId = rootId,
                        decision = row.decision,
                        disposition = ContinuityDisposition.SKIP_ALREADY_CARRIED,
                        carriedGuardianUids = newSnap.cleanGuardianUids,
                        newSummaryPayload = emptyMap(),
                        oldDetachUpdate = emptyMap(),
                        needsNewWrite = false,
                        needsOldDetach = false
                    )
                )
                continue
            }

            val oldGuardians = oldSnap?.cleanGuardianUids.orEmpty()
            if (oldSnap == null || oldGuardians.isEmpty()) {
                planItems.add(
                    PromotionContinuityPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        studentRootId = rootId,
                        decision = row.decision,
                        disposition = ContinuityDisposition.SKIP_NO_GUARDIANS,
                        carriedGuardianUids = emptyList(),
                        newSummaryPayload = emptyMap(),
                        oldDetachUpdate = emptyMap(),
                        needsNewWrite = false,
                        needsOldDetach = false
                    )
                )
                continue
            }

            // Check if a previous partial attempt already wrote the new doc with exact carried UIDs
            val newAlreadyHasCarriedLinks = newSnap != null &&
                newSnap.orgId == orgId &&
                newSnap.schoolId == schoolId &&
                newSnap.promotedFromChildKey == oldKey &&
                newSnap.cleanGuardianUids.toSet() == oldGuardians.toSet()

            val newPayload = if (newAlreadyHasCarriedLinks) {
                emptyMap()
            } else {
                buildCarriedChildSummaryPayload(
                    orgId = orgId,
                    schoolId = schoolId,
                    oldSnap = oldSnap,
                    newChildKey = newKey,
                    studentRootId = rootId,
                    carriedGuardianUids = oldGuardians,
                    row = row,
                    nowMs = safeNowMs
                )
            }

            // Matches P1 `affectedKeys().hasOnly(['guardianUids', 'promotedToChildKey', 'studentRootId', 'updatedAtMs'])`
            val detachUpdate = linkedMapOf<String, Any>(
                "guardianUids" to emptyList<String>(),
                "promotedToChildKey" to newKey.take(MAX_KEY_CHARS),
                "updatedAtMs" to safeNowMs
            ).apply {
                if (oldSnap.studentRootId.isBlank()) {
                    put("studentRootId", rootId)
                }
            }

            planItems.add(
                PromotionContinuityPlanItem(
                    oldChildKey = oldKey,
                    newChildKey = newKey,
                    studentRootId = rootId,
                    decision = row.decision,
                    disposition = if (newAlreadyHasCarriedLinks) {
                        ContinuityDisposition.DETACH_ONLY
                    } else {
                        ContinuityDisposition.CARRY_AND_DETACH
                    },
                    carriedGuardianUids = oldGuardians,
                    newSummaryPayload = newPayload,
                    oldDetachUpdate = detachUpdate,
                    needsNewWrite = !newAlreadyHasCarriedLinks,
                    needsOldDetach = true
                )
            )
        }

        return PromotionContinuityPlan(planItems)
    }

    /**
     * Builds the idempotent, safe-ordered undo plan for a reverted session transition:
     *   Phase 1: Restore `old.guardianUids` (and clear `promotedToChildKey`) while `new` still exists.
     *   Phase 2: Clear `new.guardianUids` to `[]`.
     */
    fun buildUndoPlan(
        orgId: String,
        schoolId: String,
        pairs: List<Pair<String, String>>,
        existingByChildKey: Map<String, ExistingChildSummarySnapshot>,
        nowMs: Long
    ): PromotionUndoContinuityPlan {
        val safeNowMs = nowMs.coerceAtLeast(1_577_836_800_000L)
        val seenPairs = HashSet<String>()
        val items = mutableListOf<PromotionUndoContinuityItem>()

        for ((rawOld, rawNew) in pairs) {
            val oldKey = rawOld.trim()
            val newKey = rawNew.trim()
            if (oldKey.isEmpty() || newKey.isEmpty() || oldKey == newKey) continue
            if (!seenPairs.add("$oldKey->$newKey")) continue

            val oldSnap = existingByChildKey[oldKey] ?: continue
            val newSnap = existingByChildKey[newKey] ?: continue
            if (oldSnap.orgId != orgId || oldSnap.schoolId != schoolId) continue
            if (newSnap.orgId != orgId || newSnap.schoolId != schoolId) continue
            if (newSnap.promotedFromChildKey != oldKey) continue

            val oldGuardians = oldSnap.cleanGuardianUids
            val newGuardians = newSnap.cleanGuardianUids

            val needsRestore = oldGuardians.isEmpty() &&
                oldSnap.promotedToChildKey == newKey &&
                newGuardians.isNotEmpty()

            val needsClearNew = newGuardians.isNotEmpty() &&
                (needsRestore || oldGuardians.toSet() == newGuardians.toSet())

            if (!needsRestore && !needsClearNew) continue

            val restoreOldUpdate = linkedMapOf<String, Any>(
                "guardianUids" to newGuardians,
                "promotedToChildKey" to "",
                "updatedAtMs" to safeNowMs
            )
            val clearNewUpdate = linkedMapOf<String, Any>(
                "guardianUids" to emptyList<String>(),
                "updatedAtMs" to safeNowMs
            )

            items.add(
                PromotionUndoContinuityItem(
                    oldChildKey = oldKey,
                    newChildKey = newKey,
                    restoredGuardianUids = newGuardians,
                    restoreOldUpdate = restoreOldUpdate,
                    clearNewUpdate = clearNewUpdate,
                    needsOldRestore = needsRestore,
                    needsNewClear = needsClearNew
                )
            )
        }

        return PromotionUndoContinuityPlan(items)
    }

    /**
     * Constructs a contract-compliant `childSummaries/{newChildKey}` payload strictly using
     * allowed top-level keys (zero sensitive PII). Starts fresh for the new session (no stale
     * attendance/marks/diary from the previous session) while preserving parent links and identity.
     */
    internal fun buildCarriedChildSummaryPayload(
        orgId: String,
        schoolId: String,
        oldSnap: ExistingChildSummarySnapshot,
        newChildKey: String,
        studentRootId: String,
        carriedGuardianUids: List<String>,
        row: PromotionContinuityInputRow,
        nowMs: Long
    ): Map<String, Any> {
        val raw = oldSnap.rawPayload
        val schoolDisplayName = row.schoolDisplayName.trim()
            .ifBlank { (raw["schoolDisplayName"] as? String).orEmpty().trim() }
            .ifBlank { "School" }
            .take(120)
        val childName = row.childName.trim()
            .ifBlank { (raw["childName"] as? String).orEmpty().trim() }
            .ifBlank { "Student" }
            .take(100)
        val className = row.toClassName.trim()
            .ifBlank { (raw["className"] as? String).orEmpty().trim() }
            .take(40)
        val section = row.toSection.trim()
            .ifBlank { "A" }
            .take(12)
        val rollNo = row.toRollNo.coerceAtLeast(0).toLong()

        val emptyAttendance = linkedMapOf<String, Any>(
            "monthIso" to "",
            "present" to 0L,
            "absent" to 0L,
            "leave" to 0L,
            "recentDays" to emptyList<Any>()
        )
        val emptyFees = linkedMapOf<String, Any>(
            "totalDue" to 0L,
            "nextDueDate" to "",
            "lastReceipts" to emptyList<Any>(),
            "pendingMonths" to emptyList<Any>()
        )

        val hashInput = "$orgId|$schoolId|$newChildKey|$studentRootId|$className|$section|$rollNo|${carriedGuardianUids.joinToString(",")}|$nowMs"
        val summaryHash = sha256Hex(hashInput).take(64)

        val payload = linkedMapOf<String, Any>(
            "schemaVersion" to ChildSummaryContract.SCHEMA_VERSION.toLong(),
            "orgId" to orgId,
            "schoolId" to schoolId,
            "schoolDisplayName" to schoolDisplayName,
            "childKey" to newChildKey.take(MAX_KEY_CHARS),
            "childName" to childName,
            "className" to className,
            "section" to section,
            "rollNo" to rollNo,
            "status" to ChildSummaryContract.STATUS_ACTIVE,
            "readOnlyUntilMs" to 0L,
            "guardianUids" to carriedGuardianUids,
            "updatedAtMs" to nowMs,
            "publishedAtMs" to nowMs,
            "summaryHash" to summaryHash,
            "truncated" to false,
            "attendance" to emptyAttendance,
            "fees" to emptyFees,
            "results" to emptyList<Any>(),
            "notices" to emptyList<Any>(),
            "diary" to emptyList<Any>(),
            "studentRootId" to studentRootId.take(MAX_KEY_CHARS),
            "promotedFromChildKey" to oldSnap.childKey.take(MAX_KEY_CHARS)
        )

        val photoUrl = (raw["photoUrl"] as? String)?.trim().orEmpty()
        if (photoUrl.isNotEmpty() && photoUrl.length <= 512) {
            payload["photoUrl"] = photoUrl
        }
        return payload
    }
}
