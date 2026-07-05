package com.clarityboost.app.diagnostics.core

import android.app.Application
import com.clarityboost.app.diagnostics.crash.RuntimeCrashMonitor
import com.clarityboost.app.diagnostics.crash.RuntimeWatchdog
import com.clarityboost.app.diagnostics.lifecycle.AppLifecycleMonitor
import com.clarityboost.app.diagnostics.memory.MemoryLeakWatcher
import com.clarityboost.app.diagnostics.memory.ResourceUsageTracker
import com.clarityboost.app.diagnostics.performance.UIResponsivenessTracker
import com.clarityboost.app.diagnostics.performance.FreezeMonitor
import com.clarityboost.app.diagnostics.testing.EmulatorDetector

object StabilityDiagnosticsCenter {
    private const val TAG = "DiagnosticsCenter"

    private var isInitialized = false

    fun initialize(application: Application) {
        if (isInitialized) return
        isInitialized = true
        
        AppDiagnosticsLogger.i(TAG, "Initializing comprehensive stability diagnostics...")
        
        RuntimeCrashMonitor.setup(application)
        AppLifecycleMonitor.setup(application)
        MemoryLeakWatcher.setup(application)
        
        // Ensure UI setup runs on Main Thread
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            UIResponsivenessTracker.setup()
        } else {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                UIResponsivenessTracker.setup()
            }
        }
        
        RuntimeWatchdog.start()
        ResourceUsageTracker.startTracking()
        FreezeMonitor.startMonitoring()
        EmulatorDetector.logEnvironment()
        BatteryOptimizationChecker.checkBatteryStatus(application)
        
        AppDiagnosticsLogger.i(TAG, "Comprehensive stability diagnostics initialized successfully.")
    }
}
