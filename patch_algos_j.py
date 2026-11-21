import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt', 'r') as f:
    content = f.read()

# Add import
if 'import org.opencv.core.MatOfByte' not in content:
    content = content.replace('import org.opencv.core.Mat', 'import org.opencv.core.Mat\nimport org.opencv.core.MatOfByte')

# Add functions at the end before last closing brace
new_funcs = """    fun applyToneMapping(mat: Mat, shadowLift: Float = 0.08f, highlightRecovery: Float = 0.12f, contrast: Float = 1.1f): Mat {
        val lut = MatOfByte()
        val lutData = ByteArray(256)
        for (i in 0..255) {
            val normalized = i / 255.0
            val lifted = normalized * (1.0 - shadowLift) + shadowLift
            val recovered = if (lifted > (1.0 - highlightRecovery)) {
                1.0 - (1.0 - lifted) * 0.5
            } else lifted
            val sCurve = 0.5 + (recovered - 0.5) * contrast
            lutData[i] = (sCurve.coerceIn(0.0, 1.0) * 255).toInt().toByte()
        }
        lut.fromArray(*lutData)
        
        val lab = Mat()
        Imgproc.cvtColor(mat, lab, Imgproc.COLOR_RGB2Lab)
        val channels = ArrayList<Mat>()
        Core.split(lab, channels)
        val lChannelFloat = Mat()
        channels[0].convertTo(lChannelFloat, CvType.CV_8UC1)
        
        val mappedL = Mat()
        Core.LUT(lChannelFloat, lut, mappedL)
        channels[0] = mappedL
        
        Core.merge(channels, lab)
        val result = Mat()
        Imgproc.cvtColor(lab, result, Imgproc.COLOR_Lab2RGB)
        
        lut.release()
        lab.release()
        lChannelFloat.release()
        channels.forEach { it.release() }
        return result
    }

    fun recoverTexture(mat: Mat, textureScore: Float, isPortrait: Boolean): Mat {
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
        Core.multiply(highPass, Scalar(strength.toDouble(), strength.toDouble(), strength.toDouble()), boostedTexture)
        
        val result = Mat()
        Core.add(blurred, boostedTexture, result)
        Core.normalize(result, result, 0.0, 255.0, Core.NORM_MINMAX)
        
        blurred.release()
        highPass.release()
        boostedTexture.release()
        return result
    }
}"""

pos = content.rfind("    }\n}")
if pos != -1:
    # Just replacing the final "}" of applyWhiteBalanceCorrection and the final "}" of the class
    # Actually, applyWhiteBalanceCorrection ends with "    }\n}" which is the end of the method and object.
    content = content[:pos+5] + "\n" + new_funcs
    
with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt', 'w') as f:
    f.write(content)
