package io.github.mostafatarek00.alertflow.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.CapabilityReading
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.ImsDetectionMode
import io.github.mostafatarek00.alertflow.domain.model.SimSnapshot

@Composable
fun DiagnosticsScreen(
    snapshot: DeviceSnapshot,
    hasPhonePermission: Boolean,
    onRefresh: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "diag-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.diag_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (snapshot.imsDetectionMode == ImsDetectionMode.SHIZUKU_ENHANCED) {
                            stringResource(R.string.diag_mode_shizuku)
                        } else {
                            stringResource(R.string.diag_mode_standard)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_refresh))
                }
            }
        }

        if (!hasPhonePermission) {
            item(key = "perm-missing") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.diag_phone_permission_needed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else if (snapshot.sims.isEmpty()) {
            item(key = "no-sims") {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.diag_no_active_sims),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(snapshot.sims, key = { it.subscriptionId }) { sim ->
                SimDiagnosticCard(sim)
            }
        }

        item(key = "wifi-airplane") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.diag_connectivity_card),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    MetricRow(
                        label = stringResource(R.string.cond_airplane),
                        value = if (snapshot.airplaneModeOn) stringResource(R.string.toggle_state_on) else stringResource(R.string.toggle_state_off),
                    )
                    MetricRow(
                        label = stringResource(R.string.cond_wifi),
                        value = buildString {
                            append(if (snapshot.wifi.enabled) "Enabled" else "Disabled")
                            if (snapshot.wifi.connected) append(" • Connected")
                            if (snapshot.wifi.validated) append(" • Validated")
                            snapshot.wifi.ssid?.let { append(" ($it)") }
                        },
                    )
                }
            }
        }

        item(key = "battery-card") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.diag_battery_card),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val bat = snapshot.battery
                    MetricRow(
                        label = stringResource(R.string.editor_battery_percent),
                        value = if (bat.levelPercent >= 0) "${bat.levelPercent}%" else "—",
                    )
                    MetricRow(
                        label = stringResource(R.string.cond_charging_state),
                        value = "${bat.chargingStatus.name} (${bat.powerSource.name})",
                    )
                    bat.temperatureTenthsC?.let { tenths ->
                        MetricRow(
                            label = stringResource(R.string.diag_battery_temp),
                            value = "${tenths / 10.0} °C",
                        )
                    }
                }
            }
        }

        item(key = "api-transparency-note") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.diag_ims_note_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.diag_ims_note_body),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun SimDiagnosticCard(sim: SimSnapshot) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (sim.displayName.isNotBlank()) "${sim.slotLabel} — ${sim.displayName}" else sim.slotLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                AssistChip(
                    onClick = {},
                    label = { Text("subId ${sim.subscriptionId}") },
                )
            }

            MetricRow(
                label = stringResource(R.string.cond_cellular),
                value = sim.serviceState.name,
            )
            MetricRow(
                label = stringResource(R.string.diag_signal),
                value = buildString {
                    append(if (sim.signalLevel >= 0) "${sim.signalLevel}/4 bars" else "—")
                    sim.signalDbm?.let { append(" ($it dBm)") }
                },
            )
            MetricRow(
                label = stringResource(R.string.diag_voice_data_rat),
                value = "${sim.voiceNetworkTypeName} / ${sim.dataNetworkTypeName}",
            )
            CapabilityRow(label = "VoLTE", reading = sim.volte)
            CapabilityRow(label = "VoWiFi", reading = sim.vowifi)

            if (sim.registrationSummary.isNotBlank()) {
                Text(
                    text = sim.registrationSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CapabilityRow(label: String, reading: CapabilityReading) {
    val stateColor = when (reading.state) {
        CapabilityState.ACTIVE -> MaterialTheme.colorScheme.secondary
        CapabilityState.INACTIVE -> MaterialTheme.colorScheme.error
        CapabilityState.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${reading.state.name} (${reading.confidence.name})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = stateColor,
            )
        }
        if (reading.detail.isNotBlank()) {
            Text(
                text = "${reading.source.name}: ${reading.detail}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}
