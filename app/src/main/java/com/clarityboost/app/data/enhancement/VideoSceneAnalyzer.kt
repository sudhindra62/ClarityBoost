package com.clarityboost.app.data.enhancement

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.clarityboost.app.domain.model.VideoEnhancementType
import dagger.hilt.android.qualifiers.ApplicationContext
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.imgproc.Imgproc
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoSceneAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun analyzeVideo(uri: Uri): VideoAnalysis {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)

        val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val durationMs = durationStr?.toLongOrNull() ?: 0L

        var width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        var height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0

        // Swap width and height if rotated by 90 or 270 degrees
        if (rotation == 90 || rotation == 270) {
            val temp = width
            width = height
            height = temp
        }

        // fps isn't reliably provided by MediaMetadataRetriever, we can default or estimate
        // In API 23+ we might have capture frame rate, but it's not universally available
        val fps = 30f 

        val isPortrait = height > width

        // Analyze 3 frames
        var totalBrightness = 0f
        var totalNoise = 0f
        var validFrames = 0

        val times = listOf(durationMs * 1000 / 4, durationMs * 1000 / 2, durationMs * 1000 * 3 / 4)

        for (timeUs in times) {
            try {
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                if (frame != null) {
                    val mat = Mat()
                    Utils.bitmapToMat(frame, mat)
                    val gray = Mat()
                    Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGB2GRAY)

                    // Brightness
                    val mean = Core.mean(gray).`val`[0]
                    totalBrightness += (mean / 255.0).toFloat()

                    // Noise (Laplacian variance as simple proxy, or standard deviation)
                    val meanObj = MatOfDouble()
                    val stdObj = MatOfDouble()
                    Core.meanStdDev(gray, meanObj, stdObj)
                    val stdDev = stdObj.toArray()[0]
                    // high stdDev often means contrast/details, but in flat areas it means noise
                    // To keep it simple based on instructions:
                    totalNoise += (1.0f / (stdDev + 1.0)).toFloat() 

                    meanObj.release()
                    stdObj.release()
                    gray.release()
                    mat.release()
                    frame.recycle()
                    validFrames++
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        retriever.release()

        val avgBrightness = if (validFrames > 0) totalBrightness / validFrames else 0.5f
        val avgNoise = if (validFrames > 0) totalNoise / validFrames else 0.1f

        val tempAnalysis = VideoAnalysis(
            durationMs = durationMs,
            width = width,
            height = height,
            fps = fps,
            estimatedBrightness = avgBrightness,
            estimatedNoise = avgNoise,
            isPortrait = isPortrait
        )

        val recommendedType = FfmpegFilterChain.selectAutoType(tempAnalysis)

        return tempAnalysis.copy(recommendedType = recommendedType)
    }
}
