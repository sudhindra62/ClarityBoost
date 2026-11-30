package com.clarityboost.app.utils

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MediaStoreSaverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context = mock<Context>()
    private val resolver = mock<ContentResolver>()
    private lateinit var saver: MediaStoreSaver

    @Before
    fun setUp() {
        whenever(context.contentResolver).thenReturn(resolver)
        whenever(resolver.query(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())).thenReturn(null)
        saver = MediaStoreSaver(context)
    }

    @Test
    fun saveImageToGallery_writesBytes_setsRelativePath_andClearsIsPending() {
        val srcFile = tempFolder.newFile("enhanced_output.png")
        val expectedBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        srcFile.writeBytes(expectedBytes)

        val insertedUri = Uri.parse("content://media/external_primary/images/media/42")
        val capturedValues = mutableListOf<ContentValues>()
        val capturedOut = ByteArrayOutputStream()

        whenever(resolver.insert(any(), any())).thenAnswer { invocation ->
            val values = invocation.getArgument<ContentValues>(1)
            capturedValues.add(ContentValues(values))
            insertedUri
        }
        whenever(resolver.openOutputStream(insertedUri)).thenReturn(capturedOut)
        whenever(resolver.update(eq(insertedUri), any(), anyOrNull(), anyOrNull())).thenAnswer { invocation ->
            val values = invocation.getArgument<ContentValues>(1)
            capturedValues.add(ContentValues(values))
            1
        }

        val result = saver.saveImageToGallery(srcFile, "clarity_test_01.png")

        assertTrue("Expected Result.success", result.isSuccess)
        assertEquals(insertedUri, result.getOrNull())
        assertArrayEquals(expectedBytes, capturedOut.toByteArray())

        assertEquals(2, capturedValues.size)
        val insertValues = capturedValues[0]
        assertEquals("clarity_test_01.png", insertValues.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals("image/png", insertValues.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals(Environment.DIRECTORY_PICTURES + "/ClarityBoost", insertValues.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals(1, insertValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))

        val publishValues = capturedValues[1]
        assertEquals(0, publishValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        verify(resolver, never()).delete(any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun saveImageToGallery_usesJpegMimeTypeForJpgDisplayName() {
        val srcFile = tempFolder.newFile("enhanced_output.jpg")
        srcFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))

        val insertedUri = Uri.parse("content://media/external_primary/images/media/43")
        var insertValues: ContentValues? = null
        whenever(resolver.insert(any(), any())).thenAnswer { invocation ->
            insertValues = ContentValues(invocation.getArgument<ContentValues>(1))
            insertedUri
        }
        whenever(resolver.openOutputStream(insertedUri)).thenReturn(ByteArrayOutputStream())
        whenever(resolver.update(eq(insertedUri), any(), anyOrNull(), anyOrNull())).thenReturn(1)

        val result = saver.saveImageToGallery(srcFile, "clarity_test_02.jpg")

        assertTrue(result.isSuccess)
        assertEquals("image/jpeg", insertValues?.getAsString(MediaStore.MediaColumns.MIME_TYPE))
    }

    @Test
    fun saveImageToGallery_cleansUpPartialEntry_whenOutputStreamUnavailable() {
        val srcFile = tempFolder.newFile("enhanced_partial.png")
        srcFile.writeBytes(byteArrayOf(9, 8, 7))
        val insertedUri = Uri.parse("content://media/external_primary/images/media/44")

        whenever(resolver.insert(any(), any())).thenReturn(insertedUri)
        whenever(resolver.openOutputStream(insertedUri)).thenReturn(null)

        val result = saver.saveImageToGallery(srcFile, "clarity_partial.png")

        assertTrue("Expected failure when openOutputStream returns null", result.isFailure)
        verify(resolver, times(1)).delete(eq(insertedUri), anyOrNull(), anyOrNull())
        verify(resolver, never()).update(any(), any(), anyOrNull(), anyOrNull())
    }

    @Test
    fun saveImageToGallery_cleansUpPartialEntry_whenSourceFileMissing() {
        val missingFile = File(tempFolder.root, "does_not_exist.png")
        val insertedUri = Uri.parse("content://media/external_primary/images/media/45")

        whenever(resolver.insert(any(), any())).thenReturn(insertedUri)
        whenever(resolver.openOutputStream(insertedUri)).thenReturn(ByteArrayOutputStream())

        val result = saver.saveImageToGallery(missingFile, "clarity_missing.png")

        assertTrue("Expected failure when source file is missing", result.isFailure)
        verify(resolver, times(1)).delete(eq(insertedUri), anyOrNull(), anyOrNull())
    }

    @Test
    fun saveImageToGallery_returnsFailure_whenInsertReturnsNull() {
        val srcFile = tempFolder.newFile("enhanced_null_insert.png")
        srcFile.writeBytes(byteArrayOf(1, 2, 3))
        whenever(resolver.insert(any(), any())).thenReturn(null)

        val result = saver.saveImageToGallery(srcFile, "clarity_null_insert.png")

        assertTrue(result.isFailure)
        verify(resolver, never()).delete(any(), anyOrNull(), anyOrNull())
    }
}
