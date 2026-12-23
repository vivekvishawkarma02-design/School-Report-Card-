package com.example.domain

import com.example.data.StudentEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * TASK D6-3 — Pure Kotlin domain planner for printable class/section Parent App link-code slips.
 *
 * Security & privacy invariants:
 * - Zero Android / Firebase imports (pure JVM-testable).
 * - Gated strictly by [ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode].
 * - [ParentInviteSlipItem] holds ONLY the minimal fields printed on a single child's slip:
 *   child name, class/section, school name & address (from settings), school code display,
 *   4-4 formatted child link code, expiry date (IST), and usage-limit count.
 *   NO fees, NO marks, NO roll/admission numbers, NO phone numbers, NO other child/guardian info.
 * - Reuses any existing valid (non-revoked, unexpired, `usesLeft > 0`) link code for a child
 *   instead of creating duplicate `parentLinkCodes` documents.
 * - Caps a single batch generation run to [MAX_SLIPS_PER_BATCH] students (1 class/section at a time)
 *   so sequential `createLinkCode` calls stay fast and predictable.
 */
data class ParentInviteSlipItem(
    val childName: String,
    val classSection: String,
    val schoolName: String,
    val schoolAddress: String,
    val schoolCodeDisplay: String,
    val childCodeDisplay: String,
    val expiresAtMs: Long,
    val expiryDateIst: String,
    val usesLeft: Int,
    val maxUses: Int,
    val reusedExistingCode: Boolean
)

data class ParentInviteSlipCandidate(
    val student: StudentEntity,
    val childKey: String,
    val classSection: String,
    val existingUsableCode: ParentLinkCodeRecord?
) {
    val willReuseExistingCode: Boolean get() = existingUsableCode != null
}

data class ParentInviteSlipFailure(
    val childName: String,
    val reasonHi: String,
    val reasonEn: String
)

data class ParentInviteSlipBatchSummary(
    val newlyIssuedCount: Int,
    val reusedCount: Int,
    val skippedAlreadyLinkedCount: Int = 0,
    val skippedUnsyncedCount: Int = 0,
    val deferredOverCapCount: Int = 0,
    val failures: List<ParentInviteSlipFailure> = emptyList()
)

sealed interface ParentInviteSlipPlanResult {
    data class Denied(
        val reasonHi: String = "इस भूमिका को अभिभावक लिंक पर्चियाँ बनाने की अनुमति नहीं है।",
        val reasonEn: String = "Your role is not allowed to generate parent link slips."
    ) : ParentInviteSlipPlanResult

    data class FlagDisabled(
        val reasonHi: String = "अभिभावक लिंक पर्चियाँ सुविधा अभी बंद है।",
        val reasonEn: String = "Printable parent link slips feature is currently disabled."
    ) : ParentInviteSlipPlanResult

    data class Ready(
        val classSectionLabel: String,
        val schoolName: String,
        val schoolAddress: String,
        val schoolCodeDisplay: String,
        val legacyLongSchoolCodeWarning: Boolean,
        val totalActiveStudentsInSelection: Int,
        val alreadyLinkedCount: Int,
        val skippedUnsyncedCount: Int,
        val totalUnlinkedCount: Int,
        val candidatesToProcess: List<ParentInviteSlipCandidate>,
        val deferredOverCapCount: Int,
        val reuseCount: Int,
        val newCodeCount: Int,
        val maxUsesForNewCodes: Int
    ) : ParentInviteSlipPlanResult
}

object ParentInviteSlipPlanner {
    const val MAX_SLIPS_PER_BATCH: Int = 200
    const val LEGACY_LONG_CODE_WARN_THRESHOLD: Int = 20
    const val DEFAULT_MAX_USES_PER_SLIP: Int = ParentLinkCodeEngine.MAX_USES_PER_CODE

    private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val IST_EXPIRY_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

    fun formatSchoolCodeForSlip(rawOrgCode: String, aliasCode: String = ""): String =
        OrgCodeAliasPlanner.effectiveDisplayCode(rawOrgCode, aliasCode)

    fun isLegacyLongSchoolCode(rawOrgCode: String, aliasCode: String = ""): Boolean =
        OrgCodeAliasPlanner.shouldWarnLegacyLongCode(rawOrgCode, aliasCode)

