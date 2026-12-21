package io.github.mostafatarek00.alertflow.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingEventTarget
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiMatchMode
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConditionGroupEditor(
    group: ConditionGroup,
    depth: Int,
    onChange: (ConditionGroup) -> Unit,
    onDeleteGroup: (() -> Unit)? = null,
    onRequestLocationForSsid: () -> Unit,
) {
    var addMenuExpanded by remember { mutableStateOf(false) }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (depth == 0) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            },
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (depth == 0) {
                            stringResource(R.string.editor_conditions_match)
                        } else {
                            stringResource(R.string.editor_subgroup)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FilterChip(
                        selected = group.operator == LogicalOperator.AND,
                        onClick = { onChange(group.copy(operator = LogicalOperator.AND)) },
                        label = { Text(stringResource(R.string.logic_and)) },
                    )
                    FilterChip(
                        selected = group.operator == LogicalOperator.OR,
                        onClick = { onChange(group.copy(operator = LogicalOperator.OR)) },
                        label = { Text(stringResource(R.string.logic_or)) },
                    )
                }

                if (onDeleteGroup != null) {
                    IconButton(onClick = onDeleteGroup) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                        )
                    }
                }
            }

            if (group.children.isEmpty()) {
                Text(
                    text = stringResource(R.string.editor_no_conditions_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                group.children.forEachIndexed { index, child ->
                    when (child) {
                        is ConditionGroup -> {
                            ConditionGroupEditor(
                                group = child,
                                depth = depth + 1,
                                onChange = { updated ->
                                    val next = group.children.toMutableList().apply { this[index] = updated }
                                    onChange(group.copy(children = next))
                                },
                                onDeleteGroup = {
                                    val next = group.children.toMutableList().apply { removeAt(index) }
                                    onChange(group.copy(children = next))
                                },
                                onRequestLocationForSsid = onRequestLocationForSsid,
                            )
                        }
                        is Condition -> {
                            ConditionCardEditor(
                                condition = child,
                                onChange = { updated ->
                                    val next = group.children.toMutableList().apply { this[index] = updated }
                                    onChange(group.copy(children = next))
                                },
                                onDelete = {
                                    val next = group.children.toMutableList().apply { removeAt(index) }
                                    onChange(group.copy(children = next))
                                },
                                onRequestLocationForSsid = onRequestLocationForSsid,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { addMenuExpanded = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.editor_add_condition))
                }
                DropdownMenu(
                    expanded = addMenuExpanded,
                    onDismissRequest = { addMenuExpanded = false },
                ) {
                    fun addNode(node: ConditionNode) {
                        addMenuExpanded = false
                        onChange(group.copy(children = group.children + node))
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_cellular)) },
                        onClick = { addNode(CellularStateCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_volte)) },
                        onClick = { addNode(VolteStateCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_vowifi)) },
                        onClick = { addNode(VowifiStateCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_wifi)) },
                        onClick = { addNode(WifiStateCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_airplane)) },
                        onClick = { addNode(AirplaneModeCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_battery_level)) },
                        onClick = { addNode(BatteryLevelCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_charging_state)) },
                        onClick = { addNode(ChargingStateCondition()) },
                    )
                    if (depth < 2) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_add_subgroup)) },
                            onClick = {
                                addNode(
                                    ConditionGroup(
                                        operator = if (group.operator == LogicalOperator.AND) LogicalOperator.OR else LogicalOperator.AND,
                                        children = listOf(CellularStateCondition()),
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionCardEditor(
    condition: Condition,
    onChange: (Condition) -> Unit,
    onDelete: () -> Unit,
    onRequestLocationForSsid: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = conditionTypeLabel(condition),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }

            when (condition) {
                is AirplaneModeCondition -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = condition.expectedOn,
                            onClick = { onChange(condition.copy(expectedOn = true)) },
                            label = { Text(stringResource(R.string.toggle_state_on)) },
                        )
                        FilterChip(
                            selected = !condition.expectedOn,
                            onClick = { onChange(condition.copy(expectedOn = false)) },
                            label = { Text(stringResource(R.string.toggle_state_off)) },
                        )
                    }
                }

                is WifiStateCondition -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WifiMatchMode.entries.forEach { mode ->
                            FilterChip(
                                selected = condition.match == mode,
                                onClick = { onChange(condition.copy(match = mode)) },
                                label = { Text(wifiModeLabel(mode)) },
                            )
                        }
                    }
                    if (condition.match == WifiMatchMode.CONNECTED || condition.match == WifiMatchMode.DISCONNECTED) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = condition.ssidFilter,
                            onValueChange = { onChange(condition.copy(ssidFilter = it)) },
                            label = { Text(stringResource(R.string.editor_wifi_ssid_optional)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (condition.ssidFilter.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(onClick = onRequestLocationForSsid) {
                                Text(stringResource(R.string.editor_grant_ssid_location))
                            }
                        }
                    }
                }

                is CellularStateCondition -> {
                    SimSelectorRow(
                        selected = condition.sim,
                        onSelect = { onChange(condition.copy(sim = it)) },
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CellularMatchMode.entries.forEach { mode ->
                            FilterChip(
                                selected = condition.match == mode,
                                onClick = { onChange(condition.copy(match = mode)) },
                                label = { Text(cellularModeLabel(mode)) },
                            )
                        }
                    }
                    if (condition.match == CellularMatchMode.SIGNAL_AT_LEAST) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..4).forEach { bars ->
                                FilterChip(
                                    selected = condition.minSignalBars == bars,
                                    onClick = { onChange(condition.copy(minSignalBars = bars)) },
                                    label = { Text(">= $bars/4") },
                                )
                            }
                        }
                    }
                }

                is VolteStateCondition -> {
                    SimSelectorRow(
                        selected = condition.sim,
                        onSelect = { onChange(condition.copy(sim = it)) },
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = condition.expectedActive,
                            onClick = { onChange(condition.copy(expectedActive = true)) },
                            label = { Text(stringResource(R.string.cap_active)) },
                        )
                        FilterChip(
                            selected = !condition.expectedActive,
                            onClick = { onChange(condition.copy(expectedActive = false)) },
                            label = { Text(stringResource(R.string.cap_inactive)) },
                        )
                    }
                    if (!condition.expectedActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.editor_treat_unknown_inactive),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = condition.treatUnknownAsInactive,
                                onCheckedChange = { onChange(condition.copy(treatUnknownAsInactive = it)) },
                            )
                        }
                    }
                }

                is VowifiStateCondition -> {
                    SimSelectorRow(
                        selected = condition.sim,
                        onSelect = { onChange(condition.copy(sim = it)) },
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = condition.expectedActive,
                            onClick = { onChange(condition.copy(expectedActive = true)) },
                            label = { Text(stringResource(R.string.cap_active)) },
                        )
                        FilterChip(
                            selected = !condition.expectedActive,
                            onClick = { onChange(condition.copy(expectedActive = false)) },
                            label = { Text(stringResource(R.string.cap_inactive)) },
                        )
                    }
                    if (!condition.expectedActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.editor_treat_unknown_inactive),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = condition.treatUnknownAsInactive,
                                onCheckedChange = { onChange(condition.copy(treatUnknownAsInactive = it)) },
                            )
                        }
                    }
                }

                is BatteryLevelCondition -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ComparisonOperator.entries.forEach { op ->
                            val symbol = when (op) {
                                ComparisonOperator.LTE -> "<="
                                ComparisonOperator.GTE -> ">="
                                ComparisonOperator.EQ -> "=="
                            }
                            FilterChip(
                                selected = condition.operator == op,
                                onClick = { onChange(condition.copy(operator = op)) },
                                label = { Text(symbol) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = condition.thresholdPercent.toString(),
                            onValueChange = { txt ->
                                val num = txt.filter { it.isDigit() }.toIntOrNull() ?: return@OutlinedTextField
                                onChange(condition.copy(thresholdPercent = num.coerceIn(1, 100)))
                            },
                            label = { Text(stringResource(R.string.editor_battery_percent)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = condition.hysteresisPercent.toString(),
                            onValueChange = { txt ->
                                val num = txt.filter { it.isDigit() }.toIntOrNull() ?: return@OutlinedTextField
                                onChange(condition.copy(hysteresisPercent = num.coerceIn(0, 20)))
                            },
                            label = { Text(stringResource(R.string.editor_battery_hysteresis)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BatteryChargingFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = condition.chargingFilter == filter,
                                onClick = { onChange(condition.copy(chargingFilter = filter)) },
                                label = { Text(batteryFilterLabel(filter)) },
                            )
                        }
                    }
                }

                is ChargingStateCondition -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChargingEventTarget.entries.forEach { target ->
                            FilterChip(
                                selected = condition.expected == target,
                                onClick = { onChange(condition.copy(expected = target)) },
                                label = { Text(chargingTargetLabel(target)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimSelectorRow(
    selected: SimSelector,
    onSelect: (SimSelector) -> Unit,
) {
    val options = listOf(
        SimTargetType.SIM_1,
        SimTargetType.SIM_2,
        SimTargetType.ESIM,
        SimTargetType.ANY_ACTIVE_SIM,
        SimTargetType.ALL_ACTIVE_SIMS,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { type ->
            FilterChip(
                selected = selected.targetType == type,
                onClick = { onSelect(SimSelector(targetType = type)) },
                label = { Text(SimSelector(targetType = type).displayLabel()) },
            )
        }
    }
}

@Composable
fun conditionTypeLabel(condition: Condition): String = when (condition) {
    is AirplaneModeCondition -> stringResource(R.string.cond_airplane)
    is WifiStateCondition -> stringResource(R.string.cond_wifi)
    is CellularStateCondition -> stringResource(R.string.cond_cellular)
    is VolteStateCondition -> stringResource(R.string.cond_volte)
    is VowifiStateCondition -> stringResource(R.string.cond_vowifi)
    is BatteryLevelCondition -> stringResource(R.string.cond_battery_level)
    is ChargingStateCondition -> stringResource(R.string.cond_charging_state)
}

@Composable
private fun wifiModeLabel(mode: WifiMatchMode): String = when (mode) {
    WifiMatchMode.ENABLED -> stringResource(R.string.wifi_enabled)
    WifiMatchMode.DISABLED -> stringResource(R.string.wifi_disabled)
    WifiMatchMode.CONNECTED -> stringResource(R.string.wifi_connected)
    WifiMatchMode.DISCONNECTED -> stringResource(R.string.wifi_disconnected)
}

@Composable
private fun cellularModeLabel(mode: CellularMatchMode): String = when (mode) {
    CellularMatchMode.IN_SERVICE -> stringResource(R.string.cell_in_service)
    CellularMatchMode.OUT_OF_SERVICE -> stringResource(R.string.cell_out_of_service)
    CellularMatchMode.EMERGENCY_ONLY -> stringResource(R.string.cell_emergency)
    CellularMatchMode.NO_SIGNAL -> stringResource(R.string.cell_no_signal)
    CellularMatchMode.POWER_OFF -> stringResource(R.string.cell_power_off)
    CellularMatchMode.UNAVAILABLE -> stringResource(R.string.cell_unavailable)
    CellularMatchMode.SIGNAL_AT_LEAST -> stringResource(R.string.cell_signal_min)
}

@Composable
private fun batteryFilterLabel(filter: BatteryChargingFilter): String = when (filter) {
    BatteryChargingFilter.DISCHARGING -> stringResource(R.string.bat_discharging)
    BatteryChargingFilter.CHARGING -> stringResource(R.string.bat_charging)
    BatteryChargingFilter.ANY -> stringResource(R.string.bat_either)
}

@Composable
private fun chargingTargetLabel(target: ChargingEventTarget): String = when (target) {
    ChargingEventTarget.PLUGGED -> stringResource(R.string.charging_plugged)
    ChargingEventTarget.UNPLUGGED -> stringResource(R.string.charging_unplugged)
    ChargingEventTarget.FULL -> stringResource(R.string.charging_full)
}
