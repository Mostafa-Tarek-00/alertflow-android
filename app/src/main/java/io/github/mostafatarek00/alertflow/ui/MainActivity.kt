package io.github.mostafatarek00.alertflow.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.helpers.SystemSettingsHelper
import io.github.mostafatarek00.alertflow.ui.components.OnboardingDialog
import io.github.mostafatarek00.alertflow.ui.components.rememberResumeTick
import io.github.mostafatarek00.alertflow.ui.diagnostics.DiagnosticsScreen
import io.github.mostafatarek00.alertflow.ui.rules.RuleEditorScreen
import io.github.mostafatarek00.alertflow.ui.rules.RulesScreen
import io.github.mostafatarek00.alertflow.ui.settings.SettingsAndHistoryScreen
import io.github.mostafatarek00.alertflow.ui.setup.SetupScreen
import io.github.mostafatarek00.alertflow.ui.theme.AlertFlowTheme
import io.github.mostafatarek00.alertflow.utils.PermissionUtils
import java.util.UUID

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
    val rules by viewModel.rules.collectAsState()
    val rulePhases by viewModel.rulePhases.collectAsState()
    val snapshot by viewModel.deviceSnapshot.collectAsState()
    val activeAlerts by viewModel.activeAlerts.collectAsState()
    val isMonitoring by viewModel.isMonitoringActive.collectAsState()
    val events by viewModel.events.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val shizukuStatus by viewModel.shizukuStatus.collectAsState()
    val snackbarMessage by viewModel.snackbarMessage.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(MainTab.RULES) }
    var editingRule by remember { mutableStateOf<Rule?>(null) }
    var permissionRefreshTick by remember { mutableIntStateOf(0) }
    val resumeTick = rememberResumeTick()

    val corePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        permissionRefreshTick += 1
        viewModel.refreshDiagnostics()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionRefreshTick += 1
        viewModel.refreshDiagnostics()
        if (!granted) {
            viewModel.showMessage(context.getString(R.string.setup_location_optional_denied))
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionRefreshTick += 1
        viewModel.refreshDiagnostics()
        if (!granted) {
            viewModel.showMessage(context.getString(R.string.setup_bt_optional_denied))
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    val hasPhonePerm = remember(permissionRefreshTick, resumeTick) {
        PermissionUtils.hasPhoneState(context)
    }
    val hasNotifPerm = remember(permissionRefreshTick, resumeTick) {
        PermissionUtils.hasPostNotifications(context)
    }

    fun requestCorePermissions() {
        corePermissionLauncher.launch(PermissionUtils.requiredCorePermissions())
    }

    fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    val ruleBeingEdited = editingRule
    if (ruleBeingEdited != null) {
        RuleEditorScreen(
            initialRule = ruleBeingEdited,
            allRules = rules,
            deviceSnapshot = snapshot,
            onSave = { updated ->
                viewModel.upsertRule(updated)
                editingRule = null
            },
            onTestRule = { viewModel.testRule(it) },
            onCancel = { editingRule = null },
            onRequestLocationForSsid = {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            },
            onRequestBluetoothPermission = ::requestBluetoothPermission,
            onOpenNotificationAccess = { SystemSettingsHelper.openNotificationListenerSettings(context) },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.app_name)) })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                    activeAlerts = activeAlerts,
                    onToggleMonitoring = { enabled ->
                        if (enabled && (!hasPhonePerm || !hasNotifPerm)) {
                            requestCorePermissions()
                        }
                        viewModel.setMonitoringEnabled(enabled)
                    },
                    onCreateRule = {
                        editingRule = Rule(
                            id = "rule-${UUID.randomUUID().toString().take(8)}",
                            name = "",
                            conditionGroup = ConditionGroup(children = listOf(CellularStateCondition())),
                        )
                    },
                    onEditRule = { editingRule = it },
                    onDuplicateRule = { source ->
                        val copySuffix = context.getString(R.string.rules_copy_suffix)
                        editingRule = source.copy(
                            id = "rule-${UUID.randomUUID().toString().take(8)}",
                            name = "${source.name} ($copySuffix)",
                        )
                    },
                    onDeleteRule = { viewModel.deleteRule(it) },
                    onToggleRule = { id, enabled -> viewModel.toggleRuleEnabled(id, enabled) },
                    onTestRule = { viewModel.testRule(it) },
                    onStopAlert = { viewModel.stopAlert(it) },
                    onStopAllAlerts = { viewModel.stopAllAlerts() },
                    onAddTemplate = { viewModel.addTemplate(it) },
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
                    onRequestCorePermissions = ::requestCorePermissions,
                    onRequestBluetoothPermission = ::requestBluetoothPermission,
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

    if (!settings.onboardingCompleted) {
        OnboardingDialog(
            hasCorePermissions = hasPhonePerm && hasNotifPerm,
            onRequestCorePermissions = ::requestCorePermissions,
            onAddStarterTemplate = { viewModel.addTemplate(it) },
            onComplete = { viewModel.completeOnboarding() },
        )
    }
}
