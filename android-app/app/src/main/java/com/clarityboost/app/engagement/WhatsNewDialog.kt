package com.clarityboost.app.engagement

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.clarityboost.app.BuildConfig
import com.clarityboost.app.data.local.AppPreferencesManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun WhatsNewDialog(
    dataStoreManager: AppPreferencesManager,
    onDismiss: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dataStore = dataStoreManager.dataStore
    val LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")

    LaunchedEffect(Unit) {
        val prefs = dataStore.data.first()
        val lastSeenVersion = prefs[LAST_SEEN_VERSION_CODE] ?: 0
        val currentVersion = BuildConfig.VERSION_CODE

        if (currentVersion > lastSeenVersion) {
            showDialog = true
        } else {
            onDismiss()
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = {
                // We don't dismiss on outside click, we force them to click "Got it"
            },
            title = {
                Text(
                    text = "What's New! \uD83C\uDF89",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("We've added some amazing new features:")
                    
                    WhatsNewFeature(
                        icon = Icons.Default.AutoAwesome,
                        title = "Enhanced AI Models",
                        description = "Even clearer enhancements with our upgraded models."
                    )
                    WhatsNewFeature(
                        icon = Icons.Default.Bolt,
                        title = "Faster Processing",
                        description = "Images now enhance up to 30% faster!"
                    )
                    WhatsNewFeature(
                        icon = Icons.Default.Speed,
                        title = "Engagement Rewards",
                        description = "Earn free credits by building your daily streak."
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            dataStore.edit { it[LAST_SEEN_VERSION_CODE] = BuildConfig.VERSION_CODE }
                            showDialog = false
                            onDismiss()
                        }
                    }
                ) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
fun WhatsNewFeature(icon: ImageVector, title: String, description: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
