package com.clarityboost.app.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionTrackerTest {

    private lateinit var sessionTracker: SessionTracker

    @Before
    fun setup() {
        sessionTracker = SessionTracker()
    }

    @Test
    fun `test session duration calculated correctly`() {
        val startTime = 1000L
        sessionTracker.onAppForeground(startTime)
        
        val currentTime = 5000L
        val duration = sessionTracker.getSessionDuration(currentTime)
        
        assertEquals(4000L, duration)
    }

    @Test
    fun `test new session started after app backgrounds for 30+ minutes`() {
        val startTime = 1000L
        sessionTracker.onAppForeground(startTime)
        
        val backgroundTime = 5000L
        sessionTracker.onAppBackground(backgroundTime)
        
        // 31 minutes later
        val newForegroundTime = backgroundTime + (31 * 60 * 1000)
        sessionTracker.onAppForeground(newForegroundTime)
        
        // Duration right after new foreground should be 0 or small relative to new session
        val duration = sessionTracker.getSessionDuration(newForegroundTime)
        assertEquals(0L, duration)
        
        // Total duration since very first start was way larger, proving it reset
        assertTrue(duration < 31 * 60 * 1000)
    }
}
