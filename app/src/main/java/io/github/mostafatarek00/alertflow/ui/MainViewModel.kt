package io.github.mostafatarek00.alertflow.ui

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.mostafatarek00.alertflow.AlertFlowApp
import io.github.mostafatarek00.alertflow.data.AppSettings
import io.github.mostafatarek00.alertflow.domain.model.AlertEvent
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.plugin.RuleTemplate
import io.github.mostafatarek00.alertflow.monitor.ShizukuStatus
import io.github.mostafatarek00.alertflow.service.ActiveAlertInfo
import io.github.mostafatarek00.alertflow.service.MonitoringService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app: AlertFlowApp = application as AlertFlowApp
    private val coordinator = app.coordinator

    val rules: StateFlow<List<Rule>> = app.ruleRepository.rules
    val deviceSnapshot: StateFlow<DeviceSnapshot> = coordinator.deviceSnapshot
    val activeAlerts: StateFlow<Map<String, ActiveAlertInfo>> = coordinator.activeAlerts
    val isMonitoringActive: StateFlow<Boolean> = coordinator.isMonitoringActive
    val events: StateFlow<List<AlertEvent>> = app.eventLogRepository.events

    val settings: StateFlow<AppSettings> = app.settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings(),
    )

    private val _shizukuStatus = MutableStateFlow(coordinator.stateAggregator.shizukuImsProbe.status())
    val shizukuStatus: StateFlow<ShizukuStatus> = _shizukuStatus.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            app.settingsRepository.setMonitoringEnabled(enabled)
            if (enabled) {
                val started = MonitoringService.start(app)
                if (!started) {
                    showMessage("Unable to start background service. Check battery/notification settings.")
                }
            } else {
                MonitoringService.stop(app)
            }
        }
    }

    fun upsertRule(rule: Rule) {
        viewModelScope.launch {
            app.ruleRepository.upsert(rule)
        }
    }

    fun deleteRule(ruleId: String) {
        viewModelScope.launch {
            coordinator.stopAlertByUser(ruleId)
            app.ruleRepository.delete(ruleId)
        }
    }

    fun toggleRuleEnabled(ruleId: String, enabled: Boolean) {
        viewModelScope.launch {
            app.ruleRepository.setEnabled(ruleId, enabled)
        }
    }

    fun addTemplate(template: RuleTemplate) {
        viewModelScope.launch {
            app.ruleRepository.addTemplate(template)
        }
    }

    fun testRule(rule: Rule) {
        coordinator.testRule(rule)
    }

    fun stopAlert(ruleId: String) {
        coordinator.stopAlertByUser(ruleId)
    }

    fun stopAllAlerts() {
        coordinator.stopAllActiveAlerts()
    }

    fun refreshDiagnostics() {
        _shizukuStatus.value = coordinator.stateAggregator.shizukuImsProbe.status()
        coordinator.stateAggregator.refreshNow()
    }

    fun setEnhancedImsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            app.settingsRepository.setEnhancedImsEnabled(enabled)
            refreshDiagnostics()
        }
    }

    fun requestShizukuPermission() {
        coordinator.stateAggregator.shizukuImsProbe.requestPermission()
        _shizukuStatus.value = coordinator.stateAggregator.shizukuImsProbe.status()
    }

    fun setLanguageTag(tag: String) {
        viewModelScope.launch {
            app.settingsRepository.setLanguageTag(tag)
            val locales = if (tag.isBlank()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(tag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun exportRulesJson(): String = app.ruleRepository.exportJson()

    fun importRulesJson(rawJson: String, replaceExisting: Boolean, onDone: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val res = runCatching { app.ruleRepository.importRules(rawJson, replaceExisting) }
            onDone(res)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            app.eventLogRepository.clear()
        }
    }

    fun canUseFullScreenIntent(): Boolean = coordinator.notificationManager.canUseFullScreenIntent()
}
