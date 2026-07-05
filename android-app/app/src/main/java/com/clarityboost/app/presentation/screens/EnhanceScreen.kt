package com.clarityboost.app.presentation.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.clarityboost.app.presentation.viewmodel.EnhanceViewModel
import com.clarityboost.app.utils.NetworkResult
import com.clarityboost.app.presentation.components.WatchAdBottomSheet
import com.clarityboost.app.presentation.viewmodel.AdState
import android.app.Activity

import com.clarityboost.app.presentation.viewmodel.UserViewModel
import com.clarityboost.app.ads.AdManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext

import com.clarityboost.app.presentation.viewmodel.RewardedAdViewModel

@Suppress("UNUSED_PARAMETER")
@Composable
fun EnhanceScreen(
    navController: NavController,
    adManager: AdManager?,
    userViewModel: UserViewModel = hiltViewModel(),
    viewModel: EnhanceViewModel = hiltViewModel(),
    rewardedAdViewModel: RewardedAdViewModel = hiltViewModel()
) {
    val selectedImageUri by viewModel.selectedImageUri.collectAsState()
    val enhancementState by viewModel.enhancementState.collectAsState()
    
    val showOutOfCreditsDialog by viewModel.showOutOfCredits.collectAsState()

    val context = LocalContext.current
    val activity = context as? ComponentActivity
    
    LaunchedEffect(Unit) {
        // Ads are loaded automatically by AdMonetizationManager on startup
    }

    // Keep track of completion count for interstitial
    // This could also be persisted in DataStore or ViewModel
    var completionCount by remember { mutableStateOf(0) }
    
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
                // Ignore if provider doesn't support it
            }
        }
        viewModel.setSelectedImage(uri)
    }

    LaunchedEffect(enhancementState) {
        if (enhancementState is NetworkResult.Success) {
            completionCount++
            if (completionCount % 3 == 0) {
                if (activity != null && adManager != null) {
                    adManager.showInterstitialAd(activity) {}
                }
            }
            if (activity != null) {
                viewModel.maybeShowRatingPrompt(activity)
            }
        }
    }

    val imageAdState by rewardedAdViewModel.imageAdState.collectAsState()
    val videoAdState by rewardedAdViewModel.videoAdState.collectAsState()

    if (showOutOfCreditsDialog) {
        WatchAdBottomSheet(
            onDismissRequest = { viewModel.dismissOutOfCredits() },
            onWatchImageAd = { 
                viewModel.dismissOutOfCredits()
                activity?.let { rewardedAdViewModel.showImageRewardedAd(it) }
            },
            onWatchVideoAd = { 
                viewModel.dismissOutOfCredits()
                activity?.let { rewardedAdViewModel.showVideoRewardedAd(it) }
            },
            onGoPremium = { 
                viewModel.dismissOutOfCredits()
                navController.navigate("subscription_screen") 
            },
            dailyCreditsRemaining = 0,
            isImageAdReady = imageAdState == AdState.READY,
            isVideoAdReady = videoAdState == AdState.READY
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "AI Quality Enhancer",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 24.dp, top = 24.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.LightGray),
            contentAlignment = Alignment.Center
        ) {
            when {
                enhancementState is NetworkResult.Success -> {
                    Image(
                        painter = rememberAsyncImagePainter((enhancementState as NetworkResult.Success<String>).data),
                        contentDescription = "Enhanced",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                selectedImageUri != null -> {
                    Image(
                        painter = rememberAsyncImagePainter(selectedImageUri),
                        contentDescription = "Original",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Text("Select an image to start")
                }
            }

            if (enhancementState is NetworkResult.Loading) {
                CircularProgressIndicator()
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (enhancementState is NetworkResult.Error) {
            Text(
                text = (enhancementState as NetworkResult.Error).message ?: "Error",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = { galleryLauncher.launch("image/*") }) {
                Text(if (selectedImageUri == null) "Select Image" else "Change Image")
            }

            if (selectedImageUri != null && enhancementState !is NetworkResult.Loading && enhancementState !is NetworkResult.Success) {
                Button(
                    onClick = { 
                        // Simplified check, normally depends on user viewmodel or state
                        viewModel.enhanceImage() 
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Enhance Now")
                }
            }
        }
    }
}
