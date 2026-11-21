package com.clarityboost.app.presentation.screens

import android.content.Context
import android.util.Patterns
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.clarityboost.app.presentation.viewmodel.AuthState
import com.clarityboost.app.presentation.viewmodel.AuthViewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch
import timber.log.Timber

@Composable
fun AuthScreen(
    navController: NavController,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val authState by viewModel.authState.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isLoginTab by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var emailError by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(authState) {
        if (authState == AuthState.SUCCESS) {
            navController.navigate("home_screen") {
                popUpTo("auth_screen") { inclusive = true }
            }
        } else if (authState == AuthState.ERROR && errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage ?: "Authentication error")
            viewModel.resetState()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { paddingValues ->
        val scrollState = androidx.compose.foundation.rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // App Logo
            Icon(
                imageVector = Icons.Default.AutoFixHigh,
                contentDescription = "App Logo",
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "ClarityBoost",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Tab Switcher
            TabRow(selectedTabIndex = if (isLoginTab) 0 else 1) {
                Tab(
                    selected = isLoginTab,
                    onClick = { 
                        isLoginTab = true 
                        emailError = false
                    },
                    text = { Text("Login") }
                )
                Tab(
                    selected = !isLoginTab,
                    onClick = { 
                        isLoginTab = false 
                        emailError = false
                    },
                    text = { Text("Sign Up") }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Email Field
            OutlinedTextField(
                value = email,
                onValueChange = { 
                    email = it
                    emailError = false
                },
                label = { Text("Email") },
                isError = emailError,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                supportingText = if (emailError) { { Text("Invalid email format") } } else null
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Password Field
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                trailingIcon = {
                    val image = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(imageVector = image, contentDescription = "Toggle password visibility")
                    }
                }
            )

            if (isLoginTab) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = { navController.navigate("forgot_password_screen") }) {
                        Text("Forgot Password?")
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(32.dp))
            }

            Button(
                onClick = {
                    val isEmailValid = Patterns.EMAIL_ADDRESS.matcher(email).matches()
                    if (!isEmailValid) {
                        emailError = true
                    } else if (password.isNotBlank()) {
                        if (isLoginTab) {
                            viewModel.loginWithEmail(email, password)
                        } else {
                            viewModel.signUpWithEmail(email, password)
                        }
                    } else {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Please enter a password")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = authState != AuthState.LOADING
            ) {
                if (authState == AuthState.LOADING) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(if (isLoginTab) "Login" else "Sign Up")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Divider
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(modifier = Modifier.weight(1f))
                Text(text = "or", modifier = Modifier.padding(horizontal = 16.dp))
                HorizontalDivider(modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Google Sign In
            OutlinedButton(
                onClick = {
                    coroutineScope.launch {
                        handleGoogleSignIn(context, viewModel, snackbarHostState)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = authState != AuthState.LOADING
            ) {
                Text("Continue with Google")
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Continue as Guest
            TextButton(
                onClick = {
                    viewModel.continueAsGuest()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Continue as Guest")
            }

            Spacer(modifier = Modifier.weight(1f))

            // Terms of Service
            val annotatedString = buildAnnotatedString {
                append("By continuing, you agree to our ")
                
                pushStringAnnotation(tag = "TOS", annotation = "https://example.com/terms")
                withStyle(style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)) {
                    append("Terms of Service")
                }
                pop()
                
                append(" and ")
                
                pushStringAnnotation(tag = "PRIVACY", annotation = "https://example.com/privacy")
                withStyle(style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)) {
                    append("Privacy Policy")
                }
                pop()
                
                append(".")
            }
            
            ClickableText(
                text = annotatedString,
                style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                onClick = { offset ->
                    annotatedString.getStringAnnotations(tag = "TOS", start = offset, end = offset).firstOrNull()?.let {
                        navController.navigate("in_app_web_view_screen?url=file:///android_asset/legal/TermsOfService.html&title=Terms%20of%20Service")
                    }
                    annotatedString.getStringAnnotations(tag = "PRIVACY", start = offset, end = offset).firstOrNull()?.let {
                        navController.navigate("in_app_web_view_screen?url=file:///android_asset/legal/PrivacyPolicy.html&title=Privacy%20Policy")
                    }
                }
            )
        }
    }
}

private suspend fun handleGoogleSignIn(
    context: Context, 
    viewModel: AuthViewModel,
    snackbarHostState: SnackbarHostState
) {
    val credentialManager = CredentialManager.create(context)
    
    // Use the Web Client ID generated from google-services.json
    val webClientId = "136964766734-7c1hgm8nnvoado4lc5qai0rq9eb0upc0.apps.googleusercontent.com"

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(webClientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    try {
        val result = credentialManager.getCredential(request = request, context = context)
        val credential = result.credential

        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            viewModel.loginWithGoogle(googleIdTokenCredential.idToken)
        } else {
            Timber.e("Unexpected type of credential")
            snackbarHostState.showSnackbar("Invalid credential type received.")
        }
    } catch (e: GetCredentialException) {
        Timber.e(e, "GetCredentialException")
        snackbarHostState.showSnackbar("Google Sign-In canceled or configuration incomplete. Please ensure SHA-1 is added to Firebase Console.")
    } catch (e: Exception) {
        Timber.e(e, "Exception")
        snackbarHostState.showSnackbar("An error occurred during Google Sign-In.")
    }
}
