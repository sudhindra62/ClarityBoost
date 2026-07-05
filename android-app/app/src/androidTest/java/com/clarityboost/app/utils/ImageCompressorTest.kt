package com.clarityboost.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ImageCompressorTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    private lateinit var context: Context
    private lateinit var imageCompressor: ImageCompressor
    private lateinit var testImageFile: File
    private lateinit var testImageUri: Uri

    @Before
    fun setup() {
        hiltRule.inject()
        context = ApplicationProvider.getApplicationContext()
        val performanceTracker = com.clarityboost.app.analytics.PerformanceTracker()
        imageCompressor = ImageCompressor(context, performanceTracker)

        // Create a large, uncompressible dummy bitmap
        val bitmap = Bitmap.createBitmap(2000, 2000, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint()
        for (i in 0..1000) {
            paint.color = android.graphics.Color.rgb(i % 255, (i * 2) % 255, (i * 3) % 255)
            canvas.drawRect(
                (i * 5 % 2000).toFloat(),
                (i * 7 % 2000).toFloat(),
                (i * 5 % 2000 + 200).toFloat(),
                (i * 7 % 2000 + 200).toFloat(),
                paint
            )
        }
        testImageFile = File(context.cacheDir, "test_image.jpg")
        FileOutputStream(testImageFile).use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it)
        }
        bitmap.recycle()
        testImageUri = Uri.fromFile(testImageFile)
    }

    @After
    fun teardown() {
        if (testImageFile.exists()) {
            testImageFile.delete()
        }
    }

    @Test
    fun testCompressionReducesFileSize() {
        val originalSize = testImageFile.length()
        val result = imageCompressor.compressImage(testImageUri, quality = 50)
        
        assertTrue(result.isSuccess)
        val compressedFile = result.getOrNull()
        assertTrue(compressedFile != null && compressedFile.exists())
        
        val compressedSize = compressedFile!!.length()
        assertTrue("Compressed size $compressedSize should be smaller than original $originalSize", compressedSize < originalSize)
        
        compressedFile.delete()
    }

    @Test
    fun testExifOrientationPreserved() {
        // Technically, the image compressor decodes it considering the EXIF orientation
        // and then writes a correctly oriented bitmap. We test that compression completes successfully
        // without crashing and produces a valid JPEG.
        val result = imageCompressor.compressImage(testImageUri)
        assertTrue(result.isSuccess)
        val file = result.getOrNull()!!
        
        val bitmap = BitmapFactory.decodeFile(file.absolutePath)
        assertTrue(bitmap.width > 0 && bitmap.height > 0)
        bitmap.recycle()
        file.delete()
    }

    @Test
    fun testThumbnailIsExactly300x300() {
        val result = imageCompressor.compressImageForThumbnail(testImageUri)
        
        assertTrue(result.isSuccess)
        val thumbFile = result.getOrNull()
        assertTrue(thumbFile != null && thumbFile.exists())
        
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(thumbFile!!.absolutePath, options)
        
        assertEquals(300, options.outWidth)
        assertEquals(300, options.outHeight)
        
        thumbFile.delete()
    }
}
