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
 * Runtime Firebase Remote Config snapshot for M30 launch-suite features in the Main app.
 *
 * All flags default strictly to `false` so existing workflows remain unchanged until explicitly
 * enabled in Firebase Remote Config.
 */
data class LaunchSuiteFlagValues(
    val upiSlipQrEnabled: Boolean = LaunchSuiteFlagPolicy.DEFAULT_UPI_SLIP_QR_ENABLED,
    val liveClassLinksEnabled: Boolean = LaunchSuiteFlagPolicy.DEFAULT_LIVE_CLASS_LINKS_ENABLED,
    val housesClubsEnabled: Boolean = LaunchSuiteFlagPolicy.DEFAULT_HOUSES_CLUBS_ENABLED
)

object LaunchSuiteFlagPolicy {
    const val KEY_UPI_SLIP_QR_ENABLED: String = "upi_slip_qr_enabled"
    const val KEY_LIVE_CLASS_LINKS_ENABLED: String = "live_class_links_enabled"
    const val KEY_HOUSES_CLUBS_ENABLED: String = "houses_clubs_enabled"

    const val DEFAULT_UPI_SLIP_QR_ENABLED: Boolean = false
    const val DEFAULT_LIVE_CLASS_LINKS_ENABLED: Boolean = false
    const val DEFAULT_HOUSES_CLUBS_ENABLED: Boolean = false

    fun defaultsMap(): Map<String, Any> = mapOf(
        KEY_UPI_SLIP_QR_ENABLED to DEFAULT_UPI_SLIP_QR_ENABLED,
        KEY_LIVE_CLASS_LINKS_ENABLED to DEFAULT_LIVE_CLASS_LINKS_ENABLED,
        KEY_HOUSES_CLUBS_ENABLED to DEFAULT_HOUSES_CLUBS_ENABLED
    )

    fun resolve(
        upiSlipQrEnabled: Boolean,
        liveClassLinksEnabled: Boolean,
        housesClubsEnabled: Boolean
    ): LaunchSuiteFlagValues = LaunchSuiteFlagValues(
        upiSlipQrEnabled = upiSlipQrEnabled,
        liveClassLinksEnabled = liveClassLinksEnabled,
        housesClubsEnabled = housesClubsEnabled
    )
}

/**
 * Offline-safe Remote Config reader for M30 optional launch-suite features.
 * Mirrors [ParentAdoptionFlags] and [PromotionContinuityFlags]: never crashes when Firebase is
 * uninitialized or offline.
 */
object LaunchSuiteFeatureFlags {
    private const val TAG = "LaunchSuiteFeatureFlags"

    private val _state = MutableStateFlow(LaunchSuiteFlagValues())
    val state: StateFlow<LaunchSuiteFlagValues> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    fun current(): LaunchSuiteFlagValues = _state.value

    fun isUpiSlipQrEnabled(): Boolean = _state.value.upiSlipQrEnabled

    fun isLiveClassLinksEnabled(): Boolean = _state.value.liveClassLinksEnabled

    fun isHousesClubsEnabled(): Boolean = _state.value.housesClubsEnabled

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                _state.value = LaunchSuiteFlagValues()
                return
            }
            val remoteConfig = Firebase.remoteConfig
            val fetchIntervalSeconds = if (BuildConfig.DEBUG) 300L else 3600L
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = fetchIntervalSeconds
                }
            )
            remoteConfig.setDefaultsAsync(LaunchSuiteFlagPolicy.defaultsMap())

            applyValues(
                upiSlipQrEnabled = remoteConfig.getBoolean(LaunchSuiteFlagPolicy.KEY_UPI_SLIP_QR_ENABLED),
                liveClassLinksEnabled = remoteConfig.getBoolean(LaunchSuiteFlagPolicy.KEY_LIVE_CLASS_LINKS_ENABLED),
                housesClubsEnabled = remoteConfig.getBoolean(LaunchSuiteFlagPolicy.KEY_HOUSES_CLUBS_ENABLED)
            )

            remoteConfig.fetchAndActivate()
                .addOnCompleteListener { task ->
                    val upi = runCatching {
                        remoteConfig.getBoolean(LaunchSuiteFlagPolicy.KEY_UPI_SLIP_QR_ENABLED)
                    }.getOrDefault(LaunchSuiteFlagPolicy.DEFAULT_UPI_SLIP_QR_ENABLED)
                    val liveLinks = runCatching {
                        remoteConfig.getBoolean(LaunchSuiteFlagPolicy.KEY_LIVE_CLASS_LINKS_ENABLED)
                    }.getOrDefault(LaunchSuiteFlagPolicy.DEFAULT_LIVE_CLASS_LINKS_ENABLED)
                    val housesClubs = runCatching {
                        remoteConfig.getBoolean(LaunchSuiteFlagPolicy.KEY_HOUSES_CLUBS_ENABLED)
                    }.getOrDefault(LaunchSuiteFlagPolicy.DEFAULT_HOUSES_CLUBS_ENABLED)
                    if (!task.isSuccessful) {
                        Log.w(
                            TAG,
                            "Remote Config fetch skipped/failed; keeping defaults upi=$upi live=$liveLinks houses=$housesClubs"
                        )
                    }
                    applyValues(
                        upiSlipQrEnabled = upi,
                        liveClassLinksEnabled = liveLinks,
                        housesClubsEnabled = housesClubs
                    )
                }
        } catch (t: Throwable) {
            val safeMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
            Log.w(TAG, "Launch suite flags init caught safely: $safeMsg")
            _state.value = LaunchSuiteFlagValues()
        }
    }

    private fun applyValues(
        upiSlipQrEnabled: Boolean,
        liveClassLinksEnabled: Boolean,
        housesClubsEnabled: Boolean
    ) {
        _state.value = LaunchSuiteFlagPolicy.resolve(
            upiSlipQrEnabled = upiSlipQrEnabled,
            liveClassLinksEnabled = liveClassLinksEnabled,
            housesClubsEnabled = housesClubsEnabled
        )
    }

    /** Test-only override helper so unit tests can assert OFF and ON paths cleanly. */
    fun setForTest(values: LaunchSuiteFlagValues) {
        _state.value = values
    }

    /** Test-only reset helper restoring defaults (`false`). */
    fun resetForTest() {
        initialized = false
        _state.value = LaunchSuiteFlagValues()
    }
}
