package com.clarityboost.app.data.billing

import android.util.Log
import com.clarityboost.app.analytics.PerformanceTracker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PurchaseVerificationService @Inject constructor(
    private val functions: FirebaseFunctions,
    private val auth: FirebaseAuth,
    private val performanceTracker: PerformanceTracker
) {
    /**
     * Sends the purchase token to the backend for verification.
     * Never trust client-side purchase confirmation alone.
     * The cloud function should update `users/{userId}.subscriptionType` upon success.
     */
    suspend fun verifyPurchase(purchaseToken: String): Boolean {
        val currentUser = auth.currentUser ?: return false
        val trace = performanceTracker.startTrace("verify_purchase_function")
        
        return try {
            val data = hashMapOf(
                "purchaseToken" to purchaseToken,
                "userId" to currentUser.uid
            )
            
            // Call the cloud function named 'verifyPurchase'
            val result = functions
                .getHttpsCallable("verifyPurchase")
                .call(data)
                .await()
                
            val resultData = result.data as? Map<*, *>
            val isVerified = resultData?.get("isVerified") as? Boolean ?: false
            
            performanceTracker.stopTrace(trace)
            Log.d(TAG, "Purchase verified: $isVerified")
            isVerified
        } catch (e: Exception) {
            performanceTracker.stopTrace(trace)
            Log.e(TAG, "Failed to verify purchase", e)
            false
        }
    }
    
    companion object {
        private const val TAG = "PurchaseVerificationSv"
    }
}
