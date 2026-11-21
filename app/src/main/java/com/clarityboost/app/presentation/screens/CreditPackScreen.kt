package com.clarityboost.app.presentation.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.clarityboost.app.data.billing.BillingManager
import com.clarityboost.app.data.model.PurchaseState
import com.clarityboost.app.presentation.viewmodel.SubscriptionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditPackScreen(
    onBack: () -> Unit,
    viewModel: SubscriptionViewModel = hiltViewModel(),
    onPurchaseCreditPack: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val availableProducts by viewModel.availableProducts.collectAsState()
    val purchaseState by viewModel.purchaseState.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color(0xFF121212),
        topBar = {
            TopAppBar(
                title = { Text("Buy Credits", color = Color.White, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Need more enhancements without a monthly subscription? Purchase flexible credit packs that never expire.",
                    color = Color.LightGray,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Find matching product details from billing or fallback to defaults
                val pack10Details = availableProducts.firstOrNull { it.productId == BillingManager.PRODUCT_CREDITS_10 }
                val pack50Details = availableProducts.firstOrNull { it.productId == BillingManager.PRODUCT_CREDITS_50 }
                val pack100Details = availableProducts.firstOrNull { it.productId == BillingManager.PRODUCT_CREDITS_100 }

                val price10 = pack10Details?.oneTimePurchaseOfferDetails?.formattedPrice ?: "$1.99"
                val price50 = pack50Details?.oneTimePurchaseOfferDetails?.formattedPrice ?: "$8.99"
                val price100 = pack100Details?.oneTimePurchaseOfferDetails?.formattedPrice ?: "$14.99"

                // 10 Credits
                CreditPackCard(
                    credits = 10,
                    price = price10,
                    pricePerCredit = "$0.20 per credit",
                    isLoading = purchaseState == PurchaseState.LOADING,
                    onBuyClick = {
                        onPurchaseCreditPack?.invoke(10)
                        if (pack10Details != null && activity != null) {
                            viewModel.selectProduct(pack10Details)
                            viewModel.purchase(activity)
                        }
                    }
                )

                // 50 Credits
                CreditPackCard(
                    credits = 50,
                    price = price50,
                    pricePerCredit = "$0.18 per credit",
                    isLoading = purchaseState == PurchaseState.LOADING,
                    onBuyClick = {
                        onPurchaseCreditPack?.invoke(50)
                        if (pack50Details != null && activity != null) {
                            viewModel.selectProduct(pack50Details)
                            viewModel.purchase(activity)
                        }
                    }
                )

                // 100 Credits (Best Value)
                CreditPackCard(
                    credits = 100,
                    price = price100,
                    pricePerCredit = "$0.15 per credit",
                    bestValue = true,
                    isLoading = purchaseState == PurchaseState.LOADING,
                    onBuyClick = {
                        onPurchaseCreditPack?.invoke(100)
                        if (pack100Details != null && activity != null) {
                            viewModel.selectProduct(pack100Details)
                            viewModel.purchase(activity)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(32.dp))
            }

            if (purchaseState == PurchaseState.LOADING) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color(0xFFFF9800)
                )
            }
        }
    }
}

@Composable
fun CreditPackCard(
    credits: Int,
    price: String,
    pricePerCredit: String,
    bestValue: Boolean = false,
    isLoading: Boolean = false,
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
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Popular Pack",
                        tint = Color(0xFFFFC107)
                    )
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
                    enabled = !isLoading,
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
