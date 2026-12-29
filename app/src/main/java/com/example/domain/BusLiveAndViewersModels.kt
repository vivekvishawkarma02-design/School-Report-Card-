package com.example.domain

import com.example.data.StudentEntity
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * TASK M11 — Live bus location backend (`busViewers` + `busLive` diagnostics).
 *
 * `organisations/{orgId}/busViewers/{busKey}` holds the precomputed set of guardian UIDs
 * allowed to read `organisations/{orgId}/busLive/{busKey}` for a given bus route (`busKey`).
 *
 * Strict privacy & size contract:
 * - Only contains `schemaVersion`, `orgId`, `busKey`, `guardianUids`, `truncated`, `updatedAtMs`.
 * - Zero student names, phone numbers, parent names, class names, or coordinates.
 * - Guardians can NEVER read or list `busViewers` (checked server-side inside `busLive` `get`).
 * - Active riders ONLY: LEFT, archived, TC-issued, or non-transport students are excluded.
 * - Hard cap: <= 240 sorted unique `guardianUids` (`truncated = true` when > 240).
 */
object BusViewerContract {
    const val SCHEMA_VERSION: Int = 1
    const val MAX_GUARDIAN_UIDS: Int = 240
    const val MAX_DOCUMENT_BYTES: Int = 16_000
    const val MIN_EPOCH_MS: Long = BusSummaryContract.MIN_EPOCH_MS

    val REQUIRED_TOP_LEVEL_KEYS: Set<String> = setOf(
        "schemaVersion",
        "orgId",
        "busKey",
        "guardianUids",
        "updatedAtMs"
    )

    val OPTIONAL_TOP_LEVEL_KEYS: Set<String> = setOf("truncated")

    val ALLOWED_TOP_LEVEL_KEYS: Set<String> = REQUIRED_TOP_LEVEL_KEYS + OPTIONAL_TOP_LEVEL_KEYS
}

enum class BusLiveStatusCode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    RUNNING("RUNNING", "Running", "चल रही है"),
    DELAYED("DELAYED", "Delayed", "देरी से"),
    BREAKDOWN("BREAKDOWN", "Breakdown", "खराबी"),
    ARRIVED("ARRIVED", "Arrived", "पहुँच गई"),
    ENDED("ENDED", "Ended", "समाप्त");

    companion object {
        fun fromWire(raw: String?): BusLiveStatusCode? {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.wireValue == clean }
        }
    }
}

enum class BusLiveStatusNoteCode(
    val wireValue: String,
    val labelEn: String,
    val labelHi: String
) {
    TRAFFIC("TRAFFIC", "Traffic jam", "ट्रैफ़िक जाम"),
    TYRE("TYRE", "Tyre issue", "टायर समस्या"),
    ENGINE("ENGINE", "Engine issue", "इंजन समस्या"),
    OTHER("OTHER", "Other issue", "अन्य कारण");

    companion object {
        fun fromWire(raw: String?): BusLiveStatusNoteCode? {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.wireValue == clean }
        }
    }
}

object BusLiveContract {
    const val SCHEMA_VERSION: Int = 1
    const val STATUS_RUNNING: String = "RUNNING"
    const val STATUS_ENDED: String = "ENDED"
    const val STALE_AFTER_MS: Long = 10L * 60L * 1000L

    val VALID_SHIFTS: Set<String> = setOf(
        BusSummaryContract.SHIFT_MORNING,
        BusSummaryContract.SHIFT_EVENING,
        BusSummaryContract.SHIFT_BOTH
    )

    val ALLOWED_STATUS_CODES: Set<String> = BusLiveStatusCode.entries.map { it.wireValue }.toSet()

    val RUNNING_STATUS_CODES: Set<String> = setOf(
        BusLiveStatusCode.RUNNING.wireValue,
        BusLiveStatusCode.DELAYED.wireValue,
        BusLiveStatusCode.BREAKDOWN.wireValue,
        BusLiveStatusCode.ARRIVED.wireValue
    )

    val ALLOWED_STATUS_NOTE_CODES: Set<String> = BusLiveStatusNoteCode.entries.map { it.wireValue }.toSet()
}

