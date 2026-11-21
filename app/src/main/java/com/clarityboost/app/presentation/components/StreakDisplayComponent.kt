package com.clarityboost.app.presentation.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clarityboost.app.engagement.StreakMilestone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreakDisplayComponent(
    currentStreak: Int,
    longestStreak: Int,
    modifier: Modifier = Modifier
) {
    var showBottomSheet by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (currentStreak > 0) 1f + (currentStreak * 0.05f).coerceAtMost(0.5f) else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "FlameScale"
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.clickable { showBottomSheet = true }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "\uD83D\uDD25", // Fire emoji
                modifier = Modifier.scale(scale)
            )
            Text(
                text = "$currentStreak day streak",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false }
        ) {
            StreakHistoryBottomSheetContent(
                currentStreak = currentStreak,
                longestStreak = longestStreak
            )
        }
    }
}

@Composable
fun StreakHistoryBottomSheetContent(
    currentStreak: Int,
    longestStreak: Int
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "\uD83D\uDD25",
            style = MaterialTheme.typography.displayLarge
        )
        Text(
            text = "Your Streak",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "You're on a $currentStreak day streak!",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Current Streak")
                    Text("$currentStreak days", fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Longest Streak")
                    Text("$longestStreak days", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Progress to next milestone
        val nextMilestone = when {
            currentStreak < 3 -> 3
            currentStreak < 7 -> 7
            else -> 30
        }
        
        val bonus = when (nextMilestone) {
            3 -> 3
            7 -> 10
            else -> 50
        }

        val progress = currentStreak.toFloat() / nextMilestone.toFloat()

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Reach $nextMilestone days for $bonus bonus credits!",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        
        Spacer(modifier = Modifier.height(32.dp))
    }
}
