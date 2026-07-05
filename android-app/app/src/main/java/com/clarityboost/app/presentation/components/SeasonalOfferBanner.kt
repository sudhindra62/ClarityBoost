package com.clarityboost.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clarityboost.app.remoteconfig.SeasonalOffer
import kotlinx.coroutines.delay

@Composable
fun SeasonalOfferBanner(
    offer: SeasonalOffer?,
    onClick: () -> Unit
) {
    if (offer == null) return

    var timeLeftMs by remember { mutableStateOf(offer.expiryTimestamp - System.currentTimeMillis()) }

    LaunchedEffect(offer.expiryTimestamp) {
        while (timeLeftMs > 0) {
            delay(1000)
            timeLeftMs = offer.expiryTimestamp - System.currentTimeMillis()
        }
    }

    if (timeLeftMs <= 0) return

    val days = timeLeftMs / (1000 * 60 * 60 * 24)
    val hours = (timeLeftMs / (1000 * 60 * 60)) % 24
    val mins = (timeLeftMs / (1000 * 60)) % 60

    val timeString = if (days > 0) "$days days left!" else "${hours}h ${mins}m left"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                brush = Brush.horizontalGradient(listOf(Color(0xFFFF5722), Color(0xFFFF9800))),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(16.dp)
    ) {
        Column {
            Text(
                text = offer.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${offer.discountPercent}% OFF",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Surface(
                    color = Color.Black.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = timeString,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
