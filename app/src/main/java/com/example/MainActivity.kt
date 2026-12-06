package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.SchoolReportCardApp
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.LocalAppearanceController
import com.example.ui.theme.SchoolAppTheme
import com.example.ui.theme.SystemBarAppearancePolicy
import com.example.util.StartupSafetyManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        StartupSafetyManager.installGlobalExceptionHandler(applicationContext)
        super.onCreate(savedInstanceState)
        val initialAppearanceStore = AppearancePrefsStore(applicationContext)
        SystemBarAppearancePolicy.applyEdgeToEdge(
            activity = this,
            isDarkTheme = initialAppearanceStore.settings.value.darkMode
        )
        setContent {
            val appearanceStore = remember { initialAppearanceStore }
            val appearanceSettings by appearanceStore.settings.collectAsStateWithLifecycle()
            LaunchedEffect(appearanceSettings.darkMode) {
                SystemBarAppearancePolicy.applyEdgeToEdge(
                    activity = this@MainActivity,
                    isDarkTheme = appearanceSettings.darkMode
                )
            }
            CompositionLocalProvider(LocalAppearanceController provides appearanceStore) {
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
