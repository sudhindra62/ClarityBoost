import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'r') as f:
    content = f.read()

# Replace loadBitmapSafe
old_func = """    private fun loadBitmapSafe(uri: Uri): Bitmap? {
        return try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Ignore SecurityException if URI is transient or non-persistable
            }
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }

            // Cap at 10 megapixels to avoid out-of-memory on large mobile camera files
            val maxPixels = 10_000_000
            var sampleSize = 1
            while ((options.outWidth / sampleSize) * (options.outHeight / sampleSize) > maxPixels) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOptions)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }"""

new_func = """    private fun loadBitmapSafe(uri: Uri): Bitmap? {
        val availableRam = com.clarityboost.app.utils.BitmapMemoryManager.getAvailableRamMb(context)
        com.google.firebase.analytics.FirebaseAnalytics.getInstance(context)
            .logEvent("local_processing", android.os.Bundle().apply {
                putLong("local_processing_ram_mb", availableRam)
            })
            
        val maxMp = if (com.clarityboost.app.utils.BitmapMemoryManager.isLowMemory(context)) 6 else 10
        return com.clarityboost.app.utils.BitmapMemoryManager.safeLoad(uri, context, maxMp)
    }"""

content = content.replace(old_func, new_func)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt', 'w') as f:
    f.write(content)
