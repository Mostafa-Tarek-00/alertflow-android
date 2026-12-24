package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
import io.github.mostafatarek00.alertflow.domain.plugin.BuiltinTemplates
import io.github.mostafatarek00.alertflow.domain.plugin.RuleTemplate
import io.github.mostafatarek00.alertflow.domain.plugin.TemplateCategory
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper
import io.github.mostafatarek00.alertflow.helpers.TemplateDisplayHelper

private val CONDITION_CHOICES: Map<TemplateCategory, List<Condition>> = mapOf(
    TemplateCategory.BATTERY to listOf(
        BatteryLevelCondition(),
        ChargingStateCondition(),
        BatteryTemperatureCondition(),
    ),
    TemplateCategory.NETWORK to listOf(
        CellularStateCondition(),
        WifiStateCondition(),
        AirplaneModeCondition(),
        VolteStateCondition(),
        VowifiStateCondition(),
    ),
    TemplateCategory.PHONE_AND_APPS to listOf(
        AppNotificationCondition(),
        BluetoothCondition(),
        TimeWindowCondition(),
    ),
)

/** First step of a new alert: build one from scratch or start from a common one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertPickerSheet(
    onCustom: () -> Unit,
    onTemplate: (RuleTemplate) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        AlertPickerContent(onCustom = onCustom, onTemplate = onTemplate)
    }
}

@Composable
fun AlertPickerContent(onCustom: () -> Unit, onTemplate: (RuleTemplate) -> Unit) {
    val templates = remember { BuiltinTemplates.allTemplates().groupBy { it.category } }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SheetTitle(stringResource(R.string.alert_picker_title), stringResource(R.string.alert_picker_hint)) }
        item {
            PickerRow(
                icon = Icons.Default.Tune,
                title = stringResource(R.string.alert_picker_custom_title),
                description = stringResource(R.string.alert_picker_custom_desc),
                highlighted = true,
                onClick = onCustom,
            )
        }
        for ((category, choices) in templates) {
            item { CategoryTitle(category) }
            items(choices, key = { it.templateId }) { template ->
                PickerRow(
                    icon = RuleDisplayHelper.conditionIcon(template.rules.first().conditionGroup),
                    title = TemplateDisplayHelper.title(template),
                    description = TemplateDisplayHelper.description(template),
                    onClick = { onTemplate(template) },
                )
            }
        }
    }
}

/** Chooses one thing to watch. [onGroup] is null where conditions cannot be nested any deeper. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConditionPickerSheet(
    onPick: (Condition) -> Unit,
    onGroup: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ConditionPickerContent(onPick = onPick, onGroup = onGroup)
    }
}

@Composable
fun ConditionPickerContent(onPick: (Condition) -> Unit, onGroup: (() -> Unit)?) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SheetTitle(stringResource(R.string.condition_picker_title)) }
        for ((category, conditions) in CONDITION_CHOICES) {
            item { CategoryTitle(category) }
            items(conditions, key = { it.pluginId }) { condition ->
                PickerRow(
                    icon = RuleDisplayHelper.conditionIcon(condition),
                    title = RuleDisplayHelper.conditionTypeLabel(condition),
                    description = RuleDisplayHelper.conditionTypeHint(condition),
                    onClick = { onPick(condition) },
                )
            }
        }
        if (onGroup != null) {
            item {
                PickerRow(
                    icon = Icons.Default.AccountTree,
                    title = stringResource(R.string.editor_subgroup),
                    description = stringResource(R.string.editor_subgroup_hint),
                    onClick = onGroup,
                )
            }
        }
    }
}

@Composable
fun SheetTitle(title: String, hint: String? = null) {
    Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CategoryTitle(category: TemplateCategory) {
    Text(
        text = TemplateDisplayHelper.categoryTitle(category),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun PickerRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = if (highlighted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            },
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
