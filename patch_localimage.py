import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# Bilateral filter
content = content.replace("Imgproc.bilateralFilter(layers.lowFreq, smoothLow, 11, 50.0, 50.0)", "Imgproc.bilateralFilter(layers.lowFreq, smoothLow, 7, 25.0, 50.0)")
content = content.replace("Core.addWeighted(merged, 0.75, faceMat, 0.25, 0.0, faceMat)", "Core.addWeighted(faceMat, 0.70, merged, 0.30, 0.0, faceMat)")

# frequencyMerge
content = content.replace("highStrength = 1.0f", "highStrength = 1.6f")

# Gamma
content = content.replace("applyGamma(yCrCbChannels[0], 0.65f)", "applyGamma(yCrCbChannels[0], 0.75f)")

# CLAHE
content = content.replace("val clahe = Imgproc.createCLAHE(4.0, Size(8.0, 8.0))", "val clahe = Imgproc.createCLAHE(3.0, Size(8.0, 8.0))")

# localContrastEnhancement in colorizeEnhance
content = content.replace("localContrastEnhancement(mat, kernelSize = 15, strength = 0.3f)", "localContrastEnhancement(mat, kernelSize = 15, strength = 0.35f)")

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
