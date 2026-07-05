package com.clarityboost.app.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.clarityboost.app.error.AppLogger
import com.android.billingclient.api.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

import com.clarityboost.app.engagement.ReferralConversionTracker

@Singleton
class BillingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val purchaseVerificationService: PurchaseVerificationService,
    private val referralConversionTracker: ReferralConversionTracker
) : PurchasesUpdatedListener {

    private val scope = CoroutineScope(Dispatchers.IO)
    private val _billingConnectionState = MutableStateFlow(BillingConnectionState.DISCONNECTED)
    val billingConnectionState: StateFlow<BillingConnectionState> = _billingConnectionState.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases()
        .build()

    private var reconnectMilliseconds = 1000L

    init {
        connectToPlayBillingService()
    }

    private fun connectToPlayBillingService() {
        _billingConnectionState.value = BillingConnectionState.CONNECTING
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _billingConnectionState.value = BillingConnectionState.CONNECTED
                    reconnectMilliseconds = 1000L
                } else {
                    _billingConnectionState.value = BillingConnectionState.DISCONNECTED
                    retryBillingServiceConnection()
                }
            }

            override fun onBillingServiceDisconnected() {
                _billingConnectionState.value = BillingConnectionState.DISCONNECTED
                retryBillingServiceConnection()
            }
        })
    }

    private fun retryBillingServiceConnection() {
        scope.launch {
            delay(reconnectMilliseconds)
            reconnectMilliseconds = (reconnectMilliseconds * 2).coerceAtMost(5 * 60 * 1000L) // Max 5 mins
            connectToPlayBillingService()
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                scope.launch {
                    handlePurchase(purchase)
                }
            }
        } else if (billingResult.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            AppLogger.d(TAG, "User canceled the purchase flow.")
        } else {
            Log.e(TAG, "Purchases update failed with code: ${billingResult.responseCode}")
        }
    }

    private suspend fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            // Send to cloud function for verification
            val isVerified = purchaseVerificationService.verifyPurchase(purchase.purchaseToken)
            if (isVerified) {
                if (!purchase.isAcknowledged) {
                    // Decide whether it needs acknowledge (subscription) or consume (in-app consumable)
                    // For simplified approach from prompt, use the specified methods directly:
                    // Usually we'd figure out if consumable by looking at the ID, but user can call manually too.
                    Log.d(TAG, "Purchase verified successfully.")
                }
            }
            
            // Phase 6: Referral check
            val userId = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
            if (userId != null) {
                referralConversionTracker.trackReferralFirstPurchase(userId)
            }
            
        } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            Log.d(TAG, "Purchase is pending verification.")
        }
    }

    suspend fun queryProductDetails(productIds: List<String>, type: String = BillingClient.ProductType.SUBS): Result<List<ProductDetails>> {
        if (_billingConnectionState.value != BillingConnectionState.CONNECTED) {
            return Result.failure(Exception("Billing service not connected"))
        }
        val productList = productIds.map { 
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it)
                .setProductType(type) // In-app vs Subs
                .build() 
        }
        
        val params = QueryProductDetailsParams.newBuilder().setProductList(productList).build()
        val result = billingClient.queryProductDetails(params)
        
        return if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(result.productDetailsList ?: emptyList())
        } else {
            Result.failure(Exception("Failed to query product details: ${result.billingResult.debugMessage}"))
        }
    }

    suspend fun queryPurchases(): Result<List<Purchase>> {
        if (_billingConnectionState.value != BillingConnectionState.CONNECTED) {
            return Result.failure(Exception("Billing service not connected"))
        }

        // Query active subs
        val subsParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val subsResult = billingClient.queryPurchasesAsync(subsParams)

        // Query active in-app
        val inappParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val inappResult = billingClient.queryPurchasesAsync(inappParams)
        
        val allPurchases = mutableListOf<Purchase>()

        if (subsResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            allPurchases.addAll(subsResult.purchasesList)
        }
        
        if (inappResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            allPurchases.addAll(inappResult.purchasesList)
        }

        return if (subsResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK && inappResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(allPurchases)
        } else {
            Result.failure(Exception("Failed to query purchases"))
        }
    }

    fun launchBillingFlow(activity: Activity, productDetails: ProductDetails): Result<Unit> {
        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(productDetails)
                // .setOfferToken(...) -> Provide offer token if it's a subscription and available
                .apply {
                    val offerToken = productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken
                    if (offerToken != null) {
                        setOfferToken(offerToken)
                    }
                }
                .build()
        )

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val billingResult = billingClient.launchBillingFlow(activity, billingFlowParams)
        return if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Failed to launch billing flow: ${billingResult.debugMessage}"))
        }
    }

    suspend fun acknowledgePurchase(purchaseToken: String): Result<Unit> {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchaseToken)
            .build()
        val result = billingClient.acknowledgePurchase(params)
        return if (result.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Failed to acknowledge purchase: ${result.debugMessage}"))
        }
    }

    suspend fun consumePurchase(purchaseToken: String): Result<Unit> {
        val params = ConsumeParams.newBuilder()
            .setPurchaseToken(purchaseToken)
            .build()
        val result = billingClient.consumePurchase(params)
        return if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            Result.failure(Exception("Failed to consume purchase: ${result.billingResult.debugMessage}"))
        }
    }

    companion object {
        private const val TAG = "BillingManager"
        
        // Define product IDs
        const val PRODUCT_PREMIUM_MONTHLY = "premium_monthly"
        const val PRODUCT_PREMIUM_YEARLY = "premium_yearly"
        const val PRODUCT_CREDITS_10 = "credits_10"
        const val PRODUCT_CREDITS_50 = "credits_50"
        const val PRODUCT_CREDITS_100 = "credits_100"
        
        // Phase 6 Products
        const val PRODUCT_REMOVE_WATERMARK = "remove_watermark_forever"
        const val PRODUCT_BOOST_NO_ADS_1DAY = "boost_no_ads_1day"
        const val PRODUCT_BOOST_NO_ADS_7DAY = "boost_no_ads_7day"
        const val PRODUCT_BOOST_PRIORITY_1DAY = "boost_priority_queue_1day"
        const val PRODUCT_GIFT_CREDITS_50 = "gift_credits_50"
    }
}
