package com.clarityboost.app.diagnostics.crash

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter
import kotlinx.coroutines.CoroutineExceptionHandler

object CrashSafeCoroutineHandler {
    private const val TAG = "CoroutineHandler"

    val globalExceptionHandler = CoroutineExceptionHandler { context, exception ->
        AppDiagnosticsLogger.e(TAG, "Unhandled coroutine exception in $context", exception)
        AppHealthReporter.reportCrash(exception, "Coroutine Exception Context: $context")
    }

    fun safeScope(additionalContext: kotlin.coroutines.CoroutineContext = kotlin.coroutines.EmptyCoroutineContext): kotlin.coroutines.CoroutineContext {
        return globalExceptionHandler + additionalContext
    }
}
