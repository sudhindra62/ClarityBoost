package com.clarityboost.app.domain.media

import android.content.Context
import android.net.Uri
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.utils.MediaStoreSaver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

class ImageEnhancer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localImageEnhancer: LocalImageEnhancer,
    private val mediaStoreSaver: MediaStoreSaver
) {
    suspend fun enhanceImage(
        inputImageUri: String,
        type: EnhancementType = EnhancementType.AUTO
    ): String = withContext(Dispatchers.Default) {
        val uri = Uri.parse(inputImageUri)
        val jobId = UUID.randomUUID().toString()
        val result = localImageEnhancer.enhance(uri, type, jobId)
        val outputFile = result.getOrThrow()
        val galleryUri = mediaStoreSaver.saveImageToGallery(outputFile, "enhanced_$jobId.jpg").getOrThrow()
        outputFile.delete()
        galleryUri.toString()
    }
}
