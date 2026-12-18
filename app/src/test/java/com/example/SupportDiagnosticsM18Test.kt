package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.OfflinePrefsStore
import com.example.ui.HelpAndLegalScreen
import com.example.ui.SettingsSecurityAndCrashDiagnosticsCard
import com.example.ui.SupportDiagnosticsContext
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.theme.SchoolAppTheme
import com.example.util.AppLockController
import com.example.util.BiometricAuthResult
import com.example.util.CrashReporter
import com.example.util.CrashReportingBackend
import com.example.util.DeviceCredentialCapability
import com.example.util.LockAuthenticator
import com.example.util.MaskedErrorEntry
import com.example.util.MaskedErrorLog
import com.example.util.PdfTypographyAndMoneyHelper
import com.example.util.SupportReportBuilder
import com.example.util.SupportReportState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private class RecordingCrashBackend : CrashReportingBackend {
    val setCollectionCalls = mutableListOf<Boolean>()
    val breadcrumbs = mutableListOf<String>()
    val recordedExceptions = mutableListOf<Throwable>()
    val stringKeys = mutableMapOf<String, String>()
    val booleanKeys = mutableMapOf<String, Boolean>()

    override fun setCollectionEnabled(enabled: Boolean) {
        setCollectionCalls.add(enabled)
    }

    override fun setCustomKey(key: String, value: String) {
        stringKeys[key] = value
    }

    override fun setCustomKey(key: String, value: Boolean) {
        booleanKeys[key] = value
    }

    override fun logBreadcrumb(message: String) {
        breadcrumbs.add(message)
    }

    override fun recordException(throwable: Throwable) {
        recordedExceptions.add(throwable)
    }
}

private class NoOpLockAuthenticator : LockAuthenticator {
    override fun checkCapability(): DeviceCredentialCapability = DeviceCredentialCapability.SECURE_READY

    override fun authenticate(
        activity: FragmentActivity?,
        preferDeviceCredentialOnly: Boolean,
        isHindi: Boolean,
        onResult: (BiometricAuthResult) -> Unit
    ) {
        onResult(BiometricAuthResult.Success)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupportDiagnosticsM18Test {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var prefsStore: OfflinePrefsStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefsStore = OfflinePrefsStore(context)
        prefsStore.clearAll()
        MaskedErrorLog.init(context)
        MaskedErrorLog.clear(context)
    }

    @After
    fun tearDown() {
        MaskedErrorLog.clear(context)
    }

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(5) {
            val current = dir
            if (current != null && File(current, "app/src/main/java").isDirectory) {
                return current
            }
            dir = current?.parentFile
        }
        error("Could not locate repository root")
    }

    // D1: MaskedErrorLog FIFO 20, scrubbing, restart persistence, clear()
    @Test
    fun d1_maskedErrorLog_enforcesFifo20_scrubsPii_survivesRestart_andClears() {
        val sampleTsBase = 1_766_000_000_000L
        repeat(25) { index ->
            MaskedErrorLog.record(
                throwable = IllegalStateException(
                    "Entry $index failed at organisations/org_0123456789abcdef/students/stu_9876543210abcdef " +
                        "parent$index@example.com phone +91 9876543210 aadhaar 2345 5678 9012 id AbCdEfGhIjKlMnOpQrSt$index\nsecond line"
                ),
                area = "sync_area_$index",
                timestampMs = sampleTsBase + index * 1_000L,
                context = context
            )
        }

        val immediate = MaskedErrorLog.readEntries(context)
        assertEquals(20, immediate.size)
        assertEquals("sync_area_5", immediate.first().area)
        assertEquals("sync_area_24", immediate.last().area)

        immediate.forEach { entry ->
            assertTrue("Hint must be <= 120 chars", entry.hint.length <= MaskedErrorLog.MAX_HINT_LENGTH)
            assertFalse("Hint must be one line", entry.hint.contains('\n'))
            assertFalse("Must strip email/@", entry.hint.contains("@"))
            assertFalse("Must strip phone", entry.hint.contains("9876543210"))
            assertFalse("Must strip Aadhaar", entry.hint.contains("2345 5678 9012"))
            assertFalse("Must strip organisations/", entry.hint.contains("organisations/"))
            assertFalse("Must strip doc ID", entry.hint.contains("org_0123456789abcdef"))
            assertFalse("Must strip 20+ char ID", entry.hint.contains("AbCdEfGhIjKlMnOpQrSt"))
        }

        // Simulate cold process restart by clearing the in-memory cache
        MaskedErrorLog.resetInMemoryCacheForTest()
        val reloaded = MaskedErrorLog.readEntries(context)
        assertEquals(immediate, reloaded)

        // Clear wipes both memory and disk
        MaskedErrorLog.clear(context)
        MaskedErrorLog.resetInMemoryCacheForTest()
        assertTrue(MaskedErrorLog.readEntries(context).isEmpty())
    }

