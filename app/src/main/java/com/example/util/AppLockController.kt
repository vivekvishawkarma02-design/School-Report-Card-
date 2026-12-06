package com.example.util

import androidx.fragment.app.FragmentActivity
import com.example.data.cloud.OfflinePrefsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

/**
 * Grace delay options before the app re-locks after going to background.
 */
enum class AppLockGraceDelay(
    val seconds: Int,
    val labelEn: String,
    val labelHi: String
) {
    IMMEDIATELY(0, "Immediately", "तुरंत"),
    SECONDS_30(30, "30 s", "30 सेकंड"),
    MINUTES_2(120, "2 min", "2 मिनट"),
    MINUTES_5(300, "5 min", "5 मिनट");

    val millis: Long get() = seconds * 1_000L

    companion object {
        fun fromSeconds(seconds: Int): AppLockGraceDelay =
            entries.firstOrNull { it.seconds == seconds } ?: SECONDS_30
    }
}

enum class DeviceCredentialCapability {
    SECURE_READY,
    NO_SCREEN_LOCK,
    HARDWARE_UNAVAILABLE
}

sealed interface BiometricAuthResult {
    data object Success : BiometricAuthResult
    data object Cancelled : BiometricAuthResult
    data class HardwareError(
        val errorCode: Int,
        val messageEn: String,
        val messageHi: String,
        val canRetryWithDeviceCredential: Boolean = true
    ) : BiometricAuthResult
    data class Lockout(
        val messageEn: String,
        val messageHi: String
    ) : BiometricAuthResult
    data class NotEnrolled(
        val messageEn: String,
        val messageHi: String
    ) : BiometricAuthResult
}

interface LockAuthenticator {
    fun checkCapability(): DeviceCredentialCapability
    fun authenticate(
        activity: FragmentActivity?,
        preferDeviceCredentialOnly: Boolean = false,
        isHindi: Boolean = true,
        onResult: (BiometricAuthResult) -> Unit
    )
}

data class AppLockUiState(
    val isEnabled: Boolean = false,
    val graceDelay: AppLockGraceDelay = AppLockGraceDelay.SECONDS_30,
    val isLocked: Boolean = false,
    val isAuthenticating: Boolean = false,
    val authErrorEn: String? = null,
    val authErrorHi: String? = null,
    val canRetryDeviceCredential: Boolean = false,
    val deviceCapability: DeviceCredentialCapability = DeviceCredentialCapability.SECURE_READY
)

/**
 * Process-local state machine for Optional App Lock (Task Q1-b).
 *
 * - Default is OFF (`isEnabled = false`).
 * - Turning ON requires one successful authentication via [requestEnableAppLock]; if no
 *   screen lock / biometric is enrolled on the device, stays OFF and returns guidance.
 * - When enabled, starts locked on cold start / after process death (`isLocked = true`).
 * - On background -> foreground transitions, locks only if the elapsed time exceeds
 *   [AppLockGraceDelay.millis] (or immediately when [AppLockGraceDelay.IMMEDIATELY] is set)
 *   AND no in-app overlay sheet (Play Billing, Google Sign-In, file picker, share chooser)
 *   is currently active.
 * - Sign-out from the lock screen cleanly resets the lock state and invokes the sign-out callback.
 */
