package com.clarityboost.app.ads

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NativeAdVisibilityManagerTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testNativeAdHiddenOnFocusScreens() = runTest(testDispatcher) {
        val manager = NativeAdVisibilityManager()
        assertFalse("Should hide on enhancement", manager.shouldShowNativeAd("enhancement", false))
        assertFalse("Should hide on result", manager.shouldShowNativeAd("result", false))
        assertTrue("Should show on home", manager.shouldShowNativeAd("home", false))
    }

    @Test
    fun testDismissTimerResetsCorrectly() = runTest(testDispatcher) {
        val manager = NativeAdVisibilityManager()
        assertTrue("Initially should show ad", manager.shouldShowNativeAd("home", false))
        
        manager.dismissAd()
        
        assertFalse("Ad should be hidden immediately after dismiss", manager.shouldShowNativeAd("home", false))
        
        testScheduler.advanceTimeBy(5 * 60 * 1000L + 1L)
        testScheduler.runCurrent()
        
        assertTrue("Ad should be visible again after 5 minutes", manager.shouldShowNativeAd("home", false))
    }
}
