package com.clarityboost.app.presentation.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.clarityboost.app.presentation.viewmodel.EnhanceViewModel
import com.clarityboost.app.utils.NetworkResult
import com.clarityboost.app.presentation.components.WatchAdBottomSheet
import com.clarityboost.app.presentation.viewmodel.AdState
import com.clarityboost.app.presentation.viewmodel.UserViewModel
import com.clarityboost.app.ads.AdManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import com.clarityboost.app.presentation.components.ZoomableImage
import com.clarityboost.app.presentation.viewmodel.RewardedAdViewModel
import com.clarityboost.app.domain.model.EnhancementType

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UNUSED_PARAMETER")
@Composable
fun EnhanceScreen(
    navController: NavController,
    adManager: AdManager?,
    initialType: String? = null,
    userViewModel: UserViewModel = hiltViewModel(),
    viewModel: EnhanceViewModel = hiltViewModel(),
    rewardedAdViewModel: RewardedAdViewModel = hiltViewModel()
) {
    val selectedImageUri by viewModel.selectedImageUri.collectAsState()
    val enhancementState by viewModel.enhancementState.collectAsState()
    val processingJobId by viewModel.processingJobId.collectAsState()
    val selectedType by viewModel.selectedType.collectAsState()
    val showOutOfCreditsDialog by viewModel.showOutOfCredits.collectAsState()

    val context = LocalContext.current
    val activity = context as? ComponentActivity

    LaunchedEffect(initialType) {
        if (initialType != null) {
            val mapped = try {
                EnhancementType.fromFeatureId(initialType.lowercase())
            } catch (_: Exception) {
                when (initialType.lowercase()) {
                    "face_restore", "restore_face" -> EnhancementType.FACE_RESTORE
                    "upscale", "upscale_4x" -> EnhancementType.UPSCALE
                    "denoise", "remove_noise" -> EnhancementType.DENOISE
                    else -> EnhancementType.AUTO
                }
            }
            viewModel.setSelectedType(mapped)
        }
    }

    var completionCount by remember { mutableIntStateOf(0) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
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

    LaunchedEffect(processingJobId) {
        processingJobId?.let { jobId ->
            viewModel.onProcessingNavigationHandled()
            navController.navigate("processing/$jobId")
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Quality Enhancer", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (navController.previousBackStackEntry != null) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Main Preview or Image Picker Card
            if (selectedImageUri == null) {
                Card(
                    onClick = {
                        galleryLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            modifier = Modifier.size(72.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Select Photo",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Choose an image to enhance",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Supports portraits, landscapes, low-res & group photos",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                galleryLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Browse Gallery")
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                ) {
                    ZoomableImage(
                        model = selectedImageUri!!,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Zoom tip badge
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "Pinch or double-tap to zoom",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    // Change photo button
                    FilledTonalButton(
                        onClick = {
                            galleryLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.65f),
                            contentColor = Color.White
                        )
                    ) {
                        Text("Change", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Enhancement Mode Selection
            Text(
                text = "Enhancement Mode",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            val modes = listOf(
                Triple(
                    EnhancementType.AUTO,
                    "All-in-One",
                    "Face restoration + 4x neural upscaling (Best for all photos)"
                ),
                Triple(
                    EnhancementType.UPSCALE,
                    "Ultra 4x Super-Res",
                    "Pure Real-ESRGAN 4x super-resolution"
                ),
                Triple(
                    EnhancementType.FACE_RESTORE,
                    "Face Focus",
                    "GFPGAN portrait restoration preserving details"
                ),
                Triple(
                    EnhancementType.DENOISE,
                    "Remove Noise",
                    "Adaptive noise reduction and bilateral smoothing"
                )
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                modes.forEach { (type, title, description) ->
                    val isSelected = selectedType == type
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setSelectedType(type) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { viewModel.setSelectedType(type) }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (type == EnhancementType.AUTO) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text("Recommended", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (enhancementState is NetworkResult.Error) {
                Text(
                    text = (enhancementState as NetworkResult.Error).message ?: "Error",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            // Enhance CTA Button
            Button(
                onClick = { 
                    viewModel.startProductionEnhancement(selectedType)
                },
                enabled = selectedImageUri != null && enhancementState !is NetworkResult.Loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                if (enhancementState is NetworkResult.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Enhancing...", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedImageUri == null) "Select Image First" else "Enhance Now",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
