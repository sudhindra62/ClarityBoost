import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# Fix the routing block
content = re.sub(
    r"autoEnhance\(bitmap, analysis, config\)",
    r"autoEnhance(bitmap, analysis, config, profile)",
    content
)
content = re.sub(
    r"upscaleEnhance\(bitmap, analysis, config\)",
    r"upscaleEnhance(bitmap, analysis, config, profile)",
    content
)
content = re.sub(
    r"sharpenEnhance\(bitmap, analysis, config\)",
    r"sharpenEnhance(bitmap, analysis, config, profile)",
    content
)
content = re.sub(
    r"denoiseEnhance\(bitmap, analysis, config\)",
    r"denoiseEnhance(bitmap, analysis, config, profile)",
    content
)
content = re.sub(
    r"lowLightEnhance\(bitmap, analysis, config\)",
    r"lowLightEnhance(bitmap, analysis, config, profile)",
    content
)
content = re.sub(
    r"faceEnhance\(bitmap, analysis, config\)",
    r"faceEnhance(bitmap, analysis, config, profile)",
    content
)
content = re.sub(
    r"colorizeEnhance\(bitmap, analysis, config\)",
    r"colorizeEnhance(bitmap, analysis, config, profile)",
    content
)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
