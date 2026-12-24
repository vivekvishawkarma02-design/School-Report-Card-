package com.example.debug

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * Verifies debug-only crash capture installed under `app/src/debug/`:
 * 1. [DebugUncaughtExceptionHandler] saves a scrubbed crash report (no school code/email/phone/student PII).
 * 2. Next launch opens [DebugCrashActivity] via [DebugCrashInitProvider].
 * 3. Tapping Delete removes the crash file and closes the activity.
 * 4. Files live strictly under `app/src/debug/` (absent from release).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DebugCrashCaptureTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        DebugCrashStore.clearLastCrash(context)
        DebugCrashInitProvider.autoLaunchEnabled = true
        DebugCrashInitProvider.resetSessionForTest()
    }

    @After
    fun tearDown() {
        DebugCrashStore.clearLastCrash(context)
        DebugCrashInitProvider.resetSessionForTest()
    }

    @Test
    fun uncaughtHandler_writesScrubbedFile_andChainsPreviousHandler() {
        var previousCalled = false
        val previous = Thread.UncaughtExceptionHandler { _, _ -> previousCalled = true }
        val handler = DebugUncaughtExceptionHandler(context, previous)

        val sensitiveError = IllegalStateException(
            "Failed at organisations/sampleorg999 for email=teacher@example.com phone=+91 9876543210 " +
                "code=ab123456 student='Sample Student Name' num=123456789012"
        )
        handler.uncaughtException(Thread("test-main"), sensitiveError)

        assertTrue("Previous handler must still be invoked", previousCalled)
        assertTrue("Crash file must exist", DebugCrashStore.hasPendingCrash(context))

        val saved = DebugCrashStore.readLastCrash(context).orEmpty()
        assertTrue(saved.contains("IllegalStateException"))
        assertFalse("Email must be scrubbed", saved.contains("teacher@example.com"))
        assertFalse("Phone must be scrubbed", saved.contains("9876543210"))
        assertFalse("Alias code must be scrubbed", saved.contains("ab123456"))
        assertFalse("Quoted name must be scrubbed", saved.contains("Sample Student Name"))
        assertFalse("Long digit run must be scrubbed", saved.contains("123456789012"))
        assertFalse("Org doc ID must be scrubbed", saved.contains("sampleorg999"))
    }

    @Test
    fun debugCrashActivity_displaysReport_andDeleteRemovesFile() {
        DebugCrashStore.saveCrash(
            context = context,
            threadName = "main",
            throwable = RuntimeException("Synthetic debug crash for test")
        )
        assertTrue(DebugCrashStore.hasPendingCrash(context))

        ActivityScenario.launch(DebugCrashActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val stackView = activity.window.decorView.findViewWithTag<TextView>(DebugCrashActivity.TAG_STACK_TEXT)
                val shareBtn = activity.window.decorView.findViewWithTag<Button>(DebugCrashActivity.TAG_SHARE_BUTTON)
                val deleteBtn = activity.window.decorView.findViewWithTag<Button>(DebugCrashActivity.TAG_DELETE_BUTTON)

                assertNotNull(stackView)
                assertNotNull(shareBtn)
                assertNotNull(deleteBtn)
                assertTrue(stackView.text.toString().contains("Synthetic debug crash for test"))

                // Touch targets >= 48dp
                val minPx = (48 * activity.resources.displayMetrics.density).toInt()
                assertTrue("Share button height must be >= 48dp", shareBtn.minimumHeight >= minPx)
                assertTrue("Delete button height must be >= 48dp", deleteBtn.minimumHeight >= minPx)

                // TalkBack content descriptions present
                assertFalse(shareBtn.contentDescription.isNullOrBlank())
                assertFalse(deleteBtn.contentDescription.isNullOrBlank())

                // Tap Delete -> removes file and finishes
                deleteBtn.performClick()
                shadowOf(Looper.getMainLooper()).idle()
                assertTrue("Activity should finish after Delete", activity.isFinishing)
            }
        }

        assertFalse("Crash file must be removed after Delete", DebugCrashStore.hasPendingCrash(context))
        assertNull(DebugCrashStore.readLastCrash(context))
    }

    @Test
    fun initProvider_launchesDebugCrashActivity_whenPendingCrashExists() {
        DebugCrashStore.saveCrash(
            context = context,
            threadName = "main",
            throwable = RuntimeException("Previous run synthetic crash")
        )
        DebugCrashInitProvider.resetSessionForTest()
        Robolectric.setupContentProvider(DebugCrashInitProvider::class.java)

        val controller = Robolectric.buildActivity(android.app.Activity::class.java).create()
        val launched: Intent? = shadowOf(controller.get()).nextStartedActivity
        assertNotNull("DebugCrashActivity must be started when pending crash exists", launched)
        assertEquals(DebugCrashActivity::class.java.name, launched?.component?.className)
        controller.destroy()
    }

    @Test
    fun debugCrashFiles_existOnlyUnderDebugSourceSet() {
        val projectRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/AndroidManifest.xml").exists() }
            ?: error("Could not locate project root")

        assertTrue(File(projectRoot, "app/src/debug/AndroidManifest.xml").exists())
        assertTrue(File(projectRoot, "app/src/debug/java/com/example/debug/DebugCrashInitProvider.kt").exists())
        assertTrue(File(projectRoot, "app/src/debug/java/com/example/debug/DebugCrashActivity.kt").exists())
        assertFalse(File(projectRoot, "app/src/main/java/com/example/debug").exists())
        assertFalse(File(projectRoot, "app/src/release/java/com/example/debug").exists())
    }
}
