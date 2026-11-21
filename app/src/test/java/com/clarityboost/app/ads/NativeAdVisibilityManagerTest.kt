package com.clarityboost.app.ads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NativeAdVisibilityManagerTest {

    private lateinit var manager: NativeAdVisibilityManager

    @Before
    fun setUp() {
        manager = NativeAdVisibilityManager()
    }

    @Test
    fun shouldShowNativeAd_forPremiumUser_returnsFalseOnAllScreens() {
        assertFalse(manager.shouldShowNativeAd("home", isPremium = true))
        assertFalse(manager.shouldShowNativeAd("history_screen", isPremium = true))
        assertFalse(manager.shouldShowNativeAd("user_profile", isPremium = true))
        assertFalse(manager.shouldShowNativeAd("notification_settings_screen", isPremium = true))
    }

    @Test
    fun shouldShowNativeAd_forFreeUser_returnsTrueOnAllowedScreens() {
        assertTrue(manager.shouldShowNativeAd("home", isPremium = false))
        assertTrue(manager.shouldShowNativeAd("history_screen", isPremium = false))
        assertTrue(manager.shouldShowNativeAd("user_profile", isPremium = false))
        assertTrue(manager.shouldShowNativeAd("notification_settings_screen", isPremium = false))
        assertTrue(manager.shouldShowNativeAd("history", isPremium = false))
        assertTrue(manager.shouldShowNativeAd("profile", isPremium = false))
        assertTrue(manager.shouldShowNativeAd("home_screen", isPremium = false))
        assertTrue(manager.shouldShowNativeAd("home?section=featured", isPremium = false))
    }

    @Test
    fun shouldShowNativeAd_forFreeUser_returnsFalseOnBlockedScreens() {
        assertFalse(manager.shouldShowNativeAd("enhance_screen", isPremium = false))
        assertFalse(manager.shouldShowNativeAd("enhancement_selection", isPremium = false))
        assertFalse(manager.shouldShowNativeAd("result_screen", isPremium = false))
        assertFalse(manager.shouldShowNativeAd("subscription_screen", isPremium = false))
        assertFalse(manager.shouldShowNativeAd("auth_screen", isPremium = false))
        assertFalse(manager.shouldShowNativeAd("login", isPremium = false))
        assertFalse(manager.shouldShowNativeAd("register", isPremium = false))
        assertFalse(manager.shouldShowNativeAd("result_screen?jobId=123", isPremium = false))
    }

    @Test
    fun dismissAd_hidesNativeAdImmediately() {
        // Initially visible on home
        assertTrue(manager.shouldShowNativeAd("home", isPremium = false))
        assertFalse(manager.isDismissed.value)

        // Dismiss ad
        manager.dismissAd()

        // Should now be dismissed and hidden
        assertTrue(manager.isDismissed.value)
        assertFalse(manager.shouldShowNativeAd("home", isPremium = false))
    }
}
