package io.github.mostafatarek00.alertflow.service

import android.content.Context
import io.github.mostafatarek00.alertflow.audio.AlertAudioPlayer
import io.github.mostafatarek00.alertflow.audio.VibrationController
import io.github.mostafatarek00.alertflow.audio.VolumeRestoreGuard
import io.github.mostafatarek00.alertflow.data.AppSettingsRepository
import io.github.mostafatarek00.alertflow.data.EventLogRepository
import io.github.mostafatarek00.alertflow.data.RuleRepository
import io.github.mostafatarek00.alertflow.domain.engine.EngineCommand
import io.github.mostafatarek00.alertflow.domain.engine.RuleStateMachine
import io.github.mostafatarek00.alertflow.domain.engine.TemplateFormatter
import io.github.mostafatarek00.alertflow.domain.model.AlertEvent
import io.github.mostafatarek00.alertflow.domain.model.AlertEventKind
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRuntimeState
import io.github.mostafatarek00.alertflow.monitor.DeviceStateAggregator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ActiveAlertInfo(
    val ruleId: String,
    val ruleName: String,
    val title: String,
    val body: String,
    val notificationId: Int,
    val triggeredAtMs: Long,
    val isTest: Boolean = false,
)

/**
 * Central orchestrator wiring reactive device snapshots, the pure [RuleStateMachine],
 * [AlertAudioPlayer], [AlertNotificationManager], and repositories.
 */
class AlertCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    val settingsRepository: AppSettingsRepository,
    val ruleRepository: RuleRepository,
    val eventLogRepository: EventLogRepository,
) {
    val stateAggregator = DeviceStateAggregator(context, scope)
    val volumeRestoreGuard = VolumeRestoreGuard(context, settingsRepository)
    val vibrationController = VibrationController(context)
    val audioPlayer = AlertAudioPlayer(context, scope, volumeRestoreGuard, vibrationController)
    val notificationManager = AlertNotificationManager(context, scope)

    private val stateMachine = RuleStateMachine()
    private val evalMutex = Mutex()

    private var runtimeStates: Map<String, RuleRuntimeState> = emptyMap()
    private var previousSnapshot: DeviceSnapshot? = null
    private var evaluationJob: Job? = null
    private var wakeupJob: Job? = null
    private var settingsJob: Job? = null
    private var testNotifCounter = 950_000

    private val _isMonitoringActive = MutableStateFlow(false)
    val isMonitoringActive: StateFlow<Boolean> = _isMonitoringActive.asStateFlow()

    private val _activeAlerts = MutableStateFlow<Map<String, ActiveAlertInfo>>(emptyMap())
    val activeAlerts: StateFlow<Map<String, ActiveAlertInfo>> = _activeAlerts.asStateFlow()

    val deviceSnapshot: StateFlow<DeviceSnapshot> = stateAggregator.snapshot

    fun initialize() {
        notificationManager.ensureChannels()
        scope.launch {
            volumeRestoreGuard.restorePendingAfterCrash()
            ruleRepository.load()
            eventLogRepository.load()
        }
        stateAggregator.start()
        settingsJob?.cancel()
        settingsJob = scope.launch {
            settingsRepository.settings.collect { settings ->
                stateAggregator.setEnhancedImsEnabled(settings.enhancedImsEnabled)
            }
        }
    }

    fun startRuleEvaluation() {
        if (_isMonitoringActive.value) return
        _isMonitoringActive.value = true
        stateAggregator.start()

        evaluationJob?.cancel()
        evaluationJob = scope.launch {
            combine(
                ruleRepository.rules,
                stateAggregator.snapshot,
            ) { rules, snapshot -> rules to snapshot }
                .collect { (rules, snapshot) ->
                    runEvaluationStep(rules, snapshot)
                }
        }
    }

    fun stopRuleEvaluation() {
        _isMonitoringActive.value = false
        evaluationJob?.cancel()
        evaluationJob = null
        wakeupJob?.cancel()
        wakeupJob = null
        stopAllActiveAlerts()
        runtimeStates = emptyMap()
        previousSnapshot = null
    }

    fun testRule(rule: Rule) {
        scope.launch {
            val snapshot = stateAggregator.snapshot.value
            val formatted = TemplateFormatter.format(rule, snapshot)
            val testRuleId = "test-${rule.id}"
            val notifId = ++testNotifCounter
            if (rule.notification.enabled) {
                notificationManager.postRuleAlert(
                    rule = rule.copy(id = testRuleId),
                    title = formatted.title,
                    body = formatted.body,
                    notificationId = notifId,
                )
            }
            _activeAlerts.value = _activeAlerts.value + (
                testRuleId to ActiveAlertInfo(
                    ruleId = testRuleId,
                    ruleName = rule.name,
                    title = formatted.title,
                    body = formatted.body,
                    notificationId = notifId,
                    triggeredAtMs = System.currentTimeMillis(),
                    isTest = true,
                )
                )
            audioPlayer.startPlayback(testRuleId, rule.sound) {
                // Keep notification until stopped/auto-dismissed; clear active test badge if silent/finished
            }
        }
    }

    fun stopAlertByUser(ruleId: String, notificationId: Int? = null) {
        scope.launch {
            evalMutex.withLock {
                val active = _activeAlerts.value[ruleId]
                val targetNotifId = notificationId ?: active?.notificationId

                if (active?.isTest == true || ruleId.startsWith("test-")) {
                    audioPlayer.stop(ruleId)
                    targetNotifId?.let { notificationManager.cancelNotification(it) }
                    _activeAlerts.value = _activeAlerts.value - ruleId
                    return@withLock
                }

                val ruleName = ruleRepository.rules.value.firstOrNull { it.id == ruleId }?.name ?: ruleId
                val step = stateMachine.onUserStop(
                    ruleId = ruleId,
                    ruleName = ruleName,
                    currentStates = runtimeStates,
                    nowMs = System.currentTimeMillis(),
                )
                runtimeStates = step.runtimeStates
                executeCommands(step.commands)

                // Guarantee cleanup even if runtime state was already cleared
                audioPlayer.stop(ruleId)
                targetNotifId?.let { notificationManager.cancelNotification(it) }
                _activeAlerts.value = _activeAlerts.value - ruleId
            }
        }
    }

    fun stopAllActiveAlerts() {
        scope.launch {
            val currentIds = _activeAlerts.value.keys.toList()
            for (id in currentIds) {
                stopAlertByUser(id)
            }
            audioPlayer.stop(null)
        }
    }

    private suspend fun runEvaluationStep(rules: List<Rule>, snapshot: DeviceSnapshot) {
        if (!_isMonitoringActive.value) return
        evalMutex.withLock {
            val nowMs = System.currentTimeMillis()
            val step = stateMachine.evaluate(
                rules = rules,
                currentStates = runtimeStates,
                previousSnapshot = previousSnapshot,
                snapshot = snapshot,
                nowMs = nowMs,
            )
            runtimeStates = step.runtimeStates
            previousSnapshot = snapshot

            executeCommands(step.commands)
            scheduleNextWakeup(step.nextWakeupAtMs, nowMs)
        }
    }

    private suspend fun executeCommands(commands: List<EngineCommand>) {
        for (cmd in commands) {
            when (cmd) {
                is EngineCommand.TriggerRule -> {
                    if (cmd.rule.notification.enabled) {
                        notificationManager.postRuleAlert(
                            rule = cmd.rule,
                            title = cmd.title,
                            body = cmd.body,
                            notificationId = cmd.notificationId,
                            previousNotificationId = cmd.previousNotificationId,
                        )
                    }
                    _activeAlerts.value = _activeAlerts.value + (
                        cmd.rule.id to ActiveAlertInfo(
                            ruleId = cmd.rule.id,
                            ruleName = cmd.rule.name,
                            title = cmd.title,
                            body = cmd.body,
                            notificationId = cmd.notificationId,
                            triggeredAtMs = System.currentTimeMillis(),
                        )
                        )
                    // Wi-Fi reconnect re-notify refreshes the notification without restarting an already-running alarm loop.
                    if (!cmd.isWifiRenotify) {
                        audioPlayer.startPlayback(cmd.rule.id, cmd.rule.sound)
                    }
                }

                is EngineCommand.CancelRuleAlert -> {
                    audioPlayer.stop(cmd.ruleId)
                    cmd.notificationId?.let { notificationManager.cancelNotification(it) }
                    _activeAlerts.value[cmd.ruleId]?.notificationId?.let {
                        notificationManager.cancelNotification(it)
                    }
                    _activeAlerts.value = _activeAlerts.value - cmd.ruleId
                }

                is EngineCommand.RecordEvent -> {
                    val resolvedName = ruleRepository.rules.value
                        .firstOrNull { it.id == cmd.event.ruleId }?.name
                        ?: cmd.event.ruleName
                    eventLogRepository.append(cmd.event.copy(ruleName = resolvedName))
                }
            }
        }
    }

    private fun scheduleNextWakeup(nextWakeupAtMs: Long?, nowMs: Long) {
        wakeupJob?.cancel()
        if (nextWakeupAtMs == null || !_isMonitoringActive.value) return
        val delayMs = (nextWakeupAtMs - nowMs).coerceAtLeast(100L)
        wakeupJob = scope.launch {
            delay(delayMs)
            if (_isMonitoringActive.value) {
                runEvaluationStep(
                    rules = ruleRepository.rules.value,
                    snapshot = stateAggregator.snapshot.value,
                )
            }
        }
    }
}
