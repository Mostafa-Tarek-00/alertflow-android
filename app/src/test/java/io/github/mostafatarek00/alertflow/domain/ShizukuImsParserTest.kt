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
}
