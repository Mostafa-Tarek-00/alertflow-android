package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingEventTarget
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.NotificationMatchField
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiMatchMode
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper

@Composable
fun ConditionCardEditor(
    condition: Condition,
    onChange: (Condition) -> Unit,
    onDelete: () -> Unit,
    onRequestLocationForSsid: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = RuleDisplayHelper.conditionTypeLabel(condition),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }

            when (condition) {
                is AirplaneModeCondition -> AirplaneConditionBody(condition, onChange)
                is WifiStateCondition -> WifiConditionBody(condition, onChange, onRequestLocationForSsid)
                is CellularStateCondition -> CellularConditionBody(condition, onChange)
                is VolteStateCondition -> ImsCapabilityBody(
                    sim = condition.sim,
                    expectedActive = condition.expectedActive,
                    treatUnknownAsInactive = condition.treatUnknownAsInactive,
                    onSimChange = { onChange(condition.copy(sim = it)) },
                    onActiveChange = { onChange(condition.copy(expectedActive = it)) },
                    onUnknownToggle = { onChange(condition.copy(treatUnknownAsInactive = it)) },
                )
                is VowifiStateCondition -> ImsCapabilityBody(
                    sim = condition.sim,
                    expectedActive = condition.expectedActive,
                    treatUnknownAsInactive = condition.treatUnknownAsInactive,
                    onSimChange = { onChange(condition.copy(sim = it)) },
                    onActiveChange = { onChange(condition.copy(expectedActive = it)) },
                    onUnknownToggle = { onChange(condition.copy(treatUnknownAsInactive = it)) },
                )
                is BatteryLevelCondition -> BatteryConditionBody(condition, onChange)
                is BatteryTemperatureCondition -> BatteryTempConditionBody(condition, onChange)
                is ChargingStateCondition -> ChargingConditionBody(condition, onChange)
                is AppNotificationCondition -> AppNotificationConditionBody(
                    condition = condition,
                    onChange = onChange,
                    onOpenNotificationAccess = onOpenNotificationAccess,
                )
                is BluetoothCondition -> BluetoothConditionBody(
                    condition = condition,
                    onChange = onChange,
                    onRequestBluetoothPermission = onRequestBluetoothPermission,
                )
                is TimeWindowCondition -> TimeWindowConditionBody(condition, onChange)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AirplaneConditionBody(condition: AirplaneModeCondition, onChange: (Condition) -> Unit) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiConditionBody(
    condition: WifiStateCondition,
    onChange: (Condition) -> Unit,
    onRequestLocationForSsid: () -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WifiMatchMode.entries.forEach { mode ->
            FilterChip(
                selected = condition.match == mode,
                onClick = { onChange(condition.copy(match = mode)) },
                label = { Text(RuleDisplayHelper.wifiModeLabel(mode)) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellularConditionBody(condition: CellularStateCondition, onChange: (Condition) -> Unit) {
    SimSelectorRow(selected = condition.sim, onSelect = { onChange(condition.copy(sim = it)) })
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CellularMatchMode.entries.forEach { mode ->
            FilterChip(
                selected = condition.match == mode,
                onClick = { onChange(condition.copy(match = mode)) },
                label = { Text(RuleDisplayHelper.cellularModeLabel(mode)) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImsCapabilityBody(
    sim: SimSelector,
    expectedActive: Boolean,
    treatUnknownAsInactive: Boolean,
    onSimChange: (SimSelector) -> Unit,
    onActiveChange: (Boolean) -> Unit,
    onUnknownToggle: (Boolean) -> Unit,
) {
    SimSelectorRow(selected = sim, onSelect = onSimChange)
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = expectedActive,
            onClick = { onActiveChange(true) },
            label = { Text(stringResource(R.string.cap_active)) },
        )
        FilterChip(
            selected = !expectedActive,
            onClick = { onActiveChange(false) },
            label = { Text(stringResource(R.string.cap_inactive)) },
        )
    }
    if (!expectedActive) {
        ToggleRow(
            title = stringResource(R.string.editor_treat_unknown_inactive),
            checked = treatUnknownAsInactive,
            onCheckedChange = onUnknownToggle,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatteryConditionBody(condition: BatteryLevelCondition, onChange: (Condition) -> Unit) {
    ComparisonOpRow(condition.operator) { onChange(condition.copy(operator = it)) }
    Spacer(modifier = Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumericInputField(
            value = condition.thresholdPercent,
            min = 1,
            max = 100,
            label = stringResource(R.string.editor_battery_percent),
            onValueChange = { onChange(condition.copy(thresholdPercent = it)) },
            modifier = Modifier.weight(1f),
        )
        NumericInputField(
            value = condition.hysteresisPercent,
            min = 0,
            max = 20,
            label = stringResource(R.string.editor_battery_hysteresis),
            onValueChange = { onChange(condition.copy(hysteresisPercent = it)) },
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    ChargingFilterRow(condition.chargingFilter) { onChange(condition.copy(chargingFilter = it)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatteryTempConditionBody(condition: BatteryTemperatureCondition, onChange: (Condition) -> Unit) {
    ComparisonOpRow(condition.operator) { onChange(condition.copy(operator = it)) }
    Spacer(modifier = Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumericInputField(
            value = condition.thresholdCelsius,
            min = 10,
            max = 75,
            label = stringResource(R.string.editor_battery_temp_c),
            onValueChange = { onChange(condition.copy(thresholdCelsius = it)) },
            modifier = Modifier.weight(1f),
        )
        NumericInputField(
            value = condition.hysteresisCelsius,
            min = 0,
            max = 15,
            label = stringResource(R.string.editor_battery_temp_hysteresis),
            onValueChange = { onChange(condition.copy(hysteresisCelsius = it)) },
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    ChargingFilterRow(condition.chargingFilter) { onChange(condition.copy(chargingFilter = it)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargingConditionBody(condition: ChargingStateCondition, onChange: (Condition) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChargingEventTarget.entries.forEach { target ->
            FilterChip(
                selected = condition.expected == target,
                onClick = { onChange(condition.copy(expected = target)) },
                label = { Text(RuleDisplayHelper.chargingTargetLabel(target)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppNotificationConditionBody(
    condition: AppNotificationCondition,
    onChange: (Condition) -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    val presets = listOf(
        "WhatsApp" to "com.whatsapp",
        "Telegram" to "org.telegram.messenger",
        "Messages" to "com.google.android.apps.messaging",
        "Gmail" to "com.google.android.gm",
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        presets.forEach { (label, pkg) ->
            SuggestionChip(
                onClick = { onChange(condition.copy(packageName = pkg)) },
                label = { Text(label) },
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    OutlinedTextField(
        value = condition.packageName,
        onValueChange = { onChange(condition.copy(packageName = it)) },
        label = { Text(stringResource(R.string.editor_app_package)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NotificationMatchField.entries.forEach { field ->
            FilterChip(
                selected = condition.matchField == field,
                onClick = { onChange(condition.copy(matchField = field)) },
                label = { Text(RuleDisplayHelper.notificationMatchFieldLabel(field)) },
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    OutlinedTextField(
        value = condition.includeKeywords.joinToString(", "),
        onValueChange = { raw ->
            val list = raw.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
            onChange(condition.copy(includeKeywords = list))
        },
        label = { Text(stringResource(R.string.editor_include_keywords)) },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(6.dp))
    OutlinedTextField(
        value = condition.excludeKeywords.joinToString(", "),
        onValueChange = { raw ->
            val list = raw.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
            onChange(condition.copy(excludeKeywords = list))
        },
        label = { Text(stringResource(R.string.editor_exclude_keywords)) },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(6.dp))
    OutlinedButton(onClick = onOpenNotificationAccess) {
        Text(stringResource(R.string.editor_open_notif_access))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BluetoothConditionBody(
    condition: BluetoothCondition,
    onChange: (Condition) -> Unit,
    onRequestBluetoothPermission: () -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BluetoothMatchMode.entries.forEach { mode ->
            FilterChip(
                selected = condition.match == mode,
                onClick = { onChange(condition.copy(match = mode)) },
                label = { Text(RuleDisplayHelper.bluetoothModeLabel(mode)) },
            )
        }
    }
    if (condition.match != BluetoothMatchMode.ADAPTER_OFF) {
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = condition.deviceNameFilter,
            onValueChange = { onChange(condition.copy(deviceNameFilter = it)) },
            label = { Text(stringResource(R.string.editor_bt_device_optional)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(onClick = onRequestBluetoothPermission) {
            Text(stringResource(R.string.editor_grant_bt_permission))
        }
    }
}

@Composable
private fun TimeWindowConditionBody(condition: TimeWindowCondition, onChange: (Condition) -> Unit) {
    TimeRangePickerRow(
        startMinutes = condition.startMinutesOfDay,
        endMinutes = condition.endMinutesOfDay,
        onChange = { s, e -> onChange(condition.copy(startMinutesOfDay = s, endMinutesOfDay = e)) },
    )
}

@Composable
fun TimeRangePickerRow(
    startMinutes: Int,
    endMinutes: Int,
    onChange: (Int, Int) -> Unit,
) {
    val startH = startMinutes / 60
    val startM = startMinutes % 60
    val endH = endMinutes / 60
    val endM = endMinutes % 60

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NumericInputField(
            value = startH,
            min = 0,
            max = 23,
            label = stringResource(R.string.time_start_hour),
            onValueChange = { h -> onChange(h * 60 + startM, endMinutes) },
            modifier = Modifier.weight(1f),
        )
        NumericInputField(
            value = startM,
            min = 0,
            max = 59,
            label = stringResource(R.string.time_min),
            onValueChange = { m -> onChange(startH * 60 + m, endMinutes) },
            modifier = Modifier.weight(1f),
        )
        NumericInputField(
            value = endH,
            min = 0,
            max = 23,
            label = stringResource(R.string.time_end_hour),
            onValueChange = { h -> onChange(startMinutes, h * 60 + endM) },
            modifier = Modifier.weight(1f),
        )
        NumericInputField(
            value = endM,
            min = 0,
            max = 59,
            label = stringResource(R.string.time_min),
            onValueChange = { m -> onChange(startMinutes, endH * 60 + m) },
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparisonOpRow(selected: ComparisonOperator, onSelect: (ComparisonOperator) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ComparisonOperator.entries.forEach { op ->
            val symbol = when (op) {
                ComparisonOperator.LTE -> "<="
                ComparisonOperator.GTE -> ">="
                ComparisonOperator.EQ -> "=="
            }
            FilterChip(
                selected = selected == op,
                onClick = { onSelect(op) },
                label = { Text(symbol) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargingFilterRow(selected: BatteryChargingFilter, onSelect: (BatteryChargingFilter) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BatteryChargingFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text(RuleDisplayHelper.batteryFilterLabel(filter)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimSelectorRow(selected: SimSelector, onSelect: (SimSelector) -> Unit) {
    val options = listOf(
        SimTargetType.SIM_1,
        SimTargetType.SIM_2,
        SimTargetType.ESIM,
        SimTargetType.ANY_ACTIVE_SIM,
        SimTargetType.ALL_ACTIVE_SIMS,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { type ->
            val candidate = SimSelector(targetType = type)
            FilterChip(
                selected = selected.targetType == type,
                onClick = { onSelect(candidate) },
                label = { Text(RuleDisplayHelper.simLabel(candidate)) },
            )
        }
    }
}
