package com.clarityboost.app.diagnostics.core

import android.util.Log

object AppDiagnosticsLogger {
    private const val GLOBAL_TAG = "ClarityBoost_Diagnostics"

    fun d(tag: String, message: String) {
        Log.d("${GLOBAL_TAG}_$tag", message)
    }

    fun i(tag: String, message: String) {
        Log.i("${GLOBAL_TAG}_$tag", message)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.w("${GLOBAL_TAG}_$tag", message, throwable)
        } else {
            Log.w("${GLOBAL_TAG}_$tag", message)
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.e("${GLOBAL_TAG}_$tag", message, throwable)
        } else {
            Log.e("${GLOBAL_TAG}_$tag", message)
        }
    }
}
