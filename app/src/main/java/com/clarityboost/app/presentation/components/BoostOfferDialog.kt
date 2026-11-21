package com.clarityboost.app.presentation.components

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.clarityboost.app.data.billing.BillingManager
import com.clarityboost.app.data.billing.BoostStatusManager
import kotlinx.coroutines.launch

@Composable
fun BoostOfferDialog(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    billingManager: BillingManager,
    boostStatusManager: BoostStatusManager
) {
    if (!isVisible) return
    
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Annoyed by ads?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Skip ads for today — just ₹9",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Button(
                    onClick = {
                        isLoading = true
                        coroutineScope.launch {
                            val productDetailsResult = billingManager.queryProductDetails(
                                listOf(BillingManager.PRODUCT_BOOST_NO_ADS_1DAY),
                                com.android.billingclient.api.BillingClient.ProductType.INAPP
                            )
                            productDetailsResult.onSuccess { details ->
                                val product = details.firstOrNull { it.productId == BillingManager.PRODUCT_BOOST_NO_ADS_1DAY }
                                if (product != null) {
                                    var activityContext = context
                                    while (activityContext is android.content.ContextWrapper) {
                                        if (activityContext is Activity) break
                                        activityContext = activityContext.baseContext
                                    }
                                    if (activityContext is Activity) {
                                        billingManager.launchBillingFlow(activityContext, product)
                                    }
                                    // For testing update local status manager
                                    boostStatusManager.applyBoost(BillingManager.PRODUCT_BOOST_NO_ADS_1DAY)
                                }
                            }
                            isLoading = false
                            onDismiss()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Get 24H Ad-Free Boost")
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("No thanks, I'll watch ads")
                }
            }
        }
    }
}
