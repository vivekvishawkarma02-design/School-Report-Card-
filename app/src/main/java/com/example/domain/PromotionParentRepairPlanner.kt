package com.example.domain

/**
 * TASK D6-2 (Part 2) — Pure Kotlin planner for Owner-only post-promotion parent-link repair.
 *
 * Strict safety rules:
 * 1. Evidence-only matching: pairs MUST come from `promotionRecords` (matching `schoolId`,
 *    carry-eligible decision, valid `oldStudentDocId != newStudentDocId`).
 *    NO guessing by student name, father name, roll number, or mobile number!
 * 2. Ambiguous / conflicting pairs (one old ID pointing to 2+ new IDs, or two old IDs pointing
 *    to 1 new ID) are NEVER auto-repaired — surfaced as `AMBIGUOUS_MANUAL_REVIEW`.
 * 3. Unlinked students without promotion evidence are surfaced as `NO_EVIDENCE_MANUAL_REVIEW`.
 * 4. Maximum [MAX_REPAIR_PAIRS_PER_RUN] = 200 pairs per apply run.
 * 5. Reuses exact D6-1c `P0` payload builder (`PromotionContinuityPlanner.buildCarriedChildSummaryPayload`)
 *    and `P1` detach map, writing 1 pair in 1 atomic `WriteBatch` (new first, detach second).
 * 6. Privacy: `toSafeLogSummary()` NEVER contains student names, guardian names, mobiles, or UIDs.
 */
enum class RepairPairDisposition {
    READY_TO_REPAIR,
    SKIP_ALREADY_REPAIRED,
    SKIP_NO_GUARDIANS,
    SKIP_NON_CARRY,
    AMBIGUOUS_MANUAL_REVIEW,
    NO_EVIDENCE_MANUAL_REVIEW,
    SKIP_CAP_EXCEEDED
}

data class RepairStudentMeta(
    val childKey: String,
    val displayName: String,
    val className: String,
    val section: String,
    val rollNo: Int
)

data class RepairPairPlanItem(
    val oldChildKey: String,
    val newChildKey: String,
    val decision: PromotionDecision?,
    val disposition: RepairPairDisposition,
    val studentRootId: String,
    val screenDisplayName: String,
    val carriedGuardianUids: List<String>,
    val guardianUidsTruncated: Boolean = false,
    val droppedGuardianCount: Int = 0,
    val newSummaryPayload: Map<String, Any> = emptyMap(),
    val oldDetachUpdate: Map<String, Any> = emptyMap(),
    val undoEntry: RepairUndoEntry? = null,
    val reasonCode: String = ""
)

data class RepairUndoEntry(
    val oldChildKey: String,
    val newChildKey: String,
    val restoreOldGuardianUids: List<String>,
    val previousOldPromotedToChildKey: String,
    val newDocExistedBefore: Boolean,
    val restoreNewGuardianUids: List<String>,
    val restoreOldUpdate: Map<String, Any>,
    val restoreNewUpdate: Map<String, Any>
)

data class RepairPlan(
    val items: List<RepairPairPlanItem>,
    val totalEvidencePairs: Int,
    val stuckParentsCount: Int,
    val ambiguousCount: Int,
    val noEvidenceCount: Int,
    val alreadyRepairedCount: Int,
    val truncatedGuardianPairsCount: Int,
    val capExceededCount: Int
) {
    val readyToRepairItems: List<RepairPairPlanItem>
        get() = items.filter { it.disposition == RepairPairDisposition.READY_TO_REPAIR }

    val manualReviewItems: List<RepairPairPlanItem>
        get() = items.filter {
            it.disposition == RepairPairDisposition.AMBIGUOUS_MANUAL_REVIEW ||
                it.disposition == RepairPairDisposition.NO_EVIDENCE_MANUAL_REVIEW
        }

    /** Strictly PII-free summary safe for logs / diagnostics (NO names, mobiles, or UIDs). */
    fun toSafeLogSummary(): String =
        "evidence=$totalEvidencePairs ready=${readyToRepairItems.size} stuckParents=$stuckParentsCount " +
            "ambiguous=$ambiguousCount noEvidence=$noEvidenceCount alreadyRepaired=$alreadyRepairedCount " +
            "truncatedGuardians=$truncatedGuardianPairsCount capExceeded=$capExceededCount"
}

