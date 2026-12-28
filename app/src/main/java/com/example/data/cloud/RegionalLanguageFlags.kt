package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object RegionalLanguageFlagPolicy {
    const val KEY_REGIONAL_LANGUAGES_ENABLED = "regional_languages_enabled"
    const val KEY_BEGINNER_GUIDE_V2_ENABLED = "beginner_guide_v2_enabled"

    const val DEFAULT_REGIONAL_LANGUAGES_ENABLED = false
    const val DEFAULT_BEGINNER_GUIDE_V2_ENABLED = true

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_REGIONAL_LANGUAGES_ENABLED to DEFAULT_REGIONAL_LANGUAGES_ENABLED,
        KEY_BEGINNER_GUIDE_V2_ENABLED to DEFAULT_BEGINNER_GUIDE_V2_ENABLED
    )
}

data class RegionalLanguageFlagValues(
    val regionalLanguagesEnabled: Boolean = RegionalLanguageFlagPolicy.DEFAULT_REGIONAL_LANGUAGES_ENABLED,
    val beginnerGuideV2Enabled: Boolean = RegionalLanguageFlagPolicy.DEFAULT_BEGINNER_GUIDE_V2_ENABLED
)

/**
 * Safe Remote Config flag reader for Indian regional language selector and beginner quick guide.
 * Strictly defaults all flags to `false` (English default preserved). Never crashes offline.
 */
object RegionalLanguageFlags {
    private const val TAG = "RegionalLanguageFlags"

    @Volatile
    private var overrideForTest: RegionalLanguageFlagValues? = null

    private val _state = MutableStateFlow(RegionalLanguageFlagValues())
    val state: StateFlow<RegionalLanguageFlagValues> = _state.asStateFlow()

    fun current(): RegionalLanguageFlagValues = overrideForTest ?: _state.value

    fun isRegionalLanguagesEnabled(): Boolean = current().regionalLanguagesEnabled
    fun isBeginnerGuideV2Enabled(): Boolean = current().beginnerGuideV2Enabled

    fun setForTest(values: RegionalLanguageFlagValues) {
        overrideForTest = values
        _state.value = values
    }

    fun resetForTest() {
        overrideForTest = null
        _state.value = RegionalLanguageFlagValues()
    }

    fun initialize(context: Context) {
        try {
            val remoteConfig = Firebase.remoteConfig
            val minFetchIntervalSec = if (isDebugBuild(context)) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = minFetchIntervalSec
                }
            )
            remoteConfig.setDefaultsAsync(RegionalLanguageFlagPolicy.defaultsMap())
            refreshFromRemoteConfig()
            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { refreshFromRemoteConfig() }
        } catch (t: Throwable) {
            Log.w(TAG, "RegionalLanguageFlags unavailable (offline/missing Firebase): ${t::class.java.simpleName}")
            _state.value = RegionalLanguageFlagValues()
        }
    }

    private fun refreshFromRemoteConfig() {
        runCatching {
            val remoteConfig = Firebase.remoteConfig
            val updated = RegionalLanguageFlagValues(
                regionalLanguagesEnabled = remoteConfig.getBoolean(RegionalLanguageFlagPolicy.KEY_REGIONAL_LANGUAGES_ENABLED),
                beginnerGuideV2Enabled = remoteConfig.getBoolean(RegionalLanguageFlagPolicy.KEY_BEGINNER_GUIDE_V2_ENABLED)
            )
            if (overrideForTest == null) _state.value = updated
        }
    }

    private fun isDebugBuild(context: Context): Boolean =
        (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
}
