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
    /** False while connected devices cannot be read (permission missing or first scan still running). */
    val devicesKnown: Boolean = true,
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
    /** Timestamp of the newest chat message, when the posting app publishes one. */
    val messageTimestampMs: Long? = null,
) {
    /**
     * Identifies one message. Re-posting unchanged content keeps the same id, while a new message
     * in the same conversation gets a new one.
     */
    val messageId: String
        get() = if (messageTimestampMs != null) {
            "$key|$messageTimestampMs"
        } else {
            "$key|${title.hashCode()}|${body.hashCode()}"
        }
}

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
) {
    /** True once at least one SIM reported a real service state (SIM data arrives late on startup). */
    val hasSimReading: Boolean
        get() = sims.any { it.serviceState != CellularServiceState.UNKNOWN }
}
