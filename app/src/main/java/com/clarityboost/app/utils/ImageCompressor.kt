package com.clarityboost.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.clarityboost.app.analytics.PerformanceTracker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class ImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val performanceTracker: PerformanceTracker
) {
    fun compressImage(uri: Uri, quality: Int = 85): Result<File> {
        val trace = performanceTracker.startTrace("image_compression_time")
        return try {
            val MAX_SIZE = 4096

            // Get original dimensions
            var options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { 
                BitmapFactory.decodeStream(it, null, options) 
            }
            
            val originalWidth = options.outWidth
            val originalHeight = options.outHeight

            // Calculate scale
            var scale = 1
            while (originalWidth / scale > MAX_SIZE || originalHeight / scale > MAX_SIZE) {
                scale *= 2
            }

            options = BitmapFactory.Options().apply {
                inSampleSize = scale
            }

            var bitmap = context.contentResolver.openInputStream(uri)?.use { 
                BitmapFactory.decodeStream(it, null, options) 
            } ?: return Result.failure(Exception("Could not decode image"))

            // Handle Rotation
            val exif = context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
            val orientation = exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) ?: ExifInterface.ORIENTATION_NORMAL
            
            bitmap = rotateBitmapIfNeeded(bitmap, orientation)

            // Setup output file
            val outputDir = File(context.cacheDir, "compressed_images").apply { mkdirs() }
            val outputFile = File.createTempFile("compressed_", ".jpg", outputDir)

            val originalSize = getFileSize(uri)

            FileOutputStream(outputFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            
            val compressedSize = outputFile.length()
            val origMB = String.format("%.1fMB", originalSize / (1024.0 * 1024.0))
            val compMB = String.format("%.1fMB", compressedSize / (1024.0 * 1024.0))
            println("Compressed from $origMB to $compMB")

            performanceTracker.incrementMetric(trace, "input_size_kb", originalSize / 1024)
            performanceTracker.incrementMetric(trace, "output_size_kb", compressedSize / 1024)
            val ratio = if (compressedSize > 0) ((originalSize.toFloat() / compressedSize.toFloat()) * 100).toLong() else 0L
            performanceTracker.incrementMetric(trace, "compression_ratio", ratio)

            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }

            performanceTracker.stopTrace(trace)
            Result.success(outputFile)
        } catch (e: Exception) {
            performanceTracker.stopTrace(trace)
            Result.failure(e)
        }
    }

    fun compressImageForThumbnail(uri: Uri): Result<File> {
        return try {
            var options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { 
                BitmapFactory.decodeStream(it, null, options) 
            }
            
            val originalWidth = options.outWidth
            val originalHeight = options.outHeight

            var scale = 1
            while (originalWidth / scale > 600 || originalHeight / scale > 600) {
                scale *= 2
            }

            options = BitmapFactory.Options().apply {
                inSampleSize = scale
            }

            var bitmap = context.contentResolver.openInputStream(uri)?.use { 
                BitmapFactory.decodeStream(it, null, options) 
            } ?: return Result.failure(Exception("Could not decode image"))

            val exif = context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
            val orientation = exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) ?: ExifInterface.ORIENTATION_NORMAL
            
            bitmap = rotateBitmapIfNeeded(bitmap, orientation)

            // 300x300 center crop
            val dim = Math.min(bitmap.width, bitmap.height)
            val startX = (bitmap.width - dim) / 2
            val startY = (bitmap.height - dim) / 2

            var squaredBitmap = Bitmap.createBitmap(bitmap, startX, startY, dim, dim)
            if (squaredBitmap != bitmap) {
                bitmap.recycle()
            }
            
            if (dim != 300) {
                val scaledBitmap = Bitmap.createScaledBitmap(squaredBitmap, 300, 300, true)
                squaredBitmap.recycle()
                squaredBitmap = scaledBitmap
            }

            val outputDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
            val outputFile = File.createTempFile("thumb_", ".jpg", outputDir)

            FileOutputStream(outputFile).use { out ->
                squaredBitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }

            if (!squaredBitmap.isRecycled) {
                squaredBitmap.recycle()
            }

            Result.success(outputFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            else -> return bitmap
        }
        
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    private fun getFileSize(uri: Uri): Long {
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
            if (cursor.moveToFirst() && sizeIndex != -1) {
                size = cursor.getLong(sizeIndex)
            }
        }
        return size
    }
}
