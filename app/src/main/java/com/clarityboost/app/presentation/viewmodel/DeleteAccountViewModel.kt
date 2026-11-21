package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class DeleteAccountViewModel @Inject constructor(
    private val auth: FirebaseAuth,
    private val functions: FirebaseFunctions
) : ViewModel() {

    private val _deleteState = MutableStateFlow<DeleteState>(DeleteState.Idle)
    val deleteState: StateFlow<DeleteState> = _deleteState.asStateFlow()

    fun deleteAccount() {
        if (auth.currentUser == null) return
        
        viewModelScope.launch {
            _deleteState.value = DeleteState.Loading
            try {
                // Call cloud function to delete all user data and Auth account
                functions
                    .getHttpsCallable("deleteUserAccount")
                    .call()
                    .await()
                
                auth.signOut()
                _deleteState.value = DeleteState.Success
            } catch (e: Exception) {
                Timber.e(e, "Error deleting account")
                _deleteState.value = DeleteState.Error("Failed to delete account: ${e.message}")
            }
        }
    }

    fun resetState() {
        _deleteState.value = DeleteState.Idle
    }

    sealed class DeleteState {
        object Idle : DeleteState()
        object Loading : DeleteState()
        object Success : DeleteState()
        data class Error(val message: String) : DeleteState()
    }
}
