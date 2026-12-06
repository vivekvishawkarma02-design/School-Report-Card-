package com.example

import android.content.Intent
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.OfflinePrefsStore
import com.example.ui.SchoolReportCardApp
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.LocalAppearanceController
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.SystemBarAppearancePolicy
import com.example.util.AppLockController
import com.example.util.BiometricLockAuthenticator
import com.example.util.CrashReporter
import com.example.util.StartupSafetyManager

val LocalAppLockController = staticCompositionLocalOf<AppLockController?> { null }

/**
 * Applies or clears [WindowManager.LayoutParams.FLAG_SECURE] on [window].
 * `FLAG_SECURE` is enabled ONLY while the app is locked so Recents / screenshots
 * are blanked strictly when locked and work normally when unlocked.
 */
fun applyWindowSecureFlag(window: Window?, isLocked: Boolean) {
    if (window == null) return
    if (isLocked) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

class MainActivity : FragmentActivity() {

    override fun startActivity(intent: Intent?, options: Bundle?) {
        AppLockController.notifyGlobalExternalIntentLaunched(intent?.action ?: "start_activity")
        super.startActivity(intent, options)
    }

    @Deprecated("Deprecated in Java")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        AppLockController.notifyGlobalOverlaySheetLaunched(intent.action ?: "activity_result_picker")
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupSafetyManager.installGlobalExceptionHandler(applicationContext)
        val initialOfflinePrefs = OfflinePrefsStore(applicationContext)
        CrashReporter.initialize(
            context = applicationContext,
            prefsStore = initialOfflinePrefs
        )
        super.onCreate(savedInstanceState)

        val initialAppearanceStore = AppearancePrefsStore(applicationContext)
        val initialAppLockController = AppLockController(
            prefsStore = initialOfflinePrefs,
            authenticator = BiometricLockAuthenticator(applicationContext)
        )
        applyWindowSecureFlag(window, initialAppLockController.uiState.value.isLocked)

        SystemBarAppearancePolicy.applyEdgeToEdge(
            activity = this,
            isDarkTheme = initialAppearanceStore.settings.value.darkMode
        )

        setContent {
            val appearanceStore = remember { initialAppearanceStore }
            val appLockController = remember { initialAppLockController }
            val appearanceSettings by appearanceStore.settings.collectAsStateWithLifecycle()
            val appLockState by appLockController.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner, appLockController) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> appLockController.onAppBackgrounded()
                        Lifecycle.Event.ON_START -> appLockController.onAppForegrounded()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            DisposableEffect(appLockState.isLocked) {
                applyWindowSecureFlag(this@MainActivity.window, appLockState.isLocked)
                onDispose {
                    if (!appLockState.isLocked) {
                        applyWindowSecureFlag(this@MainActivity.window, false)
                    }
                }
            }

            LaunchedEffect(appearanceSettings.darkMode, appearanceSettings.liquidGlass) {
                SystemBarAppearancePolicy.applyEdgeToEdge(
                    activity = this@MainActivity,
                    isDarkTheme = appearanceSettings.darkMode
                )
                val themeTag = buildString {
                    append(if (appearanceSettings.darkMode) "dark" else "light")
                    append('_')
                    append(if (appearanceSettings.liquidGlass) "glass" else "solid")
                }
                CrashReporter.updateContextKeys(theme = themeTag)
            }

            LaunchedEffect(appLockState.isEnabled) {
                CrashReporter.updateContextKeys(lockEnabled = appLockState.isEnabled)
            }

            CompositionLocalProvider(
                LocalAppearanceController provides appearanceStore,
                LocalAppLockController provides appLockController
            ) {
                SchoolAppTheme(
                    darkTheme = appearanceSettings.darkMode,
                    liquidGlass = appearanceSettings.liquidGlass
                ) {
                    SchoolReportCardApp()
                }
            }
        }
    }
}
