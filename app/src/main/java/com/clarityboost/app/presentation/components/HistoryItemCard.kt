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
    val durationText = when {
        processingTimeSec >= 60 -> "${processingTimeSec / 60}m ${processingTimeSec % 60}s"
        processingTimeSec > 0 -> "${processingTimeSec}s"
        job.status == "completed" -> "Done"
        else -> ""
    }
    val isLocalJob = job.isLocalJob || (job.originalLocalUri != null) || (job.localEnhancedPath != null) || job.originalFileUrl.startsWith("content://") || job.originalFileUrl.startsWith("file://")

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
            val enhancedPath = if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl
            val hasEnhancedResult = !enhancedPath.isNullOrEmpty()

            if (hasEnhancedResult) {
                // Completed: Split Before / After comparison
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(125.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        coil.compose.SubcomposeAsyncImage(
                            model = coil.request.ImageRequest.Builder(LocalContext.current)
                                .data(if (job.isLocalJob && job.originalLocalUri != null) job.originalLocalUri else job.originalFileUrl)
                                .size(300)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Before",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            loading = { ShimmerPlaceholder() },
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
                                    Text("Deleted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.background)
                        )
                        var showReEnhance by remember { mutableStateOf(false) }
                        coil.compose.SubcomposeAsyncImage(
                            model = coil.request.ImageRequest.Builder(LocalContext.current)
                                .data(enhancedPath)
                                .size(300)
                                .crossfade(true)
                                .build(),
                            contentDescription = "After",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            loading = { ShimmerPlaceholder() },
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
                                    Text("Deleted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    if (onReEnhanceClick != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Button(onClick = onReEnhanceClick, modifier = Modifier.height(26.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
                                            Text("Retry", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        )
                    }

                    // Before pill
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(3.dp)
                    ) {
                        Text(
                            text = "BEFORE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(8.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }

                    // After pill
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(3.dp)
                    ) {
                        Text(
                            text = "AFTER",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(8.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Pending / In-progress: Full thumbnail with status overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(125.dp)
                ) {
                    coil.compose.SubcomposeAsyncImage(
                        model = coil.request.ImageRequest.Builder(LocalContext.current)
                            .data(if (job.isLocalJob && job.originalLocalUri != null) job.originalLocalUri else job.originalFileUrl)
                            .size(300)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Before",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerPlaceholder() },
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
                                Text("Deleted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    )
                    val displayStatus = when (job.status.lowercase()) {
                        "queued" -> "Queued"
                        "processing" -> if (job.progress > 0) "${job.progress}%" else "Processing..."
                        "failed" -> "Failed"
                        "cancelled" -> "Cancelled"
                        else -> job.status.replaceFirstChar { it.uppercase() }
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                        color = Color.Black.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = displayStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (job.status.lowercase() == "failed" || job.status.lowercase() == "cancelled") Color(0xFFFF5252) else Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Info below image
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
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
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        
                        if (isLocalJob) {
                            Spacer(Modifier.width(4.dp))
                            // Subtle phone/local icon
                            Icon(
                                androidx.compose.material.icons.Icons.Default.Info,
                                contentDescription = "Local Job",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    // Favorite Icon
                    IconButton(
                        onClick = onFavoriteClick,
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = if (job.isFavorited) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (job.isFavorited) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dateString,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    when (job.status.lowercase()) {
                        "failed" -> {
                            Text(
                                text = "FAILED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        "cancelled" -> {
                            Text(
                                text = "CANCELLED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        "completed" -> {
                            if (durationText.isNotEmpty()) {
                                Text(
                                    text = durationText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        "processing" -> {
                            if (job.progress > 0) {
                                Text(
                                    text = "${job.progress}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        "queued" -> {
                            // Status shown on badge
                        }
                        else -> {
                            Text(
                                text = job.status.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val dimensionsText = if (job.resultWidth != null && job.resultHeight != null) {
                    "${job.resultWidth}×${job.resultHeight}"
                } else null

                val sizeText = if (job.fileSizeBytes > 0) {
                    val beforeKb = job.fileSizeBytes / 1024
                    val afterKb = if (job.resultFileSizeBytes != null && job.resultFileSizeBytes > 0) {
                        job.resultFileSizeBytes / 1024
                    } else if (job.status == "completed") {
                        beforeKb * (if (job.enhancementType == "upscale") 3 else 1)
                    } else null

                    if (afterKb != null) "${beforeKb}KB → ${afterKb}KB" else "${beforeKb}KB"
                } else null

                val metaSubtitle = dimensionsText ?: sizeText
                if (metaSubtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = metaSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
