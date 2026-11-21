package com.clarityboost.app.diagnostics.lifecycle

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object AppLifecycleMonitor : Application.ActivityLifecycleCallbacks {
    private const val TAG = "LifecycleMonitor"
    private var activeActivitiesCount = 0

    fun setup(application: Application) {
        application.registerActivityLifecycleCallbacks(this)
        AppDiagnosticsLogger.i(TAG, "Lifecycle monitoring established.")
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        AppDiagnosticsLogger.d(TAG, "Activity Created: ${activity.localClassName}")
        if (savedInstanceState != null) {
            AppDiagnosticsLogger.d(TAG, "Restoring state for: ${activity.localClassName}")
        }
    }

    override fun onActivityStarted(activity: Activity) {
        activeActivitiesCount++
        AppDiagnosticsLogger.d(TAG, "Activity Started: ${activity.localClassName}. Active count: $activeActivitiesCount")
    }

    override fun onActivityResumed(activity: Activity) {
        AppDiagnosticsLogger.i(TAG, "Activity Resumed: ${activity.localClassName}")
    }

    override fun onActivityPaused(activity: Activity) {
        AppDiagnosticsLogger.i(TAG, "Activity Paused: ${activity.localClassName}")
    }

    override fun onActivityStopped(activity: Activity) {
        activeActivitiesCount--
        AppDiagnosticsLogger.d(TAG, "Activity Stopped: ${activity.localClassName}. Active count: $activeActivitiesCount")
        if (activeActivitiesCount < 0) {
            AppHealthReporter.reportCrash(IllegalStateException("Active activity count < 0"), "Lifecycle mismatch")
        }
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
        AppDiagnosticsLogger.d(TAG, "Activity SaveInstanceState: ${activity.localClassName}")
    }

    override fun onActivityDestroyed(activity: Activity) {
        AppDiagnosticsLogger.d(TAG, "Activity Destroyed: ${activity.localClassName}")
    }
}
