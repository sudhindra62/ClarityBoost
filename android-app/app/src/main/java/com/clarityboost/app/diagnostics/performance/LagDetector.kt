package com.clarityboost.app.diagnostics.performance

import android.os.Handler
import android.os.Looper
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

object LagDetector {
    private const val TAG = "LagDetector"
    private const val THRESHOLD_MS = 200L
    private val mainHandler = Handler(Looper.getMainLooper())

    fun detectSlowOperations(operationName: String, block: () -> Unit) {
        val startTime = System.currentTimeMillis()
        
        mainHandler.post {
            // Execution on main thread representation
        }
        
        block()
        
        val duration = System.currentTimeMillis() - startTime
        if (duration > THRESHOLD_MS) {
            AppDiagnosticsLogger.w(TAG, "Slow operation detected on main thread: $operationName took $duration ms")
        }
    }
}
