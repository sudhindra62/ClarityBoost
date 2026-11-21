package com.clarityboost.app.ads

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.data.repository.UserRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SmartInterstitialManagerTest {

    private lateinit var context: Context
    private val adSequenceController = mock(AdSequenceController::class.java)
    private val adPrefs = mock(AdPreferencesManager::class.java)
    private val userRepository = mock(UserRepositoryImpl::class.java)
    private val adRewardCreditSystem = mock(AdRewardCreditSystem::class.java)
    private val analyticsManager = mock(AnalyticsManager::class.java)
    private val adRevenueTracker = mock(AdRevenueTracker::class.java)

    private lateinit var manager: SmartInterstitialManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        manager = SmartInterstitialManager(
            context = context,
            adSequenceController = adSequenceController,
            adPrefs = adPrefs,
            userRepository = userRepository,
            adRewardCreditSystem = adRewardCreditSystem,
            analyticsManager = analyticsManager,
            adRevenueTracker = adRevenueTracker
        )
    }

    @Test
    fun initialState_showPromptIsFalse() {
        assertFalse("Prompt should initially be hidden", manager.showPrompt.value)
    }

    @Test
    fun checkAndTriggerPrompt_countNotMultipleOfThree_doesNotTriggerPrompt(): Unit = runBlocking {
        // First enhancement (count = 1)
        `when`(adPrefs.incrementEnhancementCount()).thenReturn(1)
        manager.checkAndTriggerPrompt()
        assertFalse(manager.showPrompt.value)

        // Second enhancement (count = 2)
        `when`(adPrefs.incrementEnhancementCount()).thenReturn(2)
        manager.checkAndTriggerPrompt()
        assertFalse(manager.showPrompt.value)

        // Fourth enhancement (count = 4)
        `when`(adPrefs.incrementEnhancementCount()).thenReturn(4)
        manager.checkAndTriggerPrompt()
        assertFalse(manager.showPrompt.value)
    }

    @Test
    fun dismissPrompt_setsShowPromptToFalse() {
        manager.dismissPrompt()
        assertFalse(manager.showPrompt.value)
    }
}
