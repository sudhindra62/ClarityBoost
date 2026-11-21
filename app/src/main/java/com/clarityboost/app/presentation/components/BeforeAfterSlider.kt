package com.clarityboost.app.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

import coil.compose.AsyncImagePainter
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import android.net.Uri

@Composable
fun BeforeAfterSlider(
    beforeImageUri: Uri,
    afterImageUri: Uri,
    modifier: Modifier = Modifier
) {
    BeforeAfterSlider(
        beforeImageUrl = beforeImageUri.toString(),
        afterImageUrl = afterImageUri.toString(),
        modifier = modifier
    )
}

@Composable
fun BeforeAfterSlider(
    beforeImageUrl: String,
    afterImageUrl: String,
    modifier: Modifier = Modifier
) {
    var width by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableFloatStateOf(0f) }
    var sliderPosition by remember { mutableFloatStateOf(0.5f) } // 0f to 1f

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val trace = remember { FirebasePerformance.getInstance().newTrace("before_after_slider_render") }
    var beforeLoaded by remember { mutableStateOf(false) }
    var afterLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        trace.start()
    }

    LaunchedEffect(beforeLoaded, afterLoaded) {
        if (beforeLoaded && afterLoaded) {
            trace.stop()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .onGloballyPositioned { coordinates ->
                width = coordinates.size.width.toFloat()
                height = coordinates.size.height.toFloat()
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    
                    val maxOffset = (scale - 1f) * size.width / 2f
                    
                    if (scale > 1f) {
                        val currentX = offset.x + pan.x
                        val currentY = offset.y + pan.y
                        offset = Offset(
                            x = currentX.coerceIn(-maxOffset, maxOffset),
                            y = currentY.coerceIn(-maxOffset, maxOffset)
                        )
                    } else {
                        offset = Offset.Zero
                    }
                }
            }
    ) {
        if (width > 0 && height > 0) {
            val sliderX = width * sliderPosition

            // Before Image (Bottom)
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(beforeImageUrl)
                    .crossfade(true)
                    .allowHardware(false) // Fix for OOM on large images
                    .build(),
                onState = { state ->
                    if (state is AsyncImagePainter.State.Success || state is AsyncImagePainter.State.Error) {
                        beforeLoaded = true
                    }
                },
                contentDescription = "Before Enhancement",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )

            // After Image (Top, Clipped)
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(afterImageUrl)
                    .crossfade(true)
                    .allowHardware(false) // Fix for OOM on large images
                    .build(),
                onState = { state ->
                    if (state is AsyncImagePainter.State.Success || state is AsyncImagePainter.State.Error) {
                        afterLoaded = true
                    }
                },
                contentDescription = "After Enhancement",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                        clip = true
                        shape = object : Shape {
                            override fun createOutline(
                                size: Size,
                                layoutDirection: LayoutDirection,
                                density: Density
                            ): Outline {
                                // Calculate the dynamic clip rect considering scale and pan
                                // This ensures the clipper remains at sliderPosition regardless of zoom
                                
                                // To make slider sticky to the view rather than image, we clip based on view bounds
                                val rect = Rect(
                                    left = sliderX,
                                    top = 0f,
                                    right = size.width,
                                    bottom = size.height
                                )
                                return Outline.Rectangle(rect)
                            }
                        }
                    }
            )

            // Divider and Handle
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(40.dp)
                    .offset(x = with(androidx.compose.ui.platform.LocalDensity.current) { (sliderX - 20.dp.toPx()).toDp() })
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val newX = (sliderX + dragAmount.x).coerceIn(0f, width)
                            sliderPosition = newX / width
                        }
                    }
            ) {
                // Vertical Line
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxHeight()
                        .width(2.dp)
                        .background(Color.White)
                )

                // Drag Handle
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(36.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }
            }

            // Labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Before", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }

                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("After", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
