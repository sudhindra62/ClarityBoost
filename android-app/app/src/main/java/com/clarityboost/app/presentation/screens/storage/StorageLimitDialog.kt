package com.clarityboost.app.presentation.screens.storage

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
fun StorageLimitDialog(
    usedSize: String,
    limitSize: String,
    onDismiss: () -> Unit,
    onUpgrade: () -> Unit,
    onManageFiles: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Storage Almost Full") },
        text = { Text("You have used $usedSize of your $limitSize free storage.") },
        confirmButton = {
            Button(onClick = {
                onDismiss()
                onUpgrade()
            }) {
                Text("Upgrade to Premium (5GB)")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onDismiss()
                onManageFiles()
            }) {
                Text("Manage Files")
            }
        }
    )
}
