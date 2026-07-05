package com.clarityboost.app.analytics

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdOptimizationAdvisor @Inject constructor() {
    private val firestore = FirebaseFirestore.getInstance()

    // For simplicity, these metrics would normally be pulled from an analytics aggregate endpoint.
    // Here we pass them in or calculate them.
    fun runOptimizationAnalysis(
        rewardedAdCompletionRate: Float,
        nativeAdCtr: Float,
        appOpenAdSkipRate: Float,
        bannerEcpmInr: Float
    ) {
        val recommendations = mutableListOf<String>()

        if (rewardedAdCompletionRate < 0.50f) {
            recommendations.add("Rewarded Ad completion rate is below 50% ($rewardedAdCompletionRate). Suggest reducing ad frequency or improving reward value.")
        }

        if (nativeAdCtr < 0.005f) { // 0.5%
            recommendations.add("Native Ad CTR is low ($nativeAdCtr). Suggest repositioning the native ad or updating its style.")
        }

        if (appOpenAdSkipRate > 0.80f) {
            recommendations.add("App Open Ad skip rate is high ($appOpenAdSkipRate). Suggest reducing frequency to every 6 hours.")
        }

        if (bannerEcpmInr < 20.0f) {
            recommendations.add("Banner eCPM is below ₹20 ($bannerEcpmInr). Suggest enabling more mediation networks like AppLovin or Meta.")
        }

        if (recommendations.isNotEmpty()) {
            logRecommendations(recommendations)
        }
    }

    private fun logRecommendations(recommendations: List<String>) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val data = hashMapOf(
                    "timestamp" to System.currentTimeMillis(),
                    "recommendations" to recommendations
                )
                firestore.collection("admin").document("ad_recommendations")
                    .set(data)
            } catch (e: Exception) {
                // Ignore error in logging
            }
        }
    }
}
