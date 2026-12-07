package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

/**
 * Single canonical source of truth for student lifecycle state across the entire app.
 *
 * Every screen, engine, repository, report, plan counter, attendance sheet, fee account,
 * transport route, marksheet, and picker MUST delegate student active/left/archived/TC/bonafide
 * checks here — never hand-write status comparisons elsewhere.
 *
 * Definition of ACTIVE in a session:
 * - student belongs to the requested session (when checking session-scoped activity)
 * - status is [STATUS_ACTIVE] (not [STATUS_LEFT], not [STATUS_ARCHIVED])
 * - student has no issued, non-cancelled Transfer Certificate (TC)
 *
 * Note: Issuing a Bonafide certificate NEVER changes a student's active status.
 */
object StudentLifecycle {
    const val STATUS_ACTIVE = "ACTIVE"
    const val STATUS_LEFT = "LEFT"
    const val STATUS_ARCHIVED = "ARCHIVED"

    const val EVENT_LEFT = "LEFT"
    const val EVENT_TC_CANCELLED = "TC_CANCELLED"
    const val EVENT_READMITTED = "READMITTED"

    private val AADHAAR_PATTERN = Regex("\\b\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}\\b")
    private val PAN_PATTERN = Regex("\\b[A-Za-z]{5}\\d{4}[A-Za-z]\\b")
    private val MONTH_NAMES_SHORT = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    data class TcIssueMarker(
        val tcNumber: String,
        val issueDateIso: String,
        val certId: String = ""
    )

    data class BonafideIssueMarker(
        val certificateNumber: String,
        val issueDateIso: String,
        val session: String,
        val certId: String = ""
    )

    data class TransportHistorySnapshot(
        val routeId: String = "",
        val routeName: String = "",
        val stopId: String = "",
        val stopName: String = "",
        val tripType: String = "BOTH_WAYS",
        val startMonth: String = "",
        val endMonth: String = "",
        val monthlyAmount: Int = 0,
        val priorMonthlyAmount: Int = 0,
        val effectiveFromMonth: String = "",
        val capturedDateIso: String = ""
    ) {
        val hasRouteOrFare: Boolean
            get() = routeId.isNotBlank() || routeName.isNotBlank() || stopName.isNotBlank() || monthlyAmount > 0

        fun monthRangeLabel(): String {
            val start = startMonth.trim().uppercase(Locale.US).ifBlank { "APR" }
            val end = endMonth.trim().uppercase(Locale.US).ifBlank { "MAR" }
            return "$start–$end"
        }

        fun toStorageString(): String {
            return listOf(
                "rId=${escapeField(routeId)}",
                "rName=${escapeField(routeName)}",
                "sId=${escapeField(stopId)}",
                "sName=${escapeField(stopName)}",
                "trip=${escapeField(tripType)}",
                "start=${escapeField(startMonth)}",
                "end=${escapeField(endMonth)}",
                "amt=$monthlyAmount",
                "prior=$priorMonthlyAmount",
                "eff=${escapeField(effectiveFromMonth)}",
                "date=${escapeField(capturedDateIso)}"
            ).joinToString("|")
        }

        companion object {
            fun fromStudent(
                student: StudentEntity,
                endMonthCode: String,
                capturedDateIso: String
            ): TransportHistorySnapshot? {
                val hadTransport = student.usesTransport ||
                    student.transportRouteId.isNotBlank() ||
                    student.transportRouteName.isNotBlank() ||
                    student.transportMonthlyAmount > 0
                if (!hadTransport) return null
                return TransportHistorySnapshot(
                    routeId = student.transportRouteId.trim(),
                    routeName = student.transportRouteName.trim(),
                    stopId = student.transportStopId.trim(),
                    stopName = student.transportStopName.trim(),
                    tripType = student.transportTripType.trim().ifBlank { "BOTH_WAYS" },
                    startMonth = student.transportStartMonth.trim().uppercase(Locale.US),
                    endMonth = endMonthCode.trim().uppercase(Locale.US),
                    monthlyAmount = student.transportMonthlyAmount.coerceAtLeast(0),
                    priorMonthlyAmount = student.transportPriorMonthlyAmount.coerceAtLeast(0),
                    effectiveFromMonth = student.transportFeeEffectiveFromMonth.trim().uppercase(Locale.US),
                    capturedDateIso = capturedDateIso.trim()
                )
            }

            fun fromStorageString(raw: String?): TransportHistorySnapshot? {
                val clean = raw?.trim().orEmpty()
                if (clean.isBlank()) return null
                val kv = parseKeyValueRecord(clean)
                if (kv.isEmpty()) return null
                return TransportHistorySnapshot(
                    routeId = kv["rId"].orEmpty(),
                    routeName = kv["rName"].orEmpty(),
                    stopId = kv["sId"].orEmpty(),
                    stopName = kv["sName"].orEmpty(),
                    tripType = kv["trip"].orEmpty().ifBlank { "BOTH_WAYS" },
                    startMonth = kv["start"].orEmpty(),
                    endMonth = kv["end"].orEmpty(),
                    monthlyAmount = kv["amt"]?.toIntOrNull() ?: 0,
                    priorMonthlyAmount = kv["prior"]?.toIntOrNull() ?: 0,
                    effectiveFromMonth = kv["eff"].orEmpty(),
                    capturedDateIso = kv["date"].orEmpty()
                )
            }
        }
    }

