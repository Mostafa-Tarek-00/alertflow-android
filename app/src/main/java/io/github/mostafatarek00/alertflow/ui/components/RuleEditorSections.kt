package io.github.mostafatarek00.alertflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.audio.AlertAudioPlayer
import io.github.mostafatarek00.alertflow.domain.engine.FormattedNotificationContent
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import io.github.mostafatarek00.alertflow.domain.model.InCallAudioBehavior
import io.github.mostafatarek00.alertflow.domain.model.NotificationConfig
import io.github.mostafatarek00.alertflow.domain.model.PlaybackMode
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursBehavior
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursConfig
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.VibrationPattern
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper
import kotlin.math.roundToInt

private val NOTIFICATION_TOKENS = listOf(
    "{rule}",
    "{battery}",
    "{charging}",
    "{temp}",
    "{sim}",
    "{service}",
    "{signal}",
    "{volte}",
    "{vowifi}",
    "{wifi}",
    "{airplane}",
    "{bt}",
    "{notif_title}",
    "{notif_body}",
)

private const val DEFAULT_VOLUME_PERCENT = 85

@Composable
fun SoundEditorSection(
    sound: SoundConfig,
    onChange: (SoundConfig) -> Unit,
    onChooseTone: () -> Unit,
) {
    FieldLabel(stringResource(R.string.editor_ring_mode))
    ChoiceChips(
        options = PlaybackMode.entries,
        selected = sound.playbackMode,
        onSelect = { onChange(sound.copy(playbackMode = it)) },
        label = { RuleDisplayHelper.playbackModeLabel(it) },
    )

    if (sound.playbackMode != PlaybackMode.SILENT) {
        if (sound.playbackMode == PlaybackMode.REPEAT_N_TIMES) {
            NumberRow(
                title = stringResource(R.string.editor_repeat_count),
                value = sound.repeatCount,
                min = 1,
                max = 20,
                onValueChange = { onChange(sound.copy(repeatCount = it)) },
            )
        }

        ToneCard(sound = sound, onClick = onChooseTone)

        val stream = AlertAudioPlayer.effectiveStream(sound)
        FieldLabel(stringResource(R.string.editor_audio_stream))
        ChoiceChips(
            options = AlertAudioStream.entries,
            selected = stream,
            onSelect = { onChange(sound.copy(audioStream = it, bypassSilentAndDnd = false)) },
            label = { RuleDisplayHelper.audioStreamLabel(it) },
        )
        Text(
            text = stringResource(
                when (stream) {
                    AlertAudioStream.ALARM -> R.string.stream_alarm_hint
                    AlertAudioStream.RINGTONE -> R.string.stream_ringtone_hint
                    AlertAudioStream.MEDIA -> R.string.stream_media_hint
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VolumeOverride(sound, onChange)
    }

    FieldLabel(stringResource(R.string.editor_vibration))
    ChoiceChips(
        options = VibrationPattern.entries,
        selected = sound.vibration,
        onSelect = { onChange(sound.copy(vibration = it)) },
        label = { RuleDisplayHelper.vibrationLabel(it) },
    )

    if (sound.playbackMode != PlaybackMode.SILENT) {
        MoreOptions { AdvancedSoundOptions(sound, onChange) }
    }
}

@Composable
private fun ToneCard(sound: SoundConfig, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = RuleDisplayHelper.toneName(sound),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = RuleDisplayHelper.soundSourceLabel(sound.sourceType),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.action_change),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun VolumeOverride(sound: SoundConfig, onChange: (SoundConfig) -> Unit) {
    val percent = sound.overrideVolumePercent
    ToggleRow(
        title = stringResource(R.string.editor_volume_override),
        description = percent?.let { "$it%" } ?: stringResource(R.string.editor_volume_override_hint),
        checked = percent != null,
        onCheckedChange = { enabled ->
            onChange(sound.copy(overrideVolumePercent = if (enabled) DEFAULT_VOLUME_PERCENT else null))
        },
    )
    if (percent != null) {
        Slider(
            value = percent.toFloat(),
            onValueChange = { onChange(sound.copy(overrideVolumePercent = it.roundToInt().coerceIn(5, 100))) },
            valueRange = 5f..100f,
        )
    }
}

@Composable
private fun AdvancedSoundOptions(sound: SoundConfig, onChange: (SoundConfig) -> Unit) {
    if (sound.playbackMode != PlaybackMode.PLAY_ONCE) {
        NumberRow(
            title = stringResource(R.string.editor_pause_sec),
            value = sound.pauseBetweenPlaysSec,
            min = 0,
            max = 30,
            onValueChange = { onChange(sound.copy(pauseBetweenPlaysSec = it)) },
        )
    }
    if (sound.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED) {
        NumberRow(
            title = stringResource(R.string.editor_max_ring_sec),
            description = stringResource(R.string.zero_means_no_limit),
            value = sound.maxRingDurationSec,
            min = 0,
            max = 3600,
            onValueChange = { onChange(sound.copy(maxRingDurationSec = it)) },
        )
    }
    NumberRow(
        title = stringResource(R.string.editor_crescendo_sec),
        description = stringResource(R.string.zero_means_off),
        value = sound.crescendoSec,
        min = 0,
        max = 30,
        onValueChange = { onChange(sound.copy(crescendoSec = it)) },
    )
    FieldLabel(stringResource(R.string.editor_incall_guard))
    ChoiceChips(
        options = InCallAudioBehavior.entries,
        selected = sound.inCallBehavior,
        onSelect = { onChange(sound.copy(inCallBehavior = it)) },
        label = { RuleDisplayHelper.inCallBehaviorLabel(it) },
    )
    ToggleRow(
        title = stringResource(R.string.editor_force_speaker),
        checked = sound.forceSpeakerOutput,
        onCheckedChange = { onChange(sound.copy(forceSpeakerOutput = it)) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationEditorSection(
    notification: NotificationConfig,
    preview: FormattedNotificationContent,
    onChange: (NotificationConfig) -> Unit,
) {
    ToggleRow(
        title = stringResource(R.string.editor_notif_enabled),
        checked = notification.enabled,
        onCheckedChange = { onChange(notification.copy(enabled = it)) },
    )
    if (!notification.enabled) return

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.editor_notif_preview),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(text = preview.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = preview.body, style = MaterialTheme.typography.bodySmall)
        }
    }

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
    FieldLabel(stringResource(R.string.editor_insert_value))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NOTIFICATION_TOKENS.forEach { token ->
            SuggestionChip(
                onClick = {
                    onChange(notification.copy(bodyTemplate = "${notification.bodyTemplate} $token".trim()))
                },
                label = { Text(token) },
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
    NumberRow(
        title = stringResource(R.string.editor_auto_dismiss_sec),
        description = stringResource(R.string.zero_means_stays),
        value = notification.autoDismissSec,
        min = 0,
        max = 300,
        onValueChange = { onChange(notification.copy(autoDismissSec = it)) },
    )
}

@Composable
fun QuietHoursEditorSection(quietHours: QuietHoursConfig, onChange: (QuietHoursConfig) -> Unit) {
    ToggleRow(
        title = stringResource(R.string.editor_quiet_enabled),
        checked = quietHours.enabled,
        onCheckedChange = { onChange(quietHours.copy(enabled = it)) },
    )
    if (!quietHours.enabled) return

    TimeRangeField(
        startMinutes = quietHours.startMinutesOfDay,
        endMinutes = quietHours.endMinutesOfDay,
        onChange = { start, end -> onChange(quietHours.copy(startMinutesOfDay = start, endMinutesOfDay = end)) },
    )
    ChoiceChips(
        options = QuietHoursBehavior.entries,
        selected = quietHours.behavior,
        onSelect = { onChange(quietHours.copy(behavior = it)) },
        label = { RuleDisplayHelper.quietHoursBehaviorLabel(it) },
    )
}

@Composable
fun TimingAndLinksSection(rule: Rule, otherRules: List<Rule>, onChange: (Rule) -> Unit) {
    val delivery = rule.delivery
    ToggleRow(
        title = stringResource(R.string.editor_auto_stop_on_clear),
        description = stringResource(R.string.editor_auto_stop_hint),
        checked = delivery.autoStopWhenConditionClears,
        onCheckedChange = { onChange(rule.copy(delivery = delivery.copy(autoStopWhenConditionClears = it))) },
    )
    ToggleRow(
        title = stringResource(R.string.editor_renotify_wifi),
        description = stringResource(R.string.editor_renotify_wifi_hint),
        checked = delivery.reNotifyOnWifiReconnect,
        onCheckedChange = { onChange(rule.copy(delivery = delivery.copy(reNotifyOnWifiReconnect = it))) },
    )
    NumberRow(
        title = stringResource(R.string.editor_debounce_sec),
        description = stringResource(R.string.editor_debounce_hint),
        value = delivery.debounceSec,
        min = 0,
        max = 60,
        onValueChange = { onChange(rule.copy(delivery = delivery.copy(debounceSec = it))) },
    )
    NumberRow(
        title = stringResource(R.string.editor_airplane_delay_sec),
        value = delivery.airplaneModeDelaySec,
        min = 0,
        max = 60,
        onValueChange = { onChange(rule.copy(delivery = delivery.copy(airplaneModeDelaySec = it))) },
    )
    NumberRow(
        title = stringResource(R.string.editor_cooldown_sec),
        value = delivery.cooldownSec,
        min = 0,
        max = 3600,
        onValueChange = { onChange(rule.copy(delivery = delivery.copy(cooldownSec = it))) },
    )
    ToggleRow(
        title = stringResource(R.string.editor_all_clear),
        description = stringResource(R.string.editor_all_clear_hint),
        checked = rule.role == RuleRole.RESTORE,
        onCheckedChange = { onChange(rule.copy(role = if (it) RuleRole.RESTORE else RuleRole.ALERT)) },
    )

    if (otherRules.isEmpty()) return
    FieldLabel(stringResource(R.string.editor_linked_cancel_rules))
    otherRules.forEach { other ->
        val linked = other.id in rule.linkedCancelRuleIds
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = linked, role = Role.Checkbox) { checked ->
                    val ids = if (checked) rule.linkedCancelRuleIds + other.id else rule.linkedCancelRuleIds - other.id
                    onChange(rule.copy(linkedCancelRuleIds = ids))
                }
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = linked, onCheckedChange = null)
            Text(text = other.name, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