    /**
     * Formats an alphanumeric child link code in 4-4 groups (`XXXX XXXX`) for easy reading/typing.
     * Strips any `<orgId>~` prefix if accidentally supplied.
     */
    fun formatChildCode4x4(rawCode: String): String {
        val trimmed = rawCode.trim()
        val codeOnly = trimmed.substringAfterLast(ParentLinkCodeEngine.LINK_TOKEN_SEPARATOR, trimmed)
            .replace(" ", "")
            .replace("-", "")
            .uppercase(Locale.US)
        return when {
            codeOnly.length <= 4 -> codeOnly
            codeOnly.length <= 8 -> "${codeOnly.substring(0, 4)} ${codeOnly.substring(4)}"
            else -> codeOnly.chunked(4).joinToString(" ")
        }
    }

    fun formatExpiryDateIst(expiresAtMs: Long): String {
        if (expiresAtMs <= 0L) return ""
        return Instant.ofEpochMilli(expiresAtMs).atZone(IST_ZONE).format(IST_EXPIRY_FMT)
    }

    fun formatClassSection(className: String, section: String): String {
        val cls = className.trim()
        val sec = section.trim().uppercase(Locale.US)
        return when {
            cls.isEmpty() && sec.isEmpty() -> ""
            sec.isEmpty() -> cls
            cls.isEmpty() -> sec
            else -> "$cls-$sec"
        }
    }

    fun isStudentUnlinked(linkState: ChildParentLinkState?): Boolean {
        if (linkState == null) return true
        return !linkState.summaryExists || linkState.guardianUids.isEmpty()
    }

    /**
     * Returns the first usable existing link code (non-revoked, unexpired, `usesLeft > 0`),
     * preferring the code with the latest expiry and most remaining uses.
     */
    fun selectReusableCode(
        linkState: ChildParentLinkState?,
        nowMs: Long
    ): ParentLinkCodeRecord? {
        if (linkState == null) return null
        return linkState.activeCodes
            .filter { it.isUsable(nowMs) }
            .sortedWith(compareByDescending<ParentLinkCodeRecord> { it.expiresAtMs }.thenByDescending { it.usesLeft })
            .firstOrNull()
    }

    fun buildSlipItem(
        childName: String,
        classSection: String,
        schoolName: String,
        schoolAddress: String,
        schoolCodeDisplay: String,
        record: ParentLinkCodeRecord,
        reusedExistingCode: Boolean
    ): ParentInviteSlipItem {
        val safeUsesLeft = record.usesLeft.coerceIn(0, ParentLinkCodeEngine.MAX_USES_PER_CODE)
        val safeMaxUses = record.maxUses.coerceIn(1, ParentLinkCodeEngine.MAX_USES_PER_CODE)
        return ParentInviteSlipItem(
            childName = childName.trim(),
            classSection = classSection.trim(),
            schoolName = schoolName.trim(),
            schoolAddress = schoolAddress.trim(),
            schoolCodeDisplay = schoolCodeDisplay.trim(),
            childCodeDisplay = formatChildCode4x4(record.code),
            expiresAtMs = record.expiresAtMs,
            expiryDateIst = formatExpiryDateIst(record.expiresAtMs),
            usesLeft = safeUsesLeft,
            maxUses = safeMaxUses,
            reusedExistingCode = reusedExistingCode
        )
    }

