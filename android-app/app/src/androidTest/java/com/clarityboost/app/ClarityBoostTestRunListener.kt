package com.clarityboost.app

import android.util.Log
import org.junit.runner.Description
import org.junit.runner.notification.Failure
import org.junit.runner.notification.RunListener

class ClarityBoostTestRunListener : RunListener() {
    private val TAG = "TestDiagnosticReport"

    override fun testStarted(description: Description?) {
        val msg = "🧪 TEST STARTED: ${description?.className} -> ${description?.methodName}"
        Log.i(TAG, msg)
        System.out.println(msg)
    }

    override fun testFailure(failure: Failure?) {
        val description = failure?.description
        val exception = failure?.exception
        
        val errorHeader = "❌ TEST FAILURE DETECTED IN CLASS: ${description?.className} -> METHOD: ${description?.methodName}"
        val errorReason = "REASON: ${failure?.message}"
        val trace = exception?.stackTraceToString() ?: "No stacktrace available."
        
        Log.e(TAG, errorHeader)
        Log.e(TAG, errorReason)
        Log.e(TAG, "STACKTRACE:\n$trace")
        
        // Output with clear distinct separators to System.err so it displays prominently in Android Studio's Console
        System.err.println("\n\n=================================== TEST DIAGNOSTIC REPORT ===================================")
        System.err.println(errorHeader)
        System.err.println(errorReason)
        System.err.println("---------------------------------------- STACK TRACE ----------------------------------------")
        System.err.println(trace)
        System.err.println("==============================================================================================\n\n")
        
        try {
            val stats = "Heap Info - Total: ${Runtime.getRuntime().totalMemory() / 1024 / 1024}MB | Free: ${Runtime.getRuntime().freeMemory() / 1024 / 1024}MB"
            System.err.println("RESOURCES STATUS: $stats")
        } catch (t: Throwable) {
            // Ignore stats fetch failure
        }
    }

    override fun testFinished(description: Description?) {
        val msg = "✅ TEST FINISHED: ${description?.className} -> ${description?.methodName}"
        Log.i(TAG, msg)
        System.out.println(msg)
    }
}
