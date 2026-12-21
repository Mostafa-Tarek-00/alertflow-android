package io.github.mostafatarek00.alertflow.helpers

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.ChargingStatus
import io.github.mostafatarek00.alertflow.domain.model.DetectionConfidence
import io.github.mostafatarek00.alertflow.domain.model.PowerSource
import io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot
import io.github.mostafatarek00.alertflow.monitor.ShizukuStatus

/**
 * Localized labels for Live Diagnostics & Shizuku status (eliminates raw enum names in UI).
 */
object DiagnosticDisplayHelper {

    @Composable
    fun serviceStateLabel(state: CellularServiceState): String = when (state) {
        CellularServiceState.IN_SERVICE -> stringResource(R.string.cell_in_service)
        CellularServiceState.OUT_OF_SERVICE -> stringResource(R.string.cell_out_of_service)
        CellularServiceState.EMERGENCY_ONLY -> stringResource(R.string.cell_emergency)
        CellularServiceState.POWER_OFF -> stringResource(R.string.cell_power_off)
        CellularServiceState.UNKNOWN -> stringResource(R.string.cap_unknown)
    }

    @Composable
    fun capabilityStateLabel(state: CapabilityState): String = when (state) {
        CapabilityState.ACTIVE -> stringResource(R.string.cap_active)
        CapabilityState.INACTIVE -> stringResource(R.string.cap_inactive)
        CapabilityState.UNKNOWN -> stringResource(R.string.cap_unknown)
    }

    @Composable
    fun confidenceLabel(confidence: DetectionConfidence): String = when (confidence) {
        DetectionConfidence.HIGH -> stringResource(R.string.conf_high)
        DetectionConfidence.MEDIUM -> stringResource(R.string.conf_medium)
        DetectionConfidence.LOW -> stringResource(R.string.conf_low)
        DetectionConfidence.NONE -> stringResource(R.string.conf_none)
    }

    @Composable
    fun chargingStatusLabel(status: ChargingStatus): String = when (status) {
        ChargingStatus.CHARGING -> stringResource(R.string.bat_charging)
        ChargingStatus.DISCHARGING -> stringResource(R.string.bat_discharging)
        ChargingStatus.FULL -> stringResource(R.string.charging_full)
        ChargingStatus.NOT_CHARGING -> stringResource(R.string.bat_not_charging)
        ChargingStatus.UNKNOWN -> stringResource(R.string.cap_unknown)
    }

    @Composable
    fun powerSourceLabel(source: PowerSource): String = when (source) {
        PowerSource.NONE -> stringResource(R.string.power_none)
        PowerSource.AC -> stringResource(R.string.power_ac)
        PowerSource.USB -> stringResource(R.string.power_usb)
        PowerSource.WIRELESS -> stringResource(R.string.power_wireless)
        PowerSource.DOCK -> stringResource(R.string.power_dock)
        PowerSource.UNKNOWN -> stringResource(R.string.cap_unknown)
    }

    @Composable
    fun wifiSummary(wifi: WifiSnapshot): String {
        val parts = mutableListOf<String>()
        parts.add(if (wifi.enabled) stringResource(R.string.wifi_enabled) else stringResource(R.string.wifi_disabled))
        if (wifi.connected) parts.add(stringResource(R.string.wifi_connected))
        if (wifi.validated) parts.add(stringResource(R.string.wifi_validated))
        val base = parts.joinToString(" • ")
        return if (!wifi.ssid.isNullOrBlank()) "$base (${wifi.ssid})" else base
    }

    @Composable
    fun shizukuStatusLabel(status: ShizukuStatus): String = when (status) {
        ShizukuStatus.NOT_RUNNING -> stringResource(R.string.shizuku_not_running)
        ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.shizuku_perm_required)
        ShizukuStatus.READY -> stringResource(R.string.shizuku_ready)
    }
}

