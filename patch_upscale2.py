import re

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "r") as f:
    content = f.read()

bad = """        val upscaledBitmap = ortUpscaler.upscale(autoEnhanced)
        val mat = Mat()
        val result = Bitmap.createBitmap(upscaledBitmap.width, upscaledBitmap.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(upscaledBitmap, mat)
            if (mat.channels() == 4) {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)
            }
            // Gentle guided filter to eliminate TFLite tile boundary artifacts
            val cleaned = EnhancementAlgorithms.guidedFilter(mat, mat, radius = 8, epsilon = 0.02)
            Utils.matToBitmap(cleaned, result)
            cleaned.release()
            return result
        } finally {
            mat.release()
            autoEnhanced.recycle()
            upscaledBitmap.recycle()
        }"""

good = """        val upscaledBitmap = ortUpscaler.upscale(autoEnhanced)
        if (upscaledBitmap != null) {
            return upscaledBitmap
        } else {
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

content = content.replace(bad, good)

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "w") as f:
    f.write(content)

