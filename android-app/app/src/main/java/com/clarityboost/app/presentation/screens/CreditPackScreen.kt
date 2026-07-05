package com.clarityboost.app.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditPackScreen(
    onBack: () -> Unit,
    onPurchaseCreditPack: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopAppBar(
                title = { Text("Buy Credits", color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
            
            Text(
                text = "Need more enhancements without upgrading?",
                color = Color.LightGray,
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 10 Credits
            CreditPackCard(
                credits = 10,
                price = "$1.99",
                pricePerCredit = "$0.20 per credit",
                onBuyClick = { onPurchaseCreditPack(10) }
            )

            // 50 Credits
            CreditPackCard(
                credits = 50,
                price = "$8.99",
                pricePerCredit = "$0.18 per credit",
                onBuyClick = { onPurchaseCreditPack(50) }
            )

            // 100 Credits (Best Value)
            CreditPackCard(
                credits = 100,
                price = "$14.99",
                pricePerCredit = "$0.15 per credit",
                bestValue = true,
                onBuyClick = { onPurchaseCreditPack(100) }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun CreditPackCard(
    credits: Int,
    price: String,
    pricePerCredit: String,
    bestValue: Boolean = false,
    onBuyClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
        border = if (bestValue) BorderStroke(2.dp, Color(0xFFFF9800)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon & Details
            Column(modifier = Modifier.weight(1f)) {
                if (bestValue) {
                    Text(
                        text = "BEST VALUE",
                        color = Color(0xFFFF9800),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, contentDescription = "Popular Pack", tint = Color(0xFFFFC107))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$credits Credits",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    text = pricePerCredit,
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            
            // Buy Button & Price
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = price,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onBuyClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (bestValue) Color(0xFFFF9800) else Color(0xFFA259FF)
                    ),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Buy", color = Color.White)
                }
            }
        }
    }
}
