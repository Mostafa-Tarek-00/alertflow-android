package io.github.mostafatarek00.alertflow.monitor

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class WifiMonitor(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val _state = MutableStateFlow(readInitialState())
    val state: StateFlow<WifiSnapshot> = _state.asStateFlow()

    private var started = false

    private val wifiStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == WifiManager.WIFI_STATE_CHANGED_ACTION) {
                val enabled = wifiManager.isWifiEnabled
                _state.value = _state.value.copy(
                    enabled = enabled,
                    connected = if (enabled) _state.value.connected else false,
                    validated = if (enabled) _state.value.validated else false,
                    ssid = if (enabled) _state.value.ssid else null,
                )
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshActiveWifi(network)
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            updateFromCapabilities(caps)
        }

        override fun onLost(network: Network) {
            val activeCaps = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
            if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                updateFromCapabilities(activeCaps)
            } else {
                _state.value = _state.value.copy(
                    enabled = wifiManager.isWifiEnabled,
                    connected = false,
                    validated = false,
                    ssid = null,
                )
            }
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
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching { connectivityManager.registerNetworkCallback(request, networkCallback) }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(wifiStateReceiver) }
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
    }

    private fun readInitialState(): WifiSnapshot {
        val enabled = runCatching { wifiManager.isWifiEnabled }.getOrDefault(false)
        val caps = runCatching {
            connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
        }.getOrNull()
        val connected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val validated = connected && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return WifiSnapshot(
            enabled = enabled,
            connected = connected,
            validated = validated,
            ssid = if (connected) extractSsid(caps) else null,
        )
    }

    private fun refreshActiveWifi(network: Network) {
        val caps = runCatching { connectivityManager.getNetworkCapabilities(network) }.getOrNull()
        if (caps != null) {
            updateFromCapabilities(caps)
        } else {
            _state.value = _state.value.copy(enabled = true, connected = true)
        }
    }

    private fun updateFromCapabilities(caps: NetworkCapabilities) {
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val validated = isWifi && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        _state.value = WifiSnapshot(
            enabled = runCatching { wifiManager.isWifiEnabled }.getOrDefault(isWifi),
            connected = isWifi,
            validated = validated,
            ssid = if (isWifi) extractSsid(caps) else null,
        )
    }

    private fun extractSsid(caps: NetworkCapabilities?): String? {
        val hasFineLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFineLocation) return null

        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (caps?.transportInfo as? WifiInfo)?.ssid
        } else {
            @Suppress("DEPRECATION")
            runCatching { wifiManager.connectionInfo?.ssid }.getOrNull()
        } ?: return null

        val clean = raw.removeSurrounding("\"")
        return clean.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }
}
