package com.clarityboost.app.navigation

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.clarityboost.app.presentation.components.BottomNavBar
import com.clarityboost.app.presentation.screens.AuthScreen
import com.clarityboost.app.presentation.screens.EnhanceScreen
import com.clarityboost.app.presentation.screens.ForgotPasswordScreen
import com.clarityboost.app.presentation.screens.HistoryScreen
import com.clarityboost.app.presentation.screens.HomeScreen
import com.clarityboost.app.presentation.screens.OnboardingScreen
import com.clarityboost.app.presentation.screens.enhancement.EnhancementSelectionScreen
import com.clarityboost.app.presentation.screens.ResultScreen
import com.clarityboost.app.presentation.screens.SettingsScreen
import com.clarityboost.app.presentation.screens.SplashScreen
import com.clarityboost.app.presentation.screens.SubscriptionScreen
import com.clarityboost.app.presentation.screens.CreditPackScreen
import com.clarityboost.app.presentation.screens.UserProfileScreen
import com.clarityboost.app.presentation.screens.AnalyticsDebugScreen
import com.clarityboost.app.presentation.viewmodel.UserViewModel
import com.clarityboost.app.presentation.settings.NotificationSettingsScreen

import com.clarityboost.app.presentation.components.OfflineBannerComponent
import com.clarityboost.app.presentation.viewmodel.NetworkViewModel
import com.clarityboost.app.utils.NetworkStatus
import androidx.compose.foundation.layout.Column

import com.clarityboost.app.ads.AdManager

@Composable
fun NavGraph(
    navController: NavHostController = rememberNavController(),
    adManager: AdManager? = null
) {
    val userViewModel: UserViewModel = hiltViewModel()
    val networkViewModel: NetworkViewModel = hiltViewModel()
    
    val remainingCredits by userViewModel.remainingCredits.collectAsState()
    val networkStatus by networkViewModel.networkStatus.collectAsState()
    
    val userProfile by userViewModel.userProfile.collectAsState()
    val userId = userProfile?.userId ?: ""
    
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    androidx.compose.runtime.LaunchedEffect(currentRoute) {
        if (currentRoute != null) {
            com.clarityboost.app.navigation.RouteTracker.updateRoute(currentRoute)
        }
    }

    val bottomBarRoutes = listOf("home_screen", "enhance_screen", "history_screen", "profile_screen")
    val showBottomBar = currentRoute?.let { route ->
        bottomBarRoutes.any { route.startsWith(it) }
    } ?: false

    val isPremium = userProfile?.subscriptionType?.lowercase() == "premium"

    Scaffold(
        topBar = {
            OfflineBannerComponent(networkStatus = networkStatus)
        },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    if (adManager != null && !isPremium) {
                        com.clarityboost.app.presentation.components.BannerAdComponent(adManager = adManager)
                    }
                    BottomNavBar(navController = navController, hasCredits = remainingCredits > 0)
                }
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navController, 
            startDestination = "splash_screen",
            modifier = Modifier.padding(paddingValues),
            enterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) },
            exitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)) },
            popEnterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) },
            popExitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)) }
        ) {
            composable("splash_screen") {
                SplashScreen(navController = navController)
            }
            composable("onboarding_screen") {
                OnboardingScreen(navController = navController)
            }
            composable("auth_screen") {
                AuthScreen(navController = navController)
            }
            composable("forgot_password_screen") {
                ForgotPasswordScreen(navController = navController)
            }
            composable("home_screen") {
                HomeScreen(navController = navController, userId = userId, adManager = adManager)
            }
            composable("profile_screen") {
                UserProfileScreen(navController = navController, userId = userId)
            }
            composable("history_screen") {
                HistoryScreen(navController = navController, userId = userId, isPremium = isPremium)
            }
            composable("gift_credits_screen") {
                com.clarityboost.app.presentation.screens.GiftCreditsScreen(navController = navController)
            }
            composable(
                route = "enhance_screen?type={type}",
                arguments = listOf(navArgument("type") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                })
            ) { _ ->
                // val type = backStackEntry.arguments?.getString("type")
                EnhanceScreen(navController = navController, adManager = adManager) // Pass type to EnhanceScreen when it's implemented if needed
            }
            composable(
                route = "enhance_selection",
                deepLinks = listOf(navDeepLink { uriPattern = "clarityboost://enhance_selection" })
            ) {
                EnhancementSelectionScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onJobSubmitted = { jobId ->
                        navController.navigate("processing/$jobId") {
                            popUpTo(navController.graph.findStartDestination().id)
                        }
                    }
                )
            }
            composable("settings_screen") {
                SettingsScreen(navController = navController)
            }
            composable("notification_settings_screen") {
                NotificationSettingsScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable("privacy_settings_screen") {
                com.clarityboost.app.presentation.settings.PrivacySettingsScreen(navController = navController)
            }
            composable("delete_account_screen") {
                com.clarityboost.app.presentation.screens.settings.DeleteAccountScreen(navController = navController)
            }
            composable(
                route = "in_app_web_view_screen?url={url}&title={title}",
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val url = backStackEntry.arguments?.getString("url") ?: ""
                val title = backStackEntry.arguments?.getString("title") ?: "Legal"
                com.clarityboost.app.presentation.screens.settings.InAppWebViewScreen(
                    navController = navController,
                    url = url,
                    title = title
                )
            }
            composable(
                route = "subscription_screen",
                deepLinks = listOf(navDeepLink { uriPattern = "clarityboost://subscription_screen" })
            ) {
                SubscriptionScreen(
                    onBack = { navController.popBackStack() },
                    onRestorePurchases = { /* Handle restore */ }
                )
            }
            composable(
                route = "credit_pack_screen",
                deepLinks = listOf(navDeepLink { uriPattern = "clarityboost://credit_pack_screen" })
            ) {
                CreditPackScreen(
                    onBack = { navController.popBackStack() },
                    onPurchaseCreditPack = { _ -> 
                        // Implementation handled later, or connect to ViewModel 
                    }
                )
            }
            composable("analytics_debug_screen") {
                AnalyticsDebugScreen(navController = navController)
            }
            composable("admin_revenue_screen") {
                com.clarityboost.app.presentation.screens.AdminRevenueScreen(navController = navController)
            }
            composable(
                route = "processing/{jobId}",
                arguments = listOf(navArgument("jobId") { type = NavType.StringType })
            ) { backStackEntry ->
                val jobId = backStackEntry.arguments?.getString("jobId") ?: ""
                com.clarityboost.app.presentation.screens.ProcessingProgressScreen(navController = navController, jobId = jobId)
            }
            composable(
                route = "result/{jobId}",
                arguments = listOf(navArgument("jobId") { type = NavType.StringType }),
                deepLinks = listOf(navDeepLink {
                    uriPattern = "clarityboost://result/{jobId}"
                    action = Intent.ACTION_VIEW
                })
            ) { backStackEntry ->
                val jobId = backStackEntry.arguments?.getString("jobId") ?: ""
                ResultScreen(navController = navController, jobId = jobId)
            }
        }
    }
}
