package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import io.github.mostafatarek00.alertflow.utils.PermissionUtils

@Composable
fun ConditionCardEditor(
    condition: Condition,
    onChange: (Condition) -> Unit,
    onDelete: () -> Unit,
    access: ConditionAccessActions,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(RuleDisplayHelper.conditionIcon(condition), contentDescription = null)
                Text(
                    text = RuleDisplayHelper.conditionTypeLabel(condition),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }

            when (condition) {
                is AirplaneModeCondition -> ChoiceChips(
                    options = listOf(true, false),
                    selected = condition.expectedOn,
                    onSelect = { onChange(condition.copy(expectedOn = it)) },
                    label = { stringResource(if (it) R.string.airplane_turned_on else R.string.airplane_turned_off) },
                )
                is WifiStateCondition -> WifiConditionBody(condition, onChange, access.onRequestWifiName)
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
                is ChargingStateCondition -> ChoiceChips(
                    options = ChargingEventTarget.entries,
                    selected = condition.expected,
                    onSelect = { onChange(condition.copy(expected = it)) },
                    label = { RuleDisplayHelper.chargingTargetLabel(it) },
                )
                is AppNotificationCondition ->
                    AppNotificationConditionBody(condition, onChange, access.onOpenNotificationAccess)
                is BluetoothCondition -> BluetoothConditionBody(condition, onChange, access.onRequestBluetooth)
                is TimeWindowCondition -> TimeRangeField(
                    startMinutes = condition.startMinutesOfDay,
                    endMinutes = condition.endMinutesOfDay,
                    onChange = { start, end ->
                        onChange(condition.copy(startMinutesOfDay = start, endMinutesOfDay = end))
                    },
                )
            }
        }
    }
}

