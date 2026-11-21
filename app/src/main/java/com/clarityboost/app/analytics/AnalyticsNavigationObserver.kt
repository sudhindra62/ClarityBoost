package com.clarityboost.app.analytics

import androidx.navigation.NavController
import androidx.navigation.NavDestination
import com.clarityboost.app.analytics.AnalyticsEvent.ScreenView
import com.clarityboost.app.error.CrashReporter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalyticsNavigationObserver @Inject constructor(
    private val analyticsManager: AnalyticsManager,
    private val sessionTracker: SessionTracker,
    private val crashReporter: CrashReporter
) : NavController.OnDestinationChangedListener {

    override fun onDestinationChanged(
        controller: NavController,
        destination: NavDestination,
        arguments: android.os.Bundle?
    ) {
        val route = destination.route ?: return
        val screenName = mapRouteToScreenName(route)
        val screenClass = route

        analyticsManager.logEvent(
            ScreenView(
                screenName = screenName,
                screenClass = screenClass
            )
        )

        sessionTracker.incrementScreenView()
        crashReporter.setCustomKey("last_screen", screenName)
    }

    private fun mapRouteToScreenName(route: String): String {
        return when {
            route.startsWith("splash") -> "Splash Screen"
            route.startsWith("onboarding") -> "Onboarding"
            route.startsWith("auth") -> "Authentication"
            route.startsWith("home") -> "Home"
            route.startsWith("enhance") -> "Enhancement Selection"
            route.startsWith("result/") -> "Enhancement Result"
            route.startsWith("history") -> "History"
            route.startsWith("profile") -> "Profile"
            route.startsWith("subscription") -> "Subscription"
            route.startsWith("credits") -> "Credit Packs"
            route.startsWith("storage") -> "Storage Settings"
            route.startsWith("notification_settings") -> "Notification Settings"
            else -> route // Fallback to route name
        }
    }
}
