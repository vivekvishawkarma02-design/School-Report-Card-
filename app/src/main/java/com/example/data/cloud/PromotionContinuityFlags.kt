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
 * TASK D6-1 — Runtime Remote Config flag snapshot for Session Promotion Continuity (Option D, Phase 1).
 *
 * Both flags MUST default to `false` so existing behaviour is completely unchanged until enabled
 * via Firebase Remote Config rollout:
 * 1. [v2Enabled] (`promotion_continuity_v2_enabled`): enables active-session filtering on bus
 *    rosters/viewers and v2 continuity metadata (`studentRootId`).
 * 2. [carryParentLinksEnabled] (`promotion_carry_parent_links_enabled`): enables carry-forward of
 *    `guardianUids` from old `childSummaries/{oldDocId}` to new `childSummaries/{newDocId}` (and
 *    subsequent safe detach of the old doc) during promotion and undo. Requires [v2Enabled].
 */
data class PromotionContinuityFlagValues(
    val v2Enabled: Boolean = PromotionContinuityFlagPolicy.DEFAULT_V2_ENABLED,
    val carryParentLinksEnabled: Boolean = PromotionContinuityFlagPolicy.DEFAULT_CARRY_PARENT_LINKS_ENABLED,
    val carryAuxEnabled: Boolean = PromotionContinuityFlagPolicy.DEFAULT_CARRY_AUX_ENABLED,
    val inviteSlipsEnabled: Boolean = PromotionContinuityFlagPolicy.DEFAULT_INVITE_SLIPS_ENABLED
) {
    /** Carry-forward + detach only runs when BOTH flags are explicitly enabled. */
    val isCarryActive: Boolean
        get() = v2Enabled && carryParentLinksEnabled

    /** Auxiliary carry-forward + library lineage reads only run when v2 AND aux flags are enabled. */
    val isCarryAuxActive: Boolean
        get() = v2Enabled && carryAuxEnabled
}

/**
 * Pure JVM-testable Remote Config policy for D6-1/D6-2/D6-3 Promotion Continuity flags.
 */
object PromotionContinuityFlagPolicy {
    const val KEY_V2_ENABLED: String = "promotion_continuity_v2_enabled"
    const val KEY_CARRY_PARENT_LINKS_ENABLED: String = "promotion_carry_parent_links_enabled"
    const val KEY_CARRY_AUX_ENABLED: String = "promotion_carry_aux_enabled"
    /**
     * D6-3 flag for printable class link-code slips (text-only PDF, NO QR).
     * Renamed from design doc draft `promotion_qr_fallback_slips_enabled` because no QR is generated.
     */
    const val KEY_INVITE_SLIPS_ENABLED: String = "promotion_invite_slips_enabled"

    const val DEFAULT_V2_ENABLED: Boolean = false
    const val DEFAULT_CARRY_PARENT_LINKS_ENABLED: Boolean = false
    const val DEFAULT_CARRY_AUX_ENABLED: Boolean = false
    const val DEFAULT_INVITE_SLIPS_ENABLED: Boolean = false

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_V2_ENABLED to DEFAULT_V2_ENABLED,
        KEY_CARRY_PARENT_LINKS_ENABLED to DEFAULT_CARRY_PARENT_LINKS_ENABLED,
        KEY_CARRY_AUX_ENABLED to DEFAULT_CARRY_AUX_ENABLED,
        KEY_INVITE_SLIPS_ENABLED to DEFAULT_INVITE_SLIPS_ENABLED
    )

    fun resolve(
        v2Enabled: Boolean,
        carryParentLinksEnabled: Boolean,
        carryAuxEnabled: Boolean = DEFAULT_CARRY_AUX_ENABLED,
        inviteSlipsEnabled: Boolean = DEFAULT_INVITE_SLIPS_ENABLED
    ): PromotionContinuityFlagValues = PromotionContinuityFlagValues(
        v2Enabled = v2Enabled,
        carryParentLinksEnabled = carryParentLinksEnabled,
        carryAuxEnabled = carryAuxEnabled,
        inviteSlipsEnabled = inviteSlipsEnabled
    )
}

/**
 * Offline-safe Remote Config reader for D6-1/D6-2/D6-3 promotion continuity flags.
 * Mirrors [AppCheckManager] conventions: never crashes when Firebase is uninitialized or offline.
 */
object PromotionContinuityFlags {
    private const val TAG = "PromotionFlags"

    private val _state = MutableStateFlow(PromotionContinuityFlagValues())
    val state: StateFlow<PromotionContinuityFlagValues> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    fun current(): PromotionContinuityFlagValues = _state.value

    fun isV2Enabled(): Boolean = _state.value.v2Enabled

    fun isCarryParentLinksActive(): Boolean = _state.value.isCarryActive

    fun isCarryAuxActive(): Boolean = _state.value.isCarryAuxActive

    fun isInviteSlipsEnabled(): Boolean = _state.value.inviteSlipsEnabled

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                _state.value = PromotionContinuityFlagValues()
                return
            }
            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(PromotionContinuityFlagPolicy.defaultsMap())

            // Apply currently activated/cached values immediately (fast, offline-safe, default false)
            applyValues(
                v2 = remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_V2_ENABLED),
                carry = remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_CARRY_PARENT_LINKS_ENABLED),
                aux = remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_CARRY_AUX_ENABLED),
                slips = remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_INVITE_SLIPS_ENABLED)
            )

            // Best-effort async fetch
            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { task ->
                    val v2Now = runCatching {
                        remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_V2_ENABLED)
                    }.getOrDefault(PromotionContinuityFlagPolicy.DEFAULT_V2_ENABLED)
                    val carryNow = runCatching {
                        remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_CARRY_PARENT_LINKS_ENABLED)
                    }.getOrDefault(PromotionContinuityFlagPolicy.DEFAULT_CARRY_PARENT_LINKS_ENABLED)
                    val auxNow = runCatching {
                        remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_CARRY_AUX_ENABLED)
                    }.getOrDefault(PromotionContinuityFlagPolicy.DEFAULT_CARRY_AUX_ENABLED)
                    val slipsNow = runCatching {
                        remoteConfig.getBoolean(PromotionContinuityFlagPolicy.KEY_INVITE_SLIPS_ENABLED)
                    }.getOrDefault(PromotionContinuityFlagPolicy.DEFAULT_INVITE_SLIPS_ENABLED)
                    if (!task.isSuccessful) {
                        Log.w(TAG, "Remote Config fetch skipped/failed; keeping v2=$v2Now carry=$carryNow aux=$auxNow slips=$slipsNow")
                    }
                    applyValues(v2 = v2Now, carry = carryNow, aux = auxNow, slips = slipsNow)
                }
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.w(TAG, "Promotion continuity flags init caught safely: $safeMsg")
            _state.value = PromotionContinuityFlagValues()
        }
    }

    private fun applyValues(v2: Boolean, carry: Boolean, aux: Boolean, slips: Boolean) {
        _state.value = PromotionContinuityFlagPolicy.resolve(
            v2Enabled = v2,
            carryParentLinksEnabled = carry,
            carryAuxEnabled = aux,
            inviteSlipsEnabled = slips
        )
    }

    /** Test-only override helper so unit tests can assert OFF and ON paths cleanly. */
    fun setForTest(values: PromotionContinuityFlagValues) {
        _state.value = values
    }

    /** Test-only reset helper restoring defaults (`false`, `false`, `false`, `false`). */
    fun resetForTest() {
        initialized = false
        _state.value = PromotionContinuityFlagValues()
    }
}
