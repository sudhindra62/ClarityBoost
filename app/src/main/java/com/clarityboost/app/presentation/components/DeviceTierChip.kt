package com.clarityboost.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DeviceTierChip(
    tierLabel: String, // "Basic", "Standard", "Premium"
    modifier: Modifier = Modifier
) {
    val chipColor = when (tierLabel) {
        "Premium" -> Color(0xFF6200EE)   // App brand purple
        "Standard" -> Color(0xFF1565C0)  // Blue
        else -> Color(0xFF455A64)         // Blue-grey for Basic
    }
    
    val icon = when (tierLabel) {
        "Premium" -> Icons.Rounded.AutoAwesome
        "Standard" -> Icons.Rounded.Bolt
        else -> Icons.Rounded.Speed
    }
    
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = chipColor.copy(alpha = 0.12f),
        border = BorderStroke(0.5.dp, chipColor.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = chipColor,
                modifier = Modifier.size(12.dp)
            )
            Column {
                Text(
                    text = tierLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = chipColor
                    )
                )
                Text(
                    text = "Optimized for your device",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.sp,
                        color = chipColor.copy(alpha = 0.7f)
                    )
                )
            }
        }
    }
}
