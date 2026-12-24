package io.github.mostafatarek00.alertflow.service

import android.content.Context
import android.os.SystemClock
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.audio.AlertAudioPlayer
import io.github.mostafatarek00.alertflow.audio.CallGate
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
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.domain.model.RuleRuntimeState
import io.github.mostafatarek00.alertflow.monitor.DeviceStateAggregator
import io.github.mostafatarek00.alertflow.monitor.ShizukuStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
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
    val audioPlayer = AlertAudioPlayer(
        context = context,
        scope = scope,
        volumeRestoreGuard = volumeRestoreGuard,
        vibrationController = vibrationController,
        callGate = CallGate(stateAggregator.isPhoneCallActive),
    )
    val notificationManager = AlertNotificationManager(context, scope)

    private val stateMachine = RuleStateMachine()
    private val wakeups = EvaluationWakeups(context)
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

    /** The alert or test that is making sound right now. */
    val playingRuleId: StateFlow<String?> = audioPlayer.playingRuleId

    private val _rulePhases = MutableStateFlow<Map<String, RuleLifecyclePhase>>(emptyMap())
    val rulePhases: StateFlow<Map<String, RuleLifecyclePhase>> = _rulePhases.asStateFlow()

    val deviceSnapshot: StateFlow<DeviceSnapshot> = stateAggregator.snapshot
    val shizukuStatus: StateFlow<ShizukuStatus> = stateAggregator.shizukuStatus

    fun initialize() {
        notificationManager.ensureChannels()
        stateAggregator.start()
        scope.launch {
            volumeRestoreGuard.restorePendingAfterCrash()
            ruleRepository.ensureLoaded()
            eventLogRepository.load()

            // Restore background monitoring service if it was enabled before a cold start/OEM kill.
            val current = settingsRepository.currentSettings()
            if (current.monitoringEnabled && !_isMonitoringActive.value) {
                MonitoringService.start(context)
            }
        }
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
        AlertFlowTileService.requestRefresh(context)
        stateAggregator.start()

        evaluationJob?.cancel()
        evaluationJob = scope.launch {
            ruleRepository.ensureLoaded()
            combine(
                ruleRepository.rules,
                stateAggregator.snapshot.filter { it.timestampMs > 0L },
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
        wakeups.cancel()
        stopAllActiveAlerts()
        runtimeStates = emptyMap()
        _rulePhases.value = emptyMap()
        previousSnapshot = null
        AlertFlowTileService.requestRefresh(context)
    }

    fun testRule(rule: Rule) {
        scope.launch {
            val snapshot = stateAggregator.snapshot.value
            val formatted = TemplateFormatter.format(rule, snapshot)
            val testRuleId = "test-${rule.id}"
            val notifId = ++testNotifCounter
            _activeAlerts.value[testRuleId]?.let { notificationManager.cancelNotification(it.notificationId) }
            if (rule.notification.enabled) {
                notificationManager.postRuleAlert(
                    rule = rule.copy(id = testRuleId),
                    title = formatted.title,
                    body = formatted.body,
                    notificationId = notifId,
                    onAutoDismissed = { clearActiveAlertIfMatches(testRuleId, notifId) },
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
            audioPlayer.startPlayback(
                ruleId = testRuleId,
                config = rule.sound,
                onSoundProblem = { recordSoundProblem(rule) },
            ) {
                if (!rule.notification.enabled) {
                    clearActiveAlertIfMatches(testRuleId, notifId)
                }
            }
        }
    }

    fun stopAlertByUser(ruleId: String, notificationId: Int? = null) {
        scope.launch {
            evalMutex.withLock {
                stopSingleAlertLocked(ruleId, notificationId)
            }
        }
    }

    fun stopAllActiveAlerts() {
        scope.launch {
            evalMutex.withLock {
                val ids = _activeAlerts.value.keys.toList()
                for (id in ids) {
                    stopSingleAlertLocked(id, null)
                }
                audioPlayer.stop(null)
            }
        }
    }

    private suspend fun stopSingleAlertLocked(ruleId: String, notificationId: Int?) {
        val active = _activeAlerts.value[ruleId]
        val targetNotifId = notificationId ?: active?.notificationId

        if (active?.isTest == true || ruleId.startsWith("test-")) {
            audioPlayer.stop(ruleId)
            targetNotifId?.let { notificationManager.cancelNotification(it) }
            _activeAlerts.value = _activeAlerts.value - ruleId
            return
        }

        val ruleName = ruleRepository.rules.value.firstOrNull { it.id == ruleId }?.name ?: ruleId
        val step = stateMachine.onUserStop(
            ruleId = ruleId,
            ruleName = ruleName,
            currentStates = runtimeStates,
            nowMs = System.currentTimeMillis(),
        )
        runtimeStates = step.runtimeStates
        publishRulePhases()
        executeCommands(step.commands)

        audioPlayer.stop(ruleId)
        targetNotifId?.let { notificationManager.cancelNotification(it) }
        _activeAlerts.value = _activeAlerts.value - ruleId
        AlertFlowTileService.requestRefresh(context)
    }

    private fun clearActiveAlertIfMatches(ruleId: String, notificationId: Int) {
        val existing = _activeAlerts.value[ruleId] ?: return
        if (existing.notificationId == notificationId && audioPlayer.playingRuleId.value != ruleId) {
            _activeAlerts.value = _activeAlerts.value - ruleId
            AlertFlowTileService.requestRefresh(context)
        }
    }

    private fun publishRulePhases() {
        _rulePhases.value = runtimeStates.mapValues { it.value.phase }
    }

    private suspend fun runEvaluationStep(rules: List<Rule>, snapshot: DeviceSnapshot) {
        if (!_isMonitoringActive.value) return
        evalMutex.withLock {
            wakeups.holdForEvaluation()
            val nowMs = System.currentTimeMillis()
            val step = stateMachine.evaluate(
                rules = rules,
                currentStates = runtimeStates,
                previousSnapshot = previousSnapshot,
                snapshot = snapshot,
                nowMs = nowMs,
                radioSettleUntilMs = nowMs + RADIO_SETTLE_AFTER_BOOT_MS - SystemClock.elapsedRealtime(),
            )
            runtimeStates = step.runtimeStates
            publishRulePhases()
            previousSnapshot = snapshot

            executeCommands(step.commands)
            scheduleNextWakeup(step.nextWakeupAtMs, nowMs, justActed = step.commands.isNotEmpty())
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
                            onAutoDismissed = { clearActiveAlertIfMatches(cmd.rule.id, cmd.notificationId) },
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
                    // Wi-Fi reconnect re-notify and follow-up messages refresh the notification without
                    // restarting an already-running alarm loop.
                    val alreadyRinging = cmd.isFollowUp && audioPlayer.playingRuleId.value == cmd.rule.id
                    if (!cmd.isWifiRenotify && !alreadyRinging) {
                        val onSoundFinished = {
                            if (!cmd.rule.notification.enabled) {
                                clearActiveAlertIfMatches(cmd.rule.id, cmd.notificationId)
                            }
                        }
                        if (cmd.suppressAudio) {
                            onSoundFinished()
                        } else {
                            audioPlayer.startPlayback(
                                ruleId = cmd.rule.id,
                                config = cmd.rule.sound,
                                onSoundProblem = { recordSoundProblem(cmd.rule) },
                                onCompleted = onSoundFinished,
                            )
                        }
                    }
                    AlertFlowTileService.requestRefresh(context)
                }

                is EngineCommand.CancelRuleAlert -> {
                    audioPlayer.stop(cmd.ruleId)
                    cmd.notificationId?.let { notificationManager.cancelNotification(it) }
                    _activeAlerts.value[cmd.ruleId]?.notificationId?.let {
                        notificationManager.cancelNotification(it)
                    }
                    _activeAlerts.value = _activeAlerts.value - cmd.ruleId
                    AlertFlowTileService.requestRefresh(context)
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

    private fun recordSoundProblem(rule: Rule) {
        val nowMs = System.currentTimeMillis()
        scope.launch {
            eventLogRepository.append(
                AlertEvent(
                    id = "evt-$nowMs-sound",
                    timestampMs = nowMs,
                    ruleId = rule.id,
                    ruleName = rule.name,
                    kind = AlertEventKind.ERROR,
                    detail = context.getString(R.string.event_sound_problem),
                ),
            )
        }
    }

    /** The phone was woken for a timed check, such as the start of a time window. */
    fun onWakeupAlarm() {
        if (!_isMonitoringActive.value) return
        wakeups.onAlarmFired()
        scope.launch { evaluateNow() }
    }

    private suspend fun evaluateNow() {
        runEvaluationStep(
            rules = ruleRepository.rules.value,
            snapshot = stateAggregator.snapshot.value,
        )
    }

    private fun scheduleNextWakeup(nextWakeupAtMs: Long?, nowMs: Long, justActed: Boolean) {
        wakeupJob?.cancel()
        if (!_isMonitoringActive.value) return
        wakeups.schedule(nextWakeupAtMs, nowMs, keepAwake = justActed)
        if (nextWakeupAtMs == null) return
        val delayMs = (nextWakeupAtMs - nowMs).coerceAtLeast(100L)
        wakeupJob = scope.launch {
            delay(delayMs)
            evaluateNow()
        }
    }

    private companion object {
        const val RADIO_SETTLE_AFTER_BOOT_MS = 90_000L
    }
}
