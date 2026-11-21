package com.clarityboost.app.navigation

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.navigation.NavController
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

sealed class DeepLinkDestination {
    data class Result(val jobId: String) : DeepLinkDestination()
    object Enhance : DeepLinkDestination()
    object Credits : DeepLinkDestination()
    object Subscription : DeepLinkDestination()
    object History : DeepLinkDestination()
    object Profile : DeepLinkDestination()
    object Storage : DeepLinkDestination()
    data class Promo(val promoId: String) : DeepLinkDestination()
}

@Singleton
class DeepLinkHandler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val analytics by lazy { FirebaseAnalytics.getInstance(context) }
    fun parseDeepLink(uri: Uri): DeepLinkDestination? {
        val scheme = uri.scheme
        val host = uri.host ?: return null
        val pathSegments = uri.pathSegments

        if (scheme == "aienhancer" || scheme == "clarityboost" || (scheme == "https" && (host == "aienhancer.app" || host == "clarityboost.app"))) {
            return when {
                (host == "result" || host == "result_screen") && pathSegments.isNotEmpty() -> DeepLinkDestination.Result(pathSegments[0])
                host == "enhance" || host == "enhance_selection" || host == "enhance_screen" -> DeepLinkDestination.Enhance
                host == "credits" || host == "credit_pack_screen" -> DeepLinkDestination.Credits
                host == "subscription" || host == "subscription_screen" -> DeepLinkDestination.Subscription
                host == "history" || host == "history_screen" -> DeepLinkDestination.History
                host == "profile" || host == "profile_screen" -> DeepLinkDestination.Profile
                host == "storage" || host == "settings_screen" -> DeepLinkDestination.Storage
                (host == "promo" || host == "promo_screen") && pathSegments.isNotEmpty() -> DeepLinkDestination.Promo(pathSegments[0])
                
                // For HTTPs links where the path is the route instead of host
                scheme == "https" && pathSegments.isNotEmpty() -> {
                    when (pathSegments[0]) {
                        "result", "result_screen" -> if (pathSegments.size > 1) DeepLinkDestination.Result(pathSegments[1]) else null
                        "enhance", "enhance_selection", "enhance_screen" -> DeepLinkDestination.Enhance
                        "credits", "credit_pack_screen" -> DeepLinkDestination.Credits
                        "subscription", "subscription_screen" -> DeepLinkDestination.Subscription
                        "history", "history_screen" -> DeepLinkDestination.History
                        "profile", "profile_screen" -> DeepLinkDestination.Profile
                        "storage", "settings_screen" -> DeepLinkDestination.Storage
                        "promo", "promo_screen" -> if (pathSegments.size > 1) DeepLinkDestination.Promo(pathSegments[1]) else null
                        else -> null
                    }
                }
                else -> null
            }
        }
        return null
    }

    fun parseRoute(route: String): DeepLinkDestination? {
        val cleanRoute = route.trim().trimStart('/')
        if (cleanRoute.isEmpty()) return null
        return if (cleanRoute.startsWith("http://") || cleanRoute.startsWith("https://") || cleanRoute.contains("://")) {
            parseDeepLink(Uri.parse(cleanRoute))
        } else {
            parseDeepLink(Uri.parse("clarityboost://$cleanRoute"))
        }
    }

    fun navigateTo(destination: DeepLinkDestination, navController: NavController) {
        val eventBundle = Bundle()
        var destString = ""
        
        try {
            when (destination) {
                is DeepLinkDestination.Result -> {
                    destString = "result"
                    eventBundle.putString("job_id", destination.jobId)
                    navController.navigate("result/${destination.jobId}")
                }
                is DeepLinkDestination.Enhance -> {
                    destString = "enhance_selection"
                    navController.navigate("enhance_selection")
                }
                is DeepLinkDestination.Credits -> {
                    destString = "credit_pack_screen"
                    navController.navigate("credit_pack_screen")
                }
                is DeepLinkDestination.Subscription -> {
                    destString = "subscription_screen"
                    navController.navigate("subscription_screen")
                }
                is DeepLinkDestination.History -> {
                    destString = "history_screen"
                    navController.navigate("history_screen")
                }
                is DeepLinkDestination.Profile -> {
                    destString = "profile_screen"
                    navController.navigate("profile_screen")
                }
                is DeepLinkDestination.Storage -> {
                    destString = "settings_screen"
                    navController.navigate("settings_screen")
                }
                is DeepLinkDestination.Promo -> {
                    destString = "promo"
                    eventBundle.putString("promo_id", destination.promoId)
                    navController.navigate("promo_screen/${destination.promoId}")
                }
            }
            
            eventBundle.putString("destination", destString)
            analytics.logEvent("deep_link_opened", eventBundle)
        } catch (e: Exception) {
            e.printStackTrace()
            // Gracefully handle missing routes
        }
    }
}
