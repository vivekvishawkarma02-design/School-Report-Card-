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
 * ORG-CODE-2 — Runtime Remote Config flag snapshot for the optional 8-character organisation
 * alias code feature.
 *
 * Defaults to `false` so existing behaviour is completely unchanged until explicitly enabled
 * in Firebase Remote Config (after `org-code-2` rules are deployed and verified).
 */
data class OrgCodeAliasFlagValues(
    val aliasCodeEnabled: Boolean = OrgCodeAliasFlagPolicy.DEFAULT_ALIAS_CODE_ENABLED
)

/** Pure JVM-testable Remote Config policy for ORG-CODE-2. */
object OrgCodeAliasFlagPolicy {
    const val KEY_ALIAS_CODE_ENABLED: String = "org_alias_code_enabled"
    const val DEFAULT_ALIAS_CODE_ENABLED: Boolean = false

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_ALIAS_CODE_ENABLED to DEFAULT_ALIAS_CODE_ENABLED
    )

    fun resolve(aliasCodeEnabled: Boolean): OrgCodeAliasFlagValues =
        OrgCodeAliasFlagValues(aliasCodeEnabled = aliasCodeEnabled)
}

/**
 * Offline-safe Remote Config reader for `org_alias_code_enabled`.
 * Mirrors [PromotionContinuityFlags] conventions: never crashes when Firebase is uninitialized or offline.
 */
object OrgCodeAliasFlags {
    private const val TAG = "OrgCodeAliasFlags"

    private val _state = MutableStateFlow(OrgCodeAliasFlagValues())
    val state: StateFlow<OrgCodeAliasFlagValues> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    fun current(): OrgCodeAliasFlagValues = _state.value

    fun isAliasCodeEnabled(): Boolean = _state.value.aliasCodeEnabled

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                _state.value = OrgCodeAliasFlagValues()
                return
            }
            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(OrgCodeAliasFlagPolicy.defaultsMap())

            applyValue(
                enabled = remoteConfig.getBoolean(OrgCodeAliasFlagPolicy.KEY_ALIAS_CODE_ENABLED)
            )

            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { task ->
                    val nowEnabled = runCatching {
                        remoteConfig.getBoolean(OrgCodeAliasFlagPolicy.KEY_ALIAS_CODE_ENABLED)
                    }.getOrDefault(OrgCodeAliasFlagPolicy.DEFAULT_ALIAS_CODE_ENABLED)
                    if (!task.isSuccessful) {
                        Log.w(TAG, "Remote Config fetch skipped/failed; keeping org_alias_code_enabled=$nowEnabled")
                    }
                    applyValue(enabled = nowEnabled)
                }
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.w(TAG, "Org code alias flags init caught safely: $safeMsg")
            _state.value = OrgCodeAliasFlagValues()
        }
    }

    private fun applyValue(enabled: Boolean) {
        _state.value = OrgCodeAliasFlagPolicy.resolve(aliasCodeEnabled = enabled)
    }

    /** Test-only override helper so unit tests can assert OFF and ON paths cleanly. */
    fun setForTest(values: OrgCodeAliasFlagValues) {
        _state.value = values
    }

    /** Test-only reset helper restoring default (`false`). */
    fun resetForTest() {
        initialized = false
        _state.value = OrgCodeAliasFlagValues()
    }
}