    data class LeavingHistoryEntry(
        val eventType: String,
        val dateIso: String,
        val reason: String,
        val tcNumber: String = "",
        val actorUid: String = "",
        val actorName: String = "",
        val timestampMs: Long = 0L,
        val targetSession: String = "",
        val targetClassName: String = ""
    ) {
        fun toStorageRecord(): String = listOf(
            "ev=${escapeField(eventType)}",
            "dt=${escapeField(dateIso)}",
            "rsn=${escapeField(scrubSensitiveIdNumbers(reason).take(160))}",
            "tc=${escapeField(tcNumber)}",
            "uid=${escapeField(actorUid)}",
            "by=${escapeField(actorName.take(60))}",
            "ts=$timestampMs",
            "ses=${escapeField(targetSession)}",
            "cls=${escapeField(targetClassName)}"
        ).joinToString("|")

        companion object {
            fun fromStorageRecord(raw: String): LeavingHistoryEntry? {
                val kv = parseKeyValueRecord(raw)
                val ev = kv["ev"].orEmpty()
                if (ev.isBlank()) return null
                return LeavingHistoryEntry(
                    eventType = ev,
                    dateIso = kv["dt"].orEmpty(),
                    reason = kv["rsn"].orEmpty(),
                    tcNumber = kv["tc"].orEmpty(),
                    actorUid = kv["uid"].orEmpty(),
                    actorName = kv["by"].orEmpty(),
                    timestampMs = kv["ts"]?.toLongOrNull() ?: 0L,
                    targetSession = kv["ses"].orEmpty(),
                    targetClassName = kv["cls"].orEmpty()
                )
            }
        }
    }

