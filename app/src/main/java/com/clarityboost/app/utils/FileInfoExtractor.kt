package com.clarityboost.app.utils

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.clarityboost.app.domain.model.FileInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileInfoExtractor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun getFileInfo(uri: Uri): FileInfo {
        var fileName = "unknown"
        var fileSizeBytes = 0L
        var mimeType = "application/octet-stream"
        
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIndex != -1) fileName = cursor.getString(nameIndex)
                if (sizeIndex != -1) fileSizeBytes = cursor.getLong(sizeIndex)
            }
        }
        
        mimeType = context.contentResolver.getType(uri) ?: mimeType
        val isVideo = mimeType.startsWith("video/")
        val isImage = mimeType.startsWith("image/")
        
        val fileExtension = fileName.substringAfterLast('.', "")
            .ifEmpty {
                when (mimeType) {
                    "image/jpeg" -> "jpg"
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    "video/mp4" -> "mp4"
                    "video/quicktime" -> "mov"
                    else -> ""
                }
            }
            
        var width: Int? = null
        var height: Int? = null
        var durationSeconds: Int? = null
        var videoBitrate: Int? = null

        if (isImage) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                try {
                    val exif = android.media.ExifInterface(stream)
                    var w = exif.getAttributeInt(android.media.ExifInterface.TAG_IMAGE_WIDTH, 0)
                    var h = exif.getAttributeInt(android.media.ExifInterface.TAG_IMAGE_LENGTH, 0)
                    val orientation = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
                    
                    if (orientation == android.media.ExifInterface.ORIENTATION_ROTATE_90 || orientation == android.media.ExifInterface.ORIENTATION_ROTATE_270) {
                        val temp = w
                        w = h
                        h = temp
                    }
                    
                    if (w > 0 && h > 0) {
                        width = w
                        height = h
                    }
                } catch (e: Exception) {
                    // Ignore ExifInterface exceptions
                }
            }
            
            // Fallback to BitmapFactory if EXIF didn't have dimensions
            if (width == null || height == null) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, options)
                    width = options.outWidth.takeIf { it > 0 }
                    height = options.outHeight.takeIf { it > 0 }
                }
            }
        } else if (isVideo) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt()
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt()
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt()
                
                if (rotation == 90 || rotation == 270) {
                    val temp = width
                    width = height
                    height = temp
                }
                
                durationSeconds = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()?.div(1000)?.toInt()
                videoBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toInt()
            } catch (e: Exception) {
                // Ignore
            } finally {
                retriever.release()
            }
        }

        return FileInfo(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            mimeType = mimeType,
            width = width,
            height = height,
            durationSeconds = durationSeconds,
            videoBitrate = videoBitrate,
            fileExtension = fileExtension,
            isVideo = isVideo
        )
    }
}
