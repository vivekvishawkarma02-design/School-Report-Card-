package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.domain.WhatsAppPhoneNormalizer
import com.example.domain.WhatsAppPrivacySanitizer
import java.io.File

sealed interface WhatsAppLaunchResult {
    data class Launched(val packageName: String, val isBusiness: Boolean) : WhatsAppLaunchResult
    data class NotInstalled(val reason: String) : WhatsAppLaunchResult
}

data class WhatsAppAvailability(
    val hasStandardWhatsApp: Boolean,
    val hasBusinessWhatsApp: Boolean
) {
    val preferredPackage: String?
        get() = when {
            hasStandardWhatsApp -> WhatsAppIntentLauncher.PKG_WHATSAPP
            hasBusinessWhatsApp -> WhatsAppIntentLauncher.PKG_WHATSAPP_BUSINESS
            else -> null
        }

    val isAnyInstalled: Boolean
        get() = hasStandardWhatsApp || hasBusinessWhatsApp
}

/**
 * Single Android launcher for WhatsApp / WhatsApp Business deep links (`wa.me`),
 * `FileProvider` PDF/image attachments (`ACTION_SEND`), clipboard copy, and system share fallback.
 */
object WhatsAppIntentLauncher {
    const val PKG_WHATSAPP = "com.whatsapp"
    const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    fun checkAvailability(context: Context): WhatsAppAvailability {
        val pm = context.packageManager
        return WhatsAppAvailability(
            hasStandardWhatsApp = isPackageInstalled(pm, PKG_WHATSAPP),
            hasBusinessWhatsApp = isPackageInstalled(pm, PKG_WHATSAPP_BUSINESS)
        )
    }

    @Suppress("DEPRECATION")
    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
            } else {
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openWhatsAppChat(
        context: Context,
        waMeDigits: String,
        messageText: String
    ): WhatsAppLaunchResult {
        val sanitized = WhatsAppPrivacySanitizer.sanitizeOutgoingText(messageText)
        val url = WhatsAppPhoneNormalizer.buildWaMeUrl(waMeDigits, sanitized)
        val uri = Uri.parse(url)
        val availability = checkAvailability(context)
        val candidates = buildList {
            if (availability.hasStandardWhatsApp) add(PKG_WHATSAPP)
            if (availability.hasBusinessWhatsApp) add(PKG_WHATSAPP_BUSINESS)
        }
        for (pkg in candidates) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) {
                return WhatsAppLaunchResult.Launched(
                    packageName = pkg,
                    isBusiness = pkg == PKG_WHATSAPP_BUSINESS
                )
            }
        }
        return WhatsAppLaunchResult.NotInstalled(
            "WhatsApp or WhatsApp Business is not installed on this device."
        )
    }

    fun shareTextDirectToWhatsApp(
        context: Context,
        messageText: String
    ): WhatsAppLaunchResult {
        val sanitized = WhatsAppPrivacySanitizer.sanitizeOutgoingText(messageText)
        val availability = checkAvailability(context)
        val candidates = buildList {
            if (availability.hasStandardWhatsApp) add(PKG_WHATSAPP)
            if (availability.hasBusinessWhatsApp) add(PKG_WHATSAPP_BUSINESS)
        }
        for (pkg in candidates) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, sanitized)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) {
                return WhatsAppLaunchResult.Launched(
                    packageName = pkg,
                    isBusiness = pkg == PKG_WHATSAPP_BUSINESS
                )
            }
        }
        return WhatsAppLaunchResult.NotInstalled(
            "WhatsApp or WhatsApp Business is not installed on this device."
        )
    }

    fun shareFileToWhatsApp(
        context: Context,
        file: File,
        mimeType: String,
        caption: String = "",
        waMeDigitsOptional: String? = null
    ): WhatsAppLaunchResult {
        val providerFile = ensureFileInProviderCache(context, file)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", providerFile)
        val sanitizedCaption = WhatsAppPrivacySanitizer.sanitizeOutgoingText(caption)
        val availability = checkAvailability(context)
        val candidates = buildList {
            if (availability.hasStandardWhatsApp) add(PKG_WHATSAPP)
            if (availability.hasBusinessWhatsApp) add(PKG_WHATSAPP_BUSINESS)
        }
        for (pkg in candidates) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (sanitizedCaption.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, sanitizedCaption)
                }
                if (!waMeDigitsOptional.isNullOrBlank()) {
                    putExtra("jid", "$waMeDigitsOptional@s.whatsapp.net")
                }
                setPackage(pkg)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(context, intent)) {
                return WhatsAppLaunchResult.Launched(
                    packageName = pkg,
                    isBusiness = pkg == PKG_WHATSAPP_BUSINESS
                )
            }
        }
        return WhatsAppLaunchResult.NotInstalled(
            "WhatsApp or WhatsApp Business is not installed on this device."
        )
    }

    fun shareViaOtherApps(
        context: Context,
        text: String = "",
        file: File? = null,
        mimeType: String = "text/plain",
        chooserTitle: String = "Share"
    ): Boolean {
        val sanitized = WhatsAppPrivacySanitizer.sanitizeOutgoingText(text)
        val intent = if (file != null && file.exists()) {
            val providerFile = ensureFileInProviderCache(context, file)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", providerFile)
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (sanitized.isNotBlank()) {
                    putExtra(Intent.EXTRA_TEXT, sanitized)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, sanitized)
            }
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStartActivity(context, chooser)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val sanitized = WhatsAppPrivacySanitizer.sanitizeOutgoingText(text)
        cm.setPrimaryClip(ClipData.newPlainText(label, sanitized))
    }

    fun ensureFileInProviderCache(
        context: Context,
        source: File,
        nowMs: Long = System.currentTimeMillis()
    ): File {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val backupsDir = File(context.cacheDir, "backups").apply { mkdirs() }
        cleanupStaleShareCache(context, nowMs = nowMs)
        val canonSrc = source.canonicalFile
        val canonReportsPath = reportsDir.canonicalFile.path
        val canonBackupsPath = backupsDir.canonicalFile.path
        val inReports = canonSrc.path == canonReportsPath || canonSrc.path.startsWith(canonReportsPath + File.separator)
        val inBackups = canonSrc.path == canonBackupsPath || canonSrc.path.startsWith(canonBackupsPath + File.separator)
        if (inReports || inBackups) return source
        val safeName = sanitizeShareFileName(source.name)
        val copy = File(reportsDir, safeName)
        if (source.exists() && source.isFile) {
            source.copyTo(copy, overwrite = true)
        }
        return copy
    }

    internal fun sanitizeShareFileName(rawName: String): String {
        val base = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('.', '_', ' ')
            .take(96)
        return if (base.isEmpty()) "shared_report" else base
    }

    internal fun cleanupStaleShareCache(
        context: Context,
        maxAgeMs: Long = 24L * 60L * 60L * 1000L,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        var deleted = 0
        val cutoff = nowMs - maxAgeMs.coerceAtLeast(60_000L)
        listOf("reports", "backups", "timetables").forEach { sub ->
            val dir = File(context.cacheDir, sub)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { child ->
                    if (child.lastModified() in 1L until cutoff) {
                        val removed = if (child.isDirectory) child.deleteRecursively() else child.delete()
                        if (removed) deleted++
                    }
                }
            }
        }
        return deleted
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            AppLockController.notifyGlobalExternalIntentLaunched("whatsapp_or_share")
            context.startActivity(intent)
            true
        } catch (t: Exception) {
            CrashReporter.recordNonFatal(t, "whatsapp_intent_launch")
            false
        }
    }
}
