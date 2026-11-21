package com.clarityboost.app.presentation.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.clarityboost.app.notification.NotificationPermissionManager
import com.clarityboost.app.presentation.components.NativeCornerAdCard
import com.clarityboost.app.presentation.viewmodel.NativeAdViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: NotificationPreferencesViewModel = hiltViewModel(),
    nativeAdViewModel: NativeAdViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val scrollState = rememberScrollState()

    val nativeAd by nativeAdViewModel.nativeAd.collectAsState()
    val isDismissed by nativeAdViewModel.isDismissed.collectAsState()
    // It's mostly settings page, we can assume false or rely on the manager
    val showNativeAd = nativeAdViewModel.shouldShowAd("notification_settings_screen", false) && !isDismissed

    var hasPermission by remember { 
        mutableStateOf(
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        ) 
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notification Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Permission Status Card
                val containerColor = if (hasPermission) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                val contentColor = if (hasPermission) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                val icon = if (hasPermission) Icons.Default.Notifications else Icons.Default.Warning
                val text = if (hasPermission) "Notifications enabled" else "Notifications disabled - tap to enable"

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(!hasPermission) { viewModel.openSystemNotificationSettings() },
                    colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = "Notification icon", modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(text, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Sections
                PreferenceSection(title = "Enhancement Alerts") {
                    TogglePreference(
                        title = "Enhancement Complete",
                        subtitle = "When your image is ready",
                        checked = preferences.notifEnhancementComplete,
                        onCheckedChange = { viewModel.updatePreference("notifEnhancementComplete", it) }
                    )
                    TogglePreference(
                        title = "Enhancement Failed",
                        subtitle = "If an error occurs during processing",
                        checked = preferences.notifEnhancementFailed,
                        onCheckedChange = { viewModel.updatePreference("notifEnhancementFailed", it) }
                    )
                }

                PreferenceSection(title = "Credits") {
                    TogglePreference(
                        title = "Credits Low",
                        subtitle = "When you're running out of credits",
                        checked = preferences.notifCreditsLow,
                        onCheckedChange = { viewModel.updatePreference("notifCreditsLow", it) }
                    )
                    TogglePreference(
                        title = "Daily Credits Reset",
                        subtitle = "When your daily free credits are refreshed",
                        checked = preferences.notifCreditsReset,
                        onCheckedChange = { viewModel.updatePreference("notifCreditsReset", it) }
                    )
                }

                PreferenceSection(title = "Subscription & Promos") {
                    TogglePreference(
                        title = "Subscription Alerts",
                        subtitle = "Expiring soon or payment issues",
                        checked = preferences.notifSubscriptionAlerts,
                        onCheckedChange = { viewModel.updatePreference("notifSubscriptionAlerts", it) }
                    )
                    TogglePreference(
                        title = "Offers and Promotions",
                        subtitle = "Special deals and updates",
                        checked = preferences.notifPromotions,
                        onCheckedChange = { viewModel.updatePreference("notifPromotions", it) }
                    )
                }

                PreferenceSection(title = "Quiet Hours") {
                    TogglePreference(
                        title = "Do Not Disturb",
                        subtitle = "Pause non-essential notifications",
                        checked = preferences.notifQuietHoursEnabled,
                        onCheckedChange = { viewModel.updatePreference("notifQuietHoursEnabled", it) }
                    )

                    if (preferences.notifQuietHoursEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("No notifications between ${formatHour(preferences.notifQuietHoursStart)} and ${formatHour(preferences.notifQuietHoursEnd)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        
                        // For pure simplicity, we just use a basic mock time picker UI or let them open dialog if needed.
                        var showStartPicker by remember { mutableStateOf(false) }
                        var showEndPicker by remember { mutableStateOf(false) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            OutlinedButton(onClick = { showStartPicker = true }) {
                                Text("Start: ${formatHour(preferences.notifQuietHoursStart)}")
                            }
                            OutlinedButton(onClick = { showEndPicker = true }) {
                                Text("End: ${formatHour(preferences.notifQuietHoursEnd)}")
                            }
                        }

                        if (showStartPicker || showEndPicker) {
                            val state = rememberTimePickerState(
                                initialHour = if (showStartPicker) preferences.notifQuietHoursStart else preferences.notifQuietHoursEnd,
                                initialMinute = 0
                            )
                            AlertDialog(
                                onDismissRequest = { 
                                    showStartPicker = false
                                    showEndPicker = false
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        if (showStartPicker) {
                                            viewModel.updateQuietHours(state.hour, preferences.notifQuietHoursEnd)
                                        } else {
                                            viewModel.updateQuietHours(preferences.notifQuietHoursStart, state.hour)
                                        }
                                        showStartPicker = false
                                        showEndPicker = false
                                    }) { Text("OK") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { 
                                        showStartPicker = false
                                        showEndPicker = false
                                    }) { Text("Cancel") }
                                },
                                text = {
                                    TimePicker(state = state)
                                }
                            )
                        }
                    }
                }

                if (com.clarityboost.app.BuildConfig.DEBUG) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { viewModel.testNotification() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Send Test Notification")
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
                } // End Column
                
                NativeCornerAdCard(
                    nativeAd = nativeAd,
                    isVisible = showNativeAd,
                    onDismiss = { nativeAdViewModel.dismissAd() },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                )
            } // End Box
        } // End else

    }
}

@Composable
fun PreferenceSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp), content = content)
        }
    }
}

@Composable
fun TogglePreference(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun formatHour(hour: Int): String {
    val h = if (hour == 0) 12 else if (hour > 12) hour - 12 else hour
    val period = if (hour >= 12) "PM" else "AM"
    return "$h:00 $period"
}
