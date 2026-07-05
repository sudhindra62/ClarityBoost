package com.clarityboost.app.error

import com.google.firebase.crashlytics.FirebaseCrashlytics
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test

class CrashReporterTest {

    private lateinit var crashlytics: FirebaseCrashlytics
    private lateinit var crashReporter: CrashReporter

    @Before
    fun setup() {
        crashlytics = mockk(relaxed = true)
        mockkStatic(FirebaseCrashlytics::class)
        every { FirebaseCrashlytics.getInstance() } returns crashlytics
        crashReporter = CrashReporter()
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `test non-fatal exception logged with correct context`() {
        val exception = RuntimeException("Test Exception")
        val context = mapOf("screen" to "Home", "action" to "enhance")
        
        crashReporter.logNonFatal(exception, context)
        
        verify { crashlytics.setCustomKey("screen", "Home") }
        verify { crashlytics.setCustomKey("action", "enhance") }
        verify { crashlytics.recordException(exception) }
    }

    @Test
    fun `test userId cleared on logout`() {
        crashReporter.clearUserId()
        
        verify { crashlytics.setUserId("") }
    }
}
