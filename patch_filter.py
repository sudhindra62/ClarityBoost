import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/FfmpegFilterChain.kt', 'r') as f:
    content = f.read()

# Change from object to class
old_class = "object FfmpegFilterChain {"
new_class = """import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FfmpegFilterChain @Inject constructor() {"""
content = content.replace(old_class, new_class)

# Update buildFilterChain signature
old_build_sig = "fun buildFilterChain(type: VideoEnhancementType, analysis: VideoAnalysis): String {"
new_build_sig = "fun buildFilterChain(type: VideoEnhancementType, analysis: VideoAnalysis, profile: ProcessingProfile): String {"
content = content.replace(old_build_sig, new_build_sig)

# In buildFilterChain, replace VideoEnhancementType.SHARPEN block
old_sharpen = """            VideoEnhancementType.SHARPEN ->
                "unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=1.8:chroma_amount=0.6," +
                "eq=contrast=1.15:saturation=1.2:brightness=0.02\""""

new_sharpen = """            VideoEnhancementType.SHARPEN ->
                "unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=${1.8f * profile.sharpenStrength / 1.15f}:chroma_amount=0.6," +
                "eq=contrast=1.15:saturation=1.2:brightness=0.02\""""
content = content.replace(old_sharpen, new_sharpen)

# Update temporal suffix logic
old_return = "return baseFilter + TEMPORAL_ENHANCEMENT"
new_return = """        val temporalSuffix = if (profile.useTemporalVideoFilters) {
            TEMPORAL_ENHANCEMENT
        } else {
            ""
        }
        return "$baseFilter$temporalSuffix\""""
content = content.replace(old_return, new_return)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/FfmpegFilterChain.kt', 'w') as f:
    f.write(content)

