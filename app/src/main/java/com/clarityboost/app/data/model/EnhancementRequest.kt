package com.clarityboost.app.data.model

data class EnhancementRequest(
    val imageUrl: String,
    val enhancementType: String = "upscale"
)
