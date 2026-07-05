package com.clarityboost.app.data.repository

import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.clarityboost.app.data.billing.BillingManager
import com.clarityboost.app.data.billing.PurchaseVerificationService
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SubscriptionRepositoryTest {

    private lateinit var billingManager: BillingManager
    private lateinit var purchaseVerificationService: PurchaseVerificationService
    private lateinit var firestore: FirebaseFirestore
    private lateinit var repository: SubscriptionRepositoryImpl

    @Before
    fun setup() {
        billingManager = mockk(relaxed = true)
        purchaseVerificationService = mockk(relaxed = true)
        firestore = mockk(relaxed = true)
        repository = SubscriptionRepositoryImpl(
            context = mockk(relaxed = true),
            billingManager = billingManager,
            purchaseVerificationService = purchaseVerificationService,
            firestore = firestore
        )
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `getAvailableProducts combines subs and inapp products`() = runTest {
        val mockSub = mockk<ProductDetails>(relaxed = true)
        val mockInapp = mockk<ProductDetails>(relaxed = true)

        coEvery { billingManager.queryProductDetails(any(), BillingClient.ProductType.SUBS) } returns Result.success(listOf(mockSub))
        coEvery { billingManager.queryProductDetails(any(), BillingClient.ProductType.INAPP) } returns Result.success(listOf(mockInapp))

        val products = repository.getAvailableProducts().first()
        assertEquals(2, products.size)
        assertTrue(products.contains(mockSub))
        assertTrue(products.contains(mockInapp))
    }

    @Test
    fun `restorePurchases verifies all purchased items`() = runTest {
        val purchase1 = mockk<Purchase>(relaxed = true)
        every { purchase1.purchaseState } returns Purchase.PurchaseState.PURCHASED
        every { purchase1.purchaseToken } returns "token1"

        val purchase2 = mockk<Purchase>(relaxed = true)
        every { purchase2.purchaseState } returns Purchase.PurchaseState.PENDING

        coEvery { billingManager.queryPurchases() } returns Result.success(listOf(purchase1, purchase2))
        coEvery { purchaseVerificationService.verifyPurchase(any()) } returns true

        val result = repository.restorePurchases("user1")

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) { purchaseVerificationService.verifyPurchase("token1") }
    }
}
