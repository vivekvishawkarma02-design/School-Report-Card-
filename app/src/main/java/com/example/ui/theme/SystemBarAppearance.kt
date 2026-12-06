package com.example.ui.theme

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat

data class SystemBarAppearanceConfig(
    val statusBarColor: Int,
    val navigationBarColor: Int,
    val isAppearanceLightStatusBars: Boolean,
    val isAppearanceLightNavigationBars: Boolean,
    val isNavigationBarContrastEnforced: Boolean,
    val isStatusBarContrastEnforced: Boolean
)

/**
 * Resolves edge-to-edge system bar appearance purely from the app's resolved [isDarkTheme] setting
 * (instead of system dark mode alone), keeping both bars fully transparent with no OS scrim.
 */
object SystemBarAppearancePolicy {
    fun resolve(isDarkTheme: Boolean): SystemBarAppearanceConfig {
        val lightIcons = !isDarkTheme
        return SystemBarAppearanceConfig(
            statusBarColor = AndroidColor.TRANSPARENT,
            navigationBarColor = AndroidColor.TRANSPARENT,
            isAppearanceLightStatusBars = lightIcons,
            isAppearanceLightNavigationBars = lightIcons,
            isNavigationBarContrastEnforced = false,
            isStatusBarContrastEnforced = false
        )
    }

    @Suppress("DEPRECATION")
    fun applyToWindow(
        window: Window,
        isDarkTheme: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): SystemBarAppearanceConfig {
        val config = resolve(isDarkTheme)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = config.statusBarColor
        window.navigationBarColor = config.navigationBarColor
        if (sdkInt >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = config.isNavigationBarContrastEnforced
            window.isStatusBarContrastEnforced = config.isStatusBarContrastEnforced
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = config.isAppearanceLightStatusBars
        controller.isAppearanceLightNavigationBars = config.isAppearanceLightNavigationBars
        return config
    }

    fun applyEdgeToEdge(
        activity: ComponentActivity,
        isDarkTheme: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): SystemBarAppearanceConfig {
        val barStyle = if (isDarkTheme) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        activity.enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
        return applyToWindow(
            window = activity.window,
            isDarkTheme = isDarkTheme,
            sdkInt = sdkInt
        )
    }
}
