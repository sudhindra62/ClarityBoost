package com.clarityboost.app.ads

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class AdSequenceControllerTest {

    private val adPrefs = mock(AdPreferencesManager::class.java)
    private lateinit var controller: AdSequenceController

    @Before
    fun setUp() {
        controller = AdSequenceController(adPrefs)
    }

    @Test
    fun isAdAllowed_whenFullscreenAdCurrentlyShowing_returnsFalse(): Unit = runBlocking {
        controller.setShowingFullscreenAd(true)

        assertFalse(controller.isAdAllowed(AdType.APP_OPEN))
        assertFalse(controller.isAdAllowed(AdType.REWARDED_INTERSTITIAL))
        assertFalse(controller.isAdAllowed(AdType.REWARDED_IMAGE))
        assertFalse(controller.isAdAllowed(AdType.REWARDED_VIDEO))
        assertFalse(controller.isAdAllowed(AdType.NATIVE))
        assertFalse(controller.isAdAllowed(AdType.BANNER))
    }

    @Test
    fun isAdAllowed_rewardedImageAndVideo_bypassesCooldown(): Unit = runBlocking {
        // Even if an ad was shown just 1 second ago
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - 1000L)

        assertTrue(controller.isAdAllowed(AdType.REWARDED_IMAGE))
        assertTrue(controller.isAdAllowed(AdType.REWARDED_VIDEO))
    }

    @Test
    fun isAdAllowed_passiveAds_alwaysAllowed(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - 1000L)

        assertTrue(controller.isAdAllowed(AdType.NATIVE))
        assertTrue(controller.isAdAllowed(AdType.BANNER))
    }

    @Test
    fun isAdAllowed_appOpen_within90SecondsOfAnyFullscreen_returnsFalse(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - 30_000L) // 30s ago (< 90s)
        `when`(adPrefs.getLastAppOpenTime()).thenReturn(now - (5 * 60 * 60 * 1000L)) // 5 hours ago

        assertFalse("App open ad should be blocked if any fullscreen ad was shown < 90s ago",
            controller.isAdAllowed(AdType.APP_OPEN))
    }

    @Test
    fun isAdAllowed_appOpen_after90Seconds_within4HoursCooldown_returnsFalse(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - 120_000L) // 2 minutes ago (> 90s)
        `when`(adPrefs.getLastAppOpenTime()).thenReturn(now - (2 * 60 * 60 * 1000L)) // 2 hours ago (< 4h)

        assertFalse("App open ad should be blocked within 4-hour cooldown",
            controller.isAdAllowed(AdType.APP_OPEN))
    }

    @Test
    fun isAdAllowed_appOpen_after4HoursAnd90Seconds_returnsTrue(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - (5 * 60 * 60 * 1000L))
        `when`(adPrefs.getLastAppOpenTime()).thenReturn(now - (5 * 60 * 60 * 1000L)) // 5 hours ago (> 4h)

        assertTrue("App open ad should be allowed after 4-hour cooldown",
            controller.isAdAllowed(AdType.APP_OPEN))
    }

    @Test
    fun isAdAllowed_rewardedInterstitial_within90SecondsOfAnyFullscreen_returnsFalse(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - 45_000L) // 45s ago (< 90s)
        `when`(adPrefs.getLastInterstitialTime()).thenReturn(now - (10 * 60 * 1000L)) // 10 minutes ago

        assertFalse("Interstitial should be blocked if any fullscreen ad was shown < 90s ago",
            controller.isAdAllowed(AdType.REWARDED_INTERSTITIAL))
    }

    @Test
    fun isAdAllowed_rewardedInterstitial_after90Seconds_within3MinuteCooldown_returnsFalse(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - 100_000L) // 100s ago (> 90s)
        `when`(adPrefs.getLastInterstitialTime()).thenReturn(now - 120_000L) // 2 minutes ago (< 3 min)

        assertFalse("Interstitial should be blocked within 3-minute cooldown",
            controller.isAdAllowed(AdType.REWARDED_INTERSTITIAL))
    }

    @Test
    fun isAdAllowed_rewardedInterstitial_after3MinutesAnd90Seconds_returnsTrue(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        `when`(adPrefs.getLastFullscreenAdTime()).thenReturn(now - (5 * 60 * 1000L))
        `when`(adPrefs.getLastInterstitialTime()).thenReturn(now - (4 * 60 * 1000L)) // 4 minutes ago (> 3 min)

        assertTrue("Interstitial should be allowed after 3-minute cooldown and > 90s from fullscreen",
            controller.isAdAllowed(AdType.REWARDED_INTERSTITIAL))
    }

    @Test
    fun recordAdShown_forAppOpen_updatesFullscreenAndAppOpenTimes(): Unit = runBlocking {
        controller.recordAdShown(AdType.APP_OPEN)

        verify(adPrefs).setLastFullscreenAdTime(org.mockito.ArgumentMatchers.anyLong())
        verify(adPrefs).setLastAppOpenTime(org.mockito.ArgumentMatchers.anyLong())
        verify(adPrefs, never()).setLastInterstitialTime(org.mockito.ArgumentMatchers.anyLong())
    }

    @Test
    fun recordAdShown_forRewardedInterstitial_updatesFullscreenAndInterstitialTimes(): Unit = runBlocking {
        controller.recordAdShown(AdType.REWARDED_INTERSTITIAL)

        verify(adPrefs).setLastFullscreenAdTime(org.mockito.ArgumentMatchers.anyLong())
        verify(adPrefs).setLastInterstitialTime(org.mockito.ArgumentMatchers.anyLong())
        verify(adPrefs, never()).setLastAppOpenTime(org.mockito.ArgumentMatchers.anyLong())
    }

    @Test
    fun recordAdShown_forNative_doesNotUpdateFullscreenOrTimers(): Unit = runBlocking {
        controller.recordAdShown(AdType.NATIVE)

        verify(adPrefs, never()).setLastFullscreenAdTime(org.mockito.ArgumentMatchers.anyLong())
        verify(adPrefs, never()).setLastAppOpenTime(org.mockito.ArgumentMatchers.anyLong())
        verify(adPrefs, never()).setLastInterstitialTime(org.mockito.ArgumentMatchers.anyLong())
    }
}
