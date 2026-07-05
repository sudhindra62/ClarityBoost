package com.clarityboost.app.presentation.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.delay

@Composable
fun ProcessingProgressScreen(
    navController: NavController,
    jobId: String
) {
    val context = LocalContext.current
    val workManager = WorkManager.getInstance(context)
    val workInfos by workManager.getWorkInfosByTagFlow("job_$jobId").collectAsState(initial = emptyList())
    
    val workInfo = workInfos.firstOrNull()
    
    val tips = listOf(
        "Your photo never leaves your device",
        "Processing with mobile AI",
        "No internet required",
        "Saving directly to your gallery"
    )
    
    var currentTipIndex by remember { mutableStateOf(0) }
    
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            currentTipIndex = (currentTipIndex + 1) % tips.size
        }
    }
    
    LaunchedEffect(workInfo?.state) {
        if (workInfo?.state == WorkInfo.State.SUCCEEDED || workInfo?.state == WorkInfo.State.FAILED) {
            navController.navigate("result/$jobId") {
                popUpTo("processing/$jobId") { inclusive = true }
            }
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            
            // Pulsing circle
            val infiniteTransition = rememberInfiniteTransition()
            val scale by infiniteTransition.animateFloat(
                initialValue = 0.8f,
                targetValue = 1.2f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1000, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                )
            )
            
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size((80 * scale).dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
            
            Spacer(modifier = Modifier.height(48.dp))
            
            Text(
                "Enhancing on your device...",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            val progress = workInfo?.progress?.getInt("progress", 0) ?: 0
            
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            Text("$progress%", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
            
            Spacer(modifier = Modifier.height(32.dp))
            
            // Tip carousel
            Text(
                text = tips[currentTipIndex],
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            SuggestionChip(
                onClick = { },
                label = { Text("On-device AI") },
                // Use a standard icon since we don't have phone+sparkle handy (or use PhoneAndroid)
                icon = { Icon(androidx.compose.material.icons.Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            
            Spacer(modifier = Modifier.weight(1f))
            
            OutlinedButton(
                onClick = {
                    workManager.cancelAllWorkByTag("job_$jobId")
                    navController.popBackStack()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Close, contentDescription = "Cancel")
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cancel")
            }
        }
    }
}
