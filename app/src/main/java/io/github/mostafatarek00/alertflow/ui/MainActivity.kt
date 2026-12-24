package io.github.mostafatarek00.alertflow.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.data.RuleFileProblem
import io.github.mostafatarek00.alertflow.data.RuleRepository
import io.github.mostafatarek00.alertflow.domain.plugin.RuleDraft
import io.github.mostafatarek00.alertflow.helpers.SystemSettingsHelper
import io.github.mostafatarek00.alertflow.ui.components.AlertPickerSheet
import io.github.mostafatarek00.alertflow.ui.components.ConditionAccessActions
import io.github.mostafatarek00.alertflow.ui.components.OnboardingDialog
import io.github.mostafatarek00.alertflow.ui.components.rememberPermissionRequests
import io.github.mostafatarek00.alertflow.ui.components.rememberResumeTick
import io.github.mostafatarek00.alertflow.ui.diagnostics.DiagnosticsScreen
import io.github.mostafatarek00.alertflow.ui.rules.RuleDraftSaver
import io.github.mostafatarek00.alertflow.ui.rules.RuleEditorScreen
import io.github.mostafatarek00.alertflow.ui.rules.RulesScreen
import io.github.mostafatarek00.alertflow.ui.settings.SettingsAndHistoryScreen
import io.github.mostafatarek00.alertflow.ui.setup.SetupScreen
import io.github.mostafatarek00.alertflow.ui.theme.AlertFlowTheme
import io.github.mostafatarek00.alertflow.utils.PermissionUtils
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AlertFlowTheme {
                AlertFlowRoot(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnostics()
    }
}

