package com.clarityboost.app.diagnostics.testing

import android.content.Context
import android.os.Build
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.google.firebase.FirebaseApp

object TestRootCauseDetector {
    private const val TAG = "TestRootCauseDetector"

    /**
     * Runs key verification checks to identify and diagnose the root cause of crashes
     * or startup loop failures during normal operations or test scenarios.
     */
    fun analyzeEnvironment(context: Context): RootCauseReport {
        AppDiagnosticsLogger.i(TAG, "Initiating detailed environment diagnostics to detect root causes of failures...")
        
        val report = RootCauseReport()
        
        // 1. Check if we're running inside an automated test runner context
        val isTestContext = try {
            Class.forName("androidx.test.platform.app.InstrumentationRegistry")
            true
        } catch (e: ClassNotFoundException) {
            false
        }
        report.isTestContext = isTestContext
        
        // 2. Classloader & Hilt Application check
        val currentAppClassName = context.applicationContext?.javaClass?.name ?: "Unknown"
        report.applicationClassName = currentAppClassName
        
        val isHiltApplication = currentAppClassName.contains("ClarityBoostApp") || 
                                currentAppClassName.contains("Hilt_ClarityBoostApp")
        report.isHiltApplication = isHiltApplication
        
        // 3. System resources & stats
        val runtime = Runtime.getRuntime()
        val totalMemoryMb = runtime.totalMemory() / (1024 * 1024)
        val freeMemoryMb = runtime.freeMemory() / (1024 * 1024)
        val maxMemoryMb = runtime.maxMemory() / (1024 * 1024)
        
        report.memorySummary = "Max: ${maxMemoryMb}MB, Total: ${totalMemoryMb}MB, Free: ${freeMemoryMb}MB"
        
        // 4. Device Specs
        report.deviceInfo = "Brand: ${Build.BRAND} | Model: ${Build.MODEL} | SDK: ${Build.VERSION.SDK_INT}"
        
        // 5. Firebase integrity check
        val isFirebaseInitialized = try {
            FirebaseApp.getInstance() != null
            true
        } catch (e: IllegalStateException) {
            false
        }
        report.isFirebaseInitialized = isFirebaseInitialized
        
        // 6. Formulate Diagnostic Root Cause Recommendation
        if (isTestContext && isHiltApplication) {
            report.primaryRecommendation = "CRITICAL: The instrumentation tests are running with the full ClarityBoostApp application class which uses Hilt dependency injection. Since Hilt isn't fully configured in the test suite (lack of @HiltAndroidTest), Hilt trying to inject the application variables on startup causes an immediate Process Crash with no error files showing. Action: Ensure a custom non-Hilt test runner is registered in build.gradle.kts (e.g. ClarityBoostTestRunner)."
        } else if (isTestContext) {
            report.primaryRecommendation = "HEALTHY: Instrumentation tests are running correctly with a decoupled or lightweight test application."
        } else {
            report.primaryRecommendation = "NORMAL: App running in production/normal mode. Ensure internet connectivity, sound API configs, and Firebase service.json configurations remain integral."
        }
        
        AppDiagnosticsLogger.i(TAG, "Diagnostics Completed. Root Cause Report generated:\n$report")
        return report
    }
}

class RootCauseReport {
    var isTestContext: Boolean = false
    var applicationClassName: String = ""
    var isHiltApplication: Boolean = false
    var memorySummary: String = ""
    var deviceInfo: String = ""
    var isFirebaseInitialized: Boolean = false
    var primaryRecommendation: String = ""

    override fun toString(): String {
        return """
            --- ROOT CAUSE DIAGNOSTICS REPORT ---
            * Running in Test Context: $isTestContext
            * Current Application Class: $applicationClassName
            * Is Hilt Application Active: $isHiltApplication
            * Firebase Initialized: $isFirebaseInitialized
            * System Memory: $memorySummary
            * Device details: $deviceInfo
            * PRIMARY ROOT CAUSE & RECOMMENDATION: 
              $primaryRecommendation
            -------------------------------------
        """.trimIndent()
    }
}
