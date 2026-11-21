package com.clarityboost.app.diagnostics.recovery

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object RuntimeRecoveryManager {
    private const val TAG = "RecoveryManager"

    fun <T> executeSafely(operationName: String, fallback: T, block: () -> T): T {
        return try {
            block()
        } catch (e: Exception) {
            AppDiagnosticsLogger.e(TAG, "Operation '$operationName' failed, using fallback.", e)
            AppHealthReporter.reportCrash(e, "Safe Execution Fallback used for: $operationName")
            fallback
        }
    }
}
