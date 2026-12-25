package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

/**
 * Pure Kotlin domain planner for the school-wide Parent Adoption Hub (Main app).
 *
 * Design invariants:
 * - Zero Android / Firebase imports (pure JVM-testable).
 * - Zero duplicated link-code / PDF / slip generation logic: reuses [ParentInviteSlipPlanner]
 *   and [StudentLifecycle] helpers directly.
 * - Role gating strictly reuses [ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode].
 * - Distinguishes verified [UNLINKED] students from [UNVERIFIED] (not yet fetched in this session)
 *   and [UNSYNCED] (no Firestore doc ID yet), so adoption counts stay honest.
 */
enum class ParentAdoptionLinkStatus {
    LINKED,
    UNLINKED,
    UNVERIFIED,
    UNSYNCED
}

data class ParentAdoptionStudentRow(
    val studentId: Long,
    val studentName: String,
    val childKey: String,
    val className: String,
    val section: String,
    val classSection: String,
    val status: ParentAdoptionLinkStatus,
    val guardianCount: Int,
    val hasUsableCode: Boolean
)

data class ParentAdoptionClassSummary(
    val classSection: String,
    val className: String,
    val section: String,
    val totalStudents: Int,
    val linkedCount: Int,
    val unlinkedCount: Int,
    val unverifiedCount: Int,
    val unsyncedCount: Int,
    val adoptionPercent: Int
)

data class ParentAdoptionSummary(
    val totalStudents: Int,
    val linkedCount: Int,
    val unlinkedCount: Int,
    val unverifiedCount: Int,
    val unsyncedCount: Int,
    val adoptionPercent: Int,
    val byClassSection: List<ParentAdoptionClassSummary>,
    val rows: List<ParentAdoptionStudentRow>
)

object ParentAdoptionHubPlanner {
    const val MAX_REFRESH_BATCH: Int = ParentInviteSlipPlanner.MAX_SLIPS_PER_BATCH

    fun shouldShowEntry(
        flagEnabled: Boolean,
        accessProfile: MemberAccessProfile?,
        schoolDocId: String
    ): Boolean = flagEnabled &&
        ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(accessProfile, schoolDocId)

    /** Standard half-up rounded integer percentage; returns 0 when [totalStudents] <= 0. */
    fun computeAdoptionPercent(linkedCount: Int, totalStudents: Int): Int {
        if (totalStudents <= 0) return 0
        val safeLinked = linkedCount.coerceIn(0, totalStudents)
        return ((safeLinked * 100L + totalStudents / 2L) / totalStudents).toInt().coerceIn(0, 100)
    }

