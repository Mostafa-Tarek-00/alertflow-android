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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.service.ActiveAlertInfo
import io.github.mostafatarek00.alertflow.ui.components.ChoiceChips
import io.github.mostafatarek00.alertflow.ui.components.ConfirmDialog
import io.github.mostafatarek00.alertflow.ui.components.HintCard
import io.github.mostafatarek00.alertflow.ui.components.RuleCard

private enum class RuleFilterMode {
    ALL,
    ENABLED,
    DISABLED,
}

/** Shorter lists are easier to scan than to search. */
private const val SEARCH_MIN_RULES = 6

/** The list of alerts. The button that adds one floats over it, so the list ends with free space. */
@Composable
fun RulesScreen(
    rules: List<Rule>,
    rulePhases: Map<String, RuleLifecyclePhase>,
    isMonitoringActive: Boolean,
    isSetupIncomplete: Boolean,
    activeAlerts: Map<String, ActiveAlertInfo>,
    onToggleMonitoring: (Boolean) -> Unit,
    onOpenSetup: () -> Unit,
    onNewAlert: () -> Unit,
    onEditRule: (Rule) -> Unit,
    onDuplicateRule: (Rule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onTestRule: (Rule) -> Unit,
    onStopAlert: (String) -> Unit,
    onStopAllAlerts: () -> Unit,
) {
    var rulePendingDelete by remember { mutableStateOf<Rule?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterMode by rememberSaveable { mutableStateOf(RuleFilterMode.ALL) }

    val canSearch = rules.size >= SEARCH_MIN_RULES
    val visibleRules = remember(rules, canSearch, searchQuery, filterMode) {
        if (canSearch) rules.filter { it.matches(searchQuery.trim(), filterMode) } else rules
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (activeAlerts.isNotEmpty()) {
            item(key = "active-alerts-banner") {
                ActiveAlertsBanner(activeAlerts = activeAlerts, onStopAll = onStopAllAlerts)
            }
        }

        if (rules.isEmpty()) {
            item(key = "empty-rules") { EmptyRulesCard(onNewAlert) }
            return@LazyColumn
        }

        item(key = "monitor-card") {
            MonitoringToggleCard(isMonitoringActive = isMonitoringActive, onToggle = onToggleMonitoring)
        }

        if (isSetupIncomplete) {
            item(key = "setup-hint") {
                HintCard(
                    text = stringResource(R.string.rules_setup_needed),
                    actionLabel = stringResource(R.string.diag_open_setup),
                    onAction = onOpenSetup,
                )
            }
        }

        if (canSearch) {
            item(key = "search-filter") {
                Column {
                    SearchField(query = searchQuery, onChange = { searchQuery = it })
                    ChoiceChips(
                        options = RuleFilterMode.entries,
                        selected = filterMode,
                        onSelect = { filterMode = it },
                        label = { filterModeLabel(it) },
                    )
                }
            }
        }

        if (visibleRules.isEmpty()) {
            item(key = "no-filter-matches") {
                Text(
                    text = stringResource(R.string.rules_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(visibleRules, key = { it.id }) { rule ->
            RuleCard(
                rule = rule,
                phase = rulePhases[rule.id]?.takeIf { isMonitoringActive } ?: RuleLifecyclePhase.IDLE,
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

private fun Rule.matches(query: String, mode: RuleFilterMode): Boolean {
    val matchesMode = when (mode) {
        RuleFilterMode.ALL -> true
        RuleFilterMode.ENABLED -> enabled
        RuleFilterMode.DISABLED -> !enabled
    }
    return matchesMode &&
        (name.contains(query, ignoreCase = true) || notification.titleTemplate.contains(query, ignoreCase = true))
}

@Composable
private fun filterModeLabel(mode: RuleFilterMode): String = when (mode) {
    RuleFilterMode.ALL -> stringResource(R.string.filter_all)
    RuleFilterMode.ENABLED -> stringResource(R.string.filter_enabled)
    RuleFilterMode.DISABLED -> stringResource(R.string.filter_disabled)
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.rules_search_hint)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear))
                }
            }
        } else {
            null
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun EmptyRulesCard(onNewAlert: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Default.NotificationsActive,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = stringResource(R.string.rules_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.rules_empty_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onNewAlert) { Text(stringResource(R.string.rules_new)) }
    }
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
