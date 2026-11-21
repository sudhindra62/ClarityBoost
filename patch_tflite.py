import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/ai/TfLiteUpscaler.kt', 'r') as f:
    content = f.read()

# Replace import if needed
content = content.replace('com.clarityboost.app.utils.BitmapSafeLoader', 'com.clarityboost.app.utils.BitmapMemoryManager')

# Replace the upscale method memory guard
old_guard = """    fun upscale(inputBitmap: Bitmap): Bitmap {
        if (BitmapSafeLoader.getAvailableMemoryMb(context) < 150) {
            System.gc() // Explicit GC before fallback or memory guard
            val bundle = Bundle().apply {
                putString("fallback_reason", "low_memory")
            }
            analytics.logEvent("local_processing_fallback", bundle)
            return fallbackUpscale(inputBitmap)
        }"""

new_guard = """    fun upscale(inputBitmap: Bitmap): Bitmap {
        if (BitmapMemoryManager.getAvailableRamMb(context) < 150) {
            System.gc() // Explicit GC before fallback or memory guard
            analytics.logEvent("tflite_fallback_low_memory", Bundle())
            return fallbackUpscale(inputBitmap)
        }"""

content = content.replace(old_guard, new_guard)

with open('/app/applet/app/src/main/java/com/clarityboost/app/ai/TfLiteUpscaler.kt', 'w') as f:
    f.write(content)
