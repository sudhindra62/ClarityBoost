import sys

# Fix LocalImageEnhancer
with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()
content = content.replace('    private val sceneAnalyzer: SceneAnalyzer,\n    private val algorithms: EnhancementAlgorithms,\n    private val tfLiteUpscaler: TfLiteUpscaler', '    private val sceneAnalyzer: SceneAnalyzer,\n    private val tfLiteUpscaler: TfLiteUpscaler')
with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)


# Fix LocalProcessingPipeline
with open('/app/applet/app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt', 'r') as f:
    content = f.read()
content = content.replace('    private val creditManager: CreditManager,\n    private val context: Context\n) {', '    private val creditManager: CreditManager,\n    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context\n) {')
with open('/app/applet/app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt', 'w') as f:
    f.write(content)

