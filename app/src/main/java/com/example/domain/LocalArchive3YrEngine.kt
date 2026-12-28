package com.example.domain

import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * 3-Year (1,095-day) Cloud Retention & Portable In-App Local Archive Engine.
 * Supports exporting complete school data to USB pendrive / phone storage,
 * loading & editing old backups natively inside the mobile app (NO browser),
 * and enforcing a strict 3-step Owner confirmation gate before cloud pruning.
 */
data class LocalArchiveRecord(
    val id: String,
    val category: String, // STUDENT, FEE, ATTENDANCE, EXAM, RECEIPT, NOTE
    val title: String,
    val subtitle: String,
    val amountInr: Int = 0,
    val recordedAtMs: Long,
    val payloadNote: String = ""
)

data class LocalArchiveBundle(
    val schemaVersion: Int = 1,
    val orgId: String,
    val schoolName: String,
    val exportedAtMs: Long,
    val checksumSha256: String,
    val records: List<LocalArchiveRecord>
)

data class RetentionPolicySummary(
    val retentionDays: Int,
    val cutoffEpochMs: Long,
    val activeCloudCount: Int,
    val expiredArchiveRequiredCount: Int,
    val ownerActionRequired: Boolean
)

data class ArchivePurgeGateState(
    val backupExported: Boolean = false,
    val checksumVerified: Boolean = false,
    val typedPhrase: String = "",
    val ownerFinalConfirmed: Boolean = false
) {
    val phraseMatches: Boolean
        get() = typedPhrase.trim().equals(REQUIRED_CONFIRM_PHRASE, ignoreCase = true)

    val canPruneCloud: Boolean
        get() = backupExported && checksumVerified && phraseMatches && ownerFinalConfirmed

    companion object {
        const val REQUIRED_CONFIRM_PHRASE = "ARCHIVE DELETE"
    }
}

object LocalArchive3YrEngine {

    const val RETENTION_YEARS = 3
    const val RETENTION_DAYS = 365 * RETENTION_YEARS // 1,095 days
    private const val DAY_MS = 86_400_000L

    fun evaluateRetention(
        records: List<LocalArchiveRecord>,
        nowMs: Long
    ): RetentionPolicySummary {
        val cutoff = nowMs - (RETENTION_DAYS.toLong() * DAY_MS)
        val expired = records.count { it.recordedAtMs > 0L && it.recordedAtMs < cutoff }
        val active = records.size - expired
        return RetentionPolicySummary(
            retentionDays = RETENTION_DAYS,
            cutoffEpochMs = cutoff,
            activeCloudCount = active,
            expiredArchiveRequiredCount = expired,
            ownerActionRequired = expired > 0
        )
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun canonicalRecordsJson(records: List<LocalArchiveRecord>): String {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("category", r.category)
                    put("title", r.title)
                    put("subtitle", r.subtitle)
                    put("amountInr", r.amountInr)
                    put("recordedAtMs", r.recordedAtMs)
                    put("payloadNote", r.payloadNote)
                }
            )
        }
        return arr.toString()
    }

    fun serializeBundle(
        orgId: String,
        schoolName: String,
        records: List<LocalArchiveRecord>,
        exportedAtMs: Long
    ): String {
        val recordsJsonStr = canonicalRecordsJson(records)
        val checksum = sha256Hex("$orgId|$schoolName|$recordsJsonStr")
        return JSONObject().apply {
            put("schemaVersion", 1)
            put("orgId", orgId)
            put("schoolName", schoolName)
            put("exportedAtMs", exportedAtMs)
            put("checksumSha256", checksum)
            put("records", JSONArray(recordsJsonStr))
        }.toString(2)
    }

    fun parseAndVerifyBundle(rawJson: String): Result<Pair<LocalArchiveBundle, Boolean>> = runCatching {
        val root = JSONObject(rawJson)
        val version = root.optInt("schemaVersion", 0)
        require(version == 1) { "Unsupported archive schemaVersion: $version" }
        val orgId = root.optString("orgId")
        val schoolName = root.optString("schoolName")
        val exportedAtMs = root.optLong("exportedAtMs", 0L)
        val storedChecksum = root.optString("checksumSha256")
        val arr = root.optJSONArray("records") ?: JSONArray()
        val parsed = buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    LocalArchiveRecord(
                        id = o.optString("id", "rec_$i"),
                        category = o.optString("category", "NOTE"),
                        title = o.optString("title"),
                        subtitle = o.optString("subtitle"),
                        amountInr = o.optInt("amountInr", 0),
                        recordedAtMs = o.optLong("recordedAtMs", 0L),
                        payloadNote = o.optString("payloadNote")
                    )
                )
            }
        }
        val expectedChecksum = sha256Hex("$orgId|$schoolName|${canonicalRecordsJson(parsed)}")
        val verified = storedChecksum.isNotBlank() && storedChecksum.equals(expectedChecksum, ignoreCase = true)
        LocalArchiveBundle(
            schemaVersion = version,
            orgId = orgId,
            schoolName = schoolName,
            exportedAtMs = exportedAtMs,
            checksumSha256 = storedChecksum,
            records = parsed
        ) to verified
    }
}
