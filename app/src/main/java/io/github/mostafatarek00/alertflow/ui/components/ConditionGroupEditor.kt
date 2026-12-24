package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator

private const val MAX_GROUP_DEPTH = 2

/** Opens the system screens for access that only some conditions need. */
data class ConditionAccessActions(
    val onRequestWifiName: () -> Unit,
    val onRequestBluetooth: () -> Unit,
    val onOpenNotificationAccess: () -> Unit,
)

/**
 * Edits the conditions of an alert.
 *
 * @param pickImmediately opens the list of conditions right away for a new, still empty alert.
 */
@Composable
fun ConditionGroupEditor(
    group: ConditionGroup,
    onChange: (ConditionGroup) -> Unit,
    access: ConditionAccessActions,
    pickImmediately: Boolean = false,
    depth: Int = 0,
) {
    var showPicker by rememberSaveable { mutableStateOf(pickImmediately && group.children.isEmpty()) }

    fun replaceAt(index: Int, node: ConditionNode) =
        onChange(group.copy(children = group.children.toMutableList().apply { this[index] = node }))

    fun deleteAt(index: Int) =
        onChange(group.copy(children = group.children.filterIndexed { i, _ -> i != index }))

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // With a single condition there is nothing to combine.
        if (group.children.size > 1) {
            ChoiceChips(
                options = LogicalOperator.entries,
                selected = group.operator,
                onSelect = { onChange(group.copy(operator = it)) },
                label = { stringResource(if (it == LogicalOperator.AND) R.string.logic_and else R.string.logic_or) },
            )
        }

        group.children.forEachIndexed { index, child ->
            key(index, child::class) {
                when (child) {
                    is ConditionGroup -> SubGroupCard(onDelete = { deleteAt(index) }) {
                        ConditionGroupEditor(
                            group = child,
                            onChange = { replaceAt(index, it) },
                            access = access,
                            depth = depth + 1,
                        )
                    }
                    is Condition -> ConditionCardEditor(
                        condition = child,
                        onChange = { replaceAt(index, it) },
                        onDelete = { deleteAt(index) },
                        access = access,
                    )
                }
            }
        }

        if (group.children.isEmpty()) {
            Button(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.editor_choose_condition))
            }
        } else {
            TextButton(onClick = { showPicker = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(stringResource(R.string.editor_add_condition), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    if (showPicker) {
        ConditionPickerSheet(
            onPick = {
                showPicker = false
                onChange(group.copy(children = group.children + it))
            },
            onGroup = if (depth < MAX_GROUP_DEPTH && group.children.isNotEmpty()) {
                {
                    showPicker = false
                    // A nested group is only useful with the opposite way of combining.
                    val nested = if (group.operator == LogicalOperator.AND) LogicalOperator.OR else LogicalOperator.AND
                    onChange(group.copy(children = group.children + ConditionGroup(operator = nested)))
                }
            } else {
                null
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun SubGroupCard(onDelete: () -> Unit, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.editor_subgroup),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }
            content()
        }
    }
}
