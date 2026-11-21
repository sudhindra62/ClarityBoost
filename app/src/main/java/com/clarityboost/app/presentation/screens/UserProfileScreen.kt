package com.clarityboost.app.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.clarityboost.app.presentation.viewmodel.ProfileViewModel
import com.clarityboost.app.presentation.viewmodel.ProfileUiState
import com.clarityboost.app.presentation.viewmodel.UpdateState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import android.content.Intent
import android.widget.Toast
import com.clarityboost.app.presentation.components.SubscriptionState
import com.clarityboost.app.presentation.components.SubscriptionStatusCard
import com.clarityboost.app.presentation.components.NativeCornerAdCard
import com.clarityboost.app.presentation.viewmodel.NativeAdViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    navController: NavController,
    userId: String,
    viewModel: ProfileViewModel = hiltViewModel(),
    nativeAdViewModel: NativeAdViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val storageUsedMb by viewModel.storageUsedMb.collectAsState()
    val totalEnhancements by viewModel.totalEnhancements.collectAsState()
    val referralCode by viewModel.referralCode.collectAsState()
    val referralCount by viewModel.referralCount.collectAsState()
    val updateNameState by viewModel.updateNameState.collectAsState()
    val applyReferralState by viewModel.applyReferralState.collectAsState()
    
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    
    var isEditingName by remember { mutableStateOf(false) }
    var editedName by remember { mutableStateOf("") }
    
    var applyReferralInput by remember { mutableStateOf("") }
    
    val navigateToDebug by viewModel.navigateToDebug.collectAsState()

    LaunchedEffect(userId) {
        viewModel.loadProfile(userId)
    }

    LaunchedEffect(navigateToDebug) {
        if (navigateToDebug) {
            navController.navigate("analytics_debug_screen")
            viewModel.onDebugNavigated()
        }
    }

    LaunchedEffect(userProfile) {
        if (!isEditingName && userProfile != null) {
            editedName = userProfile?.displayName.orEmpty()
        }
    }

    LaunchedEffect(applyReferralState) {
        when (applyReferralState) {
            UpdateState.SUCCESS -> {
                Toast.makeText(context, "Referral code applied successfully!", Toast.LENGTH_SHORT).show()
                applyReferralInput = ""
            }
            UpdateState.ERROR -> {
                Toast.makeText(context, "Invalid referral code or unable to apply.", Toast.LENGTH_SHORT).show()
            }
            else -> {}
        }
    }

    LaunchedEffect(updateNameState) {
        when (updateNameState) {
            UpdateState.SUCCESS -> {
                Toast.makeText(context, "Profile name updated!", Toast.LENGTH_SHORT).show()
            }
            UpdateState.ERROR -> {
                Toast.makeText(context, "Failed to update profile name.", Toast.LENGTH_SHORT).show()
            }
            else -> {}
        }
    }

    val nativeAd by nativeAdViewModel.nativeAd.collectAsState()
    val isDismissed by nativeAdViewModel.isDismissed.collectAsState()
    val isPremium = userProfile?.subscriptionType?.lowercase() == "premium"
    val isGuest = userProfile?.userId == "guest_user" || userProfile?.userId.isNullOrEmpty() || userProfile?.email == "guest@clarityboost.app"
    val showNativeAd = nativeAdViewModel.shouldShowAd("user_profile", isPremium) && !isDismissed

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Profile") },
                actions = {
                    IconButton(onClick = { navController.navigate("settings_screen") }) {
                        Icon(imageVector = Icons.Default.Settings, contentDescription = "Settings")
                    }
                    IconButton(onClick = {
                        viewModel.logout()
                        navController.navigate("auth_screen") {
                            popUpTo("profile_screen") { inclusive = true }
                        }
                    }) {
                        Icon(imageVector = Icons.Default.ExitToApp, contentDescription = if (isGuest) "Sign In" else "Logout")
                    }
                }
            )
        }
    ) { paddingValues ->
        when (val state = uiState) {
            is ProfileUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Loading profile...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            is ProfileUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Error",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Profile Unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (state.canRetry) {
                                    Button(
                                        onClick = { viewModel.retry(userId) }
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { viewModel.loadProfile("guest_user") }
                                ) {
                                    Text("Guest Mode")
                                }
                            }
                        }
                    }
                }
            }
            is ProfileUiState.Success -> {
                val profile = state.profile
                val profileIsGuest = state.isGuest
                val profileIsPremium = profile.subscriptionType.lowercase() == "premium"
                val profileShowNativeAd = nativeAdViewModel.shouldShowAd("user_profile", profileIsPremium) && !isDismissed
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Profile Photo
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!profile.photoUrl.isNullOrEmpty()) {
                            AsyncImage(
                                model = profile.photoUrl,
                                contentDescription = "Profile Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val initials = profile.displayName.split(" ")
                                .mapNotNull { it.firstOrNull()?.toString() }
                                .take(2)
                                .joinToString("")
                                .uppercase()
                            
                            if (initials.isNotEmpty()) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.displayMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Profile Photo",
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        
                        // Edit Overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.3f))
                                .clickable {
                                    Toast.makeText(context, "Profile photo customization is available for registered cloud accounts", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Change Photo", tint = Color.White)
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    // Display Name
                    if (isEditingName) {
                        OutlinedTextField(
                            value = editedName,
                            onValueChange = { editedName = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    viewModel.updateDisplayName(userId, editedName)
                                    isEditingName = false
                                }
                            ),
                            trailingIcon = {
                                IconButton(onClick = {
                                    viewModel.updateDisplayName(userId, editedName)
                                    isEditingName = false
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Save")
                                }
                            }
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = profile.displayName.ifEmpty { "User" },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { isEditingName = true }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Name", modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Email
                    Text(
                        text = if (profileIsGuest) "Guest Mode (On-Device Processing)" else profile.email,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    val subState = if (profileIsPremium) {
                        SubscriptionState.Premium("Premium Plan", "Auto-renews next month")
                    } else {
                        SubscriptionState.Free(profile.dailyCredits)
                    }
                    
                    SubscriptionStatusCard(
                        state = subState,
                        onUpgradeClick = { navController.navigate("subscription_screen") },
                        onManageSubscriptionClick = { navController.navigate("subscription_screen") }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Credits Section
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Credits", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            val maxCredits = if (profileIsPremium) 100 else 5
                            val currentCredits = profile.dailyCredits
                            val progress = currentCredits.toFloat() / maxCredits.toFloat()
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Daily Credits")
                                Text("$currentCredits / $maxCredits")
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            )
                            if (profile.bonusCredits > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Badge(containerColor = MaterialTheme.colorScheme.tertiary) {
                                    Text("+${profile.bonusCredits} Bonus Credits", modifier = Modifier.padding(4.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { navController.navigate("credit_pack_screen") },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Buy More Credits")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Stats Section
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Statistics", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            val df = java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault())
                            val memberSince = profile.createdAt.toDate().let { df.format(it) }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$totalEnhancements", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("Enhancements", style = MaterialTheme.typography.bodySmall)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(String.format("%.1f MB", storageUsedMb), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("Storage Used", style = MaterialTheme.typography.bodySmall)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(memberSince, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                                    Text("Member Since", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Referral section
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Refer a Friend", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            if (profileIsGuest) {
                                Text("Sign in to generate your personal referral code, invite friends, and earn 50 bonus credits when they join.", style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { navController.navigate("auth_screen") },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Sign In to Unlock Cloud Referral")
                                }
                            } else {
                                Text("Share this code to get 50 bonus credits when they join.", style = MaterialTheme.typography.bodySmall)
                                
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = referralCode ?: "GUEST",
                                        onValueChange = {},
                                        readOnly = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        val codeToCopy = referralCode ?: "GUEST"
                                        clipboardManager.setText(AnnotatedString(codeToCopy))
                                        Toast.makeText(context, "Referral code copied!", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
                                    }
                                    IconButton(onClick = {
                                        val codeToShare = referralCode ?: "GUEST"
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "ClarityBoost Referral Code")
                                            putExtra(Intent.EXTRA_TEXT, "Use my ClarityBoost referral code $codeToShare to get 50 bonus credits! Download at https://clarityboost.app")
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share Referral Code"))
                                    }) {
                                        Icon(Icons.Default.Share, contentDescription = "Share")
                                    }
                                }
                                Text("Friends referred: $referralCount", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                                
                                Spacer(modifier = Modifier.height(16.dp))
                                HorizontalDivider()
                                Spacer(modifier = Modifier.height(16.dp))
                                
                                Text("Have a code?", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                                    OutlinedTextField(
                                        value = applyReferralInput,
                                        onValueChange = { applyReferralInput = it },
                                        label = { Text("Code") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(onClick = {
                                        if (applyReferralInput.isNotBlank()) {
                                            viewModel.applyReferralCode(userId, applyReferralInput.trim())
                                        } else {
                                            Toast.makeText(context, "Please enter a referral code", Toast.LENGTH_SHORT).show()
                                        }
                                    }) {
                                        Text("Apply")
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            Text("Gift Credits to a Friend", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Button(
                                onClick = { navController.navigate("gift_credits_screen") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                            ) {
                                Text("Send a Gift Card")
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))

                    // Account Section
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Account Configuration", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            TextButton(onClick = { navController.navigate("settings_screen") }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    Text("All Settings", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            TextButton(onClick = { navController.navigate("notification_settings_screen") }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    Text("Notification Settings", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            TextButton(onClick = { navController.navigate("storage_settings_screen") }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    Text("Storage & Cache", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            TextButton(onClick = { navController.navigate("privacy_settings_screen") }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    Text("Privacy & Data", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            TextButton(onClick = { navController.navigate("in_app_web_view_screen?url=file:///android_asset/legal/PrivacyPolicy.html&title=Privacy%20Policy") }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    Text("Privacy Policy", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            TextButton(onClick = { navController.navigate("in_app_web_view_screen?url=file:///android_asset/legal/TermsOfService.html&title=Terms%20of%20Service") }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    Text("Terms of Service", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            TextButton(onClick = { navController.navigate("delete_account_screen") }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                    Text("Delete Account", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    if (profileIsGuest) {
                        Button(
                            onClick = { navController.navigate("auth_screen") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Sign In / Create Account")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.logout() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Log Out")
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Text(
                        text = "App Version ${com.clarityboost.app.BuildConfig.VERSION_NAME} (${com.clarityboost.app.BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { viewModel.onVersionTapped() }
                    )
                    
                    Spacer(modifier = Modifier.height(32.dp))
                    }
                }
                
                NativeCornerAdCard(
                    nativeAd = nativeAd,
                    isVisible = profileShowNativeAd,
                    onDismiss = { nativeAdViewModel.dismissAd() },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                )
            }
        }
    }
}
}
