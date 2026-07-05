package com.clarityboost.app.remoteconfig

import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Task
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest=Config.NONE)
class RemoteConfigManagerTest {

    private lateinit var firebaseRemoteConfig: FirebaseRemoteConfig
    private lateinit var remoteConfigManager: RemoteConfigManager

    @Before
    fun setup() {
        firebaseRemoteConfig = mockk(relaxed = true)
        val mockVoidTask = mockk<Task<Void>>(relaxed = true)
        every { firebaseRemoteConfig.setDefaultsAsync(any<Int>()) } returns mockVoidTask
        every { firebaseRemoteConfig.setConfigSettingsAsync(any()) } returns mockVoidTask
        
        // Mock default values for fromFirebase
        every { firebaseRemoteConfig.getBoolean("enable_video_enhancement") } returns false
        every { firebaseRemoteConfig.getString("home_cta_text") } returns "Enhance Photo"
        every { firebaseRemoteConfig.getString("subscription_screen_variant") } returns "yearly_first"
        every { firebaseRemoteConfig.getString("onboarding_variant") } returns "standard"
        every { firebaseRemoteConfig.getLong("free_user_daily_credits") } returns 5L
        every { firebaseRemoteConfig.getLong("premium_monthly_price_inr") } returns 499L
        every { firebaseRemoteConfig.getLong("premium_yearly_price_inr") } returns 2999L
        every { firebaseRemoteConfig.getLong("max_file_size_mb_free") } returns 10L
        every { firebaseRemoteConfig.getLong("max_file_size_mb_premium") } returns 50L
        every { firebaseRemoteConfig.getLong("rewarded_ad_cooldown_minutes") } returns 30L
        every { firebaseRemoteConfig.getBoolean("enable_colorize_feature") } returns true
        every { firebaseRemoteConfig.getBoolean("show_referral_feature") } returns true
        every { firebaseRemoteConfig.getString("maintenance_message") } returns ""
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `test default values used when fetch fails`() = runTest {
        val mockFetchTask = mockk<Task<Boolean>>(relaxed = true)
        every { mockFetchTask.isSuccessful } returns false
        every { mockFetchTask.addOnCompleteListener(any()) } answers {
            val listener = arg<OnCompleteListener<Boolean>>(0)
            listener.onComplete(mockFetchTask)
            mockFetchTask
        }
        every { firebaseRemoteConfig.fetchAndActivate() } returns mockFetchTask
        
        remoteConfigManager = RemoteConfigManager(firebaseRemoteConfig)
        
        val currentConfig = remoteConfigManager.currentConfig
        
        assertEquals(false, currentConfig.enableVideoEnhancement)
        assertEquals("Enhance Photo", currentConfig.homeCtaText)
        assertEquals(5, currentConfig.freeUserDailyCredits)
    }

    @Test
    fun `test config values update after successful fetch`() = runTest {
        val mockFetchTask = mockk<Task<Boolean>>(relaxed = true)
        every { mockFetchTask.isSuccessful } returns true
        every { mockFetchTask.result } returns true
        every { mockFetchTask.addOnCompleteListener(any()) } answers {
            every { firebaseRemoteConfig.getBoolean("enable_video_enhancement") } returns true
            every { firebaseRemoteConfig.getString("home_cta_text") } returns "Try it now"
            
            val listener = arg<OnCompleteListener<Boolean>>(0)
            listener.onComplete(mockFetchTask)
            mockFetchTask
        }
        every { firebaseRemoteConfig.fetchAndActivate() } returns mockFetchTask
        
        remoteConfigManager = RemoteConfigManager(firebaseRemoteConfig)
        
        val currentConfig = remoteConfigManager.currentConfig
        assertEquals(true, currentConfig.enableVideoEnhancement)
        assertEquals("Try it now", currentConfig.homeCtaText)
    }
}
