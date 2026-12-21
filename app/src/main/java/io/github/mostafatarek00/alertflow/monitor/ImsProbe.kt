package io.github.mostafatarek00.alertflow.monitor

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.telephony.AccessNetworkConstants
import android.telephony.NetworkRegistrationInfo
import android.telephony.ServiceState
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import io.github.mostafatarek00.alertflow.domain.model.CapabilityReading
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.DetectionConfidence
import io.github.mostafatarek00.alertflow.domain.model.DetectionSource

data class ImsProbeInput(
    val slotIndex: Int,
    val subscriptionId: Int,
    val serviceState: ServiceState?,
    val voiceNetworkType: Int,
    val dataNetworkType: Int,
    val wifiConnected: Boolean,
    val airplaneModeOn: Boolean,
)

data class ImsSlotReading(
    val volte: CapabilityReading,
    val vowifi: CapabilityReading,
    val registrationSummary: String,
)

interface ImsProbe {
    suspend fun probe(input: ImsProbeInput): ImsSlotReading
}

/**
 * Tier 1 standard-permission IMS probe.
 *
 * Uses only public Android SDK APIs (`ServiceState.getNetworkRegistrationInfoList`,
 * `TelephonyManager.voiceNetworkType`, and read-only system setting hints) without
 * privileged permissions. Explicitly reports `UNKNOWN` when the device OEM strips
 * IMS/WLAN registration entries from sanitized `ServiceState`.
 */
class StandardImsProbe(private val context: Context) : ImsProbe {

    override suspend fun probe(input: ImsProbeInput): ImsSlotReading {
        var volte = CapabilityReading.unavailable("Restricted by Android standard API")
        var vowifi = CapabilityReading.unavailable("Restricted by Android standard API")
        val summaryParts = mutableListOf<String>()

        val ss = input.serviceState
        val stateCode = ss?.state ?: ServiceState.STATE_OUT_OF_SERVICE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && ss != null) {
            val regList = runCatching { ss.networkRegistrationInfoList }.getOrDefault(emptyList())
            for (nri in regList) {
                val transport = if (nri.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WLAN) "WLAN" else "WWAN"
                val domain = when (nri.domain) {
                    NetworkRegistrationInfo.DOMAIN_CS -> "CS"
                    NetworkRegistrationInfo.DOMAIN_PS -> "PS"
                    NetworkRegistrationInfo.DOMAIN_CS_PS -> "CS+PS"
                    else -> "?"
                }
                val rat = networkTypeName(nri.accessNetworkTechnology)
                val isReg = isNriRegistered(nri)
                val reg = if (isReg) "REG" else "UNREG"
                summaryParts.add("$transport/$domain:$rat($reg)")

                val isWlan = nri.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WLAN ||
                    nri.accessNetworkTechnology == TelephonyManager.NETWORK_TYPE_IWLAN
                if (isWlan) {
                    vowifi = if (isReg) {
                        CapabilityReading(
                            state = CapabilityState.ACTIVE,
                            source = DetectionSource.SERVICE_STATE_IWLAN,
                            confidence = DetectionConfidence.HIGH,
                            detail = "ServiceState WLAN/$rat registered",
                        )
                    } else if (vowifi.state != CapabilityState.ACTIVE) {
                        CapabilityReading(
                            state = CapabilityState.INACTIVE,
                            source = DetectionSource.SERVICE_STATE_IWLAN,
                            confidence = DetectionConfidence.MEDIUM,
                            detail = "ServiceState WLAN not registered",
                        )
                    } else {
                        vowifi
                    }
                }

                val isWwanPsVoice = nri.transportType == AccessNetworkConstants.TRANSPORT_TYPE_WWAN &&
                    (nri.domain == NetworkRegistrationInfo.DOMAIN_PS || nri.domain == NetworkRegistrationInfo.DOMAIN_CS_PS) &&
                    nri.availableServices.contains(NetworkRegistrationInfo.SERVICE_TYPE_VOICE) &&
                    isLteOrNr(nri.accessNetworkTechnology)

                if (isWwanPsVoice && isReg) {
                    volte = CapabilityReading(
                        state = CapabilityState.ACTIVE,
                        source = DetectionSource.SERVICE_STATE_VOICE_PS,
                        confidence = DetectionConfidence.HIGH,
                        detail = "ServiceState PS voice on $rat",
                    )
                }
            }
        }

        // Complement with voiceNetworkType when available
        if (input.voiceNetworkType == TelephonyManager.NETWORK_TYPE_IWLAN) {
            vowifi = CapabilityReading(
                state = CapabilityState.ACTIVE,
                source = DetectionSource.VOICE_NETWORK_TYPE,
                confidence = DetectionConfidence.HIGH,
                detail = "Voice RAT = IWLAN",
            )
        }

