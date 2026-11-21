package com.clarityboost.app.data.enhancement

import com.clarityboost.app.domain.model.VideoEnhancementType

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FfmpegFilterChain @Inject constructor() {

    // Temporal enhancement suffix — appended to EVERY video filter chain
    private val TEMPORAL_ENHANCEMENT = ",deflicker=size=3:mode=am"

    companion object {
        fun selectAutoType(analysis: VideoAnalysis): VideoEnhancementType {
            return when {
                analysis.estimatedBrightness < 0.35f -> VideoEnhancementType.BRIGHT
                analysis.estimatedNoise > 0.4f -> VideoEnhancementType.DENOISE
                analysis.isPortrait -> VideoEnhancementType.SMOOTH
                else -> VideoEnhancementType.SHARPEN
            }
        }
    }

    private fun buildAutoFilter(analysis: VideoAnalysis): String {
        return buildString {
            // Temporal denoising first (hqdn3d luma_tmp controls temporal consistency)
            if (analysis.estimatedNoise > 0.35f) {
                append("hqdn3d=luma_spatial=2.5:chroma_spatial=2:luma_tmp=5:chroma_tmp=4,")
            } else {
                // Even for clean video: slight temporal smoothing prevents encoding artifacts
                append("hqdn3d=luma_spatial=0.5:chroma_spatial=0.5:luma_tmp=2:chroma_tmp=2,")
            }
            // Brightness/exposure correction
            if (analysis.estimatedBrightness < 0.35f) {
                append("eq=brightness=0.08:contrast=1.1:gamma=1.0:saturation=1.1,")
            }
            // Core sharpening
            append("unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=1.2:chroma_amount=0.4,")
            // Color correction
            append("eq=contrast=1.08:saturation=1.12,")
            // Curves for tonal balance (natural S-curve)
            append("curves=master='0/0 0.08/0.05 0.5/0.52 0.9/0.92 1/1',")
            // Portrait smoothing
            if (analysis.isPortrait) {
                append("smartblur=lr=0.8:ls=-0.5:lt=-2.5:cr=0.5:cs=-0.2:ct=-1.5,")
            }
            // Always end with deflicker for temporal consistency
            // Remove trailing comma and add deflicker
        }.trimEnd(',') + TEMPORAL_ENHANCEMENT
    }

    fun buildFilterChain(type: VideoEnhancementType, analysis: VideoAnalysis, profile: ProcessingProfile): String {
        val baseFilter = when (type) {
            VideoEnhancementType.SHARPEN ->
                "unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=${1.8f * profile.sharpenStrength / 1.15f}:chroma_amount=0.6," +
                "eq=contrast=1.15:saturation=1.2:brightness=0.02"
            VideoEnhancementType.DENOISE ->
                "hqdn3d=luma_spatial=4:chroma_spatial=3:luma_tmp=6:chroma_tmp=4.5," +
                "unsharp=luma_msize_x=3:luma_msize_y=3:luma_amount=0.6," +
                "eq=contrast=1.05:saturation=1.05"
            VideoEnhancementType.BRIGHT ->
                "eq=brightness=0.1:contrast=1.2:gamma=0.95:saturation=1.15," +
                "unsharp=luma_msize_x=3:luma_msize_y=3:luma_amount=0.8"
            VideoEnhancementType.COLOR_BOOST ->
                "eq=saturation=1.45:contrast=1.1:brightness=0.02," +
                "hue=s=1.3," +
                "unsharp=luma_msize_x=3:luma_msize_y=3:luma_amount=0.5"
            VideoEnhancementType.HDR_LOOK ->
                "eq=contrast=1.3:saturation=1.25:gamma=0.88:brightness=0.03," +
                "unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=1.0:chroma_amount=0.3," +
                "curves=master='0/0 0.25/0.22 0.5/0.55 0.75/0.80 1/1'," +
                "vignette=angle=PI/5:mode=backward"
            VideoEnhancementType.SMOOTH ->
                "smartblur=lr=1.2:ls=-1.0:lt=-3.5:cr=1.0:cs=-0.5:ct=-2.0," +
                "unsharp=luma_msize_x=3:luma_msize_y=3:luma_amount=0.8," +
                "eq=contrast=1.08:saturation=1.1:brightness=0.01"
            VideoEnhancementType.AUTO -> return buildAutoFilter(analysis) // It already appends TEMPORAL_ENHANCEMENT
            VideoEnhancementType.STABILIZE -> return "" // Handled specially in enhancer
        }
                val temporalSuffix = if (profile.useTemporalVideoFilters) {
            TEMPORAL_ENHANCEMENT
        } else {
            ""
        }
        return "$baseFilter$temporalSuffix"
    }
}
