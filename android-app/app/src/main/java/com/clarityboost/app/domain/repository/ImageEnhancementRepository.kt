package com.clarityboost.app.domain.repository

import android.net.Uri
import com.clarityboost.app.utils.NetworkResult

interface ImageEnhancementRepository {
    suspend fun enhanceImage(imageUri: Uri): NetworkResult<String>
}
