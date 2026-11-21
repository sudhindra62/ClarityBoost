import re

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "r") as f:
    content = f.read()

# Add imports
content = content.replace("import com.clarityboost.app.ai.TfLiteUpscaler", "import com.clarityboost.app.ai.OrtUpscaler")
content = content.replace("import com.clarityboost.app.ai.TfLiteFaceRestorer", "import com.clarityboost.app.ai.OrtFaceRestorer")

# Update injection
content = content.replace("private val tfLiteUpscaler: TfLiteUpscaler,", "private val ortUpscaler: OrtUpscaler,")
content = content.replace("private val tfLiteFaceRestorer: TfLiteFaceRestorer,", "private val ortFaceRestorer: OrtFaceRestorer,")

# Update upscaleEnhance logic
upscale_logic_old = """                val upscaledBitmap = tfLiteUpscaler.upscale(autoEnhanced)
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
        } finally {"""

upscale_logic_new = """                val upscaledBitmap = ortUpscaler.upscale(autoEnhanced)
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
        try {"""

if "ortUpscaler.upscale" not in content:
    content = content.replace(upscale_logic_old, upscale_logic_new)

# Update faceEnhance logic
face_logic_old = """                        val generativeRestored = tfLiteFaceRestorer.restoreFace(faceBmp)"""
face_logic_new = """                        val generativeRestored = ortFaceRestorer.restoreFaces(faceBmp)"""

content = content.replace(face_logic_old, face_logic_new)

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "w") as f:
    f.write(content)

print("Patched LocalImageEnhancer")
