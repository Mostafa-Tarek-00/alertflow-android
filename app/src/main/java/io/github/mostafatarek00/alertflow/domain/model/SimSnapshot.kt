package io.github.mostafatarek00.alertflow.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CellularServiceState {
    IN_SERVICE,
    OUT_OF_SERVICE,
    EMERGENCY_ONLY,
    POWER_OFF,
    UNKNOWN,
}

@Serializable
enum class SimTargetType {
    SIM_1,
    SIM_2,
    ESIM,
    ANY_ACTIVE_SIM,
    ALL_ACTIVE_SIMS,
    SPECIFIC_SUBSCRIPTION,
}

@Serializable
data class SimSelector(
    val targetType: SimTargetType = SimTargetType.SIM_1,
    val subscriptionId: Int? = null,
) {
    fun displayLabel(): String = when (targetType) {
        SimTargetType.SIM_1 -> "SIM 1"
        SimTargetType.SIM_2 -> "SIM 2"
        SimTargetType.ESIM -> "eSIM"
        SimTargetType.ANY_ACTIVE_SIM -> "Any Active SIM"
        SimTargetType.ALL_ACTIVE_SIMS -> "All Active SIMs"
        SimTargetType.SPECIFIC_SUBSCRIPTION -> "SIM #${subscriptionId ?: "?"}"
    }
}

@Serializable
data class SimSnapshot(
    val subscriptionId: Int,
    val slotIndex: Int,
    val isEmbedded: Boolean = false,
    val displayName: String = "",
    val serviceState: CellularServiceState = CellularServiceState.UNKNOWN,
    val signalLevel: Int = -1,
    val signalDbm: Int? = null,
    val voiceNetworkTypeName: String = "UNKNOWN",
    val dataNetworkTypeName: String = "UNKNOWN",
    val volte: CapabilityReading = CapabilityReading.unavailable(),
    val vowifi: CapabilityReading = CapabilityReading.unavailable(),
    val registrationSummary: String = "",
) {
    val slotLabel: String
        get() = buildString {
            append("SIM ${slotIndex + 1}")
            if (isEmbedded) append(" (eSIM)")
        }

    val isCellularInService: Boolean
        get() = serviceState == CellularServiceState.IN_SERVICE

    val hasCellularSignal: Boolean
        get() = serviceState == CellularServiceState.IN_SERVICE && signalLevel != 0

    val isCellularUnavailable: Boolean
        get() = serviceState == CellularServiceState.OUT_OF_SERVICE ||
            serviceState == CellularServiceState.EMERGENCY_ONLY ||
            serviceState == CellularServiceState.POWER_OFF ||
            (serviceState == CellularServiceState.IN_SERVICE && signalLevel == 0)
}
