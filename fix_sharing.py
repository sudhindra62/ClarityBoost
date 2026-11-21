import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'r') as f:
    content = f.read()

# Replace shareImage
old_share_image = '''    fun shareImage(uri: Uri, context: Context, isVideo: Boolean) {
        if (isVideo) {
            shareManager.shareVideo(uri, context)
            return
        }
        val isPremium = adManager.isPremiumUser.value
        if (isPremium) {
            shareManager.shareImage(uri, context)
        } else {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val originalBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                        android.graphics.ImageDecoder.decodeBitmap(source)
                    } else {
                        android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    val watermarkedBitmap = watermarkManager.addWatermark(originalBitmap)
                    val outputDir = java.io.File(context.cacheDir, "share_watermarks")
                    outputDir.mkdirs()
                    val tempFile = java.io.File.createTempFile("share_", ".jpg", outputDir)
                    java.io.FileOutputStream(tempFile).use { out ->
                        watermarkedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    val tempUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", tempFile)
                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareManager.shareImage(tempUri, context)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareManager.shareImage(uri, context) // fallback
                    }
                }
            }
        }
    }

    fun shareToWhatsApp(uri: Uri, context: Context) {
        shareManager.shareToWhatsApp(uri, context)
    }

    fun shareToInstagram(uri: Uri, context: Context) {
        shareManager.shareToInstagram(uri, context)
    }'''

new_share_image = '''    private fun processShareWithWatermark(uri: Uri, context: Context, isVideo: Boolean, shareAction: (Uri) -> Unit) {
        if (isVideo) {
            shareAction(uri)
            return
        }
        val isPremium = adManager.isPremiumUser.value
        if (isPremium) {
            shareAction(uri)
        } else {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val originalBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                        android.graphics.ImageDecoder.decodeBitmap(source)
                    } else {
                        android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    val watermarkedBitmap = watermarkManager.addWatermark(originalBitmap)
                    val outputDir = java.io.File(context.cacheDir, "share_watermarks")
                    outputDir.mkdirs()
                    val tempFile = java.io.File.createTempFile("share_", ".jpg", outputDir)
                    java.io.FileOutputStream(tempFile).use { out ->
                        watermarkedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    val tempUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", tempFile)
                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(tempUri)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(uri) // fallback
                    }
                }
            }
        }
    }

    fun shareImage(uri: Uri, context: Context, isVideo: Boolean) {
        processShareWithWatermark(uri, context, isVideo) { finalUri ->
            if (isVideo) {
                shareManager.shareVideo(finalUri, context)
            } else {
                shareManager.shareImage(finalUri, context)
            }
        }
    }

    fun shareToWhatsApp(uri: Uri, context: Context) {
        processShareWithWatermark(uri, context, false) { finalUri ->
            shareManager.shareToWhatsApp(finalUri, context)
        }
    }

    fun shareToInstagram(uri: Uri, context: Context) {
        processShareWithWatermark(uri, context, false) { finalUri ->
            shareManager.shareToInstagram(finalUri, context)
        }
    }'''

content = content.replace(old_share_image, new_share_image)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'w') as f:
    f.write(content)
