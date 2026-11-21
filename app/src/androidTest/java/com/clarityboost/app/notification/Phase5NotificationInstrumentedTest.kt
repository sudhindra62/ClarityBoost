package com.clarityboost.app.notification

import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.navigation.DeepLinkDestination
import com.clarityboost.app.navigation.DeepLinkHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase5NotificationInstrumentedTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager
    private lateinit var channelManager: NotificationChannelManager
    private lateinit var deepLinkHandler: DeepLinkHandler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        channelManager = NotificationChannelManager(context)
        deepLinkHandler = DeepLinkHandler(context)
    }

    @Test
    fun testNotificationChannels_areCreatedWithCorrectAttributesOnDevice() {
        channelManager.createAllChannels()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 1. Enhancement Results
            val enhancementChannel = notificationManager.getNotificationChannel(
                NotificationChannelManager.CHANNEL_ID_ENHANCEMENT_RESULTS
            )
            assertNotNull("Enhancement results channel must exist", enhancementChannel)
            assertEquals("Enhancement Results", enhancementChannel.name)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, enhancementChannel.importance)
            assertTrue("Vibration must be enabled for enhancement results", enhancementChannel.shouldVibrate())

            // 2. Credits & Rewards
            val creditsChannel = notificationManager.getNotificationChannel(
                NotificationChannelManager.CHANNEL_ID_CREDITS_ALERTS
            )
            assertNotNull("Credits alerts channel must exist", creditsChannel)
            assertEquals("Credits & Rewards", creditsChannel.name)
            assertEquals(NotificationManager.IMPORTANCE_DEFAULT, creditsChannel.importance)

            // 3. Subscription Alerts
            val subsChannel = notificationManager.getNotificationChannel(
                NotificationChannelManager.CHANNEL_ID_SUBSCRIPTION_ALERTS
            )
            assertNotNull("Subscription alerts channel must exist", subsChannel)
            assertEquals("Subscription Alerts", subsChannel.name)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, subsChannel.importance)

            // 4. Promotions
            val promoChannel = notificationManager.getNotificationChannel(
                NotificationChannelManager.CHANNEL_ID_PROMOTIONS
            )
            assertNotNull("Promotions channel must exist", promoChannel)
            assertEquals("Offers & Promotions", promoChannel.name)
            assertEquals(NotificationManager.IMPORTANCE_LOW, promoChannel.importance)

            // 5. System Alerts
            val systemChannel = notificationManager.getNotificationChannel(
                NotificationChannelManager.CHANNEL_ID_SYSTEM_ALERTS
            )
            assertNotNull("System alerts channel must exist", systemChannel)
            assertEquals("System Alerts", systemChannel.name)
            assertEquals(NotificationManager.IMPORTANCE_HIGH, systemChannel.importance)
        }
    }

    @Test
    fun testDeepLinkHandler_resolvesAllStandardRoutesOnDevice() {
        // Result Route
        val resultUri = Uri.parse("clarityboost://result_screen/test_job_device_999")
        val resultDest = deepLinkHandler.parseDeepLink(resultUri)
        assertNotNull(resultDest)
        assertTrue(resultDest is DeepLinkDestination.Result)
        assertEquals("test_job_device_999", (resultDest as DeepLinkDestination.Result).jobId)

        // History Route
        val historyUri = Uri.parse("clarityboost://history_screen")
        val historyDest = deepLinkHandler.parseDeepLink(historyUri)
        assertEquals(DeepLinkDestination.History, historyDest)

        // Credits Route
        val creditsUri = Uri.parse("clarityboost://credits")
        val creditsDest = deepLinkHandler.parseDeepLink(creditsUri)
        assertEquals(DeepLinkDestination.Credits, creditsDest)

        // Subscription Route
        val subsUri = Uri.parse("clarityboost://subscription")
        val subsDest = deepLinkHandler.parseDeepLink(subsUri)
        assertEquals(DeepLinkDestination.Subscription, subsDest)

        // Promo Route
        val promoUri = Uri.parse("clarityboost://promo/holiday_special")
        val promoDest = deepLinkHandler.parseDeepLink(promoUri)
        assertNotNull(promoDest)
        assertTrue(promoDest is DeepLinkDestination.Promo)
        assertEquals("holiday_special", (promoDest as DeepLinkDestination.Promo).promoId)
    }

    @Test
    fun testNotificationPermission_queryReflectsDeviceState() {
        val permissionManager = NotificationPermissionManager(
            com.clarityboost.app.data.local.AppPreferencesManager(context)
        )
        val hasPermission = permissionManager.hasNotificationPermission(context)
        // We granted the permission earlier via ADB, so on this device it must be true
        assertTrue("Notification permission was granted via ADB and should be true", hasPermission)
    }
}
