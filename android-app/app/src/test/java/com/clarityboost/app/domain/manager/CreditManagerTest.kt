package com.clarityboost.app.domain.manager

import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.repository.UserRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.*
import kotlinx.coroutines.flow.first

class CreditManagerTest {

    private lateinit var userRepository: UserRepository
    private lateinit var firestore: FirebaseFirestore
    private lateinit var creditManager: CreditManager

    @Before
    fun setup() {
        userRepository = mock(UserRepository::class.java)
        firestore = mock(FirebaseFirestore::class.java)
        creditManager = CreditManager(userRepository, firestore)
    }

    @Test
    fun `canEnhance with 0 credits returns false`() = runTest {
        val user = UserModel(userId = "user1", email = "test@test.com", dailyCredits = 0, bonusCredits = 0)
        `when`(userRepository.getUserProfile("user1")).thenReturn(flowOf(user))

        val result = creditManager.canEnhance("user1").first()
        assertFalse(result)
    }

    @Test
    fun `canEnhance with bonus credits only returns true`() = runTest {
        val user = UserModel(userId = "user1", email = "test@test.com", dailyCredits = 0, bonusCredits = 2)
        `when`(userRepository.getUserProfile("user1")).thenReturn(flowOf(user))

        val result = creditManager.canEnhance("user1").first()
        assertTrue(result)
    }
}