@Composable
private fun WifiConditionBody(
    condition: WifiStateCondition,
    onChange: (Condition) -> Unit,
    onRequestWifiName: () -> Unit,
) {
    ChoiceChips(
        options = listOf(
            WifiMatchMode.DISCONNECTED,
            WifiMatchMode.CONNECTED,
            WifiMatchMode.DISABLED,
            WifiMatchMode.ENABLED,
        ),
        selected = condition.match,
        onSelect = { onChange(condition.copy(match = it)) },
        label = { RuleDisplayHelper.wifiModeLabel(it) },
    )
    if (condition.match != WifiMatchMode.CONNECTED && condition.match != WifiMatchMode.DISCONNECTED) return

    OutlinedTextField(
        value = condition.ssidFilter,
        onValueChange = { onChange(condition.copy(ssidFilter = it)) },
        label = { Text(stringResource(R.string.editor_wifi_ssid_optional)) },
        supportingText = { Text(stringResource(R.string.editor_wifi_ssid_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (condition.ssidFilter.isBlank()) return

    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    val hasLocation = remember(resumeTick) { PermissionUtils.hasFineLocation(context) }
    val hasBackgroundLocation = remember(resumeTick) { PermissionUtils.hasBackgroundLocation(context) }
    if (!hasLocation) {
        HintCard(
            text = stringResource(R.string.wifi_name_needs_location),
            actionLabel = stringResource(R.string.action_allow),
            onAction = onRequestWifiName,
        )
    } else if (!hasBackgroundLocation) {
        HintCard(
            text = stringResource(R.string.wifi_name_needs_background),
            actionLabel = stringResource(R.string.action_open_settings),
            onAction = onRequestWifiName,
        )
    }
}

private val COMMON_CELLULAR_MODES = listOf(
    CellularMatchMode.UNAVAILABLE,
    CellularMatchMode.IN_SERVICE,
    CellularMatchMode.SIGNAL_AT_LEAST,
)

@Composable
private fun CellularConditionBody(condition: CellularStateCondition, onChange: (Condition) -> Unit) {
    SimSelectorRow(selected = condition.sim, onSelect = { onChange(condition.copy(sim = it)) })
    ChoiceChips(
        options = COMMON_CELLULAR_MODES,
        selected = condition.match,
        onSelect = { onChange(condition.copy(match = it)) },
        label = { RuleDisplayHelper.cellularModeLabel(it) },
    )
    if (condition.match == CellularMatchMode.SIGNAL_AT_LEAST) {
        ChoiceChips(
            options = listOf(1, 2, 3, 4),
            selected = condition.minSignalBars,
            onSelect = { onChange(condition.copy(minSignalBars = it)) },
            label = { "$it/4" },
        )
    }
    MoreOptions(initiallyExpanded = condition.match !in COMMON_CELLULAR_MODES) {
        FieldLabel(stringResource(R.string.cell_exact_state))
        ChoiceChips(
            options = CellularMatchMode.entries - COMMON_CELLULAR_MODES.toSet(),
            selected = condition.match,
            onSelect = { onChange(condition.copy(match = it)) },
            label = { RuleDisplayHelper.cellularModeLabel(it) },
        )
    }
}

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
    ChoiceChips(
        options = listOf(false, true),
        selected = expectedActive,
        onSelect = onActiveChange,
        label = { stringResource(if (it) R.string.cap_works else R.string.cap_stopped) },
    )
    if (!expectedActive) {
        ToggleRow(
            title = stringResource(R.string.editor_treat_unknown_inactive),
            checked = treatUnknownAsInactive,
            onCheckedChange = onUnknownToggle,
        )
    }
}

@Composable
private fun BatteryConditionBody(condition: BatteryLevelCondition, onChange: (Condition) -> Unit) {
    ComparisonSelector(condition.operator) { onChange(condition.withOperator(it)) }
    ThresholdPicker(
        value = condition.thresholdPercent,
        range = 1..100,
        unit = "%",
        commonValues = when (condition.operator) {
            ComparisonOperator.LTE -> listOf(10, 15, 20, 30)
            ComparisonOperator.GTE -> listOf(75, 80, 90, 100)
            ComparisonOperator.EQ -> listOf(25, 50, 75, 100)
        },
        onChange = { onChange(condition.copy(thresholdPercent = it)) },
    )
    ChargingFilterRow(condition.chargingFilter) { onChange(condition.copy(chargingFilter = it)) }
    MoreOptions {
        NumberRow(
            title = stringResource(R.string.editor_battery_hysteresis),
            description = stringResource(R.string.editor_hysteresis_hint),
            value = condition.hysteresisPercent,
            min = 0,
            max = 20,
            onValueChange = { onChange(condition.copy(hysteresisPercent = it)) },
        )
    }
}

@Composable
private fun BatteryTempConditionBody(condition: BatteryTemperatureCondition, onChange: (Condition) -> Unit) {
    ComparisonSelector(condition.operator) { onChange(condition.copy(operator = it)) }
    ThresholdPicker(
        value = condition.thresholdCelsius,
        range = 0..75,
        unit = "°C",
        commonValues = if (condition.operator == ComparisonOperator.LTE) listOf(0, 5, 10, 15) else listOf(38, 40, 42, 45),
        onChange = { onChange(condition.copy(thresholdCelsius = it)) },
    )
    ChargingFilterRow(condition.chargingFilter) { onChange(condition.copy(chargingFilter = it)) }
    MoreOptions {
        NumberRow(
            title = stringResource(R.string.editor_battery_temp_hysteresis),
            description = stringResource(R.string.editor_hysteresis_hint),
            value = condition.hysteresisCelsius,
            min = 0,
            max = 15,
            onValueChange = { onChange(condition.copy(hysteresisCelsius = it)) },
        )
    }
}

@Composable
private fun AppNotificationConditionBody(
    condition: AppNotificationCondition,
    onChange: (Condition) -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    val hasAccess = remember(resumeTick) { PermissionUtils.hasNotificationListenerAccess(context) }
    if (!hasAccess) {
        HintCard(
            text = stringResource(R.string.notif_access_needed),
            actionLabel = stringResource(R.string.action_open_settings),
            onAction = onOpenNotificationAccess,
        )
    }

    ChoiceChips(
        options = RuleDisplayHelper.KNOWN_APPS.keys.toList(),
        selected = condition.packageName,
        onSelect = { onChange(condition.copy(packageName = it)) },
        label = { RuleDisplayHelper.appName(it) },
    )
    KeywordsField(
        keywords = condition.includeKeywords,
        label = stringResource(R.string.editor_include_keywords),
        hint = stringResource(R.string.editor_include_keywords_hint),
        onChange = { onChange(condition.copy(includeKeywords = it)) },
    )
    MoreOptions(initiallyExpanded = condition.packageName !in RuleDisplayHelper.KNOWN_APPS) {
        OutlinedTextField(
            value = condition.packageName,
            onValueChange = { onChange(condition.copy(packageName = it)) },
            label = { Text(stringResource(R.string.editor_app_package)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FieldLabel(stringResource(R.string.editor_match_field))
        ChoiceChips(
            options = NotificationMatchField.entries,
            selected = condition.matchField,
            onSelect = { onChange(condition.copy(matchField = it)) },
            label = { RuleDisplayHelper.notificationMatchFieldLabel(it) },
        )
        KeywordsField(
            keywords = condition.excludeKeywords,
            label = stringResource(R.string.editor_exclude_keywords),
            hint = null,
            onChange = { onChange(condition.copy(excludeKeywords = it)) },
        )
    }
}

/** Comma-separated words. The typed text is kept as is, so commas and spaces can be entered. */
@Composable
private fun KeywordsField(
    keywords: List<String>,
    label: String,
    hint: String?,
    onChange: (List<String>) -> Unit,
) {
    var text by remember { mutableStateOf(keywords.joinToString(", ")) }
    LaunchedEffect(keywords) {
        if (parseKeywords(text) != keywords) text = keywords.joinToString(", ")
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(parseKeywords(it))
        },
        label = { Text(label) },
        supportingText = hint?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun parseKeywords(text: String): List<String> =
    text.split(',', '،', '\n').map { it.trim() }.filter { it.isNotEmpty() }

@Composable
private fun BluetoothConditionBody(
    condition: BluetoothCondition,
    onChange: (Condition) -> Unit,
    onRequestBluetoothPermission: () -> Unit,
) {
    ChoiceChips(
        options = listOf(
            BluetoothMatchMode.DISCONNECTED,
            BluetoothMatchMode.CONNECTED,
            BluetoothMatchMode.ADAPTER_OFF,
        ),
        selected = condition.match,
        onSelect = { onChange(condition.copy(match = it)) },
        label = { RuleDisplayHelper.bluetoothModeLabel(it) },
    )
    if (condition.match == BluetoothMatchMode.ADAPTER_OFF) return

    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    val hasPermission = remember(resumeTick) { PermissionUtils.hasBluetoothConnect(context) }
    if (!hasPermission) {
        HintCard(
            text = stringResource(R.string.bt_permission_needed),
            actionLabel = stringResource(R.string.action_allow),
            onAction = onRequestBluetoothPermission,
        )
    }
    OutlinedTextField(
        value = condition.deviceNameFilter,
        onValueChange = { onChange(condition.copy(deviceNameFilter = it)) },
        label = { Text(stringResource(R.string.editor_bt_device_optional)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComparisonSelector(selected: ComparisonOperator, onSelect: (ComparisonOperator) -> Unit) {
    val options = ComparisonOperator.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, operator ->
            SegmentedButton(
                selected = selected == operator,
                onClick = { onSelect(operator) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {},
                label = {
                    Text(
                        stringResource(
                            when (operator) {
                                ComparisonOperator.LTE -> R.string.compare_drops_to
                                ComparisonOperator.GTE -> R.string.compare_rises_to
                                ComparisonOperator.EQ -> R.string.compare_equals
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun ChargingFilterRow(selected: BatteryChargingFilter, onSelect: (BatteryChargingFilter) -> Unit) {
    FieldLabel(stringResource(R.string.bat_filter_label))
    ChoiceChips(
        options = listOf(
            BatteryChargingFilter.DISCHARGING,
            BatteryChargingFilter.CHARGING,
            BatteryChargingFilter.ANY,
        ),
        selected = selected,
        onSelect = onSelect,
        label = { RuleDisplayHelper.batteryFilterLabel(it) },
    )
}

@Composable
private fun SimSelectorRow(selected: SimSelector, onSelect: (SimSelector) -> Unit) {
    ChoiceChips(
        options = listOf(
            SimTargetType.SIM_1,
            SimTargetType.SIM_2,
            SimTargetType.ESIM,
            SimTargetType.ANY_ACTIVE_SIM,
            SimTargetType.ALL_ACTIVE_SIMS,
        ),
        selected = selected.targetType,
        onSelect = { onSelect(SimSelector(targetType = it)) },
        label = { RuleDisplayHelper.simLabel(SimSelector(targetType = it)) },
    )
}
