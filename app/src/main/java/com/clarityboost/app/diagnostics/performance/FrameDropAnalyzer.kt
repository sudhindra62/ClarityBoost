package com.clarityboost.app.diagnostics.performance

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object FrameDropAnalyzer {
    private const val TAG = "FrameDropAnalyzer"

    fun analyzeFrameDrops(drops: Int) {
        if (drops > 5) {
            AppDiagnosticsLogger.w(TAG, "High frame drops detected: $drops frames missed")
            if (drops > 30) {
            	AppHealthReporter.reportPerformanceIssue("Severe Rendering Bottleneck: $drops frames dropped")
            }
        }
    }
}
