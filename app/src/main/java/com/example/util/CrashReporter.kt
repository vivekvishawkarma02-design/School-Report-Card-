package com.example.util

import android.content.Context
import com.example.BuildConfig
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.WhatsAppPrivacySanitizer
import com.example.ui.feedback.FeedbackSanitizer
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whitelisted custom keys allowed in Crashlytics reports.
 * Any key outside this enum is strictly rejected so student, parent, staff,
 * financial, or school identity data can never be attached as custom metadata.
 */
enum class AllowedCrashKey(val wireKey: String) {
    APP_VERSION("appVersion"),
    BUILD_TYPE("buildType"),
    SCREEN("screen"),
    LANGUAGE("language"),
    THEME("theme"),
    PLAN_ID("planId"),
    LOCK_ENABLED("lockEnabled"),
    ROLE("role");

    companion object {
        private val byWireKey = entries.associateBy { it.wireKey }

        fun fromWireKey(raw: String): AllowedCrashKey? = byWireKey[raw.trim()]

        fun isWhitelisted(raw: String): Boolean = byWireKey.containsKey(raw.trim())
    }
}

/**
 * Pure privacy scrubber for crash logs, non-fatal exception messages, and breadcrumbs.
 *
 * Strips:
 * - Emails (`user@example.com` -> `[REDACTED_EMAIL]`)
 * - Aadhaar numbers (`1234 5678 9012` -> `[REDACTED_AADHAAR]`)
 * - PAN numbers (`ABCDE1234F` -> `[REDACTED_PAN]`)
 * - Indian & international phone numbers (`+91 9876543210` -> `[REDACTED_PHONE]`)
 * - Firestore document IDs after collection names (`students/abc123xyz` -> `students/[ID]`)
 * - Any run of 6+ digits (`\d{6,}` -> `[REDACTED_NUM]`)
 * - Secret/token patterns via [WhatsAppPrivacySanitizer] and [FeedbackSanitizer]
 */
object CrashLogScrubber {

    private val emailRegex =
        Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")

    private val panRegex =
        Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b")

    private val aadhaarRegex =
        Regex("\\b[2-9]\\d{3}[\\s\\-]?\\d{4}[\\s\\-]?\\d{4}\\b")

    private val phoneRegex =
        Regex("(?<!\\d)(?:\\+?91[\\s\\-]?)?[6-9]\\d{4}[\\s\\-]?\\d{5}(?!\\d)|\\+\\d[\\d\\s\\-]{8,14}\\d")

    private val firestoreDocIdRegex =
        Regex(
            "\\b(organisations|schools|students|members|teachers|marks|feeReceipts|feeStructures|studentFeeOverrides|" +
                "certificates|cashBookEntries|enquiries|salaryMonthlyRecords|staffSalaryProfiles|marksheetRegisters|" +
                "studentRemarks|parentMeetings|gatePasses|visitorEntries|users)/([^/\\s,)\"']+)"
        )

    private val currencyAmountRegex =
        Regex("(?:₹|Rs\\.?|INR)\\s*[\\d,]+(?:\\.\\d{1,2})?", RegexOption.IGNORE_CASE)

    private val quotedValueRegex =
        Regex("(?:'[^'\\r\\n]{2,80}'|\"[^\"\\r\\n]{2,80}\")")

    private val longIdTokenRegex =
        Regex("(?<!\\[)\\b[A-Za-z0-9_-]{20,}\\b(?!\\])")

    private val standardExceptionNameRegex =
        Regex("^[A-Z][A-Za-z]{4,35}(?:Exception|Error)$")

    private val orgPrefixRegex =
        Regex("\\borganisations/", RegexOption.IGNORE_CASE)

    private val sixPlusDigitsRegex =
        Regex("\\d{6,}")

    fun scrubText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw.trim()

        // 1. Strip Firestore collection/docId pairs first so docIds containing digits/emails are masked cleanly
        text = firestoreDocIdRegex.replace(text) { match ->
            val col = match.groupValues[1]
            if (col.equals("organisations", ignoreCase = true)) "[ORG]/[ID]" else "$col/[ID]"
        }
        text = orgPrefixRegex.replace(text, "[ORG]/")

