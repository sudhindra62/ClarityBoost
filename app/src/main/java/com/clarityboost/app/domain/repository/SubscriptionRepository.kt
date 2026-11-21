package com.clarityboost.app.domain.repository

import android.app.Activity
import com.android.billingclient.api.ProductDetails
import com.clarityboost.app.data.model.SubscriptionStatus
import kotlinx.coroutines.flow.Flow
import java.util.Date

interface SubscriptionRepository {
    fun getAvailableProducts(): Flow<List<ProductDetails>>
    fun getCurrentSubscription(userId: String): Flow<SubscriptionStatus>
    suspend fun purchaseSubscription(activity: Activity, productDetails: ProductDetails): Result<Unit>
    suspend fun purchaseCreditPack(activity: Activity, productDetails: ProductDetails): Result<Unit>
    suspend fun restorePurchases(userId: String): Result<Unit>
    fun cancelSubscription(): Result<Unit>
    fun getSubscriptionEndDate(userId: String): Flow<Date?>
    fun isSubscriptionActive(userId: String): Flow<Boolean>
}