data class RepairApplyRowResult(
    val oldChildKey: String,
    val newChildKey: String,
    val screenDisplayName: String,
    val success: Boolean,
    val errorCode: String = "",
    val guardianUidsTruncated: Boolean = false
)

object PromotionParentRepairPlanner {
    const val MAX_REPAIR_PAIRS_PER_RUN: Int = 200

    fun buildRepairPlan(
        orgId: String,
        schoolId: String,
        schoolDisplayName: String,
        promotionRecords: List<PromotionRecord>,
        existingSummariesByChildKey: Map<String, ExistingChildSummarySnapshot>,
        newStudentMetaByDocId: Map<String, RepairStudentMeta> = emptyMap(),
        knownTransitionCreatedIds: Set<String> = emptySet(),
        nowMs: Long,
        maxPairsPerRun: Int = MAX_REPAIR_PAIRS_PER_RUN
    ): RepairPlan {
        val safeNowMs = nowMs.coerceAtLeast(1_577_836_800_000L)
        val effectiveCap = maxPairsPerRun.coerceIn(1, MAX_REPAIR_PAIRS_PER_RUN)

        // Filter strictly to this school's records
        val schoolPromotions = promotionRecords.filter { it.schoolId == schoolId }

        // Detect conflicting evidence mappings across all carry-eligible promotion records
        val carryRecords = schoolPromotions.filter {
            PromotionContinuityPlanner.shouldCarryDecision(it.decision) &&
                it.oldStudentDocId.isNotBlank() &&
                it.newStudentDocId.isNotBlank() &&
                it.oldStudentDocId.trim() != it.newStudentDocId.trim()
        }

        val targetsByOld = HashMap<String, MutableSet<String>>()
        val sourcesByNew = HashMap<String, MutableSet<String>>()
        for (rec in carryRecords) {
            val o = rec.oldStudentDocId.trim()
            val n = rec.newStudentDocId.trim()
            targetsByOld.getOrPut(o) { LinkedHashSet() }.add(n)
            sourcesByNew.getOrPut(n) { LinkedHashSet() }.add(o)
        }

        val items = mutableListOf<RepairPairPlanItem>()
        val seenPairs = HashSet<String>()
        val evidencedOldIds = HashSet<String>()
        val evidencedNewIds = HashSet<String>()

        var stuckParents = 0
        var ambiguousCount = 0
        var alreadyRepairedCount = 0
        var truncatedPairs = 0
        var capExceeded = 0
        var readyCount = 0

        for (rec in schoolPromotions) {
            val oldKey = rec.oldStudentDocId.trim()
            val newKey = rec.newStudentDocId.trim()
            if (oldKey.isEmpty()) continue
            evidencedOldIds.add(oldKey)
            if (newKey.isNotEmpty()) evidencedNewIds.add(newKey)

            val displayName = newStudentMetaByDocId[newKey]?.displayName
                ?.ifBlank { rec.studentName }
                ?: rec.studentName

            if (!PromotionContinuityPlanner.shouldCarryDecision(rec.decision)) {
                items.add(
                    RepairPairPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        decision = rec.decision,
                        disposition = RepairPairDisposition.SKIP_NON_CARRY,
                        studentRootId = "",
                        screenDisplayName = displayName,
                        carriedGuardianUids = emptyList(),
                        reasonCode = "non_carry_${rec.decision.wireValue.lowercase()}"
                    )
                )
                continue
            }

            if (newKey.isEmpty() || oldKey == newKey) continue
            if (!seenPairs.add("$oldKey->$newKey")) continue

            val oldSnap = existingSummariesByChildKey[oldKey]
            val newSnap = existingSummariesByChildKey[newKey]

            // Cross-org / cross-school defense
            if (oldSnap != null && (oldSnap.orgId != orgId || oldSnap.schoolId != schoolId)) {
                ambiguousCount++
                items.add(
                    RepairPairPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        decision = rec.decision,
                        disposition = RepairPairDisposition.AMBIGUOUS_MANUAL_REVIEW,
                        studentRootId = "",
                        screenDisplayName = displayName,
                        carriedGuardianUids = emptyList(),
                        reasonCode = "cross_school_mismatch"
                    )
                )
                continue
            }

