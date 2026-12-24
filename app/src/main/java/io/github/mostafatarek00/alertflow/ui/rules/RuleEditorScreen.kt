package io.github.mostafatarek00.alertflow.ui.rules

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.engine.ScheduleEvaluator
import io.github.mostafatarek00.alertflow.domain.engine.TemplateFormatter
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.plugin.RuleDraft
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper
import io.github.mostafatarek00.alertflow.ui.components.ConditionAccessActions
import io.github.mostafatarek00.alertflow.ui.components.ConditionGroupEditor
import io.github.mostafatarek00.alertflow.ui.components.ConfirmDialog
import io.github.mostafatarek00.alertflow.ui.components.ExpandableCard
import io.github.mostafatarek00.alertflow.ui.components.NotificationEditorSection
import io.github.mostafatarek00.alertflow.ui.components.QuietHoursEditorSection
import io.github.mostafatarek00.alertflow.ui.components.SectionCard
import io.github.mostafatarek00.alertflow.ui.components.SoundEditorSection
import io.github.mostafatarek00.alertflow.ui.components.SoundPickerSheet
import io.github.mostafatarek00.alertflow.ui.components.TimingAndLinksSection
import io.github.mostafatarek00.alertflow.ui.components.ToggleRow
import io.github.mostafatarek00.alertflow.utils.DocumentIoUtils

