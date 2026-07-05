package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.clarityboost.app.data.model.PurchaseState
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.SubscriptionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.*

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionViewModelTest {

    private lateinit var repository: SubscriptionRepository
    private lateinit var authRepository: AuthRepository
    private lateinit var viewModel: SubscriptionViewModel
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = mock(SubscriptionRepository::class.java)
        authRepository = mock(AuthRepository::class.java)
        val remoteConfigManager = mock(com.clarityboost.app.remoteconfig.RemoteConfigManager::class.java)
        
        `when`(authRepository.authStateFlow()).thenReturn(flowOf(null))
        `when`(repository.getAvailableProducts()).thenReturn(flowOf(emptyList()))

        viewModel = SubscriptionViewModel(repository, authRepository, remoteConfigManager)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `purchase flow states IDLE to LOADING to ERROR when failed`() = runTest(testDispatcher) {
        val mockActivity = mock(Activity::class.java)
        val mockProduct = mock(ProductDetails::class.java)
        `when`(mockProduct.productType).thenReturn(BillingClient.ProductType.SUBS)
        
        `when`(repository.purchaseSubscription(mockActivity, mockProduct))
            .thenReturn(Result.failure(Exception("Failed")))

        assertEquals(PurchaseState.IDLE, viewModel.purchaseState.value)
        
        viewModel.selectProduct(mockProduct)
        viewModel.purchase(mockActivity)
        
        assertEquals(PurchaseState.LOADING, viewModel.purchaseState.value)
        
        advanceUntilIdle() // Wait for coroutine

        assertEquals(PurchaseState.ERROR, viewModel.purchaseState.value)
        assertEquals("Failed", viewModel.errorMessage.value)
    }
    
    @Test
    fun `purchase flow states IDLE to LOADING to PENDING when success`() = runTest(testDispatcher) {
        val mockActivity = mock(Activity::class.java)
        val mockProduct = mock(ProductDetails::class.java)
        `when`(mockProduct.productType).thenReturn(BillingClient.ProductType.SUBS)
        
        `when`(repository.purchaseSubscription(mockActivity, mockProduct))
            .thenReturn(Result.success(Unit))

        assertEquals(PurchaseState.IDLE, viewModel.purchaseState.value)
        
        viewModel.selectProduct(mockProduct)
        viewModel.purchase(mockActivity)
        
        assertEquals(PurchaseState.LOADING, viewModel.purchaseState.value)
        
        advanceUntilIdle()

        assertEquals(PurchaseState.PENDING, viewModel.purchaseState.value)
    }
}
