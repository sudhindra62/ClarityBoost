package com.clarityboost.app.diagnostics.testing

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.sqrt

object HeavyLoadStressTester {
    private const val TAG = "HeavyLoadTester"

    fun runCpuStressTest() {
        AppDiagnosticsLogger.w(TAG, "Starting Heavy CPU Stress Test")
        CoroutineScope(Dispatchers.Default).launch {
            val startTime = System.currentTimeMillis()
            var result = 0.0
            for (i in 0..10_000) {
                result += sqrt(i.toDouble())
            }
            val duration = System.currentTimeMillis() - startTime
            AppDiagnosticsLogger.i(TAG, "CPU Stress Test completed in $duration ms. Result: $result")
        }
    }
}
