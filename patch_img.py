import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# 1. Update Constructor
old_constructor = """class LocalImageEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sceneAnalyzer: SceneAnalyzer,
    private val algorithms: EnhancementAlgorithms,
    private val tfLiteUpscaler: TfLiteUpscaler
) {"""
new_constructor = """import androidx.core.os.bundleOf
import com.google.firebase.analytics.FirebaseAnalytics

@Singleton
class LocalImageEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sceneAnalyzer: SceneAnalyzer,
    private val algorithms: EnhancementAlgorithms,
    private val tfLiteUpscaler: TfLiteUpscaler,
    private val throttler: ProcessingThrottler,
    private val qualitySelector: EnhancementQualitySelector
) {"""
content = content.replace(old_constructor, new_constructor)
content = content.replace("@Singleton\nimport androidx.core.os.bundleOf", "import androidx.core.os.bundleOf\nimport com.google.firebase.analytics.FirebaseAnalytics\n\n@Singleton")

# 2. Update enhance function
old_enhance = """    suspend fun enhance(inputUri: Uri, type: EnhancementType, jobId: String): Result<File> {
        return withContext(Dispatchers.Default) {
            runCatching {
                // Load bitmap safely with downsampling if > 10MP
                val bitmap = loadBitmapSafe(inputUri) ?: throw IOException("Cannot decode image from $inputUri")"""

new_enhance = """    suspend fun enhance(inputUri: Uri, type: EnhancementType, jobId: String): Result<File> {
        return withContext(Dispatchers.Default) {
            runCatching {
                throttler.waitIfTooHot()
                val config = qualitySelector.selectConfig()
                FirebaseAnalytics.getInstance(context).logEvent("processing_quality_tier", bundleOf("tier" to config.description))
                val startTime = System.currentTimeMillis()

                // Load bitmap safely with downsampling if > 10MP
                val bitmap = loadBitmapSafe(inputUri, config.maxInputMegapixels) ?: throw IOException("Cannot decode image from $inputUri")"""
content = content.replace(old_enhance, new_enhance)

old_enhance_end = """                // Save result to cache
                val outputFile = saveToCache(enhanced, jobId)
                bitmap.recycle()
                enhanced.recycle()
                outputFile
            }
        }
    }"""
new_enhance_end = """                // Save result to cache
                val outputFile = saveToCache(enhanced, jobId)
                
                val durationMs = System.currentTimeMillis() - startTime
                FirebaseAnalytics.getInstance(context).logEvent("enhancement_duration_ms", bundleOf(
                    "type" to type.name,
                    "duration_ms" to durationMs,
                    "quality_tier" to config.description,
                    "megapixels" to (bitmap.width * bitmap.height / 1_000_000f)
                ))
                
                bitmap.recycle()
                enhanced.recycle()
                outputFile
            }
        }
    }"""
content = content.replace(old_enhance_end, new_enhance_end)

# Pass config to autoEnhance and others
content = content.replace('autoEnhance(bitmap, analysis)', 'autoEnhance(bitmap, analysis, config)')
content = content.replace('upscaleEnhance(bitmap, analysis)', 'upscaleEnhance(bitmap, analysis, config)')
content = content.replace('sharpenEnhance(bitmap, analysis)', 'sharpenEnhance(bitmap, analysis, config)')
content = content.replace('denoiseEnhance(bitmap, analysis)', 'denoiseEnhance(bitmap, analysis, config)')
content = content.replace('lowLightEnhance(bitmap, analysis)', 'lowLightEnhance(bitmap, analysis, config)')
content = content.replace('faceEnhance(bitmap, analysis)', 'faceEnhance(bitmap, analysis, config)')
content = content.replace('colorizeEnhance(bitmap, analysis)', 'colorizeEnhance(bitmap, analysis, config)')

content = content.replace('private fun autoEnhance(bitmap: Bitmap, analysis: SceneAnalysis): Bitmap {', 'private fun autoEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {')
content = content.replace('private fun upscaleEnhance(bitmap: Bitmap, analysis: SceneAnalysis): Bitmap {', 'private fun upscaleEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {')
content = content.replace('private fun sharpenEnhance(bitmap: Bitmap, analysis: SceneAnalysis): Bitmap {', 'private fun sharpenEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {')
content = content.replace('private fun denoiseEnhance(bitmap: Bitmap, analysis: SceneAnalysis): Bitmap {', 'private fun denoiseEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {')
content = content.replace('private fun lowLightEnhance(bitmap: Bitmap, analysis: SceneAnalysis): Bitmap {', 'private fun lowLightEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {')
content = content.replace('private fun faceEnhance(bitmap: Bitmap, analysis: SceneAnalysis): Bitmap {', 'private fun faceEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {')
content = content.replace('private fun colorizeEnhance(bitmap: Bitmap, analysis: SceneAnalysis): Bitmap {', 'private fun colorizeEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig): Bitmap {')

# Use config in autoEnhance
content = content.replace('val denoisedGuided = EnhancementAlgorithms.guidedFilter(mat, mat, radius = 12, epsilon = 0.02)', 'val denoisedGuided = if (config.useGuidedFilter) EnhancementAlgorithms.guidedFilter(mat, mat, radius = config.guidedFilterRadius, epsilon = 0.02) else mat.clone()')
content = content.replace('val pyramidEnhanced = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = 4, enhanceStrength = pyramidStrength)', 'val pyramidEnhanced = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = config.pyramidLevels, enhanceStrength = pyramidStrength)')
content = content.replace('val texturedMat = EnhancementAlgorithms.recoverTexture(mat, analysis.textureScore, analysis.isPortrait)', 'val texturedMat = if (config.textureRecovery) EnhancementAlgorithms.recoverTexture(mat, analysis.textureScore, analysis.isPortrait) else mat.clone()')

# loadBitmapSafe
content = content.replace('private fun loadBitmapSafe(uri: Uri): Bitmap? {', 'private fun loadBitmapSafe(uri: Uri, maxMegapixels: Int = 10): Bitmap? {')
content = content.replace('val maxPixels = 10_000_000', 'val maxPixels = maxMegapixels * 1_000_000')

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
