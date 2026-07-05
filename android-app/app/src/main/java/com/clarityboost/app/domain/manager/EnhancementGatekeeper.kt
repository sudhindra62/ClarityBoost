package com.clarityboost.app.domain.manager

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.clarityboost.app.ads.AdAvailabilityMonitor
import com.clarityboost.app.domain.model.FreePassReason
import com.clarityboost.app.domain.model.GatePermission
import com.clarityboost.app.domain.repository.UserRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EnhancementGatekeeper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userRepository: UserRepository,
    private val adAvailabilityMonitor: AdAvailabilityMonitor
) {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun getPermission(userId: String): Flow<GatePermission> {
        return combine(
            userRepository.getUserProfile(userId),
            adAvailabilityMonitor.isRewardedAdReady
        ) { profile, adReady ->
            if (!isNetworkAvailable()) {
                return@combine GatePermission.FreePass(FreePassReason.OFFLINE)
            }

            val isPremium = profile?.subscriptionType == "premium"
            if (isPremium) {
                return@combine GatePermission.PremiumUnlimited
            }

            val dailyCredits = profile?.dailyCredits ?: 0
            if (dailyCredits > 0) {
                return@combine GatePermission.HasDailyCredits(dailyCredits)
            }

            val adCredits = (profile?.adRewardedCredits ?: 0) + (profile?.bonusCredits ?: 0)
            if (adCredits > 0) {
                return@combine GatePermission.HasAdCredits(adCredits)
            }

            GatePermission.WatchAdToEnhance(adReady)
        }.distinctUntilChanged().transformLatest { permission ->
            emit(permission)
            if (permission is GatePermission.WatchAdToEnhance && !permission.adReady) {
                delay(3000)
                emit(GatePermission.FreePass(FreePassReason.NO_AD_FILL))
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
