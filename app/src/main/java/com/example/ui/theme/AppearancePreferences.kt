package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.SuiteUiPattern
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class AppearanceSettings(
    val darkMode: Boolean = false,
    val liquidGlass: Boolean = true,
    val defaultLiquidGlass: Boolean = true,
    val isBlurSupportedByDevice: Boolean = true,
    val isLowRamDevice: Boolean = false,
    val vibrationFeedback: Boolean = true,
    val uiPattern: SuiteUiPattern = SuiteUiPattern.AURORA_GLASS
)

object DeviceCapabilityDetector {
    private const val LOW_RAM_TOTAL_BYTES = 2_000_000_000L // ~2 GB threshold

    fun isBlurApiSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.S

    fun isSystemInDarkMode(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    fun defaultLiquidGlassEnabled(
        sdkInt: Int,
        isLowRamDevice: Boolean,
        totalMemoryBytes: Long = 0L
    ): Boolean {
        if (sdkInt < Build.VERSION_CODES.S) return false
        if (isLowRamDevice) return false
        if (totalMemoryBytes in 1L until LOW_RAM_TOTAL_BYTES) return false
        return true
    }

    fun inspectDevice(context: Context, sdkInt: Int = Build.VERSION.SDK_INT): DeviceCapabilitySnapshot {
        val am = runCatching {
            context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        }.getOrNull()
        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val totalMem = runCatching {
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info.totalMem
        }.getOrDefault(0L)
        val blurSupported = isBlurApiSupported(sdkInt)
        val defaultGlass = defaultLiquidGlassEnabled(
            sdkInt = sdkInt,
            isLowRamDevice = isLowRam,
            totalMemoryBytes = totalMem
        )
        return DeviceCapabilitySnapshot(
            blurSupportedByDevice = blurSupported,
            isLowRamDevice = isLowRam || (totalMem in 1L until LOW_RAM_TOTAL_BYTES),
            defaultLiquidGlass = defaultGlass
        )
    }
}

@Immutable
data class DeviceCapabilitySnapshot(
    val blurSupportedByDevice: Boolean,
    val isLowRamDevice: Boolean,
    val defaultLiquidGlass: Boolean
)

interface AppearanceController {
    val settings: StateFlow<AppearanceSettings>
    fun setDarkMode(enabled: Boolean)
    fun setLiquidGlass(enabled: Boolean)
    fun setVibrationFeedback(enabled: Boolean) {}
    fun setUiPattern(pattern: SuiteUiPattern) {}
}

/**
 * Local SharedPreferences-backed store for Appearance settings (Dark mode, Liquid glass, Vibration feedback).
 */
class AppearancePrefsStore(
    context: Context,
    private val systemDarkProvider: () -> Boolean = {
        DeviceCapabilityDetector.isSystemInDarkMode(context.applicationContext)
    },
    private val capability: DeviceCapabilitySnapshot = DeviceCapabilityDetector.inspectDevice(context.applicationContext)
) : AppearanceController {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(resolveAndMigrateInitial())
    override val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()

    private fun resolveAndMigrateInitial(): AppearanceSettings {
        val editor = prefs.edit()
        var needsWrite = false

        val darkMode: Boolean = if (prefs.contains(KEY_DARK_MODE)) {
            prefs.getBoolean(KEY_DARK_MODE, false)
        } else if (prefs.contains(LEGACY_KEY_THEME_MODE)) {
            val legacyValue = prefs.getString(LEGACY_KEY_THEME_MODE, null)?.trim()?.lowercase()
            val migratedDark = when (legacyValue) {
                "dark" -> true
                "light" -> false
                else -> systemDarkProvider()
            }
            editor.putBoolean(KEY_DARK_MODE, migratedDark)
            editor.remove(LEGACY_KEY_THEME_MODE)
            needsWrite = true
            migratedDark
        } else {
            val initialDark = systemDarkProvider()
            editor.putBoolean(KEY_DARK_MODE, initialDark)
            needsWrite = true
            initialDark
        }

        val liquidGlass: Boolean = if (prefs.contains(KEY_LIQUID_GLASS)) {
            prefs.getBoolean(KEY_LIQUID_GLASS, capability.defaultLiquidGlass)
        } else if (prefs.contains(LEGACY_KEY_SIMPLE_LOOK)) {
            val legacySimpleLook = prefs.getBoolean(
                LEGACY_KEY_SIMPLE_LOOK,
                !capability.defaultLiquidGlass
            )
            val migratedLiquidGlass = !legacySimpleLook
            editor.putBoolean(KEY_LIQUID_GLASS, migratedLiquidGlass)
            editor.remove(LEGACY_KEY_SIMPLE_LOOK)
            needsWrite = true
            migratedLiquidGlass
        } else {
            capability.defaultLiquidGlass
        }

        val vibrationFeedback: Boolean = prefs.getBoolean(KEY_VIBRATION_FEEDBACK, true)
        val uiPattern = SuiteUiPattern.fromWire(prefs.getString(KEY_UI_PATTERN, null))

        if (needsWrite) {
            editor.apply()
        }

        return AppearanceSettings(
            darkMode = darkMode,
            liquidGlass = liquidGlass,
            defaultLiquidGlass = capability.defaultLiquidGlass,
            isBlurSupportedByDevice = capability.blurSupportedByDevice,
            isLowRamDevice = capability.isLowRamDevice,
            vibrationFeedback = vibrationFeedback,
            uiPattern = uiPattern
        )
    }

    private fun readStored(): AppearanceSettings {
        val darkMode = prefs.getBoolean(KEY_DARK_MODE, false)
        val liquidGlass = if (prefs.contains(KEY_LIQUID_GLASS)) {
            prefs.getBoolean(KEY_LIQUID_GLASS, capability.defaultLiquidGlass)
        } else {
            capability.defaultLiquidGlass
        }
        val vibrationFeedback = prefs.getBoolean(KEY_VIBRATION_FEEDBACK, true)
        val uiPattern = SuiteUiPattern.fromWire(prefs.getString(KEY_UI_PATTERN, null))
        return AppearanceSettings(
            darkMode = darkMode,
            liquidGlass = liquidGlass,
            defaultLiquidGlass = capability.defaultLiquidGlass,
            isBlurSupportedByDevice = capability.blurSupportedByDevice,
            isLowRamDevice = capability.isLowRamDevice,
            vibrationFeedback = vibrationFeedback,
            uiPattern = uiPattern
        )
    }

    override fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
        _settings.value = readStored()
    }

    override fun setLiquidGlass(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
        _settings.value = readStored()
    }

    override fun setVibrationFeedback(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIBRATION_FEEDBACK, enabled).apply()
        _settings.value = readStored()
    }

    override fun setUiPattern(pattern: SuiteUiPattern) {
        prefs.edit().putString(KEY_UI_PATTERN, pattern.wireValue).apply()
        _settings.value = readStored()
    }

    companion object {
        const val PREFS_NAME = "school_report_appearance_prefs"
        const val KEY_DARK_MODE = "appearance_dark_mode"
        const val KEY_LIQUID_GLASS = "appearance_liquid_glass"
        const val KEY_VIBRATION_FEEDBACK = "appearance_vibration_feedback"
        const val KEY_UI_PATTERN = "appearance_ui_pattern"
        const val LEGACY_KEY_THEME_MODE = "d1_theme_mode"
        const val LEGACY_KEY_SIMPLE_LOOK = "d1_simple_look"
    }
}

val LocalAppearanceController = staticCompositionLocalOf<AppearanceController?> { null }
