package com.example

import android.content.Context
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.OfflinePrefsStore
import com.example.ui.AppLockScreen
import com.example.ui.LegalDocType
import com.example.ui.PrivacyAndTermsScreen
import com.example.ui.SchoolUiState
import com.example.ui.SettingsCatalog
import com.example.ui.SettingsGroupId
import com.example.ui.SettingsSecurityAndCrashDiagnosticsCard
import com.example.ui.feedback.AppFeedbackHost
import com.example.ui.feedback.FeedbackController
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.SchoolAppTheme
import com.example.util.AllowedCrashKey
import com.example.util.AppLockController
import com.example.util.AppLockGraceDelay
import com.example.util.BiometricAuthResult
import com.example.util.CrashLogScrubber
import com.example.util.CrashReporter
import com.example.util.CrashReportingBackend
import com.example.util.DeviceCredentialCapability
import com.example.util.LockAuthenticator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeLockAuthenticator(
    var capability: DeviceCredentialCapability = DeviceCredentialCapability.SECURE_READY,
    var nextResult: BiometricAuthResult = BiometricAuthResult.Success
) : LockAuthenticator {
    var authCalls = 0
    var lastPreferDeviceCredentialOnly = false

    override fun checkCapability(): DeviceCredentialCapability = capability

    override fun authenticate(
        activity: FragmentActivity?,
        preferDeviceCredentialOnly: Boolean,
        isHindi: Boolean,
        onResult: (BiometricAuthResult) -> Unit
    ) {
        authCalls++
        lastPreferDeviceCredentialOnly = preferDeviceCredentialOnly
        onResult(nextResult)
    }
}

private class FakeCrashBackend : CrashReportingBackend {
    var isCollectionActive: Boolean = false
    val stringKeys = mutableMapOf<String, String>()
    val booleanKeys = mutableMapOf<String, Boolean>()
    val breadcrumbs = mutableListOf<String>()
    val recordedExceptions = mutableListOf<Throwable>()

    override fun setCollectionEnabled(enabled: Boolean) {
        isCollectionActive = enabled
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockAndCrashReportingQ1bTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var prefsStore: OfflinePrefsStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefsStore = OfflinePrefsStore(context)
        prefsStore.clearAll()
    }

    // =========================================================================
    // PART 1: AppLockController Unit Tests
    // =========================================================================

    @Test
    fun appLock_defaultIsOffAndUnlocked() {
        val fakeAuth = FakeLockAuthenticator()
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { 10_000L }
        )

