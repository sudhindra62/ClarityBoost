package com.clarityboost.app.navigation

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeepLinkHandlerTest {

    private lateinit var deepLinkHandler: DeepLinkHandler
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        deepLinkHandler = DeepLinkHandler(context)
    }

    @Test
    fun parseDeepLink_resultScreen_withJobId_returnsResultDestination() {
        // Standard route format from FCM payload: result_screen/{jobId}
        val uri = Uri.parse("clarityboost://result_screen/job_abc_123")
        val destination = deepLinkHandler.parseDeepLink(uri)

        assertNotNull(destination)
        assertTrue(destination is DeepLinkDestination.Result)
        assertEquals("job_abc_123", (destination as DeepLinkDestination.Result).jobId)
    }

    @Test
    fun parseDeepLink_resultShortFormat_returnsResultDestination() {
        val uri = Uri.parse("aienhancer://result/job_xyz_789")
        val destination = deepLinkHandler.parseDeepLink(uri)

        assertNotNull(destination)
        assertTrue(destination is DeepLinkDestination.Result)
        assertEquals("job_xyz_789", (destination as DeepLinkDestination.Result).jobId)
    }

    @Test
    fun parseDeepLink_httpsResultRoute_returnsResultDestination() {
        val uri = Uri.parse("https://aienhancer.app/result/job_http_456")
        val destination = deepLinkHandler.parseDeepLink(uri)

        assertNotNull(destination)
        assertTrue(destination is DeepLinkDestination.Result)
        assertEquals("job_http_456", (destination as DeepLinkDestination.Result).jobId)
    }

    @Test
    fun parseDeepLink_historyScreen_returnsHistoryDestination() {
        val uri = Uri.parse("clarityboost://history_screen")
        val destination = deepLinkHandler.parseDeepLink(uri)

        assertNotNull(destination)
        assertEquals(DeepLinkDestination.History, destination)
    }

    @Test
    fun parseDeepLink_historyShortFormat_returnsHistoryDestination() {
        val uri = Uri.parse("aienhancer://history")
        val destination = deepLinkHandler.parseDeepLink(uri)

        assertNotNull(destination)
        assertEquals(DeepLinkDestination.History, destination)
    }

    @Test
    fun parseDeepLink_enhanceRoutes_returnsEnhanceDestination() {
        val uri1 = Uri.parse("clarityboost://enhance")
        val uri2 = Uri.parse("clarityboost://enhance_selection")
        val uri3 = Uri.parse("clarityboost://enhance_screen")

        assertEquals(DeepLinkDestination.Enhance, deepLinkHandler.parseDeepLink(uri1))
        assertEquals(DeepLinkDestination.Enhance, deepLinkHandler.parseDeepLink(uri2))
        assertEquals(DeepLinkDestination.Enhance, deepLinkHandler.parseDeepLink(uri3))
    }

    @Test
    fun parseDeepLink_creditsRoutes_returnsCreditsDestination() {
        val uri1 = Uri.parse("clarityboost://credits")
        val uri2 = Uri.parse("clarityboost://credit_pack_screen")

        assertEquals(DeepLinkDestination.Credits, deepLinkHandler.parseDeepLink(uri1))
        assertEquals(DeepLinkDestination.Credits, deepLinkHandler.parseDeepLink(uri2))
    }

    @Test
    fun parseDeepLink_subscriptionRoutes_returnsSubscriptionDestination() {
        val uri1 = Uri.parse("clarityboost://subscription")
        val uri2 = Uri.parse("clarityboost://subscription_screen")

        assertEquals(DeepLinkDestination.Subscription, deepLinkHandler.parseDeepLink(uri1))
        assertEquals(DeepLinkDestination.Subscription, deepLinkHandler.parseDeepLink(uri2))
    }

    @Test
    fun parseDeepLink_profileRoutes_returnsProfileDestination() {
        val uri1 = Uri.parse("clarityboost://profile")
        val uri2 = Uri.parse("clarityboost://profile_screen")

        assertEquals(DeepLinkDestination.Profile, deepLinkHandler.parseDeepLink(uri1))
        assertEquals(DeepLinkDestination.Profile, deepLinkHandler.parseDeepLink(uri2))
    }

    @Test
    fun parseDeepLink_storageRoutes_returnsStorageDestination() {
        val uri1 = Uri.parse("clarityboost://storage")
        val uri2 = Uri.parse("clarityboost://settings_screen")

        assertEquals(DeepLinkDestination.Storage, deepLinkHandler.parseDeepLink(uri1))
        assertEquals(DeepLinkDestination.Storage, deepLinkHandler.parseDeepLink(uri2))
    }

    @Test
    fun parseDeepLink_promoRoute_withPromoId_returnsPromoDestination() {
        val uri = Uri.parse("clarityboost://promo/diwali_50_off")
        val destination = deepLinkHandler.parseDeepLink(uri)

        assertNotNull(destination)
        assertTrue(destination is DeepLinkDestination.Promo)
        assertEquals("diwali_50_off", (destination as DeepLinkDestination.Promo).promoId)
    }

    @Test
    fun parseRoute_helperMethod_parsesStandardPayloads() {
        val dest1 = deepLinkHandler.parseRoute("history_screen")
        assertEquals(DeepLinkDestination.History, dest1)

        val dest2 = deepLinkHandler.parseRoute("result_screen/6bca1e9d-a6e8")
        assertNotNull(dest2)
        assertTrue(dest2 is DeepLinkDestination.Result)
        assertEquals("6bca1e9d-a6e8", (dest2 as DeepLinkDestination.Result).jobId)
    }

    @Test
    fun parseDeepLink_malformedOrUnknownScheme_returnsNull() {
        val uri1 = Uri.parse("http://example.com/result/123")
        val uri2 = Uri.parse("unknown_scheme://history")
        val uri3 = Uri.parse("ftp://aienhancer.app/enhance")

        assertNull(deepLinkHandler.parseDeepLink(uri1))
        assertNull(deepLinkHandler.parseDeepLink(uri2))
        assertNull(deepLinkHandler.parseDeepLink(uri3))
    }

    @Test
    fun parseDeepLink_unknownHost_returnsNull() {
        val uri = Uri.parse("clarityboost://non_existent_destination")
        assertNull(deepLinkHandler.parseDeepLink(uri))
    }

    @Test
    fun parseDeepLink_resultMissingJobId_returnsNull() {
        val uri = Uri.parse("clarityboost://result")
        assertNull(deepLinkHandler.parseDeepLink(uri))
    }

    @Test
    fun parseRoute_emptyOrBlank_returnsNull() {
        assertNull(deepLinkHandler.parseRoute(""))
        assertNull(deepLinkHandler.parseRoute("   "))
    }
}
