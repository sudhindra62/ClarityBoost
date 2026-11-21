package com.clarityboost.app.domain.manager

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.clarityboost.app.domain.model.VideoValidationResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoLimitChecker @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun validateVideo(uri: Uri, isPremium: Boolean): VideoValidationResult {
        // Check size
        var sizeMb = 0
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst() && sizeIndex != -1) {
                val sizeBytes = cursor.getLong(sizeIndex)
                sizeMb = (sizeBytes / (1024 * 1024)).toInt()
            }
        }
        
        if (sizeMb > 200) {
            return VideoValidationResult.TooLarge(sizeMb)
        }

        // Check duration
        val retriever = MediaMetadataRetriever()
        var durationSec = 0
        var width = 0
        var height = 0
        try {
            retriever.setDataSource(context, uri)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durationSec = ((durationStr?.toLongOrNull() ?: 0L) / 1000).toInt()
            
            val widthStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val heightStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            width = widthStr?.toIntOrNull() ?: 0
            height = heightStr?.toIntOrNull() ?: 0
        } catch (e: Exception) {
            // failed to read
        } finally {
            retriever.release()
        }

        val maxAllowed = if (isPremium) 20 else 10
        if (durationSec > maxAllowed) {
            return VideoValidationResult.TooLong(durationSec)
        }
        
        val resLabel = if (width > 0 && height > 0) "${width}x${height}" else "Unknown"

        return VideoValidationResult.Valid(durationSec, resLabel)
    }
}
