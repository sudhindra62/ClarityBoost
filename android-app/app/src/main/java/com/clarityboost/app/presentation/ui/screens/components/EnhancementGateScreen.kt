package com.clarityboost.app.presentation.ui.screens.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clarityboost.app.domain.model.GatePermission
import kotlinx.coroutines.delay

@Composable
fun EnhancementGateScreen(
    permission: GatePermission,
    isVideo: Boolean,
    onWatchAd: () -> Unit,
    onEnhanceDirectly: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (permission) {
            is GatePermission.PremiumUnlimited -> {
                // Should not show gate or proceed immediately.
                LaunchedEffect(Unit) { onEnhanceDirectly() }
            }
            is GatePermission.HasDailyCredits, is GatePermission.HasAdCredits -> {
                val credits = if (permission is GatePermission.HasDailyCredits) permission.remaining else (permission as GatePermission.HasAdCredits).remaining
                
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Text(
                        text = "⚡ $credits free credits left today",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Button(
                    onClick = onEnhanceDirectly,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) {
                    Text("Enhance Now", fontWeight = FontWeight.Bold)
                }

                TextButton(onClick = onWatchAd, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Watch ad to save credits", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is GatePermission.WatchAdToEnhance -> {
                if (permission.adReady) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 2.dp,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color(0xFF9C27B0), Color(0xFFE91E63))
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Watch a short ad to enhance",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isVideo) "+1 video credit earned" else "+2 image credits earned",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            Spacer(Modifier.height(24.dp))
                            Button(
                                onClick = onWatchAd,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(25.dp)
                            ) {
                                Text("Watch Ad", fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = onCancel, modifier = Modifier.padding(top = 8.dp)) {
                                Text("Go Premium for unlimited", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    TextButton(onClick = onCancel, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    // Shimmer loading card for max 3 seconds
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(modifier = Modifier.padding(bottom = 16.dp))
                            Text(
                                "Loading Ad...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            is GatePermission.FreePass -> {
                var countdown by remember { mutableStateOf(2) }

                LaunchedEffect(Unit) {
                    while (countdown > 0) {
                        delay(1000)
                        countdown--
                    }
                    onEnhanceDirectly()
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)) // Light green
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = Color(0xFF4CAF50)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "No ads available right now",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2E7D32)
                        )
                        Text(
                            "Enhancing your photo for free!",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF1B5E20),
                            modifier = Modifier.padding(top = 8.dp),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Starting in $countdown seconds...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF388E3C),
                            modifier = Modifier.padding(top = 16.dp)
                        )
                        Spacer(Modifier.height(24.dp))
                        TextButton(onClick = onCancel) {
                            Text("Cancel", color = Color(0xFF2E7D32))
                        }
                    }
                }
            }
        }
    }
}