        // 2. Strip emails, residual '@', PAN, Aadhaar, phone numbers, and currency amounts
        text = emailRegex.replace(text, "[REDACTED_EMAIL]")
        text = text.replace("@", "[AT]")
        text = panRegex.replace(text, "[REDACTED_PAN]")
        text = aadhaarRegex.replace(text, "[REDACTED_AADHAAR]")
        text = phoneRegex.replace(text, "[REDACTED_PHONE]")
        text = currencyAmountRegex.replace(text, "[REDACTED_AMOUNT]")

        // 3. Apply shared WhatsApp & Feedback token/secret scrubbers
        text = WhatsAppPrivacySanitizer.sanitizeOutgoingText(text)

        // 4. Mask quoted user/school strings (e.g. "Created school 'St. Xavier'" -> "Created school '[REDACTED]'")
        text = quotedValueRegex.replace(text, "'[REDACTED]'")

        // 5. Mask 20+ char opaque IDs/tokens before digit compression
        text = longIdTokenRegex.replace(text) { match ->
            val token = match.value
            if (standardExceptionNameRegex.matches(token)) token else "[REDACTED_ID]"
        }

        // 6. Strip any remaining 6+ digit runs (admission numbers, roll codes, pin codes, account numbers)
        text = sixPlusDigitsRegex.replace(text, "[REDACTED_NUM]")

        return text.take(400)
    }

    fun scrubAreaTag(area: String?): String {
        if (area.isNullOrBlank()) return "unknown"
        return area.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9_.:\\-/]"), "_")
            .take(64)
            .ifBlank { "unknown" }
    }

    fun scrubRoleValue(rawRole: String?): String {
        return when (rawRole?.trim()?.uppercase()) {
            "OWNER" -> "OWNER"
            null, "", "NONE" -> "NONE"
            else -> "OTHER"
        }
    }

    fun scrubPlanIdValue(rawPlanId: String?): String {
        val normalized = rawPlanId?.trim()?.lowercase().orEmpty()
        return when (normalized) {
            "aarambh", "vikas", "unnati", "shikhar", "aseem", "trial", "free" -> normalized
            else -> "aarambh"
        }
    }

    fun scrubThrowable(
        throwable: Throwable,
        area: String,
        depth: Int = 0
    ): ScrubbedCrashException {
        val className = throwable.javaClass.name
        val cleanArea = scrubAreaTag(area)
        val cleanMessage = scrubText(throwable.message)
        val formattedMessage = buildString {
            append('[').append(cleanArea).append("] ")
            append(className)
            if (cleanMessage.isNotBlank()) {
                append(": ").append(cleanMessage)
            }
        }
        val cleanCause = if (depth < 3) {
            throwable.cause?.let { scrubThrowable(it, cleanArea, depth + 1) }
        } else {
            null
        }
        return ScrubbedCrashException(
            message = formattedMessage,
            cause = cleanCause,
            originalStackTrace = throwable.stackTrace
        )
    }
}

/**
 * Exception wrapper that preserves original code stack frames while guaranteeing
 * that `getMessage()` and `toString()` contain only scrubbed, PII-free text.
 */
class ScrubbedCrashException(
    message: String,
    cause: Throwable?,
    originalStackTrace: Array<StackTraceElement>
) : Exception(message, cause) {
    init {
        stackTrace = originalStackTrace
    }
}

interface CrashReportingBackend {
    fun setCollectionEnabled(enabled: Boolean)
    fun setCustomKey(key: String, value: String)
    fun setCustomKey(key: String, value: Boolean)
    fun logBreadcrumb(message: String)
    fun recordException(throwable: Throwable)
}

/**
 * Production backend delegating to [FirebaseCrashlytics] only when Firebase is configured.
 */
