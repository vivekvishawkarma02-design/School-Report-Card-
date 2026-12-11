package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runtime status of Firebase App Check in the main School Report Card app.
 * Defaults to [OFF] until Firebase Remote Config flag `app_check_enabled` is explicitly flipped `true`.
 */
enum class AppCheckStatus(val wireValue: String) {
    OFF("OFF"),
    ON("ON"),
    ERROR("ERROR")
}

data class AppCheckDiagnosticState(
    val status: AppCheckStatus = AppCheckStatus.OFF,
    val remoteFlagEnabled: Boolean = false,
    val providerLabel: String = AppCheckPolicy.PROVIDER_NONE,
    val buildModeLabel: String = if (BuildConfig.DEBUG) "DEBUG" else "RELEASE",
    val detailMessage: String = "Disabled by Remote Config default (app_check_enabled = false).",
    val checkedAtMs: Long = 0L
)

/**
 * Pure, JVM-testable policy & state evaluator for Firebase App Check readiness.
 */
object AppCheckPolicy {
    const val REMOTE_CONFIG_KEY: String = "app_check_enabled"
    const val DEFAULT_ENABLED: Boolean = false

    const val PROVIDER_NONE: String = "None (disabled)"
    const val PROVIDER_DEBUG: String = "DebugAppCheckProviderFactory"
    const val PROVIDER_PLAY_INTEGRITY: String = "PlayIntegrityAppCheckProviderFactory"

    fun expectedProviderLabel(isDebugBuild: Boolean): String =
        if (isDebugBuild) PROVIDER_DEBUG else PROVIDER_PLAY_INTEGRITY

    fun evaluate(
        remoteFlagEnabled: Boolean,
        isDebugBuild: Boolean,
        installAttempted: Boolean = false,
        installErrorMessage: String? = null,
        checkedAtMs: Long = 0L
    ): AppCheckDiagnosticState {
        val buildLabel = if (isDebugBuild) "DEBUG" else "RELEASE"
        if (!remoteFlagEnabled) {
            return AppCheckDiagnosticState(
                status = AppCheckStatus.OFF,
                remoteFlagEnabled = false,
                providerLabel = PROVIDER_NONE,
                buildModeLabel = buildLabel,
                detailMessage = "Remote Config '$REMOTE_CONFIG_KEY' is false (default OFF). App Check provider not installed.",
                checkedAtMs = checkedAtMs
            )
        }
        val provider = expectedProviderLabel(isDebugBuild)
        if (!installErrorMessage.isNullOrBlank()) {
            return AppCheckDiagnosticState(
                status = AppCheckStatus.ERROR,
                remoteFlagEnabled = true,
                providerLabel = provider,
                buildModeLabel = buildLabel,
                detailMessage = "App Check init failed safely (app continues running): ${installErrorMessage.take(180)}",
                checkedAtMs = checkedAtMs
            )
        }
        return AppCheckDiagnosticState(
            status = if (installAttempted) AppCheckStatus.ON else AppCheckStatus.OFF,
            remoteFlagEnabled = true,
            providerLabel = if (installAttempted) provider else PROVIDER_NONE,
            buildModeLabel = buildLabel,
            detailMessage = if (installAttempted) {
                "App Check active using $provider ($buildLabel build)."
            } else {
                "Remote Config '$REMOTE_CONFIG_KEY' is true; awaiting provider installation."
            },
            checkedAtMs = checkedAtMs
        )
    }

    /**
     * Pure helper to execute a guarded provider installation callback, guaranteeing that any
     * exception is caught and mapped to [AppCheckStatus.ERROR] rather than crashing startup.
     */
    fun runGuardedInstall(
        remoteFlagEnabled: Boolean,
        isDebugBuild: Boolean,
        checkedAtMs: Long,
        installBlock: () -> Unit
    ): AppCheckDiagnosticState {
        if (!remoteFlagEnabled) {
            return evaluate(
                remoteFlagEnabled = false,
                isDebugBuild = isDebugBuild,
                installAttempted = false,
                checkedAtMs = checkedAtMs
            )
        }
        return try {
            installBlock()
            evaluate(
                remoteFlagEnabled = true,
                isDebugBuild = isDebugBuild,
                installAttempted = true,
                checkedAtMs = checkedAtMs
            )
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            evaluate(
                remoteFlagEnabled = true,
                isDebugBuild = isDebugBuild,
                installAttempted = true,
                installErrorMessage = safeMsg,
                checkedAtMs = checkedAtMs
            )
        }
    }
}

/**
 * Main-app Firebase App Check readiness manager (DEFAULT OFF).
 *
 * - Reads Remote Config boolean key `app_check_enabled` (default `false`).
 * - Installs `DebugAppCheckProviderFactory` (via debug-only runtime class lookup so release APKs
 *   never ship the debug provider) in DEBUG builds, and `PlayIntegrityAppCheckProviderFactory` in
 *   RELEASE builds — ONLY when `app_check_enabled == true`.
 * - Never crashes on initialization or Remote Config failures.
 * - Never stores, reads, or logs debug tokens or secrets.
 */
