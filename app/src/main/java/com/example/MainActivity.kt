package com.example

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import java.util.Locale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdTriggers
import com.example.data.cloud.AppCheckManager
import com.example.data.cloud.OfflinePrefsStore
import com.example.ui.SchoolReportCardApp
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.GlassCanvasDark
import com.example.ui.theme.GlassCanvasLight
import com.example.ui.theme.LocalAppearanceController
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.SystemBarAppearancePolicy
import com.example.util.AppLockController
import com.example.util.BiometricLockAuthenticator
import com.example.util.CrashReporter
import com.example.util.StartupSafetyManager

val LocalAppLockController = staticCompositionLocalOf<AppLockController?> { null }
val LocalIncomingArchiveUri = staticCompositionLocalOf<Uri?> { null }

/**
 * Applies or clears [WindowManager.LayoutParams.FLAG_SECURE] on [window].
 * `FLAG_SECURE` is active when the app is locked OR when the user explicitly
 * enables Screenshot & Recents protection (default OFF).
 */
fun applyWindowSecureFlag(
    window: Window?,
    isLocked: Boolean,
    screenshotProtectionEnabled: Boolean = false
) {
    if (window == null) return
    if (isLocked || screenshotProtectionEnabled) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/**
 * Replaces the cold-start `splash_background` window drawable with the solid opaque canvas color
 * of the active theme so the launch icon never appears as a stray watermark behind app content.
 */
fun applyOpaqueWindowBackground(window: Window?, isDarkTheme: Boolean) {
    if (window == null) return
    val colorInt = (if (isDarkTheme) GlassCanvasDark else GlassCanvasLight).toArgb()
    window.setBackgroundDrawable(ColorDrawable(colorInt))
}

class MainActivity : FragmentActivity() {

    private val incomingArchiveUriState = androidx.compose.runtime.mutableStateOf<Uri?>(null)

    private fun captureIncomingArchiveIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val action = intent.action
        val looksLikeArchive = action == Intent.ACTION_VIEW &&
            (data.toString().endsWith(".srcarchive", ignoreCase = true) ||
                intent.type?.contains("json", ignoreCase = true) == true ||
                data.lastPathSegment?.endsWith(".srcarchive", ignoreCase = true) == true)
        if (looksLikeArchive) {
            incomingArchiveUriState.value = data
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingArchiveIntent(intent)
    }

    override fun startActivity(intent: Intent?, options: Bundle?) {
        val action = intent?.action ?: "start_activity"
        AppLockController.notifyGlobalExternalIntentLaunched(action)
        AdTriggers.recordExternalInteractionReturn(action)
        super.startActivity(intent, options)
    }

    @Deprecated("Deprecated in Java")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        val action = intent.action ?: "activity_result_picker"
        AppLockController.notifyGlobalOverlaySheetLaunched(action)
        AdTriggers.recordExternalInteractionReturn(action)
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupSafetyManager.installGlobalExceptionHandler(applicationContext)
        val initialOfflinePrefs = OfflinePrefsStore(applicationContext)
        AdTriggers.onColdStartActivityCreated(
            prefs = initialOfflinePrefs,
            currentVersionCode = BuildConfig.VERSION_CODE
        )
        CrashReporter.initialize(
            context = applicationContext,
            prefsStore = initialOfflinePrefs
        )
        AppCheckManager.initializeIfEnabled(applicationContext)
        com.example.data.cloud.PromotionContinuityFlags.initialize(applicationContext)
        com.example.data.cloud.OrgCodeAliasFlags.initialize(applicationContext)
        com.example.data.cloud.ParentAdoptionFlags.initialize(applicationContext)
        com.example.data.cloud.LaunchSuiteFeatureFlags.initialize(applicationContext)
        com.example.data.cloud.FirestoreScaleFlags.initialize(applicationContext)
        com.example.data.cloud.AcademicDepthFlags.initialize(applicationContext)
        com.example.data.cloud.RegionalLanguageFlags.initialize(applicationContext)
        com.example.data.cloud.SuiteHardeningFlags.initialize(applicationContext)
        com.example.domain.RegionalLanguageRegistry.setActiveLanguageCode(
            com.example.data.cloud.AcademicDepthPrefsStore(applicationContext).getSelectedLanguageCode()
        )
        super.onCreate(savedInstanceState)
        captureIncomingArchiveIntent(intent)

        val initialAppearanceStore = AppearancePrefsStore(applicationContext)
        val initialAppLockController = AppLockController(
            prefsStore = initialOfflinePrefs,
            authenticator = BiometricLockAuthenticator(applicationContext)
        )
        val initialScreenshotProtected = initialOfflinePrefs.isScreenshotProtectionEnabled()
        applyWindowSecureFlag(
            window = window,
            isLocked = initialAppLockController.uiState.value.isLocked,
            screenshotProtectionEnabled = initialScreenshotProtected
        )

        val initialDark = initialAppearanceStore.settings.value.darkMode
        applyOpaqueWindowBackground(window, isDarkTheme = initialDark)
        SystemBarAppearancePolicy.applyEdgeToEdge(
            activity = this,
            isDarkTheme = initialDark
        )

        setContent {
            val appearanceStore = remember { initialAppearanceStore }
            val appLockController = remember { initialAppLockController }
            val appearanceSettings by appearanceStore.settings.collectAsStateWithLifecycle()
            val appLockState by appLockController.uiState.collectAsStateWithLifecycle()
            val screenshotProtected by OfflinePrefsStore.screenshotProtectionState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner, appLockController) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            appLockController.onAppBackgrounded()
                            AdTriggers.onAppMovedToBackground(
                                isChangingConfigurations = this@MainActivity.isChangingConfigurations
                            )
                        }
                        Lifecycle.Event.ON_START -> {
                            appLockController.onAppForegrounded()
                            AdTriggers.onAppReturnedToForeground(
                                isAppLocked = appLockController.uiState.value.isLocked
                            )
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val previouslyLocked = remember { androidx.compose.runtime.mutableStateOf(appLockState.isLocked) }
            LaunchedEffect(appLockState.isLocked) {
                if (appLockState.isLocked) {
                    AdTriggers.cancelPendingAppOpen()
                } else if (previouslyLocked.value) {
                    AdTriggers.recordExternalInteractionReturn("app_lock_unlock")
                }
                previouslyLocked.value = appLockState.isLocked
            }

            DisposableEffect(appLockState.isLocked, screenshotProtected) {
                applyWindowSecureFlag(
                    window = this@MainActivity.window,
                    isLocked = appLockState.isLocked,
                    screenshotProtectionEnabled = screenshotProtected
                )
                onDispose {
                    if (!appLockState.isLocked && !screenshotProtected) {
                        applyWindowSecureFlag(this@MainActivity.window, false, false)
                    }
                }
            }

            LaunchedEffect(appearanceSettings.darkMode, appearanceSettings.liquidGlass) {
                applyOpaqueWindowBackground(this@MainActivity.window, isDarkTheme = appearanceSettings.darkMode)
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

            val activeLangCode by com.example.domain.RegionalLanguageRegistry.activeLanguageCode.collectAsStateWithLifecycle()
            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val (localizedContext, localizedConfig) = remember(baseContext, baseConfig, activeLangCode) {
                val loc = Locale.forLanguageTag(activeLangCode)
                Locale.setDefault(loc)
                val cfg = Configuration(baseConfig).apply {
                    setLocale(loc)
                    setLayoutDirection(loc)
                }
                val res = baseContext.createConfigurationContext(cfg).resources
                val wrapped: Context = object : ContextWrapper(baseContext) {
                    override fun getResources() = res
                }
                wrapped to cfg
            }
            val layoutDirection = if (activeLangCode == "ur") LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(
                LocalAppearanceController provides appearanceStore,
                LocalAppLockController provides appLockController,
                LocalIncomingArchiveUri provides incomingArchiveUriState.value,
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides layoutDirection
            ) {
                SchoolAppTheme(
                    darkTheme = appearanceSettings.darkMode,
                    liquidGlass = appearanceSettings.liquidGlass,
                    hapticsEnabled = appearanceSettings.vibrationFeedback,
                    uiPattern = appearanceSettings.uiPattern
                ) {
                    key(activeLangCode) {
                        @OptIn(ExperimentalComposeUiApi::class)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .semantics { testTagsAsResourceId = true }
                        ) {
                            SchoolReportCardApp()
                        }
                    }
                }
            }
        }
    }
}
