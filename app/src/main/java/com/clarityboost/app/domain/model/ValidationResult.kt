package com.clarityboost.app.domain.model

sealed class ValidationResult {
    data class Success(val fileInfo: FileInfo, val warning: String? = null) : ValidationResult()
    data class Error(val reason: String) : ValidationResult()
}
