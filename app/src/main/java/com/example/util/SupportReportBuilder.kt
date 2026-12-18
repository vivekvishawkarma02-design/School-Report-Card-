package com.example.util

/**
 * Pure immutable input describing current non-PII diagnostic state for [SupportReportBuilder].
 */
data class SupportReportState(
    val appVersionName: String,
    val appVersionCode: Int,
    val isDebugBuild: Boolean,
    val androidSdkInt: Int,
    val deviceModel: String,
    val languageTag: String,
    val themeTag: String,
    val planId: String,
    val lockEnabled: Boolean,
    val role: String,
    val isOnline: Boolean,
    val pendingWriteCount: Int? = null,
    val entries: List<MaskedErrorEntry> = emptyList(),
    val userNote: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Pure Kotlin builder that produces a user-reviewable, PII-free diagnostic summary
 * for copying or user-initiated email/share.
 */
object SupportReportBuilder {

    const val MAX_USER_NOTE_LENGTH = 280

    private val whitespaceRegex = Regex("\\s+")
    private val knownRoles = setOf(
        "OWNER",
        "ADMIN",
        "PRINCIPAL",
        "OFFICE_OPERATOR",
        "TEACHER",
        "STAFF",
        "DRIVER",
        "HELPER",
        "NONE"
    )

    fun build(state: SupportReportState): String {
        val cleanVersion = cleanDeviceOrMetaToken(state.appVersionName, maxLen = 24).ifBlank { "1.0" }
        val buildType = if (state.isDebugBuild) "debug" else "release"
        val cleanModel = cleanDeviceOrMetaToken(state.deviceModel, maxLen = 48).ifBlank { "Android" }
        val cleanLang = if (state.languageTag.trim().lowercase().startsWith("hi")) "hi" else "en"
        val cleanTheme = cleanDeviceOrMetaToken(state.themeTag, maxLen = 24).lowercase().ifBlank { "light" }
        val cleanPlan = CrashLogScrubber.scrubPlanIdValue(state.planId)
        val cleanLock = if (state.lockEnabled) "Yes" else "No"
        val cleanRole = sanitizeRole(state.role)
        val networkLabel = if (state.isOnline) "Online" else "Offline"
        val pendingLabel = state.pendingWriteCount?.coerceAtLeast(0)?.toString() ?: "N/A"
        val generatedIst = formatIstTimestamp(state.generatedAtMs)

        val recentEntries = state.entries.takeLast(MaskedErrorLog.MAX_ENTRIES)
        val cleanUserNote = scrubUserNote(state.userNote)

        return buildString {
            appendLine("School Report Card - Support Diagnostics")
            appendLine("Generated (IST): $generatedIst")
            appendLine("App Version: $cleanVersion (${state.appVersionCode})")
            appendLine("Build Type: $buildType")
            appendLine("Android SDK: ${state.androidSdkInt}")
            appendLine("Device Model: $cleanModel")
            appendLine("Language: $cleanLang")
            appendLine("Theme: $cleanTheme")
            appendLine("Plan: $cleanPlan")
            appendLine("App Lock: $cleanLock")
            appendLine("Role: $cleanRole")
            appendLine("Network: $networkLabel")
            appendLine("Pending Offline Writes: $pendingLabel")
            appendLine()
            appendLine("Recent Masked Errors (${recentEntries.size}):")
            if (recentEntries.isEmpty()) {
                appendLine("- None")
            } else {
                recentEntries.forEach { entry ->
                    val ist = formatIstTimestamp(entry.timestampMs)
                    val code = MaskedErrorLog.sanitizeErrorCode(entry.errorCode)
                    val area = CrashLogScrubber.scrubAreaTag(entry.area)
                    val hint = MaskedErrorLog.scrubHint(entry.hint)
                    if (hint.isNotBlank()) {
                        appendLine("- [$ist] $code ($area): $hint")
                    } else {
                        appendLine("- [$ist] $code ($area)")
                    }
                }
            }
            if (cleanUserNote.isNotBlank()) {
                appendLine()
                appendLine("User Note:")
                appendLine(cleanUserNote)
            }
        }.trimEnd()
    }

    fun scrubUserNote(rawNote: String?): String {
        if (rawNote.isNullOrBlank()) return ""
        val scrubbed = CrashLogScrubber.scrubText(rawNote)
        val singleLine = whitespaceRegex.replace(scrubbed, " ").trim()
        return singleLine.take(MAX_USER_NOTE_LENGTH).trim()
    }

    internal fun sanitizeRole(rawRole: String?): String {
        val normalized = rawRole.orEmpty().trim().uppercase()
        return when {
            normalized in knownRoles -> normalized
            normalized.isBlank() -> "NONE"
            else -> "OTHER"
        }
    }

    internal fun formatIstTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "Unknown time"
        return PdfTypographyAndMoneyHelper.istDateTime(epochMs).ifBlank { "Unknown time" }
    }

    private fun cleanDeviceOrMetaToken(raw: String, maxLen: Int): String {
        val scrubbed = CrashLogScrubber.scrubText(raw)
        return whitespaceRegex.replace(scrubbed, " ").trim().take(maxLen)
    }
}
