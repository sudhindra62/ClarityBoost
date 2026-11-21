package com.clarityboost.app.data.enhancement

import android.content.Context
import android.net.Uri
import android.media.MediaCodecList
import android.media.MediaFormat
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.clarityboost.app.domain.model.VideoEnhancementType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalVideoEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoSceneAnalyzer: VideoSceneAnalyzer,
    private val ffmpegFilterChain: FfmpegFilterChain,
    private val deviceCapabilityManager: DeviceCapabilityManager
) {
    suspend fun enhance(
        inputUri: Uri,
        type: VideoEnhancementType,
        jobId: String,
        isPremium: Boolean = false,
        threads: Int = 4
    ): Flow<VideoProgress> = channelFlow {
        withContext(Dispatchers.IO) {
            val profile = deviceCapabilityManager.getProfile()
            
            // Step 1: Validate
            val analysis = videoSceneAnalyzer.analyzeVideo(inputUri)
            
            val maxDuration = if (isPremium) 20_000L else 10_000L
            if (analysis.durationMs > maxDuration) {
                send(VideoProgress.Failed("Video too long. Max ${maxDuration / 1000}s for your plan."))
                return@withContext
            }

            // Step 2: Copy Uri to temp file (FFmpeg needs file path)
            val inputFile = copyUriToTempFile(inputUri, jobId)
            val outputFile = File(context.cacheDir, "video_out/${jobId}.mp4")
            outputFile.parentFile?.mkdirs()

            val maxResolution = profile.maxVideoResolution
            val threadCount = if (profile.useParallelProcessing) profile.maxThreads else 2

            // Step 3: Build scale filter for maxResolution
            val scaleFilter = when {
                analysis.width > maxResolution || analysis.height > maxResolution ->
                    "scale='min($maxResolution,iw)':'min($maxResolution,ih)':force_original_aspect_ratio=decrease,"
                else -> ""
            }

            // Step 4: Build complete filter
            val actualType = if (type == VideoEnhancementType.AUTO)
                FfmpegFilterChain.selectAutoType(analysis) else type
                
            if (actualType == VideoEnhancementType.STABILIZE) {
                send(VideoProgress.Processing(10, "Stabilizing video..."))
                val result = enhanceWithStabilization(inputFile, outputFile, jobId, analysis, threadCount)
                trySend(result)
                return@withContext
            }
                
            val baseFilterChain = ffmpegFilterChain.buildFilterChain(actualType, analysis, profile)
            val fullFilter = "$scaleFilter${baseFilterChain}"

            // Step 5: Build FFmpeg command
            val totalMs = analysis.durationMs.toFloat()
            val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, fullFilter, threads = threadCount)

            // Step 6: Execute with progress
            send(VideoProgress.Processing(0, "Starting enhancement..."))
            var lastProgress = 0
            
            val session = FFmpegKit.executeAsync(
                command,
                { session ->
                    if (ReturnCode.isSuccess(session.returnCode)) {
                        trySend(VideoProgress.Complete(outputFile))
                    } else {
                        // Try software fallback
                        trySend(VideoProgress.Processing(90, "Retrying with software encoder..."))
                        val fallbackCmd = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, fullFilter, useSoftware=true, threads = threadCount)
                        val fallbackSession = FFmpegKit.execute(fallbackCmd)
                        if (ReturnCode.isSuccess(fallbackSession.returnCode)) {
                            trySend(VideoProgress.Complete(outputFile))
                        } else {
                            trySend(VideoProgress.Failed("Enhancement failed on this device"))
                        }
                    }
                },
                null,
                { stats ->
                    val progress = ((stats.time / totalMs) * 100).toInt().coerceIn(0, 95)
                    if (progress > lastProgress) {
                        lastProgress = progress
                        trySend(VideoProgress.Processing(progress, "Enhancing video... $progress%"))
                    }
                }
            )

            awaitClose { FFmpegKit.cancel(session.sessionId) }
        }
    }

    private fun isH264MediaCodecSupported(): Boolean {
        return try {
            val format = MediaFormat.createVideoFormat("video/avc", 1920, 1080)
            val encoder = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
            encoder != null
        } catch (e: Exception) {
            false
        }
    }

    private fun buildFfmpegCommand(
        input: String, output: String, filterChain: String, useSoftware: Boolean = false, threads: Int = 4
    ): String {
        val useMpeg4 = useSoftware || !isH264MediaCodecSupported()
        if (useMpeg4 && !useSoftware) {
            com.google.firebase.analytics.FirebaseAnalytics.getInstance(context)
                .logEvent("FfmpegEncoderFallback", android.os.Bundle().apply {
                    putString("from", "h264_mediacodec")
                    putString("to", "mpeg4")
                })
        }
        val encoder = if (useMpeg4) "-c:v mpeg4 -q:v 3" else "-c:v h264_mediacodec -b:v 4M"
        return "-y -i $input -threads $threads -vf $filterChain $encoder -c:a copy -movflags +faststart $output"
    }

    private fun copyUriToTempFile(uri: Uri, jobId: String): File {
        val dir = File(context.cacheDir, "video_in")
        if (!dir.exists()) dir.mkdirs()
        
        val tempFile = File(dir, "${jobId}_input.mp4")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }
        return tempFile
    }

    private fun enhanceWithStabilization(inputFile: File, outputFile: File, jobId: String, analysis: VideoAnalysis, threads: Int): VideoProgress {
        val transformsFile = File(context.cacheDir, "vidstab_${jobId}.trf")
        val detectCmd = "-y -i ${inputFile.absolutePath} -vf vidstabdetect=shakiness=5:accuracy=9:result=${transformsFile.absolutePath} -f null -"
        val detectSession = FFmpegKit.execute(detectCmd)
        
        if (!ReturnCode.isSuccess(detectSession.returnCode)) {
            val filterChain = ffmpegFilterChain.buildFilterChain(VideoEnhancementType.SHARPEN, analysis, deviceCapabilityManager.getProfile())
            val command = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, filterChain, threads = threads)
            val session = FFmpegKit.execute(command)
            return if (ReturnCode.isSuccess(session.returnCode)) VideoProgress.Complete(outputFile) else VideoProgress.Failed("Fallback failed")
        }
        
        val stabilizeFilter = "vidstabtransform=smoothing=10:crop=black:input=${transformsFile.absolutePath}," +
            "unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=1.0," +
            "eq=contrast=1.1:saturation=1.1," +
            "deflicker=size=3:mode=am"
            
        val stabilizeCmd = buildFfmpegCommand(inputFile.absolutePath, outputFile.absolutePath, stabilizeFilter, threads = threads)
        val stabilizeSession = FFmpegKit.execute(stabilizeCmd)
        transformsFile.delete()
        
        return if (ReturnCode.isSuccess(stabilizeSession.returnCode))
            VideoProgress.Complete(outputFile)
        else
            VideoProgress.Failed("Stabilization failed")
    }
}
