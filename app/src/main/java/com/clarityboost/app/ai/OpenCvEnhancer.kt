package com.clarityboost.app.ai

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.tasks.await
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.photo.Photo
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

@Singleton
class OpenCvEnhancer @Inject constructor() {

    fun sharpen(bitmap: Bitmap, strength: Float = 1.5f): Bitmap {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)
        
        // Convert Bitmap -> Mat
        val blurred = Mat()
        // Gaussian blur
        Imgproc.GaussianBlur(src, blurred, Size(0.0, 0.0), 1.5)
        
        // Unsharp mask
        val sharpened = Mat()
        Core.addWeighted(src, 1.0 + strength, blurred, -strength.toDouble(), 0.0, sharpened)
        
        // Color boost: convert to HSV, multiply S channel by 1.15, convert back to RGB
        val hsv = Mat()
        Imgproc.cvtColor(sharpened, hsv, Imgproc.COLOR_RGB2HSV)
        val channels = ArrayList<Mat>()
        Core.split(hsv, channels)
        
        // multiply S channel
        channels[1].convertTo(channels[1], -1, 1.15)
        
        Core.merge(channels, hsv)
        Imgproc.cvtColor(hsv, sharpened, Imgproc.COLOR_HSV2RGB)
        
        val resultBitmap = Bitmap.createBitmap(sharpened.cols(), sharpened.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(sharpened, resultBitmap)
        
        src.release()
        blurred.release()
        sharpened.release()
        hsv.release()
        for (c in channels) c.release()
        
        return resultBitmap
    }

    fun denoise(bitmap: Bitmap): Bitmap {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)
        
        // Convert RGBA to RGB for denoising
        val rgb = Mat()
        Imgproc.cvtColor(src, rgb, Imgproc.COLOR_RGBA2RGB)
        
        val result = Mat()
        Photo.fastNlMeansDenoisingColored(rgb, result, 8f, 8f, 7, 21)
        
        val denoisedBitmap = Bitmap.createBitmap(result.cols(), result.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(result, denoisedBitmap)
        
        src.release()
        rgb.release()
        result.release()
        
        // After denoise: apply light sharpening
        val finalResult = sharpen(denoisedBitmap, 0.6f)
        denoisedBitmap.recycle()
        return finalResult
    }

    fun enhanceLowLight(bitmap: Bitmap): Bitmap {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)
        
        val rgb = Mat()
        Imgproc.cvtColor(src, rgb, Imgproc.COLOR_RGBA2RGB)
        
        // Convert to LAB color space
        val lab = Mat()
        Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
        
        val channels = ArrayList<Mat>()
        Core.split(lab, channels)
        
        // Apply CLAHE to L channel
        val clahe = Imgproc.createCLAHE(3.0, Size(8.0, 8.0))
        clahe.apply(channels[0], channels[0])
        
        // Merge channels, convert back to RGB
        Core.merge(channels, lab)
        Imgproc.cvtColor(lab, rgb, Imgproc.COLOR_Lab2RGB)
        
        // Apply warm color grade: R += 8, G += 2, B -= 5
        val lut = Mat(1, 256, CvType.CV_8UC3)
        val lutData = ByteArray(256 * 3)
        for (i in 0..255) {
            lutData[i * 3 + 0] = min(255, max(0, i + 8)).toByte() // R
            lutData[i * 3 + 1] = min(255, max(0, i + 2)).toByte() // G
            lutData[i * 3 + 2] = min(255, max(0, i - 5)).toByte() // B
        }
        lut.put(0, 0, lutData)
        
        val graded = Mat()
        Core.LUT(rgb, lut, graded)
        
        val resultBitmap = Bitmap.createBitmap(graded.cols(), graded.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(graded, resultBitmap)
        
        src.release()
        rgb.release()
        lab.release()
        for (c in channels) c.release()
        clahe.collectGarbage()
        lut.release()
        graded.release()
        
        // Apply light sharpening after
        val finalResult = sharpen(resultBitmap, 0.8f)
        resultBitmap.recycle()
        return finalResult
    }

    fun colorize(bitmap: Bitmap): Bitmap {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)
        
        // Ensure input is grayscale
        val gray = Mat()
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
        
        val gray3c = Mat()
        Imgproc.cvtColor(gray, gray3c, Imgproc.COLOR_GRAY2RGB)
        
        // Build warm sepia LUT
        val lut = Mat(1, 256, CvType.CV_8UC3)
        val lutData = ByteArray(256 * 3)
        for (i in 0..255) {
            val r = min(255, (i * 1.08).toInt())
            val g = min(255, (i * 0.87).toInt())
            val b = min(255, (i * 0.68).toInt())
            // In OpenCV RGB
            lutData[i * 3 + 0] = r.toByte()
            lutData[i * 3 + 1] = g.toByte()
            lutData[i * 3 + 2] = b.toByte()
        }
        lut.put(0, 0, lutData)
        
        val sepia = Mat()
        Core.LUT(gray3c, lut, sepia)
        
        val resultBitmap = Bitmap.createBitmap(sepia.cols(), sepia.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(sepia, resultBitmap)
        
        src.release()
        gray.release()
        gray3c.release()
        lut.release()
        sepia.release()
        
        return resultBitmap
    }

    suspend fun restoreFace(bitmap: Bitmap): Bitmap {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build()
        val detector = FaceDetection.getClient(options)
        
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        
        return try {
            val faces = detector.process(inputImage).await()
            val src = Mat()
            Utils.bitmapToMat(bitmap, src)
            
            val rgb = Mat()
            Imgproc.cvtColor(src, rgb, Imgproc.COLOR_RGBA2RGB)
            val result = rgb.clone()
            
            if (faces.isEmpty()) {
                // If no face found: apply bilateral filter on full image
                Imgproc.bilateralFilter(rgb, result, 15, 80.0, 80.0)
            } else {
                for (face in faces) {
                    val bounds = face.boundingBox
                    
                    // padding
                    val padX = (bounds.width() * 0.25).toInt()
                    val padY = (bounds.height() * 0.25).toInt()
                    
                    val x = max(0, bounds.left - padX)
                    val y = max(0, bounds.top - padY)
                    val width = min(rgb.cols() - x, bounds.width() + 2 * padX)
                    val height = min(rgb.rows() - y, bounds.height() + 2 * padY)
                    
                    if (width <= 0 || height <= 0) continue
                    
                    val rect = org.opencv.core.Rect(x, y, width, height)
                    val faceMat = rgb.submat(rect)
                    val smoothedFace = Mat()
                    
                    // Apply bilateral filter
                    Imgproc.bilateralFilter(faceMat, smoothedFace, 15, 80.0, 80.0)
                    
                    // Center 40%
                    // We'll skip complex feature map sharpening and just do basic feather blend for simplicity
                    // feather blend: 85% enhanced + 15% original
                    val blendedFace = Mat()
                    Core.addWeighted(smoothedFace, 0.85, faceMat, 0.15, 0.0, blendedFace)
                    
                    blendedFace.copyTo(result.submat(rect))
                    
                    faceMat.release()
                    smoothedFace.release()
                    blendedFace.release()
                }
            }
            
            val outputBitmap = Bitmap.createBitmap(result.cols(), result.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(result, outputBitmap)
            
            src.release()
            rgb.release()
            result.release()
            
            outputBitmap
        } catch (e: Exception) {
            bitmap
        }
    }
}
