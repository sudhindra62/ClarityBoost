package com.clarityboost.app.diagnostics.testing

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import kotlinx.coroutines.delay

object MemoryPressureSimulator {
    private const val TAG = "MemorySimulator"

    suspend fun simulateMemoryPressure() {
        AppDiagnosticsLogger.w(TAG, "Simulating memory pressure (allocating unused arrays).")
        try {
            val list = mutableListOf<ByteArray>()
            for (i in 1..5) {
                list.add(ByteArray(1024 * 1024 * 1)) // 1MB per iteration
                delay(10)
            }
            AppDiagnosticsLogger.i(TAG, "Memory pressure simulation done. Releasing.")
            list.clear()
            System.gc()
        } catch (e: OutOfMemoryError) {
            AppDiagnosticsLogger.e(TAG, "OOM triggered during simulation!", e)
        }
    }
}