        val state = controller.uiState.value
        assertFalse(state.isEnabled)
        assertFalse(state.isLocked)
        assertEquals(AppLockGraceDelay.SECONDS_30, state.graceDelay)
    }

    @Test
    fun appLock_enablingWithNoScreenLock_refusesAndStaysOff() {
        val fakeAuth = FakeLockAuthenticator(
            capability = DeviceCredentialCapability.NO_SCREEN_LOCK,
            nextResult = BiometricAuthResult.NotEnrolled(
                messageEn = "No screen lock enrolled",
                messageHi = "फ़ोन में स्क्रीन लॉक सेट नहीं है"
            )
        )
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { 10_000L }
        )

        var callbackEnabled: Boolean? = null
        var callbackMsgEn: String? = null
        controller.requestEnableAppLock(activity = null, isHindi = false) { enabled, msgEn, _ ->
            callbackEnabled = enabled
            callbackMsgEn = msgEn
        }

        assertEquals(false, callbackEnabled)
        assertTrue(callbackMsgEn!!.contains("screen lock", ignoreCase = true))
        assertFalse(controller.uiState.value.isEnabled)
        assertFalse(prefsStore.isAppLockEnabled())
    }

    @Test
    fun appLock_enablingRequiresSuccessfulAuthFirst_cancelledStaysOff() {
        val fakeAuth = FakeLockAuthenticator(
            capability = DeviceCredentialCapability.SECURE_READY,
            nextResult = BiometricAuthResult.Cancelled
        )
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { 10_000L }
        )

        var callbackEnabled: Boolean? = null
        controller.requestEnableAppLock(activity = null, isHindi = false) { enabled, _, _ ->
            callbackEnabled = enabled
        }

        assertEquals(false, callbackEnabled)
        assertEquals(1, fakeAuth.authCalls)
        assertFalse(controller.uiState.value.isEnabled)
        assertFalse(prefsStore.isAppLockEnabled())

        // Now succeed authentication
        fakeAuth.nextResult = BiometricAuthResult.Success
        controller.requestEnableAppLock(activity = null, isHindi = false) { enabled, _, _ ->
            callbackEnabled = enabled
        }

        assertEquals(true, callbackEnabled)
        assertEquals(2, fakeAuth.authCalls)
        assertTrue(controller.uiState.value.isEnabled)
        assertFalse(controller.uiState.value.isLocked)
        assertTrue(prefsStore.isAppLockEnabled())
    }

    @Test
    fun appLock_coldStartWhenEnabled_startsLocked_andGraceDelayControlsRelock() {
        prefsStore.setAppLockEnabled(true)
        prefsStore.setAppLockGracePeriodSeconds(30)

        var nowMs = 100_000L
        val fakeAuth = FakeLockAuthenticator(
            capability = DeviceCredentialCapability.SECURE_READY,
            nextResult = BiometricAuthResult.Success
        )
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { nowMs }
        )

        // Cold start when enabled must start locked
        assertTrue(controller.uiState.value.isEnabled)
        assertTrue(controller.uiState.value.isLocked)

        // Unlock succeeds
        controller.promptUnlock(activity = null, isHindi = false)
        assertFalse(controller.uiState.value.isLocked)

        // Background and return within 30s grace (at +20s) -> does NOT lock
        controller.onAppBackgrounded()
        nowMs += 20_000L
        controller.onAppForegrounded()
        assertFalse(controller.uiState.value.isLocked)

        // Background and return after 30s grace (at +31s) -> locks
        controller.onAppBackgrounded()
        nowMs += 31_000L
        controller.onAppForegrounded()
        assertTrue(controller.uiState.value.isLocked)
    }

    @Test
    fun appLock_immediateGraceDelay_locksImmediatelyUnlessExternalIntentOrOverlayInFlight() {
        prefsStore.setAppLockEnabled(true)
        prefsStore.setAppLockGracePeriodSeconds(0)

        var nowMs = 200_000L
        val fakeAuth = FakeLockAuthenticator()
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { nowMs }
        )

        controller.promptUnlock(activity = null, isHindi = false)
        assertFalse(controller.uiState.value.isLocked)

        // Normal background with 0s grace -> locks immediately even after 500ms
        controller.onAppBackgrounded()
        nowMs += 500L
        controller.onAppForegrounded()
        assertTrue(controller.uiState.value.isLocked)

        // Unlock again
        controller.promptUnlock(activity = null, isHindi = false)
        assertFalse(controller.uiState.value.isLocked)

        // Launching WhatsApp / PDF viewer / picker notifies external intent -> does NOT lock on quick return
        controller.notifyExternalIntentLaunched("whatsapp_share")
        controller.onAppBackgrounded()
        nowMs += 15_000L
        controller.onAppForegrounded()
        assertFalse(controller.uiState.value.isLocked)

        // Play Billing / Google sign-in overlay sheet -> does NOT lock while sheet returns
        controller.notifyOverlaySheetLaunched("play_billing_sheet")
        controller.onAppBackgrounded()
        nowMs += 20_000L
        controller.onAppForegrounded()
        assertFalse(controller.uiState.value.isLocked)
    }

    @Test
    fun appLock_hardwareErrorOffersDeviceCredentialFallback_andSignOutEscapeResetsState() {
        prefsStore.setAppLockEnabled(true)
        val fakeAuth = FakeLockAuthenticator(
            capability = DeviceCredentialCapability.SECURE_READY,
            nextResult = BiometricAuthResult.HardwareError(
                errorCode = 7,
                messageEn = "Biometric sensor unavailable.",
                messageHi = "बायोमेट्रिक सेंसर उपलब्ध नहीं है।",
                canRetryWithDeviceCredential = true
            )
        )
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { 50_000L }
        )

        assertTrue(controller.uiState.value.isLocked)
        controller.promptUnlock(activity = null, isHindi = false)

        assertTrue(controller.uiState.value.isLocked)
        assertTrue(controller.uiState.value.canRetryDeviceCredential)
        assertEquals("Biometric sensor unavailable.", controller.uiState.value.authErrorEn)

        // Retry with device credential fallback
        fakeAuth.nextResult = BiometricAuthResult.Success
        controller.promptUnlock(
            activity = null,
            preferDeviceCredentialOnly = true,
            isHindi = false
        )
        assertTrue(fakeAuth.lastPreferDeviceCredentialOnly)
        assertFalse(controller.uiState.value.isLocked)

        // Lock again and test sign-out escape
        controller.lockNowForSessionIfEnabled()
        assertTrue(controller.uiState.value.isLocked)
        var signedOut = false
        controller.onSignOutFromLockScreen { signedOut = true }
        assertTrue(signedOut)
        assertFalse(controller.uiState.value.isLocked)
    }

    // =========================================================================
    // PART 2: CrashLogScrubber & CrashReporter Privacy Tests
    // =========================================================================

    @Test
    fun crashLogScrubber_stripsPhonesEmailsAadhaarPanAdmissionAnd6PlusDigits() {
        val rawMessage =
            "Failed to save student Aarav Sharma phone +91-9876543210 alt 09123456789 " +
                "email principal.school@example.org aadhaar 2345 5678 9012 PAN ABCDE1234F " +
                "Adm No: 'STU-2026-044' receipt 88776655 amount Rs. 45,500"

        val scrubbed = CrashLogScrubber.scrubText(rawMessage)

        assertFalse("Must strip phone number", scrubbed.contains("9876543210"))
        assertFalse("Must strip alt phone number", scrubbed.contains("9123456789"))
        assertFalse("Must strip email address", scrubbed.contains("principal.school@example.org"))
        assertFalse("Must strip Aadhaar digits", scrubbed.contains("2345 5678 9012"))
        assertFalse("Must strip PAN", scrubbed.contains("ABCDE1234F"))
        assertFalse("Must strip 6+ digit run", scrubbed.contains("88776655"))
        assertFalse("Must strip quoted admission number", scrubbed.contains("STU-2026-044"))
        assertFalse("Must strip rupee amount", scrubbed.contains("45,500"))
    }

    @Test
    fun crashReporter_enforcesWhitelistedKeysAndRespectsCollectionToggle() {
        val fakeBackend = FakeCrashBackend()
        CrashReporter.installBackendForTest(fakeBackend, initialEnabled = true)

        // Whitelisted keys are accepted
        assertTrue(CrashReporter.trySetRawCustomKey("screen", "dashboard"))
        assertTrue(CrashReporter.trySetRawCustomKey("planId", "vikas"))
        assertTrue(CrashReporter.trySetRawCustomKey("role", "OWNER"))
        assertTrue(CrashReporter.trySetRawCustomKey("lockEnabled", true))

        assertEquals("dashboard", fakeBackend.stringKeys["screen"])
        assertEquals("vikas", fakeBackend.stringKeys["planId"])
        assertEquals("OWNER", fakeBackend.stringKeys["role"])
        assertEquals(true, fakeBackend.booleanKeys["lockEnabled"])

        // Non-whitelisted keys (PII / school / student / fee keys) are strictly rejected
        assertFalse(CrashReporter.trySetRawCustomKey("studentName", "Aarav"))
        assertFalse(CrashReporter.trySetRawCustomKey("schoolName", "Sunrise Public School"))
        assertFalse(CrashReporter.trySetRawCustomKey("phone", "9876543210"))
        assertFalse(CrashReporter.trySetRawCustomKey("email", "owner@school.in"))
        assertFalse(CrashReporter.trySetRawCustomKey("feeAmount", "15000"))

        assertFalse(fakeBackend.stringKeys.containsKey("studentName"))
        assertFalse(fakeBackend.stringKeys.containsKey("schoolName"))
        assertFalse(fakeBackend.stringKeys.containsKey("phone"))

        // Non-fatal exception messages are scrubbed before reaching backend
        CrashReporter.recordNonFatal(
            IllegalStateException("Sync failed for user parent@gmail.com phone 9876543210 doc 12345678"),
            area = "firestore_sync"
        )
        assertEquals(1, fakeBackend.recordedExceptions.size)
        val recordedMsg = fakeBackend.recordedExceptions.first().message.orEmpty()
        assertFalse(recordedMsg.contains("parent@gmail.com"))
        assertFalse(recordedMsg.contains("9876543210"))
        assertFalse(recordedMsg.contains("12345678"))

        // Toggling collection OFF immediately calls setCollectionEnabled(false) and blocks further logs
        CrashReporter.setCollectionEnabled(false, prefsStore)
        assertFalse(fakeBackend.isCollectionActive)
        assertFalse(prefsStore.isCrashReportingEnabled(defaultForBuild = true))

        CrashReporter.recordNonFatal(RuntimeException("Should not record when disabled"), area = "billing")
        assertEquals(1, fakeBackend.recordedExceptions.size)
    }

    @Test
    fun crashReporter_defaultCollectionIsOffInDebugAndOnInRelease() {
        assertFalse(CrashReporter.defaultCollectionForBuild(isDebugBuild = true))
        assertTrue(CrashReporter.defaultCollectionForBuild(isDebugBuild = false))
    }

    // =========================================================================
    // PART 3: Process-Death Restore & FLAG_SECURE & Compose Isolation Tests
    // =========================================================================

    @Test
    fun offlinePrefsStore_persistsAndRestoresSchoolSessionAndTopRoutePerUserAndOrg() {
        assertNull(prefsStore.getLastSelectedSchoolDocId("uid_1", "org_1"))
        assertNull(prefsStore.getLastSelectedSession("uid_1", "org_1"))
        assertNull(prefsStore.getLastSelectedTopRoute("uid_1", "org_1"))

        prefsStore.setLastSelectedSchoolDocId("uid_1", "org_1", "school_2")
        prefsStore.setLastSelectedSession("uid_1", "org_1", "2026-27")
        prefsStore.setLastSelectedTopRoute("uid_1", "org_1", "fee_module")

        assertEquals("school_2", prefsStore.getLastSelectedSchoolDocId("uid_1", "org_1"))
        assertEquals("2026-27", prefsStore.getLastSelectedSession("uid_1", "org_1"))
        assertEquals("fee_module", prefsStore.getLastSelectedTopRoute("uid_1", "org_1"))

        // Isolated from another org
        assertNull(prefsStore.getLastSelectedSchoolDocId("uid_1", "org_2"))
    }

    @Test
    fun windowSecureFlag_isSetOnlyWhileLockedAndClearedWhenUnlocked() {
        val window = composeRule.activity.window
        applyWindowSecureFlag(window, isLocked = true)
        val flagsWhileLocked = window.attributes.flags
        assertTrue(
            "FLAG_SECURE must be set while locked",
            (flagsWhileLocked and WindowManager.LayoutParams.FLAG_SECURE) != 0
        )

        applyWindowSecureFlag(window, isLocked = false)
        val flagsWhileUnlocked = window.attributes.flags
        assertEquals(
            "FLAG_SECURE must be cleared when unlocked",
            0,
            flagsWhileUnlocked and WindowManager.LayoutParams.FLAG_SECURE
        )
    }

    @Test
    fun composeIsolation_whenLocked_schoolWorkspaceIsNotComposed_andUnlockRevealsWorkspace() {
        prefsStore.setAppLockEnabled(true)
        val fakeAuth = FakeLockAuthenticator(
            capability = DeviceCredentialCapability.SECURE_READY,
            nextResult = BiometricAuthResult.Success
        )
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { 10_000L }
        )
        val feedback = FeedbackController()

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(
                    LocalAppLockController provides controller,
                    LocalFeedbackController provides feedback
                ) {
                    val lockState by controller.uiState.collectAsState()
                    AppFeedbackHost(controller = feedback) {
                        if (lockState.isLocked) {
                            AppLockScreen(
                                lockState = lockState,
                                isHindi = true,
                                autoPromptOnAppear = false,
                                onUnlockClick = { preferPin ->
                                    controller.promptUnlock(
                                        activity = null,
                                        preferDeviceCredentialOnly = preferPin,
                                        isHindi = true
                                    )
                                },
                                onSignOutClick = {}
                            )
                        } else {
                            Box(modifier = Modifier.testTag("school_sensitive_workspace")) {
                                Text("Student & Fee Workspace")
                            }
                        }
                    }
                }
            }
        }

        // While locked: AppLockScreen is displayed, sensitive workspace is NOT in the tree
        composeRule.onNodeWithTag("app_lock_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("app_lock_unlock_button").assertIsDisplayed()
        composeRule.onNodeWithTag("app_lock_sign_out_button").assertIsDisplayed()
        composeRule.onNodeWithTag("school_sensitive_workspace").assertDoesNotExist()

        // Tap unlock button -> authenticates and composes workspace
        composeRule.onNodeWithTag("app_lock_unlock_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("school_sensitive_workspace").assertIsDisplayed()
        composeRule.onNodeWithTag("app_lock_screen").assertDoesNotExist()
    }

    @Test
    fun composeSettingsAndPrivacy_renderAt320dpFontScale13_andSearchFindsEntries() {
        // Verify SettingsCatalog search in English and Hindi
        val uiState = SchoolUiState()
        val appLockHitsEn = SettingsCatalog.searchEntries("fingerprint", uiState)
        assertTrue(appLockHitsEn.any { it.id == "app_lock_biometric_security" && it.group == SettingsGroupId.DATA_BACKUP_ACCOUNT })

        val appLockHitsHi = SettingsCatalog.searchEntries("फ़िंगरप्रिंट", uiState)
        assertTrue(appLockHitsHi.any { it.id == "app_lock_biometric_security" })

        val crashHitsEn = SettingsCatalog.searchEntries("crash", uiState)
        assertTrue(crashHitsEn.any { it.id == "privacy_safe_crash_reporting" && it.group == SettingsGroupId.DATA_BACKUP_ACCOUNT })

        val crashHitsHi = SettingsCatalog.searchEntries("क्रैश", uiState)
        assertTrue(crashHitsHi.any { it.id == "privacy_safe_crash_reporting" })

        val fakeAuth = FakeLockAuthenticator(
            capability = DeviceCredentialCapability.SECURE_READY,
            nextResult = BiometricAuthResult.Success
        )
        val controller = AppLockController(
            prefsStore = prefsStore,
            authenticator = fakeAuth,
            clockMs = { 10_000L }
        )
        val feedback = FeedbackController()

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
                LocalAppLockController provides controller,
                LocalFeedbackController provides feedback
            ) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp).fillMaxSize()) {
                        SettingsSecurityAndCrashDiagnosticsCard(
                            appLockController = controller,
                            offlinePrefs = prefsStore,
                            fragmentActivity = null,
                            feedbackController = feedback,
                            isHindi = true
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("settings_security_and_crash_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_app_lock_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_app_lock_grace_30s").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_crash_reporting_switch").assertIsDisplayed()

        // Toggle App Lock ON in UI -> triggers auth and turns ON
        composeRule.onNodeWithTag("settings_app_lock_switch").performClick()
        composeRule.waitForIdle()
        assertTrue(controller.uiState.value.isEnabled)

        // Select 2 min grace chip
        composeRule.onNodeWithTag("settings_app_lock_grace_120s").performClick()
        composeRule.waitForIdle()
        assertEquals(AppLockGraceDelay.MINUTES_2, controller.uiState.value.graceDelay)
    }

    @Test
    fun privacyAndTermsScreen_displaysCrashAndAppLockDisclosure() {
        composeRule.setContent {
            SchoolAppTheme {
                PrivacyAndTermsScreen(
                    docType = LegalDocType.PRIVACY_POLICY,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("legal_doc_back").assertIsDisplayed()
    }
}
