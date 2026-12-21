package io.github.mostafatarek00.alertflow.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
import io.github.mostafatarek00.alertflow.domain.plugin.BuiltinTemplates
import io.github.mostafatarek00.alertflow.domain.plugin.RuleTemplate
import io.github.mostafatarek00.alertflow.service.ActiveAlertInfo

@Composable
fun RulesScreen(
    rules: List<Rule>,
    isMonitoringActive: Boolean,
    activeAlerts: Map<String, ActiveAlertInfo>,
    onToggleMonitoring: (Boolean) -> Unit,
    onCreateRule: () -> Unit,
    onEditRule: (Rule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onTestRule: (Rule) -> Unit,
    onStopAlert: (String) -> Unit,
    onStopAllAlerts: () -> Unit,
    onAddTemplate: (RuleTemplate) -> Unit,
) {
    var showTemplatesDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateRule) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.rules_new))
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activeAlerts.isNotEmpty()) {
                item(key = "active-alerts-banner") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.active_alert_banner_title, activeAlerts.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            activeAlerts.values.forEach { alert ->
                                Text(
                                    text = "• ${alert.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onStopAllAlerts,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Default.StopCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_stop_all_alerts))
                            }
                        }
                    }
                }
            }

            item(key = "monitor-card") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isMonitoringActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = stringResource(R.string.monitor_toggle_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (isMonitoringActive) {
                                    stringResource(R.string.monitor_toggle_running)
                                } else {
                                    stringResource(R.string.monitor_toggle_paused)
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = isMonitoringActive,
                            onCheckedChange = onToggleMonitoring,
                        )
                    }
                }
            }

            item(key = "templates-row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.rules_header_count, rules.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(onClick = { showTemplatesDialog = true }) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.rules_templates))
                    }
                }
            }

            if (rules.isEmpty()) {
                item(key = "empty-rules") {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.rules_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.rules_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = { showTemplatesDialog = true }) {
                                Text(stringResource(R.string.rules_browse_templates))
                            }
                        }
                    }
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    RuleCard(
                        rule = rule,
                        isRinging = activeAlerts.containsKey(rule.id) || activeAlerts.containsKey("test-${rule.id}"),
                        onToggle = { onToggleRule(rule.id, it) },
                        onEdit = { onEditRule(rule) },
                        onDelete = { onDeleteRule(rule.id) },
                        onTest = { onTestRule(rule) },
                        onStop = {
                            onStopAlert(rule.id)
                            onStopAlert("test-${rule.id}")
                        },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showTemplatesDialog) {
        TemplatesDialog(
            onDismiss = { showTemplatesDialog = false },
            onSelect = { tpl ->
                onAddTemplate(tpl)
                showTemplatesDialog = false
            },
        )
    }
}

@Composable
private fun RuleCard(
    rule: Rule,
    isRinging: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit,
    onStop: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = summarizeNode(rule.conditionGroup),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = rule.enabled, onCheckedChange = onToggle)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AssistChip(
                    onClick = onEdit,
                    label = {
                        Text(
                            text = if (rule.role == RuleRole.RESTORE) {
                                stringResource(R.string.role_restore)
                            } else {
                                stringResource(R.string.role_alert)
                            },
                        )
                    },
                )

                Row {
                    if (isRinging) {
                        IconButton(onClick = onStop) {
                            Icon(
                                imageVector = Icons.Default.StopCircle,
                                contentDescription = stringResource(R.string.action_stop),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        IconButton(onClick = onTest) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.action_test),
                            )
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplatesDialog(
    onDismiss: () -> Unit,
    onSelect: (RuleTemplate) -> Unit,
) {
    val templates = remember { BuiltinTemplates.allTemplates() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rules_templates)) },
        text = {
            LazyColumn(
                modifier = Modifier.height(380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(templates, key = { it.templateId }) { tpl ->
                    OutlinedCard(
                        onClick = { onSelect(tpl) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = tpl.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tpl.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

private fun summarizeNode(node: ConditionNode): String = when (node) {
    is ConditionGroup -> {
        if (node.children.isEmpty()) {
            "—"
        } else {
            val sep = if (node.operator == LogicalOperator.AND) " AND " else " OR "
            node.children.joinToString(sep) { child ->
                if (child is ConditionGroup) "(${summarizeNode(child)})" else summarizeNode(child)
            }
        }
    }
    is AirplaneModeCondition -> "Airplane ${if (node.expectedOn) "ON" else "OFF"}"
    is WifiStateCondition -> "Wi-Fi ${node.match.name}" + if (node.ssidFilter.isNotBlank()) " (${node.ssidFilter})" else ""
    is CellularStateCondition -> "${node.sim.displayLabel()} ${node.match.name}"
    is VolteStateCondition -> "${node.sim.displayLabel()} VoLTE ${if (node.expectedActive) "Active" else "Inactive"}"
    is VowifiStateCondition -> "${node.sim.displayLabel()} VoWiFi ${if (node.expectedActive) "Active" else "Inactive"}"
    is BatteryLevelCondition -> "Battery ${node.operator.name} ${node.thresholdPercent}% (${node.chargingFilter.name})"
    is ChargingStateCondition -> "Charger ${node.expected.name}"
}