    // D2: SupportReportBuilder scrubs PII/IDs, formats IST, respects 280-char userNote
    @Test
    fun d2_supportReportBuilder_containsZeroPiiOrLongIds_formatsIst_andCapsNoteAt280() {
        val sampleTimeMs = 1_765_963_800_000L // Deterministic positive epoch ms
        val expectedIst = PdfTypographyAndMoneyHelper.istDateTime(sampleTimeMs)
        assertTrue("Expected non-blank IST datetime", expectedIst.isNotBlank())

        val longCleanNote = ("Sync button stalls after receipt print. ").repeat(12) +
            "contact me@school.in phone 9876543210 org organisations/org_abcdef1234567890 token AbCdEfGhIjKlMnOpQrSt99"
        val noteOnlyLong = ("Sync check failed after fee screen opened. ").repeat(10)

        val report = SupportReportBuilder.build(
            SupportReportState(
                appVersionName = "2.4.1",
                appVersionCode = 42,
                isDebugBuild = false,
                androidSdkInt = 35,
                deviceModel = "Pixel 8",
                languageTag = "hi",
                themeTag = "dark",
                planId = "vikas",
                lockEnabled = true,
                role = "OWNER",
                isOnline = false,
                pendingWriteCount = 3,
                entries = listOf(
                    MaskedErrorEntry(
                        timestampMs = sampleTimeMs,
                        errorCode = "PERMISSION_DENIED",
                        area = "fee_receipt_save",
                        hint = "user@test.in 9876543210 organisations/abc12345678901234567 doc_0123456789abcdefghij"
                    )
                ),
                userNote = longCleanNote,
                generatedAtMs = sampleTimeMs
            )
        )

        assertFalse("Report must contain zero @", report.contains("@"))
        assertFalse("Report must contain zero 10+ digit runs", Regex("\\d{10,}").containsMatchIn(report))
        assertFalse("Report must contain zero organisations/", report.contains("organisations/"))
        assertFalse(
            "Report must contain zero 20+ char IDs",
            Regex("\\b[A-Za-z0-9_-]{20,}\\b").containsMatchIn(report)
        )
        assertTrue("Report must include version", report.contains("2.4.1 (42)"))
        assertTrue("Report must include device model", report.contains("Pixel 8"))
        assertTrue("Report must include role", report.contains("OWNER"))
        assertTrue("Report must include plan", report.contains("vikas"))
        assertTrue("Report must include IST timestamp", report.contains(expectedIst))
        assertTrue("Report must include entry error code", report.contains("PERMISSION_DENIED"))

        val truncatedNoteReport = SupportReportBuilder.build(
            SupportReportState(
                appVersionName = "2.4.1",
                appVersionCode = 42,
                isDebugBuild = false,
                androidSdkInt = 35,
                deviceModel = "Pixel 8",
                languageTag = "en",
                themeTag = "light",
                planId = "aarambh",
                lockEnabled = false,
                role = "ADMIN",
                isOnline = true,
                pendingWriteCount = 0,
                entries = emptyList(),
                userNote = noteOnlyLong,
                generatedAtMs = sampleTimeMs
            )
        )
        val userNoteSection = truncatedNoteReport.substringAfter("User Note:\n").trim()
        assertEquals(SupportReportBuilder.MAX_USER_NOTE_LENGTH, userNoteSection.length)
    }

