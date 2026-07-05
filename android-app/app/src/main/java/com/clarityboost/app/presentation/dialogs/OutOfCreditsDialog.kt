package com.clarityboost.app.presentation.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@Composable
fun OutOfCreditsDialog(
    onDismiss: () -> Unit,
    onWatchAd: () -> Unit,
    onBuyCredits: () -> Unit,
    onGoPremium: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
            modifier = Modifier.padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Icon / Header
                Text(
                    text = "No Credits Left",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                Text(
                    text = "You have used all your daily free enhancements. How would you like to proceed?",
                    color = Color.LightGray,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                // Options
                Button(
                    onClick = onGoPremium,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA259FF)), // Purple
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Go Premium (Unlimited)", color = Color.White)
                }

                Button(
                    onClick = onBuyCredits,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333)),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Buy Credits", color = Color.White)
                }

                Button(
                    onClick = onWatchAd,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)), // Green
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Watch Ad for +2 Credits", color = Color.White)
                }

                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = Color.LightGray)
                }
            }
        }
    }
}
