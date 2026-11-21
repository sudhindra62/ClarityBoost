package com.clarityboost.app.utils

import android.net.Uri
import com.clarityboost.app.domain.model.ValidationResult
import com.clarityboost.app.remoteconfig.RemoteConfigManager
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileValidator @Inject constructor(
    private val fileInfoExtractor: FileInfoExtractor,
    private val remoteConfigManager: RemoteConfigManager
) {
    fun validateFile(uri: Uri, isPremium: Boolean): ValidationResult {
        val info = try {
            fileInfoExtractor.getFileInfo(uri)
        } catch (e: Exception) {
            return ValidationResult.Error("Could not extract file information")
        }

        // Check Type
        val allowedExtensions = listOf("jpg", "jpeg", "png", "webp", "mp4", "mov")
        val allowedMimeTypes = listOf("image/jpeg", "image/png", "image/webp", "video/mp4", "video/quicktime")
        
        if (info.fileExtension.lowercase() !in allowedExtensions && info.mimeType !in allowedMimeTypes) {
            return ValidationResult.Error("Unsupported file type: only jpeg, png, webp, mp4, mov are allowed")
        }

        val config = remoteConfigManager.currentConfig
        if (!config.enableVideoEnhancement && info.isVideo) {
            return ValidationResult.Error("Video enhancement is currently disabled")
        }

        val isVideo = info.isVideo

        // Check Size
        val sizeMB = info.fileSizeBytes / (1024 * 1024)
        val maxFileSizeMB = if (isPremium) config.maxFileSizeMbPremium.toInt() else config.maxFileSizeMbFree.toInt()
        
        if (sizeMB > maxFileSizeMB) {
            val typeStr = if (isVideo) "Video" else "Image"
            return ValidationResult.Error("$typeStr exceeds maximum allowed size (${maxFileSizeMB}MB)")
        }

        // Image Dimensions
        if (!isVideo) {
            val w = info.width ?: 0
            val h = info.height ?: 0
            if (w < 100 || h < 100) {
                return ValidationResult.Error("Image dimensions must be at least 100x100px")
            }
            if (w > 8000 || h > 8000) {
                return ValidationResult.Error("Image dimensions exceed 8000x8000px limit")
            }
        }

        // Video Duration and Resolution
        var warning: String? = null
        if (isVideo) {
            val duration = info.durationSeconds ?: 0
            val maxDurationSec = if (isPremium) 300 else 30
            if (duration > maxDurationSec) {
                val maxMinutes = maxDurationSec / 60
                val limitStr = if (maxDurationSec < 60) "${maxDurationSec} seconds" else "$maxMinutes minutes"
                return ValidationResult.Error("Video duration exceeds the $limitStr limit")
            }

            val w = info.width ?: 0
            val h = info.height ?: 0
            if (w >= 3840 || h >= 3840) {
                warning = "Video is already 4K resolution. Enhancement may not provide significant improvements."
            }
        }

        return ValidationResult.Success(info, warning)
    }
}
