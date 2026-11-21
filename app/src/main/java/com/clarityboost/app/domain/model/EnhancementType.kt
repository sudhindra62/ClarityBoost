package com.clarityboost.app.domain.model

enum class EnhancementType(
    val title: String,
    val description: String,
    val isPremium: Boolean,
    val colorHex: String,
    val iconRes: Int,
    val estimatedTime: String,
    val creditsRequired: Int,
    val featureId: String = "ai_auto_enhance"
) {
    // 14 Primary Charter Modes
    AUTO("Auto Enhance", "Intelligently enhance image", false, "#00BCD4", 0, "~2-5 sec", 1, "ai_auto_enhance"),
    FACE_RESTORE("Restore Face", "Fix blurry faces", false, "#FFC107", 0, "~3–5 sec", 1, "ai_face_restoration"),
    UPSCALE("Upscale 4x", "Make photo 4x sharper", false, "#9C27B0", 0, "~3–6 sec", 1, "ai_uhd_upscaling"),
    DENOISE("Denoise", "Fix grainy photos", false, "#2196F3", 0, "~2–4 sec", 1, "ai_denoise"),
    DEBLUR("Deblur", "Fix motion & lens blur", false, "#009688", 0, "~2–4 sec", 1, "ai_deblur"),
    OLD_PHOTO("Old Photo Restore", "Restore vintage pictures", false, "#795548", 0, "~4–8 sec", 1, "old_photo_restoration"),
    COLORIZE("Colorize", "Add color to B&W", false, "#E91E63", 0, "~1–2 sec", 1, "ai_colorization"),
    SCRATCH_REMOVAL("Scratch Removal", "Inpaint scratches & tears", false, "#FF9800", 0, "~2–4 sec", 1, "scratch_removal"),
    BACKGROUND_ENHANCE("Background Defocus", "Cinematic depth separation", false, "#3F51B5", 0, "~2–3 sec", 1, "background_enhance"),
    AI_BEAUTIFY("AI Beautify", "Natural skin refinement", false, "#F06292", 0, "~3–5 sec", 1, "ai_beautify"),
    COLOR_CORRECTION("Color Correction", "Balance tone & exposure", false, "#4CAF50", 0, "~1–2 sec", 1, "color_correction"),
    LOW_LIGHT("Low Light", "Enhance dark photos", false, "#673AB7", 0, "~2–3 sec", 1, "low_light_enhancement"),
    JPEG_ARTIFACT("JPEG De-block", "Remove 8x8 compression blocks", false, "#607D8B", 0, "~1–2 sec", 1, "jpeg_artifact_removal"),
    SHARPEN("Smart Sharpen", "Add crisp edge detail", false, "#8BC34A", 0, "~1–2 sec", 1, "smart_sharpening"),
    
    // Kept for backward compatibility with UI if needed
    UPSCALE_4X("Upscale 4x", "Make photo 4x sharper", false, "#9C27B0", 0, "~3–6 sec", 1, "ai_uhd_upscaling"),
    RESTORE_FACE("Restore Face", "Fix blurry faces", false, "#FFC107", 0, "~3–5 sec", 1, "ai_face_restoration"),
    REMOVE_NOISE("Denoise", "Fix grainy photos", false, "#2196F3", 0, "~2–4 sec", 1, "ai_denoise"),
    UPSCALE_VIDEO("Upscale Video", "Enhance video quality", true, "#FF5722", 0, "~30–90 sec", 5, "upscale_video");

    companion object {
        fun fromFeatureIdOrNull(featureId: String): EnhancementType? {
            return values().firstOrNull { it.featureId == featureId }
        }

        fun fromFeatureId(featureId: String): EnhancementType {
            return fromFeatureIdOrNull(featureId)
                ?: throw IllegalArgumentException("Unknown enhancement featureId: $featureId")
        }

        val PRIMARY_14_MODES: List<EnhancementType> by lazy {
            listOf(
                AUTO, FACE_RESTORE, UPSCALE, DENOISE, DEBLUR,
                OLD_PHOTO, COLORIZE, SCRATCH_REMOVAL, BACKGROUND_ENHANCE,
                AI_BEAUTIFY, COLOR_CORRECTION, LOW_LIGHT, JPEG_ARTIFACT, SHARPEN
            )
        }
    }
}

enum class Quality(val description: String, val multiplier: Int, val isPremium: Boolean) {
    X2("2x Quality", 2, false),
    X4("4x Quality", 4, true)
}
