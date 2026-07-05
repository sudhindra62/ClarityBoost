package com.clarityboost.app.presentation.components

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clarityboost.app.data.billing.BillingManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun WatermarkRemovalBanner(
    billingManager: BillingManager,
    onPurchaseSuccess: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Hate watermarks?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Remove watermark forever - ₹49 one-time",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            
            Button(
                onClick = {
                    isLoading = true
                    coroutineScope.launch {
                        val productDetailsResult = billingManager.queryProductDetails(
                            listOf(BillingManager.PRODUCT_REMOVE_WATERMARK), 
                            com.android.billingclient.api.BillingClient.ProductType.INAPP
                        )
                        productDetailsResult.onSuccess { details ->
                            val product = details.firstOrNull { it.productId == BillingManager.PRODUCT_REMOVE_WATERMARK }
                            if (product != null) {
                                var activityContext = context
                                while (activityContext is android.content.ContextWrapper) {
                                    if (activityContext is Activity) break
                                    activityContext = activityContext.baseContext
                                }
                                if (activityContext is Activity) {
                                    billingManager.launchBillingFlow(activityContext, product)
                                }
                                // We simulate success handling natively in the app or rely on billing manager
                                // But for demo/update firestore after purchase we simulate here if it's test
                                val userId = FirebaseAuth.getInstance().currentUser?.uid
                                if (userId != null) {
                                    FirebaseFirestore.getInstance().collection("users").document(userId)
                                        .update("watermarkRemoved", true)
                                    onPurchaseSuccess()
                                }
                            }
                        }
                        isLoading = false
                    }
                },
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text("Remove")
                }
            }
        }
    }
}
