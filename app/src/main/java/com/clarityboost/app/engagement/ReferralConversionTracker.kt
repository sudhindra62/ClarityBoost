package com.clarityboost.app.engagement

import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.clarityboost.app.data.model.UserModel
import com.google.firebase.firestore.FieldValue

@Singleton
class ReferralConversionTracker @Inject constructor(
    private val analytics: FirebaseAnalytics
) {
    private val firestore = FirebaseFirestore.getInstance()

    fun trackReferralFirstPurchase(userId: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val userDoc = firestore.collection("users").document(userId).get().await()
                val user = userDoc.toObject(UserModel::class.java)
                val referrerId = user?.referredBy
                val hasMadePurchaseBefore = userDoc.getBoolean("hasMadeFirstPurchase") ?: false
                
                if (referrerId != null && !hasMadePurchaseBefore) {
                    // Update user record
                    firestore.collection("users").document(userId).update("hasMadeFirstPurchase", true).await()
                    
                    // Add 20 bonus credits to referrer
                    firestore.collection("users").document(referrerId)
                        .update("bonusCredits", FieldValue.increment(20)).await()
                        
                    // Log to analytics
                    val bundle = Bundle().apply {
                        putString("referrer_id", referrerId)
                        putString("user_id", userId)
                    }
                    analytics.logEvent("referral_first_purchase", bundle)
                }
            } catch (e: Exception) {
                // Ignore errors
            }
        }
    }
}
