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
import androidx.core.content.ContextCompat
import io.github.mostafatarek00.alertflow.domain.model.BluetoothSnapshot
import io.github.mostafatarek00.alertflow.utils.PermissionUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors Bluetooth adapter state and ACL connected devices safely.
 * `BLUETOOTH_CONNECT` is strictly opt-in on Android 12+; if not granted, adapter state
 * still reports safely with zero SecurityExceptions.
 */
class BluetoothMonitor(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(readInitialState())
    val state: StateFlow<BluetoothSnapshot> = _state.asStateFlow()

    private var started = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val stateInt = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = stateInt == BluetoothAdapter.STATE_ON
                    _state.value = if (enabled) {
                        _state.value.copy(adapterEnabled = true)
                    } else {
                        BluetoothSnapshot(adapterEnabled = false, connectedDeviceNames = emptySet())
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val device = extractDevice(intent) ?: return
                    val name = safeDeviceName(device)
                    _state.value = _state.value.copy(
                        adapterEnabled = true,
                        connectedDeviceNames = _state.value.connectedDeviceNames + name,
                    )
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val device = extractDevice(intent) ?: return
                    val name = safeDeviceName(device)
                    _state.value = _state.value.copy(
                        connectedDeviceNames = _state.value.connectedDeviceNames - name,
                    )
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        _state.value = readInitialState()
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(receiver) }
    }

    fun refreshNow() {
        _state.value = readInitialState()
    }

    @SuppressLint("MissingPermission")
    private fun readInitialState(): BluetoothSnapshot {
        val bt = adapter ?: return BluetoothSnapshot()
        val enabled = runCatching { bt.isEnabled }.getOrDefault(false)
        if (!enabled) return BluetoothSnapshot(adapterEnabled = false)
        if (!PermissionUtils.hasBluetoothConnect(context)) {
            return BluetoothSnapshot(adapterEnabled = true)
        }

        val connected = mutableSetOf<String>()
        runCatching {
            val gattDevices = bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT).orEmpty()
            gattDevices.forEach { connected.add(safeDeviceName(it)) }
        }
        return BluetoothSnapshot(
            adapterEnabled = true,
            connectedDeviceNames = connected,
        )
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
}
