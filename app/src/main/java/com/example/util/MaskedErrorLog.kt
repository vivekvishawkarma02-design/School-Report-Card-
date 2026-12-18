package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single privacy-scrubbed diagnostic entry stored locally in FIFO order.
 * Contains zero PII, zero stack traces, and zero school/student/staff identifiers.
 */
data class MaskedErrorEntry(
    val timestampMs: Long,
    val errorCode: String,
    val area: String,
    val hint: String
)

/**
 * Local-only ring buffer of the last [MAX_ENTRIES] non-fatal/crash error summaries.
 *
 * Stored in `MODE_PRIVATE` SharedPreferences and cleared on user sign-out or explicit
 * "Clear diagnostics" action. Never logs stack traces or raw PII.
 */
object MaskedErrorLog {

    const val MAX_ENTRIES = 20
    const val MAX_HINT_LENGTH = 120
    private const val MAX_ERROR_CODE_LENGTH = 19

    private const val PREFS_NAME = "masked_error_diagnostics"
    private const val KEY_ENTRIES_JSON = "masked_entries_json"

    private const val FIELD_TS = "ts"
    private const val FIELD_CODE = "code"
    private const val FIELD_AREA = "area"
    private const val FIELD_HINT = "hint"

    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedEntries: MutableList<MaskedErrorEntry>? = null

    private val whitespaceRegex = Regex("\\s+")
    private val safeCodeCharRegex = Regex("[^A-Za-z0-9_]")

    fun init(context: Context) {
        val resolved = context.applicationContext ?: context
        appContext = resolved
        synchronized(lock) {
            if (cachedEntries == null) {
                cachedEntries = loadFromPrefsLocked(resolved)
            }
        }
    }

    /**
     * Records one scrubbed diagnostic entry. Safe from any thread; never throws.
     */
    fun record(
        throwable: Throwable?,
        area: String,
        errorCodeOverride: String? = null,
        hintOverride: String? = null,
        timestampMs: Long = System.currentTimeMillis(),
        context: Context? = null
    ) {
        runCatching {
            val targetContext = (context?.applicationContext ?: context) ?: appContext
            if (targetContext != null && appContext == null) {
                appContext = targetContext
            }
            val safeTs = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()
            val cleanArea = CrashLogScrubber.scrubAreaTag(area)
            val cleanCode = sanitizeErrorCode(
                errorCodeOverride ?: extractErrorCode(throwable)
            )
            val cleanHint = scrubHint(hintOverride ?: throwable?.message)

            val entry = MaskedErrorEntry(
                timestampMs = safeTs,
                errorCode = cleanCode,
                area = cleanArea,
                hint = cleanHint
            )

            synchronized(lock) {
                val list = resolveWorkingListLocked(targetContext)
                list.add(entry)
                while (list.size > MAX_ENTRIES) {
                    list.removeAt(0)
                }
                cachedEntries = list
                if (targetContext != null) {
                    persistLocked(targetContext, list)
                }
            }
        }
    }

    fun readEntries(context: Context? = null): List<MaskedErrorEntry> {
        return runCatching {
            val targetContext = (context?.applicationContext ?: context) ?: appContext
            synchronized(lock) {
                val list = resolveWorkingListLocked(targetContext)
                list.toList()
            }
        }.getOrDefault(emptyList())
    }

    fun clear(context: Context? = null) {
        runCatching {
            val targetContext = (context?.applicationContext ?: context) ?: appContext
            synchronized(lock) {
                cachedEntries = mutableListOf()
                if (targetContext != null) {
                    prefsFor(targetContext)?.edit()?.remove(KEY_ENTRIES_JSON)?.apply()
                }
            }
        }
    }

    /**
     * Test-only helper to drop the in-memory mirror so a subsequent [readEntries]
     * reloads directly from SharedPreferences (simulating cold process restart).
     */
    internal fun resetInMemoryCacheForTest() {
        synchronized(lock) {
            cachedEntries = null
        }
    }

    fun extractErrorCode(throwable: Throwable?): String {
        if (throwable == null) return "UNKNOWN"
        val fsErr = generateSequence(throwable) { it.cause }
            .take(5)
            .firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException
        if (fsErr != null) {
            return sanitizeErrorCode(fsErr.code.name)
        }
        val simpleName = throwable.javaClass.simpleName
            .ifBlank { "ERROR" }
            .removeSuffix("Exception")
            .ifBlank { "ERROR" }
        return sanitizeErrorCode(simpleName)
    }

    fun scrubHint(rawHint: String?): String {
        if (rawHint.isNullOrBlank()) return ""
        val scrubbed = CrashLogScrubber.scrubText(rawHint)
        val singleLine = whitespaceRegex.replace(scrubbed, " ").trim()
        return singleLine.take(MAX_HINT_LENGTH).trim()
    }

    internal fun sanitizeErrorCode(rawCode: String?): String {
        val cleaned = safeCodeCharRegex.replace(rawCode.orEmpty().trim(), "_")
            .trim('_')
            .take(MAX_ERROR_CODE_LENGTH)
        return cleaned.ifBlank { "ERROR" }
    }

    private fun resolveWorkingListLocked(targetContext: Context?): MutableList<MaskedErrorEntry> {
        val existing = cachedEntries
        if (existing != null) return existing
        val loaded = if (targetContext != null) {
            loadFromPrefsLocked(targetContext)
        } else {
            mutableListOf()
        }
        cachedEntries = loaded
        return loaded
    }

    private fun prefsFor(context: Context): SharedPreferences? {
        return runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()
    }

    private fun loadFromPrefsLocked(context: Context): MutableList<MaskedErrorEntry> {
        val prefs = prefsFor(context) ?: return mutableListOf()
        val rawJson = prefs.getString(KEY_ENTRIES_JSON, null)?.trim().orEmpty()
        if (rawJson.isEmpty()) return mutableListOf()
        return deserialize(rawJson)
    }

    private fun persistLocked(context: Context, entries: List<MaskedErrorEntry>) {
        prefsFor(context)?.edit()?.putString(KEY_ENTRIES_JSON, serialize(entries))?.apply()
    }

    private fun serialize(entries: List<MaskedErrorEntry>): String {
        val array = JSONArray()
        entries.takeLast(MAX_ENTRIES).forEach { entry ->
            val obj = JSONObject().apply {
                put(FIELD_TS, entry.timestampMs)
                put(FIELD_CODE, sanitizeErrorCode(entry.errorCode))
                put(FIELD_AREA, CrashLogScrubber.scrubAreaTag(entry.area))
                put(FIELD_HINT, scrubHint(entry.hint))
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun deserialize(rawJson: String): MutableList<MaskedErrorEntry> {
        return runCatching {
            val array = JSONArray(rawJson)
            val result = mutableListOf<MaskedErrorEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val ts = obj.optLong(FIELD_TS, 0L)
                val code = sanitizeErrorCode(obj.optString(FIELD_CODE, ""))
                val area = CrashLogScrubber.scrubAreaTag(obj.optString(FIELD_AREA, ""))
                val hint = scrubHint(obj.optString(FIELD_HINT, ""))
                result.add(
                    MaskedErrorEntry(
                        timestampMs = ts,
                        errorCode = code,
                        area = area,
                        hint = hint
                    )
                )
            }
            if (result.size > MAX_ENTRIES) {
                result.takeLast(MAX_ENTRIES).toMutableList()
            } else {
                result
            }
        }.getOrDefault(mutableListOf())
    }
}
