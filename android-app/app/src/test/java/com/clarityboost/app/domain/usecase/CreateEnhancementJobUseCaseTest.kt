package com.clarityboost.app.domain.usecase

import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.data.model.AppConfig
import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.repository.AppConfigRepository
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.repository.UserRepository
import io.mockk.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class CreateEnhancementJobUseCaseTest {

    private lateinit var userRepository: UserRepository
    private lateinit var historyRepository: ProcessingHistoryRepository
    private lateinit var appConfigRepository: AppConfigRepository
    private lateinit var creditManager: CreditManager
    private lateinit var useCase: CreateEnhancementJobUseCase

    @Before
    fun setup() {
        userRepository = mockk(relaxed = true)
        historyRepository = mockk(relaxed = true)
        appConfigRepository = mockk(relaxed = true)
        creditManager = mockk(relaxed = true)
        
        val dummyConfig = AppConfig(
            minimumAppVersion = "1.0.0",
            maxFileSizeMbFree = 15,
            maxFileSizeMbPremium = 50,
            maintenanceMode = false
        )
        every { appConfigRepository.getAppConfig() } returns flowOf(dummyConfig)
        
        useCase = CreateEnhancementJobUseCase(historyRepository, userRepository, appConfigRepository, creditManager)
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `test credit check passes`() = runBlocking {
        val user = UserModel(userId = "user123", displayName = "Test User", email = "test@example.com", dailyCredits = 5, bonusCredits = 0)
        every { userRepository.getUserProfile("user123") } returns flowOf(user)
        coEvery { creditManager.deductCredit("user123") } returns Result.success(Unit)
        coEvery { historyRepository.createJob(any()) } returns Result.success("job123")
        
        val result = useCase("user123", "http://example.com/image.jpg", 1024 * 1024, "image/jpeg", "upscale", false)
        assertTrue(result.isSuccess)
        assertEquals("job123", result.getOrNull())
    }

    @Test
    fun `test credit check fails (0 credits)`() = runBlocking {
        val user = UserModel(userId = "user123", displayName = "Test User", email = "test@example.com", dailyCredits = 0, bonusCredits = 0)
        every { userRepository.getUserProfile("user123") } returns flowOf(user)
        
        val result = useCase("user123", "http://example.com/image.jpg", 1024 * 1024, "image/jpeg", "upscale", false)
        assertTrue(result.isFailure)
        assertEquals("Not enough credits to perform this action.", result.exceptionOrNull()?.message)
    }

    @Test
    fun `test file too large`() = runBlocking {
        val user = UserModel(userId = "user123", displayName = "Test User", email = "test@example.com", dailyCredits = 5, bonusCredits = 0)
        every { userRepository.getUserProfile("user123") } returns flowOf(user)
        
        val fileSize = 20L * 1024 * 1024 // 20MB
        val result = useCase("user123", "http://example.com/image.jpg", fileSize, "image/jpeg", "upscale", false)
        
        assertTrue(result.isFailure)
        assertEquals("File size exceeds maximum allowed limit.", result.exceptionOrNull()?.message)
    }
}
