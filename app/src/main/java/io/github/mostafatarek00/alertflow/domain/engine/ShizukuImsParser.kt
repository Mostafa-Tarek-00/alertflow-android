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
 *
 * A dump may hold several sources separated by [SOURCE_SEPARATOR], most exact first. Later sources
 * only fill in what earlier ones left unknown.
 */
object ShizukuImsParser {

    const val SOURCE_SEPARATOR = "=== next source ==="

    private val slotHeaderRegex = Regex(
        pattern = """(?i)(?:phone[ _]?id|slot[ _]?id|ImsPhone|Slot)\s*[:=\[]\s*(\d+)""",
    )

    /** One entry of `ServiceState`, e.g. `NetworkRegistrationInfo{ domain=PS transportType=WLAN ... }`. */
    private val registrationInfoRegex = Regex("""NetworkRegistrationInfo\s*\{[^}]*""")

    fun parseBySlot(rawDump: String): Map<Int, ParsedImsSlotState> {
        val merged = LinkedHashMap<Int, ParsedImsSlotState>()
        for (source in rawDump.split(SOURCE_SEPARATOR)) {
            if (source.isBlank()) continue
            for ((slot, text) in splitBySlot(source)) {
                val parsed = parseSlotSection(slot, text)
                merged[slot] = merged[slot]?.filledFrom(parsed) ?: parsed
            }
        }
        return merged
    }

    private fun ParsedImsSlotState.filledFrom(other: ParsedImsSlotState): ParsedImsSlotState {
        val useVolte = volte.state == CapabilityState.UNKNOWN && other.volte.state != CapabilityState.UNKNOWN
        val useVowifi = vowifi.state == CapabilityState.UNKNOWN && other.vowifi.state != CapabilityState.UNKNOWN
        return copy(
            volte = if (useVolte) other.volte else volte,
            vowifi = if (useVowifi) other.vowifi else vowifi,
            summary = if (useVolte || useVowifi) other.summary else summary,
        )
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
            lower.lineSequence().any {
                it.contains("registered") && it.contains("iwlan") &&
                    !it.contains("not_registered") && !it.contains("networkregistrationinfo")
            }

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

        // `telephony.registry` has no IMS flags, only which transport carries the packet service.
        if (vowifiState == null) {
            val wlanEntries = registrationInfoRegex.findAll(section)
                .map { it.value.lowercase() }
                .filter { it.contains("transporttype=wlan") }
                .toList()
            if (wlanEntries.isNotEmpty()) {
                val registered = wlanEntries.any {
                    it.contains("registrationstate=home") || it.contains("registrationstate=roaming")
                }
                return ParsedImsSlotState(
                    slotIndex = slot,
                    volte = readingOrUnknown(volteState, "VoLTE"),
                    vowifi = CapabilityReading(
                        state = if (registered) CapabilityState.ACTIVE else CapabilityState.INACTIVE,
                        source = DetectionSource.SERVICE_STATE_IWLAN,
                        confidence = DetectionConfidence.MEDIUM,
                        detail = if (registered) "Shizuku registry: WLAN registered" else "Shizuku registry: WLAN not registered",
                    ),
                    summary = if (registered) "Registry WLAN registered" else "Registry WLAN not registered",
                )
            }
        }

        return ParsedImsSlotState(
            slotIndex = slot,
            volte = readingOrUnknown(volteState, "VoLTE"),
            vowifi = readingOrUnknown(vowifiState, "VoWiFi"),
            summary = notes.joinToString("; ").ifBlank { "Parsed IMS dump (slot $slot)" },
        )
    }

    private fun readingOrUnknown(state: CapabilityState?, name: String): CapabilityReading =
        if (state == null) {
            CapabilityReading.unavailable("No $name state in IMS dump")
        } else {
            CapabilityReading(
                state = state,
                source = DetectionSource.EXACT_IMS,
                confidence = DetectionConfidence.HIGH,
                detail = "Shizuku IMS: $name ${if (state == CapabilityState.ACTIVE) "registered" else "inactive"}",
            )
        }
}
