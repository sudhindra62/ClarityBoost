import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

old_upscale = """    private fun upscaleEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {
        val autoEnhanced = autoEnhance(bitmap, analysis, config)
        val upscaledBitmap = tfLiteUpscaler.upscale(autoEnhanced)"""

new_upscale = """    private fun upscaleEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {
        val autoEnhanced = autoEnhance(bitmap, analysis, config)
        
        if (!config.useTfLite) {
            val mat = Mat()
            Utils.bitmapToMat(autoEnhanced, mat)
            val upscaled = Mat()
            Imgproc.resize(mat, upscaled, org.opencv.core.Size(mat.cols() * 2.0, mat.rows() * 2.0), 0.0, 0.0, Imgproc.INTER_CUBIC)
            val result = Bitmap.createBitmap(upscaled.cols(), upscaled.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(upscaled, result)
            mat.release()
            upscaled.release()
            autoEnhanced.recycle()
            return result
        }
        
        val upscaledBitmap = tfLiteUpscaler.upscale(autoEnhanced)"""
content = content.replace(old_upscale, new_upscale)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
