package com.clarityboost.app.utils

import android.content.Context
import android.content.Intent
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
class ShareMediaHelperTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun resolveMediaUri_mediaStoreContentUri_parsesDirectlyWithoutFileConversion() {
        val contentUriStr = "content://media/external/images/media/42"

        val resolved = ShareMediaHelper.resolveMediaUri(
            context = context,
            localEnhancedPath = contentUriStr,
            enhancedFileUrl = null
        )

        assertNotNull(resolved)
        assertEquals("content", resolved?.scheme)
        assertEquals(contentUriStr, resolved.toString())
    }

    @Test
    fun resolveMediaUri_remoteUrl_parsesDirectly() {
        val remoteUrl = "https://firebasestorage.googleapis.com/v0/b/app/o/enhanced.png"

        val resolved = ShareMediaHelper.resolveMediaUri(
            context = context,
            localEnhancedPath = null,
            enhancedFileUrl = remoteUrl
        )

        assertNotNull(resolved)
        assertEquals("https", resolved?.scheme)
        assertEquals(remoteUrl, resolved.toString())
    }

    @Test
    fun resolveMediaUri_nullOrBlank_returnsNull() {
        val resolvedNull = ShareMediaHelper.resolveMediaUri(
            context = context,
            localEnhancedPath = null,
            enhancedFileUrl = null
        )
        assertNull(resolvedNull)

        val resolvedBlank = ShareMediaHelper.resolveMediaUri(
            context = context,
            localEnhancedPath = "   ",
            enhancedFileUrl = ""
        )
        assertNull(resolvedBlank)
    }

    @Suppress("DEPRECATION")
    @Test
    fun createShareIntent_forContentUri_setsIntentActionStreamAndClipData() {
        val contentUriStr = "content://media/external/images/media/108"

        val chooserIntent = ShareMediaHelper.createShareIntent(
            context = context,
            localEnhancedPath = contentUriStr,
            enhancedFileUrl = null,
            fileType = "image"
        )

        assertNotNull(chooserIntent)
        val targetIntent = chooserIntent?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(targetIntent)
        assertEquals(Intent.ACTION_SEND, targetIntent?.action)
        assertEquals("image/*", targetIntent?.type)
        assertEquals(Uri.parse(contentUriStr), targetIntent?.getParcelableExtra(Intent.EXTRA_STREAM))
        assertTrue((targetIntent!!.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(targetIntent.clipData)
    }

    @Suppress("DEPRECATION")
    @Test
    fun createShareIntent_forVideoContentUri_setsVideoMimeType() {
        val contentUriStr = "content://media/external/video/media/200"

        val chooserIntent = ShareMediaHelper.createShareIntent(
            context = context,
            localEnhancedPath = contentUriStr,
            enhancedFileUrl = null,
            fileType = "video"
        )

        assertNotNull(chooserIntent)
        val targetIntent = chooserIntent?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(targetIntent)
        assertEquals("video/*", targetIntent?.type)
    }

    @Test
    fun createShareIntent_nullPaths_returnsNullWithoutCrash() {
        val chooserIntent = ShareMediaHelper.createShareIntent(
            context = context,
            localEnhancedPath = null,
            enhancedFileUrl = null,
            fileType = "image"
        )

        assertNull(chooserIntent)
    }
    @Suppress("DEPRECATION")
    @Test
    fun createShareIntent_remoteHttpsUrl_sharesAsPlainTextWithoutExtraStream() {
        val remoteUrl = "https://firebasestorage.googleapis.com/v0/b/app/o/enhanced.png"

        val chooserIntent = ShareMediaHelper.createShareIntent(
            context = context,
            localEnhancedPath = null,
            enhancedFileUrl = remoteUrl,
            fileType = "image"
        )

        assertNotNull(chooserIntent)
        val targetIntent = chooserIntent?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(targetIntent)
        assertEquals(Intent.ACTION_SEND, targetIntent?.action)
        assertEquals("text/plain", targetIntent?.type)
        assertEquals(remoteUrl, targetIntent?.getStringExtra(Intent.EXTRA_TEXT))
        assertNull("Remote URL must NOT be passed as EXTRA_STREAM", targetIntent?.getParcelableExtra(Intent.EXTRA_STREAM))
    }
}
