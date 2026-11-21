import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

old_code = """                val claheMat = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 2.0, tileSize = 10)
                mat.release()
                mat = claheMat
            }

            // Step 4 — Frequency Separation and Texture Enhancement"""

new_code = """                val claheMat = EnhancementAlgorithms.claheToneMap(mat, clipLimit = 2.0, tileSize = 10)
                mat.release()
                mat = claheMat
            }

            if (analysis.needsWhiteBalanceCorrection) {
                val wbMat = EnhancementAlgorithms.applyWhiteBalanceCorrection(mat, analysis.whiteBalance)
                mat.release()
                mat = wbMat
            }

            // Step 4 — Frequency Separation and Texture Enhancement"""

content = content.replace(old_code, new_code)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
