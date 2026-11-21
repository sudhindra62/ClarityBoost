package com.clarityboost.app.data.repository

import android.net.Uri
import com.clarityboost.app.domain.repository.ImageEnhancementRepository
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.data.storage.FileStorageManager
import com.clarityboost.app.utils.MediaStoreSaver
import com.clarityboost.app.utils.NetworkResult
import java.util.UUID
import javax.inject.Inject

class ImageEnhancementRepositoryImpl @Inject constructor(
    private val localImageEnhancer: LocalImageEnhancer,
    private val fileStorageManager: FileStorageManager,
    private val mediaStoreSaver: MediaStoreSaver
) : ImageEnhancementRepository {
    
    override suspend fun enhanceImage(imageUri: Uri): NetworkResult<String> {
        return try {
            val jobId = UUID.randomUUID().toString()
            val result = localImageEnhancer.enhance(imageUri, EnhancementType.AUTO, jobId)
            result.fold(
                onSuccess = { outputFile ->
                    val galleryUri = mediaStoreSaver.saveImageToGallery(outputFile, "enhanced_$jobId.jpg")
                        .getOrElse { error ->
                            outputFile.delete()
                            return NetworkResult.Error(error.localizedMessage ?: "Failed to save enhanced image to gallery")
                        }
                    outputFile.delete()
                    NetworkResult.Success(galleryUri.toString())
                },
                onFailure = { error ->
                    NetworkResult.Error(error.localizedMessage ?: "Enhancement failed")
                }
            )
        } catch (e: Exception) {
            NetworkResult.Error(e.localizedMessage ?: "Unknown error occurred")
        }
    }
}
