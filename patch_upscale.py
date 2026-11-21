import re

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "r") as f:
    content = f.read()

bad = """                val upscaledBitmap = ortUpscaler.upscale(autoEnhanced)
        if (upscaledBitmap != null) {
            return upscaledBitmap
        } else {
            // Explicit error handling: AI model failed or missing
            android.util.Log.e("LocalImageEnhancer", "AI Super Resolution: FAILED - Falling back to OpenCV Lanczos4")
            val mat = Mat()
            Utils.bitmapToMat(autoEnhanced, mat)
            val upscaled = Mat()
            Imgproc.resize(mat, upscaled, org.opencv.core.Size(mat.cols() * 2.0, mat.rows() * 2.0), 0.0, 0.0, Imgproc.INTER_CUBIC)
            val result = Bitmap.createBitmap(upscaled.cols(), upscaled.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(upscaled, result)
            mat.release()
            upscaled.release()
            return result
        }
        try {
            Utils.bitmapToMat(upscaledBitmap, mat)"""

good = """                val upscaledBitmap = ortUpscaler.upscale(autoEnhanced)
        if (upscaledBitmap != null) {
            return upscaledBitmap
        } else {
            // Explicit error handling: AI model failed or missing
            android.util.Log.e("LocalImageEnhancer", "AI Super Resolution: FAILED - Falling back to OpenCV Lanczos4")
            val mat = Mat()
            Utils.bitmapToMat(autoEnhanced, mat)
            val upscaled = Mat()
            Imgproc.resize(mat, upscaled, org.opencv.core.Size(mat.cols() * 2.0, mat.rows() * 2.0), 0.0, 0.0, Imgproc.INTER_CUBIC)
            val result = Bitmap.createBitmap(upscaled.cols(), upscaled.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(upscaled, result)
            mat.release()
            upscaled.release()
            return result
        }"""

# Actually, wait, let's see what's failing in LocalImageEnhancer.kt line 286 and 301
