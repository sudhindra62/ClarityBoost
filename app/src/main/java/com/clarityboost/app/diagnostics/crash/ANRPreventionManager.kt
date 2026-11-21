package com.clarityboost.app.diagnostics.crash

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ANRPreventionManager {
    private const val TAG = "ANRPrevention"

    suspend fun <T> offloadHeavyWork(taskName: String, block: suspend () -> T): T {
        AppDiagnosticsLogger.i(TAG, "Offloading heavy work to IO Thread: $taskName")
        return withContext(Dispatchers.IO) {
            block()
        }
    }
}
