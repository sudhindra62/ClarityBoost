package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.ads.AdMonetizationManager
import com.clarityboost.app.ads.AdRewardCreditSystem
import com.clarityboost.app.analytics.AnalyticsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.*
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(manifest=Config.NONE)
class RewardedAdViewModelTest {

    private lateinit var adMonetizationManager: AdMonetizationManager
    private lateinit var adRewardCreditSystem: AdRewardCreditSystem
    private lateinit var analyticsManager: AnalyticsManager
    private lateinit var viewModel: RewardedAdViewModel
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        adMonetizationManager = mock(AdMonetizationManager::class.java)
        adRewardCreditSystem = mock(AdRewardCreditSystem::class.java)
        analyticsManager = mock(AnalyticsManager::class.java)
        viewModel = RewardedAdViewModel(adMonetizationManager, adRewardCreditSystem, analyticsManager)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `showImageRewardedAd sets state to SHOWING initially`() = runTest(testDispatcher) {
        val mockActivity = mock(Activity::class.java)
        viewModel.showImageRewardedAd(mockActivity)
        assertEquals(AdState.SHOWING, viewModel.imageAdState.value)
    }
}
