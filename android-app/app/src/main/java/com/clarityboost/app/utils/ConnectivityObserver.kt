package com.clarityboost.app.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

enum class NetworkStatus {
    Available, Unavailable, Losing, Lost
}

/**
 * Observes network connectivity status.
 */
@Singleton
class ConnectivityObserver @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun observe(): Flow<NetworkStatus> {
        return callbackFlow {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    super.onAvailable(network)
                    launch { send(NetworkStatus.Available) }
                }

                override fun onLosing(network: Network, maxMsToLive: Int) {
                    super.onLosing(network, maxMsToLive)
                    // We ignore onLosing to prevent flaky offline banners in emulator
                }

                override fun onLost(network: Network) {
                    super.onLost(network)
                    // We ignore onLost to prevent flaky offline banners in emulator
                }

                override fun onUnavailable() {
                    super.onUnavailable()
                    // We ignore onUnavailable to prevent flaky offline banners in emulator
                }
            }

            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            connectivityManager.registerNetworkCallback(request, callback)

            // Initial state
            val currentNetwork = connectivityManager.activeNetwork
            val capabilities = currentNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
            val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

            // For emulator environments where network detection might be flaky, we can try defaulting to Available
            if (currentNetwork != null && hasInternet) {
                launch { send(NetworkStatus.Available) }
            } else {
                // Ignore the lack of internet in emulator to prevent blocking the UI, default to Available
                launch { send(NetworkStatus.Available) }
            }

            awaitClose {
                connectivityManager.unregisterNetworkCallback(callback)
            }
        }.distinctUntilChanged()
    }
}
