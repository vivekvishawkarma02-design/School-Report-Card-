package com.example.data.cloud

import android.content.Context
import com.example.domain.ResultFeeWithholdPolicy
import org.json.JSONArray
import org.json.JSONObject

/**
 * Isolated SharedPreferences store for D5-B policy configs, marksheet rule digests,
 * room clash assignments, and regional language / beginner-guide settings.
 * Kept separate from [OfflinePrefsStore] so individual Kotlin files remain well under 1,500 lines
 * and Room v7 schema remains untouched.
 */
class AcademicDepthPrefsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadResultFeeWithholdPolicy(orgId: String, schoolDocId: String): ResultFeeWithholdPolicy {
        val raw = prefs.getString(keyFeeWithhold(orgId, schoolDocId), null)
            ?: return ResultFeeWithholdPolicy()
        return try {
            val obj = JSONObject(raw)
            ResultFeeWithholdPolicy(
                enabled = obj.optBoolean("enabled", false),
                minDueThresholdRs = obj.optInt("minDueThresholdRs", 0).coerceAtLeast(0),
                holdMessageEn = obj.optString(
                    "holdMessageEn",
                    ResultFeeWithholdPolicy.DEFAULT_MESSAGE_EN
                ).ifBlank { ResultFeeWithholdPolicy.DEFAULT_MESSAGE_EN },
                holdMessageHi = obj.optString(
                    "holdMessageHi",
                    ResultFeeWithholdPolicy.DEFAULT_MESSAGE_HI
                ).ifBlank { ResultFeeWithholdPolicy.DEFAULT_MESSAGE_HI },
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
            )
        } catch (_: Exception) {
            ResultFeeWithholdPolicy()
        }
    }

    fun saveResultFeeWithholdPolicy(
        orgId: String,
        schoolDocId: String,
        policy: ResultFeeWithholdPolicy
    ) {
        val updated = policy.copy(
            minDueThresholdRs = policy.minDueThresholdRs.coerceAtLeast(0),
            updatedAtMs = System.currentTimeMillis()
        )
        val obj = JSONObject().apply {
            put("enabled", updated.enabled)
            put("minDueThresholdRs", updated.minDueThresholdRs)
            put("holdMessageEn", updated.holdMessageEn)
            put("holdMessageHi", updated.holdMessageHi)
            put("updatedAtMs", updated.updatedAtMs)
        }
        prefs.edit().putString(keyFeeWithhold(orgId, schoolDocId), obj.toString()).apply()
    }

    fun saveMarksheetRulesDigest(
        orgId: String,
        schoolDocId: String,
        recordId: String,
        rulesDigest: String
    ) {
        if (recordId.isBlank() || rulesDigest.isBlank()) return
        val existing = loadMarksheetRulesDigests(orgId, schoolDocId).toMutableMap()
        existing[recordId] = rulesDigest
        val obj = JSONObject()
        existing.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(keyMarksheetRuleDigests(orgId, schoolDocId), obj.toString()).apply()
    }

    fun loadMarksheetRulesDigests(orgId: String, schoolDocId: String): Map<String, String> {
        val raw = prefs.getString(keyMarksheetRuleDigests(orgId, schoolDocId), null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k).trim()
                    if (k.isNotBlank() && v.isNotEmpty()) put(k, v)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun loadTimetableRoomAssignments(
        orgId: String,
        schoolDocId: String,
        session: String
    ): Map<String, String> {
        val raw = prefs.getString(keyRoomAssignments(orgId, schoolDocId, session), null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val slotKey = item.optString("slotKey").trim()
                    val room = item.optString("roomLabel").trim()
                    if (slotKey.isNotEmpty() && room.isNotEmpty()) put(slotKey, room)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveTimetableRoomAssignments(
        orgId: String,
        schoolDocId: String,
        session: String,
        assignments: Map<String, String>
    ) {
        val arr = JSONArray()
        assignments.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .sortedBy { it.key }
            .forEach { (slotKey, room) ->
                arr.put(
                    JSONObject().apply {
                        put("slotKey", slotKey.trim())
                        put("roomLabel", room.trim())
                    }
                )
            }
        prefs.edit().putString(keyRoomAssignments(orgId, schoolDocId, session), arr.toString()).apply()
    }

    fun getInstitutionEnvironmentOverride(orgId: String, schoolDocId: String): com.example.domain.InstitutionEnvironment? =
        com.example.domain.InstitutionEnvironment.fromWire(
            prefs.getString(keyInstitutionEnvironment(orgId, schoolDocId), null)
        )

    fun setInstitutionEnvironmentOverride(
        orgId: String,
        schoolDocId: String,
        environment: com.example.domain.InstitutionEnvironment?
    ) {
        val key = keyInstitutionEnvironment(orgId, schoolDocId)
        val editor = prefs.edit()
        if (environment == null) {
            editor.remove(key)
        } else {
            editor.putString(key, environment.wireValue)
        }
        editor.apply()
    }

    fun getSelectedLanguageCode(): String {
        val stored = prefs.getString(KEY_SELECTED_LANGUAGE_CODE, null)
        if (!stored.isNullOrBlank()) return stored
        return com.example.domain.RegionalLanguageRegistry.normalizeCode(java.util.Locale.getDefault().language)
    }

    fun setSelectedLanguageCode(code: String) {
        val normalized = code.trim().lowercase().ifBlank { "en" }
        prefs.edit().putString(KEY_SELECTED_LANGUAGE_CODE, normalized).apply()
    }

    /**
     * Clears tenant-scoped D5-B configs/digests/room mappings on sign-out while preserving
     * the device's selected display language code if explicitly chosen.
     */
    fun clearAll() {
        val savedLang = prefs.getString(KEY_SELECTED_LANGUAGE_CODE, null)
        prefs.edit().clear().apply()
        if (!savedLang.isNullOrBlank()) {
            prefs.edit().putString(KEY_SELECTED_LANGUAGE_CODE, savedLang).apply()
        }
    }

    private fun keyFeeWithhold(orgId: String, schoolDocId: String) =
        "d5b_fee_withhold_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}"

    private fun keyMarksheetRuleDigests(orgId: String, schoolDocId: String) =
        "d5b_marksheet_rule_digests_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}"

    private fun keyRoomAssignments(orgId: String, schoolDocId: String, session: String) =
        "d5b_room_assignments_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}_${session.ifBlank { "default" }}"

    private fun keyInstitutionEnvironment(orgId: String, schoolDocId: String) =
        "d5b_institution_env_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}"

    companion object {
        private const val PREFS_NAME = "school_report_academic_depth_prefs"
        private const val KEY_SELECTED_LANGUAGE_CODE = "vision_selected_language_code"
    }
}
