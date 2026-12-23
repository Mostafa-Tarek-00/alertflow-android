package io.github.mostafatarek00.alertflow.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.plugin.RuleTemplate
import io.github.mostafatarek00.alertflow.service.ActiveAlertInfo
import io.github.mostafatarek00.alertflow.ui.components.ConfirmDialog
import io.github.mostafatarek00.alertflow.ui.components.RuleCard
import io.github.mostafatarek00.alertflow.ui.components.TemplatesDialog

private enum class RuleFilterMode {
    ALL,
    ALERTS,
    RESTORE,
    ENABLED,
    DISABLED,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(
    rules: List<Rule>,
    rulePhases: Map<String, RuleLifecyclePhase>,
    isMonitoringActive: Boolean,
    activeAlerts: Map<String, ActiveAlertInfo>,
    onToggleMonitoring: (Boolean) -> Unit,
    onCreateRule: () -> Unit,
    onEditRule: (Rule) -> Unit,
    onDuplicateRule: (Rule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onTestRule: (Rule) -> Unit,
    onStopAlert: (String) -> Unit,
    onStopAllAlerts: () -> Unit,
    onAddTemplate: (RuleTemplate) -> Unit,
) {
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var rulePendingDelete by remember { mutableStateOf<Rule?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterMode by rememberSaveable { mutableStateOf(RuleFilterMode.ALL) }

    val filteredRules = remember(rules, searchQuery, filterMode) {
        val q = searchQuery.trim()
        rules.filter { rule ->
            val matchesRole = when (filterMode) {
                RuleFilterMode.ALL -> true
                RuleFilterMode.ALERTS -> rule.role == RuleRole.ALERT
                RuleFilterMode.RESTORE -> rule.role == RuleRole.RESTORE
                RuleFilterMode.ENABLED -> rule.enabled
                RuleFilterMode.DISABLED -> !rule.enabled
            }
            val matchesText = q.isEmpty() ||
                rule.name.contains(q, ignoreCase = true) ||
                rule.notification.titleTemplate.contains(q, ignoreCase = true)
            matchesRole && matchesText
        }
    }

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
                    ActiveAlertsBanner(activeAlerts = activeAlerts, onStopAll = onStopAllAlerts)
                }
            }

            item(key = "monitor-card") {
                MonitoringToggleCard(isMonitoringActive = isMonitoringActive, onToggle = onToggleMonitoring)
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

            if (rules.size >= 2) {
                item(key = "search-filter") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.rules_search_hint)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear))
                                    }
                                }
                            } else {
                                null
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RuleFilterMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = filterMode == mode,
                                    onClick = { filterMode = mode },
                                    label = { Text(filterModeLabel(mode)) },
                                )
                            }
                        }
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
            } else if (filteredRules.isEmpty()) {
                item(key = "no-filter-matches") {
                    Text(
                        text = stringResource(R.string.rules_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(filteredRules, key = { it.id }) { rule ->
                    RuleCard(
                        rule = rule,
                        phase = if (isMonitoringActive) rulePhases[rule.id] ?: RuleLifecyclePhase.IDLE else null,
                        isRinging = activeAlerts.containsKey(rule.id) || activeAlerts.containsKey("test-${rule.id}"),
                        onToggle = { onToggleRule(rule.id, it) },
                        onEdit = { onEditRule(rule) },
                        onDuplicate = { onDuplicateRule(rule) },
                        onRequestDelete = { rulePendingDelete = rule },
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

    rulePendingDelete?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.rules_delete_title),
            body = stringResource(R.string.rules_delete_body, target.name),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                onDeleteRule(target.id)
                rulePendingDelete = null
            },
            onDismiss = { rulePendingDelete = null },
        )
    }
}

@Composable
private fun filterModeLabel(mode: RuleFilterMode): String = when (mode) {
    RuleFilterMode.ALL -> stringResource(R.string.filter_all)
    RuleFilterMode.ALERTS -> stringResource(R.string.role_alert)
    RuleFilterMode.RESTORE -> stringResource(R.string.role_restore)
    RuleFilterMode.ENABLED -> stringResource(R.string.filter_enabled)
    RuleFilterMode.DISABLED -> stringResource(R.string.filter_disabled)
}

@Composable
private fun ActiveAlertsBanner(
    activeAlerts: Map<String, ActiveAlertInfo>,
    onStopAll: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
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
                onClick = onStopAll,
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

@Composable
private fun MonitoringToggleCard(
    isMonitoringActive: Boolean,
    onToggle: (Boolean) -> Unit,
) {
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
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
            Switch(checked = isMonitoringActive, onCheckedChange = onToggle)
        }
    }
}
