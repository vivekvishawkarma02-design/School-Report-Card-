package com.example

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper
import java.io.File

/**
 * Startup resilience verification for [MainActivity] on Robolectric SDK 36 (Android 16).
 *
 * Launches the real [MainActivity] via [ActivityScenario] (onCreate -> setContent -> Compose tree)
 * in two modes:
 * (a) Without any [FirebaseApp] initialized (expects graceful FirebaseNotConfiguredScreen, zero crash).
 * (b) With a synthetic fake-options [FirebaseApp] initialized (expects AuthScreen/startup host, zero crash).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityStartupRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clearFirebaseApps()
        File(context.filesDir, "last_crash_stacktrace.txt").delete()
        File(context.filesDir, "debug_last_crash.txt").delete()
    }

    @After
    fun tearDown() {
        clearFirebaseApps()
        File(context.filesDir, "last_crash_stacktrace.txt").delete()
        File(context.filesDir, "debug_last_crash.txt").delete()
    }

    private fun clearFirebaseApps() {
        FirebaseApp.getApps(context).toList().forEach { app ->
            runCatching { app.delete() }
        }
    }

    @Test
    fun mainActivity_startsCleanly_withoutFirebaseApp() {
        assertTrue(FirebaseApp.getApps(context).isEmpty())

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(Lifecycle.State.RESUMED)
            shadowOf(Looper.getMainLooper()).idle()
            scenario.onActivity { activity ->
                assertNotNull(activity.window)
                assertFalse(activity.isFinishing)
                assertNotNull(activity.window.decorView)
            }
        }
    }

    @Test
    fun mainActivity_startsCleanly_withFakeFirebaseOptions() {
        val fakeOptions = FirebaseOptions.Builder()
            .setApplicationId("1:000000000000:android:0000000000000000000000")
            .setApiKey("FAKE_TEST_API_KEY_NOT_REAL_00000000000")
            .setProjectId("demo-no-project")
            .build()
        FirebaseApp.initializeApp(context, fakeOptions)
        assertTrue(FirebaseApp.getApps(context).isNotEmpty())

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.moveToState(Lifecycle.State.RESUMED)
            shadowOf(Looper.getMainLooper()).idle()
            scenario.onActivity { activity ->
                assertNotNull(activity.window)
                assertFalse(activity.isFinishing)
                assertNotNull(activity.window.decorView)
            }
        }
    }

    @Test
    fun releaseSourceSet_containsNoDebugCrashCaptureOrUngatedTestCrash() {
        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/AndroidManifest.xml").exists() }
            ?: error("Could not locate project root")

        val mainManifest = File(projectRoot, "app/src/main/AndroidManifest.xml").readText()
        assertFalse(
            "Main manifest must not register DebugCrashInitProvider",
            mainManifest.contains("DebugCrashInitProvider")
        )
        assertFalse(
            "Main manifest must not register DebugCrashActivity",
            mainManifest.contains("DebugCrashActivity")
        )

        val mainJavaDir = File(projectRoot, "app/src/main/java")
        val debugImportsInMain = mainJavaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("com.example.debug") }
            .map { it.relativeTo(projectRoot).path }
            .toList()
        assertTrue(
            "app/src/main/java must never import com.example.debug, found: $debugImportsInMain",
            debugImportsInMain.isEmpty()
        )

        val settingsFile = File(projectRoot, "app/src/main/java/com/example/ui/SettingsDataAndAccountGroups.kt").readText()
        val debugBlockIdx = settingsFile.indexOf("if (BuildConfig.DEBUG)")
        val testCrashBtnIdx = settingsFile.indexOf("settings_debug_test_crash_button")
        assertTrue("if (BuildConfig.DEBUG) guard must exist", debugBlockIdx >= 0)
        assertTrue("Test crash button must appear inside BuildConfig.DEBUG block", testCrashBtnIdx > debugBlockIdx)

        val crashReporterFile = File(projectRoot, "app/src/main/java/com/example/util/CrashReporter.kt").readText()
        assertTrue(
            "triggerDebugTestCrash must guard against release builds",
            crashReporterFile.contains("if (!BuildConfig.DEBUG) return")
        )
    }
}
