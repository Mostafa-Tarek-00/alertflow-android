package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.CapabilityReading
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.DetectionConfidence
import io.github.mostafatarek00.alertflow.domain.model.DetectionSource

data class ParsedImsSlotState(
    val slotIndex: Int,
    val volte: CapabilityReading,
    val vowifi: CapabilityReading,
    val summary: String,
)

/**
 * Pure Kotlin parser for `dumpsys ims` / `dumpsys telephony.registry` output collected via
 * optional Shizuku Enhanced IMS Mode. Handles AOSP and common multi-SIM vendor dump layouts.
 */
object ShizukuImsParser {

    private val slotHeaderRegex = Regex(
        pattern = """(?i)(?:phoneId|slotId|mPhoneId|ImsPhone|Slot)\s*[:=\[]\s*(\d+)""",
    )
    private val capLineRegex = Regex(
        pattern = """(?i)(?:isVolteAvailable|mIsVolteEnabled|Voice\s+over\s+LTE|CAPABILITY_TYPE_VOICE.*WWAN|LTE.*VOICE)\s*[:=]?\s*(true|false|available|unavailable|registered|unregistered)?""",
    )

    fun parseBySlot(rawDump: String): Map<Int, ParsedImsSlotState> {
        if (rawDump.isBlank()) return emptyMap()

        val sections = splitBySlot(rawDump)
        return sections.mapValues { (slot, text) -> parseSlotSection(slot, text) }
    }

    private fun splitBySlot(rawDump: String): Map<Int, String> {
        val builders = LinkedHashMap<Int, StringBuilder>()
        var currentSlot = 0
        for (line in rawDump.lineSequence()) {
            val headerMatch = slotHeaderRegex.find(line)
            if (headerMatch != null) {
                val parsed = headerMatch.groupValues[1].toIntOrNull()
                if (parsed != null && parsed in 0..3) {
                    currentSlot = parsed
                }
            }
            builders.getOrPut(currentSlot) { StringBuilder() }.appendLine(line)
        }
        return builders.mapValues { it.value.toString() }
    }

    private fun parseSlotSection(slot: Int, section: String): ParsedImsSlotState {
        val lower = section.lowercase()

        var volteState: CapabilityState? = null
        var vowifiState: CapabilityState? = null
        val notes = mutableListOf<String>()

        // Direct explicit registration transport / tech lines in AOSP `dumpsys ims`
        val regWlan = lower.contains("imsregistrationtech=iwlan") ||
            lower.contains("registrationtech=iwlan") ||
            lower.contains("regtech=iwlan") ||
            lower.contains("transport=wlan") ||
            (lower.contains("registered") && lower.contains("iwlan") && !lower.contains("not_registered"))

        val regLteOrNr = lower.contains("imsregistrationtech=lte") ||
            lower.contains("imsregistrationtech=nr") ||
            lower.contains("registrationtech=lte") ||
            lower.contains("registrationtech=nr") ||
            lower.contains("regtech=lte") ||
            lower.contains("regtech=nr") ||
            (lower.contains("transport=wwan") && lower.contains("registered") && !lower.contains("not_registered"))

        val explicitlyUnregistered = lower.contains("registrationstate=not_registered") ||
            lower.contains("mimsregistered=false") ||
            lower.contains("imsregistered=false") ||
            lower.contains("isimsregistered=false")

        // Explicit feature capability booleans (often printed in ImsPhone / ImsManager dump)
        val volteTrue = Regex("""(?i)\b(?:isVolteEnabled|isVolteAvailable|mVolteAvailable)\s*[:=]\s*true\b""").containsMatchIn(section)
        val volteFalse = Regex("""(?i)\b(?:isVolteEnabled|isVolteAvailable|mVolteAvailable)\s*[:=]\s*false\b""").containsMatchIn(section)
        val vowifiTrue = Regex("""(?i)\b(?:isWifiCallingEnabled|isWifiCallingAvailable|isVowifiAvailable|mVowifiAvailable)\s*[:=]\s*true\b""").containsMatchIn(section)
        val vowifiFalse = Regex("""(?i)\b(?:isWifiCallingEnabled|isWifiCallingAvailable|isVowifiAvailable|mVowifiAvailable)\s*[:=]\s*false\b""").containsMatchIn(section)

        if (vowifiTrue || regWlan) {
            vowifiState = CapabilityState.ACTIVE
            notes.add("IMS WLAN registered")
        } else if (vowifiFalse || explicitlyUnregistered || regLteOrNr) {
            vowifiState = CapabilityState.INACTIVE
        }

        if (volteTrue || regLteOrNr) {
            volteState = CapabilityState.ACTIVE
            notes.add("IMS WWAN (LTE/NR) registered")
        } else if (volteFalse || explicitlyUnregistered || regWlan) {
            volteState = CapabilityState.INACTIVE
        }

        if (explicitlyUnregistered) {
            notes.add("IMS unregistered")
        }

        val volteReading = if (volteState != null) {
            CapabilityReading(
                state = volteState,
                source = DetectionSource.EXACT_IMS,
                confidence = DetectionConfidence.HIGH,
                detail = if (volteState == CapabilityState.ACTIVE) "Shizuku IMS: VoLTE registered" else "Shizuku IMS: VoLTE inactive",
            )
        } else {
            CapabilityReading.unavailable("No VoLTE state in IMS dump")
        }

        val vowifiReading = if (vowifiState != null) {
            CapabilityReading(
                state = vowifiState,
                source = DetectionSource.EXACT_IMS,
                confidence = DetectionConfidence.HIGH,
                detail = if (vowifiState == CapabilityState.ACTIVE) "Shizuku IMS: VoWiFi registered" else "Shizuku IMS: VoWiFi inactive",
            )
        } else {
            CapabilityReading.unavailable("No VoWiFi state in IMS dump")
        }

        return ParsedImsSlotState(
            slotIndex = slot,
            volte = volteReading,
            vowifi = vowifiReading,
            summary = notes.joinToString("; ").ifBlank { "Parsed IMS dump (slot $slot)" },
        )
    }
}
