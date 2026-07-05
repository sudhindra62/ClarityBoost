package com.clarityboost.app.presentation.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.clarityboost.app.presentation.components.MaintenanceBannerComponent
import com.clarityboost.app.presentation.viewmodel.HomeViewModel
import java.util.*

import com.clarityboost.app.presentation.components.BannerAdComponent
import com.clarityboost.app.ads.AdManager
import com.clarityboost.app.presentation.viewmodel.RewardedAdViewModel
import com.clarityboost.app.presentation.viewmodel.NativeAdViewModel
import com.clarityboost.app.presentation.components.NativeCornerAdCard
import androidx.activity.ComponentActivity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
    userId: String,
    adManager: AdManager?,
    viewModel: HomeViewModel = hiltViewModel(),
    rewardedAdViewModel: RewardedAdViewModel = hiltViewModel(),
    nativeAdViewModel: NativeAdViewModel = hiltViewModel(),
    boostStatusManager: com.clarityboost.app.data.billing.BoostStatusManager = viewModel.boostStatusManager,
    billingManager: com.clarityboost.app.data.billing.BillingManager = viewModel.billingManager
) {
    val showMaintenanceBanner by viewModel.showMaintenanceBanner.collectAsState()
    var manuallyDismissed by remember { mutableStateOf(false) }

    val userProfile by viewModel.userProfile.collectAsState()
    val recentJobs by viewModel.recentJobs.collectAsState()
    val appConfig by viewModel.appConfig.collectAsState()
    
    val showBoostOffer = adManager?.showBoostOffer?.collectAsState()?.value == true

    val imageAdState by rewardedAdViewModel.imageAdState.collectAsState()
    
    // Check boots
    val noAdsExpiry by boostStatusManager.noAdsExpiry.collectAsState()
    val isNoAdsActive = boostStatusManager.isNoAdsBoostActive()
    
    val currentOffer by viewModel.seasonalOfferManager.currentOffer.collectAsState()
    
    if (showBoostOffer) {
        com.clarityboost.app.presentation.components.BoostOfferDialog(
            isVisible = true,
            onDismiss = { adManager?.dismissBoostOffer() },
            billingManager = billingManager,
            boostStatusManager = boostStatusManager
        )
    }
    val videoAdState by rewardedAdViewModel.videoAdState.collectAsState()

    val context = LocalContext.current
    val activity = context as? ComponentActivity

    LaunchedEffect(userId) {
        viewModel.initialize(userId)
    }
    
    LaunchedEffect(Unit) {
        (context.applicationContext as? com.clarityboost.app.ClarityBoostApp)?.stopColdStartTrace()
    }

    // Time-based greeting
    val calendar = Calendar.getInstance()
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 0..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    
    val displayName = userProfile?.displayName?.split(" ")?.firstOrNull() ?: "User"

    val isPremium = userProfile?.subscriptionType?.lowercase() == "premium"

    val creditBreakdown by viewModel.creditBreakdown.collectAsState()

    // Version check
    val currentVersion = "1.0.0"
    val minAppVersion = appConfig?.minimumAppVersion ?: "1.0.0"
    val needsUpdate = currentVersion < minAppVersion

    val nativeAd by nativeAdViewModel.nativeAd.collectAsState()
    val isDismissed by nativeAdViewModel.isDismissed.collectAsState()
    val showNativeAd = nativeAdViewModel.shouldShowAd("home", isPremium) && !isDismissed

    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                actions = {
                    IconButton(onClick = { /* Notifications */ }) {
                        Icon(imageVector = Icons.Default.Notifications, contentDescription = "Notifications")
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                MaintenanceBannerComponent(
                showMaintenanceBanner = showMaintenanceBanner && !manuallyDismissed,
                message = viewModel.maintenanceMessage,
                onDismiss = { manuallyDismissed = true }
            )
            
            if (needsUpdate) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Update Required", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text("A new version is available. Please update to continue.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}"))
                            context.startActivity(intent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onErrorContainer, contentColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text("Update Now")
                    }
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                // Greeting and Quick Stats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "$greeting, $displayName", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.clarityboost.app.presentation.components.CreditsDisplayComponent(
                                creditBreakdown = creditBreakdown,
                                onWatchAd = { 
                                    if (activity != null) rewardedAdViewModel.showImageRewardedAd(activity) 
                                },
                                onBuyCredits = { navController.navigate("credit_pack_screen") },
                                onGoPremium = { navController.navigate("subscription_screen") }
                            )
                            if (isPremium) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFFFFD700).copy(alpha = 0.2f)
                                ) {
                                    Text("PRO", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB8860B), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    userProfile?.let { user ->
                        com.clarityboost.app.presentation.components.StreakDisplayComponent(
                            currentStreak = user.currentStreak,
                            longestStreak = user.longestStreak
                        )
                    }
                }
                
                if (adManager != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    BannerAdComponent(adManager = adManager)
                }

                if (isNoAdsActive && noAdsExpiry != null) {
                    val remainingMs = noAdsExpiry!!.toDate().time - System.currentTimeMillis()
                    val h = remainingMs / (60 * 60 * 1000)
                    val m = (remainingMs / (60 * 1000)) % 60
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        color = Color(0xFF4CAF50).copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "No Ads: ${h}h ${m}m left",
                            color = Color(0xFF2E7D32),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                
                if (currentOffer != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    com.clarityboost.app.presentation.components.SeasonalOfferBanner(
                        offer = currentOffer,
                        onClick = { navController.navigate("subscription_screen?offer=${currentOffer?.discountPercent}") }
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
                
                // Main CTA (A/B Tested)
                Button(
                    onClick = { navController.navigate("enhance_screen") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = viewModel.homeCtaText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text("Quick Actions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                // Quick action cards row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val actions = mutableListOf(
                        QuickAction("upscale", "Upscale\nPhoto", Icons.Default.Image, listOf(Color(0xFF9C27B0), Color(0xFFE040FB))),
                        QuickAction("restore_face", "Restore\nFace", Icons.Default.Face, listOf(Color(0xFFFF9800), Color(0xFFFFCC80))),
                        QuickAction("denoise", "Remove\nNoise", Icons.Default.BlurOff, listOf(Color(0xFF2196F3), Color(0xFF64B5F6)))
                    )
                    
                    if (viewModel.featureFlagManager.isColorizeEnabled()) {
                        actions.add(QuickAction("colorize", "Colorize\nPhoto", Icons.Default.Palette, listOf(Color(0xFFE91E63), Color(0xFFF48FB1))))
                    }
                    if (viewModel.featureFlagManager.isVideoEnhancementEnabled()) {
                        actions.add(QuickAction("video_upscale", "Upscale\nVideo", Icons.Default.Videocam, listOf(Color(0xFF4CAF50), Color(0xFF81C784))))
                    }

                    actions.forEach { action ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(96.dp)
                                .clickable {
                                    navController.navigate("enhance_screen?type=${action.type}") // Pass type
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(action.colors)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(action.icon, contentDescription = "Enhance Action Icon", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(action.label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Banners for free users
                if (!isPremium) {
                    Text("Enhance More For Free", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val imageAdShimmer = animateFloatAsState(
                            targetValue = if (imageAdState == com.clarityboost.app.presentation.viewmodel.AdState.READY) 1f else 0.5f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1500),
                                repeatMode = RepeatMode.Reverse
                            )
                        ).value
                        // Card 1
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .height(80.dp)
                                .clickable {
                                    if (activity != null) rewardedAdViewModel.showImageRewardedAd(activity)
                                }
                                .alpha(if (imageAdState == com.clarityboost.app.presentation.viewmodel.AdState.LOADING) 0.5f else imageAdShimmer),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (imageAdState == com.clarityboost.app.presentation.viewmodel.AdState.LOADING) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Watch Ad", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Watch Ad", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("+2 Image Credits", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                                }
                            }
                        }
                        
                        val videoAdShimmer = animateFloatAsState(
                            targetValue = if (videoAdState == com.clarityboost.app.presentation.viewmodel.AdState.READY) 1f else 0.5f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1500),
                                repeatMode = RepeatMode.Reverse
                            )
                        ).value
                        
                        // Card 2
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .height(80.dp)
                                .clickable {
                                    if (activity != null) rewardedAdViewModel.showVideoRewardedAd(activity)
                                }
                                .alpha(if (videoAdState == com.clarityboost.app.presentation.viewmodel.AdState.LOADING) 0.5f else videoAdShimmer),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (videoAdState == com.clarityboost.app.presentation.viewmodel.AdState.LOADING) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Videocam, contentDescription = "Watch Ad", tint = MaterialTheme.colorScheme.tertiary)
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Watch Ad", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("+1 Video Credit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF673AB7), Color(0xFF9C27B0))))
                            .clickable { navController.navigate("subscription_screen") }
                            .padding(16.dp)
                    ) {
                        Column {
                            Text("Go Premium", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Unlimited enhancements, no ads, priority queue", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { navController.navigate("subscription_screen") },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF673AB7)),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Upgrade Now", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    if (!isNoAdsActive) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            var directBuyLoading by remember { mutableStateOf(false) }
                            val scope = rememberCoroutineScope()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clickable {
                                    directBuyLoading = true
                                    scope.launch {
                                        val res = billingManager.queryProductDetails(listOf(com.clarityboost.app.data.billing.BillingManager.PRODUCT_BOOST_NO_ADS_1DAY), com.android.billingclient.api.BillingClient.ProductType.INAPP)
                                        res.onSuccess { details ->
                                            details.firstOrNull()?.let { product ->
                                                activity?.let { a -> billingManager.launchBillingFlow(a, product) }
                                            }
                                        }
                                        directBuyLoading = false
                                    }
                                },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Annoyed by ads?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Text("Skip ads for today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    if (directBuyLoading) {
                                        CircularProgressIndicator(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("₹9 only", modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(32.dp))
                    } else {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }

                // Referral Share
                if (viewModel.featureFlagManager.isReferralEnabled()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val referralManager = com.clarityboost.app.engagement.ReferralShareManager(com.google.firebase.analytics.FirebaseAnalytics.getInstance(context))
                                referralManager.shareReferralLink(userProfile?.referralCode ?: "BOOST123", context)
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share Application", tint = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text("Invite Friends, Get Credits", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                Text("Share your code and get +10 bonus credits", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(32.dp))
                }

                // Recent Enhancements
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Enhancements", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { navController.navigate("history_screen") }) {
                        Text("See All")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (recentJobs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Your enhanced photos will appear here", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentJobs) { job ->
                            Box(
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { navController.navigate("history_screen") }
                            ) {
                                coil.compose.SubcomposeAsyncImage(
                                    model = job.enhancedFileUrl ?: job.originalFileUrl,
                                    contentDescription = "Subscription banner",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    loading = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        )
                                    }
                                )
                                // Type badge
                                Box(
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.6f))
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(job.enhancementType.replaceFirstChar { it.uppercase() }, color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(32.dp))
                }
            }
            
            NativeCornerAdCard(
                nativeAd = nativeAd,
                isVisible = showNativeAd,
                onDismiss = { nativeAdViewModel.dismissAd() },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            )
        }
    }
}

data class QuickAction(
    val type: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val colors: List<Color>
)
