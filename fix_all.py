import re

# Fix NavGraph.kt
with open('/app/applet/app/src/main/java/com/clarityboost/app/navigation/NavGraph.kt', 'r') as f:
    nav_content = f.read()

nav_content = nav_content.replace('com.clarityboost.app.presentation.screens.settings.NotificationSettingsScreen', 'com.clarityboost.app.presentation.settings.NotificationSettingsScreen')

with open('/app/applet/app/src/main/java/com/clarityboost/app/navigation/NavGraph.kt', 'w') as f:
    f.write(nav_content)

# Fix ProcessingProgressScreen.kt
with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    prog_content = f.read()

old_prog_if = '''        if (workInfo?.state == WorkInfo.State.FAILED) {
            val errorMsg = workInfo.outputData.getString("error") ?: "Unknown error"'''

new_prog_if = '''        val currentWorkInfo = workInfo
        if (currentWorkInfo?.state == WorkInfo.State.FAILED) {
            val errorMsg = currentWorkInfo.outputData.getString("error") ?: "Unknown error"'''

prog_content = prog_content.replace(old_prog_if, new_prog_if)

old_prog_else = '''                                val progress = workInfo?.progress?.getInt("progress", 0) ?: 0
                val stage = workInfo?.progress?.getString("stage") ?: "Analyzing scene..."'''

new_prog_else = '''                                val progress = currentWorkInfo?.progress?.getInt("progress", 0) ?: 0
                val stage = currentWorkInfo?.progress?.getString("stage") ?: "Analyzing scene..."'''

prog_content = prog_content.replace(old_prog_else, new_prog_else)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(prog_content)

# Fix ResultViewModel.kt
with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'r') as f:
    vm_content = f.read()

old_vm_share = '''    private fun processShareWithWatermark(uri: Uri, context: Context, isVideo: Boolean, shareAction: (Uri) -> Unit) {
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
    }'''

new_vm_share = '''    private fun processShareWithWatermark(uri: Uri, context: Context, isVideo: Boolean, shareAction: (Uri) -> Unit) {
        if (isVideo) {
            shareAction(uri)
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val isPremium = kotlinx.coroutines.flow.first(adManager.isPremiumUser)
            if (isPremium) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    shareAction(uri)
                }
            } else {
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
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(tempUri)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        shareAction(uri) // fallback
                    }
                }
            }
        }
    }'''

vm_content = vm_content.replace(old_vm_share, new_vm_share)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'w') as f:
    f.write(vm_content)
