package com.example.domain

/**
 * TASK D6-2 — Cycle-safe, school-scoped student lineage resolver.
 *
 * Used for read-side continuity (e.g. Library open books & pending fines — Q9)
 * without duplicating records across session-promoted `studentDocId`s.
 */
object StudentLineageHelper {

    /**
     * Returns all `studentDocId`s belonging to the same student across sessions within [schoolId].
     * Always contains [studentDocId] (trimmed) when non-blank.
     *
     * Resolution rules:
     * 1. Strictly scoped to `record.schoolId == schoolId`.
     * 2. Follows carry-forward edges (`oldStudentDocId <-> newStudentDocId`) in [promotionRecords]
     *    only for decisions where [PromotionContinuityPlanner.shouldCarryDecision] is true.
     * 3. Also links IDs sharing the same non-blank `studentRootId` inside [studentRootIdByChildKey]
     *    (when supplied by the caller).
     * 4. Cycle-safe via BFS visited set.
     */
    fun resolveLineageIds(
        schoolId: String,
        studentDocId: String,
        promotionRecords: List<PromotionRecord>,
        studentRootIdByChildKey: Map<String, String> = emptyMap()
    ): Set<String> {
        val target = studentDocId.trim()
        if (target.isEmpty()) return emptySet()
        if (schoolId.isBlank()) return linkedSetOf(target)

        val adjacency = HashMap<String, MutableSet<String>>()
        for (rec in promotionRecords) {
            if (rec.schoolId != schoolId) continue
            if (!PromotionContinuityPlanner.shouldCarryDecision(rec.decision)) continue
            val oldId = rec.oldStudentDocId.trim()
            val newId = rec.newStudentDocId.trim()
            if (oldId.isEmpty() || newId.isEmpty() || oldId == newId) continue
            adjacency.getOrPut(oldId) { LinkedHashSet() }.add(newId)
            adjacency.getOrPut(newId) { LinkedHashSet() }.add(oldId)
        }

        val idsByRoot = HashMap<String, MutableSet<String>>()
        for ((rawKey, rawRoot) in studentRootIdByChildKey) {
            val key = rawKey.trim()
            val root = rawRoot.trim()
            if (key.isEmpty() || root.isEmpty()) continue
            idsByRoot.getOrPut(root) { LinkedHashSet() }.add(key)
        }

        val visited = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        visited.add(target)
        queue.addLast(target)

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            adjacency[current]?.forEach { next ->
                if (visited.add(next)) {
                    queue.addLast(next)
                }
            }
            val root = studentRootIdByChildKey[current]?.trim().orEmpty()
            if (root.isNotEmpty()) {
                idsByRoot[root]?.forEach { sibling ->
                    if (visited.add(sibling)) {
                        queue.addLast(sibling)
                    }
                }
            }
        }
        return visited
    }

    /**
     * Resolves lineage IDs for multiple target `studentDocId`s in a single pass over [promotionRecords].
     */
    fun resolveLineageMap(
        schoolId: String,
        targetStudentDocIds: Collection<String>,
        promotionRecords: List<PromotionRecord>,
        studentRootIdByChildKey: Map<String, String> = emptyMap()
    ): Map<String, Set<String>> {
        if (targetStudentDocIds.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, Set<String>>()
        for (rawId in targetStudentDocIds) {
            val id = rawId.trim()
            if (id.isEmpty() || id in out) continue
            val lineage = resolveLineageIds(
                schoolId = schoolId,
                studentDocId = id,
                promotionRecords = promotionRecords,
                studentRootIdByChildKey = studentRootIdByChildKey
            )
            // Share the resolved set across every member we encounter to avoid redundant BFS
            for (memberId in lineage) {
                if (memberId !in out) {
                    out[memberId] = lineage
                }
            }
        }
        return out
    }
}
