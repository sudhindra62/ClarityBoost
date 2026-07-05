@file:Suppress("UNUSED_PARAMETER")

package com.clarityboost.app.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavController

@Composable
fun ResultScreen(navController: NavController, jobId: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Result for $jobId")
    }
}

@Composable
fun SettingsScreen(navController: NavController) {
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.fillMaxSize(), 
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Settings Screen")
        androidx.compose.material3.Button(onClick = { navController.navigate("notification_settings_screen") }) {
            Text("Notification Settings")
        }
    }
}

@Composable
fun SubscriptionScreen(navController: NavController) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Subscription Screen")
    }
}

@Composable
fun HistoryScreen(navController: NavController) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("History Screen")
    }
}
