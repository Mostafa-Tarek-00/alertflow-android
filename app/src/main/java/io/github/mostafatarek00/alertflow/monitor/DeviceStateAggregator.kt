package io.github.mostafatarek00.alertflow.monitor

import android.content.Context
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class DeviceStateAggregator(
    context: Context,
    private val scope: CoroutineScope,
) {
    val standardImsProbe = StandardImsProbe(context)
    val shizukuImsProbe = ShizukuImsProbe(standardImsProbe)

    private val wifiMonitor = WifiMonitor(context)
    private val airplaneMonitor = AirplaneModeMonitor(context)
    private val batteryMonitor = BatteryMonitor(context)
    private val bluetoothMonitor = BluetoothMonitor(context)
    private val telephonyMonitor = TelephonyMonitor(
        context = context,
        scope = scope,
        standardImsProbe = standardImsProbe,
        shizukuImsProbe = shizukuImsProbe,
        wifiConnectedProvider = { wifiMonitor.state.value.connected },
        airplaneModeProvider = { airplaneMonitor.airplaneModeOn.value },
    )

    private val _snapshot = MutableStateFlow(DeviceSnapshot())
    val snapshot: StateFlow<DeviceSnapshot> = _snapshot.asStateFlow()
    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuImsProbe.statusFlow

    /** Known here before it reaches [snapshot], so an alert never starts ringing into a call. */
    val isPhoneCallActive: StateFlow<Boolean> = telephonyMonitor.isPhoneCallActive

    private var started = false
    private var collectJob: Job? = null
    private var imsReprobeTriggerJob: Job? = null

    fun start() {
        if (started) return
        started = true
        wifiMonitor.start()
        airplaneMonitor.start()
        batteryMonitor.start()
        bluetoothMonitor.start()
        telephonyMonitor.start()

        val coreFlow = combine(
            telephonyMonitor.sims,
            wifiMonitor.state,
            airplaneMonitor.airplaneModeOn,
            batteryMonitor.state,
            telephonyMonitor.imsMode,
        ) { sims, wifi, airplane, battery, imsMode ->
            CoreRadioState(sims, wifi, airplane, battery, imsMode)
        }

        collectJob = scope.launch {
            combine(
                coreFlow,
                bluetoothMonitor.state,
                NotificationObserverStore.activeNotifications,
                telephonyMonitor.isPhoneCallActive,
            ) { core, bt, notifications, callActive ->
                DeviceSnapshot(
                    timestampMs = System.currentTimeMillis(),
                    sims = core.sims,
                    wifi = core.wifi,
                    airplaneModeOn = core.airplane,
                    battery = core.battery,
                    bluetooth = bt,
                    activeNotifications = notifications,
                    isPhoneCallActive = callActive,
                    imsDetectionMode = core.imsMode,
                )
            }.collect { combined ->
                _snapshot.value = combined
            }
        }

        imsReprobeTriggerJob = scope.launch {
            combine(
                wifiMonitor.state.map { it.connected }.distinctUntilChanged(),
                airplaneMonitor.airplaneModeOn,
            ) { wifiConnected, airplaneOn -> wifiConnected to airplaneOn }
                .distinctUntilChanged()
                .collect {
                    telephonyMonitor.requestReprobe()
                }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        collectJob?.cancel()
        collectJob = null
        imsReprobeTriggerJob?.cancel()
        imsReprobeTriggerJob = null
        telephonyMonitor.stop()
        bluetoothMonitor.stop()
        wifiMonitor.stop()
        airplaneMonitor.stop()
        batteryMonitor.stop()
    }

    fun refreshNow() {
        telephonyMonitor.refreshNow()
        wifiMonitor.refreshNow()
        bluetoothMonitor.refreshNow()
    }

    fun setEnhancedImsEnabled(enabled: Boolean) {
        telephonyMonitor.setEnhancedImsEnabled(enabled)
    }

    private data class CoreRadioState(
        val sims: List<io.github.mostafatarek00.alertflow.domain.model.SimSnapshot>,
        val wifi: io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot,
        val airplane: Boolean,
        val battery: io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot,
        val imsMode: io.github.mostafatarek00.alertflow.domain.model.ImsDetectionMode,
    )
}
