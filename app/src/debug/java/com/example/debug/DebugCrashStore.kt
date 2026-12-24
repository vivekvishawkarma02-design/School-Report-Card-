package com.example.debug

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Debug-only crash report store writing strictly to app-private storage (`filesDir/debug_last_crash.txt`).
 *
 * Self-contained with zero dependency on Firebase, Ads, DataStore, or main-source repositories so
 * crashes occurring before or inside `Application.onCreate` / SDK init providers are still captured safely.
 */
object DebugCrashStore {
    const val CRASH_FILE_NAME = "debug_last_crash.txt"
    private const val MAX_REPORT_CHARS = 16_000

    private val emailRegex = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val phoneRegex = Regex("(?<!\\d)(?:\\+?91[\\s\\-]?)?[6-9]\\d{4}[\\s\\-]?\\d{5}(?!\\d)|\\+\\d[\\d\\s\\-]{8,14}\\d")
    private val aadhaarRegex = Regex("\\b[2-9]\\d{3}[\\s\\-]?\\d{4}[\\s\\-]?\\d{4}\\b")
    private val panRegex = Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b")
    private val firestorePathRegex = Regex(
        "\\b(organisations|schools|students|members|teachers|users|orgCodes|parentLinkCodes|driverLinkCodes|" +
            "childSummaries|busSummaries|feeReceipts|cashBookEntries|salaryMonthlyRecords)/([^/\\s,)\"']+)"
    )
    private val quotedStringRegex = Regex("(?:'[^'\\r\\n]{2,120}'|\"[^\"\\r\\n]{2,120}\")")
    private val longTokenRegex = Regex("(?<!\\[)\\b[A-Za-z0-9_-]{18,}\\b(?!\\])")
    private val exceptionNameRegex = Regex("^[A-Z][A-Za-z]{4,40}(?:Exception|Error)$")
    private val sixPlusDigitsRegex = Regex("\\d{6,}")
    private val aliasCodePattern = Regex("(?<!\\[)\\b[a-hj-np-z][0-9a-hj-np-z][0-9]{6}\\b(?!\\])")

    fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE_NAME)

    fun scrub(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw.trim()
        text = firestorePathRegex.replace(text) { m -> "${m.groupValues[1]}/[ID]" }
        text = emailRegex.replace(text, "[REDACTED_EMAIL]")
        text = panRegex.replace(text, "[REDACTED_PAN]")
        text = aadhaarRegex.replace(text, "[REDACTED_AADHAAR]")
        text = phoneRegex.replace(text, "[REDACTED_PHONE]")
        text = quotedStringRegex.replace(text, "'[REDACTED]'")
        text = aliasCodePattern.replace(text, "[REDACTED_CODE]")
        text = longTokenRegex.replace(text) { m ->
            if (exceptionNameRegex.matches(m.value)) m.value else "[REDACTED_ID]"
        }
        text = sixPlusDigitsRegex.replace(text, "[REDACTED_NUM]")
        return text
    }

    fun formatCrashReport(
        threadName: String,
        throwable: Throwable,
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val dateStr = try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date(timestampMs))
        } catch (_: Throwable) {
            timestampMs.toString()
        }
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        pw.println("Timestamp: $dateStr")
        pw.println("Thread: ${scrub(threadName).ifBlank { "unknown" }}")
        pw.println("Exception: ${throwable.javaClass.name}")
        val msg = scrub(throwable.message)
        if (msg.isNotBlank()) {
            pw.println("Message: ${msg.take(400)}")
        }
        pw.println()
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 4) {
            if (depth > 0) {
                pw.println("Caused by: ${current.javaClass.name}: ${scrub(current.message).take(240)}")
            }
            for (frame in current.stackTrace.take(45)) {
                pw.println("    at $frame")
            }
            current = current.cause
            depth++
        }
        pw.flush()
        return sw.toString().take(MAX_REPORT_CHARS)
    }

    fun saveCrash(
        context: Context,
        threadName: String,
        throwable: Throwable,
        timestampMs: Long = System.currentTimeMillis()
    ): Boolean {
        return try {
            val report = formatCrashReport(threadName, throwable, timestampMs)
            val file = crashFile(context)
            file.parentFile?.mkdirs()
            file.writeText(report, Charsets.UTF_8)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun hasPendingCrash(context: Context): Boolean {
        return try {
            val file = crashFile(context)
            file.exists() && file.isFile && file.length() > 0L
        } catch (_: Throwable) {
            false
        }
    }

    fun readLastCrash(context: Context): String? {
        return try {
            val file = crashFile(context)
            if (!file.exists() || !file.isFile) return null
            file.readText(Charsets.UTF_8).trim().ifEmpty { null }
        } catch (_: Throwable) {
            null
        }
    }

    fun clearLastCrash(context: Context): Boolean {
        return try {
            val file = crashFile(context)
            if (!file.exists()) true else file.delete()
        } catch (_: Throwable) {
            false
        }
    }
}
