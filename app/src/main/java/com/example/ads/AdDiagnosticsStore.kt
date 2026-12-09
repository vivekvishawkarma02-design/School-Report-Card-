package com.example.ads

import android.util.Log
import com.example.BuildConfig
import com.example.domain.AdDiagnosticStage
import com.example.domain.AdFormat
import com.example.domain.AdFormatDiagnostic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Debug-only diagnostics & Logcat store for all ad formats.
 * PRIVACY GUARANTEE: Logs and status lines NEVER include user IDs, emails, phone numbers,
 * school names, or student records — strictly technical ad lifecycle signals.
 * In release builds, Log.w is compiled out / no-oped and status rows are never displayed.
 */
object AdDiagnosticsStore {

    private val _diagnostics = MutableStateFlow<Map<AdFormat, AdFormatDiagnostic>>(
        AdFormat.entries.associateWith { fmt ->
            AdFormatDiagnostic(
                format = fmt,
                stage = AdDiagnosticStage.HIDDEN,
                reason = "IDLE"
            )
        }
    )
    val diagnostics: StateFlow<Map<AdFormat, AdFormatDiagnostic>> = _diagnostics.asStateFlow()

    fun logEvent(format: AdFormat, event: String) {
        if (!BuildConfig.DEBUG) return
        try {
            Log.w(format.logTag, event)
        } catch (_: Throwable) {
            // Safe in pure JVM unit tests where android.util.Log is stubbed
        }
    }

    fun recordEligible(format: AdFormat, detail: String = "") {
        val msg = if (detail.isNotBlank()) "ELIGIBLE $detail" else "ELIGIBLE"
        logEvent(format, msg)
        update(
            AdFormatDiagnostic(
                format = format,
                stage = AdDiagnosticStage.ELIGIBLE,
                reason = detail,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun recordHidden(format: AdFormat, reason: String, detail: String = "") {
        val logText = if (detail.isNotBlank()) "HIDDEN reason=$reason $detail" else "HIDDEN reason=$reason"
        logEvent(format, logText)
        update(
            AdFormatDiagnostic(
                format = format,
                stage = AdDiagnosticStage.HIDDEN,
                reason = reason,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun recordLoading(format: AdFormat, widthDp: Int = 0, heightDp: Int = 0, detail: String = "") {
        val sizePart = if (widthDp > 0 && heightDp > 0) "size=${widthDp}x${heightDp}dp" else ""
        logEvent(format, listOf("LOADING", sizePart, detail).filter { it.isNotBlank() }.joinToString(" "))
        update(
            AdFormatDiagnostic(
                format = format,
                stage = AdDiagnosticStage.LOADING,
                widthDp = widthDp,
                heightDp = heightDp,
                reason = detail,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun recordLoaded(format: AdFormat, widthDp: Int = 0, heightDp: Int = 0, detail: String = "") {
        val sizePart = if (widthDp > 0 && heightDp > 0) "size=${widthDp}x${heightDp}dp" else ""
        logEvent(format, listOf("LOADED", sizePart, detail).filter { it.isNotBlank() }.joinToString(" "))
        update(
            AdFormatDiagnostic(
                format = format,
                stage = AdDiagnosticStage.LOADED,
                widthDp = widthDp,
                heightDp = heightDp,
                reason = detail,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun recordFailed(
        format: AdFormat,
        errorCode: Int?,
        errorMessage: String,
        errorDomain: String = "",
        detail: String = ""
    ) {
        val sanitizedMsg = errorMessage.trim().take(120)
        val domainPart = if (errorDomain.isNotBlank()) "domain=$errorDomain" else ""
        logEvent(
            format,
            listOf("FAILED", "code=${errorCode ?: -1}", domainPart, "msg=$sanitizedMsg", detail)
                .filter { it.isNotBlank() }
                .joinToString(" ")
        )
        update(
            AdFormatDiagnostic(
                format = format,
                stage = AdDiagnosticStage.FAILED,
                errorCode = errorCode,
                errorMessage = sanitizedMsg,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun recordImpression(format: AdFormat, detail: String = "") {
        logEvent(format, if (detail.isNotBlank()) "IMPRESSION $detail" else "IMPRESSION")
    }

    fun resetForTest() {
        _diagnostics.value = AdFormat.entries.associateWith { fmt ->
            AdFormatDiagnostic(format = fmt, stage = AdDiagnosticStage.HIDDEN, reason = "IDLE")
        }
    }

    private fun update(snapshot: AdFormatDiagnostic) {
        _diagnostics.update { current ->
            current + (snapshot.format to snapshot)
        }
    }
}
