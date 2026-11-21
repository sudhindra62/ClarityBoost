import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/FfmpegFilterChain.kt', 'r') as f:
    content = f.read()

old_select = """    fun selectAutoType(analysis: VideoAnalysis): VideoEnhancementType {
        return when {
            analysis.estimatedBrightness < 0.35f -> VideoEnhancementType.BRIGHT
            analysis.estimatedNoise > 0.4f -> VideoEnhancementType.DENOISE
            analysis.isPortrait -> VideoEnhancementType.SMOOTH
            else -> VideoEnhancementType.SHARPEN
        }
    }"""

new_select = """    companion object {
        fun selectAutoType(analysis: VideoAnalysis): VideoEnhancementType {
            return when {
                analysis.estimatedBrightness < 0.35f -> VideoEnhancementType.BRIGHT
                analysis.estimatedNoise > 0.4f -> VideoEnhancementType.DENOISE
                analysis.isPortrait -> VideoEnhancementType.SMOOTH
                else -> VideoEnhancementType.SHARPEN
            }
        }
    }"""

content = content.replace(old_select, new_select)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/FfmpegFilterChain.kt', 'w') as f:
    f.write(content)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'r') as f:
    content = f.read()

content = content.replace("ffmpegFilterChain.selectAutoType", "FfmpegFilterChain.selectAutoType")

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/LocalVideoEnhancer.kt', 'w') as f:
    f.write(content)
