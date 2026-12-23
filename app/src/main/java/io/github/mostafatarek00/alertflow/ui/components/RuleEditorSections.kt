package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.engine.FormattedNotificationContent
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import io.github.mostafatarek00.alertflow.domain.model.DeliveryOptions
import io.github.mostafatarek00.alertflow.domain.model.InCallAudioBehavior
import io.github.mostafatarek00.alertflow.domain.model.NotificationConfig
import io.github.mostafatarek00.alertflow.domain.model.PlaybackMode
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursBehavior
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursConfig
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.model.VibrationPattern
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundEditorSection(
    sound: SoundConfig,
    onChange: (SoundConfig) -> Unit,
    onPickCustomAudio: () -> Unit,
) {
    SectionTitle(stringResource(R.string.editor_section_sound))

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlaybackMode.entries.forEach { mode ->
            FilterChip(
                selected = sound.playbackMode == mode,
                onClick = { onChange(sound.copy(playbackMode = mode)) },
                label = { Text(RuleDisplayHelper.playbackModeLabel(mode)) },
            )
        }
    }

    if (sound.playbackMode != PlaybackMode.SILENT) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoundSourceType.entries.forEach { source ->
                FilterChip(
                    selected = sound.sourceType == source,
                    onClick = {
                        if (source == SoundSourceType.CUSTOM_URI && sound.customUri.isNullOrBlank()) {
                            onPickCustomAudio()
                        } else {
                            onChange(sound.copy(sourceType = source))
                        }
                    },
                    label = { Text(RuleDisplayHelper.soundSourceLabel(source)) },
                )
            }
        }

        if (sound.sourceType == SoundSourceType.CUSTOM_URI) {
            OutlinedButton(onClick = onPickCustomAudio) {
                Icon(Icons.Default.AudioFile, contentDescription = null)
                Text(
                    text = sound.customDisplayName?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.editor_pick_audio_file),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sound.playbackMode == PlaybackMode.REPEAT_N_TIMES) {
                NumericInputField(
                    value = sound.repeatCount,
                    min = 1,
                    max = 20,
                    label = stringResource(R.string.editor_repeat_count),
                    onValueChange = { onChange(sound.copy(repeatCount = it)) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (sound.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED ||
                sound.playbackMode == PlaybackMode.REPEAT_N_TIMES
            ) {
                NumericInputField(
                    value = sound.pauseBetweenPlaysSec,
                    min = 0,
                    max = 30,
                    label = stringResource(R.string.editor_pause_sec),
                    onValueChange = { onChange(sound.copy(pauseBetweenPlaysSec = it)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sound.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED) {
                NumericInputField(
                    value = sound.maxRingDurationSec,
                    min = 0,
                    max = 3600,
                    label = stringResource(R.string.editor_max_ring_sec),
                    onValueChange = { onChange(sound.copy(maxRingDurationSec = it)) },
                    modifier = Modifier.weight(1f),
                )
            }
            NumericInputField(
                value = sound.crescendoSec,
                min = 0,
                max = 30,
                label = stringResource(R.string.editor_crescendo_sec),
                onValueChange = { onChange(sound.copy(crescendoSec = it)) },
                modifier = Modifier.weight(1f),
            )
        }

        Text(
            text = stringResource(R.string.editor_audio_stream),
            style = MaterialTheme.typography.labelMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlertAudioStream.entries.forEach { stream ->
                FilterChip(
                    selected = sound.audioStream == stream,
                    onClick = { onChange(sound.copy(audioStream = stream)) },
                    label = { Text(RuleDisplayHelper.audioStreamLabel(stream)) },
                )
            }
        }

        Text(
            text = stringResource(R.string.editor_incall_guard),
            style = MaterialTheme.typography.labelMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InCallAudioBehavior.entries.forEach { behavior ->
                FilterChip(
                    selected = sound.inCallBehavior == behavior,
                    onClick = { onChange(sound.copy(inCallBehavior = behavior)) },
                    label = { Text(RuleDisplayHelper.inCallBehaviorLabel(behavior)) },
                )
            }
        }

        ToggleRow(
            title = stringResource(R.string.editor_bypass_silent),
            checked = sound.bypassSilentAndDnd,
            onCheckedChange = { onChange(sound.copy(bypassSilentAndDnd = it)) },
        )

        ToggleRow(
            title = stringResource(R.string.editor_force_speaker),
            checked = sound.forceSpeakerOutput,
            onCheckedChange = { onChange(sound.copy(forceSpeakerOutput = it)) },
        )

        val overrideEnabled = sound.overrideVolumePercent != null
        ToggleRow(
            title = stringResource(R.string.editor_volume_override),
            checked = overrideEnabled,
            onCheckedChange = { enabled ->
                onChange(sound.copy(overrideVolumePercent = if (enabled) 85 else null))
            },
        )
        if (overrideEnabled) {
            val pct = sound.overrideVolumePercent ?: 85
            Text(
                text = stringResource(R.string.editor_volume_override_value, pct),
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = pct.toFloat(),
                onValueChange = { v ->
                    onChange(sound.copy(overrideVolumePercent = v.roundToInt().coerceIn(10, 100)))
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
                selected = sound.vibration == vib,
                onClick = { onChange(sound.copy(vibration = vib)) },
                label = { Text(RuleDisplayHelper.vibrationLabel(vib)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationEditorSection(
    notification: NotificationConfig,
    preview: FormattedNotificationContent,
    onChange: (NotificationConfig) -> Unit,
) {
    SectionTitle(stringResource(R.string.editor_section_notification))
    ToggleRow(
        title = stringResource(R.string.editor_notif_enabled),
        checked = notification.enabled,
        onCheckedChange = { onChange(notification.copy(enabled = it)) },
    )
    if (!notification.enabled) return

    OutlinedTextField(
        value = notification.titleTemplate,
        onValueChange = { onChange(notification.copy(titleTemplate = it)) },
        label = { Text(stringResource(R.string.editor_notif_title)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = notification.bodyTemplate,
        onValueChange = { onChange(notification.copy(bodyTemplate = it)) },
        label = { Text(stringResource(R.string.editor_notif_body)) },
        modifier = Modifier.fillMaxWidth(),
    )

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            "{sim}",
            "{service}",
            "{signal}",
            "{volte}",
            "{vowifi}",
            "{airplane}",
            "{battery}",
            "{temp}",
            "{bt}",
            "{notif_title}",
        ).forEach { token ->
            SuggestionChip(
                onClick = {
                    val nextBody = if (notification.bodyTemplate.isBlank()) {
                        token
                    } else {
                        "${notification.bodyTemplate} $token"
                    }
                    onChange(notification.copy(bodyTemplate = nextBody))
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
                text = "${stringResource(R.string.preview_title_prefix)} ${preview.title}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "${stringResource(R.string.preview_body_prefix)} ${preview.body}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    ToggleRow(
        title = stringResource(R.string.editor_show_stop_action),
        checked = notification.showStopAction,
        onCheckedChange = { onChange(notification.copy(showStopAction = it)) },
    )
    ToggleRow(
        title = stringResource(R.string.editor_fullscreen_lock_alert),
        checked = notification.fullScreenLockAlert,
        onCheckedChange = { onChange(notification.copy(fullScreenLockAlert = it)) },
    )
    NumericInputField(
        value = notification.autoDismissSec,
        min = 0,
        max = 300,
        label = stringResource(R.string.editor_auto_dismiss_sec),
        onValueChange = { onChange(notification.copy(autoDismissSec = it)) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuietHoursEditorSection(
    quietHours: QuietHoursConfig,
    onChange: (QuietHoursConfig) -> Unit,
) {
    SectionTitle(stringResource(R.string.editor_section_quiet_hours))
    ToggleRow(
        title = stringResource(R.string.editor_quiet_enabled),
        checked = quietHours.enabled,
        onCheckedChange = { onChange(quietHours.copy(enabled = it)) },
    )
    if (!quietHours.enabled) return

    TimeRangePickerRow(
        startMinutes = quietHours.startMinutesOfDay,
        endMinutes = quietHours.endMinutesOfDay,
        onChange = { s, e -> onChange(quietHours.copy(startMinutesOfDay = s, endMinutesOfDay = e)) },
    )

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuietHoursBehavior.entries.forEach { behavior ->
            FilterChip(
                selected = quietHours.behavior == behavior,
                onClick = { onChange(quietHours.copy(behavior = behavior)) },
                label = { Text(RuleDisplayHelper.quietHoursBehaviorLabel(behavior)) },
            )
        }
    }
}

@Composable
fun ReliabilityAndLinksSection(
    delivery: DeliveryOptions,
    linkedCancelRuleIds: List<String>,
    candidateRules: List<Rule>,
    onDeliveryChange: (DeliveryOptions) -> Unit,
    onLinkedIdsChange: (List<String>) -> Unit,
) {
    SectionTitle(stringResource(R.string.editor_section_reliability))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumericInputField(
            value = delivery.debounceSec,
            min = 0,
            max = 60,
            label = stringResource(R.string.editor_debounce_sec),
            onValueChange = { onDeliveryChange(delivery.copy(debounceSec = it)) },
            modifier = Modifier.weight(1f),
        )
        NumericInputField(
            value = delivery.airplaneModeDelaySec,
            min = 0,
            max = 60,
            label = stringResource(R.string.editor_airplane_delay_sec),
            onValueChange = { onDeliveryChange(delivery.copy(airplaneModeDelaySec = it)) },
            modifier = Modifier.weight(1f),
        )
    }

    ToggleRow(
        title = stringResource(R.string.editor_renotify_wifi),
        checked = delivery.reNotifyOnWifiReconnect,
        onCheckedChange = { onDeliveryChange(delivery.copy(reNotifyOnWifiReconnect = it)) },
    )
    ToggleRow(
        title = stringResource(R.string.editor_auto_stop_on_clear),
        checked = delivery.autoStopWhenConditionClears,
        onCheckedChange = { onDeliveryChange(delivery.copy(autoStopWhenConditionClears = it)) },
    )

    if (candidateRules.isNotEmpty()) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.editor_linked_cancel_rules),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        candidateRules.forEach { candidate ->
            val selected = candidate.id in linkedCancelRuleIds
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { checked ->
                        val next = if (checked) {
                            (linkedCancelRuleIds + candidate.id).distinct()
                        } else {
                            linkedCancelRuleIds - candidate.id
                        }
                        onLinkedIdsChange(next)
                    },
                )
                Text(text = candidate.name, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
