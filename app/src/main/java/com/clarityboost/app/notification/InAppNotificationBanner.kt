package com.clarityboost.app.notification

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.clarityboost.app.R
import kotlinx.coroutines.delay

@Composable
fun InAppNotificationBanner(
    navController: NavController,
) {
    var currentMessage by remember { mutableStateOf<InAppMessage?>(null) }
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        FcmMessageReceiver.incomingMessages.collect { message ->
            currentMessage = message
            isVisible = true
            delay(4000)
            isVisible = false
        }
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = slideInVertically(
                animationSpec = spring(stiffness = 200f),
                initialOffsetY = { -it }
            ),
            exit = slideOutVertically(
                animationSpec = spring(stiffness = 200f),
                targetOffsetY = { -it }
            )
        ) {
            currentMessage?.let { msg ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                if (dragAmount < -10) {
                                    isVisible = false
                                }
                            }
                        }
                        .clickable {
                            isVisible = false
                            // Handle navigation
                            when(msg.type) {
                                "enhancement_complete" -> {
                                    val jobId = msg.data["jobId"]
                                    if(jobId != null) navController.navigate("result/$jobId")
                                }
                                "enhancement_failed" -> {
                                    navController.navigate("enhance_selection")
                                }
                                "credits_low" -> {
                                    navController.navigate("credit_pack_screen")
                                }
                                "subscription_expiring", "subscription_expired" -> {
                                    navController.navigate("subscription_screen")
                                }
                            }
                        },
                    shadowElevation = 8.dp,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = android.R.drawable.sym_def_app_icon), // Placeholder
                            contentDescription = "App Icon",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = msg.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = msg.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
