package com.clarityboost.app.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.clarityboost.app.presentation.viewmodel.AnalyticsDebugViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsDebugScreen(
    navController: NavController,
    viewModel: AnalyticsDebugViewModel = hiltViewModel()
) {
    val events by viewModel.events.collectAsState()
    val properties by viewModel.properties.collectAsState()
    val remoteConfig by viewModel.remoteConfig.collectAsState()
    val onboardingVariant by viewModel.onboardingVariant.collectAsState()
    val subscriptionVariant by viewModel.subscriptionVariant.collectAsState()
    val homeCtaVariant by viewModel.homeCtaVariant.collectAsState()

    var selectedTab by remember { mutableStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analytics Debug") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.clearData() }) {
                        Text("Clear", style = MaterialTheme.typography.labelSmall)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Events") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Properties") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("A/B & Config") })
            }

            when (selectedTab) {
                0 -> {
                    // Events
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        items(events) { (eventName, params) ->
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(eventName, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    if (params.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        params.forEach { (k, v) ->
                                            Text("$k : $v", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Properties
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        items(properties.toList()) { (key, value) ->
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(key, fontWeight = FontWeight.Bold)
                                    Text(value, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // A/B & Config
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Text("A/B Test Variants", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Onboarding Variant: $onboardingVariant")
                        Text("Subscription Variant: $subscriptionVariant")
                        Text("Home CTA Variant: $homeCtaVariant")

                        Spacer(modifier = Modifier.height(24.dp))

                        Text("Remote Config Values", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // We show full config toString to save space
                        Text(remoteConfig.toString(), style = MaterialTheme.typography.bodySmall)
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        Button(
                            onClick = { navController.navigate("admin_revenue_screen") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Revenue Dashboard")
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { throw RuntimeException("Test Crash from Analytics Debug") },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Send Test Crash")
                        }
                    }
                }
            }
        }
    }
}
