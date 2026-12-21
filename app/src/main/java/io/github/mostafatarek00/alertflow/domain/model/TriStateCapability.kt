package io.github.mostafatarek00.alertflow.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CapabilityState {
    ACTIVE,
    INACTIVE,
    UNKNOWN,
}

@Serializable
enum class DetectionSource {
    EXACT_IMS,
    SERVICE_STATE_IWLAN,
    SERVICE_STATE_VOICE_PS,
    VOICE_NETWORK_TYPE,
    SYSTEM_SETTING_ONLY,
    UNAVAILABLE,
}

@Serializable
enum class DetectionConfidence {
    HIGH,
    MEDIUM,
    LOW,
    NONE,
}

@Serializable
data class CapabilityReading(
    val state: CapabilityState = CapabilityState.UNKNOWN,
    val source: DetectionSource = DetectionSource.UNAVAILABLE,
    val confidence: DetectionConfidence = DetectionConfidence.NONE,
    val detail: String = "",
) {
    fun matches(expectedActive: Boolean, treatUnknownAsInactive: Boolean = false): Boolean =
        when (state) {
            CapabilityState.ACTIVE -> expectedActive
            CapabilityState.INACTIVE -> !expectedActive
            CapabilityState.UNKNOWN -> !expectedActive && treatUnknownAsInactive
        }

    companion object {
        fun unavailable(detail: String = ""): CapabilityReading = CapabilityReading(
            state = CapabilityState.UNKNOWN,
            source = DetectionSource.UNAVAILABLE,
            confidence = DetectionConfidence.NONE,
            detail = detail,
        )
    }
}
