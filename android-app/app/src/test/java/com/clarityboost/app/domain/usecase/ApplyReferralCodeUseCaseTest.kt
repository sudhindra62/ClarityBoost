package com.clarityboost.app.domain.usecase

import com.clarityboost.app.domain.repository.ReferralRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.*

class ApplyReferralCodeUseCaseTest {

    private lateinit var referralRepository: ReferralRepository
    private lateinit var useCase: ApplyReferralCodeUseCase

    @Before
    fun setup() {
        referralRepository = mock(ReferralRepository::class.java)
        useCase = ApplyReferralCodeUseCase(referralRepository)
    }

    @Test
    fun `test valid code applies successfully`() = runBlocking {
        `when`(referralRepository.hasAlreadyUsedReferral("user123")).thenReturn(flowOf(false))
        `when`(referralRepository.applyReferralCode("user123", "VALID234"))
            .thenReturn(Result.success(Unit))

        val result = useCase("user123", "VALID234")
        assertTrue(result.isSuccess)
    }

    @Test
    fun `test own code rejected`() = runBlocking {
        `when`(referralRepository.hasAlreadyUsedReferral("user123")).thenReturn(flowOf(false))
        // Assuming the repository returns failure if code is user's own
        `when`(referralRepository.applyReferralCode("user123", "MYCODE123"))
            .thenReturn(Result.failure(Exception("Cannot use your own referral code")))

        val result = useCase("user123", "MYCODE123")
        assertTrue(result.isFailure)
        assertEquals("Cannot use your own referral code", result.exceptionOrNull()?.message)
    }

    @Test
    fun `test already used code rejected`() = runBlocking {
        `when`(referralRepository.hasAlreadyUsedReferral("user123")).thenReturn(flowOf(true))
        
        val result = useCase("user123", "ANYCODE")
        assertTrue(result.isFailure)
        assertEquals("Referral code already applied", result.exceptionOrNull()?.message)
    }
}
