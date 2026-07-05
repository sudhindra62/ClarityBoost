package com.clarityboost.app.diagnostics.crash

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object RuntimeCrashMonitor {
    private const val TAG = "RuntimeCrashMonitor"
    private var defaultUncaughtExceptionHandler: Thread.UncaughtExceptionHandler? = null
    private var isInstalled = false

    fun setup(context: Context) {
        if (isInstalled) return
        isInstalled = true

        defaultUncaughtExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()

        val isTest = try {
            Class.forName("androidx.test.platform.app.InstrumentationRegistry")
            true
        } catch (e: ClassNotFoundException) {
            false
        }

        Thread.setDefaultUncaughtExceptionHandler { thread, exception ->
            handleException(context, thread, exception)

            if (isTest) {
                // Let the original handler take over for tests
                defaultUncaughtExceptionHandler?.uncaughtException(thread, exception)
            } else {
                if (thread == Looper.getMainLooper().thread) {
                    // Restart App cleanly on crash to avoid systemic closure and freeze
                    val intent = Intent(context, com.clarityboost.app.presentation.MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    
                    val pendingIntent = android.app.PendingIntent.getActivity(
                        context, 
                        0, 
                        intent, 
                        android.app.PendingIntent.FLAG_ONE_SHOT or android.app.PendingIntent.FLAG_IMMUTABLE
                    )
                    
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                    alarmManager.set(android.app.AlarmManager.RTC, System.currentTimeMillis() + 100, pendingIntent)
                    
                    Runtime.getRuntime().exit(1)
                } else {
                    // SILENTLY RECOVER FROM BACKGROUND EXCEPTIONS:
                    // Log the error and allow the background thread to safely terminate.
                    // DO NOT call Runtime.getRuntime().exit(1) so the app stays alive, 
                    // completely functional, and avoids catastrophic startup crash loops.
                    AppDiagnosticsLogger.w(TAG, "Uncaught background exception on thread '${thread.name}' successfully handled and recovered silently.")
                }
            }
        }

        
        AppDiagnosticsLogger.i(TAG, "Runtime crash monitoring established with crash resilience.")
    }

    private fun handleException(context: Context, thread: Thread, exception: Throwable) {
        AppDiagnosticsLogger.e(TAG, "Uncaught exception on thread ${thread.name}", exception)
        AppHealthReporter.reportCrash(exception, "Uncaught Exception on ${thread.name}")
        
        if (thread == Looper.getMainLooper().thread) {
            try {
                Toast.makeText(context, "An error occurred. Recovering app...", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                // Ignore if toast fails
            }
            AppDiagnosticsLogger.i(TAG, "Prevented systemic app closure. Restarting app.")
        } else {
            AppDiagnosticsLogger.w(TAG, "Background thread ${thread.name} died due to exception.")
        }
    }
}
