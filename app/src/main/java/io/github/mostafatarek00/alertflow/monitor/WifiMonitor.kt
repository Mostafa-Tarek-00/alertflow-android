package io.github.mostafatarek00.alertflow.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot
import io.github.mostafatarek00.alertflow.utils.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks Wi-Fi state through callbacks delivered on the main thread.
 *
 * The network name is location data. From Android 12 it only arrives in a callback registered with
 * `FLAG_INCLUDE_LOCATION_INFO`, and in the background only with "Allow all the time" location access.
 */
class WifiMonitor(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(readInitialState())
    val state: StateFlow<WifiSnapshot> = _state.asStateFlow()

    private data class WifiNetwork(val validated: Boolean, val ssid: String?)

    /** Connected Wi-Fi networks. There can be two for a moment while the phone switches. */
    private val networks = LinkedHashMap<Network, WifiNetwork>()
    private var networkCallback: WifiCallback? = null
    private var started = false

    private val wifiStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != WifiManager.WIFI_STATE_CHANGED_ACTION) return
            if (!isWifiEnabled()) networks.clear()
            publish()
        }
    }

    private inner class WifiCallback : ConnectivityManager.NetworkCallback {
        constructor() : super()

        @RequiresApi(Build.VERSION_CODES.S)
        constructor(flags: Int) : super(flags)

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (this !== networkCallback) return
            networks[network] = WifiNetwork(
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                // The name is hidden whenever location access is unavailable, but it cannot change
                // for the same connection.
                ssid = readSsid(caps) ?: networks[network]?.ssid,
            )
            publish()
        }

        override fun onLost(network: Network) {
            if (this !== networkCallback) return
            networks.remove(network)
            publish()
        }
    }

    fun start() {
        if (started) return
        started = true
        _state.value = readInitialState()
        ContextCompat.registerReceiver(
            context,
            wifiStateReceiver,
            IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        registerCallback()
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(wifiStateReceiver) }
        unregisterCallback()
        networks.clear()
    }

    /** Asks for the network name again, for example after location access was granted. */
    fun refreshNow() {
        if (!started) return
        val current = _state.value
        if (current.connected && current.ssid == null && PermissionUtils.hasFineLocation(context)) {
            unregisterCallback()
            registerCallback()
        }
    }

    private fun registerCallback() {
        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            WifiCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO)
        } else {
            WifiCallback()
        }
        networkCallback = callback
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching { connectivityManager.registerNetworkCallback(request, callback, mainHandler) }
    }

    private fun unregisterCallback() {
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }

    private fun publish() {
        val active = runCatching { connectivityManager.activeNetwork }.getOrNull()
        val current = networks[active] ?: networks.values.lastOrNull()
        _state.value = WifiSnapshot(
            enabled = isWifiEnabled() || current != null,
            connected = current != null,
            validated = current?.validated == true,
            ssid = current?.ssid,
        )
    }

    private fun readInitialState(): WifiSnapshot {
        val caps = runCatching {
            connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
        }.getOrNull()
        val connected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        return WifiSnapshot(
            enabled = isWifiEnabled(),
            connected = connected,
            validated = connected && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            ssid = if (connected) readSsid(caps) else null,
        )
    }

    private fun isWifiEnabled(): Boolean = runCatching { wifiManager.isWifiEnabled }.getOrDefault(false)

    private fun readSsid(caps: NetworkCapabilities): String? {
        if (!PermissionUtils.hasFineLocation(context)) return null
        val fromCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cleanSsid((caps.transportInfo as? WifiInfo)?.ssid)
        } else {
            null
        }
        if (fromCallback != null || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return fromCallback
        @Suppress("DEPRECATION")
        return cleanSsid(runCatching { wifiManager.connectionInfo?.ssid }.getOrNull())
    }

    private fun cleanSsid(raw: String?): String? =
        raw?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != UNKNOWN_SSID }

    private companion object {
        const val UNKNOWN_SSID = "<unknown ssid>"
    }
}
