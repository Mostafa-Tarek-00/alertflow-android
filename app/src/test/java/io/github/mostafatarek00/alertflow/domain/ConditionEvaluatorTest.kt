package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.engine.ConditionEvaluator
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.CapabilityReading
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.DetectionConfidence
import io.github.mostafatarek00.alertflow.domain.model.DetectionSource
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimSnapshot
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiMatchMode
import io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConditionEvaluatorTest {

    private val evaluator = ConditionEvaluator()

    private fun activeCap() = CapabilityReading(
        state = CapabilityState.ACTIVE,
        source = DetectionSource.EXACT_IMS,
        confidence = DetectionConfidence.HIGH,
    )

    private fun inactiveCap() = CapabilityReading(
        state = CapabilityState.INACTIVE,
        source = DetectionSource.EXACT_IMS,
        confidence = DetectionConfidence.HIGH,
    )

    private fun unknownCap() = CapabilityReading.unavailable()

    private fun sampleSnapshot(
        sim1Service: CellularServiceState = CellularServiceState.IN_SERVICE,
        sim1Signal: Int = 3,
        sim1Volte: CapabilityReading = activeCap(),
        sim1Vowifi: CapabilityReading = inactiveCap(),
        sim2Service: CellularServiceState = CellularServiceState.IN_SERVICE,
        sim2Esim: Boolean = true,
        wifi: WifiSnapshot = WifiSnapshot(enabled = true, connected = true, validated = true, ssid = "HomeNet"),
        airplaneOn: Boolean = false,
    ): DeviceSnapshot = DeviceSnapshot(
        timestampMs = 1_000L,
        sims = listOf(
            SimSnapshot(
                subscriptionId = 10,
                slotIndex = 0,
                isEmbedded = false,
                displayName = "Primary",
                serviceState = sim1Service,
                signalLevel = sim1Signal,
                volte = sim1Volte,
                vowifi = sim1Vowifi,
            ),
            SimSnapshot(
                subscriptionId = 20,
                slotIndex = 1,
                isEmbedded = sim2Esim,
                displayName = "Secondary",
                serviceState = sim2Service,
                signalLevel = 2,
                volte = inactiveCap(),
                vowifi = activeCap(),
            ),
        ),
        wifi = wifi,
        airplaneModeOn = airplaneOn,
    )

    @Test
    fun emptyConditionGroupNeverMatches() {
        val group = ConditionGroup(operator = LogicalOperator.AND, children = emptyList())
        assertFalse(evaluator.evaluate(group, sampleSnapshot()).matched)
    }

    @Test
    fun volteActiveWithCellular() {
        val group = ConditionGroup(
            operator = LogicalOperator.AND,
            children = listOf(
                CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.IN_SERVICE),
                VolteStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = true),
            ),
        )
        assertTrue(evaluator.evaluate(group, sampleSnapshot(sim1Volte = activeCap())).matched)
        assertFalse(evaluator.evaluate(group, sampleSnapshot(sim1Volte = inactiveCap())).matched)
    }

    @Test
    fun volteInactiveWhileCellularActive() {
        val group = ConditionGroup(
            operator = LogicalOperator.AND,
            children = listOf(
                CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.IN_SERVICE),
                VolteStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = false),
            ),
        )
        assertTrue(evaluator.evaluate(group, sampleSnapshot(sim1Volte = inactiveCap())).matched)
        assertFalse(evaluator.evaluate(group, sampleSnapshot(sim1Volte = activeCap())).matched)
        // Unknown should NOT trigger false positive by default
        assertFalse(evaluator.evaluate(group, sampleSnapshot(sim1Volte = unknownCap())).matched)
    }

    @Test
    fun treatUnknownAsInactiveOptInWorks() {
        val group = ConditionGroup(
            operator = LogicalOperator.AND,
            children = listOf(
                VowifiStateCondition(
                    sim = SimSelector(SimTargetType.SIM_1),
                    expectedActive = false,
                    treatUnknownAsInactive = true,
                ),
            ),
        )
        assertTrue(evaluator.evaluate(group, sampleSnapshot(sim1Vowifi = unknownCap())).matched)
        assertFalse(evaluator.evaluate(group, sampleSnapshot(sim1Vowifi = activeCap())).matched)
    }

    @Test
    fun cellularVolteAndVowifiAllThreeActiveAndUnavailableCombinations() {
        val allThreeActive = ConditionGroup(
            operator = LogicalOperator.AND,
            children = listOf(
                CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.IN_SERVICE),
                VolteStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = true),
                VowifiStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = true),
            ),
        )
        assertTrue(
            evaluator.evaluate(
                allThreeActive,
                sampleSnapshot(sim1Volte = activeCap(), sim1Vowifi = activeCap()),
            ).matched,
        )
        assertFalse(
            evaluator.evaluate(
                allThreeActive,
                sampleSnapshot(sim1Volte = activeCap(), sim1Vowifi = inactiveCap()),
            ).matched,
        )

        val allThreeUnavailable = ConditionGroup(
            operator = LogicalOperator.AND,
            children = listOf(
                CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.UNAVAILABLE),
                VolteStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = false),
                VowifiStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = false),
            ),
        )
        assertTrue(
            evaluator.evaluate(
                allThreeUnavailable,
                sampleSnapshot(
                    sim1Service = CellularServiceState.OUT_OF_SERVICE,
                    sim1Signal = 0,
                    sim1Volte = inactiveCap(),
                    sim1Vowifi = inactiveCap(),
                ),
            ).matched,
        )
        // If VoWiFi is still active while cellular is out of service, AND(all three unavailable) is false
        assertFalse(
            evaluator.evaluate(
                allThreeUnavailable,
                sampleSnapshot(
                    sim1Service = CellularServiceState.OUT_OF_SERVICE,
                    sim1Signal = 0,
                    sim1Volte = inactiveCap(),
                    sim1Vowifi = activeCap(),
                ),
            ).matched,
        )
    }

    @Test
    fun nestedAndOrCompoundLogic() {
        // (SIM 1 Unavailable AND VoWiFi Inactive) OR Airplane Mode ON
        val nested = ConditionGroup(
            operator = LogicalOperator.OR,
            children = listOf(
                ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.UNAVAILABLE),
                        VowifiStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = false),
                    ),
                ),
                AirplaneModeCondition(expectedOn = true),
            ),
        )

        assertFalse(evaluator.evaluate(nested, sampleSnapshot()).matched)
        assertTrue(evaluator.evaluate(nested, sampleSnapshot(airplaneOn = true)).matched)
        assertTrue(
            evaluator.evaluate(
                nested,
                sampleSnapshot(sim1Service = CellularServiceState.EMERGENCY_ONLY, sim1Vowifi = inactiveCap()),
            ).matched,
        )
        assertFalse(
            evaluator.evaluate(
                nested,
                sampleSnapshot(sim1Service = CellularServiceState.EMERGENCY_ONLY, sim1Vowifi = activeCap()),
            ).matched,
        )
    }

    @Test
    fun multiSimAndEsimSelectors() {
        val esimVowifi = ConditionGroup(
            children = listOf(VowifiStateCondition(SimSelector(SimTargetType.ESIM), expectedActive = true)),
        )
        assertTrue(evaluator.evaluate(esimVowifi, sampleSnapshot(sim2Esim = true)).matched)
        assertFalse(evaluator.evaluate(esimVowifi, sampleSnapshot(sim2Esim = false)).matched)

        val allSimsInService = ConditionGroup(
            children = listOf(CellularStateCondition(SimSelector(SimTargetType.ALL_ACTIVE_SIMS), CellularMatchMode.IN_SERVICE)),
        )
        assertTrue(evaluator.evaluate(allSimsInService, sampleSnapshot()).matched)
        assertFalse(
            evaluator.evaluate(
                allSimsInService,
                sampleSnapshot(sim2Service = CellularServiceState.OUT_OF_SERVICE),
            ).matched,
        )

        val anySimOutOfService = ConditionGroup(
            children = listOf(CellularStateCondition(SimSelector(SimTargetType.ANY_ACTIVE_SIM), CellularMatchMode.OUT_OF_SERVICE)),
        )
        assertTrue(
            evaluator.evaluate(
                anySimOutOfService,
                sampleSnapshot(sim2Service = CellularServiceState.OUT_OF_SERVICE),
            ).matched,
        )
    }

    @Test
    fun wifiStateAndSsidFiltering() {
        val connectedHome = ConditionGroup(
            children = listOf(WifiStateCondition(WifiMatchMode.CONNECTED, ssidFilter = "homenet")),
        )
        assertTrue(evaluator.evaluate(connectedHome, sampleSnapshot()).matched)

        val connectedOffice = ConditionGroup(
            children = listOf(WifiStateCondition(WifiMatchMode.CONNECTED, ssidFilter = "OfficeWiFi")),
        )
        assertFalse(evaluator.evaluate(connectedOffice, sampleSnapshot()).matched)

        val disconnectedHome = ConditionGroup(
            children = listOf(WifiStateCondition(WifiMatchMode.DISCONNECTED, ssidFilter = "OfficeWiFi")),
        )
        assertTrue(evaluator.evaluate(disconnectedHome, sampleSnapshot()).matched)
    }
}
