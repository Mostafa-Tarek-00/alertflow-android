package io.github.mostafatarek00.alertflow.ui.rules

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.engine.TemplateFormatter
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.helpers.RuleDisplayHelper
import io.github.mostafatarek00.alertflow.ui.components.ConditionGroupEditor
import io.github.mostafatarek00.alertflow.ui.components.ConfirmDialog
import io.github.mostafatarek00.alertflow.ui.components.NotificationEditorSection
import io.github.mostafatarek00.alertflow.ui.components.QuietHoursEditorSection
import io.github.mostafatarek00.alertflow.ui.components.ReliabilityAndLinksSection
import io.github.mostafatarek00.alertflow.ui.components.SectionTitle
import io.github.mostafatarek00.alertflow.ui.components.SoundEditorSection
import io.github.mostafatarek00.alertflow.utils.DocumentIoUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RuleEditorScreen(
    initialRule: Rule,
    allRules: List<Rule>,
    deviceSnapshot: DeviceSnapshot,
    onSave: (Rule) -> Unit,
    onTestRule: (Rule) -> Unit,
    onCancel: () -> Unit,
    onRequestLocationForSsid: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    val context = LocalContext.current
    var rule by remember(initialRule.id) { mutableStateOf(initialRule) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasUnsavedChanges = rule != initialRule
    val attemptBack = {
        if (hasUnsavedChanges) showDiscardDialog = true else onCancel()
    }

    BackHandler(onBack = attemptBack)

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
            val displayName = DocumentIoUtils.resolveDisplayName(context, uri)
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
                    IconButton(onClick = attemptBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onTestRule(rule) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.action_test))
                    }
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
            SectionTitle(stringResource(R.string.editor_section_basics))
            OutlinedTextField(
                value = rule.name,
                onValueChange = { rule = rule.copy(name = it) },
                label = { Text(stringResource(R.string.editor_rule_name)) },
                isError = rule.name.isBlank(),
                supportingText = if (rule.name.isBlank()) {
                    { Text(stringResource(R.string.editor_rule_name_required), color = MaterialTheme.colorScheme.error) }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RuleRole.entries.forEach { role ->
                    FilterChip(
                        selected = rule.role == role,
                        onClick = { rule = rule.copy(role = role) },
                        label = { Text(RuleDisplayHelper.roleLabel(role)) },
                    )
                }
            }

            HorizontalDivider()
            SectionTitle(stringResource(R.string.editor_section_conditions))
            ConditionGroupEditor(
                group = rule.conditionGroup,
                depth = 0,
                onChange = { rule = rule.copy(conditionGroup = it) },
                onRequestLocationForSsid = onRequestLocationForSsid,
                onRequestBluetoothPermission = onRequestBluetoothPermission,
                onOpenNotificationAccess = onOpenNotificationAccess,
            )

            HorizontalDivider()
            SoundEditorSection(
                sound = rule.sound,
                onChange = { rule = rule.copy(sound = it) },
                onPickCustomAudio = { audioPicker.launch(arrayOf("audio/*")) },
            )

            HorizontalDivider()
            NotificationEditorSection(
                notification = rule.notification,
                preview = gsConnectPreview,
                onChange = { rule = rule.copy(notification = it) },
            )

            HorizontalDivider()
            QuietHoursEditorSection(
                quietHours = rule.quietHours,
                onChange = { rule = rule.copy(quietHours = it) },
            )

            HorizontalDivider()
            ReliabilityAndLinksSection(
                delivery = rule.delivery,
                linkedCancelRuleIds = rule.linkedCancelRuleIds,
                candidateRules = allRules.filter { it.id != rule.id },
                onDeliveryChange = { rule = rule.copy(delivery = it) },
                onLinkedIdsChange = { rule = rule.copy(linkedCancelRuleIds = it) },
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showDiscardDialog) {
        ConfirmDialog(
            title = stringResource(R.string.editor_discard_title),
            body = stringResource(R.string.editor_discard_body),
            confirmLabel = stringResource(R.string.editor_discard_confirm),
            isDestructive = true,
            onConfirm = {
                showDiscardDialog = false
                onCancel()
            },
            onDismiss = { showDiscardDialog = false },
        )
    }
}