    // D3: Help screen card + bottom sheet at 320dp, fontScale 1.3f, Hindi, Copy & Clear
    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun d3_helpScreen_opensReportSheet_copyWritesClipboard_clearEmptiesPreview_buttonsAtLeast48dp() {
        MaskedErrorLog.record(
            throwable = IllegalStateException("Test fault parent@test.in 9876543210"),
            area = "receipt_sync",
            errorCodeOverride = "PERMISSION_DENIED",
            timestampMs = 1_765_963_800_000L,
            context = context
        )
        val feedback = FeedbackController()

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    AppFeedbackHost(controller = feedback, isHindi = true) {
                        Box(modifier = Modifier.width(320.dp).fillMaxSize()) {
                            HelpAndLegalScreen(
                                isHindi = true,
                                onBack = {},
                                onOpenLegalDoc = {},
                                diagnosticsContext = SupportDiagnosticsContext(
                                    planId = "vikas",
                                    role = "OWNER",
                                    isOnline = true,
                                    pendingWriteCount = 1,
                                    lockEnabled = true,
                                    isDarkTheme = false
                                )
                            )
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("help_and_legal_list").performScrollToNode(
            hasTestTag("help_report_problem_button")
        )
        composeRule.onNodeWithTag("help_report_problem_card").assertIsDisplayed()
        composeRule.onNodeWithTag("help_report_problem_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("support_report_preview_text").assertIsDisplayed()
        composeRule.onNodeWithTag("support_report_copy_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("support_report_share_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("support_report_clear_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)

        // Copy places the scrubbed report on clipboard
        composeRule.onNodeWithTag("support_report_copy_button").performClick()
        composeRule.waitForIdle()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertNotNull(copiedText)
        assertTrue("Copied report must include error code", copiedText.contains("PERMISSION_DENIED"))
        assertFalse("Copied report must contain zero PII phone", copiedText.contains("9876543210"))
        assertFalse("Copied report must contain zero PII email", copiedText.contains("@"))

        // Clear empties local diagnostics and updates the preview
        composeRule.onNodeWithTag("support_report_clear_button").performClick()
        composeRule.waitForIdle()
        assertTrue("MaskedErrorLog must be cleared", MaskedErrorLog.readEntries(context).isEmpty())

        composeRule.onNodeWithTag("support_report_copy_button").performClick()
        composeRule.waitForIdle()
        val clearedCopy = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(clearedCopy.contains("Recent Masked Errors (0):"))
        assertTrue(clearedCopy.contains("- None"))
    }

    // D4: Crash switch toggles backend once per click, skips Crashlytics when OFF, keeps local MaskedErrorLog
    @Test
    fun d4_crashSwitch_callsBackendSetterAndStopsRemoteCallsWhileKeepingLocalLog() {
        val fakeBackend = RecordingCrashBackend()
        CrashReporter.installBackendForTest(fakeBackend, initialEnabled = true)
        val lockController = AppLockController(
            prefsStore = prefsStore,
            authenticator = NoOpLockAuthenticator(),
            clockMs = { 10_000L }
        )
        val feedback = FeedbackController()

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                CompositionLocalProvider(LocalAppLockController provides lockController) {
                    SettingsSecurityAndCrashDiagnosticsCard(
                        appLockController = lockController,
                        offlinePrefs = prefsStore,
                        fragmentActivity = null,
                        feedbackController = feedback,
                        isHindi = true
                    )
                }
            }
        }

        // Initial ON -> Toggle OFF
        assertEquals(listOf(true), fakeBackend.setCollectionCalls)
        composeRule.onNodeWithTag("settings_crash_reporting_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(true, false), fakeBackend.setCollectionCalls)

        // When OFF: CrashReporter.recordNonFatal must NOT hit Crashlytics backend,
        // but MUST still write scrubbed entry to local MaskedErrorLog
        CrashReporter.recordNonFatal(
            RuntimeException("Network dropped for staff@school.in phone 9876543210"),
            area = "offline_sync_worker"
        )
        CrashReporter.logBreadcrumb("ignored_when_disabled")
        assertEquals(0, fakeBackend.recordedExceptions.size)
        assertEquals(0, fakeBackend.breadcrumbs.size)

        val localEntries = MaskedErrorLog.readEntries(context)
        assertEquals(1, localEntries.size)
        assertEquals("offline_sync_worker", localEntries.first().area)
        assertFalse(localEntries.first().hint.contains("9876543210"))
        assertFalse(localEntries.first().hint.contains("@"))

        // Toggle back ON -> calls setter once with true
        composeRule.onNodeWithTag("settings_crash_reporting_switch").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(true, false, true), fakeBackend.setCollectionCalls)
    }

    // D3b: Share fallback copies to clipboard when no mail/share app resolves ACTION_SEND
    @Test
    fun d3b_shareSupportReport_fallsBackToClipboardWhenNoShareActivityExists() {
        val sampleReport = "School Report Card - Support Diagnostics\nApp Version: 1.0 (1)"
        val outcome = com.example.ui.shareSupportReportOrFallbackCopy(
            context = context,
            reportText = sampleReport,
            subject = "Support Report",
            chooserTitle = "Share support report"
        )
        assertEquals(com.example.ui.SupportShareOutcome.FALLBACK_COPIED, outcome)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(sampleReport, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    // D5: Source scan for new M18 files (no Log.d/i/w/e/v/wtf outside BuildConfig.DEBUG, no printStackTrace, no AlertDialog()
    @Test
    fun d5_m18Sources_containNoUnguardedLogNoPrintStackTraceNoAlertDialog() {
        val repoRoot = resolveRepoRoot()
        val logCallRegex = Regex("\\bLog\\.(?:v|d|i|w|e|wtf)\\(")
        val newFiles = listOf(
            "app/src/main/java/com/example/util/MaskedErrorLog.kt",
            "app/src/main/java/com/example/util/SupportReportBuilder.kt",
            "app/src/main/java/com/example/ui/SupportReportSheet.kt"
        )
        val allTouchedUiAndUtilFiles = newFiles + listOf(
            "app/src/main/java/com/example/util/CrashReporter.kt",
            "app/src/main/java/com/example/ui/HelpAndLegalScreen.kt",
            "app/src/main/java/com/example/ui/SettingsSecurityAndCrashCard.kt"
        )

        newFiles.forEach { rel ->
            val lines = File(repoRoot, rel).readLines()
            lines.forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (logCallRegex.containsMatchIn(trimmed) && !trimmed.contains("BuildConfig.DEBUG")) {
                    val prevDebugGuard = lines.getOrNull(idx - 1)?.contains("BuildConfig.DEBUG") == true
                    assertTrue(
                        "$rel:${idx + 1} must not contain Log.* outside BuildConfig.DEBUG guard",
                        prevDebugGuard
                    )
                }
                assertFalse(
                    "$rel:${idx + 1} must not call printStackTrace",
                    trimmed.contains("printStackTrace")
                )
            }
        }

        allTouchedUiAndUtilFiles.forEach { rel ->
            val content = File(repoRoot, rel).readText()
            assertFalse("$rel must never contain AlertDialog(", content.contains("AlertDialog("))
        }
    }
}
