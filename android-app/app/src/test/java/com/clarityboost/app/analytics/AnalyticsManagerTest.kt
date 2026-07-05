package com.clarityboost.app.analytics

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.analytics.FirebaseAnalytics
import io.mockk.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(manifest=Config.NONE)
class AnalyticsManagerTest {

    private lateinit var firebaseAnalytics: FirebaseAnalytics
    private lateinit var analyticsManager: AnalyticsManager

    @Before
    fun setup() {
        firebaseAnalytics = mockk(relaxed = true)
        analyticsManager = AnalyticsManager(firebaseAnalytics)
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `test every AnalyticsEvent maps to correct Firebase event name`() {
        analyticsManager.logEvent(AnalyticsEvent.AppOpen("test"))
        verify { firebaseAnalytics.logEvent("app_open", any()) }

        analyticsManager.logEvent(AnalyticsEvent.SubscriptionPurchaseStarted("yearly"))
        verify { firebaseAnalytics.logEvent("subscription_purchase_started", any()) }
    }

    @Test
    fun `test user properties set correctly`() {
        analyticsManager.setUserProperty("theme", "dark")
        verify { firebaseAnalytics.setUserProperty("theme", "dark") }
    }

    @Test
    fun `test exception in analytics never crashes app`() {
        every { firebaseAnalytics.logEvent(any(), any()) } throws RuntimeException("Firebase error")
        
        // This should not throw an exception to the caller
        analyticsManager.logEvent(AnalyticsEvent.AppOpen("test"))
        
        verify { firebaseAnalytics.logEvent("app_open", any()) }
    }
}