class FirebaseCrashlyticsBackend(
    private val context: Context
) : CrashReportingBackend {

    private fun crashlyticsOrNull(): FirebaseCrashlytics? {
        if (!StartupSafetyManager.isFirebaseConfigured(context)) return null
        return try {
            FirebaseCrashlytics.getInstance()
        } catch (_: Throwable) {
            null
        }
    }

    override fun setCollectionEnabled(enabled: Boolean) {
        try {
            crashlyticsOrNull()?.isCrashlyticsCollectionEnabled = enabled
        } catch (_: Throwable) {
        }
    }

    override fun setCustomKey(key: String, value: String) {
        try {
            crashlyticsOrNull()?.setCustomKey(key, value)
        } catch (_: Throwable) {
        }
    }

    override fun setCustomKey(key: String, value: Boolean) {
        try {
            crashlyticsOrNull()?.setCustomKey(key, value)
        } catch (_: Throwable) {
        }
    }

    override fun logBreadcrumb(message: String) {
        try {
            crashlyticsOrNull()?.log(message)
        } catch (_: Throwable) {
        }
    }

    override fun recordException(throwable: Throwable) {
        try {
            crashlyticsOrNull()?.recordException(throwable)
        } catch (_: Throwable) {
        }
    }
}

/**
 * Privacy-safe Crashlytics wrapper (Task Q1-b).
 *
 * - Default collection: OFF in debug builds, ON in release builds (overridable by user in Settings).
 * - Whitelisted custom keys only ([AllowedCrashKey]); non-whitelisted keys are dropped.
 * - All non-fatal exception messages pass through [CrashLogScrubber] before recording.
 */
object CrashReporter {

    private val _isCollectionEnabled = MutableStateFlow(!BuildConfig.DEBUG)
    val isCollectionEnabled: StateFlow<Boolean> = _isCollectionEnabled.asStateFlow()

    @Volatile
    private var backend: CrashReportingBackend? = null

    private val cachedStringKeys = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val cachedBooleanKeys = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun defaultCollectionForBuild(isDebugBuild: Boolean = BuildConfig.DEBUG): Boolean =
        !isDebugBuild

