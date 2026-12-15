package com.example.ui

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.HomeShortcutId

/**
 * Local SharedPreferences store for Task N6H Home personalisation:
 * - Pinned & ordered Home shortcuts per (userId, roleKey)
 * - Recent searched student IDs per (userId, schoolDocId)
 *
 * Strictly device-local (zero Firestore reads/writes, instant offline access).
 */
interface HomePrefsStore {
    fun loadPinnedShortcuts(userId: String, roleKey: String): List<HomeShortcutId>?
    fun savePinnedShortcuts(userId: String, roleKey: String, shortcuts: List<HomeShortcutId>)
    fun resetPinnedShortcuts(userId: String, roleKey: String)

    fun loadRecentStudentIds(userId: String, schoolDocId: String): List<String>
    fun recordRecentStudentId(userId: String, schoolDocId: String, studentDocId: String)
    fun clearRecentStudentIds(userId: String, schoolDocId: String)

    fun isOnboardingChecklistDismissed(orgId: String, schoolKey: String): Boolean = false
    fun setOnboardingChecklistDismissed(orgId: String, schoolKey: String, dismissed: Boolean) {}
}

class SharedPrefsHomePrefsStore(context: Context) : HomePrefsStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadPinnedShortcuts(userId: String, roleKey: String): List<HomeShortcutId>? {
        val key = shortcutKey(userId, roleKey)
        if (!prefs.contains(key)) return null
        val raw = prefs.getString(key, null) ?: return null
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { HomeShortcutId.fromWireKey(it) }
            .distinct()
            .take(HomeShortcutId.MAX_PINNED_SHORTCUTS)
    }

    override fun savePinnedShortcuts(userId: String, roleKey: String, shortcuts: List<HomeShortcutId>) {
        val encoded = shortcuts
            .distinct()
            .take(HomeShortcutId.MAX_PINNED_SHORTCUTS)
            .joinToString(",") { it.wireKey }
        prefs.edit().putString(shortcutKey(userId, roleKey), encoded).apply()
    }

    override fun resetPinnedShortcuts(userId: String, roleKey: String) {
        prefs.edit().remove(shortcutKey(userId, roleKey)).apply()
    }

    override fun loadRecentStudentIds(userId: String, schoolDocId: String): List<String> {
        val raw = prefs.getString(recentKey(userId, schoolDocId), null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(MAX_RECENT_SEARCHES)
    }

    override fun recordRecentStudentId(userId: String, schoolDocId: String, studentDocId: String) {
        val clean = studentDocId.trim()
        if (clean.isBlank()) return
        val existing = loadRecentStudentIds(userId, schoolDocId).filterNot { it == clean }
        val updated = (listOf(clean) + existing).take(MAX_RECENT_SEARCHES)
        prefs.edit().putString(recentKey(userId, schoolDocId), updated.joinToString(",")).apply()
    }

    override fun clearRecentStudentIds(userId: String, schoolDocId: String) {
        prefs.edit().remove(recentKey(userId, schoolDocId)).apply()
    }

    override fun isOnboardingChecklistDismissed(orgId: String, schoolKey: String): Boolean =
        prefs.getBoolean(onboardingChecklistKey(orgId, schoolKey), false)

    override fun setOnboardingChecklistDismissed(orgId: String, schoolKey: String, dismissed: Boolean) {
        prefs.edit().putBoolean(onboardingChecklistKey(orgId, schoolKey), dismissed).apply()
    }

    private fun shortcutKey(userId: String, roleKey: String): String =
        "n6h_shortcuts_${userId.ifBlank { "local" }}_${roleKey.ifBlank { "default" }}"

    private fun recentKey(userId: String, schoolDocId: String): String =
        "n6h_recent_students_${userId.ifBlank { "local" }}_${schoolDocId.ifBlank { "default" }}"

    private fun onboardingChecklistKey(orgId: String, schoolKey: String): String =
        "home_onboarding_checklist_dismissed_${orgId.ifBlank { "local" }}_${schoolKey.ifBlank { "default" }}"

    companion object {
        const val PREFS_NAME = "school_report_home_prefs"
        const val MAX_RECENT_SEARCHES = 6
    }
}

class InMemoryHomePrefsStore : HomePrefsStore {
    private val shortcutsMap = mutableMapOf<String, List<HomeShortcutId>>()
    private val recentMap = mutableMapOf<String, List<String>>()
    private val dismissedChecklistMap = mutableMapOf<String, Boolean>()

    override fun loadPinnedShortcuts(userId: String, roleKey: String): List<HomeShortcutId>? =
        shortcutsMap["$userId|$roleKey"]

    override fun savePinnedShortcuts(userId: String, roleKey: String, shortcuts: List<HomeShortcutId>) {
        shortcutsMap["$userId|$roleKey"] = shortcuts.distinct().take(HomeShortcutId.MAX_PINNED_SHORTCUTS)
    }

    override fun resetPinnedShortcuts(userId: String, roleKey: String) {
        shortcutsMap.remove("$userId|$roleKey")
    }

    override fun loadRecentStudentIds(userId: String, schoolDocId: String): List<String> =
        recentMap["$userId|$schoolDocId"].orEmpty()

    override fun recordRecentStudentId(userId: String, schoolDocId: String, studentDocId: String) {
        val clean = studentDocId.trim()
        if (clean.isBlank()) return
        val key = "$userId|$schoolDocId"
        val existing = recentMap[key].orEmpty().filterNot { it == clean }
        recentMap[key] = (listOf(clean) + existing).take(SharedPrefsHomePrefsStore.MAX_RECENT_SEARCHES)
    }

    override fun clearRecentStudentIds(userId: String, schoolDocId: String) {
        recentMap.remove("$userId|$schoolDocId")
    }

    override fun isOnboardingChecklistDismissed(orgId: String, schoolKey: String): Boolean =
        dismissedChecklistMap["$orgId|$schoolKey"] == true

    override fun setOnboardingChecklistDismissed(orgId: String, schoolKey: String, dismissed: Boolean) {
        dismissedChecklistMap["$orgId|$schoolKey"] = dismissed
    }
}

val LocalHomePrefsStore = staticCompositionLocalOf<HomePrefsStore?> { null }
