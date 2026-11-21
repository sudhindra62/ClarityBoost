import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# Replace hardcoded laplacian levels:
# 328:            temp = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = 4, enhanceStrength = 1.6f)
# 385:            temp = EnhancementAlgorithms.laplacianPyramidEnhance(mat, levels = 4, enhanceStrength = 1.2f)
content = re.sub(
    r"laplacianPyramidEnhance\(mat, levels = 4, enhanceStrength = (.*?)\)",
    r"laplacianPyramidEnhance(mat, levels = profile.laplacianLevels, enhanceStrength = profile.sharpenStrength)",
    content
)

# And for autoEnhance, wait, I already patched it. But let's check frequency separation:
content = re.sub(
    r"val layers = EnhancementAlgorithms.frequencySeparation\(mat, radius = 5\)\n\s*val highStrength = if \(analysis\.isSoft\) 1\.2f else 1\.0f\n\s*val merged = EnhancementAlgorithms\.frequencyMerge\(layers, lowStrength = 1\.0f, highStrength = highStrength\)\n\s*mat\.release\(\)\n\s*mat = merged\n\s*layers\.lowFreq\.release\(\)\n\s*layers\.highFreq\.release\(\)",
    r"if (profile.frequencySeparationEnabled) {\n                val layers = EnhancementAlgorithms.frequencySeparation(mat, radius = 5)\n                val highStrength = profile.sharpenStrength * (if (analysis.isSoft) 1.2f else 1.0f)\n                val merged = EnhancementAlgorithms.frequencyMerge(layers, lowStrength = 1.0f, highStrength = highStrength)\n                mat.release()\n                mat = merged\n                layers.lowFreq.release()\n                layers.highFreq.release()\n            }",
    content
)

# What about eye enhancement? We already patched one in autoEnhance and one in faceEnhance via the previous python script!
# Wait, let's verify if there are any other face regions left un-gated.
# Actually I already patched faceEnhance and autoEnhance eye clarity blocks in the first python script.

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)

