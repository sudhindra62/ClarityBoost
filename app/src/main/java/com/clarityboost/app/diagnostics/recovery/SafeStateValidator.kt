package com.clarityboost.app.diagnostics.recovery

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

object SafeStateValidator {
    private const val TAG = "StateValidator"

    fun validateState(stateName: String, isValid: Boolean, onInvalid: () -> Unit) {
        if (!isValid) {
            AppDiagnosticsLogger.w(TAG, "Invalid state detected: $stateName. Executing recovery logic.")
            onInvalid()
        }
    }
}