class AppLockController(
    private val prefsStore: OfflinePrefsStore,
    private val authenticator: LockAuthenticator,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val initialEnabled = prefsStore.isAppLockEnabled()
    private val initialGrace = AppLockGraceDelay.fromSeconds(
        prefsStore.getAppLockGracePeriodSeconds(OfflinePrefsStore.DEFAULT_APP_LOCK_GRACE_SECONDS)
    )
    private val initialCapability = authenticator.checkCapability()

    private val _uiState = MutableStateFlow(
        AppLockUiState(
            isEnabled = initialEnabled && initialCapability != DeviceCredentialCapability.NO_SCREEN_LOCK,
            graceDelay = initialGrace,
            isLocked = initialEnabled && initialCapability != DeviceCredentialCapability.NO_SCREEN_LOCK,
            deviceCapability = initialCapability
        )
    )
    val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

    private var backgroundedAtMs: Long? = null
    private var activeOverlaySheetTag: String? = null
    private var externalIntentLaunchedAtMs: Long? = null

    init {
        if (initialEnabled && initialCapability == DeviceCredentialCapability.NO_SCREEN_LOCK) {
            // Phone screen lock was removed outside the app; disable cleanly so user is not locked out.
            prefsStore.setAppLockEnabled(false)
        }
        activeInstanceRef.set(this)
    }

    fun refreshDeviceCapability(): DeviceCredentialCapability {
        val capability = authenticator.checkCapability()
        val current = _uiState.value
        if (current.isEnabled && capability == DeviceCredentialCapability.NO_SCREEN_LOCK) {
            prefsStore.setAppLockEnabled(false)
            _uiState.value = current.copy(
                isEnabled = false,
                isLocked = false,
                isAuthenticating = false,
                deviceCapability = capability
            )
        } else {
            _uiState.value = current.copy(deviceCapability = capability)
        }
        return capability
    }

    /**
     * Attempts to turn ON App Lock.
     * Requires one successful authentication before persisting `isEnabled = true`.
     */
    fun requestEnableAppLock(
        activity: FragmentActivity?,
        isHindi: Boolean = true,
        onResult: (enabled: Boolean, messageEn: String, messageHi: String) -> Unit
    ) {
        val capability = refreshDeviceCapability()
        if (capability == DeviceCredentialCapability.NO_SCREEN_LOCK) {
            prefsStore.setAppLockEnabled(false)
            _uiState.value = _uiState.value.copy(
                isEnabled = false,
                isLocked = false,
                deviceCapability = capability
            )
            onResult(
                false,
                NO_SCREEN_LOCK_GUIDANCE_EN,
                NO_SCREEN_LOCK_GUIDANCE_HI
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            isAuthenticating = true,
            authErrorEn = null,
            authErrorHi = null
        )

        authenticator.authenticate(
            activity = activity,
            preferDeviceCredentialOnly = false,
            isHindi = isHindi
        ) { result ->
            when (result) {
                is BiometricAuthResult.Success -> {
                    prefsStore.setAppLockEnabled(true)
                    backgroundedAtMs = null
                    _uiState.value = _uiState.value.copy(
                        isEnabled = true,
                        isLocked = false,
                        isAuthenticating = false,
                        authErrorEn = null,
                        authErrorHi = null,
                        canRetryDeviceCredential = false
                    )
                    onResult(
                        true,
                        "App lock enabled for this device.",
                        "इस फ़ोन के लिए ऐप लॉक चालू हो गया।"
                    )
                }
                is BiometricAuthResult.Cancelled -> {
                    prefsStore.setAppLockEnabled(false)
                    _uiState.value = _uiState.value.copy(
                        isEnabled = false,
                        isLocked = false,
                        isAuthenticating = false
                    )
                    onResult(
                        false,
                        "Authentication cancelled. App lock remains off.",
                        "प्रमाणीकरण रद्द किया गया। ऐप लॉक बंद रखा गया है।"
                    )
                }
                is BiometricAuthResult.NotEnrolled -> {
                    prefsStore.setAppLockEnabled(false)
                    _uiState.value = _uiState.value.copy(
                        isEnabled = false,
                        isLocked = false,
                        isAuthenticating = false,
                        deviceCapability = DeviceCredentialCapability.NO_SCREEN_LOCK
                    )
                    onResult(false, result.messageEn, result.messageHi)
                }
                is BiometricAuthResult.Lockout -> {
                    prefsStore.setAppLockEnabled(false)
                    _uiState.value = _uiState.value.copy(
                        isEnabled = false,
                        isLocked = false,
                        isAuthenticating = false
                    )
                    onResult(false, result.messageEn, result.messageHi)
                }
                is BiometricAuthResult.HardwareError -> {
                    prefsStore.setAppLockEnabled(false)
                    _uiState.value = _uiState.value.copy(
                        isEnabled = false,
                        isLocked = false,
                        isAuthenticating = false
                    )
                    onResult(false, result.messageEn, result.messageHi)
                }
            }
        }
    }

    fun disableAppLock() {
        prefsStore.setAppLockEnabled(false)
        backgroundedAtMs = null
        activeOverlaySheetTag = null
        externalIntentLaunchedAtMs = null
        _uiState.value = _uiState.value.copy(
            isEnabled = false,
            isLocked = false,
            isAuthenticating = false,
            authErrorEn = null,
            authErrorHi = null,
            canRetryDeviceCredential = false
        )
    }

    fun setGraceDelay(delay: AppLockGraceDelay) {
        prefsStore.setAppLockGracePeriodSeconds(delay.seconds)
        _uiState.value = _uiState.value.copy(graceDelay = delay)
    }

    /**
     * Marks that an in-app overlay sheet (Play Billing purchase sheet, Google Sign-In sheet,
     * photo/file picker, or share chooser) is currently showing so transient activity pause/stop
     * does not trigger the lock screen while the sheet is open.
     */
    fun notifyOverlaySheetLaunched(tag: String = "overlay_sheet") {
        activeOverlaySheetTag = tag
        externalIntentLaunchedAtMs = clockMs()
    }

    /**
     * Marks that an external intent (e.g. WhatsApp, PDF print/share, browser link) was launched
     * from inside the app. Returning within the configured grace window (or minimum external
     * return window when grace > 0) keeps the session unlocked.
     */
    fun notifyExternalIntentLaunched(tag: String = "external_intent") {
        externalIntentLaunchedAtMs = clockMs()
    }

    fun onAppBackgrounded() {
        if (!_uiState.value.isEnabled) return
        if (backgroundedAtMs == null) {
            backgroundedAtMs = clockMs()
        }
    }

    fun onAppForegrounded() {
        val capability = refreshDeviceCapability()
        val current = _uiState.value
        if (!current.isEnabled || capability == DeviceCredentialCapability.NO_SCREEN_LOCK) {
            backgroundedAtMs = null
            activeOverlaySheetTag = null
            externalIntentLaunchedAtMs = null
            return
        }
        if (current.isLocked) {
            backgroundedAtMs = null
            activeOverlaySheetTag = null
            externalIntentLaunchedAtMs = null
            return
        }

        val now = clockMs()
        val bgAt = backgroundedAtMs
        backgroundedAtMs = null

        // 1. If an in-app overlay sheet (Play Billing, Google Sign-In, file picker, share sheet)
        // was launched and just returned to foreground, never lock.
        if (activeOverlaySheetTag != null) {
            activeOverlaySheetTag = null
            externalIntentLaunchedAtMs = null
            return
        }

        if (bgAt == null) return
        val elapsedMs = (now - bgAt).coerceAtLeast(0L)
        val graceMs = current.graceDelay.millis

        // 2. If an external intent (WhatsApp / PDF / share) was launched from inside the app,
        // returning inside the grace window (or within 30s if default grace is active) stays unlocked.
        val extLaunchedAt = externalIntentLaunchedAtMs
        externalIntentLaunchedAtMs = null
        if (extLaunchedAt != null) {
            val effectiveGraceMs = if (graceMs > 0L) graceMs else EXTERNAL_INTENT_IMMEDIATE_SAFE_WINDOW_MS
            if (elapsedMs <= effectiveGraceMs) {
                return
            }
        }

        // 3. Standard background duration check against configured grace delay.
        val shouldLock = if (current.graceDelay == AppLockGraceDelay.IMMEDIATELY) {
            true
        } else {
            elapsedMs >= graceMs
        }

        if (shouldLock) {
            _uiState.value = current.copy(
                isLocked = true,
                isAuthenticating = false,
                authErrorEn = null,
                authErrorHi = null,
                canRetryDeviceCredential = false
            )
        }
    }

    fun lockNowForSessionIfEnabled() {
        val capability = refreshDeviceCapability()
        val current = _uiState.value
        if (!current.isEnabled || capability == DeviceCredentialCapability.NO_SCREEN_LOCK) return
        _uiState.value = current.copy(
            isLocked = true,
            isAuthenticating = false,
            authErrorEn = null,
            authErrorHi = null,
            canRetryDeviceCredential = false
        )
    }

    /**
     * Triggers the system biometric / device credential prompt to unlock the app.
     */
    fun promptUnlock(
        activity: FragmentActivity?,
        preferDeviceCredentialOnly: Boolean = false,
        isHindi: Boolean = true,
        onUnlocked: (() -> Unit)? = null
    ) {
        val current = _uiState.value
        if (!current.isLocked || current.isAuthenticating) return

        val capability = refreshDeviceCapability()
        if (capability == DeviceCredentialCapability.NO_SCREEN_LOCK) {
            // Screen lock was removed in Android Settings; unlock cleanly.
            onUnlocked?.invoke()
            return
        }

        _uiState.value = _uiState.value.copy(
            isAuthenticating = true,
            authErrorEn = null,
            authErrorHi = null
        )

        authenticator.authenticate(
            activity = activity,
            preferDeviceCredentialOnly = preferDeviceCredentialOnly,
            isHindi = isHindi
        ) { result ->
            when (result) {
                is BiometricAuthResult.Success -> {
                    backgroundedAtMs = null
                    activeOverlaySheetTag = null
                    externalIntentLaunchedAtMs = null
                    _uiState.value = _uiState.value.copy(
                        isLocked = false,
                        isAuthenticating = false,
                        authErrorEn = null,
                        authErrorHi = null,
                        canRetryDeviceCredential = false
                    )
                    onUnlocked?.invoke()
                }
                is BiometricAuthResult.Cancelled -> {
                    _uiState.value = _uiState.value.copy(
                        isLocked = true,
                        isAuthenticating = false,
                        authErrorEn = "Unlock cancelled. Tap Unlock to try again.",
                        authErrorHi = "अनलॉक रद्द हो गया। फिर से प्रयास करने के लिए 'अनलॉक करें' दबाएँ।",
                        canRetryDeviceCredential = true
                    )
                }
                is BiometricAuthResult.Lockout -> {
                    _uiState.value = _uiState.value.copy(
                        isLocked = true,
                        isAuthenticating = false,
                        authErrorEn = result.messageEn,
                        authErrorHi = result.messageHi,
                        canRetryDeviceCredential = true
                    )
                }
                is BiometricAuthResult.HardwareError -> {
                    _uiState.value = _uiState.value.copy(
                        isLocked = true,
                        isAuthenticating = false,
                        authErrorEn = result.messageEn,
                        authErrorHi = result.messageHi,
                        canRetryDeviceCredential = result.canRetryWithDeviceCredential
                    )
                }
                is BiometricAuthResult.NotEnrolled -> {
                    prefsStore.setAppLockEnabled(false)
                    _uiState.value = _uiState.value.copy(
                        isEnabled = false,
                        isLocked = false,
                        isAuthenticating = false,
                        authErrorEn = null,
                        authErrorHi = null,
                        deviceCapability = DeviceCredentialCapability.NO_SCREEN_LOCK
                    )
                    onUnlocked?.invoke()
                }
            }
        }
    }

    /**
     * Escape hatch on the lock screen: signs out of the current Google account and disables
     * the device lock so another authorised user or the Owner can sign in cleanly.
     */
    fun onSignOutFromLockScreen(onSignOut: () -> Unit) {
        disableAppLock()
        onSignOut()
    }

    companion object {
        const val NO_SCREEN_LOCK_GUIDANCE_EN =
            "No screen lock is set on this phone. Please set a fingerprint, face unlock, PIN, or pattern in your phone's Settings first."
        const val NO_SCREEN_LOCK_GUIDANCE_HI =
            "कृपया पहले फ़ोन की सेटिंग (Settings → Security) में फ़िंगरप्रिंट, फेस अनलॉक, पिन या पैटर्न सेट करें।"

        private const val EXTERNAL_INTENT_IMMEDIATE_SAFE_WINDOW_MS = 30_000L

        private val activeInstanceRef = AtomicReference<AppLockController?>(null)

        fun notifyGlobalOverlaySheetLaunched(tag: String = "overlay_sheet") {
            activeInstanceRef.get()?.notifyOverlaySheetLaunched(tag)
        }

        fun notifyGlobalExternalIntentLaunched(tag: String = "external_intent") {
            activeInstanceRef.get()?.notifyExternalIntentLaunched(tag)
        }
    }
}
