package com.clarityboost.app.presentation.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clarityboost.app.domain.model.CreditBreakdown
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsDisplayComponent(
    creditBreakdown: CreditBreakdown?,
    onWatchAd: () -> Unit,
    onBuyCredits: () -> Unit,
    onGoPremium: () -> Unit
) {
    var showBottomSheet by remember { mutableStateOf(false) }
    
    val totalCredits = (creditBreakdown?.dailyCredits ?: 0) + (creditBreakdown?.bonusCredits ?: 0)

    val shake = remember { Animatable(0f) }
    var previousTotal by remember { mutableIntStateOf(totalCredits) }
    var isDecrementing by remember { mutableStateOf(false) }

    LaunchedEffect(totalCredits) {
        if (totalCredits == 0 && previousTotal > 0) {
            // Flash red and shake
            shake.animateTo(
                targetValue = 1f,
                animationSpec = repeatable(
                    iterations = 3,
                    animation = tween(durationMillis = 50, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                )
            )
            shake.snapTo(0f)
        }
        if (totalCredits < previousTotal) {
            isDecrementing = true
            delay(300)
            isDecrementing = false
        }
        previousTotal = totalCredits
    }

    val shakeOffset = if (shake.value > 0f) (shake.value * 20f - 10f) else 0f
    val backgroundColor = if (totalCredits == 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val iconColor = if (totalCredits == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

    Surface(
        modifier = Modifier
            .graphicsLayer { translationX = shakeOffset }
            .padding(8.dp)
            .clickable { showBottomSheet = true },
        shape = RoundedCornerShape(16.dp),
        color = backgroundColor
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ElectricBolt,
                contentDescription = "Credits",
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            AnimatedContent(
                targetState = totalCredits,
                transitionSpec = {
                    if (targetState < initialState) {
                        slideInVertically { height -> -height } + fadeIn() togetherWith slideOutVertically { height -> height } + fadeOut()
                    } else {
                        slideInVertically { height -> height } + fadeIn() togetherWith slideOutVertically { height -> -height } + fadeOut()
                    }
                }, label = "CreditsAnimation"
            ) { targetCount ->
                Text(
                    text = "$targetCount",
                    fontWeight = FontWeight.Bold,
                    color = if (totalCredits == 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }

    if (showBottomSheet && creditBreakdown != null) {
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    "Your Credits",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                val hours = (creditBreakdown.nextResetTime / (1000 * 60 * 60)).toInt()
                val minutes = ((creditBreakdown.nextResetTime / (1000 * 60)) % 60).toInt()

                ListItem(
                    headlineContent = { Text("Daily Credits") },
                    supportingContent = { Text("Resets in ${hours}h ${minutes}m") },
                    trailingContent = { 
                        Text("${creditBreakdown.dailyCredits} of 5", fontWeight = FontWeight.Bold) 
                    }
                )

                ListItem(
                    headlineContent = { Text("Bonus Credits") },
                    supportingContent = { Text("Never expire") },
                    trailingContent = { 
                        Text("${creditBreakdown.bonusCredits}", fontWeight = FontWeight.Bold) 
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))
                Text("Get More Credits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { 
                        showBottomSheet = false
                        onWatchAd() 
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Watch Ad (+2 Credits)")
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { 
                        showBottomSheet = false
                        onBuyCredits() 
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Buy Credit Pack")
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = { 
                        showBottomSheet = false
                        onGoPremium() 
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Go Premium (Unlimited)")
                }
                
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
