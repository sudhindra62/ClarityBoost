package com.clarityboost.app.presentation.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.clarityboost.app.presentation.viewmodel.DeleteAccountViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteAccountScreen(
    navController: NavController,
    viewModel: DeleteAccountViewModel = hiltViewModel()
) {
    val deleteState by viewModel.deleteState.collectAsState()
    var confirmationText by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(deleteState) {
        if (deleteState is DeleteAccountViewModel.DeleteState.Success) {
            navController.navigate("auth_screen") {
                popUpTo("delete_account_screen") { inclusive = true }
            }
        } else if (deleteState is DeleteAccountViewModel.DeleteState.Error) {
            val error = (deleteState as DeleteAccountViewModel.DeleteState.Error).message
            snackbarHostState.showSnackbar(error)
            viewModel.resetState()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Delete Account") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Warning",
                modifier = Modifier
                    .size(64.dp)
                    .align(Alignment.CenterHorizontally),
                tint = MaterialTheme.colorScheme.error
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "Permanent Action",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text("By deleting your account, you will permanently lose:")
            Spacer(modifier = Modifier.height(8.dp))
            BulletPoint("Firebase Auth account")
            BulletPoint("All Firestore user data")
            BulletPoint("All Firebase Storage files (photos/videos)")
            BulletPoint("All processing history")
            BulletPoint("Active subscriptions (will be canceled)")
            BulletPoint("This completes within 30 days as per GDPR.")

            Spacer(modifier = Modifier.height(32.dp))
            
            OutlinedTextField(
                value = confirmationText,
                onValueChange = { confirmationText = it },
                label = { Text("Type DELETE to confirm") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = confirmationText.isNotEmpty() && confirmationText != "DELETE"
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = { viewModel.deleteAccount() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = confirmationText == "DELETE" && deleteState !is DeleteAccountViewModel.DeleteState.Loading,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                if (deleteState is DeleteAccountViewModel.DeleteState.Loading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                } else {
                    Text("Delete My Account")
                }
            }
        }
    }
}

@Composable
private fun BulletPoint(text: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp)) {
        Text("•", modifier = Modifier.padding(end = 8.dp))
        Text(text)
    }
}
