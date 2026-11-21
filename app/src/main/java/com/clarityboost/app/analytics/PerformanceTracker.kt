package com.clarityboost.app.analytics

import com.google.firebase.perf.metrics.Trace
import javax.inject.Inject
import javax.inject.Singleton
import android.util.Log

@Singleton
class PerformanceTracker @Inject constructor() {

    private fun getFirebasePerformance(): com.google.firebase.perf.FirebasePerformance? {
        return try {
            val perf = com.google.firebase.perf.FirebasePerformance.getInstance()
            perf.isPerformanceCollectionEnabled = false
            perf
        } catch (e: Throwable) {
            null
        }
    }

    fun startTrace(traceName: String): Trace? {
        return try {
            val trace = getFirebasePerformance()?.newTrace(traceName)
            trace?.start()
            trace
        } catch (e: Throwable) {
            Log.e("PerformanceTracker", "startTrace failed", e)
            null
        }
    }

    fun stopTrace(trace: Trace?) {
        try {
            trace?.stop()
        } catch (e: Throwable) {}
    }

    fun incrementMetric(trace: Trace?, metric: String, value: Long = 1) {
        try {
            trace?.incrementMetric(metric, value)
        } catch (e: Throwable) {}
    }

    fun putAttribute(trace: Trace?, key: String, value: String) {
        try {
            trace?.putAttribute(key, value)
        } catch (e: Throwable) {}
    }
}
