package com.clarityboost.app.data.billing

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import com.google.firebase.Timestamp
import kotlin.time.Duration.Companion.hours

@Singleton
class BoostStatusManager @Inject constructor() {
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    
    private val _noAdsExpiry = MutableStateFlow<Timestamp?>(null)
    val noAdsExpiry: StateFlow<Timestamp?> = _noAdsExpiry.asStateFlow()
    
    private val _priorityExpiry = MutableStateFlow<Timestamp?>(null)
    val priorityExpiry: StateFlow<Timestamp?> = _priorityExpiry.asStateFlow()
    
    init {
        observeBoosts()
    }
    
    private fun observeBoosts() {
        val userId = auth.currentUser?.uid ?: return
        firestore.collection("users").document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                if (snapshot != null && snapshot.exists()) {
                    _noAdsExpiry.value = snapshot.getTimestamp("noAdsBoostExpiry")
                    _priorityExpiry.value = snapshot.getTimestamp("priorityBoostExpiry")
                }
            }
    }
    
    fun isNoAdsBoostActive(): Boolean {
        val expiry = _noAdsExpiry.value ?: return false
        return expiry.toDate().time > System.currentTimeMillis()
    }
    
    fun isPriorityBoostActive(): Boolean {
        val expiry = _priorityExpiry.value ?: return false
        return expiry.toDate().time > System.currentTimeMillis()
    }
    
    // Call this after a successful purchase of a boost
    fun applyBoost(productId: String) {
        val userId = auth.currentUser?.uid ?: return
        val currentNoAds = if (isNoAdsBoostActive()) _noAdsExpiry.value!!.toDate().time else System.currentTimeMillis()
        val currentPriority = if (isPriorityBoostActive()) _priorityExpiry.value!!.toDate().time else System.currentTimeMillis()
        
        val updateData = mutableMapOf<String, Any>()
        when (productId) {
            BillingManager.PRODUCT_BOOST_NO_ADS_1DAY -> {
                updateData["noAdsBoostExpiry"] = Timestamp(java.util.Date(currentNoAds + 24 * 60 * 60 * 1000L))
            }
            BillingManager.PRODUCT_BOOST_NO_ADS_7DAY -> {
                updateData["noAdsBoostExpiry"] = Timestamp(java.util.Date(currentNoAds + 7 * 24 * 60 * 60 * 1000L))
            }
            BillingManager.PRODUCT_BOOST_PRIORITY_1DAY -> {
                updateData["priorityBoostExpiry"] = Timestamp(java.util.Date(currentPriority + 24 * 60 * 60 * 1000L))
            }
        }
        
        if (updateData.isNotEmpty()) {
            firestore.collection("users").document(userId).update(updateData)
        }
    }
}
