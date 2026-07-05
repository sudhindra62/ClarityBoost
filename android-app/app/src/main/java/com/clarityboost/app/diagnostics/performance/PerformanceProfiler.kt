package com.clarityboost.app.diagnostics.performance

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

object PerformanceProfiler {
    private const val TAG = "PerformanceProfiler"
    private val taskTimers = mutableMapOf<String, Long>()

    fun startTask(taskName: String) {
        taskTimers[taskName] = System.currentTimeMillis()
        AppDiagnosticsLogger.d(TAG, "Task started: $taskName")
    }

    fun endTask(taskName: String) {
        val startTime = taskTimers.remove(taskName)
        if (startTime != null) {
            val duration = System.currentTimeMillis() - startTime
            AppDiagnosticsLogger.i(TAG, "Task ended: $taskName took $duration ms")
        } else {
            AppDiagnosticsLogger.w(TAG, "Task $taskName was not started")
        }
    }
    
    inline fun <T> measure(taskName: String, block: () -> T): T {
        startTask(taskName)
        val result = block()
        endTask(taskName)
        return result
    }
}