    fun initialize(
        context: Context,
        prefsStore: OfflinePrefsStore,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        backendOverride: CrashReportingBackend? = null
    ) {
        val appContext = context.applicationContext ?: context
        MaskedErrorLog.init(appContext)
        val activeBackend = backendOverride ?: FirebaseCrashlyticsBackend(appContext)
        backend = activeBackend

        val defaultEnabled = defaultCollectionForBuild(isDebugBuild)
        val enabled = prefsStore.isCrashReportingEnabled(defaultForBuild = defaultEnabled)
        _isCollectionEnabled.value = enabled
        activeBackend.setCollectionEnabled(enabled)

        // Set static build metadata immediately (whitelisted keys only; pushed only when enabled)
        setCustomKey(AllowedCrashKey.APP_VERSION, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        setCustomKey(AllowedCrashKey.BUILD_TYPE, if (isDebugBuild) "debug" else "release")
        setCustomKey(AllowedCrashKey.LOCK_ENABLED, prefsStore.isAppLockEnabled())
        setCustomKey(
            AllowedCrashKey.LANGUAGE,
            if (prefsStore.getHindiLabelsEnabled(true)) "hi" else "en"
        )
    }

    fun installBackendForTest(testBackend: CrashReportingBackend, initialEnabled: Boolean = true) {
        backend = testBackend
        cachedStringKeys.clear()
        cachedBooleanKeys.clear()
        _isCollectionEnabled.value = initialEnabled
        testBackend.setCollectionEnabled(initialEnabled)
    }

    fun setCollectionEnabled(
        enabled: Boolean,
        prefsStore: OfflinePrefsStore? = null
    ) {
        prefsStore?.setCrashReportingEnabled(enabled)
        _isCollectionEnabled.value = enabled
        val activeBackend = backend ?: return
        activeBackend.setCollectionEnabled(enabled)
        if (enabled) {
            cachedStringKeys.forEach { (k, v) -> activeBackend.setCustomKey(k, v) }
            cachedBooleanKeys.forEach { (k, v) -> activeBackend.setCustomKey(k, v) }
        }
    }

    fun setCustomKey(key: AllowedCrashKey, value: String) {
        val cleanValue = when (key) {
            AllowedCrashKey.ROLE -> CrashLogScrubber.scrubRoleValue(value)
            AllowedCrashKey.PLAN_ID -> CrashLogScrubber.scrubPlanIdValue(value)
            AllowedCrashKey.LANGUAGE -> if (value.lowercase().startsWith("hi")) "hi" else "en"
            AllowedCrashKey.THEME -> value.trim().lowercase().take(24).ifBlank { "default" }
            AllowedCrashKey.SCREEN -> CrashLogScrubber.scrubAreaTag(value)
            AllowedCrashKey.BUILD_TYPE -> if (value.equals("debug", ignoreCase = true)) "debug" else "release"
            AllowedCrashKey.APP_VERSION -> value.trim().take(48)
            AllowedCrashKey.LOCK_ENABLED -> (value.equals("true", ignoreCase = true)).toString()
        }
        cachedStringKeys[key.wireKey] = cleanValue
        if (_isCollectionEnabled.value) {
            backend?.setCustomKey(key.wireKey, cleanValue)
        }
    }

    fun setCustomKey(key: AllowedCrashKey, value: Boolean) {
        cachedBooleanKeys[key.wireKey] = value
        if (_isCollectionEnabled.value) {
            backend?.setCustomKey(key.wireKey, value)
        }
    }

    /**
     * Enforces the strict [AllowedCrashKey] whitelist when callers pass a raw key name.
     * Returns `true` if accepted, `false` if rejected/dropped.
     */
    fun trySetRawCustomKey(rawKey: String, rawValue: Any?): Boolean {
        val allowed = AllowedCrashKey.fromWireKey(rawKey) ?: return false
        when (rawValue) {
            is Boolean -> setCustomKey(allowed, rawValue)
            else -> setCustomKey(allowed, rawValue?.toString().orEmpty())
        }
        return true
    }

    fun updateContextKeys(
        screen: String? = null,
        language: String? = null,
        theme: String? = null,
        planId: String? = null,
        lockEnabled: Boolean? = null,
        role: String? = null
    ) {
        screen?.let { setCustomKey(AllowedCrashKey.SCREEN, it) }
        language?.let { setCustomKey(AllowedCrashKey.LANGUAGE, it) }
        theme?.let { setCustomKey(AllowedCrashKey.THEME, it) }
        planId?.let { setCustomKey(AllowedCrashKey.PLAN_ID, it) }
        lockEnabled?.let { setCustomKey(AllowedCrashKey.LOCK_ENABLED, it) }
        role?.let { setCustomKey(AllowedCrashKey.ROLE, it) }
    }

    fun logBreadcrumb(tag: String) {
        if (!_isCollectionEnabled.value) return
        val activeBackend = backend ?: return
        val cleanTag = CrashLogScrubber.scrubAreaTag(tag)
        activeBackend.logBreadcrumb(cleanTag)
    }

    /**
     * Records a privacy-scrubbed non-fatal error for high-level failure areas
     * (Firestore operation failures, PDF generation failures, Play Billing verification errors,
     * backup/restore errors, startup safety fallback).
     *
     * Always logs locally into [MaskedErrorLog], even when Crashlytics reporting is disabled.
     * Never call inside per-student loops.
     */
    fun recordNonFatal(throwable: Throwable, area: String) {
        if (throwable is CancellationException) return
        val cleanArea = CrashLogScrubber.scrubAreaTag(area)
        runCatching {
            MaskedErrorLog.record(
                throwable = throwable,
                area = cleanArea
            )
        }
        if (!_isCollectionEnabled.value) return
        val activeBackend = backend ?: return
        val scrubbedException = CrashLogScrubber.scrubThrowable(throwable, cleanArea)
        activeBackend.logBreadcrumb("non_fatal:$cleanArea")
        activeBackend.recordException(scrubbedException)
    }

    /**
     * Debug-only test crash action wired to Developer Debug Tools in Settings.
     * Strictly no-op in release builds (`!BuildConfig.DEBUG`).
     */
    fun triggerDebugTestCrash() {
        if (!BuildConfig.DEBUG) return
        throw RuntimeException("Debug test crash triggered from Developer Debug Tools (zero PII)")
    }
}
