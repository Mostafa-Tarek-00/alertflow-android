package io.github.mostafatarek00.alertflow.monitor

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import io.github.mostafatarek00.alertflow.domain.model.BluetoothSnapshot
import io.github.mostafatarek00.alertflow.utils.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors Bluetooth adapter state and connected devices. All state lives on the main thread.
 *
 * Android has no single list of connected devices, so one scan over the common profiles finds the
 * ones connected before monitoring started and broadcasts keep the list current from there.
 * `BLUETOOTH_CONNECT` is strictly opt-in on Android 12+; without it only the adapter state is known.
 */
class BluetoothMonitor(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Connected device names by address: two devices can share a name. */
    private val connectedDevices = LinkedHashMap<String, String>()
    private val pendingProfiles = mutableSetOf<Int>()
    private var devicesKnown = false
    private var started = false

    private val _state = MutableStateFlow(BluetoothSnapshot(adapterEnabled = isAdapterEnabled(), devicesKnown = false))
    val state: StateFlow<BluetoothSnapshot> = _state.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    connectedDevices.clear()
                    pendingProfiles.clear()
                    // Nothing is connected right after the adapter is switched, so no scan is needed.
                    devicesKnown = PermissionUtils.hasBluetoothConnect(context)
                    publish()
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = extractDevice(intent) ?: return
                    connectedDevices[device.address] = safeDeviceName(device)
                    publish()
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device = extractDevice(intent) ?: return
                    connectedDevices.remove(device.address)
                    publish()
                }
            }
        }
    }

    private val scanTimeout = Runnable {
        pendingProfiles.clear()
        finishScanIfDone()
    }

    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        connectedDevices.clear()
        devicesKnown = false
        publish()
        scanConnectedDevices()
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(receiver) }
        mainHandler.removeCallbacks(scanTimeout)
        pendingProfiles.clear()
    }

    /** Scans once the permission is granted. Never clears devices that are already tracked. */
    fun refreshNow() {
        if (started && !devicesKnown && pendingProfiles.isEmpty()) scanConnectedDevices()
    }

    @SuppressLint("MissingPermission")
    private fun scanConnectedDevices() {
        val bluetooth = adapter ?: return
        if (!isAdapterEnabled() || !PermissionUtils.hasBluetoothConnect(context)) return

        runCatching { bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT).orEmpty() }
            .getOrDefault(emptyList())
            .forEach { connectedDevices[it.address] = safeDeviceName(it) }

        pendingProfiles += scannedProfiles()
        for (profile in scannedProfiles()) {
            val requested = runCatching {
                bluetooth.getProfileProxy(context, profileListener(bluetooth), profile)
            }.getOrDefault(false)
            if (!requested) pendingProfiles -= profile
        }
        mainHandler.removeCallbacks(scanTimeout)
        mainHandler.postDelayed(scanTimeout, SCAN_TIMEOUT_MS)
        finishScanIfDone()
    }

    @SuppressLint("MissingPermission")
    private fun profileListener(bluetooth: BluetoothAdapter) = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            val devices = runCatching { proxy.connectedDevices }.getOrDefault(emptyList())
            runCatching { bluetooth.closeProfileProxy(profile, proxy) }
            mainHandler.post {
                // A result that arrives after the adapter was switched is outdated.
                if (!pendingProfiles.remove(profile)) return@post
                devices.forEach { connectedDevices[it.address] = safeDeviceName(it) }
                finishScanIfDone()
            }
        }

        override fun onServiceDisconnected(profile: Int) = Unit
    }

    private fun finishScanIfDone() {
        if (pendingProfiles.isNotEmpty() || !started) return
        mainHandler.removeCallbacks(scanTimeout)
        devicesKnown = true
        publish()
    }

    private fun publish() {
        val enabled = isAdapterEnabled()
        _state.value = BluetoothSnapshot(
            adapterEnabled = enabled,
            connectedDeviceNames = if (enabled) connectedDevices.values.toSet() else emptySet(),
            devicesKnown = devicesKnown,
        )
    }

    private fun isAdapterEnabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    private fun scannedProfiles(): List<Int> = buildList {
        add(BluetoothProfile.HEADSET)
        add(BluetoothProfile.A2DP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(BluetoothProfile.HEARING_AID)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(BluetoothProfile.LE_AUDIO)
    }

    private fun extractDevice(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String {
        if (!PermissionUtils.hasBluetoothConnect(context)) return "Bluetooth Device"
        return runCatching {
            device.name?.takeIf { it.isNotBlank() } ?: device.address?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: "Bluetooth Device"
    }

    private companion object {
        const val SCAN_TIMEOUT_MS = 4_000L
    }
}
