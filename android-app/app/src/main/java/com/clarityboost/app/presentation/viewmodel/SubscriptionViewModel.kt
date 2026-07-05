package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.clarityboost.app.data.model.PurchaseState
import com.clarityboost.app.data.model.SubscriptionStatus
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.SubscriptionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.clarityboost.app.remoteconfig.RemoteConfigManager

@HiltViewModel
class SubscriptionViewModel @Inject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    private val authRepository: AuthRepository,
    private val remoteConfigManager: RemoteConfigManager
) : ViewModel() {

    private val _subscriptionStatus = MutableStateFlow<SubscriptionStatus>(SubscriptionStatus.Free(0, 0))
    val subscriptionStatus: StateFlow<SubscriptionStatus> = _subscriptionStatus.asStateFlow()

    private val _availableProducts = MutableStateFlow<List<ProductDetails>>(emptyList())
    val availableProducts: StateFlow<List<ProductDetails>> = _availableProducts.asStateFlow()

    private val _purchaseState = MutableStateFlow(PurchaseState.IDLE)
    val purchaseState: StateFlow<PurchaseState> = _purchaseState.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _selectedProduct = MutableStateFlow<ProductDetails?>(null)
    val selectedProduct: StateFlow<ProductDetails?> = _selectedProduct.asStateFlow()

    val subscriptionVariant: String
        get() = remoteConfigManager.currentConfig.subscriptionScreenVariant

    init {
        observeSubscription()
        loadProducts()
    }

    private fun observeSubscription() {
        viewModelScope.launch {
            authRepository.authStateFlow()
                .catch { /* ignore */ }
                .collectLatest { user ->
                if (user != null) {
                    subscriptionRepository.getCurrentSubscription(user.uid)
                        .catch { /* ignore */ }
                        .collectLatest { status ->
                        _subscriptionStatus.value = status
                    }
                } else {
                    _subscriptionStatus.value = SubscriptionStatus.Free(0, 0)
                }
            }
        }
    }

    fun loadProducts() {
        viewModelScope.launch {
            subscriptionRepository.getAvailableProducts()
                .catch { emit(emptyList()) }
                .collectLatest { products ->
                _availableProducts.value = products
            }
        }
    }

    fun selectProduct(productDetails: ProductDetails) {
        _selectedProduct.value = productDetails
    }

    fun purchase(activity: Activity) {
        val selected = _selectedProduct.value
        if (selected == null) {
            _errorMessage.value = "No product selected"
            return
        }

        _purchaseState.value = PurchaseState.LOADING
        viewModelScope.launch {
            val result = if (selected.productType == BillingClient.ProductType.SUBS) {
                subscriptionRepository.purchaseSubscription(activity, selected)
            } else {
                subscriptionRepository.purchaseCreditPack(activity, selected)
            }

            if (result.isSuccess) {
                _purchaseState.value = PurchaseState.PENDING // Waiting for listener / backend
            } else {
                _purchaseState.value = PurchaseState.ERROR
                _errorMessage.value = result.exceptionOrNull()?.message ?: "Purchase failed"
            }
        }
    }

    fun restorePurchases() {
        viewModelScope.launch {
            val user = authRepository.getCurrentUser()
            if (user == null) {
                _errorMessage.value = "Not logged in"
                return@launch
            }

            _purchaseState.value = PurchaseState.LOADING
            val result = subscriptionRepository.restorePurchases(user.uid)
            if (result.isSuccess) {
                _purchaseState.value = PurchaseState.SUCCESS
            } else {
                _purchaseState.value = PurchaseState.ERROR
                _errorMessage.value = result.exceptionOrNull()?.message ?: "Restore failed"
            }
        }
    }
}
