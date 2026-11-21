import sys

path = r'C:\ClarityBoost_AIStudio\app\src\main\java\com\clarityboost\app\data\enhancement\LocalImageEnhancer.kt'
with open(path, 'r', encoding='utf-8') as f:
    text = f.read()

target = """    suspend fun enhance(inputUri: Uri, type: EnhancementType, jobId: String): Result<File> {
        return withContext(Dispatchers.Default) {
            runCatching {
                val pipelineStartMs = System.currentTimeMillis()
                android.util.Log.i(aiLogTag, "input received uri=$inputUri jobId=$jobId type=${type.name}")
                android.util.Log.i(aiLogTag, "Enhancement started jobId=$jobId type=${type.name}")
                throttler.waitIfTooHot()
                val config = qualitySelector.selectConfig()
                val profile = deviceCapabilityManager.getProfile()
                FirebaseAnalytics.getInstance(context).logEvent("processing_quality_tier", bundleOf("tier" to config.description))

                val maxPixels = profile.imageResolutionLimit * profile.imageResolutionLimit
                val maxMegapixels = (maxPixels / 1_000_000).coerceAtLeast(4)
                val bitmap = loadBitmapSafe(inputUri, maxMegapixels) ?: throw IOException("Cannot decode image from $inputUri")
                android.util.Log.i(aiLogTag, "image decoded width=${bitmap.width} height=${bitmap.height}")
                android.util.Log.i(aiLogTag, "Input dimensions ${bitmap.width}x${bitmap.height}")

                val enhanced = productionOnDeviceAiEnhance(bitmap)

                // Save result to cache
                val outputFile = saveToCache(enhanced, jobId)
                android.util.Log.i(aiLogTag, "output generated path=${outputFile.absolutePath} width=${enhanced.width} height=${enhanced.height}")
                android.util.Log.i(aiLogTag, "Output dimensions ${enhanced.width}x${enhanced.height}")
                android.util.Log.i(aiLogTag, "Enhancement finished jobId=$jobId durationMs=${System.currentTimeMillis() - pipelineStartMs}")

                bitmap.recycle()
                enhanced.recycle()

                outputFile
            }
        }
    }

    private suspend fun productionOnDeviceAiEnhance(bitmap: Bitmap): Bitmap {
        return runProductionOnnxPipeline(bitmap.copy(Bitmap.Config.ARGB_8888, false))
    }

    private suspend fun runProductionOnnxPipeline(input: Bitmap): Bitmap {
        android.util.Log.i(aiLogTag, "Model asset preparation started")
        android.util.Log.i(aiLogTag, "GFPGAN face restoration started")
        ortFaceRestorer.initialize()
        val faceRestored = try {
            ortFaceRestorer.restoreFaces(input)
                ?: throw RuntimeException("AI inference failed. GFPGAN face restoration failed. No silent fallback permitted.")
        } finally {
            ortFaceRestorer.release()
        }
        if (faceRestored !== input) {
            input.recycle()
        }

        android.util.Log.i(aiLogTag, "Real-ESRGAN upscaling started")
        ortUpscaler.initialize()
        val upscaled = try {
            ortUpscaler.upscale(faceRestored)
                ?: throw RuntimeException("AI inference failed. Real-ESRGAN upscaler failed. No silent fallback permitted.")
        } finally {
            ortUpscaler.release()
        }
        if (upscaled !== faceRestored) {
            faceRestored.recycle()
        }
        return upscaled
    }"""

