package com.clarityboost.app.remoteconfig

import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import java.util.Date
import com.google.firebase.remoteconfig.FirebaseRemoteConfig

data class SeasonalOffer(
    val active: Boolean,
    val title: String,
    val discountPercent: Int,
    val expiryTimestamp: Long 
)

@Singleton
class SeasonalOfferManager @Inject constructor(
    private val remoteConfig: FirebaseRemoteConfig
) {
    private val _currentOffer = MutableStateFlow<SeasonalOffer?>(null)
    val currentOffer: StateFlow<SeasonalOffer?> = _currentOffer.asStateFlow()

    init {
        fetchOffer()
    }

    fun fetchOffer() {
        val active = remoteConfig.getBoolean("seasonal_offer_active")
        val title = remoteConfig.getString("seasonal_offer_title")
        val discount = remoteConfig.getLong("seasonal_offer_discount_percent").toInt()
        val expiry = remoteConfig.getLong("seasonal_offer_expiry") // assuming timestamp in ms

        if (active && expiry > System.currentTimeMillis()) {
            _currentOffer.value = SeasonalOffer(active, title, discount, expiry)
        } else {
            _currentOffer.value = null
        }
    }
}
