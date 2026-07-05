package com.clarityboost.app.presentation

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import com.clarityboost.app.navigation.DeepLinkHandler
import com.clarityboost.app.navigation.NavGraph
import com.clarityboost.app.navigation.PendingDeepLinkViewModel
import com.clarityboost.app.notification.NotificationPermissionManager
import com.clarityboost.app.ui.theme.ClarityBoostTheme
import com.clarityboost.app.ads.AdManager
import com.clarityboost.app.notification.FcmTokenManager
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var adManager: AdManager

    @Inject
    lateinit var fcmTokenManager: FcmTokenManager

    @Inject
    lateinit var notificationPermissionManager: NotificationPermissionManager

    @Inject
    lateinit var deepLinkHandler: DeepLinkHandler

    @Inject
    lateinit var adAvailabilityMonitor: com.clarityboost.app.ads.AdAvailabilityMonitor

    @Inject
    lateinit var appUpdateManager: com.clarityboost.app.engagement.AppUpdateManager

    @Inject
    lateinit var dailyStreakManager: com.clarityboost.app.engagement.DailyStreakManager

    @Inject
    lateinit var dataStoreManager: com.clarityboost.app.data.local.AppPreferencesManager

    private val pendingDeepLinkViewModel: PendingDeepLinkViewModel by viewModels()

    private lateinit var consentInformation: ConsentInformation

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            installSplashScreen()
            super.onCreate(savedInstanceState)
        } catch (e: Exception) {
            throw e
        }

        try {
            
            handleDeepLinkIntent(intent)
            
            requestConsentInfoUpdate()

            lifecycleScope.launch {
                appUpdateManager.checkForUpdates(this@MainActivity)
            }

            setContent {
                ClarityBoostTheme {
                    var showPermissionDialog by remember { mutableStateOf(false) }
                    val permissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission(),
                        onResult = { _ ->
                            // Logging or analytics can be added here
                        }
                    )

                    LaunchedEffect(Unit) {
                        try {
                            if (notificationPermissionManager.shouldAskForPermission(this@MainActivity)) {
                                if (notificationPermissionManager.shouldShowRationale(this@MainActivity)) {
                                    showPermissionDialog = true
                                } else {
                                    notificationPermissionManager.requestNotificationPermission(permissionLauncher)
                                }
                            }
                        } catch (e: Exception) { e.printStackTrace() }
                    }

                    if (showPermissionDialog) {
                        com.clarityboost.app.notification.NotificationPermissionDialog(
                            showDialog = true,
                            onConfirm = {
                                showPermissionDialog = false
                                lifecycleScope.launch {
                                    notificationPermissionManager.requestNotificationPermission(permissionLauncher)
                                }
                            },
                            onDismiss = {
                                showPermissionDialog = false
                            }
                        )
                    }

                    com.clarityboost.app.engagement.WhatsNewDialog(dataStoreManager) { }
                    
                    com.clarityboost.app.presentation.dialogs.BatteryWhitelistDialog(
                        this@MainActivity, 
                        dataStoreManager
                    ) { }

                    var streakMilestone by remember { mutableStateOf<com.clarityboost.app.engagement.StreakMilestone?>(null) }
                    LaunchedEffect(Unit) {
                        val milestone = dailyStreakManager.checkAndUpdateStreak()
                        if (milestone != null) {
                            streakMilestone = milestone
                        }
                    }

                    if (streakMilestone != null) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { streakMilestone = null },
                            title = { androidx.compose.material3.Text("Streak Milestone Reached! \uD83D\uDD25") },
                            text = { androidx.compose.material3.Text("You've reached a ${streakMilestone!!.days}-day streak! You earned ${streakMilestone!!.bonusCredits} bonus credits.") },
                            confirmButton = {
                                androidx.compose.material3.Button(onClick = { streakMilestone = null }) {
                                    androidx.compose.material3.Text("Awesome!")
                                }
                            }
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                            val navController = androidx.navigation.compose.rememberNavController()
                            
                            var currentUser by remember { 
                                mutableStateOf(
                                    try {
                                        FirebaseAuth.getInstance().currentUser
                                    } catch (e: Throwable) {
                                        null
                                    }
                                ) 
                            }
                            DisposableEffect(Unit) {
                                val authStateListener = FirebaseAuth.AuthStateListener { auth ->
                                    currentUser = auth.currentUser
                                }
                                try {
                                    FirebaseAuth.getInstance().addAuthStateListener(authStateListener)
                                } catch (e: Throwable) {
                                    e.printStackTrace()
                                }
                                onDispose { 
                                    try {
                                        FirebaseAuth.getInstance().removeAuthStateListener(authStateListener) 
                                    } catch (e: Throwable) {
                                        e.printStackTrace()
                                    }
                                }
                            }
                            
                            val pendingLink by pendingDeepLinkViewModel.pendingDeepLink.collectAsState()
                            
                            LaunchedEffect(currentUser, pendingLink) {
                                if (currentUser != null && pendingLink != null) {
                                    val destination = pendingDeepLinkViewModel.consumePendingDeepLink()
                                    if (destination != null) {
                                        deepLinkHandler.navigateTo(destination, navController)
                                    }
                                }
                            }

                            NavGraph(navController = navController, adManager = adManager)
                            com.clarityboost.app.notification.InAppNotificationBanner(navController = navController)
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            throw e
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent?.let { handleDeepLinkIntent(it) }
    }

    private fun handleDeepLinkIntent(intent: Intent) {
        val uri = intent.data ?: return
        val destination = deepLinkHandler.parseDeepLink(uri)
        if (destination != null) {
            pendingDeepLinkViewModel.setPendingDeepLink(destination)
        }
    }

    private fun requestConsentInfoUpdate() {
        try {
            val debugSettings = ConsentDebugSettings.Builder(this)
                .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                .addTestDeviceHashedId("TEST-DEVICE-HASHED-ID")
                .build()
                
            val params = ConsentRequestParameters.Builder()
                .setConsentDebugSettings(debugSettings)
                .build()
                
            consentInformation = UserMessagingPlatform.getConsentInformation(this)
            consentInformation.requestConsentInfoUpdate(
                this,
                params,
                {
                    try {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(
                            this@MainActivity
                        ) { loadAndShowError ->
                            if (loadAndShowError != null) {
                                Log.w("MainActivity", "${loadAndShowError.errorCode}: ${loadAndShowError.message}")
                            }
                            try {
                                if (consentInformation.canRequestAds()) {
                                    adManager.initialize(this@MainActivity, lifecycleScope)
                                }
                            } catch (e: Throwable) {
                                e.printStackTrace()
                            }
                        }
                    } catch (e: Throwable) {
                        e.printStackTrace()
                    }
                },
                { requestConsentError ->
                    Log.w("MainActivity", "${requestConsentError.errorCode}: ${requestConsentError.message}")
                }
            )
            
            if (consentInformation.canRequestAds()) {
                adManager.initialize(this, lifecycleScope)
                adAvailabilityMonitor.preloadNow()
            }
        } catch (e: Throwable) {
            Log.e("MainActivity", "Failed to update consent info or initialize ads", e)
            // Safe fallback initialization for AdManager
            try {
                adManager.initialize(this, lifecycleScope)
                adAvailabilityMonitor.preloadNow()
            } catch (ex: Throwable) {
                ex.printStackTrace()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            val userId = FirebaseAuth.getInstance().currentUser?.uid
            if (userId != null) {
                lifecycleScope.launch {
                    fcmTokenManager.checkAndRefreshIfStale(userId)
                }
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }
}
