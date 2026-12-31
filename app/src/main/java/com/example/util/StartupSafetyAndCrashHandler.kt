package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme
import com.google.firebase.FirebaseApp
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StartupSafetyManager {
    const val FIREBASE_NOT_CONFIGURED_MESSAGE =
        "Firebase is not configured in this build. Install the build made with google-services.json."

    private const val CRASH_FILE_NAME = "last_crash_stacktrace.txt"

    @Volatile
    private var handlerInstalled = false

    fun isFirebaseConfigured(context: Context): Boolean {
        return try {
            !FirebaseApp.getApps(context).isEmpty()
        } catch (_: Throwable) {
            false
        }
    }

    fun installGlobalExceptionHandler(context: Context) {
        if (handlerInstalled) return
        synchronized(this) {
            if (handlerInstalled) return
            val appContext = context.applicationContext ?: context
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            if (previousHandler is AppUncaughtExceptionHandler) {
                handlerInstalled = true
                return
            }
            Thread.setDefaultUncaughtExceptionHandler(
                AppUncaughtExceptionHandler(appContext, previousHandler)
            )
            handlerInstalled = true
        }
    }

    private class AppUncaughtExceptionHandler(
        private val appContext: Context,
        private val previousHandler: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            try {
                saveCrashStackTrace(appContext, thread.name, throwable)
                MaskedErrorLog.record(
                    throwable = throwable,
                    area = "uncaught_crash",
                    context = appContext
                )
            } catch (_: Throwable) {
                // Ignore secondary failures while writing crash report
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun formatStackTrace(threadName: String, throwable: Throwable, timestampMs: Long = System.currentTimeMillis()): String {
        val dateStr = try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date(timestampMs))
        } catch (_: Throwable) {
            timestampMs.toString()
        }
        val scrubbedMessage = CrashLogScrubber.scrubText(throwable.message)
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        pw.println("Timestamp: $dateStr")
        pw.println("Thread: $threadName")
        pw.println("Exception: ${throwable.javaClass.name}: $scrubbedMessage")
        pw.println()
        val scrubbedThrowable = CrashLogScrubber.scrubThrowable(throwable, "uncaught")
        scrubbedThrowable.printStackTrace(pw)
        pw.flush()
        return sw.toString()
    }

    fun saveCrashStackTrace(
        context: Context,
        threadName: String,
        throwable: Throwable,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val text = formatStackTrace(threadName, throwable, timestampMs)
        val file = File(context.filesDir, CRASH_FILE_NAME)
        file.writeText(text, Charsets.UTF_8)
    }

    fun readLastCrashStackTrace(context: Context): String? {
        return try {
            val file = File(context.filesDir, CRASH_FILE_NAME)
            if (file.exists() && file.isFile) {
                val content = file.readText(Charsets.UTF_8).trim()
                content.ifEmpty { null }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun clearLastCrashStackTrace(context: Context) {
        try {
            val file = File(context.filesDir, CRASH_FILE_NAME)
            if (file.exists()) {
                file.delete()
            }
        } catch (_: Throwable) {
            // Ignore
        }
    }

    fun copyToClipboard(context: Context, text: String): Boolean {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Crash Stack Trace", text))
            clipboard != null
        } catch (_: Throwable) {
            false
        }
    }

    fun shareStackTrace(context: Context, text: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "School Report Card - Crash Report")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Crash Report").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            AppLockController.notifyGlobalOverlaySheetLaunched("crash_share_sheet")
            context.startActivity(chooser)
        } catch (_: Throwable) {
            // Ignore if no activity can handle share intent
        }
    }
}

@Composable
fun FirebaseNotConfiguredScreen(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("firebase_not_configured_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(spacing.xl),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                intensity = GlassIntensity.Prominent,
                tintOverride = colors.negativeAmountContainer,
                borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.lg)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = com.example.domain.i18n.suiteUiStr(
                            com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi",
                            "Firebase कॉन्फ़िगर नहीं है",
                            "Firebase not configured"
                        ),
                        tint = colors.negativeAmount,
                        modifier = Modifier.size(48.dp)
                    )
                    AdaptiveTitleText(
                        text = "Setup Required",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.negativeAmount
                    )
                    Text(
                        text = StartupSafetyManager.FIREBASE_NOT_CONFIGURED_MESSAGE,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("firebase_not_configured_text")
                    )
                }
            }
        }
    }
}

@Composable
fun LastCrashReportScreen(
    stackTrace: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var copiedNotice by remember { mutableStateOf(false) }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("last_crash_report_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            GlassTopBar(
                title = "Last Crash Stack Trace",
                subtitle = "Copy or share this report, then continue",
                navigationIcon = Icons.Default.BugReport,
                navigationContentDescription = "Crash report",
                onNavigationClick = onDismiss,
                applyStatusBarInsets = false
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                AdaptiveActionRow(
                    actions = listOf(
                        AdaptiveActionItem(
                            id = "copy",
                            label = if (copiedNotice) "Copied" else "Copy",
                            icon = Icons.Default.ContentCopy,
                            variant = GlassButtonVariant.Primary,
                            testTag = "crash_copy_button",
                            onClick = {
                                StartupSafetyManager.copyToClipboard(context, stackTrace)
                                copiedNotice = true
                            }
                        ),
                        AdaptiveActionItem(
                            id = "share",
                            label = "Share",
                            icon = Icons.Default.Share,
                            variant = GlassButtonVariant.Secondary,
                            testTag = "crash_share_button",
                            onClick = {
                                StartupSafetyManager.shareStackTrace(context, stackTrace)
                            }
                        ),
                        AdaptiveActionItem(
                            id = "continue",
                            label = "Continue",
                            variant = GlassButtonVariant.Secondary,
                            testTag = "crash_dismiss_button",
                            onClick = onDismiss
                        )
                    )
                )

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    intensity = GlassIntensity.Subtle
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = stackTrace,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = colors.textSecondary,
                            modifier = Modifier.testTag("crash_stacktrace_text")
                        )
                    }
                }
            }
        }
    }
}
