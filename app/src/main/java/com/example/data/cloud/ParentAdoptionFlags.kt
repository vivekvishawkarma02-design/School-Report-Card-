package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runtime Remote Config flag snapshot for the school-wide Parent Adoption Hub in the Main app.
 *
 * Defaults to `false` so existing behaviour and navigation stay unchanged until explicitly
 * enabled in Firebase Remote Config.
 */
data class ParentAdoptionFlagValues(
    val hubEnabled: Boolean = ParentAdoptionFlagPolicy.DEFAULT_HUB_ENABLED
)

/** Pure JVM-testable Remote Config policy for the Parent Adoption Hub. */
object ParentAdoptionFlagPolicy {
    const val KEY_HUB_ENABLED: String = "parent_adoption_hub_enabled"
    const val DEFAULT_HUB_ENABLED: Boolean = false

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_HUB_ENABLED to DEFAULT_HUB_ENABLED
    )

    fun resolve(hubEnabled: Boolean): ParentAdoptionFlagValues =
        ParentAdoptionFlagValues(hubEnabled = hubEnabled)
}

/**
 * Offline-safe Remote Config reader for `parent_adoption_hub_enabled`.
 * Mirrors [OrgCodeAliasFlags] and [PromotionContinuityFlags]: never crashes when Firebase is
 * uninitialized or offline.
 */
object ParentAdoptionFlags {
    private const val TAG = "ParentAdoptionFlags"

    private val _state = MutableStateFlow(ParentAdoptionFlagValues())
    val state: StateFlow<ParentAdoptionFlagValues> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    fun current(): ParentAdoptionFlagValues = _state.value

    fun isHubEnabled(): Boolean = _state.value.hubEnabled

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                _state.value = ParentAdoptionFlagValues()
                return
            }
            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(ParentAdoptionFlagPolicy.defaultsMap())

            applyValue(
                enabled = remoteConfig.getBoolean(ParentAdoptionFlagPolicy.KEY_HUB_ENABLED)
            )

            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { task ->
                    val nowEnabled = runCatching {
                        remoteConfig.getBoolean(ParentAdoptionFlagPolicy.KEY_HUB_ENABLED)
                    }.getOrDefault(ParentAdoptionFlagPolicy.DEFAULT_HUB_ENABLED)
                    if (!task.isSuccessful) {
                        Log.w(TAG, "Remote Config fetch skipped/failed; keeping parent_adoption_hub_enabled=$nowEnabled")
                    }
                    applyValue(enabled = nowEnabled)
                }
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.w(TAG, "Parent adoption flags init caught safely: $safeMsg")
            _state.value = ParentAdoptionFlagValues()
        }
    }

    private fun applyValue(enabled: Boolean) {
        _state.value = ParentAdoptionFlagPolicy.resolve(hubEnabled = enabled)
    }

    /** Test-only override helper so unit tests can assert OFF and ON paths cleanly. */
    fun setForTest(values: ParentAdoptionFlagValues) {
        _state.value = values
    }

    /** Test-only reset helper restoring default (`false`). */
    fun resetForTest() {
        initialized = false
        _state.value = ParentAdoptionFlagValues()
    }
}