            // Ambiguous check: conflicting old->new or multiple old->same new
            val hasConflict = (targetsByOld[oldKey]?.size ?: 0) > 1 ||
                (sourcesByNew[newKey]?.size ?: 0) > 1
            if (hasConflict) {
                ambiguousCount++
                items.add(
                    RepairPairPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        decision = rec.decision,
                        disposition = RepairPairDisposition.AMBIGUOUS_MANUAL_REVIEW,
                        studentRootId = "",
                        screenDisplayName = displayName,
                        carriedGuardianUids = emptyList(),
                        reasonCode = "conflicting_promotion_edges"
                    )
                )
                continue
            }

            // Already repaired cleanly (idempotency)
            if (oldSnap != null &&
                oldSnap.cleanGuardianUids.isEmpty() &&
                oldSnap.promotedToChildKey == newKey &&
                newSnap != null &&
                newSnap.promotedFromChildKey == oldKey &&
                newSnap.cleanGuardianUids.isNotEmpty()
            ) {
                alreadyRepairedCount++
                items.add(
                    RepairPairPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        decision = rec.decision,
                        disposition = RepairPairDisposition.SKIP_ALREADY_REPAIRED,
                        studentRootId = oldSnap.studentRootId.ifBlank { newSnap.studentRootId },
                        screenDisplayName = displayName,
                        carriedGuardianUids = newSnap.cleanGuardianUids,
                        reasonCode = "already_repaired"
                    )
                )
                continue
            }

            // Inspect raw distinct guardian UIDs on old doc (to flag >4 truncation honestly)
            val rawOldDistinct = oldSnap?.guardianUids
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it.length <= 128 }
                ?.distinct()
                .orEmpty()

            if (oldSnap == null || rawOldDistinct.isEmpty()) {
                items.add(
                    RepairPairPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        decision = rec.decision,
                        disposition = RepairPairDisposition.SKIP_NO_GUARDIANS,
                        studentRootId = "",
                        screenDisplayName = displayName,
                        carriedGuardianUids = emptyList(),
                        reasonCode = "no_guardians_on_old"
                    )
                )
                continue
            }

            // Conflict check if new doc already has DIFFERENT guardians pointing to a different old child
            if (newSnap != null &&
                newSnap.promotedFromChildKey.isNotBlank() &&
                newSnap.promotedFromChildKey != oldKey
            ) {
                ambiguousCount++
                items.add(
                    RepairPairPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        decision = rec.decision,
                        disposition = RepairPairDisposition.AMBIGUOUS_MANUAL_REVIEW,
                        studentRootId = "",
                        screenDisplayName = displayName,
                        carriedGuardianUids = emptyList(),
                        reasonCode = "new_doc_linked_to_other_source"
                    )
                )
                continue
            }

            stuckParents += rawOldDistinct.size

            val droppedCount = (rawOldDistinct.size - ChildSummaryContract.MAX_GUARDIANS_PER_CHILD).coerceAtLeast(0)
            val isTruncated = droppedCount > 0
            if (isTruncated) truncatedPairs++

            val carriedUids = rawOldDistinct.take(ChildSummaryContract.MAX_GUARDIANS_PER_CHILD)

            if (readyCount >= effectiveCap) {
                capExceeded++
                items.add(
                    RepairPairPlanItem(
                        oldChildKey = oldKey,
                        newChildKey = newKey,
                        decision = rec.decision,
                        disposition = RepairPairDisposition.SKIP_CAP_EXCEEDED,
                        studentRootId = PromotionContinuityPlanner.resolveStudentRootId(oldSnap.studentRootId, oldKey),
                        screenDisplayName = displayName,
                        carriedGuardianUids = carriedUids,
                        guardianUidsTruncated = isTruncated,
                        droppedGuardianCount = droppedCount,
                        reasonCode = "cap_200_exceeded"
                    )
                )
                continue
            }

            val rootId = PromotionContinuityPlanner.resolveStudentRootId(
                existingOldRootId = oldSnap.studentRootId,
                oldChildKey = oldKey
            )
            val meta = newStudentMetaByDocId[newKey]
            val inputRow = PromotionContinuityInputRow(
                oldChildKey = oldKey,
                newChildKey = newKey,
                decision = rec.decision,
                toClassName = meta?.className.orEmpty().ifBlank { rec.toClassName },
                toSection = meta?.section.orEmpty().ifBlank { rec.toSection },
                toRollNo = meta?.rollNo ?: rec.toRollNo,
                childName = displayName,
                schoolDisplayName = schoolDisplayName
            )

            // Reuse exact D6-1c P0 payload builder
            val newPayload = PromotionContinuityPlanner.buildCarriedChildSummaryPayload(
                orgId = orgId,
                schoolId = schoolId,
                oldSnap = oldSnap,
                newChildKey = newKey,
                studentRootId = rootId,
                carriedGuardianUids = carriedUids,
                row = inputRow,
                nowMs = safeNowMs
            )

            // Exact D6-1c P1 detach payload
            val oldDetach = linkedMapOf<String, Any>(
                "guardianUids" to emptyList<String>(),
                "promotedToChildKey" to newKey.take(PromotionContinuityPlanner.MAX_KEY_CHARS),
                "updatedAtMs" to safeNowMs
            ).apply {
                if (oldSnap.studentRootId.isBlank()) {
                    put("studentRootId", rootId)
                }
            }

            val undoEntry = RepairUndoEntry(
                oldChildKey = oldKey,
                newChildKey = newKey,
                restoreOldGuardianUids = rawOldDistinct.take(ChildSummaryContract.MAX_GUARDIANS_PER_CHILD),
                previousOldPromotedToChildKey = oldSnap.promotedToChildKey,
                newDocExistedBefore = newSnap != null,
                restoreNewGuardianUids = newSnap?.cleanGuardianUids.orEmpty(),
                restoreOldUpdate = linkedMapOf<String, Any>(
                    "guardianUids" to rawOldDistinct.take(ChildSummaryContract.MAX_GUARDIANS_PER_CHILD),
                    "promotedToChildKey" to oldSnap.promotedToChildKey,
                    "updatedAtMs" to safeNowMs
                ),
                restoreNewUpdate = linkedMapOf<String, Any>(
                    "guardianUids" to (newSnap?.cleanGuardianUids ?: emptyList()),
                    "updatedAtMs" to safeNowMs
                )
            )

            readyCount++
            items.add(
                RepairPairPlanItem(
                    oldChildKey = oldKey,
                    newChildKey = newKey,
                    decision = rec.decision,
                    disposition = RepairPairDisposition.READY_TO_REPAIR,
                    studentRootId = rootId,
                    screenDisplayName = displayName,
                    carriedGuardianUids = carriedUids,
                    guardianUidsTruncated = isTruncated,
                    droppedGuardianCount = droppedCount,
                    newSummaryPayload = newPayload,
                    oldDetachUpdate = oldDetach,
                    undoEntry = undoEntry,
                    reasonCode = if (isTruncated) "ready_truncated_to_4" else "ready"
                )
            )
        }

        // Surface students listed in knownTransitionCreatedIds that have NO promotionRecord evidence
        var noEvidenceCount = 0
        for (rawCreated in knownTransitionCreatedIds) {
            val createdId = rawCreated.trim()
            if (createdId.isEmpty() || createdId in evidencedNewIds || createdId in evidencedOldIds) continue
            noEvidenceCount++
            val meta = newStudentMetaByDocId[createdId]
            items.add(
                RepairPairPlanItem(
                    oldChildKey = "",
                    newChildKey = createdId,
                    decision = null,
                    disposition = RepairPairDisposition.NO_EVIDENCE_MANUAL_REVIEW,
                    studentRootId = "",
                    screenDisplayName = meta?.displayName.orEmpty().ifBlank { createdId },
                    carriedGuardianUids = emptyList(),
                    reasonCode = "no_promotion_record_evidence"
                )
            )
        }

        return RepairPlan(
            items = items,
            totalEvidencePairs = seenPairs.size,
            stuckParentsCount = stuckParents,
            ambiguousCount = ambiguousCount,
            noEvidenceCount = noEvidenceCount,
            alreadyRepairedCount = alreadyRepairedCount,
            truncatedGuardianPairsCount = truncatedPairs,
            capExceededCount = capExceeded
        )
    }

    /** Builds a PII-free log line for one completed repair run. */
    fun buildSafeRunLogSummary(
        results: List<RepairApplyRowResult>
    ): String {
        val ok = results.count { it.success }
        val failed = results.size - ok
        val truncated = results.count { it.guardianUidsTruncated }
        return "repairRun total=${results.size} ok=$ok failed=$failed truncated=$truncated"
    }
}
