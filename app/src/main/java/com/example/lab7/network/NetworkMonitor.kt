package com.example.lab7.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class NetworkMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun isCurrentlyOnline(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
        return hasValidatedInternet(capabilities)
    }

    fun observeIsOnline(): Flow<Boolean> = callbackFlow {
        val initialStatus = isCurrentlyOnline()
        Log.d(TAG, "Stan początkowy dostępu do internetu (VALIDATED): $initialStatus")
        trySend(initialStatus)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val capabilities = connectivityManager.getNetworkCapabilities(network)
                val validated = hasValidatedInternet(capabilities)
                Log.d(TAG, "onAvailable: potwierdzony internet = $validated")
                trySend(validated)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val validated = hasValidatedInternet(networkCapabilities)
                Log.d(TAG, "onCapabilitiesChanged: potwierdzony internet = $validated")
                trySend(validated)
            }

            override fun onLost(network: Network) {
                val activeNetwork = connectivityManager.activeNetwork
                val stillOnline = activeNetwork != null &&
                    activeNetwork != network &&
                    hasValidatedInternet(connectivityManager.getNetworkCapabilities(activeNetwork))
                Log.d(TAG, "onLost: potwierdzony internet = $stillOnline")
                trySend(stillOnline)
            }

            override fun onUnavailable() {
                Log.d(TAG, "onUnavailable: potwierdzony internet = false")
                trySend(false)
            }
        }

        connectivityManager.registerDefaultNetworkCallback(callback)
        Log.d(TAG, "Zarejestrowano NetworkCallback dla sieci domyślnej")

        awaitClose {
            runCatching {
                connectivityManager.unregisterNetworkCallback(callback)
            }
            Log.d(TAG, "Wyrejestrowano NetworkCallback dla sieci domyślnej")
        }
    }.distinctUntilChanged()

    private fun hasValidatedInternet(capabilities: NetworkCapabilities?): Boolean {
        return capabilities != null &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    companion object {
        private const val TAG = "NetworkMonitor"
    }
}
