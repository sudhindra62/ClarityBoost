package com.clarityboost.app.diagnostics.performance

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object RenderPerformanceMonitor {
    private const val TAG = "RenderMonitor"

    fun logRenderTime(componentName: String, renderTimeMs: Long) {
        if (renderTimeMs > 16) {
            AppDiagnosticsLogger.w(TAG, "Component $componentName took $renderTimeMs ms to render, violating 60fps rule.")
        }
        if (renderTimeMs > 100) {
            AppHealthReporter.reportPerformanceIssue("Component $componentName rendered very slowly: $renderTimeMs ms")
        }
    }
}