/** Keeps unsaved edits across rotation and process death. */
val RuleDraftSaver: Saver<RuleDraft?, String> = Saver(
    save = { draft -> draft?.let { RuleBundleCodec.json.encodeToString(RuleDraft.serializer(), it) }.orEmpty() },
    restore = { raw ->
        raw.takeIf { it.isNotEmpty() }?.let { RuleBundleCodec.json.decodeFromString(RuleDraft.serializer(), it) }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleEditorScreen(
    initialDraft: RuleDraft,
    allRules: List<Rule>,
    deviceSnapshot: DeviceSnapshot,
    isTesting: Boolean,
    snackbarHostState: SnackbarHostState,
    access: ConditionAccessActions,
    onSave: (List<Rule>) -> Unit,
    onTest: (Rule) -> Unit,
    onStopTest: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    // A name that only repeats the conditions follows them instead of going stale after an edit.
    val savedAutoName = RuleDisplayHelper.summarizeConditionTree(initialDraft.rule.conditionGroup)
    val startDraft = remember(initialDraft) {
        if (initialDraft.rule.name == savedAutoName) {
            initialDraft.copy(rule = initialDraft.rule.copy(name = ""))
        } else {
            initialDraft
        }
    }
    var savedDraft by rememberSaveable(initialDraft.rule.id, stateSaver = RuleDraftSaver) {
        mutableStateOf<RuleDraft?>(startDraft)
    }
    val draft = savedDraft ?: startDraft
    val rule = draft.rule
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showSoundPicker by rememberSaveable { mutableStateOf(false) }

    fun update(next: Rule) {
        savedDraft = draft.copy(rule = next)
    }

    fun leave() {
        onStopTest()
        onCancel()
    }

    val attemptBack = { if (draft != startDraft) showDiscardDialog = true else leave() }
    BackHandler(onBack = attemptBack)

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            update(
                rule.copy(
                    sound = rule.sound.copy(
                        sourceType = SoundSourceType.CUSTOM_URI,
                        customUri = uri.toString(),
                        customDisplayName = DocumentIoUtils.resolveDisplayName(context, uri),
                    ),
                ),
            )
        }
    }

    val autoName = RuleDisplayHelper.summarizeConditionTree(rule.conditionGroup)
    val namedRule = rule.copy(name = rule.name.ifBlank { autoName })
    // Alerts created together get their names from their own conditions.
    val rulesToSave = draft.copy(rule = namedRule).rulesToSave().map { toSave ->
        if (toSave.id == rule.id) {
            toSave
        } else {
            toSave.copy(name = RuleDisplayHelper.summarizeConditionTree(toSave.conditionGroup))
        }
    }
    val preview = remember(namedRule, deviceSnapshot) { TemplateFormatter.format(namedRule, deviceSnapshot) }
    val hasConditions = rule.conditionGroup.children.isNotEmpty()

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (draft.isNew) R.string.editor_title_new else R.string.editor_title))
                },
                navigationIcon = {
                    IconButton(onClick = attemptBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            EditorActions(
                isTesting = isTesting,
                enabled = hasConditions,
                onTest = { if (isTesting) onStopTest() else onTest(namedRule) },
                onSave = {
                    onStopTest()
                    onSave(rulesToSave)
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
            SectionCard(title = stringResource(R.string.editor_section_when), icon = Icons.Default.Visibility) {
                ConditionGroupEditor(
                    group = rule.conditionGroup,
                    onChange = { savedDraft = draft.withConditions(it) },
                    access = access,
                    pickImmediately = draft.isNew,
                )
            }

            if (draft.companions.isNotEmpty()) {
                OutlinedCard {
                    ToggleRow(
                        title = stringResource(R.string.editor_companion_title),
                        description = stringResource(R.string.editor_companion_hint),
                        checked = draft.includeCompanions,
                        onCheckedChange = { savedDraft = draft.copy(includeCompanions = it) },
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            SectionCard(
                title = stringResource(R.string.editor_section_sound),
                icon = Icons.AutoMirrored.Filled.VolumeUp,
            ) {
                SoundEditorSection(
                    sound = rule.sound,
                    onChange = { update(rule.copy(sound = it)) },
                    onChooseTone = {
                        onStopTest()
                        showSoundPicker = true
                    },
                )
            }

            OutlinedTextField(
                value = rule.name,
                onValueChange = { update(rule.copy(name = it)) },
                label = { Text(stringResource(R.string.editor_rule_name)) },
                supportingText = if (rule.name.isBlank() && hasConditions) {
                    { Text(stringResource(R.string.editor_rule_name_hint, autoName)) }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            ExpandableCard(
                title = stringResource(R.string.editor_section_notification),
                summary = if (rule.notification.enabled) preview.title else stringResource(R.string.toggle_state_off),
                icon = Icons.Default.Notifications,
            ) {
                NotificationEditorSection(
                    notification = rule.notification,
                    preview = preview,
                    onChange = { update(rule.copy(notification = it)) },
                )
            }

            ExpandableCard(
                title = stringResource(R.string.editor_section_quiet_hours),
                summary = if (rule.quietHours.enabled) {
                    ScheduleEvaluator.formatMinutesOfDay(rule.quietHours.startMinutesOfDay) + " – " +
                        ScheduleEvaluator.formatMinutesOfDay(rule.quietHours.endMinutesOfDay)
                } else {
                    stringResource(R.string.toggle_state_off)
                },
                icon = Icons.Default.Bedtime,
            ) {
                QuietHoursEditorSection(
                    quietHours = rule.quietHours,
                    onChange = { update(rule.copy(quietHours = it)) },
                )
            }

            ExpandableCard(
                title = stringResource(R.string.editor_section_timing),
                summary = stringResource(R.string.editor_section_timing_hint),
                icon = Icons.Default.Tune,
            ) {
                TimingAndLinksSection(
                    rule = rule,
                    otherRules = allRules.filter { it.id != rule.id },
                    onChange = ::update,
                )
            }
        }
    }

    if (showSoundPicker) {
        SoundPickerSheet(
            sound = rule.sound,
            onChange = { update(rule.copy(sound = it)) },
            onPickFile = { audioPicker.launch(arrayOf("audio/*")) },
            onDismiss = { showSoundPicker = false },
        )
    }

    if (showDiscardDialog) {
        ConfirmDialog(
            title = stringResource(R.string.editor_discard_title),
            body = stringResource(R.string.editor_discard_body),
            confirmLabel = stringResource(R.string.editor_discard_confirm),
            isDestructive = true,
            onConfirm = {
                showDiscardDialog = false
                leave()
            },
            onDismiss = { showDiscardDialog = false },
        )
    }
}

@Composable
private fun EditorActions(isTesting: Boolean, enabled: Boolean, onTest: () -> Unit, onSave: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onTest, enabled = enabled || isTesting, modifier = Modifier.weight(1f)) {
                Icon(if (isTesting) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                Text(
                    text = stringResource(if (isTesting) R.string.action_stop else R.string.action_test),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Button(onClick = onSave, enabled = enabled, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}
