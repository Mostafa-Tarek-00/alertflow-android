package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper

/** One saved alert. Tapping the card opens it for editing. */
@Composable
fun RuleCard(
    rule: Rule,
    phase: RuleLifecyclePhase,
    isRinging: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onRequestDelete: () -> Unit,
    onTest: () -> Unit,
    onStop: () -> Unit,
) {
    val summary = RuleDisplayHelper.summarizeConditionTree(rule.conditionGroup)
    OutlinedCard(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = RuleDisplayHelper.conditionIcon(rule.conditionGroup),
                contentDescription = null,
                tint = if (rule.enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (summary != rule.name) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = RuleDisplayHelper.soundSummary(rule.sound),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = rule.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.semantics { contentDescription = rule.name },
            )
        }
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (rule.enabled && phase != RuleLifecyclePhase.IDLE) PhaseBadge(phase)
            Spacer(modifier = Modifier.weight(1f))
            TestButton(isRinging = isRinging, onTest = onTest, onStop = onStop)
            OverflowMenu(onEdit = onEdit, onDuplicate = onDuplicate, onRequestDelete = onRequestDelete)
        }
    }
}

@Composable
private fun TestButton(isRinging: Boolean, onTest: () -> Unit, onStop: () -> Unit) {
    TextButton(
        onClick = if (isRinging) onStop else onTest,
        colors = if (isRinging) {
            ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
        } else {
            ButtonDefaults.textButtonColors()
        },
    ) {
        Icon(if (isRinging) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
        Text(
            text = stringResource(if (isRinging) R.string.action_stop else R.string.action_test),
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun OverflowMenu(onEdit: () -> Unit, onDuplicate: () -> Unit, onRequestDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    @Composable
    fun Item(textRes: Int, icon: ImageVector, onClick: () -> Unit) {
        DropdownMenuItem(
            text = { Text(stringResource(textRes)) },
            leadingIcon = { Icon(icon, contentDescription = null) },
            onClick = {
                expanded = false
                onClick()
            },
        )
    }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Item(R.string.action_edit, Icons.Default.Edit, onEdit)
            Item(R.string.action_duplicate, Icons.Default.ContentCopy, onDuplicate)
            Item(R.string.action_delete, Icons.Default.Delete, onRequestDelete)
        }
    }
}

@Composable
private fun PhaseBadge(phase: RuleLifecyclePhase) {
    val (background, foreground) = when (phase) {
        RuleLifecyclePhase.ACTIVE ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        RuleLifecyclePhase.DEBOUNCING ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        RuleLifecyclePhase.ACKNOWLEDGED, RuleLifecyclePhase.IDLE ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(shape = RoundedCornerShape(8.dp), color = background) {
        Text(
            text = RuleDisplayHelper.phaseLabel(phase),
            style = MaterialTheme.typography.labelMedium,
            color = foreground,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
