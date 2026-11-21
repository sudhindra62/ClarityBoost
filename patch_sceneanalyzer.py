import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/SceneAnalyzer.kt', 'r') as f:
    content = f.read()

# Add WhiteBalanceInfo
content = content.replace("enum class ColorProfile { NATURAL, PORTRAIT, CINEMATIC, NEUTRAL, VIVID }", 
'''enum class ColorProfile { NATURAL, PORTRAIT, CINEMATIC, NEUTRAL, VIVID }

data class WhiteBalanceInfo(
    val colorTemperature: Int,
    val isTooWarm: Boolean,
    val isTooCoол: Boolean,
    val redGain: Float,
    val greenGain: Float,
    val blueGain: Float
)''')

# Update SceneAnalysis
old_scene_analysis = """    val recommendedProfile: ColorProfile
)"""

new_scene_analysis = """    val recommendedProfile: ColorProfile,
    val skinAreaRatio: Float = 0f,
    val isSkinHeavy: Boolean = false,
    val whiteBalance: WhiteBalanceInfo = WhiteBalanceInfo(6000, false, false, 1f, 1f, 1f),
    val needsWhiteBalanceCorrection: Boolean = false
)"""
content = content.replace(old_scene_analysis, new_scene_analysis)

# Add detectSkinArea and detectWhiteBalance inside SceneAnalyzer class
new_functions = """    fun detectSkinArea(mat: Mat): Float {
        val hsv = Mat()
        Imgproc.cvtColor(mat, hsv, Imgproc.COLOR_RGB2HSV)
        val lowerSkin = org.opencv.core.Scalar(0.0, 30.0, 60.0)
        val upperSkin = org.opencv.core.Scalar(25.0, 170.0, 255.0)
        val skinMask = Mat()
        Core.inRange(hsv, lowerSkin, upperSkin, skinMask)
        
        val lowerSkin2 = org.opencv.core.Scalar(160.0, 30.0, 60.0)
        val upperSkin2 = org.opencv.core.Scalar(180.0, 170.0, 255.0)
        val skinMask2 = Mat()
        Core.inRange(hsv, lowerSkin2, upperSkin2, skinMask2)
        
        Core.add(skinMask, skinMask2, skinMask)
        val skinPixels = Core.countNonZero(skinMask)
        val totalPixels = mat.rows() * mat.cols()
        
        hsv.release()
        skinMask.release()
        skinMask2.release()
        
        return skinPixels.toFloat() / totalPixels.toFloat()
    }

    fun detectWhiteBalance(mat: Mat): WhiteBalanceInfo {
        val channels = ArrayList<Mat>()
        Core.split(mat, channels)
        val rMean = Core.mean(channels[0]).`val`[0]
        val gMean = Core.mean(channels[1]).`val`[0]
        val bMean = Core.mean(channels[2]).`val`[0]
        channels.forEach { it.release() }
        
        val grayMean = (rMean + gMean + bMean) / 3.0
        val redGain = (grayMean / rMean).toFloat().coerceIn(0.5f, 1.8f)
        val greenGain = (grayMean / gMean).toFloat().coerceIn(0.5f, 1.8f)
        val blueGain = (grayMean / bMean).toFloat().coerceIn(0.5f, 1.8f)
        
        val rbRatio = rMean / bMean
        val colorTemp = when {
            rbRatio > 1.4 -> 3200
            rbRatio > 1.15 -> 4500
            rbRatio < 0.85 -> 7500
            else -> 6000
        }
        
        return WhiteBalanceInfo(
            colorTemperature = colorTemp,
            isTooWarm = rbRatio > 1.2,
            isTooCoол = rbRatio < 0.88,
            redGain = redGain,
            greenGain = greenGain,
            blueGain = blueGain
        )
    }

    suspend fun analyze(bitmap: Bitmap): SceneAnalysis = withContext(Dispatchers.Default) {"""

content = content.replace("    suspend fun analyze(bitmap: Bitmap): SceneAnalysis = withContext(Dispatchers.Default) {", new_functions)


# Update return object in analyze
old_return = """                textureScore = textureScore,
                recommendedProfile = recommendedProfile
            )"""

new_return = """                textureScore = textureScore,
                recommendedProfile = recommendedProfile,
                skinAreaRatio = skinAreaRatio,
                isSkinHeavy = isSkinHeavy,
                whiteBalance = whiteBalance,
                needsWhiteBalanceCorrection = needsWhiteBalanceCorrection
            )"""

content = content.replace(old_return, new_return)

# Wait, we need to CALL detectSkinArea and detectWhiteBalance inside analyze
# right before returning SceneAnalysis. We can inject it right before `val recommendedProfile =`
old_profile = "            val recommendedProfile = when {"
new_profile = """            val skinAreaRatio = detectSkinArea(mat)
            val isSkinHeavy = skinAreaRatio > 0.25f
            val whiteBalance = detectWhiteBalance(mat)
            val needsWhiteBalanceCorrection = whiteBalance.isTooWarm || whiteBalance.isTooCoол

            val recommendedProfile = when {"""

content = content.replace(old_profile, new_profile)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/SceneAnalyzer.kt', 'w') as f:
    f.write(content)
