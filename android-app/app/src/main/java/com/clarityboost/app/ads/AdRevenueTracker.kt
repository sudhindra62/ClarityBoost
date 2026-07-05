package com.clarityboost.app.ads

import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.analytics.AnalyticsEvent
import com.google.android.gms.ads.AdValue
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdRevenueTracker @Inject constructor(
    private val analyticsManager: AnalyticsManager,
    private val firestore: FirebaseFirestore
) {
    fun onAdRevenue(adValue: AdValue, adUnitId: String, adType: String, adapterName: String = "AdMob") {
        // Log to Firebase Analytics
        analyticsManager.logEvent(
            AnalyticsEvent.Custom(
                "ad_impression_revenue",
                mapOf(
                    "value" to adValue.valueMicros.toString(),
                    "currency" to adValue.currencyCode,
                    "ad_unit_id" to adUnitId,
                    "ad_format" to adType,
                    "mediation_adapter" to adapterName 
                )
            )
        )

        val currentUser = FirebaseAuth.getInstance().currentUser?.uid

        // Aggregate daily revenue in Firestore
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val today = dateFormat.format(Date())
                
                val docRef = firestore.collection("admin").document("revenue_stats")
                    .collection("daily").document(today)
                    
                firestore.runTransaction { transaction ->
                    val snapshot = transaction.get(docRef)
                    
                    val currentRevenue = snapshot.getLong("totalRevenueMicros") ?: 0L
                    val newRevenue = currentRevenue + adValue.valueMicros
                    
                    val typeKey = "revenue_$adType"
                    val currentTypeRevenue = snapshot.getLong(typeKey) ?: 0L
                    val newTypeRevenue = currentTypeRevenue + adValue.valueMicros

                    if (!snapshot.exists()) {
                        transaction.set(docRef, mutableMapOf(
                            "totalRevenueMicros" to newRevenue,
                            typeKey to newTypeRevenue,
                            "date" to today
                        ).apply {
                            if (currentUser != null) {
                                put("unique_users", 1) // basic approximation, a better approach is updating a distinct user set
                            }
                        })
                    } else {
                        transaction.update(docRef, "totalRevenueMicros", newRevenue)
                        transaction.update(docRef, typeKey, newTypeRevenue)
                    }
                }
                
                // Track revenue per user
                currentUser?.let { userId ->
                    val userRef = firestore.collection("users").document(userId)
                        .collection("stats").document("ad_revenue")
                        
                    firestore.runTransaction { transaction ->
                        val snapshot = transaction.get(userRef)
                        val totalUserRevenue = (snapshot.getLong("totalRevenueMicros") ?: 0L) + adValue.valueMicros
                        val typeKey = "revenue_$adType"
                        val typeUserRevenue = (snapshot.getLong(typeKey) ?: 0L) + adValue.valueMicros
                        
                        if (!snapshot.exists()) {
                            transaction.set(userRef, mapOf(
                                "totalRevenueMicros" to totalUserRevenue,
                                typeKey to typeUserRevenue
                            ))
                        } else {
                            transaction.update(userRef, "totalRevenueMicros", totalUserRevenue)
                            transaction.update(userRef, typeKey, typeUserRevenue)
                        }
                    }
                }
            } catch (e: Exception) {
                // Handle error
            }
        }
    }
}

