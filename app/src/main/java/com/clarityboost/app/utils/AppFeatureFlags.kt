package com.clarityboost.app.utils

import com.clarityboost.app.BuildConfig

object AppFeatureFlags {
    val cloudAiEnabled = BuildConfig.CLOUD_AI_ENABLED
    val localAiEnabled = BuildConfig.LOCAL_AI_ENABLED
    val cloudStorageForMedia = BuildConfig.CLOUD_STORAGE_FOR_MEDIA
    // Future: toggle via Remote Config without app update
}
