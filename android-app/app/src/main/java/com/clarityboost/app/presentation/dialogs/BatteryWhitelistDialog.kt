package com.clarityboost.app.presentation.dialogs

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.clarityboost.app.data.local.AppPreferencesManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import kotlinx.coroutines.tasks.await

@Composable
fun BatteryWhitelistDialog(
    context: Context,
    dataStoreManager: AppPreferencesManager,
    onDismiss: () -> Unit
) {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    var showDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dataStore = dataStoreManager.dataStore
    val HAS_SHOWN_BATTERY_PROMPT = booleanPreferencesKey("has_shown_battery_prompt")

    val manufacturer = Build.MANUFACTURER.lowercase()
    val needsOptimization = manufacturer in listOf("xiaomi", "oppo", "vivo", "realme", "huawei", "letv")

    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val prefs = dataStore.data.first()
            val hasShown = prefs[HAS_SHOWN_BATTERY_PROMPT] ?: false

            if (!hasShown && needsOptimization && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                    try {
                        val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
                        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        val uid = auth.currentUser?.uid
                        if (uid != null) {
                            val docInfo = firestore.collection("users").document(uid).get().await()
                            val totalEnhancements = docInfo.getLong("totalEnhancements") ?: 0L
                            if (totalEnhancements >= 1) {
                                showDialog = true
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = {
                scope.launch {
                    dataStore.edit { it[HAS_SHOWN_BATTERY_PROMPT] = true }
                    showDialog = false
                    onDismiss()
                }
            },
            title = {
                Text(
                    text = "Don't Miss Enhancements!",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    "Your device ($manufacturer) heavily restricts background apps. To receive timely notifications when your enhancements are complete, please allow ClarityBoost to run in the background."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            dataStore.edit { it[HAS_SHOWN_BATTERY_PROMPT] = true }
                            showDialog = false
                            
                            val intent = Intent().apply {
                                action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                            onDismiss()
                        }
                    }
                ) {
                    Text("Allow Background Use")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            dataStore.edit { it[HAS_SHOWN_BATTERY_PROMPT] = true }
                            showDialog = false
                            onDismiss()
                        }
                    }
                ) {
                    Text("Maybe Later")
                }
            }
        )
    }
}