    fun computeSummary(
        allSchoolStudents: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        certificates: List<SchoolCertificateRecord>,
        childLinkStatesByKey: Map<String, ChildParentLinkState>,
        schoolDocId: String,
        activeSession: String,
        nowMs: Long
    ): ParentAdoptionSummary {
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(certificates)
        val cleanSession = activeSession.trim()

        val activeStudents = allSchoolStudents.filter { st ->
            if (cleanSession.isNotEmpty() && !st.session.trim().equals(cleanSession, ignoreCase = true)) {
                return@filter false
            }
            val childKey = studentDocIdByLongId[st.id].orEmpty().trim()
            StudentLifecycle.isActive(
                student = st,
                studentDocId = childKey,
                tcIndex = tcIndex,
                schoolDocId = schoolDocId
            )
        }.sortedWith(
            compareBy<StudentEntity> { extractNumericPrefix(it.className.trim()) }
                .thenBy { it.className.trim().lowercase(Locale.US) }
                .thenBy { it.section.trim().lowercase(Locale.US) }
                .thenBy { it.name.trim().lowercase(Locale.US) }
                .thenBy { it.id }
        )

        var linkedCount = 0
        var unlinkedCount = 0
        var unverifiedCount = 0
        var unsyncedCount = 0

        val rows = ArrayList<ParentAdoptionStudentRow>(activeStudents.size)
        for (st in activeStudents) {
            val childKey = studentDocIdByLongId[st.id].orEmpty().trim()
            val classSection = ParentInviteSlipPlanner.formatClassSection(st.className, st.section)
            val status: ParentAdoptionLinkStatus
            val guardianCount: Int
            val hasUsableCode: Boolean

            when {
                childKey.isEmpty() -> {
                    status = ParentAdoptionLinkStatus.UNSYNCED
                    guardianCount = 0
                    hasUsableCode = false
                    unsyncedCount++
                }
                !childLinkStatesByKey.containsKey(childKey) -> {
                    status = ParentAdoptionLinkStatus.UNVERIFIED
                    guardianCount = 0
                    hasUsableCode = false
                    unverifiedCount++
                }
                else -> {
                    val state = childLinkStatesByKey[childKey]
                    if (ParentInviteSlipPlanner.isStudentUnlinked(state)) {
                        status = ParentAdoptionLinkStatus.UNLINKED
                        guardianCount = 0
                        hasUsableCode = ParentInviteSlipPlanner.selectReusableCode(state, nowMs) != null
                        unlinkedCount++
                    } else {
                        status = ParentAdoptionLinkStatus.LINKED
                        guardianCount = state?.guardianUids?.size ?: 0
                        hasUsableCode = ParentInviteSlipPlanner.selectReusableCode(state, nowMs) != null
                        linkedCount++
                    }
                }
            }

            rows.add(
                ParentAdoptionStudentRow(
                    studentId = st.id,
                    studentName = st.name.trim(),
                    childKey = childKey,
                    className = st.className.trim(),
                    section = st.section.trim().uppercase(Locale.US),
                    classSection = classSection,
                    status = status,
                    guardianCount = guardianCount,
                    hasUsableCode = hasUsableCode
                )
            )
        }

        val byClassSection = rows
            .groupBy { it.classSection.ifBlank { "—" } }
            .entries
            .map { (label, groupRows) ->
                val sample = groupRows.first()
                val clsLinked = groupRows.count { it.status == ParentAdoptionLinkStatus.LINKED }
                val clsUnlinked = groupRows.count { it.status == ParentAdoptionLinkStatus.UNLINKED }
                val clsUnverified = groupRows.count { it.status == ParentAdoptionLinkStatus.UNVERIFIED }
                val clsUnsynced = groupRows.count { it.status == ParentAdoptionLinkStatus.UNSYNCED }
                val clsTotal = groupRows.size
                ParentAdoptionClassSummary(
                    classSection = label,
                    className = sample.className,
                    section = sample.section,
                    totalStudents = clsTotal,
                    linkedCount = clsLinked,
                    unlinkedCount = clsUnlinked,
                    unverifiedCount = clsUnverified,
                    unsyncedCount = clsUnsynced,
                    adoptionPercent = computeAdoptionPercent(clsLinked, clsTotal)
                )
            }
            .sortedWith(
                compareBy<ParentAdoptionClassSummary> { extractNumericPrefix(it.className) }
                    .thenBy { it.className.lowercase(Locale.US) }
                    .thenBy { it.section.lowercase(Locale.US) }
                    .thenBy { it.classSection.lowercase(Locale.US) }
            )

        return ParentAdoptionSummary(
            totalStudents = rows.size,
            linkedCount = linkedCount,
            unlinkedCount = unlinkedCount,
            unverifiedCount = unverifiedCount,
            unsyncedCount = unsyncedCount,
            adoptionPercent = computeAdoptionPercent(linkedCount, rows.size),
            byClassSection = byClassSection,
            rows = rows
        )
    }

    fun filterRows(
        rows: List<ParentAdoptionStudentRow>,
        onlyUnlinked: Boolean,
        selectedClassSection: String = ""
    ): List<ParentAdoptionStudentRow> {
        val cleanClassSection = selectedClassSection.trim()
        return rows.filter { row ->
            val matchesClass = cleanClassSection.isEmpty() ||
                row.classSection.ifBlank { "—" }.equals(cleanClassSection, ignoreCase = true)
            val matchesLinkFilter = !onlyUnlinked || row.status == ParentAdoptionLinkStatus.UNLINKED
            matchesClass && matchesLinkFilter
        }
    }

    /**
     * Returns up to [maxCount] synced `childKey`s to refresh on demand via the existing
     * `parentLinkRepo.fetchChildLinkState(...)` API. Prioritizes unverified rows first so
     * repeat refreshes converge toward full school coverage without duplicate fetches.
     */
    fun selectKeysToVerify(
        rows: List<ParentAdoptionStudentRow>,
        selectedClassSection: String = "",
        forceAllInSelection: Boolean = false,
        maxCount: Int = MAX_REFRESH_BATCH
    ): List<String> {
        val cleanClass = selectedClassSection.trim()
        val scoped = rows.filter { row ->
            row.childKey.isNotEmpty() && (
                cleanClass.isEmpty() ||
                    row.classSection.ifBlank { "—" }.equals(cleanClass, ignoreCase = true)
                )
        }
        val candidates = if (forceAllInSelection) {
            scoped
        } else {
            scoped.filter { it.status == ParentAdoptionLinkStatus.UNVERIFIED }
                .ifEmpty { scoped }
        }
        return candidates
            .map { it.childKey }
            .distinct()
            .take(maxCount.coerceIn(1, MAX_REFRESH_BATCH))
    }

    private fun extractNumericPrefix(label: String): Int {
        val digits = label.takeWhile { it.isDigit() }
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }
}
