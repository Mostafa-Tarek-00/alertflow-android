package io.github.mostafatarek00.alertflow.ui.rules

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.engine.TemplateFormatter
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.PlaybackMode
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.model.VibrationPattern
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RuleEditorScreen(
    initialRule: Rule,
    allRules: List<Rule>,
    deviceSnapshot: DeviceSnapshot,
    onSave: (Rule) -> Unit,
    onCancel: () -> Unit,
    onRequestLocationForSsid: () -> Unit,
) {
    val context = LocalContext.current
    var rule by remember(initialRule.id) { mutableStateOf(initialRule) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val displayName = resolveUriDisplayName(context, uri)
            rule = rule.copy(
                sound = rule.sound.copy(
                    sourceType = SoundSourceType.CUSTOM_URI,
                    customUri = uri.toString(),
                    customDisplayName = displayName,
                ),
            )
        }
    }

    val canSave = rule.name.isNotBlank() && rule.conditionGroup.children.isNotEmpty()
    val gsConnectPreview = remember(rule.notification, rule.name, deviceSnapshot) {
        TemplateFormatter.format(rule, deviceSnapshot)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.editor_title)) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    TextButton(
                        onClick = { onSave(rule) },
                        enabled = canSave,
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Text(stringResource(R.string.action_save))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Basics
            SectionTitle(stringResource(R.string.editor_section_basics))
            OutlinedTextField(
                value = rule.name,
                onValueChange = { rule = rule.copy(name = it) },
                label = { Text(stringResource(R.string.editor_rule_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = rule.role == RuleRole.ALERT,
                    onClick = { rule = rule.copy(role = RuleRole.ALERT) },
                    label = { Text(stringResource(R.string.role_alert)) },
                )
                FilterChip(
                    selected = rule.role == RuleRole.RESTORE,
                    onClick = { rule = rule.copy(role = RuleRole.RESTORE) },
                    label = { Text(stringResource(R.string.role_restore)) },
                )
            }

            // 2. Conditions (Compound AND / OR)
            HorizontalDivider()
            SectionTitle(stringResource(R.string.editor_section_conditions))
            ConditionGroupEditor(
                group = rule.conditionGroup,
                depth = 0,
                onChange = { rule = rule.copy(conditionGroup = it) },
                onRequestLocationForSsid = onRequestLocationForSsid,
            )

            // 3. Sound & Vibration
            HorizontalDivider()
            SectionTitle(stringResource(R.string.editor_section_sound))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaybackMode.entries.forEach { mode ->
                    FilterChip(
                        selected = rule.sound.playbackMode == mode,
                        onClick = { rule = rule.copy(sound = rule.sound.copy(playbackMode = mode)) },
                        label = { Text(playbackModeLabel(mode)) },
                    )
                }
            }

            if (rule.sound.playbackMode != PlaybackMode.SILENT) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoundSourceType.entries.forEach { source ->
                        FilterChip(
                            selected = rule.sound.sourceType == source,
                            onClick = {
                                if (source == SoundSourceType.CUSTOM_URI && rule.sound.customUri.isNullOrBlank()) {
                                    audioPicker.launch(arrayOf("audio/*"))
                                } else {
                                    rule = rule.copy(sound = rule.sound.copy(sourceType = source))
                                }
                            },
                            label = { Text(soundSourceLabel(source)) },
                        )
                    }
                }

                if (rule.sound.sourceType == SoundSourceType.CUSTOM_URI) {
                    OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                        Icon(Icons.Default.AudioFile, contentDescription = null)
                        Text(
                            text = rule.sound.customDisplayName?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.editor_pick_audio_file),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rule.sound.playbackMode == PlaybackMode.REPEAT_N_TIMES) {
                        OutlinedTextField(
                            value = rule.sound.repeatCount.toString(),
                            onValueChange = { txt ->
                                val num = txt.filter { it.isDigit() }.toIntOrNull() ?: return@OutlinedTextField
                                rule = rule.copy(sound = rule.sound.copy(repeatCount = num.coerceIn(1, 20)))
                            },
                            label = { Text(stringResource(R.string.editor_repeat_count)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rule.sound.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED ||
                        rule.sound.playbackMode == PlaybackMode.REPEAT_N_TIMES
                    ) {
                        OutlinedTextField(
                            value = rule.sound.pauseBetweenPlaysSec.toString(),
                            onValueChange = { txt ->
                                val num = txt.filter { it.isDigit() }.toIntOrNull() ?: return@OutlinedTextField
                                rule = rule.copy(sound = rule.sound.copy(pauseBetweenPlaysSec = num.coerceIn(0, 30)))
                            },
                            label = { Text(stringResource(R.string.editor_pause_sec)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.editor_audio_stream),
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertAudioStream.entries.forEach { stream ->
                        FilterChip(
                            selected = rule.sound.audioStream == stream,
                            onClick = { rule = rule.copy(sound = rule.sound.copy(audioStream = stream)) },
                            label = { Text(audioStreamLabel(stream)) },
                        )
                    }
                }

                ToggleRow(
                    title = stringResource(R.string.editor_bypass_silent),
                    checked = rule.sound.bypassSilentAndDnd,
                    onCheckedChange = { rule = rule.copy(sound = rule.sound.copy(bypassSilentAndDnd = it)) },
                )

                val overrideEnabled = rule.sound.overrideVolumePercent != null
                ToggleRow(
                    title = stringResource(R.string.editor_volume_override),
                    checked = overrideEnabled,
                    onCheckedChange = { on ->
                        rule = rule.copy(
                            sound = rule.sound.copy(overrideVolumePercent = if (on) 85 else null),
                        )
                    },
                )
                if (overrideEnabled) {
                    val pct = rule.sound.overrideVolumePercent ?: 85
                    Text(
                        text = stringResource(R.string.editor_volume_override_value, pct),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Slider(
                        value = pct.toFloat(),
                        onValueChange = { v ->
                            rule = rule.copy(
                                sound = rule.sound.copy(overrideVolumePercent = v.roundToInt().coerceIn(10, 100)),
                            )
                        },
                        valueRange = 10f..100f,
                    )
                }
            }

            Text(
                text = stringResource(R.string.editor_vibration),
                style = MaterialTheme.typography.labelMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VibrationPattern.entries.forEach { vib ->
                    FilterChip(
                        selected = rule.sound.vibration == vib,
                        onClick = { rule = rule.copy(sound = rule.sound.copy(vibration = vib)) },
                        label = { Text(vibrationLabel(vib)) },
                    )
                }
            }

            // 4. Notification & GSConnect Format
            HorizontalDivider()
            SectionTitle(stringResource(R.string.editor_section_notification))
            ToggleRow(
                title = stringResource(R.string.editor_notif_enabled),
                checked = rule.notification.enabled,
                onCheckedChange = { rule = rule.copy(notification = rule.notification.copy(enabled = it)) },
            )
            if (rule.notification.enabled) {
                OutlinedTextField(
                    value = rule.notification.titleTemplate,
                    onValueChange = {
                        rule = rule.copy(notification = rule.notification.copy(titleTemplate = it))
                    },
                    label = { Text(stringResource(R.string.editor_notif_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = rule.notification.bodyTemplate,
                    onValueChange = {
                        rule = rule.copy(notification = rule.notification.copy(bodyTemplate = it))
                    },
                    label = { Text(stringResource(R.string.editor_notif_body)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("{sim}", "{service}", "{signal}", "{volte}", "{vowifi}", "{airplane}", "{battery}").forEach { token ->
                        SuggestionChip(
                            onClick = {
                                val nextBody = if (rule.notification.bodyTemplate.isBlank()) {
                                    token
                                } else {
                                    "${rule.notification.bodyTemplate} $token"
                                }
                                rule = rule.copy(notification = rule.notification.copy(bodyTemplate = nextBody))
                            },
                            label = { Text(token) },
                        )
                    }
                }

                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.editor_gsconnect_preview),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Title: ${gsConnectPreview.title}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Body: ${gsConnectPreview.body}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                ToggleRow(
                    title = stringResource(R.string.editor_show_stop_action),
                    checked = rule.notification.showStopAction,
                    onCheckedChange = { rule = rule.copy(notification = rule.notification.copy(showStopAction = it)) },
                )
                ToggleRow(
                    title = stringResource(R.string.editor_fullscreen_lock_alert),
                    checked = rule.notification.fullScreenLockAlert,
                    onCheckedChange = {
                        rule = rule.copy(notification = rule.notification.copy(fullScreenLockAlert = it))
                    },
                )
                OutlinedTextField(
                    value = rule.notification.autoDismissSec.toString(),
                    onValueChange = { txt ->
                        val num = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                        rule = rule.copy(notification = rule.notification.copy(autoDismissSec = num.coerceIn(0, 300)))
                    },
                    label = { Text(stringResource(R.string.editor_auto_dismiss_sec)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // 5. Reliability, Wi-Fi Bounce & Linked Restore Rules
            HorizontalDivider()
            SectionTitle(stringResource(R.string.editor_section_reliability))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rule.delivery.debounceSec.toString(),
                    onValueChange = { txt ->
                        val num = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                        rule = rule.copy(delivery = rule.delivery.copy(debounceSec = num.coerceIn(0, 60)))
                    },
                    label = { Text(stringResource(R.string.editor_debounce_sec)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = rule.delivery.airplaneModeDelaySec.toString(),
                    onValueChange = { txt ->
                        val num = txt.filter { it.isDigit() }.toIntOrNull() ?: 0
                        rule = rule.copy(delivery = rule.delivery.copy(airplaneModeDelaySec = num.coerceIn(0, 60)))
                    },
                    label = { Text(stringResource(R.string.editor_airplane_delay_sec)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            ToggleRow(
                title = stringResource(R.string.editor_renotify_wifi),
                checked = rule.delivery.reNotifyOnWifiReconnect,
                onCheckedChange = {
                    rule = rule.copy(delivery = rule.delivery.copy(reNotifyOnWifiReconnect = it))
                },
            )
            ToggleRow(
                title = stringResource(R.string.editor_auto_stop_on_clear),
                checked = rule.delivery.autoStopWhenConditionClears,
                onCheckedChange = {
                    rule = rule.copy(delivery = rule.delivery.copy(autoStopWhenConditionClears = it))
                },
            )

            // Linked Restore / Cancel Targets
            val otherRules = allRules.filter { it.id != rule.id }
            if (otherRules.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.editor_linked_cancel_rules),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                otherRules.forEach { candidate ->
                    val selected = candidate.id in rule.linkedCancelRuleIds
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { checked ->
                                val next = if (checked) {
                                    (rule.linkedCancelRuleIds + candidate.id).distinct()
                                } else {
                                    rule.linkedCancelRuleIds - candidate.id
                                }
                                rule = rule.copy(linkedCancelRuleIds = next)
                            },
                        )
                        Text(
                            text = candidate.name,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun playbackModeLabel(mode: PlaybackMode): String = when (mode) {
    PlaybackMode.LOOP_UNTIL_STOPPED -> stringResource(R.string.playback_loop)
    PlaybackMode.REPEAT_N_TIMES -> stringResource(R.string.playback_repeat_n)
    PlaybackMode.PLAY_ONCE -> stringResource(R.string.playback_once)
    PlaybackMode.SILENT -> stringResource(R.string.playback_silent)
}

@Composable
private fun soundSourceLabel(source: SoundSourceType): String = when (source) {
    SoundSourceType.DEFAULT_RINGTONE -> stringResource(R.string.sound_default_ringtone)
    SoundSourceType.DEFAULT_ALARM -> stringResource(R.string.sound_default_alarm)
    SoundSourceType.DEFAULT_NOTIFICATION -> stringResource(R.string.sound_default_notification)
    SoundSourceType.CUSTOM_URI -> stringResource(R.string.sound_custom_file)
}

@Composable
private fun audioStreamLabel(stream: AlertAudioStream): String = when (stream) {
    AlertAudioStream.ALARM -> stringResource(R.string.stream_alarm)
    AlertAudioStream.RINGTONE -> stringResource(R.string.stream_ringtone)
    AlertAudioStream.MEDIA -> stringResource(R.string.stream_media)
}

@Composable
private fun vibrationLabel(pattern: VibrationPattern): String = when (pattern) {
    VibrationPattern.NONE -> stringResource(R.string.vib_none)
    VibrationPattern.SHORT_PULSE -> stringResource(R.string.vib_short)
    VibrationPattern.DOUBLE_PULSE -> stringResource(R.string.vib_double)
    VibrationPattern.LONG_CONTINUOUS -> stringResource(R.string.vib_long)
}

private fun resolveUriDisplayName(context: android.content.Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
