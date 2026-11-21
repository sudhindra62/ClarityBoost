package com.clarityboost.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class ProcessingHistory(
    @DocumentId val jobId: String = "",
    val userId: String = "",
    val originalFileUrl: String = "",
    val enhancedFileUrl: String? = null,
    val fileType: String = "", // image or video
    val enhancementType: String = "", // upscale, denoise, restore_face, sharpen, colorize
    val status: String = "", // queued, processing, completed, failed
    val progress: Int = 0,
    val errorMessage: String? = null,
    val fileSizeBytes: Long = 0L,
    val processingTimeMs: Long? = null,
    val createdAt: Timestamp = Timestamp.now(),
    val completedAt: Timestamp? = null,
    val creditsUsed: Int = 0,
    val isFavorited: Boolean = false,
    val isDeleted: Boolean = false,
    // Additional fields for ResultScreen
    val queuePosition: Int = 0,
    val estimatedTimeRemaining: String? = null,
    val resultFileSizeBytes: Long? = null,
    val originalWidth: Int? = null,
    val originalHeight: Int? = null,
    val resultWidth: Int? = null,
    val resultHeight: Int? = null,
    val isLocalJob: Boolean = true,
    val originalLocalUri: String? = null,
    val localEnhancedPath: String? = null,
    val creditBucket: String? = null,
    val creditRefunded: Boolean = false,
    val refundedAt: Timestamp? = null,
    val refundBucket: String? = null
)
