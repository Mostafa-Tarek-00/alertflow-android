package io.github.mostafatarek00.alertflow.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class WifiSnapshot(
    val enabled: Boolean = false,
    val connected: Boolean = false,
    val validated: Boolean = false,
    val ssid: String? = null,
)

@Serializable
enum class ChargingStatus {
    CHARGING,
    DISCHARGING,
    FULL,
    NOT_CHARGING,
    UNKNOWN,
}

@Serializable
enum class PowerSource {
    NONE,
    AC,
    USB,
    WIRELESS,
    DOCK,
    UNKNOWN,
}

@Serializable
data class BatterySnapshot(
    val levelPercent: Int = -1,
    val chargingStatus: ChargingStatus = ChargingStatus.UNKNOWN,
    val powerSource: PowerSource = PowerSource.NONE,
    val temperatureTenthsC: Int? = null,
) {
    val isPluggedIn: Boolean
        get() = powerSource != PowerSource.NONE && powerSource != PowerSource.UNKNOWN

    val isChargingOrFull: Boolean
        get() = chargingStatus == ChargingStatus.CHARGING ||
            chargingStatus == ChargingStatus.FULL ||
            isPluggedIn

    val isDischarging: Boolean
        get() = levelPercent >= 0 && !isChargingOrFull

    val temperatureCelsius: Double?
        get() = temperatureTenthsC?.let { it / 10.0 }
}

@Serializable
data class BluetoothSnapshot(
    val adapterEnabled: Boolean = false,
    val connectedDeviceNames: Set<String> = emptySet(),
) {
    val hasAnyConnectedDevice: Boolean
        get() = connectedDeviceNames.isNotEmpty()
}

@Serializable
data class PostedNotificationSnapshot(
    val key: String,
    val packageName: String,
    val title: String,
    val body: String,
    val postedAtMs: Long,
)

@Serializable
enum class ImsDetectionMode {
    STANDARD_API,
    SHIZUKU_ENHANCED,
}

@Serializable
data class DeviceSnapshot(
    val timestampMs: Long = 0L,
    val sims: List<SimSnapshot> = emptyList(),
    val wifi: WifiSnapshot = WifiSnapshot(),
    val airplaneModeOn: Boolean = false,
    val battery: BatterySnapshot = BatterySnapshot(),
    val bluetooth: BluetoothSnapshot = BluetoothSnapshot(),
    val activeNotifications: List<PostedNotificationSnapshot> = emptyList(),
    val isPhoneCallActive: Boolean = false,
    val imsDetectionMode: ImsDetectionMode = ImsDetectionMode.STANDARD_API,
)
