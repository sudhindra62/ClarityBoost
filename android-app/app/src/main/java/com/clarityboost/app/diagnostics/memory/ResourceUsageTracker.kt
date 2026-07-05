package com.clarityboost.app.diagnostics.memory

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ResourceUsageTracker {
    private const val TAG = "ResourceTracker"
    private var isTracking = false

    fun startTracking() {
        if (isTracking) return
        isTracking = true
        
        CoroutineScope(Dispatchers.Default).launch {
            while (isTracking) {
                val runtime = Runtime.getRuntime()
                val maxMemory = runtime.maxMemory() / 1024 / 1024
                val totalMemory = runtime.totalMemory() / 1024 / 1024
                val freeMemory = runtime.freeMemory() / 1024 / 1024
                val usedMemory = totalMemory - freeMemory

                AppDiagnosticsLogger.d(TAG, "Memory Usage - Used: ${usedMemory}MB | Free: ${freeMemory}MB | Max: ${maxMemory}MB")
                delay(10000L) // Log every 10 seconds
            }
        }
    }

    fun stopTracking() {
        isTracking = false
    }
}
