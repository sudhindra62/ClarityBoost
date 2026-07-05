package com.clarityboost.app.navigation

import android.content.Context
import android.net.Uri
import com.google.firebase.analytics.FirebaseAnalytics
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.MockedStatic
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class DeepLinkHandlerTest {

    private lateinit var handler: DeepLinkHandler
    private lateinit var context: Context
    private lateinit var mockFirebaseAnalytics: FirebaseAnalytics
    private lateinit var mockedStaticAnalytics: MockedStatic<FirebaseAnalytics>

    @Before
    fun setup() {
        context = mock()
        mockFirebaseAnalytics = mock()
        
        mockedStaticAnalytics = mockStatic(FirebaseAnalytics::class.java)
        mockedStaticAnalytics.`when`<FirebaseAnalytics> { FirebaseAnalytics.getInstance(context) }
            .thenReturn(mockFirebaseAnalytics)

        handler = DeepLinkHandler(context)
    }

    @After
    fun teardown() {
        mockedStaticAnalytics.close()
    }

    @Test
    fun `test all 8 deep link routes parse correctly`() {
        // 1. Result route
        val uriResult = mock<Uri>()
        whenever(uriResult.scheme).thenReturn("clarityboost")
        whenever(uriResult.host).thenReturn("result")
        whenever(uriResult.pathSegments).thenReturn(listOf("job123"))
        assertEquals(DeepLinkDestination.Result("job123"), handler.parseDeepLink(uriResult))

        // 2. Enhance route
        val uriEnhance = mock<Uri>()
        whenever(uriEnhance.scheme).thenReturn("clarityboost")
        whenever(uriEnhance.host).thenReturn("enhance")
        whenever(uriEnhance.pathSegments).thenReturn(emptyList())
        assertEquals(DeepLinkDestination.Enhance, handler.parseDeepLink(uriEnhance))

        // 3. Credits route
        val uriCredits = mock<Uri>()
        whenever(uriCredits.scheme).thenReturn("https")
        whenever(uriCredits.host).thenReturn("aienhancer.app")
        whenever(uriCredits.pathSegments).thenReturn(listOf("credits"))
        assertEquals(DeepLinkDestination.Credits, handler.parseDeepLink(uriCredits))

        // 4. Subscription route
        val uriSub = mock<Uri>()
        whenever(uriSub.scheme).thenReturn("clarityboost")
        whenever(uriSub.host).thenReturn("subscription")
        whenever(uriSub.pathSegments).thenReturn(emptyList())
        assertEquals(DeepLinkDestination.Subscription, handler.parseDeepLink(uriSub))

        // 5. History route
        val uriHistory = mock<Uri>()
        whenever(uriHistory.scheme).thenReturn("clarityboost")
        whenever(uriHistory.host).thenReturn("history")
        whenever(uriHistory.pathSegments).thenReturn(emptyList())
        assertEquals(DeepLinkDestination.History, handler.parseDeepLink(uriHistory))

        // 6. Profile route
        val uriProfile = mock<Uri>()
        whenever(uriProfile.scheme).thenReturn("aienhancer")
        whenever(uriProfile.host).thenReturn("profile")
        whenever(uriProfile.pathSegments).thenReturn(emptyList())
        assertEquals(DeepLinkDestination.Profile, handler.parseDeepLink(uriProfile))

        // 7. Storage route
        val uriStorage = mock<Uri>()
        whenever(uriStorage.scheme).thenReturn("clarityboost")
        whenever(uriStorage.host).thenReturn("storage")
        whenever(uriStorage.pathSegments).thenReturn(emptyList())
        assertEquals(DeepLinkDestination.Storage, handler.parseDeepLink(uriStorage))

        // 8. Promo route
        val uriPromo = mock<Uri>()
        whenever(uriPromo.scheme).thenReturn("clarityboost")
        whenever(uriPromo.host).thenReturn("promo")
        whenever(uriPromo.pathSegments).thenReturn(listOf("promo789"))
        assertEquals(DeepLinkDestination.Promo("promo789"), handler.parseDeepLink(uriPromo))
    }

    @Test
    fun `test malformed deep link returns safe default`() {
        val intentUri = mock<Uri>()
        
        // Unknown host
        whenever(intentUri.scheme).thenReturn("clarityboost")
        whenever(intentUri.host).thenReturn("unknown_route")
        whenever(intentUri.pathSegments).thenReturn(emptyList())
        assertNull(handler.parseDeepLink(intentUri))

        // Unsupported scheme
        whenever(intentUri.scheme).thenReturn("ftp")
        whenever(intentUri.host).thenReturn("enhance")
        assertNull(handler.parseDeepLink(intentUri))
        
        // HTTPS but unsupported host
        whenever(intentUri.scheme).thenReturn("https")
        whenever(intentUri.host).thenReturn("google.com")
        assertNull(handler.parseDeepLink(intentUri))
    }
}