enum class BusViewerTrigger(
    val labelEn: String,
    val labelHi: String
) {
    STUDENT_TRANSPORT_CHANGE("Student transport change", "छात्र परिवहन बदलाव"),
    GUARDIAN_LINK_OR_UNLINK("Guardian link/unlink", "अभिभावक लिंक/हटाना"),
    STUDENT_LEFT_OR_ARCHIVE("Student left/archive", "छात्र TC/आर्काइव"),
    STUDENT_ERASED("Student data erased", "छात्र डेटा विलोपन"),
    ROUTE_OR_BUS_EDIT("Route/bus edit", "रूट/बस अपडेट"),
    MANUAL_SYNC("Manual sync", "मैनुअल सिंक")
}

data class BusViewerBuildInput(
    val orgId: String,
    val schoolDocId: String,
    val route: TransportRouteRecord,
    val allSchoolStudents: List<StudentEntity> = emptyList(),
    val studentDocIdByLongId: Map<Long, String> = emptyMap(),
    val certificates: List<SchoolCertificateRecord> = emptyList(),
    val guardianUidsByChildKey: Map<String, List<String>> = emptyMap(),
    val nowMs: Long = System.currentTimeMillis(),
    val activeSession: String = "",
    val filterByActiveSession: Boolean = false
)

data class BuiltBusViewers(
    val busKey: String,
    val orgId: String,
    val schoolId: String,
    val guardianUids: List<String>,
    val totalUniqueGuardians: Int,
    val truncated: Boolean,
    val viewerHash: String,
    val estimatedBytes: Int,
    val payload: Map<String, Any>
)

/**
 * On-demand snapshot of `organisations/{orgId}/busLive/{busKey}` for Staff diagnostics & "End stuck trip".
 */
