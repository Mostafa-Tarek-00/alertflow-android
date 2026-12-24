package io.github.mostafatarek00.alertflow.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.BuildConfig
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.data.AppSettings
import io.github.mostafatarek00.alertflow.domain.model.AlertEvent
import io.github.mostafatarek00.alertflow.domain.model.AlertEventKind
import io.github.mostafatarek00.alertflow.helpers.DiagnosticDisplayHelper
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper
import io.github.mostafatarek00.alertflow.monitor.ShizukuStatus
import io.github.mostafatarek00.alertflow.ui.components.ConfirmDialog
import io.github.mostafatarek00.alertflow.utils.DocumentIoUtils
import io.github.mostafatarek00.alertflow.utils.TimeFormatUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndHistoryScreen(
    settings: AppSettings,
    shizukuStatus: ShizukuStatus,
    events: List<AlertEvent>,
    onLanguageChange: (String) -> Unit,
    onEnhancedImsToggle: (Boolean) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String, Boolean, (Result<Int>) -> Unit) -> Unit,
    onClearHistory: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val ioScope = rememberCoroutineScope()

    var pendingImportPayload by remember { mutableStateOf<String?>(null) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            ioScope.launch {
                val payload = onExportJson()
                DocumentIoUtils.writeText(context, uri, payload)
                    .onSuccess { onShowMessage(context.getString(R.string.settings_export_success)) }
                    .onFailure { err -> onShowMessage(err.message ?: context.getString(R.string.settings_export_failed)) }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            ioScope.launch {
                DocumentIoUtils.readTextBounded(context, uri)
                    .onSuccess { content -> pendingImportPayload = content }
                    .onFailure { err -> onShowMessage(err.message ?: context.getString(R.string.settings_import_failed)) }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.languageTag.isBlank(),
                            onClick = { onLanguageChange("") },
                            label = { Text(stringResource(R.string.lang_system)) },
                        )
                        FilterChip(
                            selected = settings.languageTag == "en",
                            onClick = { onLanguageChange("en") },
                            label = { Text("English") },
                        )
                        FilterChip(
                            selected = settings.languageTag == "ar",
                            onClick = { onLanguageChange("ar") },
                            label = { Text("العربية") },
                        )
                    }
                }
            }
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_shizuku_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.settings_shizuku_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.enhancedImsEnabled,
                            onCheckedChange = onEnhancedImsToggle,
                        )
                    }
                    Text(
                        text = DiagnosticDisplayHelper.shizukuStatusLabel(shizukuStatus),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                        OutlinedButton(onClick = onRequestShizukuPermission) {
                            Text(stringResource(R.string.settings_shizuku_grant))
                        }
                    }
                }
            }
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_backup_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { exportLauncher.launch("alertflow-rules.json") }) {
                            Icon(Icons.Default.FileUpload, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_export_json))
                        }
                        OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }) {
                            Icon(Icons.Default.FileDownload, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_import_json))
                        }
                    }
                }
            }
        }

        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_about_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.history_title, events.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (events.isNotEmpty()) {
                    TextButton(onClick = { showClearHistoryConfirm = true }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_clear))
                    }
                }
            }
        }

        if (events.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(events.take(50), key = { it.id }) { event ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = event.ruleName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            )
                            Text(
                                text = RuleDisplayHelper.eventKindLabel(event.kind),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        // For every other kind the label already says it, in the user's language.
                        val hasOwnDetail = event.kind == AlertEventKind.TRIGGERED || event.kind == AlertEventKind.ERROR
                        if (hasOwnDetail && event.detail.isNotBlank()) {
                            Text(
                                text = event.detail,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(
                            text = TimeFormatUtils.formatEventTimestamp(event.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    pendingImportPayload?.let { payload ->
        AlertDialog(
            onDismissRequest = { pendingImportPayload = null },
            title = { Text(stringResource(R.string.settings_import_mode_title)) },
            text = { Text(stringResource(R.string.settings_import_mode_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportPayload = null
                        onImportJson(payload, false) { result ->
                            result.onSuccess { count ->
                                onShowMessage(context.getString(R.string.settings_import_success, count))
                            }.onFailure { err ->
                                onShowMessage(err.message ?: context.getString(R.string.settings_import_failed))
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.settings_import_merge))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingImportPayload = null
                        onImportJson(payload, true) { result ->
                            result.onSuccess { count ->
                                onShowMessage(context.getString(R.string.settings_import_success, count))
                            }.onFailure { err ->
                                onShowMessage(err.message ?: context.getString(R.string.settings_import_failed))
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.settings_import_replace))
                }
            },
        )
    }

    if (showClearHistoryConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.history_clear_title),
            body = stringResource(R.string.history_clear_body),
            confirmLabel = stringResource(R.string.action_clear),
            isDestructive = true,
            onConfirm = {
                showClearHistoryConfirm = false
                onClearHistory()
            },
            onDismiss = { showClearHistoryConfirm = false },
        )
    }
}