    /**
     * Pre-indexed lookup of non-cancelled TC certificates for O(1) checks across lists.
     */
    class TcIssuedIndex private constructor(
        private val byStudentDocId: Map<String, TcIssueMarker>,
        private val bySchoolSessionAdm: Map<String, TcIssueMarker>,
        private val bySessionAdm: Map<String, TcIssueMarker>
    ) {
        fun findFor(
            student: StudentEntity,
            studentDocId: String = "",
            schoolDocId: String = ""
        ): TcIssueMarker? {
            val docKey = studentDocId.trim()
            if (docKey.isNotBlank()) {
                byStudentDocId[docKey]?.let { return it }
            }
            val adm = student.admNo.trim().lowercase(Locale.US)
            val ses = student.session.trim().lowercase(Locale.US)
            if (adm.isNotBlank() && ses.isNotBlank()) {
                val sch = schoolDocId.trim()
                if (sch.isNotBlank()) {
                    bySchoolSessionAdm["$sch|$ses|$adm"]?.let { return it }
                } else {
                    bySessionAdm["$ses|$adm"]?.let { return it }
                }
            }
            return null
        }

        val isEmpty: Boolean
            get() = byStudentDocId.isEmpty() && bySchoolSessionAdm.isEmpty()

        companion object {
            val EMPTY = TcIssuedIndex(emptyMap(), emptyMap(), emptyMap())

            fun build(certificates: List<SchoolCertificateRecord>): TcIssuedIndex {
                if (certificates.isEmpty()) return EMPTY
                val byDocId = LinkedHashMap<String, TcIssueMarker>()
                val bySchSesAdm = LinkedHashMap<String, TcIssueMarker>()
                val bySesAdm = LinkedHashMap<String, TcIssueMarker>()
                certificates
                    .asSequence()
                    .filter { it.certificateType == CertificateType.TC && !it.isCancelled }
                    .sortedByDescending { it.issuedAtMs }
                    .forEach { cert ->
                        val marker = TcIssueMarker(
                            tcNumber = cert.certificateNumber,
                            issueDateIso = cert.issueDateIso,
                            certId = cert.id
                        )
                        val sid = cert.studentId.trim()
                        if (sid.isNotBlank() && !byDocId.containsKey(sid)) {
                            byDocId[sid] = marker
                        }
                        val adm = cert.studentAdmNo.trim().lowercase(Locale.US)
                        val ses = cert.session.trim().lowercase(Locale.US)
                        val sch = cert.schoolId.trim()
                        if (adm.isNotBlank() && ses.isNotBlank()) {
                            if (sch.isNotBlank()) {
                                val k = "$sch|$ses|$adm"
                                if (!bySchSesAdm.containsKey(k)) bySchSesAdm[k] = marker
                            }
                            val k2 = "$ses|$adm"
                            if (!bySesAdm.containsKey(k2)) bySesAdm[k2] = marker
                        }
                    }
                return TcIssuedIndex(byDocId, bySchSesAdm, bySesAdm)
            }
        }
    }

    fun buildTcIssuedIndex(certificates: List<SchoolCertificateRecord>): TcIssuedIndex =
        TcIssuedIndex.build(certificates)

    /**
     * Normalizes any raw/legacy status string to one of [STATUS_ACTIVE], [STATUS_LEFT], [STATUS_ARCHIVED].
     */
    fun normalizeStatus(raw: String?): String {
        return when (raw?.trim()?.uppercase(Locale.US)) {
            STATUS_LEFT -> STATUS_LEFT
            STATUS_ARCHIVED -> STATUS_ARCHIVED
            else -> STATUS_ACTIVE
        }
    }

    /**
     * Status-string-only check when only a raw status field is available (e.g. CSV/backup parsing).
     */
    fun isActiveStatus(rawStatus: String?): Boolean = normalizeStatus(rawStatus) == STATUS_ACTIVE

    fun isLeftStatus(rawStatus: String?): Boolean = normalizeStatus(rawStatus) == STATUS_LEFT

    fun isArchivedStatus(rawStatus: String?): Boolean = normalizeStatus(rawStatus) == STATUS_ARCHIVED

    fun isArchived(student: StudentEntity): Boolean = isArchivedStatus(student.status)

    /**
     * Returns the non-cancelled TC marker for [student], checking both the student's own
     * [StudentEntity.leftTcNumber] field and any loaded [SchoolCertificateRecord]s / [TcIssuedIndex].
     */
    fun resolveTcMarker(
        student: StudentEntity,
        studentDocId: String = "",
        certificates: List<SchoolCertificateRecord> = emptyList(),
        tcIndex: TcIssuedIndex? = null,
        schoolDocId: String = ""
    ): TcIssueMarker? {
        val effectiveIndex = tcIndex ?: if (certificates.isNotEmpty()) TcIssuedIndex.build(certificates) else null
        val fromCerts = effectiveIndex?.findFor(student, studentDocId = studentDocId, schoolDocId = schoolDocId)
        if (fromCerts != null) return fromCerts
        if (student.leftTcNumber.isNotBlank()) {
            return TcIssueMarker(
                tcNumber = student.leftTcNumber.trim(),
                issueDateIso = student.leftDate.trim()
            )
        }
        return null
    }

