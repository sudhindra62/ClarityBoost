package com.clarityboost.app.domain.model

data class FileInfo(
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val durationSeconds: Int?,
    val videoBitrate: Int?,
    val fileExtension: String,
    val isVideo: Boolean
)
