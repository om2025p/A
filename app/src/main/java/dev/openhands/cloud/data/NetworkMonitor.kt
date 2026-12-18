package dev.openhands.cloud.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NetworkMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val _status = MutableStateFlow<NetworkStatus>(NetworkStatus.Unknown)
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()
    private var callback: ConnectivityManager.NetworkCallback? = null

    fun start() {
        if (callback != null || connectivityManager == null) return
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh()

            override fun onLost(network: Network) = refresh()

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (network == connectivityManager?.activeNetwork) {
                    _status.value = toStatus(capabilities)
                }
            }

            override fun onUnavailable() {
                _status.value = NetworkStatus.Offline
            }
        }
        try {
            connectivityManager.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                networkCallback,
            )
            callback = networkCallback
            refresh()
        } catch (error: Exception) {
            Log.w(TAG, "Unable to register network callback", error)
            _status.value = NetworkStatus.Unknown
        }
    }

    fun refresh() {
        val manager = connectivityManager ?: return
        val network = manager.activeNetwork
        val capabilities = network?.let(manager::getNetworkCapabilities)
        _status.value = if (capabilities == null) NetworkStatus.Offline else toStatus(capabilities)
    }

    fun isUsable(): Boolean = _status.value.isUsable

    private fun toStatus(capabilities: NetworkCapabilities): NetworkStatus {
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return NetworkStatus.Offline
        val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Transport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Transport.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Transport.ETHERNET
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> Transport.VPN
            else -> Transport.OTHER
        }
        return if (validated) NetworkStatus.Online(transport, true) else NetworkStatus.Limited(transport)
    }

    private companion object {
        const val TAG = "NetworkMonitor"
    }
}
