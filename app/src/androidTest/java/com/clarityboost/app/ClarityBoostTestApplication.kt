package com.clarityboost.app

import android.app.Application
import android.util.Log

class ClarityBoostTestApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        Log.i("TestApp", "ClarityBoostTestApplication created successfully. Bypassing Hilt injection during instrumentation tests for optimal stability.")
    }
}

