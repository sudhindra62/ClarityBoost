import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt', 'r') as f:
    content = f.read()

old_func = """    fun recoverTexture(mat: Mat, textureScore: Float, isPortrait: Boolean): Mat {
        val sigma = if (isPortrait) 1.5 else 1.2
        val blurred = Mat()
        Imgproc.GaussianBlur(mat, blurred, Size(0.0, 0.0), sigma)
        
        val highPass = Mat()
        Core.subtract(mat, blurred, highPass)
        
        val strength = when {
            isPortrait && textureScore < 0.3f -> 0.7f
            isPortrait && textureScore >= 0.3f -> 1.1f
            textureScore < 0.3f -> 1.2f
            else -> 1.4f
        }
        
        val boostedTexture = Mat()
        Core.multiply(highPass, Scalar(strength.toDouble(), strength.toDouble(), strength.toDouble()), boostedTexture)"""

new_func = """    fun recoverTexture(mat: Mat, textureScore: Float, isPortrait: Boolean, strengthOverride: Float? = null): Mat {
        val sigma = if (isPortrait) 1.5 else 1.2
        val blurred = Mat()
        Imgproc.GaussianBlur(mat, blurred, Size(0.0, 0.0), sigma)
        
        val highPass = Mat()
        Core.subtract(mat, blurred, highPass)
        
        val baseStrength = when {
            isPortrait && textureScore < 0.3f -> 0.7f
            isPortrait && textureScore >= 0.3f -> 1.1f
            textureScore < 0.3f -> 1.2f
            else -> 1.4f
        }
        val finalStrength = if (strengthOverride != null) baseStrength * strengthOverride else baseStrength
        
        val boostedTexture = Mat()
        Core.multiply(highPass, Scalar(finalStrength.toDouble(), finalStrength.toDouble(), finalStrength.toDouble()), boostedTexture)"""

if old_func in content:
    content = content.replace(old_func, new_func)
else:
    print("WARNING: Could not find old_func block in EnhancementAlgorithms.kt")

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt', 'w') as f:
    f.write(content)
