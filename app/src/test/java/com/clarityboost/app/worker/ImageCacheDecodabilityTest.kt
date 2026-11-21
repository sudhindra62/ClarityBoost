package com.clarityboost.app.worker

import android.graphics.Bitmap
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
class ImageCacheDecodabilityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `valid PNG file returns true`() {
        val file = tempFolder.newFile("valid.png")
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        assertTrue(ImageEnhancementWorker.isValidDecodableImage(file))
    }

    @Test
    fun `valid JPEG file returns true`() {
        val file = tempFolder.newFile("valid.jpg")
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()

        assertTrue(ImageEnhancementWorker.isValidDecodableImage(file))
    }

    @Test
    fun `empty file returns false`() {
        val file = tempFolder.newFile("empty.png")
        assertEquals(0L, file.length())

        assertFalse(ImageEnhancementWorker.isValidDecodableImage(file))
    }

    @Test
    fun `random non-image text file returns false`() {
        val file = tempFolder.newFile("corrupt.txt")
        file.writeText("This is not an image file. It just has some plain text content.")

        assertFalse(ImageEnhancementWorker.isValidDecodableImage(file))
    }

    @Test
    fun `random binary payload returns false`() {
        val file = tempFolder.newFile("random.bin")
        val randomBytes = ByteArray(4096) { it.toByte() }
        file.writeBytes(randomBytes)

        assertFalse(ImageEnhancementWorker.isValidDecodableImage(file))
    }

    @Test
    fun `truncated PNG with valid header signature returns false`() {
        val file = tempFolder.newFile("truncated.png")
        // Standard 8-byte PNG header followed by truncated incomplete chunk
        val pngHeader = byteArrayOf(
            0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte(),
            0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte(),
            0x00.toByte(), 0x00.toByte(), 0x00.toByte(), 0x0D.toByte() // Incomplete IHDR
        )
        file.writeBytes(pngHeader)

        assertFalse(ImageEnhancementWorker.isValidDecodableImage(file))
    }

    @Test
    fun `truncated JPEG with valid SOI marker returns false`() {
        val file = tempFolder.newFile("truncated.jpg")
        // JPEG SOI marker followed by truncated garbage
        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00.toByte(), 0x10.toByte())
        file.writeBytes(jpegHeader)

        assertFalse(ImageEnhancementWorker.isValidDecodableImage(file))
    }
}
