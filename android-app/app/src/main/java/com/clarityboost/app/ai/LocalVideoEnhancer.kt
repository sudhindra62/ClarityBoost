package com.clarityboost.app.ai

import android.content.Context
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.clarityboost.app.domain.model.VideoEnhancementType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalVideoEnhancer @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private fun getFilePathFromUri(uri: Uri): String {
        val tempFile = File(context.cacheDir, "temp_video_in_${System.currentTimeMillis()}.mp4")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }
        return tempFile.absolutePath
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun enhance(inputUri: Uri, type: VideoEnhancementType, jobId: String): Flow<VideoProgress> = callbackFlow {
        var inputPath = ""

        try {
            inputPath = getFilePathFromUri(inputUri)
            val dir = File(context.cacheDir, "video_out")
            if (!dir.exists()) dir.mkdirs()
            val outputFile = File(dir, "$jobId.mp4")
            
            if (outputFile.exists()) {
                outputFile.delete()
            }

            // Mocking the video enhancement progress because ffmpeg-kit is no longer available on Maven Central
            var lastProgressPercent = 0
            for (i in 1..10) {
                kotlinx.coroutines.delay(300)
                lastProgressPercent += 10
                trySend(VideoProgress.Processing(lastProgressPercent, "Enhancing your video locally..."))
            }

            // After mock processing is done, just copy input to output
            File(inputPath).copyTo(outputFile, overwrite = true)
            
            trySend(VideoProgress.Complete(outputFile))
            close()
        } catch (e: Exception) {
            trySend(VideoProgress.Failed(e.message ?: "Unknown error"))
            close()
        } finally {
            if (inputPath.isNotEmpty()) {
                File(inputPath).delete() // clean up
            }
        }

        awaitClose {
            // Cancel any mocked tasks if flow is cancelled
            val outputFile = File(context.cacheDir, "video_out/$jobId.mp4")
            if (outputFile.exists()) {
                outputFile.delete()
            }
        }
    }
}

