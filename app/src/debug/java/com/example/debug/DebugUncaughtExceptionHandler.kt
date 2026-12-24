package com.example.debug

import android.content.Context

/**
 * Debug-only uncaught exception handler installed via [DebugCrashInitProvider] before
 * `Application.onCreate` and before Firebase/AdMob init providers execute.
 */
class DebugUncaughtExceptionHandler(
    private val appContext: Context,
    private val previousHandler: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    @Volatile
    private var handling = false

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        if (!handling) {
            handling = true
            try {
                DebugCrashStore.saveCrash(
                    context = appContext,
                    threadName = thread.name,
                    throwable = throwable
                )
            } catch (_: Throwable) {
                // Never mask the original crash
            }
        }
        previousHandler?.uncaughtException(thread, throwable)
    }

    companion object {
        @Synchronized
        fun install(context: Context) {
            val appContext = context.applicationContext ?: context
            val current = Thread.getDefaultUncaughtExceptionHandler()
            if (current is DebugUncaughtExceptionHandler) return
            Thread.setDefaultUncaughtExceptionHandler(
                DebugUncaughtExceptionHandler(appContext, current)
            )
        }
    }
}