    fun hasTcIssued(
        student: StudentEntity,
        studentDocId: String = "",
        certificates: List<SchoolCertificateRecord> = emptyList(),
        tcIndex: TcIssuedIndex? = null,
        schoolDocId: String = ""
    ): Boolean = resolveTcMarker(student, studentDocId, certificates, tcIndex, schoolDocId) != null

    /**
     * Returns true if the student has left the school (either status is [STATUS_LEFT] or a
     * non-cancelled TC is issued for them).
     */
    fun isLeft(
        student: StudentEntity,
        studentDocId: String = "",
        certificates: List<SchoolCertificateRecord> = emptyList(),
        tcIndex: TcIssuedIndex? = null,
        schoolDocId: String = ""
    ): Boolean {
        if (isArchived(student)) return false
        if (isLeftStatus(student.status)) return true
        return hasTcIssued(student, studentDocId, certificates, tcIndex, schoolDocId)
    }

    /**
     * Canonical check: is [student] active (status ACTIVE, not LEFT, not ARCHIVED, no non-cancelled TC)?
     */
    fun isActive(
        student: StudentEntity,
        studentDocId: String = "",
        certificates: List<SchoolCertificateRecord> = emptyList(),
        tcIndex: TcIssuedIndex? = null,
        schoolDocId: String = ""
    ): Boolean {
        if (!isActiveStatus(student.status)) return false
        if (student.leftTcNumber.isNotBlank()) return false
        if (hasTcIssued(student, studentDocId, certificates, tcIndex, schoolDocId)) return false
        return true
    }

    /**
     * Canonical session-scoped check: is [student] active in [currentSession]?
     * Used by SchoolPlanEngine child counting, active student lists, attendance, fees, transport, etc.
     */
    fun isActiveInSession(
        student: StudentEntity,
        currentSession: String,
        studentDocId: String = "",
        certificates: List<SchoolCertificateRecord> = emptyList(),
        tcIndex: TcIssuedIndex? = null,
        schoolDocId: String = ""
    ): Boolean {
        val targetSession = currentSession.trim()
        if (targetSession.isNotEmpty() && !student.session.trim().equals(targetSession, ignoreCase = true)) {
            return false
        }
        return isActive(
            student = student,
            studentDocId = studentDocId,
            certificates = certificates,
            tcIndex = tcIndex,
            schoolDocId = schoolDocId
        )
    }

    /**
     * True when the student is no longer active (Left / TC issued / Archived) and therefore
     * new daily operational entries (attendance marking, new fee collection, active transport)
     * must be blocked while historical receipts/marks/profiles remain read-only.
     */
    fun isReadOnlyAfterLeaving(
        student: StudentEntity,
        studentDocId: String = "",
        certificates: List<SchoolCertificateRecord> = emptyList(),
        tcIndex: TcIssuedIndex? = null,
        schoolDocId: String = ""
    ): Boolean = !isActive(student, studentDocId, certificates, tcIndex, schoolDocId)

    /**
     * Returns the latest non-cancelled Bonafide certificate marker for [student] (optionally scoped
     * to [session]). Bonafide NEVER marks a student Left.
     */
    fun resolveBonafideMarker(
        student: StudentEntity,
        certificates: List<SchoolCertificateRecord>,
        session: String? = null,
        studentDocId: String = "",
        schoolDocId: String = ""
    ): BonafideIssueMarker? {
        if (certificates.isEmpty()) return null
        val docKey = studentDocId.trim()
        val adm = student.admNo.trim()
        val sesFilter = session?.trim().orEmpty()
        val match = certificates
            .asSequence()
            .filter { cert ->
                cert.certificateType == CertificateType.BONAFIDE &&
                    !cert.isCancelled &&
                    (schoolDocId.isBlank() || cert.schoolId == schoolDocId) &&
                    (sesFilter.isBlank() || cert.session.equals(sesFilter, ignoreCase = true)) &&
                    (
                        (docKey.isNotBlank() && cert.studentId == docKey) ||
                            (adm.isNotBlank() && cert.studentAdmNo.equals(adm, ignoreCase = true) &&
                                cert.session.equals(student.session, ignoreCase = true))
                        )
            }
            .maxByOrNull { it.issuedAtMs }
            ?: return null
        return BonafideIssueMarker(
            certificateNumber = match.certificateNumber,
            issueDateIso = match.issueDateIso,
            session = match.session,
            certId = match.id
        )
    }

