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
    val imsDetectionMode: ImsDetectionMode = ImsDetectionMode.STANDARD_API,
)
