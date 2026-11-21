package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed class DeblurResult {
    data class Success(val bitmap: Bitmap, val tilesProcessed: Int, val elapsedMs: Long) : DeblurResult()
    data class Failed(val message: String, val cause: Throwable? = null) : DeblurResult()
    data class Cancelled(val message: String) : DeblurResult()
}

@Singleton
class OrtDeblurrer @Inject constructor(
    private val modelPackManager: ModelPackManager
) {
    // Secondary constructor for backward compatibility with ModelAssetManager injection or tests
    constructor(modelAssetManager: ModelAssetManager) : this(
        ModelPackManager(modelAssetManager.context, modelAssetManager)
    )

    private val aiLogTag = "ClarityBoostAI"
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = "input"
    private var activeLease: ModelPackManager.ModelLease? = null
    private val mutex = Mutex()

    private fun getOptimalThreadCount(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        return cores.coerceIn(1, 4)
    }

    suspend fun ensureInitialized(onProgress: ((Float) -> Unit)? = null) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (session == null) {
                    val resolvedModel = modelPackManager.ensureModelReady("nafnet_gopro", onProgress)
                    initializeWithModel(resolvedModel)
                }
            }
        }
    }

    @Deprecated("Use ensureInitialized() suspend function instead", ReplaceWith("ensureInitialized()"))
    @Synchronized
    fun initialize() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            Log.w(aiLogTag, "initialize() called on main thread; use ensureInitialized() instead")
        }
        if (session == null) {
            val resolvedModel = modelPackManager.getOrPrepareModelSync("nafnet_gopro")
            initializeWithModel(resolvedModel)
        }
    }

    private fun initializeWithModel(resolvedModel: ModelPackManager.ResolvedModel) {
        if (session != null) return
        try {
            env = OrtEnvironment.getEnvironment()
            val modelFile: File = resolvedModel.primaryFile
            Log.i(aiLogTag, "model resolved name=${modelFile.name} path=${modelFile.absolutePath}")
            Log.i(aiLogTag, "NAFNet model path=${modelFile.absolutePath}")

            val threadCount = getOptimalThreadCount()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threadCount)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            }
            
            // Acquire lease before session creation
            val lease = modelPackManager.acquireLease("nafnet_gopro")
                ?: throw IllegalStateException("NAFNet model lease acquisition failed: model not ready")
            activeLease = lease

            try {
                Log.i(aiLogTag, "NAFNet configuring stable bounded CPU execution (threads=$threadCount)")
                session = env?.createSession(modelFile.absolutePath, opts)
            } catch (e: Throwable) {
                lease.close()
                activeLease = null
                throw e
            } finally {
                opts.close()
            }

            inputName = session?.inputNames?.firstOrNull() ?: "input"
            Log.i(aiLogTag, "NAFNet input name=$inputName")
            Log.i(aiLogTag, "NAFNet session creation succeeded with active lease")
        } catch (e: Exception) {
            Log.e(aiLogTag, "NAFNet session creation failed: ${e.message}", e)
            release()
            throw IllegalStateException("NAFNet session creation failed: ${e.message}", e)
        }
    }

    @Synchronized
    fun isInitialized(): Boolean = session != null

    fun checkMemoryAdmission(width: Int, height: Int) {
        val rt = Runtime.getRuntime()
        val maxMem = rt.maxMemory()
        val totalMem = rt.totalMemory()
        val freeMem = rt.freeMemory()
        val appAvailableMem = maxMem - (totalMem - freeMem)

        val estimatedBytes = (width.toLong() * height.toLong() * 32L) + (250L * 1024 * 1024)
        if (appAvailableMem < estimatedBytes) {
            val msg = "Insufficient memory for ${width}x${height} deblurring: estimated ${estimatedBytes / 1024 / 1024} MB, available ${appAvailableMem / 1024 / 1024} MB"
            Log.w(aiLogTag, msg)
            if (appAvailableMem < 64L * 1024 * 1024) {
                throw IllegalStateException(msg)
            }
        }
    }

    @Synchronized
    fun deblur(
        inputBitmap: Bitmap,
        isCancelled: (() -> Boolean)? = null,
        onProgress: ((currentTile: Int, totalTiles: Int, elapsedTileMs: Long) -> Unit)? = null
    ): DeblurResult {
        if (session == null) {
            Log.e(aiLogTag, "NAFNet inference unavailable: model not loaded")
            return DeblurResult.Failed("NAFNet session not initialized")
        }

        val inWidth = inputBitmap.width
        val inHeight = inputBitmap.height
        checkMemoryAdmission(inWidth, inHeight)

        val startTime = System.currentTimeMillis()
        Log.i(aiLogTag, "NAFNet deblurring input=${inWidth}x${inHeight}")

        val originalMat = Mat()
        var rgbMat: Mat? = null
        var outputBitmap: Bitmap? = null
        var successReturned = false

        try {
            Utils.bitmapToMat(inputBitmap, originalMat)
            val rgb = Mat()
            rgbMat = rgb
            Imgproc.cvtColor(originalMat, rgb, Imgproc.COLOR_RGBA2RGB)

            // If image is small enough (<= 384x384), run single-pass directly
            val maxDim = maxOf(inWidth, inHeight)
            if (maxDim <= 384) {
                if (isCancelled?.invoke() == true || Thread.currentThread().isInterrupted) {
                    return DeblurResult.Cancelled("Deblurring cancelled before inference")
                }
                val deblurredMat = runTileInference(rgb)
                val outRgba = Mat()
                try {
                    outputBitmap = Bitmap.createBitmap(inWidth, inHeight, Bitmap.Config.ARGB_8888)
                    Imgproc.cvtColor(deblurredMat, outRgba, Imgproc.COLOR_RGB2RGBA)
                    Utils.matToBitmap(outRgba, outputBitmap)
                } finally {
                    deblurredMat.release()
                    outRgba.release()
                }
                val elapsedMs = System.currentTimeMillis() - startTime
                onProgress?.invoke(1, 1, elapsedMs)
                successReturned = true
                return DeblurResult.Success(outputBitmap, 1, elapsedMs)
            }

            // Tiled inference with Bounded Row-Band Accumulator
            val tileSize = 256
            val tileOverlap = 32
            val stride = tileSize - tileOverlap // 224

            val xIntervals = computeIntervals(inWidth, tileSize, stride)
            val yIntervals = computeIntervals(inHeight, tileSize, stride)
            val totalTiles = xIntervals.size * yIntervals.size

            Log.i(aiLogTag, "NAFNet streaming band grid: ${xIntervals.size}x${yIntervals.size} ($totalTiles tiles)")

            outputBitmap = Bitmap.createBitmap(inWidth, inHeight, Bitmap.Config.ARGB_8888)

            // Bounded row-band accumulator (at most 2 * tileSize rows high)
            val maxBandHeight = tileSize + tileOverlap + 16
            val bandMat = Mat.zeros(maxBandHeight, inWidth, CvType.CV_32FC3)
            try {
                val bandWeight = Mat.zeros(maxBandHeight, inWidth, CvType.CV_32FC1)
                try {
                    var bandStartY = 0
                    var tileIndex = 0

                    for (yIdx in yIntervals.indices) {
                        val yInt = yIntervals[yIdx]

                        for (xInt in xIntervals) {
                            tileIndex++
                            if (Thread.currentThread().isInterrupted || isCancelled?.invoke() == true) {
                                return DeblurResult.Cancelled("Deblurring cancelled at tile $tileIndex")
                            }

                            val tileStartMs = System.currentTimeMillis()
                            val tileRect = Rect(xInt.start, yInt.start, xInt.length, yInt.length)

                            var tileSub: Mat? = null
                            var deblurredTile: Mat? = null
                            var tile32f: Mat? = null
                            var tileWeight: Mat? = null
                            var bandRoi: Mat? = null
                            var weightRoi: Mat? = null
                            var weightedTile: Mat? = null
                            val channels = ArrayList<Mat>()

                            try {
                                tileSub = rgb.submat(tileRect)
                                deblurredTile = runTileInference(tileSub)

                                tile32f = Mat()
                                deblurredTile.convertTo(tile32f, CvType.CV_32FC3)

                                val tileW = xInt.length
                                val tileH = yInt.length
                                tileWeight = createFeatherWeight(tileW, tileH, tileOverlap)

                                val localY = yInt.start - bandStartY
                                bandRoi = bandMat.submat(Rect(xInt.start, localY, tileW, tileH))
                                weightRoi = bandWeight.submat(Rect(xInt.start, localY, tileW, tileH))

                                weightedTile = Mat()
                                org.opencv.core.Core.split(tile32f, channels)
                                for (c in 0 until 3) {
                                    org.opencv.core.Core.multiply(channels[c], tileWeight, channels[c])
                                }
                                org.opencv.core.Core.merge(channels, weightedTile)

                                org.opencv.core.Core.add(bandRoi, weightedTile, bandRoi)
                                org.opencv.core.Core.add(weightRoi, tileWeight, weightRoi)
                            } finally {
                                channels.forEach { it.release() }
                                weightedTile?.release()
                                bandRoi?.release()
                                weightRoi?.release()
                                tileWeight?.release()
                                tile32f?.release()
                                deblurredTile?.release()
                                tileSub?.release()
                            }

                            val tileElapsed = System.currentTimeMillis() - tileStartMs
                            onProgress?.invoke(tileIndex, totalTiles, tileElapsed)
                        }

                        // Flush completed scanlines from row band to destination Bitmap
                        val nextY = if (yIdx + 1 < yIntervals.size) yIntervals[yIdx + 1].start else inHeight
                        val completedLines = nextY - bandStartY

                        if (completedLines > 0) {
                            val finBand = bandMat.submat(Rect(0, 0, inWidth, completedLines))
                            val finWeight = bandWeight.submat(Rect(0, 0, inWidth, completedLines))
                            val normMat = Mat(completedLines, inWidth, CvType.CV_32FC3)
                            val normChannels = ArrayList<Mat>()
                            val finChannels = ArrayList<Mat>()
                            val outFinalRgb = Mat(completedLines, inWidth, CvType.CV_8UC3)
                            val outFinalRgba = Mat(completedLines, inWidth, CvType.CV_8UC4)

                            try {
                                org.opencv.core.Core.split(finBand, finChannels)
                                for (c in 0 until 3) {
                                    val chNorm = Mat()
                                    org.opencv.core.Core.divide(finChannels[c], finWeight, chNorm)
                                    normChannels.add(chNorm)
                                }
                                org.opencv.core.Core.merge(normChannels, normMat)
                                normMat.convertTo(outFinalRgb, CvType.CV_8UC3)
                                Imgproc.cvtColor(outFinalRgb, outFinalRgba, Imgproc.COLOR_RGB2RGBA)

                                val linePixels = IntArray(inWidth * completedLines)
                                val tempBm = Bitmap.createBitmap(inWidth, completedLines, Bitmap.Config.ARGB_8888)
                                try {
                                    Utils.matToBitmap(outFinalRgba, tempBm)
                                    tempBm.getPixels(linePixels, 0, inWidth, 0, 0, inWidth, completedLines)
                                    outputBitmap.setPixels(linePixels, 0, inWidth, 0, bandStartY, inWidth, completedLines)
                                } finally {
                                    tempBm.recycle()
                                }
                            } finally {
                                finChannels.forEach { it.release() }
                                normChannels.forEach { it.release() }
                                normMat.release()
                                outFinalRgb.release()
                                outFinalRgba.release()
                                finBand.release()
                                finWeight.release()
                            }

                            // Slide remaining band rows up
                            if (yIdx + 1 < yIntervals.size) {
                                val activeHeight = yInt.start + yInt.length - bandStartY
                                val remainingLines = activeHeight - completedLines
                                if (remainingLines > 0) {
                                    val remBand = bandMat.submat(Rect(0, completedLines, inWidth, remainingLines))
                                    val remWeight = bandWeight.submat(Rect(0, completedLines, inWidth, remainingLines))
                                    val copyBand = remBand.clone()
                                    val copyWeight = remWeight.clone()
                                    remBand.release()
                                    remWeight.release()

                                    bandMat.setTo(Scalar(0.0, 0.0, 0.0))
                                    bandWeight.setTo(Scalar(0.0))

                                    val topBand = bandMat.submat(Rect(0, 0, inWidth, remainingLines))
                                    val topWeight = bandWeight.submat(Rect(0, 0, inWidth, remainingLines))
                                    copyBand.copyTo(topBand)
                                    copyWeight.copyTo(topWeight)
                                    topBand.release()
                                    topWeight.release()
                                    copyBand.release()
                                    copyWeight.release()
                                } else {
                                    bandMat.setTo(Scalar(0.0, 0.0, 0.0))
                                    bandWeight.setTo(Scalar(0.0))
                                }
                                bandStartY = nextY
                            }
                        }
                    }
                } finally {
                    bandWeight.release()
                }
            } finally {
                bandMat.release()
            }

            val totalElapsedMs = System.currentTimeMillis() - startTime
            Log.i(aiLogTag, "NAFNet bounded band deblurring completed successfully in ${totalElapsedMs}ms ($totalTiles tiles)")
            successReturned = true
            return DeblurResult.Success(outputBitmap, totalTiles, totalElapsedMs)
        } catch (e: CancellationException) {
            Log.i(aiLogTag, "NAFNet deblurring cancelled: ${e.message}")
            return DeblurResult.Cancelled("Deblurring cancelled: ${e.message}")
        } catch (e: Exception) {
            Log.e(aiLogTag, "NAFNet deblurring failed: ${e.message}", e)
            return DeblurResult.Failed("NAFNet deblurring failed: ${e.message}", e)
        } finally {
            originalMat.release()
            rgbMat?.release()
            if (!successReturned) {
                outputBitmap?.recycle()
            }
        }
    }

    private fun runTileInference(tileRgb: Mat): Mat {
        val rawH = tileRgb.rows()
        val rawW = tileRgb.cols()

        // NAFNet downsamples by 16; pad if not a multiple of 16
        val modH = (16 - (rawH % 16)) % 16
        val modW = (16 - (rawW % 16)) % 16

        var paddedMat: Mat? = null
        try {
            paddedMat = if (modH > 0 || modW > 0) {
                val p = Mat()
                org.opencv.core.Core.copyMakeBorder(
                    tileRgb, p, 0, modH, 0, modW, org.opencv.core.Core.BORDER_CONSTANT, org.opencv.core.Scalar(0.0, 0.0, 0.0)
                )
                p
            } else {
                null
            }

            val activeMat = paddedMat ?: tileRgb
            val inH = activeMat.rows()
            val inW = activeMat.cols()
            val totalPixels = inH * inW
            val rawBytes = ByteArray(totalPixels * 3)
            activeMat.get(0, 0, rawBytes)

            val floatBuffer = FloatBuffer.allocate(3 * totalPixels)
            for (i in 0 until totalPixels) {
                val r = (rawBytes[i * 3].toInt() and 0xFF) / 255.0f
                val g = (rawBytes[i * 3 + 1].toInt() and 0xFF) / 255.0f
                val b = (rawBytes[i * 3 + 2].toInt() and 0xFF) / 255.0f
                floatBuffer.put(0 * totalPixels + i, r)
                floatBuffer.put(1 * totalPixels + i, g)
                floatBuffer.put(2 * totalPixels + i, b)
            }
            floatBuffer.rewind()

            var inputTensor: OnnxTensor? = null
            var result: OrtSession.Result? = null

            try {
                inputTensor = OnnxTensor.createTensor(
                    env,
                    floatBuffer,
                    longArrayOf(1, 3, inH.toLong(), inW.toLong())
                )

                result = session?.run(mapOf(inputName to inputTensor))
                val outputTensor = result?.get(0) as? OnnxTensor
                    ?: throw IllegalStateException("NAFNet returned null output tensor")

                val outFloats = outputTensor.floatBuffer
                val outArray = FloatArray(3 * totalPixels)
                outFloats.rewind()
                outFloats.get(outArray)

                // Convert CHW float32 [0..1] back to HWC uint8
                val outBytes = ByteArray(totalPixels * 3)
                for (i in 0 until totalPixels) {
                    val r = (outArray[0 * totalPixels + i] * 255.0f).coerceIn(0.0f, 255.0f).toInt().toByte()
                    val g = (outArray[1 * totalPixels + i] * 255.0f).coerceIn(0.0f, 255.0f).toInt().toByte()
                    val b = (outArray[2 * totalPixels + i] * 255.0f).coerceIn(0.0f, 255.0f).toInt().toByte()
                    outBytes[i * 3] = r
                    outBytes[i * 3 + 1] = g
                    outBytes[i * 3 + 2] = b
                }

                val fullOut = Mat(inH, inW, CvType.CV_8UC3)
                try {
                    fullOut.put(0, 0, outBytes)

                    // Crop back if padded
                    return if (modH > 0 || modW > 0) {
                        val cropRoi = Rect(0, 0, rawW, rawH)
                        val cropped = Mat(fullOut, cropRoi).clone()
                        cropped
                    } else {
                        fullOut.clone()
                    }
                } finally {
                    fullOut.release()
                }
            } finally {
                inputTensor?.close()
                result?.close()
            }
        } finally {
            paddedMat?.release()
        }
    }

    data class Interval(val start: Int, val length: Int)

    fun computeIntervals(dimension: Int, tileSize: Int, maxStride: Int, minStride: Int = 32): List<Interval> {
        if (dimension <= tileSize) {
            return listOf(Interval(0, dimension))
        }
        if (dimension <= tileSize + minStride) {
            return listOf(Interval(0, dimension))
        }
        val span = dimension - tileSize
        val numSteps = Math.ceil(span.toDouble() / maxStride.toDouble()).toInt()
        val numTiles = numSteps + 1
        val list = mutableListOf<Interval>()
        for (i in 0 until numTiles) {
            val start = (i * span) / (numTiles - 1)
            list.add(Interval(start, tileSize))
        }
        return list
    }

    private fun createFeatherWeight(width: Int, height: Int, overlap: Int): Mat {
        val weight = Mat(height, width, CvType.CV_32FC1)
        val floatData = FloatArray(width * height)
        val halfOverlap = (overlap / 2.0).coerceAtLeast(1.0)

        for (y in 0 until height) {
            val distY = minOf(y, height - 1 - y)
            val wy = if (distY < halfOverlap) (distY / halfOverlap).toFloat() else 1.0f
            for (x in 0 until width) {
                val distX = minOf(x, width - 1 - x)
                val wx = if (distX < halfOverlap) (distX / halfOverlap).toFloat() else 1.0f
                floatData[y * width + x] = (wx * wy).coerceIn(0.01f, 1.0f)
            }
        }
        weight.put(0, 0, floatData)
        return weight
    }

    @Synchronized
    fun release() {
        try {
            session?.close()
        } catch (e: Exception) {
            Log.w(aiLogTag, "Error closing NAFNet session", e)
        } finally {
            session = null
            env = null // Shared OrtEnvironment is process-wide; do not call env.close()
            activeLease?.close()
            activeLease = null
        }
        Log.i(aiLogTag, "NAFNet session released")
    }
}
