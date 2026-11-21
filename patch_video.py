import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'r') as f:
    content = f.read()

# add imports
content = content.replace('import android.net.Uri', 'import android.net.Uri\nimport android.media.MediaCodecList\nimport android.media.MediaFormat')

old_build = """    private fun buildFfmpegCommand(
        input: String, output: String, filterChain: String, useSoftware: Boolean = false
    ): String {
        val encoder = if (useSoftware) "-c:v mpeg4 -q:v 3" else "-c:v h264_mediacodec -b:v 4M"
        return "-y -i $input -vf $filterChain $encoder -c:a copy -movflags +faststart $output"
    }"""

new_build = """    private fun isH264MediaCodecSupported(): Boolean {
        return try {
            val format = MediaFormat.createVideoFormat("video/avc", 1920, 1080)
            val encoder = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
            encoder != null
        } catch (e: Exception) {
            false
        }
    }

    private fun buildFfmpegCommand(
        input: String, output: String, filterChain: String, useSoftware: Boolean = false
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
        return "-y -i $input -vf $filterChain $encoder -c:a copy -movflags +faststart $output"
    }"""

content = content.replace(old_build, new_build)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'w') as f:
    f.write(content)
