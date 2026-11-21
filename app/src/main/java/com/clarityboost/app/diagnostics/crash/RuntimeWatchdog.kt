package com.clarityboost.app.diagnostics.crash

import android.os.Handler
import android.os.Looper
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object RuntimeWatchdog {
    private const val TAG = "Watchdog"
    private const val ANR_TIMEOUT_MS = 4000L

    private val handler = Handler(Looper.getMainLooper())
    private var isAlive = false
    private val scheduler = Executors.newSingleThreadScheduledExecutor()

    private val watchdogRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!isAlive) {
                val stackTrace = Looper.getMainLooper().thread.stackTrace
                val exception = RuntimeException("Watchdog detected possible ANR or Main Thread freeze")
                exception.stackTrace = stackTrace
                AppHealthReporter.reportANR("Main thread blocked for > $ANR_TIMEOUT_MS ms")
                AppDiagnosticsLogger.e(TAG, "Main Thread Stack Trace during hang:", exception)
            }
            
            isAlive = false
            handler.post {
                // If this is executed, the main thread is alive
                isAlive = true
            }
        }
    }

    private var isStarted = false

    fun start() {
        if (isStarted) return
        isStarted = true
        AppDiagnosticsLogger.i(TAG, "Runtime Watchdog started")
        isAlive = true
        // Only run after full app initialization, to prevent initial lag ANR false-positives
        scheduler.scheduleWithFixedDelay(watchdogRunnable, 10000L, ANR_TIMEOUT_MS, TimeUnit.MILLISECONDS)
    }
}
