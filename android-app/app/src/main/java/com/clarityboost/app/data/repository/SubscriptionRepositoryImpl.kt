package com.clarityboost.app.data.repository

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.clarityboost.app.data.billing.BillingManager
import com.clarityboost.app.data.billing.PurchaseVerificationService
import com.clarityboost.app.data.model.PremiumPlan
import com.clarityboost.app.data.model.SubscriptionStatus
import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.repository.SubscriptionRepository
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.util.Date
import javax.inject.Inject

class SubscriptionRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val billingManager: BillingManager,
    private val purchaseVerificationService: PurchaseVerificationService,
    private val firestore: FirebaseFirestore
) : SubscriptionRepository {

    override fun getAvailableProducts(): Flow<List<ProductDetails>> = flow {
        val subsResult = billingManager.queryProductDetails(
            listOf(BillingManager.PRODUCT_PREMIUM_MONTHLY, BillingManager.PRODUCT_PREMIUM_YEARLY),
            BillingClient.ProductType.SUBS
        )
        val inappResult = billingManager.queryProductDetails(
            listOf(BillingManager.PRODUCT_CREDITS_10, BillingManager.PRODUCT_CREDITS_50, BillingManager.PRODUCT_CREDITS_100),
            BillingClient.ProductType.INAPP
        )
        
        val allProducts = mutableListOf<ProductDetails>()
        subsResult.getOrNull()?.let { allProducts.addAll(it) }
        inappResult.getOrNull()?.let { allProducts.addAll(it) }
        
        emit(allProducts)
    }

    override fun getCurrentSubscription(userId: String): Flow<SubscriptionStatus> = callbackFlow {
        val docRef = firestore.collection("users").document(userId)
        val listenerRegistration = docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(SubscriptionStatus.Free(0, 0))
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val user = snapshot.toObject(UserModel::class.java)
                if (user != null) {
                    val status = mapUserModelToSubscriptionStatus(user)
                    trySend(status)
                } else {
                    trySend(SubscriptionStatus.Free(0, 0))
                }
            } else {
                trySend(SubscriptionStatus.Free(0, 0))
            }
        }
        awaitClose { listenerRegistration.remove() }
    }

    private fun mapUserModelToSubscriptionStatus(user: UserModel): SubscriptionStatus {
        return when (user.subscriptionType.lowercase()) {
            "premium" -> {
                val expiry = user.subscriptionExpiryDate?.toDate()
                if (expiry != null && expiry.before(Date())) {
                    SubscriptionStatus.PremiumExpired(expiredOn = expiry)
                } else if (expiry != null) {
                    val plan = when (user.subscriptionPlan?.lowercase()) {
                        "monthly" -> PremiumPlan.MONTHLY
                        "yearly" -> PremiumPlan.YEARLY
                        else -> PremiumPlan.UNKNOWN
                    }
                    SubscriptionStatus.Premium(
                        plan = plan,
                        expiryDate = expiry,
                        autoRenewing = user.subscriptionAutoRenewing
                    )
                } else {
                    SubscriptionStatus.Free(user.dailyCredits, user.bonusCredits)
                }
            }
            "pending" -> SubscriptionStatus.PendingPayment
            else -> SubscriptionStatus.Free(user.dailyCredits, user.bonusCredits)
        }
    }

    override suspend fun purchaseSubscription(
        activity: Activity,
        productDetails: ProductDetails
    ): Result<Unit> {
        return billingManager.launchBillingFlow(activity, productDetails)
    }

    override suspend fun purchaseCreditPack(
        activity: Activity,
        productDetails: ProductDetails
    ): Result<Unit> {
        return billingManager.launchBillingFlow(activity, productDetails)
    }

    override suspend fun restorePurchases(userId: String): Result<Unit> {
        val result = billingManager.queryPurchases()
        if (result.isSuccess) {
            val purchases = result.getOrNull() ?: emptyList()
            for (purchase in purchases) {
                if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    purchaseVerificationService.verifyPurchase(purchase.purchaseToken)
                }
            }
            return Result.success(Unit)
        }
        return Result.failure(Exception("Failed to restore purchases"))
    }

    override fun cancelSubscription(): Result<Unit> {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://play.google.com/store/account/subscriptions")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getSubscriptionEndDate(userId: String): Flow<Date?> = getCurrentSubscription(userId).map { status ->
        when (status) {
            is SubscriptionStatus.Premium -> status.expiryDate
            is SubscriptionStatus.PremiumExpired -> status.expiredOn
            else -> null
        }
    }

    override fun isSubscriptionActive(userId: String): Flow<Boolean> = getCurrentSubscription(userId).map { status ->
        status is SubscriptionStatus.Premium
    }
}
