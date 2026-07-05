package com.clarityboost.app.diagnostics.performance

import android.view.Choreographer
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object UIResponsivenessTracker {
    private const val TAG = "UIResponsiveness"
    private var lastFrameTimeNanos: Long = 0
    private const val FRAME_DELAY_WARNING_MS = 32L // ~2 frames drop warning

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (lastFrameTimeNanos != 0L) {
                val timeDifferenceMs = (frameTimeNanos - lastFrameTimeNanos) / 1_000_000
                if (timeDifferenceMs > FRAME_DELAY_WARNING_MS) {
                    AppDiagnosticsLogger.w(TAG, "UI Lag Detected: Frame took $timeDifferenceMs ms to render")
                    if (timeDifferenceMs > 100L) {
                        AppHealthReporter.reportPerformanceIssue("Major UI Lag: $timeDifferenceMs ms")
                    }
                }
            }
            lastFrameTimeNanos = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun setup() {
        AppDiagnosticsLogger.i(TAG, "Setting up UI Responsiveness Tracker")
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }
}
