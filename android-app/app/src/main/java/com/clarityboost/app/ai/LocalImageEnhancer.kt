package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.clarityboost.app.domain.model.EnhancementType
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalImageEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tfLiteUpscaler: TfLiteUpscaler,
    private val openCvEnhancer: OpenCvEnhancer
) {
    suspend fun enhance(inputUri: Uri, type: EnhancementType, jobId: String): Result<File> = withContext(Dispatchers.Default) {
        try {
            val maxPixelsLimit = if (com.clarityboost.app.utils.BitmapSafeLoader.shouldUseReducedQuality(context)) 4000000 else 8000000
            var bitmap: Bitmap? = null
            var resultBitmap: Bitmap? = null
            
            try {
                bitmap = com.clarityboost.app.utils.BitmapSafeLoader.safeDecodeBitmap(inputUri, context, maxPixelsLimit)
                if (bitmap == null) throw Exception("Failed to decode image safely")
                
                resultBitmap = when (type) {
                    EnhancementType.UPSCALE_4X -> tfLiteUpscaler.upscale(bitmap)
                    EnhancementType.RESTORE_FACE -> openCvEnhancer.restoreFace(bitmap)
                    EnhancementType.REMOVE_NOISE -> openCvEnhancer.denoise(bitmap)
                    EnhancementType.SHARPEN -> openCvEnhancer.sharpen(bitmap)
                    EnhancementType.COLORIZE -> openCvEnhancer.colorize(bitmap)
                    EnhancementType.LOW_LIGHT -> openCvEnhancer.enhanceLowLight(bitmap)
                    else -> throw Exception("Unsupported enhancement type for image: $type")
                }
                
                val dir = File(context.cacheDir, "enhanced")
                if (!dir.exists()) dir.mkdirs()
                
                val outFile = File(dir, "$jobId.jpg")
                FileOutputStream(outFile).use { out ->
                    resultBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                
                Result.success(outFile)
            } finally {
                bitmap?.recycle()
                resultBitmap?.recycle()
            }
        } catch (e: Exception) {
            FirebaseCrashlytics.getInstance().recordException(e)
            Result.failure(e)
        }
    }
}
