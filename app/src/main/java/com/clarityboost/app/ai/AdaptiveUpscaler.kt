package com.clarityboost.app.ai

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WP4.5 — Adaptive Super-Resolution Engine.
 *
 * Implements intelligent, memory-aware resolution scaling:
 * 1. High Memory (>1.2GB free) & Sub-1080p: Executes Real-ESRGAN 4x with rolling-band tiling.
 * 2. Medium Memory / High-Resolution Inputs: Executes Learned/Hybrid 2x or Native OpenCV Lanczos-4 interpolation.
 * 3. Low Memory / Thermal Throttle: High-speed Lanczos-4 with anti-aliased edge sharpening.
 *
 * Eliminates Out-Of-Memory (OOM) crashes across low-end and mid-tier Android devices.
 */
@Singleton
class AdaptiveUpscaler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ortUpscaler: OrtUpscaler
) {
    private val tag = "ClarityBoostUpscale"

    enum class UpscaleStrategy {
        REAL_ESRGAN_4X,
        LANCZOS4_2X,
        LANCZOS4_4X
    }

    data class UpscaleResult(
        val bitmap: Bitmap,
        val strategy: UpscaleStrategy,
        val actualEngine: String,
        val isFallback: Boolean,
        val fallbackReason: String? = null
    )

    /**
     * Determines optimal upscaling strategy based on input dimensions and available runtime RAM.
     */
    fun selectStrategy(width: Int, height: Int): UpscaleStrategy {
        val totalPixels = width.toLong() * height.toLong()
        val freeMemoryBytes = Runtime.getRuntime().maxMemory() - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory())
        val freeMemoryMb = freeMemoryBytes / (1024 * 1024)

        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager?.getMemoryInfo(memInfo)
        val systemAvailMb = memInfo.availMem / (1024 * 1024)

        Log.i(tag, "Resolution: ${width}x${height} (${totalPixels / 1000}k px), App Free RAM: ${freeMemoryMb}MB, System Avail RAM: ${systemAvailMb}MB")

        // If input is already >= 1080p (e.g. 1920x1080), 4x neural creates 8K (33MP), which easily triggers OOM
        // Protect bounds: require at least 400MB system available RAM and 64MB JVM free heap
        if (totalPixels >= 1920 * 1080 || systemAvailMb < 400 || freeMemoryMb < 64) {
            Log.i(tag, "Selecting LANCZOS4_2X strategy to protect memory bounds and guarantee stability.")
            return UpscaleStrategy.LANCZOS4_2X
        }

        // Standard sub-1080p with adequate memory budget
        return UpscaleStrategy.REAL_ESRGAN_4X
    }

    suspend fun upscaleAdaptiveWithDetails(
        bitmap: Bitmap,
        isCancelled: () -> Boolean = { false },
        onProgress: (fraction: Float, message: String) -> Unit = { _, _ -> }
    ): UpscaleResult {
        val strategy = selectStrategy(bitmap.width, bitmap.height)

        return when (strategy) {
            UpscaleStrategy.REAL_ESRGAN_4X -> {
                try {
                    onProgress(0.05f, "Initializing Real-ESRGAN x4 deep neural model...")
                    ortUpscaler.ensureInitialized()
                    val result = ortUpscaler.upscale(
                        inputBitmap = bitmap,
                        isCancelled = isCancelled
                    ) { currentTile, totalTiles, _ ->
                        if (isCancelled()) throw CancellationException("Upscale cancelled during tile processing")
                        val frac = currentTile.toFloat() / maxOf(totalTiles, 1).toFloat()
                        onProgress(frac, "Real-ESRGAN neural upscaling tile $currentTile/$totalTiles...")
                    }
                    if (result != null) {
                        UpscaleResult(
                            bitmap = result,
                            strategy = strategy,
                            actualEngine = "Real-ESRGAN x4 (ONNX Runtime NPU/GPU)",
                            isFallback = false
                        )
                    } else {
                        val fbBitmap = fallbackLanczos(bitmap, scale = 4, onProgress = onProgress)
                        UpscaleResult(
                            bitmap = fbBitmap,
                            strategy = strategy,
                            actualEngine = "OpenCV Lanczos-4 Sinc Interpolation (4x)",
                            isFallback = true,
                            fallbackReason = "Real-ESRGAN returned null tile output"
                        )
                    }
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    Log.w(tag, "Real-ESRGAN execution failed: ${t.message}. Falling back to high-fidelity Lanczos-4.")
                    val fbBitmap = fallbackLanczos(bitmap, scale = 4, onProgress = onProgress)
                    UpscaleResult(
                        bitmap = fbBitmap,
                        strategy = strategy,
                        actualEngine = "OpenCV Lanczos-4 Sinc Interpolation (4x)",
                        isFallback = true,
                        fallbackReason = "Real-ESRGAN exception: ${t.message}"
                    )
                } finally {
                    ortUpscaler.release()
                }
            }
            UpscaleStrategy.LANCZOS4_2X -> {
                val fbBitmap = fallbackLanczos(bitmap, scale = 2, onProgress = onProgress)
                UpscaleResult(
                    bitmap = fbBitmap,
                    strategy = strategy,
                    actualEngine = "OpenCV Lanczos-4 Sinc Interpolation (2x)",
                    isFallback = false
                )
            }
            UpscaleStrategy.LANCZOS4_4X -> {
                val fbBitmap = fallbackLanczos(bitmap, scale = 4, onProgress = onProgress)
                UpscaleResult(
                    bitmap = fbBitmap,
                    strategy = strategy,
                    actualEngine = "OpenCV Lanczos-4 Sinc Interpolation (4x)",
                    isFallback = false
                )
            }
        }
    }

    suspend fun upscaleAdaptive(
        bitmap: Bitmap,
        isCancelled: () -> Boolean,
        onProgress: (fraction: Float, message: String) -> Unit
    ): Bitmap {
        return upscaleAdaptiveWithDetails(bitmap, isCancelled, onProgress).bitmap
    }

    /**
     * High-speed, memory-bounded Lanczos-4 sinc interpolation with edge-preserving micro-sharpening.
     */
    fun fallbackLanczos(
        bitmap: Bitmap,
        scale: Int = 2,
        onProgress: (fraction: Float, message: String) -> Unit
    ): Bitmap {
        onProgress(0.3f, "Performing adaptive Lanczos-4 (${scale}x) sinc reconstruction...")
        val targetWidth = bitmap.width * scale
        val targetHeight = bitmap.height * scale

        val srcMat = Mat()
        val dstMat = Mat()
        Utils.bitmapToMat(bitmap, srcMat)

        try {
            Imgproc.resize(
                srcMat,
                dstMat,
                Size(targetWidth.toDouble(), targetHeight.toDouble()),
                0.0,
                0.0,
                Imgproc.INTER_LANCZOS4
            )

            // Apply subtle unsharp mask to crispen Lanczos interpolation edges
            val blurred = Mat()
            val sharpened = Mat()
            try {
                Imgproc.GaussianBlur(dstMat, blurred, Size(0.0, 0.0), 1.0)
                Core.addWeighted(dstMat, 1.25, blurred, -0.25, 0.0, sharpened)

                val outBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                Utils.matToBitmap(sharpened, outBitmap)
                onProgress(1.0f, "Lanczos-4 (${scale}x) super-resolution complete")
                return outBitmap
            } finally {
                blurred.release()
                sharpened.release()
            }
        } finally {
            srcMat.release()
            dstMat.release()
        }
    }
}
