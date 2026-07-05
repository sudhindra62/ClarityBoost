package com.clarityboost.app.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.widget.Toast
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ShareManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val watermarkManager: WatermarkManager
) {
    fun shareImage(uri: Uri, context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Image"))
    }

    fun shareVideo(uri: Uri, context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Video"))
    }

    fun shareToWhatsApp(uri: Uri, context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*" // Adjusted dynamically based on type handling if needed
            putExtra(Intent.EXTRA_STREAM, uri)
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "WhatsApp not installed", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareToInstagram(uri: Uri, context: Context) {
        val intent = Intent("com.instagram.share.ADD_TO_STORY").apply {
            setDataAndType(uri, "image/*")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Instagram not installed", Toast.LENGTH_SHORT).show()
        }
    }

    fun copyLinkToClipboard(downloadUrl: String, context: Context) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Download Link", downloadUrl)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Link copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun createBrandedShareCard(beforeBitmap: Bitmap, afterBitmap: Bitmap, isPremium: Boolean): File {
        val width = beforeBitmap.width + afterBitmap.width
        val height = maxOf(beforeBitmap.height, afterBitmap.height)
        
        var combinedBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(combinedBitmap)
        
        canvas.drawBitmap(beforeBitmap, 0f, 0f, null)
        canvas.drawBitmap(afterBitmap, beforeBitmap.width.toFloat(), 0f, null)
        
        if (!isPremium) {
            combinedBitmap = watermarkManager.addWatermark(combinedBitmap)
        }
        
        val outputDir = File(this.context.cacheDir, "share_cards")
        outputDir.mkdirs()
        val outputFile = File.createTempFile("share_", ".jpg", outputDir)
        
        FileOutputStream(outputFile).use { out ->
            combinedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        
        return outputFile
    }
}
