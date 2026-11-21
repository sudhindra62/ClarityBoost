package com.clarityboost.app.presentation.screens.storage

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.clarityboost.app.presentation.viewmodel.StorageViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageSettingsScreen(
    viewModel: StorageViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onUpgradeClick: () -> Unit
) {
    val context = LocalContext.current
    val localCacheSize by viewModel.localCacheSize.collectAsState()
    val cloudUsed by viewModel.cloudStorageUsed.collectAsState()
    val storageLimit by viewModel.storageLimit.collectAsState()
    val isPremium by viewModel.isPremium.collectAsState()
    val storedFiles by viewModel.storedFiles.collectAsState()
    val autoDeleteEnabled by viewModel.autoDeleteEnabled.collectAsState()
    
    var showDeleteAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Storage Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(text = "Local Cache", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = localCacheSize)
                    Button(onClick = { 
                        viewModel.clearLocalCache()
                        Toast.makeText(context, "Freed $localCacheSize", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Clear Cache")
                    }
                }
            }
            
            item {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(text = "Cloud Storage", style = MaterialTheme.typography.titleMedium)
                val progress = if (storageLimit > 0) cloudUsed.toFloat() / storageLimit else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
                Text(text = "Used ${viewModel.formatSize(cloudUsed)} of ${viewModel.formatSize(storageLimit)}")
                
                if (!isPremium) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = onUpgradeClick, modifier = Modifier.fillMaxWidth()) {
                        Text("Upgrade to Premium (5GB)")
                    }
                }
            }
            
            item {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Auto-delete originals after 7 days")
                    Switch(
                        checked = autoDeleteEnabled,
                        onCheckedChange = { viewModel.setAutoDelete(it) }
                    )
                }
            }
            
            item {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Manage Cloud Files", style = MaterialTheme.typography.titleMedium)
                    if (storedFiles.isNotEmpty()) {
                        TextButton(onClick = { showDeleteAllDialog = true }) {
                            Text("Delete All")
                        }
                    }
                }
            }
            
            items(storedFiles) { file ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = file.name)
                        Text(text = "${viewModel.formatSize(file.size)} • ${file.date}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { viewModel.deleteCloudFile(file.id) }) {
                        Text("Delete")
                    }
                }
            }
        }
        
        if (showDeleteAllDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteAllDialog = false },
                title = { Text("Delete All Originals?") },
                text = { Text("This will permanently remove all your original files from cloud storage.") },
                confirmButton = {
                    Button(onClick = {
                        viewModel.deleteAllCloudFiles()
                        showDeleteAllDialog = false
                    }) {
                        Text("Delete All Originals")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteAllDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
