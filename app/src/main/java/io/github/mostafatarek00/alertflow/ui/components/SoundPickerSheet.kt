package io.github.mostafatarek00.alertflow.ui.components

import android.media.RingtoneManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.audio.AlertAudioPlayer
import io.github.mostafatarek00.alertflow.audio.AlertSoundResolver
import io.github.mostafatarek00.alertflow.audio.SystemToneCatalog
import io.github.mostafatarek00.alertflow.audio.SystemToneList
import io.github.mostafatarek00.alertflow.audio.TonePreviewPlayer
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper

/**
 * Chooses one of the phone's own ringtones, alarm sounds, or notification sounds, or an audio file.
 * Tapping a sound selects it and plays it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerSheet(
    sound: SoundConfig,
    onChange: (SoundConfig) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val catalog = remember { SystemToneCatalog(context) }
    val scope = rememberCoroutineScope()
    val preview = remember { TonePreviewPlayer(context.applicationContext, scope) }
    val playing by preview.playing.collectAsState()
    var previewFailed by remember { mutableStateOf(false) }
    val stream = AlertAudioPlayer.effectiveStream(sound)

    fun play(uri: String?) {
        previewFailed = false
        if (uri != null) preview.play(uri.toUri(), stream) { previewFailed = true }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        SoundPickerContent(
            sound = sound,
            playingUri = playing?.toString(),
            previewFailed = previewFailed,
            loadTones = catalog::load,
            onSelect = { next, previewUri ->
                onChange(next)
                play(previewUri)
            },
            onPickFile = {
                preview.stop()
                onPickFile()
            },
            onStopPreview = { preview.stop() },
            onDone = onDismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerContent(
    sound: SoundConfig,
    playingUri: String?,
    previewFailed: Boolean,
    loadTones: suspend (SoundSourceType) -> SystemToneList,
    onSelect: (SoundConfig, previewUri: String?) -> Unit,
    onPickFile: () -> Unit,
    onStopPreview: () -> Unit,
    onDone: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(sound.sourceType) }

    Column(modifier = Modifier.fillMaxHeight(0.9f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.sound_picker_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDone) { Text(stringResource(R.string.action_finish)) }
        }
        ScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 12.dp) {
            SoundSourceType.entries.forEach { source ->
                Tab(
                    selected = tab == source,
                    onClick = {
                        onStopPreview()
                        tab = source
                    },
                    text = { Text(RuleDisplayHelper.soundSourceLabel(source)) },
                )
            }
        }
        if (previewFailed) {
            Text(
                text = stringResource(R.string.sound_preview_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        if (tab == SoundSourceType.CUSTOM_URI) {
            CustomFileTab(sound, playingUri, onSelect, onPickFile)
        } else {
            SystemTonesTab(tab, sound, playingUri, loadTones, onSelect)
        }
    }
}

@Composable
private fun SystemTonesTab(
    source: SoundSourceType,
    sound: SoundConfig,
    playingUri: String?,
    loadTones: suspend (SoundSourceType) -> SystemToneList,
    onSelect: (SoundConfig, String?) -> Unit,
) {
    val loaded by produceState<Pair<SoundSourceType, SystemToneList>?>(initialValue = null, source) {
        value = source to loadTones(source)
    }
    // While another category loads, the previous list is still in the state.
    val list = loaded?.takeIf { it.first == source }?.second
    if (list == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val isCurrentSource = sound.sourceType == source
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "default") {
            val defaultUri = AlertSoundResolver.ringtoneType(source)
                ?.let { RingtoneManager.getDefaultUri(it)?.toString() }
            ToneRow(
                title = stringResource(R.string.sound_phone_default),
                description = list.defaultTitle,
                selected = isCurrentSource && sound.systemToneUri == null,
                isPlaying = defaultUri != null && playingUri == defaultUri,
                onClick = {
                    onSelect(
                        sound.copy(sourceType = source, systemToneUri = null, systemToneTitle = null),
                        defaultUri,
                    )
                },
            )
        }
        items(list.tones, key = { it.uri }) { tone ->
            ToneRow(
                title = tone.title,
                selected = isCurrentSource && sound.systemToneUri == tone.uri,
                isPlaying = playingUri == tone.uri,
                onClick = {
                    onSelect(
                        sound.copy(sourceType = source, systemToneUri = tone.uri, systemToneTitle = tone.title),
                        tone.uri,
                    )
                },
            )
        }
    }
}

@Composable
private fun CustomFileTab(
    sound: SoundConfig,
    playingUri: String?,
    onSelect: (SoundConfig, String?) -> Unit,
    onPickFile: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        val fileUri = sound.customUri
        if (fileUri != null) {
            ToneRow(
                title = sound.customDisplayName ?: stringResource(R.string.sound_custom_file),
                selected = sound.sourceType == SoundSourceType.CUSTOM_URI,
                isPlaying = playingUri == fileUri,
                onClick = { onSelect(sound.copy(sourceType = SoundSourceType.CUSTOM_URI), fileUri) },
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.sound_custom_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = onPickFile) {
                Icon(Icons.Default.AudioFile, contentDescription = null)
                Text(
                    text = stringResource(
                        if (fileUri == null) R.string.editor_pick_audio_file else R.string.sound_pick_other_file,
                    ),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ToneRow(
    title: String,
    selected: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    description: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (isPlaying) {
            Icon(
                Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