    fun hasBonafideInSession(
        student: StudentEntity,
        certificates: List<SchoolCertificateRecord>,
        session: String = student.session,
        studentDocId: String = "",
        schoolDocId: String = ""
    ): Boolean = resolveBonafideMarker(
        student = student,
        certificates = certificates,
        session = session,
        studentDocId = studentDocId,
        schoolDocId = schoolDocId
    ) != null

    /**
     * Count active students in [currentSession] using the single canonical rule.
     */
    fun countActiveInSession(
        students: List<StudentEntity>,
        currentSession: String,
        studentDocIdByLongId: Map<Long, String> = emptyMap(),
        certificates: List<SchoolCertificateRecord> = emptyList(),
        schoolDocIdByLongId: Map<Long, String> = emptyMap()
    ): Int {
        val tcIndex = if (certificates.isNotEmpty()) TcIssuedIndex.build(certificates) else TcIssuedIndex.EMPTY
        return students.count { student ->
            isActiveInSession(
                student = student,
                currentSession = currentSession,
                studentDocId = studentDocIdByLongId[student.id].orEmpty(),
                tcIndex = tcIndex,
                schoolDocId = schoolDocIdByLongId[student.schoolId].orEmpty()
            )
        }
    }

    /**
     * Parse append-only leaving history stored on [StudentEntity.leavingHistoryJson].
     */
    fun parseLeavingHistory(raw: String?): List<LeavingHistoryEntry> {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return emptyList()
        return clean.split("\n")
            .mapNotNull { line -> LeavingHistoryEntry.fromStorageRecord(line.trim()) }
    }

    /**
     * Append a new event to the leaving history string (bounded to 1,800 chars for Firestore rule safety).
     */
    fun appendLeavingHistory(existingRaw: String?, entry: LeavingHistoryEntry): String {
        val existing = parseLeavingHistory(existingRaw)
        val combined = (existing + entry).takeLast(12)
        val encoded = combined.joinToString("\n") { it.toStorageRecord() }
        return if (encoded.length <= 1800) {
            encoded
        } else {
            combined.takeLast(6).joinToString("\n") { it.toStorageRecord() }.take(1800)
        }
    }

    /**
     * Formats an ISO date (`YYYY-MM-DD`) into compact human-readable form (`06 Dec 2026`).
     */
    fun formatChipDate(rawDate: String): String {
        val clean = rawDate.trim()
        if (clean.isBlank()) return ""
        val isoParts = clean.split("-")
        if (isoParts.size == 3 && isoParts[0].length == 4) {
            val year = isoParts[0]
            val month = isoParts[1].toIntOrNull()
            val day = isoParts[2].take(2).toIntOrNull()
            if (month != null && month in 1..12 && day != null && day in 1..31) {
                val dayStr = day.toString().padStart(2, '0')
                return "$dayStr ${MONTH_NAMES_SHORT[month - 1]} $year"
            }
        }
        return clean
    }

    /**
     * Scrubs Aadhaar-like (12-digit) and PAN-like patterns so sensitive document numbers
     * never appear on TCs, leaving reasons, history, or audit logs.
     */
    fun scrubSensitiveIdNumbers(text: String): String {
        if (text.isBlank()) return ""
        return text
            .replace(AADHAAR_PATTERN, "[REDACTED]")
            .replace(PAN_PATTERN, "[REDACTED]")
            .trim()
    }

    private fun escapeField(value: String): String {
        return value
            .replace("%", "%25")
            .replace("|", "%7C")
            .replace("=", "%3D")
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()
    }

    private fun unescapeField(value: String): String {
        return value
            .replace("%3D", "=")
            .replace("%7C", "|")
            .replace("%25", "%")
    }

    private fun parseKeyValueRecord(record: String): Map<String, String> {
        if (record.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        record.split("|").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).trim()
                val value = unescapeField(part.substring(idx + 1))
                result[key] = value
            }
        }
        return result
    }
}
