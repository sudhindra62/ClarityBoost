package com.clarityboost.app.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.*

import android.app.Activity
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.clarityboost.app.data.billing.BillingManager
import com.clarityboost.app.data.model.PurchaseState
import com.clarityboost.app.presentation.viewmodel.SubscriptionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionScreen(
    onBack: () -> Unit,
    onRestorePurchases: () -> Unit,
    viewModel: SubscriptionViewModel = hiltViewModel()
) {
    var selectedPlan by remember { mutableStateOf("yearly") }
    var isSuccess by remember { mutableStateOf(false) }

    val purchaseState by viewModel.purchaseState.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val availableProducts by viewModel.availableProducts.collectAsState()

    val context = LocalContext.current
    val activity = context as? Activity

    LaunchedEffect(purchaseState) {
        if (purchaseState == PurchaseState.SUCCESS) {
            isSuccess = true
        }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF3B0086), Color(0xFF001F54))
    )

    Box(modifier = Modifier.fillMaxSize().background(backgroundBrush)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            // Crown Icon
            Text(
                text = "👑",
                fontSize = 64.sp,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
            )

            Text(
                text = "Go Premium",
                color = Color.White,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            // Features Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.1f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Free
                    Text(
                        text = "Free",
                        color = Color.LightGray,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    FeatureItem("5 enhancements/day", false)
                    FeatureItem("Ads shown", false)
                    FeatureItem("Standard queue", false)
                    FeatureItem("Max 5MB files", false)

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
                    Spacer(modifier = Modifier.height(16.dp))

                    // Premium
                    Text(
                        text = "Premium",
                        color = Color(0xFFD4AF37), // Gold
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    FeatureItem("Unlimited enhancements", true)
                    FeatureItem("No ads", true)
                    FeatureItem("Priority queue", true)
                    FeatureItem("Max 50MB files", true)
                    FeatureItem("4K video support", true)
                }
            }

            // Plan Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Determine order based on variant
                val isYearlyFirst = viewModel.subscriptionVariant == "yearly_first"
                
                val monthlyCard = @Composable {
                    PlanCard(
                        modifier = Modifier.weight(1f),
                        title = "Monthly",
                        price = "$9.99",
                        period = "/ month",
                        isSelected = selectedPlan == "monthly",
                        onClick = { selectedPlan = "monthly" }
                    )
                }

                val yearlyCard = @Composable {
                    PlanCard(
                        modifier = Modifier.weight(1f),
                        title = "Yearly",
                        price = "$71.99",
                        period = "/ year",
                        badge = "Save 40%",
                        ribbon = if (isYearlyFirst) "Most Popular" else "Best Value",
                        isSelected = selectedPlan == "yearly",
                        onClick = { selectedPlan = "yearly" }
                    )
                }

                if (isYearlyFirst) {
                    yearlyCard()
                    monthlyCard()
                } else {
                    monthlyCard()
                    yearlyCard()
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }

        // Bottom CTAs fixed
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xFF001F54))
                ))
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = { 
                    val targetProductId = if (selectedPlan == "yearly") {
                        BillingManager.PRODUCT_PREMIUM_YEARLY
                    } else {
                        BillingManager.PRODUCT_PREMIUM_MONTHLY
                    }
                    val product = availableProducts.firstOrNull { it.productId == targetProductId }
                        ?: availableProducts.firstOrNull { it.productType == com.android.billingclient.api.BillingClient.ProductType.SUBS }
                    
                    if (product != null && activity != null) {
                        viewModel.selectProduct(product)
                        viewModel.purchase(activity)
                    } else {
                        Toast.makeText(
                            context,
                            "Google Play Billing is unavailable in this test/preview environment.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA259FF)), // Purple
                shape = RoundedCornerShape(28.dp)
            ) {
                Text("Start Premium", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(onClick = {
                viewModel.restorePurchases()
                onRestorePurchases()
            }) {
                Text("Restore Purchases", color = Color.White.copy(alpha = 0.8f))
            }

            Text(
                text = "Cancel anytime. Billed via Google Play. Subscription auto-renews.",
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (purchaseState == PurchaseState.LOADING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        }

        if (isSuccess) {
            val composition by rememberLottieComposition(LottieCompositionSpec.Url("https://assets3.lottiefiles.com/packages/lf20_u4yrau.json"))
            val lottieAnimState = animateLottieCompositionAsState(
                composition = composition,
                isPlaying = true
            )
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LottieAnimation(
                    composition = composition,
                    progress = { lottieAnimState.progress },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun FeatureItem(text: String, isPremium: Boolean) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Subscription benefits",
            tint = if (isPremium) Color(0xFFD4AF37) else Color.LightGray,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = if (isPremium) Color.White else Color.LightGray,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun PlanCard(
    modifier: Modifier = Modifier,
    title: String,
    price: String,
    period: String,
    badge: String? = null,
    ribbon: String? = null,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) Color(0xFFA259FF) else Color.Transparent
    val borderWidth = if (isSelected) 2.dp else 0.dp
    
    Box(modifier = modifier) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (ribbon != null) 12.dp else 0.dp)
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isSelected) Color(0xFF2A1B4B) else Color.White.copy(alpha = 0.1f)
            ),
            border = BorderStroke(borderWidth, borderColor)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(price, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(period, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                
                if (badge != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF4CAF50), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(badge, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        
        if (ribbon != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(Color(0xFFFF9800), RoundedCornerShape(50)) // Orange
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(ribbon, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