    fun buildPlan(
        featureEnabled: Boolean,
        accessProfile: MemberAccessProfile?,
        schoolDocId: String,
        activeSession: String,
        selectedClassName: String,
        selectedSection: String,
        allSchoolStudents: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        certificates: List<SchoolCertificateRecord>,
        childLinkStatesByKey: Map<String, ChildParentLinkState>,
        orgCode: String,
        schoolDisplayName: String,
        schoolAddress: String,
        nowMs: Long,
        maxSlipsPerBatch: Int = MAX_SLIPS_PER_BATCH,
        maxUsesForNewCodes: Int = DEFAULT_MAX_USES_PER_SLIP,
        aliasCode: String = ""
    ): ParentInviteSlipPlanResult {
        if (!featureEnabled) return ParentInviteSlipPlanResult.FlagDisabled()
        if (!ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(accessProfile, schoolDocId)) {
            return ParentInviteSlipPlanResult.Denied()
        }

        val safeCap = maxSlipsPerBatch.coerceIn(1, MAX_SLIPS_PER_BATCH)
        val safeMaxUses = maxUsesForNewCodes.coerceIn(1, ParentLinkCodeEngine.MAX_USES_PER_CODE)
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(certificates)
        val cleanSession = activeSession.trim()
        val cleanClass = selectedClassName.trim()
        val cleanSection = selectedSection.trim()

        val matchingActiveStudents = allSchoolStudents.filter { st ->
            if (cleanSession.isNotEmpty() && !st.session.trim().equals(cleanSession, ignoreCase = true)) {
                return@filter false
            }
            if (cleanClass.isNotEmpty() && !st.className.trim().equals(cleanClass, ignoreCase = true)) {
                return@filter false
            }
            if (cleanSection.isNotEmpty() && !st.section.trim().equals(cleanSection, ignoreCase = true)) {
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
            compareBy<StudentEntity> { it.className.trim().lowercase(Locale.US) }
                .thenBy { it.section.trim().lowercase(Locale.US) }
                .thenBy { it.name.trim().lowercase(Locale.US) }
                .thenBy { it.id }
        )

        var alreadyLinkedCount = 0
        var skippedUnsyncedCount = 0
        val unlinkedCandidates = ArrayList<ParentInviteSlipCandidate>()

        for (student in matchingActiveStudents) {
            val childKey = studentDocIdByLongId[student.id].orEmpty().trim()
            if (childKey.isEmpty()) {
                skippedUnsyncedCount++
                continue
            }
            val state = childLinkStatesByKey[childKey]
            if (!isStudentUnlinked(state)) {
                alreadyLinkedCount++
                continue
            }
            val reusable = selectReusableCode(state, nowMs)
            unlinkedCandidates.add(
                ParentInviteSlipCandidate(
                    student = student,
                    childKey = childKey,
                    classSection = formatClassSection(student.className, student.section),
                    existingUsableCode = reusable
                )
            )
        }

        val cappedCandidates = unlinkedCandidates.take(safeCap)
        val deferred = (unlinkedCandidates.size - cappedCandidates.size).coerceAtLeast(0)
        val reuseCount = cappedCandidates.count { it.willReuseExistingCode }
        val newCodeCount = cappedCandidates.size - reuseCount

        return ParentInviteSlipPlanResult.Ready(
            classSectionLabel = formatClassSection(cleanClass, cleanSection),
            schoolName = schoolDisplayName.trim(),
            schoolAddress = schoolAddress.trim(),
            schoolCodeDisplay = formatSchoolCodeForSlip(orgCode, aliasCode),
            legacyLongSchoolCodeWarning = isLegacyLongSchoolCode(orgCode, aliasCode),
            totalActiveStudentsInSelection = matchingActiveStudents.size,
            alreadyLinkedCount = alreadyLinkedCount,
            skippedUnsyncedCount = skippedUnsyncedCount,
            totalUnlinkedCount = unlinkedCandidates.size,
            candidatesToProcess = cappedCandidates,
            deferredOverCapCount = deferred,
            reuseCount = reuseCount,
            newCodeCount = newCodeCount,
            maxUsesForNewCodes = safeMaxUses
        )
    }

    /**
     * Extracts class names that have at least one active student in [activeSession].
     */
    fun availableClassNames(
        allSchoolStudents: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        certificates: List<SchoolCertificateRecord>,
        schoolDocId: String,
        activeSession: String
    ): List<String> {
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(certificates)
        val cleanSession = activeSession.trim()
        return allSchoolStudents
            .filter { st ->
                val matchesSession = cleanSession.isEmpty() ||
                    st.session.trim().equals(cleanSession, ignoreCase = true)
                matchesSession && StudentLifecycle.isActive(
                    student = st,
                    studentDocId = studentDocIdByLongId[st.id].orEmpty(),
                    tcIndex = tcIndex,
                    schoolDocId = schoolDocId
                )
            }
            .map { it.className.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(compareBy<String> { extractNumericPrefix(it) }.thenBy { it.lowercase(Locale.US) })
    }

    fun availableSections(
        allSchoolStudents: List<StudentEntity>,
        studentDocIdByLongId: Map<Long, String>,
        certificates: List<SchoolCertificateRecord>,
        schoolDocId: String,
        activeSession: String,
        className: String
    ): List<String> {
        val tcIndex = StudentLifecycle.buildTcIssuedIndex(certificates)
        val cleanSession = activeSession.trim()
        val cleanClass = className.trim()
        return allSchoolStudents
            .filter { st ->
                val matchesSession = cleanSession.isEmpty() ||
                    st.session.trim().equals(cleanSession, ignoreCase = true)
                val matchesClass = cleanClass.isEmpty() ||
                    st.className.trim().equals(cleanClass, ignoreCase = true)
                matchesSession && matchesClass && StudentLifecycle.isActive(
                    student = st,
                    studentDocId = studentDocIdByLongId[st.id].orEmpty(),
                    tcIndex = tcIndex,
                    schoolDocId = schoolDocId
                )
            }
            .map { it.section.trim().uppercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    private fun extractNumericPrefix(label: String): Int {
        val digits = label.takeWhile { it.isDigit() }
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }
}
