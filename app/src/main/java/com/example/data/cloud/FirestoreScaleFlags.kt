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
 * Runtime Firebase Remote Config snapshot for D3-B Firestore cost/scale optimizations:
 * - Active-session scoping for `students` listeners
 * - Rolling window / bounded live listeners + cursor pagination for heavy org collections
 * - <= 40 KB JPEG profile photo compression for newly captured student & staff photos
 *
 * Strictly defaults to `false` so existing listener and photo behavior stay unchanged until enabled.
 */
data class FirestoreScaleFlagValues(
    val boundedV2Enabled: Boolean = FirestoreScaleFlagPolicy.DEFAULT_BOUNDED_V2_ENABLED
)

object FirestoreScaleFlagPolicy {
    const val KEY_BOUNDED_V2_ENABLED: String = "firestore_bounded_v2_enabled"
    const val DEFAULT_BOUNDED_V2_ENABLED: Boolean = false

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_BOUNDED_V2_ENABLED to DEFAULT_BOUNDED_V2_ENABLED
    )

    fun resolve(boundedV2Enabled: Boolean): FirestoreScaleFlagValues =
        FirestoreScaleFlagValues(boundedV2Enabled = boundedV2Enabled)
}

/**
 * Offline-safe Remote Config reader for `firestore_bounded_v2_enabled`.
 */
object FirestoreScaleFlags {
    private const val TAG = "FirestoreScaleFlags"

    private val _state = MutableStateFlow(FirestoreScaleFlagValues())
    val state: StateFlow<FirestoreScaleFlagValues> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    fun current(): FirestoreScaleFlagValues = _state.value

    fun isBoundedV2Enabled(): Boolean = _state.value.boundedV2Enabled

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                _state.value = FirestoreScaleFlagValues()
                return
            }
            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(FirestoreScaleFlagPolicy.defaultsMap())

            applyValue(
                boundedV2Enabled = remoteConfig.getBoolean(FirestoreScaleFlagPolicy.KEY_BOUNDED_V2_ENABLED)
            )

            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { task ->
                    val enabled = runCatching {
                        remoteConfig.getBoolean(FirestoreScaleFlagPolicy.KEY_BOUNDED_V2_ENABLED)
                    }.getOrDefault(FirestoreScaleFlagPolicy.DEFAULT_BOUNDED_V2_ENABLED)
                    if (!task.isSuccessful) {
                        Log.w(TAG, "Remote Config fetch skipped/failed; keeping firestore_bounded_v2_enabled=$enabled")
                    }
                    applyValue(boundedV2Enabled = enabled)
                }
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.w(TAG, "Firestore scale flags init caught safely: $safeMsg")
            _state.value = FirestoreScaleFlagValues()
        }
    }

    private fun applyValue(boundedV2Enabled: Boolean) {
        _state.value = FirestoreScaleFlagPolicy.resolve(boundedV2Enabled = boundedV2Enabled)
    }

    fun setForTest(values: FirestoreScaleFlagValues) {
        _state.value = values
    }

    fun resetForTest() {
        initialized = false
        _state.value = FirestoreScaleFlagValues()
    }
}
