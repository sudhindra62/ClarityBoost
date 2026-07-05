package com.clarityboost.app.diagnostics.memory

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object MemoryLeakWatcher : ComponentCallbacks2 {
    private const val TAG = "MemoryLeakWatcher"

    fun setup(application: Application) {
        application.registerComponentCallbacks(this)
        AppDiagnosticsLogger.i(TAG, "Memory Monitoring established.")
    }

    override fun onTrimMemory(level: Int) {
        val levelString = when (level) {
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> "COMPLETE"
            ComponentCallbacks2.TRIM_MEMORY_MODERATE -> "MODERATE"
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "BACKGROUND"
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> "UI_HIDDEN"
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "RUNNING_CRITICAL"
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "RUNNING_LOW"
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "RUNNING_MODERATE"
            else -> "UNKNOWN ($level)"
        }
        
        AppDiagnosticsLogger.w(TAG, "System request to trim memory. Level: $levelString")
        
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            AppHealthReporter.reportPerformanceIssue("High memory pressure detected (Level: $levelString). Potential memory leak or large allocations.")
            // Logic to clear caches here
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        // Nothing here for memory
    }

    override fun onLowMemory() {
        AppDiagnosticsLogger.e(TAG, "CRITICAL: System reports LOW MEMORY. App risks being killed soon.")
        AppHealthReporter.reportPerformanceIssue("CRITICAL: System Low Memory Event triggered.")
    }
}
