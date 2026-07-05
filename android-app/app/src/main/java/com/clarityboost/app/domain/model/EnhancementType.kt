package com.clarityboost.app.domain.model

enum class EnhancementType(
    val title: String,
    val description: String,
    val isPremium: Boolean,
    val colorHex: String,
    val iconRes: Int, // We'll just use a placeholder here or a Material icon indicator
    val estimatedTime: String,
    val creditsRequired: Int
) {
    UPSCALE_4X("Upscale 4x", "Make photo 4x sharper", false, "#9C27B0", 0, "~3–6 sec", 1),
    RESTORE_FACE("Restore Face", "Fix blurry faces", false, "#FFC107", 0, "~3–5 sec", 1),
    REMOVE_NOISE("Denoise", "Fix grainy photos", false, "#2196F3", 0, "~2–4 sec", 1),
    SHARPEN("Sharpen", "Add crisp detail", false, "#4CAF50", 0, "~1–2 sec", 1),
    COLORIZE("Colorize", "Add color to B&W", false, "#E91E63", 0, "~1–2 sec", 1),
    LOW_LIGHT("Low Light", "Enhance low light", false, "#673AB7", 0, "~2–3 sec", 1),
    UPSCALE_VIDEO("Upscale Video", "Enhance video quality", true, "#FF5722", 0, "~30–90 sec", 5)
}

enum class Quality(val description: String, val multiplier: Int, val isPremium: Boolean) {
    X2("2x Quality", 2, false),
    X4("4x Quality", 4, true)
}
