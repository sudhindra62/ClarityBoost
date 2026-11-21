import re

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "r") as f:
    content = f.read()

bad = """    private fun faceEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        val autoEnhanced = autoEnhance(bitmap, analysis, config, profile)
        var mat = Mat()
        val resultBitmap = Bitmap.createBitmap(autoEnhanced.width, autoEnhanced.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(autoEnhanced, mat)
            if (mat.channels() == 4) Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            for (faceRect in analysis.faceRegions) {
                val clampedLeft = faceRect.left.coerceIn(0, mat.cols() - 1)
                val clampedTop = faceRect.top.coerceIn(0, mat.rows() - 1)
                val clampedWidth = faceRect.width().coerceIn(1, mat.cols() - clampedLeft)
                val clampedHeight = faceRect.height().coerceIn(1, mat.rows() - clampedTop)

                if (clampedWidth > 10 && clampedHeight > 10) {
                    val rect = org.opencv.core.Rect(clampedLeft, clampedTop, clampedWidth, clampedHeight)
                    val faceMat = mat.submat(rect)

                    // Frequency separation on face region
                    val layers = EnhancementAlgorithms.frequencySeparate(faceMat, blurRadius = 9)
                    val enhancedFace = EnhancementAlgorithms.frequencyMerge(layers, lowStrength = 1.0f, highStrength = 1.4f)
                    
                    val smoothedFace = Mat()
                    Imgproc.bilateralFilter(enhancedFace, smoothedFace, 11, 50.0, 50.0)
                    
                    Core.addWeighted(smoothedFace, 0.75, enhancedFace, 0.25, 0.0, faceMat)
                    
                    layers.lowFreq.release()
                    layers.highFreq.release()
                    enhancedFace.release()
                    smoothedFace.release()

                    // Eye region enhancement
                    val eyeTop = (rect.height * 0.15).toInt()
                    val eyeBottom = (rect.height * 0.50).toInt()
                    val eyeLeft = (rect.width * 0.05).toInt()
                    val eyeRight = rect.width - (rect.width * 0.05).toInt()

                    if (eyeTop < eyeBottom && eyeLeft < eyeRight) {
                        val eyeRect = org.opencv.core.Rect(eyeLeft, eyeTop, eyeRight - eyeLeft, eyeBottom - eyeTop)
                        val eyeMat = faceMat.submat(eyeRect)

                        val sharpenedEyes = Mat()
                        val blurredEyes = Mat()
                        Imgproc.GaussianBlur(eyeMat, blurredEyes, org.opencv.core.Size(0.0, 0.0), 1.0)
                        val diffEyes = Mat()
                        Core.subtract(eyeMat, blurredEyes, diffEyes)
                        Core.addWeighted(eyeMat, 1.0, diffEyes, 1.5, 0.0, sharpenedEyes)

                        sharpenedEyes.copyTo(eyeMat)

                        sharpenedEyes.release()
                        blurredEyes.release()
                        diffEyes.release()
                        eyeMat.release()
                    }
                    faceMat.release()
                }
            }
            Utils.matToBitmap(mat, resultBitmap)
        } finally {
            mat.release()
            autoEnhanced.recycle()
        }

        return resultBitmap
    }"""

good = """    private fun faceEnhance(bitmap: Bitmap, analysis: SceneAnalysis, config: EnhancementQualitySelector.ProcessingConfig, profile: ProcessingProfile): Bitmap {
        val autoEnhanced = autoEnhance(bitmap, analysis, config, profile)
        
        // Use Coroutine to bridge the suspend function if necessary, but this is a suspend context anyway.
        // Wait, LocalImageEnhancer's enhance is a suspend function, but faceEnhance is NOT suspend.
        // Let's use runBlocking or update OrtFaceRestorer to just not be suspend (since it's called inside withContext(Dispatchers.Default))
        val restored = kotlinx.coroutines.runBlocking {
            ortFaceRestorer.restoreFaces(autoEnhanced)
        }
        
        if (restored != null && restored != autoEnhanced) {
            autoEnhanced.recycle()
            return restored
        }
        
        android.util.Log.e("LocalImageEnhancer", "AI Face Restoration: FAILED - Falling back to OpenCV Math Filters")
        var mat = Mat()
        val resultBitmap = Bitmap.createBitmap(autoEnhanced.width, autoEnhanced.height, Bitmap.Config.ARGB_8888)

        try {
            Utils.bitmapToMat(autoEnhanced, mat)
            if (mat.channels() == 4) Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2RGB)

            for (faceRect in analysis.faceRegions) {
                val clampedLeft = faceRect.left.coerceIn(0, mat.cols() - 1)
                val clampedTop = faceRect.top.coerceIn(0, mat.rows() - 1)
                val clampedWidth = faceRect.width().coerceIn(1, mat.cols() - clampedLeft)
                val clampedHeight = faceRect.height().coerceIn(1, mat.rows() - clampedTop)

                if (clampedWidth > 10 && clampedHeight > 10) {
                    val rect = org.opencv.core.Rect(clampedLeft, clampedTop, clampedWidth, clampedHeight)
                    val faceMat = mat.submat(rect)

                    // Frequency separation on face region
                    val layers = EnhancementAlgorithms.frequencySeparate(faceMat, blurRadius = 9)
                    val enhancedFace = EnhancementAlgorithms.frequencyMerge(layers, lowStrength = 1.0f, highStrength = 1.4f)
                    
                    val smoothedFace = Mat()
                    Imgproc.bilateralFilter(enhancedFace, smoothedFace, 11, 50.0, 50.0)
                    
                    Core.addWeighted(smoothedFace, 0.75, enhancedFace, 0.25, 0.0, faceMat)
                    
                    layers.lowFreq.release()
                    layers.highFreq.release()
                    enhancedFace.release()
                    smoothedFace.release()

                    // Eye region enhancement
                    val eyeTop = (rect.height * 0.15).toInt()
                    val eyeBottom = (rect.height * 0.50).toInt()
                    val eyeLeft = (rect.width * 0.05).toInt()
                    val eyeRight = rect.width - (rect.width * 0.05).toInt()

                    if (eyeTop < eyeBottom && eyeLeft < eyeRight) {
                        val eyeRect = org.opencv.core.Rect(eyeLeft, eyeTop, eyeRight - eyeLeft, eyeBottom - eyeTop)
                        val eyeMat = faceMat.submat(eyeRect)

                        val sharpenedEyes = Mat()
                        val blurredEyes = Mat()
                        Imgproc.GaussianBlur(eyeMat, blurredEyes, org.opencv.core.Size(0.0, 0.0), 1.0)
                        val diffEyes = Mat()
                        Core.subtract(eyeMat, blurredEyes, diffEyes)
                        Core.addWeighted(eyeMat, 1.0, diffEyes, 1.5, 0.0, sharpenedEyes)

                        sharpenedEyes.copyTo(eyeMat)

                        sharpenedEyes.release()
                        blurredEyes.release()
                        diffEyes.release()
                        eyeMat.release()
                    }
                    faceMat.release()
                }
            }
            Utils.matToBitmap(mat, resultBitmap)
        } finally {
            mat.release()
            autoEnhanced.recycle()
        }

        return resultBitmap
    }"""

content = content.replace(bad, good)

with open("app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt", "w") as f:
    f.write(content)

