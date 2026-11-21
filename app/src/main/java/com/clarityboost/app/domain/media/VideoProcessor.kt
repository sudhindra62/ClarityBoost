package com.clarityboost.app.domain.media

import android.content.Context
import android.net.Uri
import com.clarityboost.app.data.enhancement.LocalVideoEnhancer
import com.clarityboost.app.data.enhancement.VideoProgress
import com.clarityboost.app.domain.model.VideoEnhancementType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

class VideoProcessor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localVideoEnhancer: LocalVideoEnhancer
) {
    suspend fun processVideo(
        inputVideoUri: String,
        type: VideoEnhancementType = VideoEnhancementType.AUTO
    ): String = withContext(Dispatchers.Default) {
        val uri = Uri.parse(inputVideoUri)
        val jobId = UUID.randomUUID().toString()
        var finalPath: String? = null
        var lastError: String? = null

        localVideoEnhancer.enhance(uri, type, jobId).collect { progress ->
            when (progress) {
                is VideoProgress.Complete -> {
                    finalPath = progress.outputFile.absolutePath
                }
                is VideoProgress.Failed -> {
                    lastError = progress.error
                }
                is VideoProgress.Processing -> {
                    // Ongoing progress
                }
            }
        }

        finalPath ?: throw IllegalStateException(lastError ?: "Video processing failed")
    }
}
