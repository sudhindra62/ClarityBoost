package com.clarityboost.app.utils

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object ShareMediaHelper {

    /**
     * Resolves the shareable Uri from the available paths without wrapping content:// URIs in java.io.File.
     * Verifies that local content:// URIs or files are actually readable before returning them.
     */
    fun resolveMediaUri(
        context: Context,
        localEnhancedPath: String?,
        enhancedFileUrl: String?
    ): Uri? {
        if (!localEnhancedPath.isNullOrBlank()) {
            if (localEnhancedPath.startsWith("content://")) {
                val uri = Uri.parse(localEnhancedPath)
                val isReadable = try {
                    context.contentResolver.openInputStream(uri)?.use { true } ?: false
                } catch (_: Throwable) {
                    false
                }
                if (isReadable) return uri
            } else if (localEnhancedPath.startsWith("file://")) {
                val file = File(Uri.parse(localEnhancedPath).path ?: "")
                if (file.exists() && file.length() > 0L) {
                    return try {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    } catch (_: Throwable) { null }
                }
            } else {
                val file = File(localEnhancedPath)
                if (file.exists() && file.length() > 0L) {
                    return try {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    } catch (_: Throwable) { null }
                }
            }
        }
        if (!enhancedFileUrl.isNullOrBlank()) {
            return Uri.parse(enhancedFileUrl)
        }
        return null
    }

    /**
     * Constructs a standard Android ACTION_SEND chooser Intent.
     * For local content:// or FileProvider URIs, sets EXTRA_STREAM with proper MIME type and ClipData.
     * For remote http(s):// URLs, sets EXTRA_TEXT with text/plain to prevent target apps from crashing
     * when attempting to open a remote URL as a local content stream.
     */
    fun createShareIntent(
        context: Context,
        localEnhancedPath: String?,
        enhancedFileUrl: String?,
        fileType: String? = null
    ): Intent? {
        val uri = resolveMediaUri(context, localEnhancedPath, enhancedFileUrl) ?: return null
        val scheme = uri.scheme?.lowercase()

        val shareIntent = if (scheme == "http" || scheme == "https") {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, uri.toString())
            }
        } else {
            val isVideo = fileType?.equals("video", ignoreCase = true) == true
            val mimeType = if (isVideo) "video/*" else "image/*"
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(context.contentResolver, "Enhanced Media", uri)
            }
        }
        return Intent.createChooser(shareIntent, "Share")
    }
}
