package com.clarityboost.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

sealed class SubscriptionState {
    data class Free(val creditsRemaining: Int) : SubscriptionState()
    data class Premium(val planType: String, val renewalDate: String) : SubscriptionState()
    object PendingPayment : SubscriptionState()
}

@Composable
fun SubscriptionStatusCard(
    state: SubscriptionState,
    onUpgradeClick: () -> Unit,
    onManageSubscriptionClick: () -> Unit
) {
    val gradientBrush = when (state) {
        is SubscriptionState.Premium -> Brush.horizontalGradient(listOf(Color(0xFF8E2DE2), Color(0xFF4A00E0)))
        is SubscriptionState.PendingPayment -> Brush.horizontalGradient(listOf(Color(0xFFFF9800), Color(0xFFF57C00)))
        is SubscriptionState.Free -> Brush.horizontalGradient(listOf(Color(0xFF333333), Color(0xFF1E1E1E)))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .background(gradientBrush)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Column {
                when (state) {
                    is SubscriptionState.Free -> {
                        Text(
                            text = "Free Plan",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${state.creditsRemaining} Credits Remaining",
                            color = Color.White,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onUpgradeClick,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA259FF)),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Upgrade to Premium", color = Color.White)
                        }
                    }
                    is SubscriptionState.Premium -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "👑 Premium Member",
                                color = Color(0xFFFFD700), // Gold
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Plan: ${state.planType}",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Renews on: ${state.renewalDate}",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = onManageSubscriptionClick,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Manage Subscription")
                        }
                    }
                    is SubscriptionState.PendingPayment -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = "Warning", tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Payment Pending",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Payment pending — complete your payment to unlock Premium features.",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
