import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

old_step_4 = """            if (analysis.needsWhiteBalanceCorrection) {
                val wbMat = EnhancementAlgorithms.applyWhiteBalanceCorrection(mat, analysis.whiteBalance)
                mat.release()
                mat = wbMat
            }

            // Step 4 — Frequency Separation and Texture Enhancement"""

new_step_4 = """            if (analysis.needsWhiteBalanceCorrection) {
                val wbMat = EnhancementAlgorithms.applyWhiteBalanceCorrection(mat, analysis.whiteBalance)
                mat.release()
                mat = wbMat
            }

            // Tone mapping — recover highlights and lift shadows
            val shadowLift = if (analysis.hasShadowClipping) 0.12f else 0.06f
            val highlightRecovery = if (analysis.hasHighlightClipping) 0.18f else 0.08f
            val toneMappedMat = EnhancementAlgorithms.applyToneMapping(mat, shadowLift, highlightRecovery, contrast = 1.08f)
            mat.release()
            mat = toneMappedMat

            // Step 4 — Frequency Separation and Texture Enhancement"""

content = content.replace(old_step_4, new_step_4)


old_step_6 = """            val pyramidEnhanced = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = 4, enhanceStrength = pyramidStrength)
            mat.release()
            mat = pyramidEnhanced

            // Step 6 — Local Contrast (Micro-Contrast & Depth Perception)"""

new_step_6 = """            val pyramidEnhanced = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = 4, enhanceStrength = pyramidStrength)
            mat.release()
            mat = pyramidEnhanced

            // Explicit texture recovery — fabric, hair, skin micro-details
            val texturedMat = EnhancementAlgorithms.recoverTexture(mat, analysis.textureScore, analysis.isPortrait)
            mat.release()
            mat = texturedMat

            // Step 6 — Local Contrast (Micro-Contrast & Depth Perception)"""

content = content.replace(old_step_6, new_step_6)


with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
