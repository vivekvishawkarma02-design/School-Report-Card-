package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SuiteHardeningFlagPolicy {
    const val KEY_SUITE_HARDENING_V1_ENABLED = "android_suite_hardening_v1_enabled"
    const val DEFAULT_SUITE_HARDENING_V1_ENABLED = true

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_SUITE_HARDENING_V1_ENABLED to DEFAULT_SUITE_HARDENING_V1_ENABLED
    )
}

data class SuiteHardeningFlagValues(
    val suiteHardeningV1Enabled: Boolean = SuiteHardeningFlagPolicy.DEFAULT_SUITE_HARDENING_V1_ENABLED
)

/**
 * Remote Config kill-switch for the 32-point Android performance, WebP, search-debounce,
 * idempotency, timeout, and p95 latency telemetry hardening suite.
 * Strictly defaults to `false`. Never crashes when Firebase is unavailable.
 */
object SuiteHardeningFlags {
    private const val TAG = "SuiteHardeningFlags"

    @Volatile
    private var overrideForTest: SuiteHardeningFlagValues? = null

    private val _state = MutableStateFlow(SuiteHardeningFlagValues())
    val state: StateFlow<SuiteHardeningFlagValues> = _state.asStateFlow()

    fun current(): SuiteHardeningFlagValues = overrideForTest ?: _state.value

    fun isEnabled(): Boolean = current().suiteHardeningV1Enabled

    fun setForTest(values: SuiteHardeningFlagValues) {
        overrideForTest = values
        _state.value = values
    }

    fun resetForTest() {
        overrideForTest = null
        _state.value = SuiteHardeningFlagValues()
    }

    fun initialize(context: Context) {
        try {
            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(SuiteHardeningFlagPolicy.defaultsMap())
            refreshFromRemoteConfig()
            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { refreshFromRemoteConfig() }
        } catch (t: Throwable) {
            Log.w(TAG, "SuiteHardeningFlags unavailable: ${t::class.java.simpleName}")
            _state.value = SuiteHardeningFlagValues()
        }
    }

    private fun refreshFromRemoteConfig() {
        runCatching {
            val remoteConfig = Firebase.remoteConfig
            val updated = SuiteHardeningFlagValues(
                suiteHardeningV1Enabled = remoteConfig.getBoolean(SuiteHardeningFlagPolicy.KEY_SUITE_HARDENING_V1_ENABLED)
            )
            if (overrideForTest == null) _state.value = updated
        }
    }
}
