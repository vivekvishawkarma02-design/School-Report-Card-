package com.example.debug

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Debug-only [ContentProvider] with high `initOrder` (`999`) so [DebugUncaughtExceptionHandler]
 * is installed before `Application.onCreate`, `FirebaseInitProvider`, and `MobileAdsInitProvider`.
 *
 * When a saved debug crash report exists from the previous run, it opens [DebugCrashActivity]
 * before the user interacts with the app — without modifying `app/src/main/`.
 */
class DebugCrashInitProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        val appContext = ctx.applicationContext ?: ctx
        DebugUncaughtExceptionHandler.install(appContext)
        val app = appContext as? Application
        app?.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (!autoLaunchEnabled) return
                if (activity is DebugCrashActivity) return
                if (sessionPromptHandled) return
                if (DebugCrashStore.hasPendingCrash(activity)) {
                    sessionPromptHandled = true
                    val intent = Intent(activity, DebugCrashActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    activity.startActivity(intent)
                }
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        @Volatile
        var autoLaunchEnabled: Boolean = true

        @Volatile
        internal var sessionPromptHandled: Boolean = false

        fun resetSessionForTest() {
            sessionPromptHandled = false
        }
    }
}
