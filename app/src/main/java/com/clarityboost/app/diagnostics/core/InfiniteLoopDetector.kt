package com.clarityboost.app.diagnostics.core

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

object InfiniteLoopDetector {
    private const val TAG = "InfiniteLoopDetector"
    private const val MAX_ITERATIONS = 100000

    fun detect(loopName: String, iteration: Int) {
        if (iteration > MAX_ITERATIONS) {
            val exception = RuntimeException("Potential Infinite Loop Detected in $loopName at iteration $iteration")
            AppDiagnosticsLogger.e(TAG, "Infinite loop risk", exception)
            AppHealthReporter.reportPerformanceIssue("Infinite Loop Risk in $loopName")
            throw exception // Fail fast in dev
        }
    }
}
