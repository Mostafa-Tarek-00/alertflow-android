package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition

@Composable
fun ConditionGroupEditor(
    group: ConditionGroup,
    depth: Int,
    onChange: (ConditionGroup) -> Unit,
    onDeleteGroup: (() -> Unit)? = null,
    onRequestLocationForSsid: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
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
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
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
                        is ConditionGroup -> ConditionGroupEditor(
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
                            onRequestBluetoothPermission = onRequestBluetoothPermission,
                            onOpenNotificationAccess = onOpenNotificationAccess,
                        )
                        is Condition -> ConditionCardEditor(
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
                            onRequestBluetoothPermission = onRequestBluetoothPermission,
                            onOpenNotificationAccess = onOpenNotificationAccess,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Box {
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
                        text = { Text(stringResource(R.string.cond_battery_temp)) },
                        onClick = { addNode(BatteryTemperatureCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_charging_state)) },
                        onClick = { addNode(ChargingStateCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_app_notification)) },
                        onClick = { addNode(AppNotificationCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_bluetooth)) },
                        onClick = { addNode(BluetoothCondition()) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cond_time_window)) },
                        onClick = { addNode(TimeWindowCondition()) },
                    )
                    if (depth < 2) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_add_subgroup)) },
                            onClick = {
                                val toggledOp = if (group.operator == LogicalOperator.AND) {
                                    LogicalOperator.OR
                                } else {
                                    LogicalOperator.AND
                                }
                                addNode(
                                    ConditionGroup(
                                        operator = toggledOp,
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
