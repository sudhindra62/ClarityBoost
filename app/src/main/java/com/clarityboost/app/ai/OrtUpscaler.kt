package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class OrtUpscaler @Inject constructor(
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

    suspend fun ensureInitialized() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (session == null) {
                    val resolvedModel = modelPackManager.ensureModelReady("realesrgan_x4")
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
            val resolvedModel = modelPackManager.getOrPrepareModelSync("realesrgan_x4")
            initializeWithModel(resolvedModel)
        }
    }

    private fun initializeWithModel(resolvedModel: ModelPackManager.ResolvedModel) {
        if (session != null) return
        try {
            env = OrtEnvironment.getEnvironment()
            val modelFile = resolvedModel.primaryFile
            val dataFile = resolvedModel.externalDataFile
                ?: throw IllegalStateException("Real-ESRGAN external data file missing")
            Log.i(aiLogTag, "model resolved name=${modelFile.name} path=${modelFile.absolutePath}")
            Log.i(aiLogTag, "model resolved name=${dataFile.name} path=${dataFile.absolutePath}")
            Log.i(aiLogTag, "Real-ESRGAN model path=${modelFile.absolutePath}")
            Log.i(aiLogTag, "Real-ESRGAN external data path=${dataFile.absolutePath}")
            val threadCount = getOptimalThreadCount()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threadCount)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
            }

            // Acquire lease before session creation
            val lease = modelPackManager.acquireLease("realesrgan_x4")
                ?: throw IllegalStateException("Real-ESRGAN model lease acquisition failed: model not ready")
            activeLease = lease

            try {
                Log.i(aiLogTag, "Real-ESRGAN configuring stable bounded CPU execution (threads=$threadCount)")
                session = env?.createSession(modelFile.absolutePath, opts)
            } catch (e: Throwable) {
                lease.close()
                activeLease = null
                throw e
            } finally {
                opts.close()
            }

            inputName = session?.inputNames?.firstOrNull() ?: "input"
            Log.i(aiLogTag, "Real-ESRGAN input name=$inputName")
            Log.i(aiLogTag, "Real-ESRGAN session creation succeeded with active lease")
        } catch (e: Exception) {
            Log.e(aiLogTag, "Real-ESRGAN session creation failed: ${e.message}", e)
            release()
            throw IllegalStateException("Real-ESRGAN session creation failed: ${e.message}", e)
        }
    }

    @Synchronized
    fun upscale(
        inputBitmap: Bitmap,
        isCancelled: (() -> Boolean)? = null,
        onTileProgress: ((currentTile: Int, totalTiles: Int, elapsedTileMs: Long) -> Unit)? = null
    ): Bitmap? {
        if (session == null) {
            Log.e(aiLogTag, "Real-ESRGAN inference unavailable: model not loaded")
            return null
        }

        val tileSize = 256
        val tileOverlap = 32
        val tilePad = 16
        val scale = 4

        val inWidth = inputBitmap.width
        val inHeight = inputBitmap.height

        // Memory accounting and hardware admission via shared production helper
        val memEstimate = OrtUpscalerTilingHelper.estimateMemory(
            inWidth = inWidth,
            inHeight = inHeight,
            scale = scale,
            tileSize = tileSize
        )

        Log.i(aiLogTag, "image reaches upscaler width=$inWidth height=$inHeight")
        Log.i(aiLogTag, "Real-ESRGAN upscaling input=${inWidth}x${inHeight} output=${memEstimate.outputWidth}x${memEstimate.outputHeight}")
        Log.i(aiLogTag, "Working set memory estimate: ${memEstimate.totalWorkingSetBytes / (1024 * 1024)} MB (admissible=${memEstimate.isAdmissible})")

        if (!memEstimate.isAdmissible) {
            Log.e(aiLogTag, "Upscale request rejected: ${memEstimate.rejectionReason}")
            return null
        }

        val outWidth = memEstimate.outputWidth
        val outHeight = memEstimate.outputHeight

        val originalMat = Mat()
        var finalBitmap: Bitmap? = null

        try {
            Utils.bitmapToMat(inputBitmap, originalMat)
            if (originalMat.channels() == 4) Imgproc.cvtColor(originalMat, originalMat, Imgproc.COLOR_RGBA2RGB)

            finalBitmap = try {
                Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            } catch (e: OutOfMemoryError) {
                Log.e(aiLogTag, "OOM creating target bitmap ${outWidth}x${outHeight}", e)
                return null
            }

            val xIntervals = OrtUpscalerTilingHelper.generateTileIntervals(inWidth, tileSize, tileOverlap)
            val yIntervals = OrtUpscalerTilingHelper.generateTileIntervals(inHeight, tileSize, tileOverlap)

            val tilesX = xIntervals.size
            val tilesY = yIntervals.size
            val totalTiles = tilesX * tilesY
            Log.i(aiLogTag, "tiles generated count=$totalTiles tilesX=$tilesX tilesY=$tilesY tileSize=$tileSize tilePad=$tilePad")

            val wxList = OrtUpscalerTilingHelper.computeWeights1D(xIntervals, inWidth, scale)
            val wyList = OrtUpscalerTilingHelper.computeWeights1D(yIntervals, inHeight, scale)

            val bandHeight = memEstimate.rowBandHeight
            val bandPixels = outWidth * bandHeight
            val accR: FloatArray
            val accG: FloatArray
            val accB: FloatArray
            val accW: FloatArray

            try {
                accR = FloatArray(bandPixels)
                accG = FloatArray(bandPixels)
                accB = FloatArray(bandPixels)
                accW = FloatArray(bandPixels)
            } catch (e: OutOfMemoryError) {
                Log.e(aiLogTag, "OOM allocating row-band accumulation buffers for ${outWidth}x$bandHeight", e)
                return null
            }

            val rowBuffer = IntArray(outWidth)
            var flushedRows = 0

            var tileIndex = 0
            for (idxY in yIntervals.indices) {
                val yInt = yIntervals[idxY]
                val wy = wyList[idxY]
                val inputStartY = yInt.start
                val inputEndY = yInt.end
                val inputTileH = yInt.length

                for (idxX in xIntervals.indices) {
                    tileIndex++
                    if (Thread.currentThread().isInterrupted || isCancelled?.invoke() == true) {
                        throw kotlinx.coroutines.CancellationException("Upscaling cancelled")
                    }

                    val tileStartMs = System.currentTimeMillis()
                    val xInt = xIntervals[idxX]
                    val wx = wxList[idxX]
                    val inputStartX = xInt.start
                    val inputEndX = xInt.end
                    val inputTileW = xInt.length

                    // Context padding
                    val inputStartXPad = maxOf(inputStartX - tilePad, 0)
                    val inputEndXPad = minOf(inputEndX + tilePad, inWidth)
                    val inputStartYPad = maxOf(inputStartY - tilePad, 0)
                    val inputEndYPad = minOf(inputEndY + tilePad, inHeight)

                    val padTileW = inputEndXPad - inputStartXPad
                    val padTileH = inputEndYPad - inputStartYPad

                    val padRect = org.opencv.core.Rect(inputStartXPad, inputStartYPad, padTileW, padTileH)
                    var padMat: Mat? = null
                    var inputTensor: OnnxTensor? = null
                    var result: ai.onnxruntime.OrtSession.Result? = null

                    try {
                        padMat = originalMat.submat(padRect)
                        val padPixels = padTileW * padTileH
                        val rawBytes = ByteArray(padPixels * 3)
                        padMat.get(0, 0, rawBytes)
                        padMat.release()
                        padMat = null

                        val floatBuffer = FloatBuffer.allocate(3 * padPixels)
                        for (i in 0 until padPixels) {
                            val r = (rawBytes[i * 3].toInt() and 0xFF) / 255.0f
                            val g = (rawBytes[i * 3 + 1].toInt() and 0xFF) / 255.0f
                            val b = (rawBytes[i * 3 + 2].toInt() and 0xFF) / 255.0f
                            floatBuffer.put(0 * padPixels + i, r)
                            floatBuffer.put(1 * padPixels + i, g)
                            floatBuffer.put(2 * padPixels + i, b)
                        }
                        floatBuffer.rewind()

                        inputTensor = OnnxTensor.createTensor(env, floatBuffer, longArrayOf(1, 3, padTileH.toLong(), padTileW.toLong()))
                        Log.i(aiLogTag, "Real-ESRGAN tile inference started tile=$tileIndex of $totalTiles x=$inputStartX y=$inputStartY w=$inputTileW h=$inputTileH padW=$padTileW padH=$padTileH")
                        result = session?.run(mapOf(inputName to inputTensor))
                        val outputTensor = result?.get(0) as? OnnxTensor
                        val outFloatArray = outputTensor?.floatBuffer

                        if (outFloatArray != null) {
                            Log.i(aiLogTag, "Real-ESRGAN tile inference executed tile=$tileIndex of $totalTiles")
                            val outPadH = padTileH * scale
                            val outPadW = padTileW * scale
                            val outPadPixels = outPadH * outPadW

                            val rawFloats = FloatArray(3 * outPadPixels)
                            outFloatArray.rewind()
                            outFloatArray.get(rawFloats)

                            val outTileStartX = (inputStartX - inputStartXPad) * scale
                            val outTileStartY = (inputStartY - inputStartYPad) * scale
                            val outTileW = inputTileW * scale
                            val outTileH = inputTileH * scale

                            val globalStartX = inputStartX * scale
                            val globalStartY = inputStartY * scale

                            for (row in 0 until outTileH) {
                                val py = outTileStartY + row
                                val padRowOffset = py * outPadW
                                val globalY = globalStartY + row
                                val bandRow = globalY % bandHeight
                                val bandRowOffset = bandRow * outWidth
                                val weightY = wy[row]

                                for (col in 0 until outTileW) {
                                    val px = outTileStartX + col
                                    val padIdx = padRowOffset + px
                                    val w2d = weightY * wx[col]

                                    val r = rawFloats[0 * outPadPixels + padIdx].coerceIn(0f, 1f) * 255.0f
                                    val g = rawFloats[1 * outPadPixels + padIdx].coerceIn(0f, 1f) * 255.0f
                                    val b = rawFloats[2 * outPadPixels + padIdx].coerceIn(0f, 1f) * 255.0f

                                    val bandIdx = bandRowOffset + (globalStartX + col)
                                    accR[bandIdx] += r * w2d
                                    accG[bandIdx] += g * w2d
                                    accB[bandIdx] += b * w2d
                                    accW[bandIdx] += w2d
                                }
                            }

                            val tileDurationMs = System.currentTimeMillis() - tileStartMs
                            Log.i(aiLogTag, "tiles stitched tile=$tileIndex of $totalTiles in ${tileDurationMs}ms")
                            onTileProgress?.invoke(tileIndex, totalTiles, tileDurationMs)
                        } else {
                            Log.e(aiLogTag, "Real-ESRGAN tile inference returned no output")
                            return null
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        Log.i(aiLogTag, "Real-ESRGAN upscaling cancelled by coroutine")
                        throw e
                    } catch (e: Exception) {
                        Log.e(aiLogTag, "Real-ESRGAN inference failed on tile", e)
                        return null
                    } finally {
                        padMat?.release()
                        inputTensor?.close()
                        result?.close()
                    }
                }

                // Incremental row-band flush: flush rows that will receive NO further contributions from future tile rows
                val flushLimit = if (idxY < yIntervals.size - 1) yIntervals[idxY + 1].start * scale else outHeight
                for (y in flushedRows until flushLimit) {
                    val bandRow = y % bandHeight
                    val bandRowOffset = bandRow * outWidth
                    for (x in 0 until outWidth) {
                        val idx = bandRowOffset + x
                        val w = accW[idx]
                        if (w <= 0f) {
                            Log.e(aiLogTag, "CRITICAL: Zero or negative accumulated weight at ($x, $y): w=$w")
                            return null
                        }
                        val r = (accR[idx] / w).toInt().coerceIn(0, 255)
                        val g = (accG[idx] / w).toInt().coerceIn(0, 255)
                        val b = (accB[idx] / w).toInt().coerceIn(0, 255)
                        rowBuffer[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

                        // Clear flushed row entries for future circular reuse
                        accR[idx] = 0f
                        accG[idx] = 0f
                        accB[idx] = 0f
                        accW[idx] = 0f
                    }
                    finalBitmap.setPixels(rowBuffer, 0, outWidth, 0, y, outWidth, 1)
                }
                flushedRows = flushLimit
            }

            check(flushedRows == outHeight) {
                "Incomplete row-band flush: flushed $flushedRows rows, expected $outHeight"
            }

            Log.i(aiLogTag, "tiles stitched total=$totalTiles")
            Log.i(aiLogTag, "x4 scaling occurs input=${originalMat.cols()}x${originalMat.rows()} output=${outWidth}x${outHeight}")
            Log.i(aiLogTag, "final bitmap generated width=${finalBitmap.width} height=${finalBitmap.height}")
            Log.i(aiLogTag, "Real-ESRGAN upscaling completed output=${finalBitmap.width}x${finalBitmap.height}")
            Log.i(aiLogTag, "Real-ESRGAN inference completed output=${finalBitmap.width}x${finalBitmap.height}")

            val resultBitmap = finalBitmap
            finalBitmap = null
            return resultBitmap
        } finally {
            originalMat.release()
            if (finalBitmap != null && !finalBitmap.isRecycled) {
                finalBitmap.recycle()
            }
        }
    }

    @Synchronized
    fun release() {
        val currentSession = session
        session = null
        try {
            currentSession?.close()
        } catch (e: Exception) {
            Log.w(aiLogTag, "Error closing Real-ESRGAN session: ${e.message}")
        } finally {
            activeLease?.close()
            activeLease = null
        }
    }
}
