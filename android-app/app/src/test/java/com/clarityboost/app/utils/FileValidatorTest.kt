package com.clarityboost.app.utils

import android.net.Uri
import com.clarityboost.app.domain.model.FileInfo
import com.clarityboost.app.domain.model.ValidationResult
import com.clarityboost.app.remoteconfig.RemoteConfigManager
import com.clarityboost.app.remoteconfig.RemoteConfig
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class FileValidatorTest {

    private lateinit var fileInfoExtractor: FileInfoExtractor
    private lateinit var remoteConfigManager: RemoteConfigManager
    private lateinit var fileValidator: FileValidator
    private val mockUri = mock<Uri>()

    @Before
    fun setup() {
        fileInfoExtractor = mock()
        remoteConfigManager = mock()
        
        whenever(remoteConfigManager.currentConfig).thenReturn(
            RemoteConfig(
                freeUserDailyCredits = 5,
                premiumMonthlyPriceInr = 499L,
                premiumYearlyPriceInr = 2999L,
                maxFileSizeMbFree = 10L,
                maxFileSizeMbPremium = 50L,
                rewardedAdCooldownMinutes = 30L,
                enableVideoEnhancement = true,
                enableColorizeFeature = true,
                showReferralFeature = true,
                onboardingVariant = "standard",
                subscriptionScreenVariant = "standard",
                homeCtaText = "Enhance",
                maintenanceMessage = ""
            )
        )
        fileValidator = FileValidator(fileInfoExtractor, remoteConfigManager)
    }

    @Test
    fun `test image over size limit rejected for free user`() {
        whenever(fileInfoExtractor.getFileInfo(mockUri)).thenReturn(
            FileInfo(
                fileName = "big_image.jpg",
                fileExtension = "jpg",
                mimeType = "image/jpeg",
                fileSizeBytes = 15L * 1024 * 1024, // 15MB
                width = 1000,
                height = 1000,
                isVideo = false,
                durationSeconds = null,
                videoBitrate = null
            )
        )
        val result = fileValidator.validateFile(mockUri, isPremium = false)
        assertTrue(result is ValidationResult.Error)
        assertEquals("Image exceeds maximum allowed size (10MB)", (result as ValidationResult.Error).reason)
    }

    @Test
    fun `test premium user allowed larger image file`() {
        whenever(fileInfoExtractor.getFileInfo(mockUri)).thenReturn(
            FileInfo(
                fileName = "big_image.jpg",
                fileExtension = "jpg",
                mimeType = "image/jpeg",
                fileSizeBytes = 15L * 1024 * 1024, // 15MB
                width = 1000,
                height = 1000,
                isVideo = false,
                durationSeconds = null,
                videoBitrate = null
            )
        )
        val result = fileValidator.validateFile(mockUri, isPremium = true)
        assertTrue(result is ValidationResult.Success)
    }

    @Test
    fun `test video over duration limit rejected`() {
        whenever(fileInfoExtractor.getFileInfo(mockUri)).thenReturn(
            FileInfo(
                fileName = "long_video.mp4",
                fileExtension = "mp4",
                mimeType = "video/mp4",
                fileSizeBytes = 5L * 1024 * 1024,
                width = 1920,
                height = 1080,
                isVideo = true,
                durationSeconds = 65, // Over 30 seconds
                videoBitrate = 5000000
            )
        )
        val result = fileValidator.validateFile(mockUri, isPremium = false)
        assertTrue(result is ValidationResult.Error)
        assertEquals("Video duration exceeds the 30 seconds limit", (result as ValidationResult.Error).reason)
    }

    @Test
    fun `test valid video accepted`() {
        whenever(fileInfoExtractor.getFileInfo(mockUri)).thenReturn(
            FileInfo(
                fileName = "good_video.mp4",
                fileExtension = "mp4",
                mimeType = "video/mp4",
                fileSizeBytes = 5L * 1024 * 1024,
                width = 1920,
                height = 1080,
                isVideo = true,
                durationSeconds = 30,
                videoBitrate = 5000000
            )
        )
        val result = fileValidator.validateFile(mockUri, isPremium = false)
        assertTrue(result is ValidationResult.Success)
    }

    @Test
    fun `test unsupported file type rejected`() {
        whenever(fileInfoExtractor.getFileInfo(mockUri)).thenReturn(
            FileInfo(
                fileName = "document.pdf",
                fileExtension = "pdf",
                mimeType = "application/pdf",
                fileSizeBytes = 1L * 1024 * 1024,
                width = null,
                height = null,
                isVideo = false,
                durationSeconds = null,
                videoBitrate = null
            )
        )
        val result = fileValidator.validateFile(mockUri, isPremium = false)
        assertTrue(result is ValidationResult.Error)
        assertTrue((result as ValidationResult.Error).reason.contains("Unsupported file type"))
    }
}
