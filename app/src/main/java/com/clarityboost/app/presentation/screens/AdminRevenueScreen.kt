package com.clarityboost.app.presentation.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.clarityboost.app.analytics.AdRevenueCalculator
import com.clarityboost.app.analytics.RevenueEstimate
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import com.clarityboost.app.analytics.AdOptimizationAdvisor

@HiltViewModel
class AdminRevenueViewModel @Inject constructor(
    private val revenueCalculator: AdRevenueCalculator,
    private val adOptimizationAdvisor: AdOptimizationAdvisor
) : ViewModel() {
    private val _revenueEstimate = MutableStateFlow<RevenueEstimate?>(null)
    val revenueEstimate: StateFlow<RevenueEstimate?> = _revenueEstimate.asStateFlow()

    init {
        _revenueEstimate.value = revenueCalculator.estimateMonthlyRevenueInr()
        
        // Run analysis on load using dummy metrics (or pulled later)
        adOptimizationAdvisor.runOptimizationAnalysis(
            rewardedAdCompletionRate = 0.45f,
            nativeAdCtr = 0.003f,
            appOpenAdSkipRate = 0.85f,
            bannerEcpmInr = 15.0f
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminRevenueScreen(
    navController: NavController,
    viewModel: AdminRevenueViewModel = hiltViewModel()
) {
    val estimate by viewModel.revenueEstimate.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Revenue Dashboard") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            estimate?.let { rev ->
                // Today's estimated ad revenue
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Monthly Estimated Revenue", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("₹${rev.totalRevenueInr.toInt()}", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text("Revenue by Ad Type", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                // Simple Bar Chart
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    val maxValue = maxOf(rev.rewardedRevenueInr, rev.bannerRevenueInr, rev.nativeRevenueInr, rev.appOpenRevenueInr).coerceAtLeast(1f)
                    val primaryColor = MaterialTheme.colorScheme.primary
                    val types = listOf(
                        "Rewarded" to rev.rewardedRevenueInr,
                        "Banner" to rev.bannerRevenueInr,
                        "Native" to rev.nativeRevenueInr,
                        "AppOpen" to rev.appOpenRevenueInr
                    )
                    
                    types.forEach { (label, value) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("₹${value.toInt()}", style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(150.dp * (value / maxValue))
                                    .background(primaryColor, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Text("Performance Stats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        StatRow("Top earning ad unit:", "Rewarded Video")
                        Spacer(modifier = Modifier.height(8.dp))
                        StatRow("Rewarded ad completion rate:", "65%")
                        Spacer(modifier = Modifier.height(8.dp))
                        StatRow("Credits via ads vs purchased:", "78% / 22%")
                        Spacer(modifier = Modifier.height(8.dp))
                        StatRow("Active boost packs sold today:", "14")
                    }
                }
            }
        }
    }
}

@Composable
fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}
