package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.engine.ShizukuImsParser
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.DetectionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuImsParserTest {

    @Test
    fun parsesDualSimVolteAndVowifiStates() {
        val sampleDump = """
            ImsPhone: phoneId=0
              mImsRegistered=true
              imsRegistrationTech=LTE
              isVolteAvailable=true
              isWifiCallingAvailable=false
            ImsPhone: phoneId=1
              mImsRegistered=true
              imsRegistrationTech=IWLAN
              isVolteAvailable=false
              isWifiCallingAvailable=true
        """.trimIndent()

        val parsed = ShizukuImsParser.parseBySlot(sampleDump)
        assertEquals(2, parsed.size)

        val slot0 = parsed[0]!!
        assertEquals(CapabilityState.ACTIVE, slot0.volte.state)
        assertEquals(CapabilityState.INACTIVE, slot0.vowifi.state)
        assertEquals(DetectionSource.EXACT_IMS, slot0.volte.source)

        val slot1 = parsed[1]!!
        assertEquals(CapabilityState.INACTIVE, slot1.volte.state)
        assertEquals(CapabilityState.ACTIVE, slot1.vowifi.state)
        assertEquals(DetectionSource.EXACT_IMS, slot1.vowifi.source)
    }

    @Test
    fun parsesExplicitlyUnregisteredImsAsInactive() {
        val sampleDump = """
            Slot: 0
              registrationState=NOT_REGISTERED
              mImsRegistered=false
        """.trimIndent()

        val parsed = ShizukuImsParser.parseBySlot(sampleDump)
        assertTrue(parsed.containsKey(0))
        assertEquals(CapabilityState.INACTIVE, parsed[0]?.volte?.state)
        assertEquals(CapabilityState.INACTIVE, parsed[0]?.vowifi?.state)
    }

    @Test
    fun readsSlotHeadersWrittenWithASpace() {
        val sampleDump = """
            Phone Id=0
              isVolteAvailable=true
            Phone Id=1
              isVolteAvailable=false
              isWifiCallingAvailable=true
        """.trimIndent()

        val parsed = ShizukuImsParser.parseBySlot(sampleDump)
        assertEquals(CapabilityState.ACTIVE, parsed[0]?.volte?.state)
        assertEquals(CapabilityState.INACTIVE, parsed[1]?.volte?.state)
        assertEquals(CapabilityState.ACTIVE, parsed[1]?.vowifi?.state)
    }

    @Test
    fun registryFillsInWhatTheImsDumpDoesNotSay() {
        val registry = """
            Phone Id=0
              mServiceState={mNetworkRegistrationInfos=[NetworkRegistrationInfo{ domain=PS transportType=WWAN registrationState=HOME accessNetworkTechnology=LTE}, NetworkRegistrationInfo{ domain=PS transportType=WLAN registrationState=HOME accessNetworkTechnology=IWLAN}]}
            Phone Id=1
              mServiceState={mNetworkRegistrationInfos=[NetworkRegistrationInfo{ domain=PS transportType=WWAN registrationState=HOME accessNetworkTechnology=LTE}, NetworkRegistrationInfo{ domain=PS transportType=WLAN registrationState=NOT_REG_OR_SEARCHING accessNetworkTechnology=IWLAN}]}
        """.trimIndent()

        val registryOnly = ShizukuImsParser.parseBySlot(registry)
        assertEquals(CapabilityState.ACTIVE, registryOnly[0]?.vowifi?.state)
        assertEquals(DetectionSource.SERVICE_STATE_IWLAN, registryOnly[0]?.vowifi?.source)
        assertEquals(CapabilityState.INACTIVE, registryOnly[1]?.vowifi?.state)
        assertEquals("The registry says nothing about VoLTE", CapabilityState.UNKNOWN, registryOnly[0]?.volte?.state)

        val ims = "Phone Id=0\n  isVolteAvailable=true\n  isWifiCallingAvailable=false\n"
        val both = ShizukuImsParser.parseBySlot(ims + ShizukuImsParser.SOURCE_SEPARATOR + "\n" + registry)
        assertEquals(CapabilityState.ACTIVE, both[0]?.volte?.state)
        assertEquals("The IMS dump is more exact", CapabilityState.INACTIVE, both[0]?.vowifi?.state)
        assertEquals(CapabilityState.INACTIVE, both[1]?.vowifi?.state)
    }

    @Test
    fun emptyDumpReportsNothing() {
        assertTrue(ShizukuImsParser.parseBySlot("").isEmpty())
        assertTrue(ShizukuImsParser.parseBySlot("\n${ShizukuImsParser.SOURCE_SEPARATOR}\n").isEmpty())
    }
}