private enum class MainTab {
    RULES,
    DIAGNOSTICS,
    SETUP,
    SETTINGS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertFlowRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rules by viewModel.rules.collectAsState()
    val rulePhases by viewModel.rulePhases.collectAsState()
    val snapshot by viewModel.deviceSnapshot.collectAsState()
    val activeAlerts by viewModel.activeAlerts.collectAsState()
    val playingRuleId by viewModel.playingRuleId.collectAsState()
    val isMonitoring by viewModel.isMonitoringActive.collectAsState()
    val events by viewModel.events.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val shizukuStatus by viewModel.shizukuStatus.collectAsState()
    val snackbarMessage by viewModel.snackbarMessage.collectAsState()
    val rulesFileProblem by viewModel.rulesFileProblem.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(MainTab.RULES) }
    var showAlertPicker by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = RuleDraftSaver) { mutableStateOf<RuleDraft?>(null) }

    val permissions = rememberPermissionRequests(
        onChanged = viewModel::refreshDiagnostics,
        onDenied = { message ->
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = context.getString(R.string.action_open_settings),
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) SystemSettingsHelper.openAppDetails(context)
            }
        },
    )
    val resumeTick = rememberResumeTick()
    val hasPhonePerm = remember(permissions.refreshTick, resumeTick) { PermissionUtils.hasPhoneState(context) }
    val hasNotifPerm = remember(permissions.refreshTick, resumeTick) {
        PermissionUtils.hasPostNotifications(context)
    }
    val isBatteryExempt = remember(resumeTick) { PermissionUtils.isIgnoringBatteryOptimizations(context) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    LaunchedEffect(rulesFileProblem) {
        val message = when (rulesFileProblem) {
            RuleFileProblem.RESTORED_FROM_BACKUP -> R.string.rules_restored_from_backup
            RuleFileProblem.UNREADABLE -> R.string.rules_unreadable
            null -> return@LaunchedEffect
        }
        snackbarHostState.showSnackbar(
            message = context.getString(message),
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        viewModel.onRulesFileProblemShown()
    }

    fun setMonitoring(enabled: Boolean) {
        if (enabled && (!hasPhonePerm || !hasNotifPerm)) permissions.requestCore()
        viewModel.setMonitoringEnabled(enabled)
    }

    // A saved alert does nothing while monitoring is off, so say it and offer the fix.
    fun confirmSaved() {
        scope.launch {
            if (isMonitoring) {
                snackbarHostState.showSnackbar(context.getString(R.string.rules_saved))
                return@launch
            }
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.rules_saved_monitoring_off),
                actionLabel = context.getString(R.string.action_turn_on),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) setMonitoring(true)
        }
    }

    val current = draft
    if (current != null) {
        val testId = "test-${current.rule.id}"
        RuleEditorScreen(
            initialDraft = current,
            allRules = rules,
            deviceSnapshot = snapshot,
            isTesting = playingRuleId == testId,
            snackbarHostState = snackbarHostState,
            access = ConditionAccessActions(
                onRequestWifiName = permissions::requestWifiName,
                onRequestBluetooth = permissions::requestBluetooth,
                onOpenNotificationAccess = { SystemSettingsHelper.openNotificationListenerSettings(context) },
            ),
            onSave = { saved ->
                viewModel.saveRules(saved)
                draft = null
                confirmSaved()
            },
            onTest = viewModel::testRule,
            onStopTest = { viewModel.stopAlert(testId) },
            onCancel = { draft = null },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.app_name)) })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (currentTab == MainTab.RULES && rules.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.rules_new)) },
                    // Screen readers skip the text of this kind of button.
                    icon = { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.rules_new)) },
                    onClick = { showAlertPicker = true },
                )
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == MainTab.RULES,
                    onClick = { currentTab = MainTab.RULES },
                    icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_rules)) },
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.DIAGNOSTICS,
                    onClick = {
                        currentTab = MainTab.DIAGNOSTICS
                        viewModel.refreshDiagnostics()
                    },
                    icon = { Icon(Icons.Default.MonitorHeart, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_diagnostics)) },
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.SETUP,
                    onClick = { currentTab = MainTab.SETUP },
                    icon = { Icon(Icons.Default.Build, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_setup)) },
                )
                NavigationBarItem(
                    selected = currentTab == MainTab.SETTINGS,
                    onClick = { currentTab = MainTab.SETTINGS },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings)) },
                )
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                MainTab.RULES -> RulesScreen(
                    rules = rules,
                    rulePhases = rulePhases,
                    isMonitoringActive = isMonitoring,
                    isSetupIncomplete = !hasPhonePerm || !hasNotifPerm || !isBatteryExempt,
                    activeAlerts = activeAlerts,
                    onToggleMonitoring = ::setMonitoring,
                    onOpenSetup = { currentTab = MainTab.SETUP },
                    onNewAlert = { showAlertPicker = true },
                    onEditRule = { draft = RuleDraft.edit(it) },
                    onDuplicateRule = { source ->
                        val copySuffix = context.getString(R.string.rules_copy_suffix)
                        val copy = source.copy(
                            id = RuleRepository.newRuleId(),
                            name = "${source.name} ($copySuffix)",
                        )
                        draft = RuleDraft.edit(copy).copy(isNew = true)
                    },
                    onDeleteRule = { viewModel.deleteRule(it) },
                    onToggleRule = { id, enabled -> viewModel.toggleRuleEnabled(id, enabled) },
                    onTestRule = { viewModel.testRule(it) },
                    onStopAlert = { viewModel.stopAlert(it) },
                    onStopAllAlerts = { viewModel.stopAllAlerts() },
                )

                MainTab.DIAGNOSTICS -> DiagnosticsScreen(
                    snapshot = snapshot,
                    hasPhonePermission = hasPhonePerm,
                    onRefresh = { viewModel.refreshDiagnostics() },
                    onOpenSetup = { currentTab = MainTab.SETUP },
                )

                MainTab.SETUP -> SetupScreen(
                    hasPhonePermission = hasPhonePerm,
                    hasNotificationPermission = hasNotifPerm,
                    onRequestCorePermissions = permissions::requestCore,
                    onRequestBluetoothPermission = permissions::requestBluetooth,
                    onShowMessage = { viewModel.showMessage(it) },
                )

                MainTab.SETTINGS -> SettingsAndHistoryScreen(
                    settings = settings,
                    shizukuStatus = shizukuStatus,
                    events = events,
                    onLanguageChange = { viewModel.setLanguageTag(it) },
                    onEnhancedImsToggle = { viewModel.setEnhancedImsEnabled(it) },
                    onRequestShizukuPermission = { viewModel.requestShizukuPermission() },
                    onExportJson = { viewModel.exportRulesJson() },
                    onImportJson = { raw, replace, cb -> viewModel.importRulesJson(raw, replace, cb) },
                    onClearHistory = { viewModel.clearHistory() },
                    onShowMessage = { viewModel.showMessage(it) },
                )
            }
        }
    }

    if (showAlertPicker) {
        AlertPickerSheet(
            onCustom = {
                showAlertPicker = false
                draft = RuleDraft.blank(RuleRepository::newRuleId)
            },
            onTemplate = { template ->
                showAlertPicker = false
                val fromTemplate = RuleDraft.fromTemplate(template, RuleRepository::newRuleId)
                // Without a name the alert is called after its conditions, whatever limit is chosen.
                draft = fromTemplate.copy(rule = fromTemplate.rule.copy(name = ""))
            },
            onDismiss = { showAlertPicker = false },
        )
    }

    if (!settings.onboardingCompleted) {
        OnboardingDialog(
            hasCorePermissions = hasPhonePerm && hasNotifPerm,
            onRequestCorePermissions = permissions::requestCore,
            onCreateFirstAlert = { showAlertPicker = true },
            onComplete = { viewModel.completeOnboarding() },
        )
    }
}
