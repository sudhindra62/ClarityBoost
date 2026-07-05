package com.clarityboost.app

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner

class ClarityBoostTestRunner : AndroidJUnitRunner() {

    override fun onCreate(arguments: Bundle) {
        // Automatically inject the custom diagnostic listener into the runner arguments
        val currentListeners = arguments.getString("listener")
        val customListener = ClarityBoostTestRunListener::class.java.name
        val updatedListeners = if (currentListeners.isNullOrEmpty()) {
            customListener
        } else {
            "$currentListeners,$customListener"
        }
        arguments.putString("listener", updatedListeners)
        
        super.onCreate(arguments)
    }

    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application {
        return super.newApplication(cl, dagger.hilt.android.testing.HiltTestApplication::class.java.name, context)
    }
}
