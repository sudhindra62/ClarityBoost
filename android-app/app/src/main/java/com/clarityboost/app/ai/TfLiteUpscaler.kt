package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import dagger.hilt.android.qualifiers.ApplicationContext
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.clarityboost.app.utils.BitmapSafeLoader

@Singleton
class TfLiteUpscaler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var interpreter: Interpreter? = null
    
    private val analytics by lazy { FirebaseAnalytics.getInstance(context) }
    
    private fun loadModelFile(): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd("models/esrgan_lite.tflite")
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    private fun getInterpreter(): Interpreter {
        if (interpreter == null) {
            val options = Interpreter.Options()
            try {
                // Ignore GPU Delegate for stability and just use CPU threads
                options.setNumThreads(4)
            } catch (e: Exception) {
                options.setNumThreads(4)
            }
            interpreter = Interpreter(loadModelFile(), options)
        }
        return interpreter!!
    }

    fun upscale(inputBitmap: Bitmap): Bitmap {
        if (BitmapSafeLoader.getAvailableMemoryMb(context) < 150) {
            System.gc() // Explicit GC before fallback or memory guard
            val bundle = Bundle().apply {
                putString("fallback_reason", "low_memory")
            }
            analytics.logEvent("local_processing_fallback", bundle)
            return fallbackUpscale(inputBitmap)
        }

        return try {
            val intp = getInterpreter()
            // ESRGAN input size is usually 50x50 or similar fixed, but let's assume we resize to 256x256 max
            val MAX_SIZE = 256
            
            if (inputBitmap.width > MAX_SIZE || inputBitmap.height > MAX_SIZE) {
                processInTiles(inputBitmap, MAX_SIZE, intp)
            } else {
                processSingle(inputBitmap, intp)
            }.let { output ->
                // Post-process: output is 4x resolution, resize to reasonable max (2048px longest side)
                limitSize(output, 2048)
            }
        } catch (e: Exception) {
            // If TFLite entirely fails: fall back to Imgproc.resize with INTER_LANCZOS4
            fallbackUpscale(inputBitmap)
        }
    }

    private fun processSingle(bitmap: Bitmap, interpreter: Interpreter): Bitmap {
        // Let's assume input tensor is Float32 [1, height, width, 3]
        // Let's assume output tensor is Float32 [1, height * 4, width * 4, 3]
        
        // As a fallback to avoid crash when actual mock tflite file is empty:
        if (interpreter.inputTensorCount == 0) throw Exception("Dummy model")

        val tensorImage = TensorImage(org.tensorflow.lite.DataType.FLOAT32)
        tensorImage.load(bitmap)
        val inputBuffer = tensorImage.tensorBuffer
        
        val inputShape = interpreter.getInputTensor(0).shape()
        val h = if (inputShape[1] > 0) inputShape[1] else bitmap.height
        val w = if (inputShape[2] > 0) inputShape[2] else bitmap.width
        
        val outputBuffer = TensorBuffer.createFixedSize(intArrayOf(1, h * 4, w * 4, 3), org.tensorflow.lite.DataType.FLOAT32)
        interpreter.run(inputBuffer.buffer, outputBuffer.buffer)
        
        val outputImage = TensorImage(org.tensorflow.lite.DataType.FLOAT32)
        outputImage.load(outputBuffer)
        return outputImage.bitmap
    }

    private fun processInTiles(inputBitmap: Bitmap, tileSize: Int, interpreter: Interpreter): Bitmap {
        val overlap = 16
        val outWidth = inputBitmap.width * 4
        val outHeight = inputBitmap.height * 4
        val outputBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outputBitmap)
        
        val step = tileSize - overlap
        
        for (y in 0 until inputBitmap.height step step) {
            for (x in 0 until inputBitmap.width step step) {
                val w = min(tileSize, inputBitmap.width - x)
                val h = min(tileSize, inputBitmap.height - y)
                val tile = Bitmap.createBitmap(inputBitmap, x, y, w, h)
                
                try {
                    val outTile = processSingle(tile, interpreter)
                    canvas.drawBitmap(outTile, x * 4f, y * 4f, null)
                    outTile.recycle()
                } catch (e: Exception) {
                    // Fallback for tile
                    val fbTile = fallbackUpscale(tile)
                    canvas.drawBitmap(fbTile, x * 4f, y * 4f, null)
                    fbTile.recycle()
                }
                tile.recycle()
            }
        }
        return outputBitmap
    }

    private fun limitSize(bitmap: Bitmap, maxSize: Int): Bitmap {
        val longestSide = max(bitmap.width, bitmap.height)
        if (longestSide <= maxSize) return bitmap
        
        val scale = maxSize.toFloat() / longestSide
        val newWidth = (bitmap.width * scale).toInt()
        val newHeight = (bitmap.height * scale).toInt()
        
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    private fun fallbackUpscale(inputBitmap: Bitmap): Bitmap {
        val src = Mat()
        Utils.bitmapToMat(inputBitmap, src)
        val dst = Mat()
        val outSize = Size(inputBitmap.width * 4.0, inputBitmap.height * 4.0)
        Imgproc.resize(src, dst, outSize, 0.0, 0.0, Imgproc.INTER_LANCZOS4)
        
        val outputBitmap = Bitmap.createBitmap(dst.cols(), dst.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(dst, outputBitmap)
        
        src.release()
        dst.release()
        
        return limitSize(outputBitmap, 2048)
    }

    fun release() {
        interpreter?.close()
        interpreter = null
    }
}