        if (volte.state == CapabilityState.UNKNOWN) {
            when {
                stateCode == ServiceState.STATE_OUT_OF_SERVICE || stateCode == ServiceState.STATE_POWER_OFF -> {
                    volte = CapabilityReading(
                        state = CapabilityState.INACTIVE,
                        source = DetectionSource.VOICE_NETWORK_TYPE,
                        confidence = DetectionConfidence.HIGH,
                        detail = "Cellular radio unavailable",
                    )
                }
                isLteOrNr(input.voiceNetworkType) && stateCode == ServiceState.STATE_IN_SERVICE -> {
                    volte = CapabilityReading(
                        state = CapabilityState.ACTIVE,
                        source = DetectionSource.VOICE_NETWORK_TYPE,
                        confidence = DetectionConfidence.MEDIUM,
                        detail = "Voice RAT = ${networkTypeName(input.voiceNetworkType)}",
                    )
                }
                isLegacyCsVoice(input.voiceNetworkType) && stateCode == ServiceState.STATE_IN_SERVICE -> {
                    volte = CapabilityReading(
                        state = CapabilityState.INACTIVE,
                        source = DetectionSource.VOICE_NETWORK_TYPE,
                        confidence = DetectionConfidence.MEDIUM,
                        detail = "Legacy CS voice (${networkTypeName(input.voiceNetworkType)})",
                    )
                }
            }
        }

        // If Wi-Fi is disconnected, VoWiFi cannot be registered over WLAN
        if (vowifi.state == CapabilityState.UNKNOWN && !input.wifiConnected) {
            vowifi = CapabilityReading(
                state = CapabilityState.INACTIVE,
                source = DetectionSource.SERVICE_STATE_IWLAN,
                confidence = DetectionConfidence.HIGH,
                detail = "Wi-Fi disconnected",
            )
        }

        // Append read-only settings hints for diagnostic transparency only (never overrides active registration)
        val wfcSetting = readSettingHint(listOf("wfc_ims_enabled_${input.slotIndex}", "wfc_ims_enabled"))
        if (wfcSetting != null) {
            summaryParts.add("wfcSetting=$wfcSetting")
            if (vowifi.state == CapabilityState.UNKNOWN && wfcSetting == 0) {
                vowifi = CapabilityReading(
                    state = CapabilityState.INACTIVE,
                    source = DetectionSource.SYSTEM_SETTING_ONLY,
                    confidence = DetectionConfidence.LOW,
                    detail = "Wi-Fi Calling setting appears OFF",
                )
            }
        }

        val volteSetting = readSettingHint(listOf("volte_vt_enabled_${input.slotIndex}", "volte_vt_enabled"))
        if (volteSetting != null) {
            summaryParts.add("volteSetting=$volteSetting")
        }

        return ImsSlotReading(
            volte = volte,
            vowifi = vowifi,
            registrationSummary = summaryParts.joinToString(" | ").ifBlank { "No IMS details in ServiceState" },
        )
    }

    private fun readSettingHint(keys: List<String>): Int? {
        for (key in keys) {
            val value = runCatching { Settings.Global.getInt(context.contentResolver, key) }.getOrNull()
            if (value != null) return value
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun isNriRegistered(nri: NetworkRegistrationInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nri.isNetworkRegistered
        } else {
            @Suppress("DEPRECATION")
            nri.isRegistered
        }

    companion object {
        private const val NETWORK_TYPE_LTE_CA_COMPAT = 19
        private const val NETWORK_TYPE_NR_COMPAT = 20

        fun isLteOrNr(networkType: Int): Boolean =
            networkType == TelephonyManager.NETWORK_TYPE_LTE ||
                networkType == NETWORK_TYPE_NR_COMPAT ||
                networkType == NETWORK_TYPE_LTE_CA_COMPAT

        @Suppress("DEPRECATION")
        fun isLegacyCsVoice(networkType: Int): Boolean = when (networkType) {
            TelephonyManager.NETWORK_TYPE_GSM,
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_UMTS,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_1xRTT,
            -> true
            else -> false
        }

        fun networkTypeName(networkType: Int): String = when (networkType) {
            NETWORK_TYPE_NR_COMPAT -> "5G NR"
            TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
            NETWORK_TYPE_LTE_CA_COMPAT -> "LTE+"
            TelephonyManager.NETWORK_TYPE_IWLAN -> "IWLAN"
            TelephonyManager.NETWORK_TYPE_HSPAP -> "HSPA+"
            TelephonyManager.NETWORK_TYPE_HSPA -> "HSPA"
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE -> "EDGE"
            TelephonyManager.NETWORK_TYPE_GPRS -> "GPRS"
            TelephonyManager.NETWORK_TYPE_GSM -> "GSM"
            TelephonyManager.NETWORK_TYPE_UNKNOWN -> "UNKNOWN"
            else -> "RAT($networkType)"
        }
    }
}
