package com.clarityboost.app.utils

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log

object BitmapSafeLoader {

    fun safeDecodeBitmap(uri: Uri, context: Context, maxPixels: Int = 8_000_000): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            // Decode bounds
            var inputStream = context.contentResolver.openInputStream(uri)
            BitmapFactory.decodeStream(inputStream, null, options)
            inputStream?.close()

            val origWidth = options.outWidth
            val origHeight = options.outHeight
            if (origWidth <= 0 || origHeight <= 0) return null

            var inSampleSize = 1
            var currentPixels = origWidth * origHeight
            
            while (currentPixels / (inSampleSize * inSampleSize) > maxPixels) {
                inSampleSize *= 2
            }

            // Real decode
            options.inJustDecodeBounds = false
            options.inSampleSize = inSampleSize
            
            inputStream = context.contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream, null, options)
            inputStream?.close()
            
            bitmap
        } catch (e: Exception) {
            Log.e("BitmapSafeLoader", "Failed to decode bitmap safely", e)
            null
        }
    }

    fun getAvailableMemoryMb(context: Context): Int {
        try {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memInfo)
            return (memInfo.availMem / (1024 * 1024)).toInt()
        } catch (e: Exception) {
            Log.e("BitmapSafeLoader", "Failed to get available memory", e)
            return 0
        }
    }

    fun shouldUseReducedQuality(context: Context): Boolean {
        return getAvailableMemoryMb(context) < 200
    }
}
