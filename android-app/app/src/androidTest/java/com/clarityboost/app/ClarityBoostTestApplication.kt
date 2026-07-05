package com.clarityboost.app

import android.app.Application
import android.util.Log

class ClarityBoostTestApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.i("TestApp", "ClarityBoostTestApplication created successfully. Bypassing Hilt injection during instrumentation tests for optimal stability.")
        
        // Analyze environment integrity on startup and log root cause diagnosis report
        try {
            com.clarityboost.app.diagnostics.testing.TestRootCauseDetector.analyzeEnvironment(this)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }
}
