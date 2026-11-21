package com.clarityboost.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class ProcessingQueue(
    @DocumentId val jobId: String = "",
    val userId: String = "",
    val fileUrl: String = "",
    val fileType: String = "",
    val enhancementType: String = "",
    val priority: Int = 2, // 1 = premium, 2 = free
    val retryCount: Int = 0,
    val createdAt: Timestamp = Timestamp.now()
)
