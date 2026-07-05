package com.clarityboost.app.error

import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

class CrashlyticsTree : Timber.Tree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (priority == Log.VERBOSE || priority == Log.DEBUG) {
            return
        }

        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("[$tag] $message")

            if (t != null) {
                crashlytics.recordException(t)
            }
        } catch (e: Throwable) {
            Log.e("CrashlyticsTree", "Failed to log to Crashlytics", e)
        }
    }
}
