package com.clarityboost.app.analytics

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionTracker @Inject constructor() {
    
    private var sessionStartTime: Long = 0
    private var lastBackgroundTime: Long = 0
    
    fun onAppForeground(currentTimeMillis: Long = System.currentTimeMillis()) {
        val timeInBackground = currentTimeMillis - lastBackgroundTime
        if (lastBackgroundTime == 0L || timeInBackground > 30 * 60 * 1000) {
            // New session
            sessionStartTime = currentTimeMillis
        }
    }
    
    fun onAppBackground(currentTimeMillis: Long = System.currentTimeMillis()) {
        lastBackgroundTime = currentTimeMillis
    }
    
    fun getSessionDuration(currentTimeMillis: Long = System.currentTimeMillis()): Long {
        if (sessionStartTime == 0L) return 0L
        return currentTimeMillis - sessionStartTime
    }

    fun incrementScreenView() {
        // Track number of screens viewed during session if needed
    }
}