data class BusLiveSnapshot(
    val busKey: String,
    val orgId: String = "",
    val driverUid: String = "",
    val tripId: String = "",
    val shift: String = BusSummaryContract.SHIFT_BOTH,
    val status: String = BusLiveContract.STATUS_ENDED,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracyM: Int? = null,
    val speedKmh: Int? = null,
    val headingDeg: Int? = null,
    val nextStopOrder: Int? = null,
    val atStop: Boolean? = null,
    val startedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val statusCode: String? = null,
    val statusNoteCode: String? = null
) {
    val isRunning: Boolean get() = status == BusLiveContract.STATUS_RUNNING

    val resolvedStatusCode: BusLiveStatusCode
        get() = BusLiveStatusCode.fromWire(statusCode)
            ?: if (isRunning) BusLiveStatusCode.RUNNING else BusLiveStatusCode.ENDED

    val resolvedStatusNoteCode: BusLiveStatusNoteCode?
        get() = BusLiveStatusNoteCode.fromWire(statusNoteCode)

    fun isStale(nowMs: Long = System.currentTimeMillis()): Boolean =
        isRunning && updatedAtMs > 0L && (nowMs - updatedAtMs) > BusLiveContract.STALE_AFTER_MS

    fun formatAge(nowMs: Long = System.currentTimeMillis(), isHindi: Boolean): String {
        if (updatedAtMs <= 0L) return suiteUiStr(isHindi, "अज्ञात", "Unknown")
        val deltaSec = ((nowMs - updatedAtMs).coerceAtLeast(0L) / 1000L)
        return when {
            deltaSec < 60L -> suiteUiFmt(isHindi, "{0} सेकंड पहले", "{0}s ago", deltaSec)
            deltaSec < 3600L -> {
                val mins = deltaSec / 60L
                suiteUiFmt(isHindi, "{0} मिनट पहले", "{0}m ago", mins)
            }
            else -> {
                val hrs = deltaSec / 3600L
                val remMins = (deltaSec % 3600L) / 60L
                suiteUiFmt(isHindi, "{0} घंटे {1} मिनट पहले", "{0}h {1}m ago", hrs, remMins)
            }
        }
    }

    companion object {
        fun fromMap(busKey: String, data: Map<String, Any>?): BusLiveSnapshot? {
            if (data == null) return null
            val status = (data["status"] as? String)?.trim()?.uppercase(Locale.US).orEmpty()
            if (status !in setOf(BusLiveContract.STATUS_RUNNING, BusLiveContract.STATUS_ENDED)) return null
            val lat = (data["lat"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it in -90.0..90.0 }
            val lng = (data["lng"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it in -180.0..180.0 }
            return BusLiveSnapshot(
                busKey = ((data["busKey"] as? String)?.trim().orEmpty()).ifBlank { busKey },
                orgId = (data["orgId"] as? String)?.trim().orEmpty(),
                driverUid = (data["driverUid"] as? String)?.trim().orEmpty(),
                tripId = (data["tripId"] as? String)?.trim().orEmpty(),
                shift = (data["shift"] as? String)?.trim()?.uppercase(Locale.US).orEmpty()
                    .ifBlank { BusSummaryContract.SHIFT_BOTH },
                status = status,
                lat = lat,
                lng = lng,
                accuracyM = (data["accuracyM"] as? Number)?.toInt(),
                speedKmh = (data["speedKmh"] as? Number)?.toInt(),
                headingDeg = (data["headingDeg"] as? Number)?.toInt(),
                nextStopOrder = (data["nextStopOrder"] as? Number)?.toInt(),
                atStop = data["atStop"] as? Boolean,
                startedAtMs = parseEpochMs(data["startedAtMs"]) ?: 0L,
                updatedAtMs = parseEpochMs(data["updatedAt"])
                    ?: parseEpochMs(data["updatedAtMs"])
                    ?: 0L,
                statusCode = BusLiveStatusCode.fromWire(data["statusCode"] as? String)?.wireValue,
                statusNoteCode = BusLiveStatusNoteCode.fromWire(data["statusNoteCode"] as? String)?.wireValue
            )
        }

        private fun parseEpochMs(raw: Any?): Long? {
            return when (raw) {
                is Number -> raw.toLong()
                is java.util.Date -> raw.time
                null -> null
                else -> {
                    // Support com.google.firebase.Timestamp cleanly without a hard Firebase compile dependency in domain tests
                    runCatching {
                        val toDate = raw.javaClass.getMethod("toDate")
                        (toDate.invoke(raw) as? java.util.Date)?.time
                    }.getOrNull()
                }
            }
        }
    }
}

object BusViewerEngine {

    /**
     * Collects distinct, sorted guardian UIDs (up to [BusViewerContract.MAX_GUARDIAN_UIDS]) for
     * ACTIVE students currently assigned to [BusViewerBuildInput.route].
     *
     * Note: If the route itself is inactive (`!route.active`), viewers are still cleared (`emptyList()`)
     * or preserved? Inactive buses cannot run trips (`driver` rules require `busSummaries.status == 'ACTIVE'`),
     * and clearing `guardianUids` to empty when inactive is also safe; if `!route.active`, active riders
     * are still valid if re-activated, wait — keeping active riders on the bus route or clearing if bus
     * deleted ensures no parent watches an unassigned bus. Active check per student excludes LEFT/ARCHIVED.
     */
    fun buildViewers(input: BusViewerBuildInput): BuiltBusViewers {
        val safeNowMs = input.nowMs.coerceAtLeast(BusViewerContract.MIN_EPOCH_MS)
        val cleanOrgId = input.orgId.trim()
        val cleanSchoolId = input.schoolDocId.trim()
        val busKey = input.route.id.trim().ifBlank { "bus_unknown" }

        val tcIndex = StudentLifecycle.buildTcIssuedIndex(input.certificates)
        val collectedUids = LinkedHashSet<String>()

        val sessionFilter = if (input.filterByActiveSession) input.activeSession.trim() else ""
        for (student in input.allSchoolStudents) {
            if (!student.usesTransport) continue
            if (sessionFilter.isNotEmpty() && !student.session.trim().equals(sessionFilter, ignoreCase = true)) {
                continue
            }
            val childKey = (input.studentDocIdByLongId[student.id] ?: student.id.toString()).trim()
            if (childKey.isEmpty()) continue
            val isActive = StudentLifecycle.isActive(
                student = student,
                studentDocId = childKey,
                tcIndex = tcIndex,
                schoolDocId = cleanSchoolId
            )
            if (!isActive) continue
            if (!studentBelongsToRoute(student, input.route)) continue

            input.guardianUidsByChildKey[childKey].orEmpty()
                .map { it.trim() }
                .filter { it.isNotEmpty() && it.length <= 128 }
                .forEach { collectedUids.add(it) }
        }

        val sortedAll = collectedUids.sorted()
        val totalUnique = sortedAll.size
        val truncated = totalUnique > BusViewerContract.MAX_GUARDIAN_UIDS
        val cappedUids = if (truncated) {
            sortedAll.take(BusViewerContract.MAX_GUARDIAN_UIDS)
        } else {
            sortedAll
        }

        val payload = linkedMapOf<String, Any>(
            "schemaVersion" to BusViewerContract.SCHEMA_VERSION,
            "orgId" to cleanOrgId,
            "busKey" to busKey,
            "guardianUids" to cappedUids,
            "truncated" to truncated,
            "updatedAtMs" to safeNowMs
        )

        val viewerHash = computeViewerHash(
            orgId = cleanOrgId,
            busKey = busKey,
            guardianUids = cappedUids,
            truncated = truncated
        )
        val estimatedBytes = BusSummaryEngine.estimateUtf8Bytes(payload)

        return BuiltBusViewers(
            busKey = busKey,
            orgId = cleanOrgId,
            schoolId = cleanSchoolId,
            guardianUids = cappedUids,
            totalUniqueGuardians = totalUnique,
            truncated = truncated,
            viewerHash = viewerHash,
            estimatedBytes = estimatedBytes,
            payload = payload
        )
    }

    fun computeViewerHash(
        orgId: String,
        busKey: String,
        guardianUids: List<String>,
        truncated: Boolean
    ): String {
        val canonical = StringBuilder(256)
            .append(orgId).append('|')
            .append(busKey).append('|')
            .append(truncated).append('|')
            .append(guardianUids.joinToString(","))
            .toString()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    private fun studentBelongsToRoute(student: StudentEntity, route: TransportRouteRecord): Boolean {
        if (student.transportRouteId.isNotBlank() && route.id.isNotBlank()) {
            if (student.transportRouteId.equals(route.id, ignoreCase = true)) return true
            return false
        }
        return student.transportRouteName.isNotBlank() &&
            route.routeName.isNotBlank() &&
            student.transportRouteName.trim().equals(route.routeName.trim(), ignoreCase = true)
    }
}

object BusViewerLocalSchemaValidator {

    data class ValidationResult(
        val valid: Boolean,
        val failureReasonEn: String = "",
        val failureReasonHi: String = ""
    )

    fun validate(
        orgId: String,
        busKey: String,
        payload: Map<String, Any>
    ): ValidationResult {
        val keys = payload.keys
        val missing = BusViewerContract.REQUIRED_TOP_LEVEL_KEYS - keys
        if (missing.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Missing required busViewers keys: ${missing.sorted().joinToString(", ")}",
                failureReasonHi = "busViewers में आवश्यक फ़ील्ड अनुपस्थित हैं"
            )
        }
        val extra = keys - BusViewerContract.ALLOWED_TOP_LEVEL_KEYS
        if (extra.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Disallowed keys in busViewers: ${extra.sorted().joinToString(", ")}",
                failureReasonHi = "busViewers में अमान्य फ़ील्ड"
            )
        }
        if ((payload["schemaVersion"] as? Number)?.toInt() != BusViewerContract.SCHEMA_VERSION) {
            return ValidationResult(false, "schemaVersion must be 1", "schemaVersion 1 होना चाहिए")
        }
        if (payload["orgId"] != orgId) {
            return ValidationResult(false, "orgId mismatch", "orgId मेल नहीं खाता")
        }
        if (payload["busKey"] != busKey) {
            return ValidationResult(false, "busKey mismatch", "busKey मेल नहीं खाता")
        }
        val uids = payload["guardianUids"] as? List<*>
            ?: return ValidationResult(false, "guardianUids must be a List", "guardianUids सूची होनी चाहिए")
        if (uids.size > BusViewerContract.MAX_GUARDIAN_UIDS) {
            return ValidationResult(
                false,
                "guardianUids (${uids.size}) exceeds 240 cap",
                "guardianUids (${uids.size}) सीमा 240 से अधिक है"
            )
        }
        if (uids.any { it !is String || it.isBlank() || it.length > 128 }) {
            return ValidationResult(false, "Each guardianUid must be a non-blank String", "प्रत्येक guardianUid वैध String होना चाहिए")
        }
        if ("truncated" in payload && payload["truncated"] !is Boolean) {
            return ValidationResult(false, "truncated must be Boolean", "truncated बूलियन होना चाहिए")
        }
        val updatedAtMs = (payload["updatedAtMs"] as? Number)?.toLong() ?: 0L
        if (updatedAtMs < BusViewerContract.MIN_EPOCH_MS) {
            return ValidationResult(false, "updatedAtMs must be >= 2020-01-01", "updatedAtMs अमान्य है")
        }
        val bytes = BusSummaryEngine.estimateUtf8Bytes(payload)
        if (bytes > BusViewerContract.MAX_DOCUMENT_BYTES) {
            return ValidationResult(false, "busViewers exceeds 16,000 B", "busViewers आकार सीमा से अधिक है")
        }
        return ValidationResult(valid = true)
    }
}
