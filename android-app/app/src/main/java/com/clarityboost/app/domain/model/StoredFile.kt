package com.clarityboost.app.domain.model

data class StoredFile(
    val id: String,
    val name: String,
    val size: Long,
    val date: String,
    val storagePath: String
)
