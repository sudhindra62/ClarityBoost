package com.clarityboost.app.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.clarityboost.app.data.model.ProcessingHistory
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.platform.LocalContext

import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush

@Composable
fun ShimmerPlaceholder() {
    val transition = rememberInfiniteTransition()
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    val brush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ),
        start = Offset.Zero,
        end = Offset(x = translateAnim, y = translateAnim)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryItemCard(
    job: ProcessingHistory,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onFavoriteClick: () -> Unit,
    onReEnhanceClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val df = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    val dateString = job.createdAt.toDate().let { df.format(it) }

    val enhancementColor = when (job.enhancementType) {
        "upscale" -> Color(0xFF9C27B0) // Purple
        "denoise" -> Color(0xFF2196F3) // Blue
        "restore_face" -> Color(0xFFFFC107) // Amber
        "sharpen" -> Color(0xFF4CAF50) // Green
        "colorize" -> Color(0xFFE91E63) // Pink
        else -> MaterialTheme.colorScheme.primary
    }

    val processingTimeSec = job.processingTimeMs?.div(1000) ?: 0
    val isLocalJob = job.originalFileUrl.startsWith("content://") || job.originalFileUrl.startsWith("file://")

    Card(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column {
            // Thumbnail row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                // Before
                coil.compose.SubcomposeAsyncImage(
                    model = coil.request.ImageRequest.Builder(LocalContext.current)
                        .data(job.originalFileUrl)
                        .size(300) // load exact pixel dimensions for thumbnail
                        .crossfade(true)
                        .build(),
                    contentDescription = "Before",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    loading = {
                        ShimmerPlaceholder()
                    },
                    error = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.errorContainer),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Info, contentDescription = "Error", tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.height(4.dp))
                            Text("File deleted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                )
                // Divider
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.background)
                )
                // After
                if (!job.enhancedFileUrl.isNullOrEmpty()) {
                    var showReEnhance by remember { mutableStateOf(false) }
                    coil.compose.SubcomposeAsyncImage(
                        model = coil.request.ImageRequest.Builder(LocalContext.current)
                            .data(job.enhancedFileUrl)
                            .size(300) // load exact pixel dimensions for thumbnail
                            .crossfade(true)
                            .build(),
                        contentDescription = "After",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        loading = {
                            ShimmerPlaceholder()
                        },
                        error = {
                            LaunchedEffect(Unit) { showReEnhance = true }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.Info, contentDescription = "Error", tint = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.height(4.dp))
                                Text("File deleted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                if (onReEnhanceClick != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Button(onClick = onReEnhanceClick, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Text("Re-enhance", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = job.status.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Info below image
            Column(
                modifier = Modifier.padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Badge and local indicator
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = enhancementColor,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = job.enhancementType.replace("_", " ").uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        
                        if (isLocalJob) {
                            Spacer(Modifier.width(6.dp))
                            // Subtle phone/local icon
                            Icon(
                                androidx.compose.material.icons.Icons.Default.Info,
                                contentDescription = "Local Job",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Favorite Icon
                    IconButton(
                        onClick = onFavoriteClick,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = if (job.isFavorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (job.isFavorited) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dateString,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    if (job.status == "failed") {
                        Text(
                            text = "FAILED",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (job.status == "completed") {
                        Text(
                            text = "${processingTimeSec}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Processing...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                
                if (job.fileSizeBytes > 0) {
                     val beforeSize = "${job.fileSizeBytes / 1024} KB"
                     // Estimate after size if completed, usually larger for upscale
                     val afterSize = if (job.status == "completed") {
                         val multiplier = if (job.enhancementType == "upscale") 3 else 1
                         "${(job.fileSizeBytes * multiplier) / 1024} KB"
                     } else {
                         "..."
                     }
                     
                     Text(
                        text = "Before: $beforeSize • After: $afterSize",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
