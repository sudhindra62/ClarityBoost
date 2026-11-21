package com.clarityboost.app.notification

import androidx.compose.material3.*
import androidx.compose.runtime.Composable

@Composable
fun NotificationPermissionDialog(
    showDialog: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    if (showDialog) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Stay Updated") },
            text = { Text("Enable notifications to know when your photos are ready") },
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text("Enable")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Not Now")
                }
            }
        )
    }
}