object AppCheckManager {
    private const val TAG = "AppCheckManager"
    private const val DEBUG_FACTORY_CLASS =
        "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"

    private val providerInstalled = AtomicBoolean(false)
    private val _state = MutableStateFlow(
        AppCheckPolicy.evaluate(
            remoteFlagEnabled = AppCheckPolicy.DEFAULT_ENABLED,
            isDebugBuild = BuildConfig.DEBUG,
            checkedAtMs = 0L
        )
    )
    val state: StateFlow<AppCheckDiagnosticState> = _state.asStateFlow()

    fun initializeIfEnabled(context: Context) {
        val now = System.currentTimeMillis()
        try {
            if (FirebaseApp.getApps(context.applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(context.applicationContext)
            }
            if (FirebaseApp.getApps(context.applicationContext).isEmpty()) {
                _state.value = AppCheckPolicy.evaluate(
                    remoteFlagEnabled = false,
                    isDebugBuild = BuildConfig.DEBUG,
                    checkedAtMs = now
                ).copy(detailMessage = "FirebaseApp unavailable; App Check remains OFF.")
                return
            }

            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(
                mapOf(AppCheckPolicy.REMOTE_CONFIG_KEY to AppCheckPolicy.DEFAULT_ENABLED)
            )

            // Evaluate currently activated/cached flag first (fast, offline-safe, default false)
            applyFlagValue(remoteConfig.getBoolean(AppCheckPolicy.REMOTE_CONFIG_KEY))

            // Best-effort async fetch so flipping `app_check_enabled` in Firebase Console takes effect
            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { task ->
                    val flagNow = runCatching {
                        remoteConfig.getBoolean(AppCheckPolicy.REMOTE_CONFIG_KEY)
                    }.getOrDefault(AppCheckPolicy.DEFAULT_ENABLED)
                    if (!task.isSuccessful) {
                        Log.w(TAG, "Remote Config fetch skipped/failed; keeping App Check flag=$flagNow")
                    }
                    applyFlagValue(flagNow)
                }
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.w(TAG, "App Check readiness init caught safely: $safeMsg")
            _state.value = AppCheckDiagnosticState(
                status = AppCheckStatus.ERROR,
                remoteFlagEnabled = false,
                providerLabel = AppCheckPolicy.PROVIDER_NONE,
                buildModeLabel = if (BuildConfig.DEBUG) "DEBUG" else "RELEASE",
                detailMessage = "Remote Config / App Check init failed safely: ${safeMsg.take(180)}",
                checkedAtMs = now
            )
        }
    }

    private fun applyFlagValue(enabled: Boolean) {
        val now = System.currentTimeMillis()
        if (!enabled) {
            if (!providerInstalled.get()) {
                _state.value = AppCheckPolicy.evaluate(
                    remoteFlagEnabled = false,
                    isDebugBuild = BuildConfig.DEBUG,
                    installAttempted = false,
                    checkedAtMs = now
                )
            } else {
                // Provider was installed earlier in this process; reflect that flag is now false for next launch
                _state.value = AppCheckDiagnosticState(
                    status = AppCheckStatus.ON,
                    remoteFlagEnabled = false,
                    providerLabel = AppCheckPolicy.expectedProviderLabel(BuildConfig.DEBUG),
                    buildModeLabel = if (BuildConfig.DEBUG) "DEBUG" else "RELEASE",
                    detailMessage = "Flag flipped to false; App Check will turn OFF on next app restart.",
                    checkedAtMs = now
                )
            }
            return
        }

        if (providerInstalled.get()) {
            _state.value = AppCheckPolicy.evaluate(
                remoteFlagEnabled = true,
                isDebugBuild = BuildConfig.DEBUG,
                installAttempted = true,
                checkedAtMs = now
            )
            return
        }

        val result = AppCheckPolicy.runGuardedInstall(
            remoteFlagEnabled = true,
            isDebugBuild = BuildConfig.DEBUG,
            checkedAtMs = now
        ) {
            val factory = resolveProviderFactory(BuildConfig.DEBUG)
            Firebase.appCheck.installAppCheckProviderFactory(factory)
            providerInstalled.set(true)
        }
        _state.value = result
        if (result.status == AppCheckStatus.ERROR) {
            Log.w(TAG, result.detailMessage)
        }
    }

    private fun resolveProviderFactory(isDebugBuild: Boolean): AppCheckProviderFactory {
        if (!isDebugBuild) {
            return PlayIntegrityAppCheckProviderFactory.getInstance()
        }
        // Loaded reflectively so release APKs do not bundle or reference the debug App Check SDK.
        val clazz = Class.forName(DEBUG_FACTORY_CLASS)
        val instance = clazz.getMethod("getInstance").invoke(null)
        return instance as? AppCheckProviderFactory
            ?: error("DebugAppCheckProviderFactory.getInstance() did not return AppCheckProviderFactory")
    }
}
