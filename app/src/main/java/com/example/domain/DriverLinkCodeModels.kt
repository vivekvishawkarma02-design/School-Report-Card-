package com.example.domain

import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * TASK M10 — Driver Identity, Link Codes & Access Policy (Transport Driver Companion App).
 *
 * Pure Kotlin models and engines (zero Android/Firebase dependencies) mirroring
 * [ParentLinkCodeEngine] with its own collection:
 *   `organisations/{orgId}/driverLinkCodes/{CODE}`
 *   `organisations/{orgId}/busSummaries/{busKey}`
 *
 * Invariants:
 * - Code format: 6–8 uppercase Crockford Base32 chars (generated as 8 chars).
 * - Share token: `<orgId>~<CODE>` (identical format to Parent link tokens).
 * - TTL: 7 days, single-use (`maxUses = 1`), max 2 linked drivers per bus.
 * - Zero phone numbers, addresses, licence numbers, or student PII in link codes or share messages.
 */
data class DriverLinkCodeRecord(
    val code: String,
    val orgId: String,
    val schoolId: String,
    val busKey: String,
    val expiresAtMs: Long,
    val usesLeft: Int = DriverLinkCodeEngine.DEFAULT_MAX_USES,
    val maxUses: Int = DriverLinkCodeEngine.DEFAULT_MAX_USES,
    val revoked: Boolean = false,
    val createdBy: String = "",
    val createdAtMs: Long = 0L
) {
    val linkToken: String
        get() = DriverLinkCodeEngine.formatLinkToken(orgId, code)

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs <= nowMs

    fun isUsable(nowMs: Long = System.currentTimeMillis()): Boolean =
        !revoked && usesLeft > 0 && !isExpired(nowMs)

    /**
     * Strict 10-key map matching `firestore.rules` `driverLinkCodes/{CODE}` create rules.
     */
    fun toFirestoreMap(): Map<String, Any> = linkedMapOf(
        "code" to code,
        "orgId" to orgId,
        "schoolId" to schoolId,
        "busKey" to busKey,
        "expiresAtMs" to expiresAtMs,
        "usesLeft" to usesLeft,
        "maxUses" to maxUses,
        "revoked" to revoked,
        "createdBy" to createdBy,
        "createdAtMs" to createdAtMs
    )

    companion object {
        fun fromMap(docId: String, data: Map<String, Any>?): DriverLinkCodeRecord? {
            if (data == null) return null
            val code = ((data["code"] as? String)?.trim().orEmpty()).ifBlank { docId.trim() }
            val orgId = (data["orgId"] as? String)?.trim().orEmpty()
            val schoolId = (data["schoolId"] as? String)?.trim().orEmpty()
            val busKey = (data["busKey"] as? String)?.trim().orEmpty()
            if (code.isEmpty() || orgId.isEmpty() || busKey.isEmpty()) return null
            return DriverLinkCodeRecord(
                code = code,
                orgId = orgId,
                schoolId = schoolId,
                busKey = busKey,
                expiresAtMs = (data["expiresAtMs"] as? Number)?.toLong() ?: 0L,
                usesLeft = (data["usesLeft"] as? Number)?.toInt() ?: 0,
                maxUses = (data["maxUses"] as? Number)?.toInt() ?: DriverLinkCodeEngine.DEFAULT_MAX_USES,
                revoked = (data["revoked"] as? Boolean) ?: false,
                createdBy = (data["createdBy"] as? String)?.trim().orEmpty(),
                createdAtMs = (data["createdAtMs"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

/**
 * Snapshot of one bus's Driver-app link status loaded on demand for the Transport screen.
 */
data class BusDriverLinkState(
    val busKey: String,
    val schoolId: String = "",
    val driverUids: List<String> = emptyList(),
    val activeCodes: List<DriverLinkCodeRecord> = emptyList(),
    val summaryExists: Boolean = false,
    val summaryStatus: String = BusSummaryContract.STATUS_ACTIVE,
    val updatedAtMs: Long = 0L,
    val publishedAtMs: Long = 0L,
    val estimatedBytes: Int = 0,
    val truncated: Boolean = false,
    val lastError: String? = null
) {
    val linkedCount: Int get() = driverUids.size

    val hasSpaceForMoreDrivers: Boolean
        get() = driverUids.size < BusSummaryContract.MAX_DRIVERS_PER_BUS

    fun activeUsableCodes(nowMs: Long = System.currentTimeMillis()): List<DriverLinkCodeRecord> =
        activeCodes.filter { it.isUsable(nowMs) }.sortedByDescending { it.createdAtMs }
}

sealed class DriverAddValidation {
    data object Allowed : DriverAddValidation()
    data object AlreadyLinked : DriverAddValidation()
    data class Rejected(val reasonEn: String, val reasonHi: String) : DriverAddValidation()
}

/**
 * Triggers that cause a bus summary to be rebuilt and published to `busSummaries/{busKey}`.
 */
enum class BusSummaryTrigger(
    val labelEn: String,
    val labelHi: String
) {
    ROUTE_OR_STOP_EDIT("Route/stop edit", "रूट/स्टॉप अपडेट"),
    BUS_OR_DRIVER_EDIT("Bus/driver edit", "बस/ड्राइवर अपडेट"),
    STUDENT_TRANSPORT_CHANGE("Student transport change", "छात्र परिवहन बदलाव"),
    STUDENT_PROFILE_EDIT("Student profile edit", "छात्र प्रोफ़ाइल अपडेट"),
    STUDENT_LEFT_OR_ARCHIVE("Student left/archive", "छात्र TC/आर्काइव"),
    VEHICLE_DOC_EDIT("Vehicle document date", "वाहन दस्तावेज़ तिथि"),
    DRIVER_LINK_OR_REVOKE("Driver link/revoke", "ड्राइवर लिंक/हटाना"),
    TRANSPORT_PLAN_CHANGE("Transport plan update", "परिवहन प्लान अपडेट"),
    MANUAL_SYNC("Manual sync", "मैनुअल सिंक")
}

object DriverLinkCodeEngine {
    const val CODE_ALPHABET: String = ParentLinkCodeEngine.CODE_ALPHABET
    const val CODE_LENGTH: Int = 8
    const val MIN_CODE_LENGTH: Int = 6
    const val MAX_CODE_LENGTH: Int = 8
    const val TOKEN_SEPARATOR: String = "~"
    const val DEFAULT_TTL_DAYS: Int = 7
    const val DEFAULT_TTL_MS: Long = DEFAULT_TTL_DAYS * 86_400_000L
    const val DEFAULT_MAX_USES: Int = 1
    const val MAX_USES_LIMIT: Int = 1
    const val MAX_DRIVERS_PER_BUS: Int = BusSummaryContract.MAX_DRIVERS_PER_BUS

    private val SECURE_RANDOM = SecureRandom()

    fun generateCode(
        length: Int = CODE_LENGTH,
        randomInt: (Int) -> Int = { bound -> SECURE_RANDOM.nextInt(bound) }
    ): String {
        val len = length.coerceIn(MIN_CODE_LENGTH, MAX_CODE_LENGTH)
        val sb = StringBuilder(len)
        repeat(len) {
            sb.append(CODE_ALPHABET[randomInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    fun isValidCodeFormat(raw: String?): Boolean =
        ParentLinkCodeEngine.isValidCodeFormat(raw)

    fun normalizeCode(raw: String?): String =
        raw?.trim()?.uppercase(Locale.US).orEmpty()

    fun formatLinkToken(orgId: String, code: String): String =
        "${orgId.trim()}$TOKEN_SEPARATOR${normalizeCode(code)}"

    fun parseLinkToken(rawToken: String?): Pair<String, String>? {
        val parsed = ParentLinkCodeEngine.parseLinkToken(rawToken) ?: return null
        val org = parsed.orgId ?: return null
        return org to parsed.code
    }

    fun createCodeRecord(
        orgId: String,
        schoolId: String,
        busKey: String,
        createdByUid: String,
        nowMs: Long = System.currentTimeMillis(),
        ttlMs: Long = DEFAULT_TTL_MS,
        codeOverride: String? = null
    ): DriverLinkCodeRecord {
        require(orgId.isNotBlank()) { "orgId is required" }
        require(schoolId.isNotBlank()) { "schoolId is required" }
        require(busKey.isNotBlank()) { "busKey is required" }
        val cleanCode = if (!codeOverride.isNullOrBlank()) {
            normalizeCode(codeOverride).also {
                require(isValidCodeFormat(it)) { "Driver link code must be 6-8 Crockford uppercase chars" }
            }
        } else {
            generateCode()
        }
        val safeTtl = ttlMs.coerceIn(60_000L, DEFAULT_TTL_MS)
        return DriverLinkCodeRecord(
            code = cleanCode,
            orgId = orgId.trim(),
            schoolId = schoolId.trim(),
            busKey = busKey.trim(),
            expiresAtMs = nowMs + safeTtl,
            usesLeft = DEFAULT_MAX_USES,
            maxUses = DEFAULT_MAX_USES,
            revoked = false,
            createdBy = createdByUid.trim(),
            createdAtMs = nowMs
        )
    }

    /**
     * Pure domain check mirroring the Firestore security rule on driver redemption:
     * - Code must belong to the same org + busKey
     * - Code must not be revoked, expired, or used up
     * - Bus summary must be ACTIVE
     * - Bus must have `< 2` linked drivers (or the driver is already linked)
     */
    fun validateAddDriver(
        codeRecord: DriverLinkCodeRecord,
        busOrgId: String,
        busKey: String,
        busStatus: String,
        existingDriverUids: List<String>,
        driverUid: String,
        nowMs: Long
    ): DriverAddValidation {
        if (driverUid.isBlank()) {
            return DriverAddValidation.Rejected(
                reasonEn = "Driver must sign in with Google first.",
                reasonHi = "ड्राइवर को पहले Google से साइन-इन करना होगा।"
            )
        }
        if (codeRecord.orgId != busOrgId || codeRecord.busKey != busKey) {
            return DriverAddValidation.Rejected(
                reasonEn = "Code does not match this bus or school.",
                reasonHi = "यह कोड इस बस या विद्यालय से मेल नहीं खाता।"
            )
        }
        if (codeRecord.revoked) {
            return DriverAddValidation.Rejected(
                reasonEn = "This driver link code was revoked by the school.",
                reasonHi = "यह ड्राइवर लिंक कोड विद्यालय द्वारा रद्द किया जा चुका है।"
            )
        }
        if (codeRecord.isExpired(nowMs)) {
            return DriverAddValidation.Rejected(
                reasonEn = "This driver link code has expired (valid for 7 days).",
                reasonHi = "यह ड्राइवर लिंक कोड समाप्त हो चुका है (7 दिन वैध)।"
            )
        }
        if (codeRecord.usesLeft <= 0) {
            return DriverAddValidation.Rejected(
                reasonEn = "This driver link code has already been used.",
                reasonHi = "यह ड्राइवर लिंक कोड पहले ही उपयोग किया जा चुका है।"
            )
        }
        if (busStatus != BusSummaryContract.STATUS_ACTIVE) {
            return DriverAddValidation.Rejected(
                reasonEn = "This bus route is inactive. Activate the bus before linking a driver.",
                reasonHi = "यह बस रूट निष्क्रिय है। ड्राइवर जोड़ने से पहले बस को सक्रिय करें।"
            )
        }
        if (driverUid in existingDriverUids) {
            return DriverAddValidation.AlreadyLinked
        }
        if (existingDriverUids.size >= MAX_DRIVERS_PER_BUS) {
            return DriverAddValidation.Rejected(
                reasonEn = "Maximum $MAX_DRIVERS_PER_BUS drivers are already linked to this bus. Remove one before linking another.",
                reasonHi = "इस बस से अधिकतम $MAX_DRIVERS_PER_BUS ड्राइवर पहले से जुड़े हैं। नया जोड़ने से पहले किसी एक को हटाएँ।"
            )
        }
        return DriverAddValidation.Allowed
    }

    /**
     * Builds a clean bilingual share message for WhatsApp / SMS / system share.
     * Scrubbed through [WhatsAppPrivacySanitizer] — never includes student names, phones, or licence numbers.
     */
    fun buildShareMessage(
        schoolName: String,
        busName: String,
        busNumber: String,
        linkToken: String,
        expiresAtMs: Long,
        isHindi: Boolean
    ): String {
        val safeSchool = ChildSummarySanitizer.sanitizeFreeText(schoolName, 80).ifBlank { "School" }
        val safeBus = ChildSummarySanitizer.sanitizeFreeText(busName, 60).ifBlank { "Bus" }
        val busLabel = if (busNumber.isNotBlank()) {
            "$safeBus (${ChildSummarySanitizer.sanitizeFreeText(busNumber, 30)})"
        } else {
            safeBus
        }
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }
        val expiryStr = if (expiresAtMs > 0L) fmt.format(Date(expiresAtMs)) else "7 days"

        val raw = if (isHindi) {
            buildString {
                appendLine("$safeSchool — ड्राइवर ऐप लिंक कोड")
                appendLine("बस / रूट: $busLabel")
                appendLine("लिंक कोड: $linkToken")
                appendLine("वैधता: $expiryStr तक (1 बार उपयोग)")
                append("ट्रांसपोर्ट ड्राइवर ऐप में Google से साइन-इन करके यह कोड दर्ज करें।")
            }
        } else {
            buildString {
                appendLine("$safeSchool — Driver App Link Code")
                appendLine("Bus / Route: $busLabel")
                appendLine("Link token: $linkToken")
                appendLine("Valid until: $expiryStr (single use)")
                append("Sign in with Google in the Transport Driver app and paste this token to link.")
            }
        }
        return WhatsAppPrivacySanitizer.sanitizeOutgoingText(raw)
    }

    /**
     * Masks a Firebase UID for display on the Driver Link sheet without exposing the full UID.
     * Example: `"driver_uid_abc12345"` -> `"…2345"`
     */
    fun maskDriverUidTail(uid: String?): String {
        val clean = uid?.trim().orEmpty()
        if (clean.isEmpty()) return "—"
        return if (clean.length <= 4) "…$clean" else "…${clean.takeLast(4)}"
    }
}

/**
 * Pure role-permission matrix for `busSummaries` and `driverLinkCodes` matching `firestore.rules`.
 *
 * - Manage Driver Links (create/revoke code, remove driver, view link status):
 *   Owner OR active member with school access AND (`settings: edit` OR `transport: edit`).
 * - Write `busSummaries` (background sync on route/vehicle/student mutations):
 *   Owner OR active member with school access AND (`settings: edit` OR `transport: edit`
 *   OR `students: edit` OR `student_register: edit`).
 */
object DriverBridgeAccessPolicy {

    fun canManageDriverLinks(profile: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (schoolDocId.isNotBlank() && !OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        return profile.permissions.settings == AccessLevel.EDIT ||
            profile.permissions.transport == AccessLevel.EDIT
    }

    fun canViewBusSummary(profile: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (schoolDocId.isNotBlank() && !OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        return profile.permissions.transport == AccessLevel.VIEW ||
            profile.permissions.transport == AccessLevel.EDIT ||
            profile.permissions.settings == AccessLevel.VIEW ||
            profile.permissions.settings == AccessLevel.EDIT ||
            profile.permissions.students == AccessLevel.EDIT ||
            profile.permissions.studentRegister == AccessLevel.EDIT
    }

    fun canWriteBusSummary(profile: MemberAccessProfile?, schoolDocId: String): Boolean {
        if (profile == null || profile.status != MemberStatus.ACTIVE) return false
        if (OrgAccessEvaluator.isOwner(profile)) return true
        if (schoolDocId.isNotBlank() && !OrgAccessEvaluator.canAccessSchool(profile, schoolDocId)) return false
        return profile.permissions.settings == AccessLevel.EDIT ||
            profile.permissions.transport == AccessLevel.EDIT ||
            profile.permissions.students == AccessLevel.EDIT ||
            profile.permissions.studentRegister == AccessLevel.EDIT
    }

    fun canRemoveDriver(profile: MemberAccessProfile?, schoolDocId: String): Boolean =
        canManageDriverLinks(profile, schoolDocId)
}

/**
 * Backup/restore metadata row for driver links (never includes student PII, phone numbers, or licence numbers).
 */
data class DriverLinkBackupRecord(
    val schoolId: String,
    val busKey: String,
    val busName: String,
    val busNumber: String,
    val status: String,
    val driverUids: List<String>,
    val updatedAtMs: Long
)

/**
 * Idempotent CSV exporter & parser for driver link records inside Owner backups.
 * BOM + CRLF + quotes + formula-injection safe.
 */
object DriverLinkBackupCsvEngine {
    const val HEADER = "schoolId,busKey,busName,busNumber,status,driverUids,updatedAtMs"

    fun exportCsv(records: List<DriverLinkBackupRecord>): String = buildString {
        append('\uFEFF')
        appendLine(HEADER)
        records
            .sortedWith(compareBy<DriverLinkBackupRecord> { it.schoolId }.thenBy { it.busKey })
            .forEach { rec ->
                val uidsJoined = rec.driverUids
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(BusSummaryContract.MAX_DRIVERS_PER_BUS)
                    .joinToString("|")
                appendLine(
                    listOf(
                        csvCell(rec.schoolId),
                        csvCell(rec.busKey),
                        csvCell(rec.busName),
                        csvCell(rec.busNumber),
                        csvCell(rec.status),
                        csvCell(uidsJoined),
                        rec.updatedAtMs.coerceAtLeast(0L).toString()
                    ).joinToString(",")
                )
            }
    }

    /**
     * Parses `driver_links.csv` idempotently (deduplicated by `schoolId + busKey`, keeping newest `updatedAtMs`).
     */
    fun parseCsvIdempotent(csvText: String): List<DriverLinkBackupRecord> {
        val clean = csvText.removePrefix("\uFEFF")
        val lines = clean.split(Regex("\r\n|\n|\r")).filter { it.isNotBlank() }
        if (lines.size <= 1) return emptyList()
        val byKey = LinkedHashMap<String, DriverLinkBackupRecord>()
        for (i in 1 until lines.size) {
            val cols = parseCsvLine(lines[i])
            if (cols.size < 6) continue
            val schoolId = unprefixFormulaGuard(cols[0]).trim()
            val busKey = unprefixFormulaGuard(cols[1]).trim()
            if (schoolId.isEmpty() || busKey.isEmpty()) continue
            val busName = unprefixFormulaGuard(cols[2]).trim().take(80)
            val busNumber = unprefixFormulaGuard(cols[3]).trim().take(40)
            val rawStatus = unprefixFormulaGuard(cols[4]).trim().uppercase(Locale.US)
            val status = if (rawStatus == BusSummaryContract.STATUS_INACTIVE) {
                BusSummaryContract.STATUS_INACTIVE
            } else {
                BusSummaryContract.STATUS_ACTIVE
            }
            val uids = unprefixFormulaGuard(cols[5])
                .split('|')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(BusSummaryContract.MAX_DRIVERS_PER_BUS)
            val updatedAtMs = cols.getOrNull(6)?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val rec = DriverLinkBackupRecord(
                schoolId = schoolId,
                busKey = busKey,
                busName = busName,
                busNumber = busNumber,
                status = status,
                driverUids = uids,
                updatedAtMs = updatedAtMs
            )
            val dedupKey = "$schoolId::$busKey"
            val prev = byKey[dedupKey]
            if (prev == null || rec.updatedAtMs >= prev.updatedAtMs) {
                byKey[dedupKey] = rec
            }
        }
        return byKey.values.toList()
    }

    private fun unprefixFormulaGuard(s: String): String =
        if (s.length >= 2 && s[0] == '\'' && s[1] in charArrayOf('=', '+', '-', '@')) s.substring(1) else s

    private fun csvCell(raw: String): String {
        val cleaned = raw.replace("\r", " ").replace("\n", " ").trim()
        val guarded = if (cleaned.startsWith("=") || cleaned.startsWith("+") || cleaned.startsWith("-") || cleaned.startsWith("@")) {
            "'$cleaned"
        } else {
            cleaned
        }
        val escaped = guarded.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cur.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        result += cur.toString()
                        cur.setLength(0)
                    }
                    else -> cur.append(ch)
                }
            }
            i++
        }
        result += cur.toString()
        return result
    }
}
