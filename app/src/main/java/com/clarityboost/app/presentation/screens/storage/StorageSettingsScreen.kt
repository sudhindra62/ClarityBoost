package com.clarityboost.app.presentation.screens.storage

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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

                Text(text = "On-Device Media Privacy", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "ClarityBoost processes all photos and videos locally on your device. Enhanced outputs are saved directly to your device gallery and are never uploaded to cloud storage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