replacement = """    suspend fun enhance(
        inputUri: Uri,
        type: EnhancementType,
        jobId: String,
        onProgress: (suspend (progress: Int, stage: String) -> Unit)? = null
    ): Result<File> {
        return withContext(Dispatchers.Default) {
            runCatching {
                val pipelineStartMs = System.currentTimeMillis()
                android.util.Log.i(aiLogTag, "input received uri=$inputUri jobId=$jobId type=${type.name}")
                android.util.Log.i(aiLogTag, "Enhancement started jobId=$jobId type=${type.name}")
                onProgress?.invoke(10, "Preparing AI models...")
                throttler.waitIfTooHot()
                val config = qualitySelector.selectConfig()
                val profile = deviceCapabilityManager.getProfile()
                FirebaseAnalytics.getInstance(context).logEvent("processing_quality_tier", bundleOf("tier" to config.description))

                val decodeStartMs = System.currentTimeMillis()
                val maxPixels = profile.imageResolutionLimit * profile.imageResolutionLimit
                val maxMegapixels = (maxPixels / 1_000_000).coerceAtLeast(4)
                val bitmap = loadBitmapSafe(inputUri, maxMegapixels) ?: throw IOException("Cannot decode image from $inputUri")
                val decodeMs = System.currentTimeMillis() - decodeStartMs
                android.util.Log.i(aiLogTag, "STAGE_TIMING decodeMs=$decodeMs width=${bitmap.width} height=${bitmap.height}")
                android.util.Log.i(aiLogTag, "image decoded width=${bitmap.width} height=${bitmap.height}")
                android.util.Log.i(aiLogTag, "Input dimensions ${bitmap.width}x${bitmap.height}")

                val enhanced = productionOnDeviceAiEnhance(bitmap, onProgress)

                // Save result to cache
                onProgress?.invoke(90, "Saving enhanced photo...")
                val saveStartMs = System.currentTimeMillis()
                val outputFile = saveToCache(enhanced, jobId)
                val saveMs = System.currentTimeMillis() - saveStartMs
                val totalMs = System.currentTimeMillis() - pipelineStartMs

                android.util.Log.i(aiLogTag, "STAGE_TIMING saveMs=$saveMs totalMs=$totalMs")
                android.util.Log.i(aiLogTag, "output generated path=${outputFile.absolutePath} width=${enhanced.width} height=${enhanced.height}")
                android.util.Log.i(aiLogTag, "Output dimensions ${enhanced.width}x${enhanced.height}")
                android.util.Log.i(aiLogTag, "Enhancement finished jobId=$jobId durationMs=$totalMs")

                bitmap.recycle()
                enhanced.recycle()

                outputFile
            }
        }
    }

    private suspend fun productionOnDeviceAiEnhance(
        bitmap: Bitmap,
        onProgress: (suspend (progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        return runProductionOnnxPipeline(bitmap.copy(Bitmap.Config.ARGB_8888, false), onProgress)
    }

    private suspend fun runProductionOnnxPipeline(
        input: Bitmap,
        onProgress: (suspend (progress: Int, stage: String) -> Unit)? = null
    ): Bitmap {
        android.util.Log.i(aiLogTag, "Model asset preparation started")
        onProgress?.invoke(15, "Restoring faces...")

        val gfpganInitStartMs = System.currentTimeMillis()
        android.util.Log.i(aiLogTag, "GFPGAN face restoration started")
        ortFaceRestorer.initialize()
        val gfpganInitMs = System.currentTimeMillis() - gfpganInitStartMs

        val gfpganInferStartMs = System.currentTimeMillis()
        val faceRestored = try {
            ortFaceRestorer.restoreFaces(input) { faceIdx, totalFaces, elapsedMs ->
                kotlinx.coroutines.runBlocking {
                    val pct = 15 + (faceIdx * 25 / maxOf(totalFaces, 1))
                    onProgress?.invoke(pct, "Restoring face $faceIdx of $totalFaces...")
                }
            } ?: throw RuntimeException("AI inference failed. GFPGAN face restoration failed. No silent fallback permitted.")
        } finally {
            ortFaceRestorer.release()
        }
        val gfpganInferMs = System.currentTimeMillis() - gfpganInferStartMs
        android.util.Log.i(aiLogTag, "STAGE_TIMING gfpganInitMs=$gfpganInitMs gfpganInferMs=$gfpganInferMs")

        if (faceRestored !== input) {
            input.recycle()
        }

        onProgress?.invoke(45, "Enhancing resolution...")
        val esrganInitStartMs = System.currentTimeMillis()
        android.util.Log.i(aiLogTag, "Real-ESRGAN upscaling started")
        ortUpscaler.initialize()
        val esrganInitMs = System.currentTimeMillis() - esrganInitStartMs

        val esrganInferStartMs = System.currentTimeMillis()
        val upscaled = try {
            ortUpscaler.upscale(faceRestored) { tileIdx, totalTiles, elapsedTileMs ->
                kotlinx.coroutines.runBlocking {
                    val pct = 45 + (tileIdx * 43 / maxOf(totalTiles, 1))
                    onProgress?.invoke(pct, "Enhancing resolution (Tile $tileIdx of $totalTiles)...")
                }
            } ?: throw RuntimeException("AI inference failed. Real-ESRGAN upscaler failed. No silent fallback permitted.")
        } finally {
            ortUpscaler.release()
        }
        val esrganInferMs = System.currentTimeMillis() - esrganInferStartMs
        android.util.Log.i(aiLogTag, "STAGE_TIMING esrganInitMs=$esrganInitMs esrganInferMs=$esrganInferMs")

        if (upscaled !== faceRestored) {
            faceRestored.recycle()
        }
        return upscaled
    }"""

# Normalize CRLF
text_norm = text.replace('\r\n', '\n')
target_norm = target.replace('\r\n', '\n')
replacement_norm = replacement.replace('\r\n', '\n')

if target_norm not in text_norm:
    print("Error: Target not found in LocalImageEnhancer.kt")
    sys.exit(1)

new_text_norm = text_norm.replace(target_norm, replacement_norm, 1)
# Restore CRLF
new_text = new_text_norm.replace('\n', '\r\n')

with open(path, 'w', encoding='utf-8') as f:
    f.write(new_text)

print("Successfully replaced target in LocalImageEnhancer.kt")
