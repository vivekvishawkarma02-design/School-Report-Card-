package com.example.util

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * AndroidX [BiometricPrompt] implementation of [LockAuthenticator].
 *
 * - API 30+: uses `BIOMETRIC_WEAK or DEVICE_CREDENTIAL` (or `DEVICE_CREDENTIAL` on retry).
 * - API 24–29: verifies [KeyguardManager.isDeviceSecure] and configures
 *   `setDeviceCredentialAllowed(true)` fallback.
 * - Never stores or prompts for a custom in-app PIN.
 */
class BiometricLockAuthenticator(
    context: Context
) : LockAuthenticator {

    private val appContext: Context = context.applicationContext

    override fun checkCapability(): DeviceCredentialCapability {
        val keyguard = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isKeyguardSecure = keyguard?.isDeviceSecure == true

        val biometricManager = try {
            BiometricManager.from(appContext)
        } catch (_: Throwable) {
            null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && biometricManager != null) {
            val status = biometricManager.canAuthenticate(
                Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL
            )
            return when (status) {
                BiometricManager.BIOMETRIC_SUCCESS -> DeviceCredentialCapability.SECURE_READY
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                    if (isKeyguardSecure) DeviceCredentialCapability.SECURE_READY
                    else DeviceCredentialCapability.NO_SCREEN_LOCK
                }
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE,
                BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> {
                    if (isKeyguardSecure) DeviceCredentialCapability.SECURE_READY
                    else DeviceCredentialCapability.HARDWARE_UNAVAILABLE
                }
                else -> {
                    if (isKeyguardSecure) DeviceCredentialCapability.SECURE_READY
                    else DeviceCredentialCapability.NO_SCREEN_LOCK
                }
            }
        }

        // API 24–29 fallback: KeyguardManager.isDeviceSecure covers PIN / Pattern / Password + Biometric
        if (isKeyguardSecure) {
            return DeviceCredentialCapability.SECURE_READY
        }

        val bioStatus = biometricManager?.canAuthenticate(Authenticators.BIOMETRIC_WEAK)
        return when (bioStatus) {
            BiometricManager.BIOMETRIC_SUCCESS -> DeviceCredentialCapability.SECURE_READY
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> DeviceCredentialCapability.HARDWARE_UNAVAILABLE
            else -> DeviceCredentialCapability.NO_SCREEN_LOCK
        }
    }

    @Suppress("DEPRECATION")
    override fun authenticate(
        activity: FragmentActivity?,
        preferDeviceCredentialOnly: Boolean,
        isHindi: Boolean,
        onResult: (BiometricAuthResult) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onResult(
                BiometricAuthResult.HardwareError(
                    errorCode = BiometricPrompt.ERROR_HW_UNAVAILABLE,
                    messageEn = "Unlock screen is not ready. Please tap Unlock again.",
                    messageHi = "अनलॉक स्क्रीन तैयार नहीं है। कृपया 'अनलॉक करें' फिर से दबाएँ।",
                    canRetryWithDeviceCredential = true
                )
            )
            return
        }

        val capability = checkCapability()
        if (capability == DeviceCredentialCapability.NO_SCREEN_LOCK) {
            onResult(
                BiometricAuthResult.NotEnrolled(
                    messageEn = AppLockController.NO_SCREEN_LOCK_GUIDANCE_EN,
                    messageHi = AppLockController.NO_SCREEN_LOCK_GUIDANCE_HI
                )
            )
            return
        }

        try {
            val executor = ContextCompat.getMainExecutor(activity)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(BiometricAuthResult.Success)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_CANCELED -> {
                            onResult(BiometricAuthResult.Cancelled)
                        }
                        BiometricPrompt.ERROR_LOCKOUT -> {
                            onResult(
                                BiometricAuthResult.Lockout(
                                    messageEn = "Too many attempts. Use your phone PIN / Pattern or wait 30 seconds.",
                                    messageHi = "कई बार गलत प्रयास हुआ। फ़ोन पिन / पैटर्न का उपयोग करें या 30 सेकंड प्रतीक्षा करें।"
                                )
                            )
                        }
                        BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> {
                            onResult(
                                BiometricAuthResult.Lockout(
                                    messageEn = "Biometric sensor locked. Please unlock using your phone PIN, pattern, or password.",
                                    messageHi = "बायोमेट्रिक सेंसर लॉक है। कृपया फ़ोन के पिन, पैटर्न या पासवर्ड से अनलॉक करें।"
                                )
                            )
                        }
                        BiometricPrompt.ERROR_NO_BIOMETRICS,
                        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> {
                            if (checkCapability() == DeviceCredentialCapability.NO_SCREEN_LOCK) {
                                onResult(
                                    BiometricAuthResult.NotEnrolled(
                                        messageEn = AppLockController.NO_SCREEN_LOCK_GUIDANCE_EN,
                                        messageHi = AppLockController.NO_SCREEN_LOCK_GUIDANCE_HI
                                    )
                                )
                            } else {
                                onResult(
                                    BiometricAuthResult.HardwareError(
                                        errorCode = errorCode,
                                        messageEn = "Biometric unavailable. Tap 'Use PIN / Pattern' to unlock.",
                                        messageHi = "बायोमेट्रिक उपलब्ध नहीं है। खोलने के लिए 'पिन / पैटर्न का उपयोग करें' दबाएँ।",
                                        canRetryWithDeviceCredential = true
                                    )
                                )
                            }
                        }
                        else -> {
                            onResult(
                                BiometricAuthResult.HardwareError(
                                    errorCode = errorCode,
                                    messageEn = "Could not verify fingerprint/face. You can retry or use your phone PIN / Pattern.",
                                    messageHi = "फ़िंगरप्रिंट/फेस सत्यापित नहीं हो सका। पुनः प्रयास करें या फ़ोन पिन / पैटर्न का उपयोग करें।",
                                    canRetryWithDeviceCredential = true
                                )
                            )
                        }
                    }
                }
            }

            val prompt = BiometricPrompt(activity, executor, callback)
            val title = if (isHindi) "School Report Card अनलॉक करें" else "Unlock School Report Card"
            val subtitle = if (isHindi) {
                "फ़ोन के फ़िंगरप्रिंट, फेस अनलॉक, पिन या पैटर्न का उपयोग करें"
            } else {
                "Use your phone's fingerprint, face unlock, PIN, or pattern"
            }

            val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setConfirmationRequired(false)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val allowed = if (preferDeviceCredentialOnly) {
                    Authenticators.DEVICE_CREDENTIAL
                } else {
                    Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL
                }
                promptInfoBuilder.setAllowedAuthenticators(allowed)
            } else {
                promptInfoBuilder.setDeviceCredentialAllowed(true)
            }

            prompt.authenticate(promptInfoBuilder.build())
        } catch (t: Throwable) {
            CrashReporter.recordNonFatal(t, "biometric_prompt_launch")
            onResult(
                BiometricAuthResult.HardwareError(
                    errorCode = BiometricPrompt.ERROR_HW_UNAVAILABLE,
                    messageEn = "Could not open the system unlock prompt. Please try again.",
                    messageHi = "सिस्टम अनलॉक प्रॉम्प्ट नहीं खुल सका। कृपया पुनः प्रयास करें।",
                    canRetryWithDeviceCredential = true
                )
            )
        }
    }
}
