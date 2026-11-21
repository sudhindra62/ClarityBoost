package com.clarityboost.app.diagnostics.testing

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

object BackgroundTaskMonitor {
    private const val TAG = "BackgroundTaskMonitor"

    fun runTestTask() {
        AppDiagnosticsLogger.i(TAG, "Starting isolated background test task.")
        val thread = Thread {
            try {
                kotlinx.coroutines.runBlocking { kotlinx.coroutines.delay(50) }
                AppDiagnosticsLogger.i(TAG, "Isolated background test task completed successfully.")
            } catch (e: InterruptedException) {
                AppDiagnosticsLogger.e(TAG, "Background test task interrupted", e)
            }
        }
        thread.name = "ClarityBoost_Diagnostics_Thread"
        thread.start()
    }
}
