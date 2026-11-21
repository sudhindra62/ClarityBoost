package com.clarityboost.app.utils

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.firebase.crashlytics.FirebaseCrashlytics

object BitmapMemoryManager {
    fun safeLoad(uri: Uri, context: Context, maxMegapixels: Int = 10): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        val totalPixels = opts.outWidth.toLong() * opts.outHeight.toLong()
        val maxPixels = maxMegapixels * 1_000_000L
        val sampleSize = if (totalPixels > maxPixels) {
            Math.ceil(Math.sqrt(totalPixels.toDouble() / maxPixels)).toInt()
        } else 1

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return try {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        } catch (e: Exception) {
            FirebaseCrashlytics.getInstance().recordException(e)
            null
        }
    }

    fun getAvailableRamMb(context: Context): Long {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return info.availMem / 1024 / 1024
    }

    fun isLowMemory(context: Context): Boolean = getAvailableRamMb(context) < 200L
}
