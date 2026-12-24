package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimSnapshot
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition

object SimMatcher {

    fun resolveSims(selector: SimSelector, sims: List<SimSnapshot>): List<SimSnapshot> =
        when (selector.targetType) {
            SimTargetType.SIM_1 -> sims.filter { it.slotIndex == 0 }
            SimTargetType.SIM_2 -> sims.filter { it.slotIndex == 1 }
            SimTargetType.ESIM -> sims.filter { it.isEmbedded }
            SimTargetType.SPECIFIC_SUBSCRIPTION ->
                selector.subscriptionId?.let { id -> sims.filter { it.subscriptionId == id } } ?: emptyList()
            SimTargetType.ANY_ACTIVE_SIM,
            SimTargetType.ALL_ACTIVE_SIMS,
            -> sims
        }

    fun evaluate(
        selector: SimSelector,
        sims: List<SimSnapshot>,
        predicate: (SimSnapshot) -> Boolean,
    ): Boolean {
        val matched = resolveSims(selector, sims)
        if (matched.isEmpty()) return false
        return when (selector.targetType) {
            SimTargetType.ALL_ACTIVE_SIMS -> matched.all(predicate)
            else -> matched.any(predicate)
        }
    }

    fun primarySimForRule(rule: Rule, sims: List<SimSnapshot>): SimSnapshot? {
        val selector = firstSimSelector(rule.conditionGroup) ?: return sims.firstOrNull()
        return resolveSims(selector, sims).firstOrNull() ?: sims.firstOrNull()
    }

    fun dependsOnSim(node: ConditionNode): Boolean = firstSimSelector(node) != null

    /** Points every SIM condition in the tree at [selector]. */
    fun withSim(group: ConditionGroup, selector: SimSelector): ConditionGroup =
        group.copy(
            children = group.children.map { child ->
                when (child) {
                    is ConditionGroup -> withSim(child, selector)
                    is CellularStateCondition -> child.copy(sim = selector)
                    is VolteStateCondition -> child.copy(sim = selector)
                    is VowifiStateCondition -> child.copy(sim = selector)
                    else -> child
                }
            },
        )

    fun firstSimSelector(node: ConditionNode): SimSelector? = when (node) {
        is CellularStateCondition -> node.sim
        is VolteStateCondition -> node.sim
        is VowifiStateCondition -> node.sim
        is ConditionGroup -> node.children.firstNotNullOfOrNull { firstSimSelector(it) }
        else -> null
    }
}
