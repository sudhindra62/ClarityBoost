package com.clarityboost.app.utils

import com.clarityboost.app.BuildConfig

object AppFeatureFlags {
    val cloudAiEnabled = BuildConfig.CLOUD_AI_ENABLED
    val localAiEnabled = BuildConfig.LOCAL_AI_ENABLED
    // Zero-Image-Egress: Media upload and cloud storage for user images are permanently disabled.
    // This cannot be toggled via Remote Config or any runtime override.
    const val cloudStorageForMedia = false
}

