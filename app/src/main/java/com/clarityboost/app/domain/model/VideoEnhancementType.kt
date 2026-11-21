package com.clarityboost.app.domain.model

enum class VideoEnhancementType(
    val title: String,
    val description: String,
    val estimatedTime: String,
    val colorHex: String
) {
    AUTO("Auto", "Intelligent adaptive enhancement", "~30–90 sec", "#673AB7"),
    SHARPEN("Sharpen", "Clear up blurry video", "~30–90 sec", "#4CAF50"), 
    DENOISE("Denoise", "Reduce video grain", "~30–90 sec", "#2196F3"), 
    BRIGHT("Brighten", "Fix dark video", "~30–90 sec", "#FF9800"), 
    COLOR_BOOST("Color", "Enhance fading colors", "~30–90 sec", "#E91E63"), 
    HDR_LOOK("HDR Look", "High dynamic range", "~30–90 sec", "#9C27B0"), 
    SMOOTH("Smooth", "Improve frame rate/skin smoothing", "~30–90 sec", "#00BCD4"),
    STABILIZE("Stabilize", "Fix shaky video", "~45–120 sec", "#607D8B")
}
