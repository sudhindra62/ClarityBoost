package com.clarityboost.app.presentation.screens.enhancement

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.model.Quality
import com.clarityboost.app.domain.model.VideoEnhancementType
import com.clarityboost.app.presentation.components.InlineVideoPlayer
import com.clarityboost.app.presentation.components.ZoomableImage
import com.clarityboost.app.presentation.ui.screens.components.EnhancementGateScreen
import com.clarityboost.app.presentation.viewmodel.EnhancementSelectionViewModel
import com.clarityboost.app.presentation.viewmodel.NavigationEvent
import android.app.Activity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancementSelectionScreen(
    viewModel: EnhancementSelectionViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onJobSubmitted: (String) -> Unit
) {
    val selectedUri by viewModel.selectedUri.collectAsState()
    val fileInfo by viewModel.fileInfo.collectAsState()
    val isPremium by viewModel.isPremium.collectAsState()
    val isVideo = fileInfo?.isVideo ?: false
    
    val selectedType by viewModel.selectedEnhancementType.collectAsState()
    val selectedVideoType by viewModel.selectedVideoEnhancementType.collectAsState()

    val selectedQuality by viewModel.selectedQuality.collectAsState()
    val canEnhance by viewModel.canEnhance.collectAsState()
    
    val gatePermission by viewModel.gatePermission.collectAsState()
    val jobIdStarted by viewModel.jobIdStarted.collectAsState()
    val navigationEvent by viewModel.navigationEvent.collectAsState()

    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val activity = context as? Activity

    var showGateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(jobIdStarted, navigationEvent) {
        if (jobIdStarted != null) {
            onJobSubmitted(jobIdStarted!!)
        } else if (navigationEvent is NavigationEvent.ToProcessingScreen) {
            val jobId = (navigationEvent as NavigationEvent.ToProcessingScreen).jobId
            viewModel.onNavigationHandled()
            onJobSubmitted(jobId)
        }
    }

    if (showGateDialog && activity != null) {
        Dialog(
            onDismissRequest = { showGateDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                EnhancementGateScreen(
                    permission = gatePermission,
                    isVideo = isVideo,
                    onWatchAd = { 
                        showGateDialog = false
                        viewModel.onEnhanceClicked(activity)
                    },
                    onEnhanceDirectly = {
                        showGateDialog = false
                        viewModel.onEnhanceClicked(activity)
                    },
                    onCancel = { showGateDialog = false }
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Enhance") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
        ) {
            // Preview Section
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
            ) {
                if (selectedUri != null && fileInfo != null) {
                    if (isVideo) {
                        InlineVideoPlayer(
                            uri = selectedUri!!,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        ZoomableImage(
                            model = selectedUri!!,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    
                    com.clarityboost.app.presentation.screens.components.EnhancementQualityBadge(
                        fileType = if (isVideo) "video" else "image",
                        enhancementType = if (isVideo) selectedVideoType?.name else selectedType?.name,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    )
                }
            }
            
            // File Info Strip
            if (fileInfo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = fileInfo!!.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "${fileInfo!!.fileSizeBytes / 1024 / 1024} MB", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    
                    val tierLabel by viewModel.tierLabel.collectAsState()
                    Spacer(Modifier.weight(1f))
                    com.clarityboost.app.presentation.components.DeviceTierChip(tierLabel = tierLabel)
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text(
                text = "Select Enhancement",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            // Enhancement Options Horizontal Scroll
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isVideo) {
                    VideoEnhancementType.values().forEach { type ->
                        val isSelected = type == selectedVideoType
                        Card(
                            modifier = Modifier
                                .width(160.dp)
                                .height(140.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.setVideoEnhancementType(type) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(modifier = Modifier
                                        .size(32.dp)
                                        .background(android.graphics.Color.parseColor(type.colorHex).let { Color(it) }.copy(alpha = 0.2f), RoundedCornerShape(8.dp)))
                                    Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                                        Text("On-device AI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                                Column {
                                    Text(text = type.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(text = type.description, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(text = type.estimatedTime, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                }
                            }
                        }
                    }
                } else {
                    EnhancementType.PRIMARY_14_MODES.forEach { type ->
                        val isSelected = type == selectedType
                        val showLock = type.isPremium && !isPremium
                        val featDescriptor = com.clarityboost.app.ai.EnhancementRegistry.FEATURES[type.featureId]
                        val statusLabel = when (featDescriptor?.status) {
                            com.clarityboost.app.ai.FeatureCapabilityStatus.AVAILABLE_NEURAL -> "On-device Neural"
                            com.clarityboost.app.ai.FeatureCapabilityStatus.AVAILABLE_NATIVE -> "Native OpenCV"
                            com.clarityboost.app.ai.FeatureCapabilityStatus.PROTOTYPE -> "Prototype"
                            com.clarityboost.app.ai.FeatureCapabilityStatus.PLANNED_PHASE6 -> "Phase 6"
                            null -> "On-device AI"
                        }
                        
                        val parsedColor = try {
                            Color(android.graphics.Color.parseColor(type.colorHex))
                        } catch (e: Exception) {
                            MaterialTheme.colorScheme.primary
                        }
                        
                        Card(
                            modifier = Modifier
                                .width(160.dp)
                                .height(140.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { if (!showLock) viewModel.setEnhancementType(type) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) parsedColor.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, parsedColor) else null
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(modifier = Modifier
                                        .size(32.dp)
                                        .background(parsedColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp)))
                                    
                                    Column(horizontalAlignment = Alignment.End) {
                                        Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                                            Text(statusLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                        }
                                        if (type.isPremium) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            if (isPremium) {
                                                Badge(containerColor = parsedColor) { Text("Premium") }
                                            } else {
                                                Icon(imageVector = Icons.Default.Lock, contentDescription = "Premium Only", tint = Color.Gray, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                                
                                Column {
                                    Text(text = type.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(text = type.description, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(text = type.estimatedTime, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                }
                            }
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            if (isVideo) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    SuggestionChip(
                        onClick = { },
                        label = { Text("Up to 15s free / 20s premium") },
                        icon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            
            // Quality Selector for Upscale
            if (!isVideo && (selectedType == EnhancementType.UPSCALE || selectedType == EnhancementType.UPSCALE_4X)) {
                Text(
                    text = "Select Quality",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Quality.values().forEach { quality ->
                        val isSelected = selectedQuality == quality
                        val is2x = quality == Quality.X2
                        val showLock = (quality.isPremium && !isPremium) || is2x
                        val labelText = if (is2x) "${quality.description} (Phase 6)" else "${quality.description} (Verified)"
                        
                        FilterChip(
                            selected = isSelected,
                            onClick = { 
                                if (!is2x && !showLock) viewModel.setQuality(quality) 
                            },
                            enabled = !is2x,
                            label = { Text(labelText) },
                            trailingIcon = {
                                if (showLock) {
                                    Icon(imageVector = Icons.Default.Lock, contentDescription = "Locked", modifier = Modifier.size(16.dp))
                                }
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            
            val selectedFeatureDescriptor = if (!isVideo) com.clarityboost.app.ai.EnhancementRegistry.FEATURES[selectedType.featureId] else null
            val isPlannedPhase6 = selectedFeatureDescriptor?.status == com.clarityboost.app.ai.FeatureCapabilityStatus.PLANNED_PHASE6
            val buttonEnabled = canEnhance && !isPlannedPhase6
            val buttonLabel = if (isPlannedPhase6) "Scheduled for Phase 6" else "Enhance Now"

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Button(
                    onClick = {
                        if (buttonEnabled) {
                            showGateDialog = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    enabled = buttonEnabled
                ) {
                    Text(buttonLabel, style = MaterialTheme.typography.titleMedium)
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
