package com.clarityboost.app.presentation.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.clarityboost.app.presentation.components.BeforeAfterSlider
import com.clarityboost.app.presentation.components.InlineVideoPlayer
import com.clarityboost.app.presentation.viewmodel.DownloadState
import com.clarityboost.app.presentation.viewmodel.JobUiState
import com.clarityboost.app.presentation.viewmodel.ResultViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

import com.clarityboost.app.presentation.components.WatermarkRemovalBanner
import com.clarityboost.app.presentation.components.InterstitialPromptBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    navController: NavController,
    jobId: String,
    viewModel: ResultViewModel = hiltViewModel()
) {
    val jobState by viewModel.jobState.collectAsState()
    val downloadState by viewModel.downloadState.collectAsState()
    val showPrompt by viewModel.smartInterstitialManager.showPrompt.collectAsState()
    val hasWatermarkRemoved by viewModel.hasWatermarkRemoved.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    LaunchedEffect(jobId) {
        viewModel.loadJob(jobId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Enhancement Result") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (jobState is JobUiState.Completed) {
                        val job = (jobState as JobUiState.Completed).job
                        IconButton(onClick = { viewModel.toggleFavorite(jobId, job.isFavorited) }) {
                            Icon(
                                imageVector = if (job.isFavorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (job.isFavorited) Color.Red else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Trigger interstitial ad when saved successfully
            LaunchedEffect(downloadState) {
                if (downloadState is DownloadState.SAVED) {
                    // activity is already defined above
                    if (activity != null) {
                        viewModel.adManager.showInterstitialAd(activity) {}
                    }
                }
            }
            when (jobState) {
                is JobUiState.Loading -> {
                    Spacer(modifier = Modifier.height(100.dp))
                    CircularProgressIndicator()
                }
                is JobUiState.Processing -> {
                    // We shouldn't see this anymore because of ProcessingProgressScreen
                    Spacer(modifier = Modifier.height(100.dp))
                    CircularProgressIndicator()
                }
                is JobUiState.Completed -> {
                    val completedState = jobState as JobUiState.Completed
                    val job = completedState.job

                    // Celebration Sparkles
                    com.clarityboost.app.presentation.components.CelebrationSparkles()

                    // Before/After Area
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(400.dp)
                            .padding(16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    ) {
                        if (job.fileType == "video") {
                            InlineVideoPlayer(
                                uri = android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            BeforeAfterSlider(
                                beforeImageUrl = if (job.isLocalJob && job.originalLocalUri != null) job.originalLocalUri else job.originalFileUrl,
                                afterImageUrl = if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: "",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        
                        // Quality Badge
                        com.clarityboost.app.presentation.screens.components.EnhancementQualityBadge(
                            fileType = job.fileType,
                            enhancementType = job.enhancementType,
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        )
                    }

                    // Stats Strip
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        val enhancementBadgeText = when (job.enhancementType.uppercase()) {
                            "AUTO" -> "Auto Enhanced"
                            "SHARPEN" -> "Sharpened"
                            "DENOISE" -> "Denoised"
                            "UPSCALE_2X" -> "2x Upscaled"
                            "UPSCALE_4X" -> "4x Super Res"
                            "COLORIZE" -> "Colorized"
                            "RESTORE_FACE" -> "Face Restored"
                            "HDR_BOOST" -> "HDR Boosted"
                            "LOW_LIGHT" -> "Low Light Enhanced"
                            "PORTRAIT_ENHANCE" -> "Portrait Enhanced"
                            else -> job.enhancementType.replace("_", " ").lowercase().split(" ").joinToString(" ") { word ->
                                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
                            }
                        }

                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val processingTimeSec = (job.processingTimeMs ?: 0L) / 1000
                                Text(
                                    text = "⚡ Enhanced in ${if (processingTimeSec > 0) processingTimeSec else 1}s", 
                                    style = MaterialTheme.typography.bodyMedium, 
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = enhancementBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Lock, 
                                    contentDescription = null, 
                                    modifier = Modifier.size(16.dp), 
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "🔒 Processed on your device", 
                                    style = MaterialTheme.typography.bodySmall, 
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Action Buttons
                    Button(
                        onClick = { if (job.isLocalJob) { android.widget.Toast.makeText(context, "Saved to device gallery (Pictures/ClarityBoost)", android.widget.Toast.LENGTH_SHORT).show() } else { viewModel.downloadToGallery(currentUser?.uid ?: "", job.fileType == "video", job.isLocalJob) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        when (downloadState) {
                            is DownloadState.DOWNLOADING -> {
                                val progress = (downloadState as DownloadState.DOWNLOADING).progress
                                Text("Downloading... $progress%")
                            }
                            is DownloadState.SAVED -> {
                                Text("Saved to Gallery \u2713") // Checkmark
                            }
                            is DownloadState.ERROR -> {
                                Text("Error, Try Again")
                            }
                            else -> {
                                Text(if (job.isLocalJob) "Saved in Photos / Gallery \u2713" else "Download to Gallery")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    
                    if (!hasWatermarkRemoved && !viewModel.adManager.isPremiumUser.collectAsState(initial = false).value) {
                        WatermarkRemovalBanner(
                            billingManager = viewModel.billingManager,
                            onPurchaseSuccess = { viewModel.checkUserWatermarkStatus() }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    OutlinedButton(
                        onClick = { viewModel.shareImage(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context, job.fileType == "video") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        Text("Share")
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { viewModel.shareToWhatsApp(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Text("WhatsApp")
                        }

                        Button(
                            onClick = { viewModel.shareToInstagram(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                            contentPadding = PaddingValues(),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .background(
                                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFFf09433), Color(0xFFe6683c), 
                                            Color(0xFFdc2743), Color(0xFFcc2366), 
                                            Color(0xFFbc1888)
                                        )
                                    ),
                                    shape = RoundedCornerShape(50)
                                )
                        ) {
                            Text("Instagram")
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    TextButton(onClick = { 
                        navController.navigate("enhance_selection") {
                            popUpTo("home_screen")
                        }
                    }) {
                        Text("Enhance Another Image")
                    }
                    
                    Spacer(modifier = Modifier.height(32.dp))
                }
                is JobUiState.Failed -> {
                    val failedState = jobState as JobUiState.Failed
                    
                    Spacer(modifier = Modifier.height(60.dp))
                    
                    // Error illustration placeholder
                    Box(modifier = Modifier.size(150.dp).background(Color.Red.copy(alpha = 0.2f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        Text("!", style = MaterialTheme.typography.displayLarge, color = Color.Red)
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Text(
                        text = "Enhancement Failed",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = failedState.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    
                    Spacer(modifier = Modifier.height(48.dp))
                    
                    Button(
                        onClick = { viewModel.retryJob() },
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)
                    ) {
                        Text("Try Again")
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedButton(
                        onClick = { 
                            val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                data = android.net.Uri.parse("mailto:support@clarityboost.com")
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "Support Request - Job $jobId")
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)
                    ) {
                        Text("Contact Support")
                    }
                }
            } // Close when
            } // Close Column
            
            InterstitialPromptBanner(
                isVisible = showPrompt,
                onWatchClick = {
                    if (activity != null) {
                        viewModel.smartInterstitialManager.showAd(activity)
                    }
                },
                onDismissClick = {
                    viewModel.smartInterstitialManager.dismissPrompt()
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
