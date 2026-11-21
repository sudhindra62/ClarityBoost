package com.clarityboost.app.data.enhancement

import com.clarityboost.app.domain.model.VideoEnhancementType

data class VideoAnalysis(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Float,
    val estimatedBrightness: Float,
    val estimatedNoise: Float,
    val isPortrait: Boolean,
    val recommendedType: VideoEnhancementType = VideoEnhancementType.AUTO
)
