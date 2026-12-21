package io.github.mostafatarek00.alertflow

import android.app.Application
import io.github.mostafatarek00.alertflow.data.AppSettingsRepository
import io.github.mostafatarek00.alertflow.data.EventLogRepository
import io.github.mostafatarek00.alertflow.data.RuleRepository
import io.github.mostafatarek00.alertflow.service.AlertCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AlertFlowApp : Application() {

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settingsRepository: AppSettingsRepository
        private set
    lateinit var ruleRepository: RuleRepository
        private set
    lateinit var eventLogRepository: EventLogRepository
        private set
    lateinit var coordinator: AlertCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = AppSettingsRepository(this)
        ruleRepository = RuleRepository(this)
        eventLogRepository = EventLogRepository(this)
        coordinator = AlertCoordinator(
            context = this,
            scope = appScope,
            settingsRepository = settingsRepository,
            ruleRepository = ruleRepository,
            eventLogRepository = eventLogRepository,
        )
        coordinator.initialize()
    }
}
