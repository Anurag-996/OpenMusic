package com.openmusic.app.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/**
 * Monitors Android network connectivity transitions and automatically invalidates
 * the DNS cache when switching interfaces (Wi-Fi <-> Cellular <-> VPN).
 *
 * Exposes an observable [isConnected] [StateFlow] representing current online reachability.
 *
 * @param context Application context used to acquire [ConnectivityManager].
 */
class NetworkStateMonitor(context: Context) {

    companion object {
        private const val TAG = "OM-Network"

        /**
         * Returns `true` when the active network is Wi-Fi.
         */
        fun isWifiConnected(context: Context): Boolean {
            return try {
                val cm = context.applicationContext
                    .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Returns `true` when the active network is metered (e.g. cellular data).
         */
        fun isMeteredConnection(context: Context): Boolean {
            return try {
                val cm = context.applicationContext
                    .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Returns the system-estimated downstream link bandwidth in kbps, or `null` if unavailable.
         */
        fun downstreamBandwidthKbps(context: Context): Int? {
            return try {
                val cm = context.applicationContext
                    .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val network = cm.activeNetwork ?: return null
                val caps = cm.getNetworkCapabilities(network) ?: return null
                caps.linkDownstreamBandwidthKbps.takeIf { it > 0 }
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Returns `true` when a Bluetooth A2DP or BLE audio output device is currently connected.
         */
        fun isBluetoothAudioConnected(context: Context): Boolean {
            return try {
                val am = context.applicationContext
                    .getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
                    dev.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        dev.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        dev.type == android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isConnected = MutableStateFlow(checkCurrentConnectivity())

    /**
     * Hot [StateFlow] emitting `true` if internet connectivity is available, `false` otherwise.
     */
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    /**
     * Internal network callback handling interface state changes and DNS cache clearing.
     */
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Timber.tag(TAG).i("Network connected. Invalidating DNS cache.")
            _isConnected.value = true
            NetworkClientProvider.resilientDns.invalidate()
        }

        override fun onLost(network: Network) {
            Timber.tag(TAG).w("Network lost.")
            _isConnected.value = checkCurrentConnectivity()
            NetworkClientProvider.resilientDns.invalidate()
            runCatching { NetworkClientProvider.sharedConnectionPool.evictAll() }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            _isConnected.value = hasInternet
        }
    }

    /**
     * Registers the network callback with [ConnectivityManager] to monitor internet state.
     */
    fun start() {
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
            Timber.tag(TAG).d("NetworkStateMonitor started")
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to register network callback")
        }
    }

    /**
     * Unregisters the network callback to prevent resource leaks during shutdown.
     */
    fun stop() {
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {}
    }

    /**
     * Synchronously interrogates [ConnectivityManager] to determine if active network has internet capability.
     */
    private fun checkCurrentConnectivity(): Boolean {
        return try {
            val activeNetwork = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }
}
