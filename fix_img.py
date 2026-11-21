import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# Fix autoEnhance calls inside other enhance methods
# because upscaleEnhance does: val autoEnhanced = autoEnhance(bitmap, analysis) -> autoEnhance(bitmap, analysis, config)

content = content.replace('val autoEnhanced = autoEnhance(bitmap, analysis)', 'val autoEnhanced = autoEnhance(bitmap, analysis, config)')

# Also TfLiteUpscaler needs config?
# The prompt says: Skip TFLite if config.useTfLite = false
# Let's see how upscaleEnhance handles TfLiteUpscaler.
