package io.github.mostafatarek00.alertflow.monitor

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import io.github.mostafatarek00.alertflow.BuildConfig
import io.github.mostafatarek00.alertflow.domain.engine.ParsedImsSlotState
import io.github.mostafatarek00.alertflow.domain.engine.ShizukuImsParser
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY,
}

/**
 * Optional Tier 2 IMS probe powered by Shizuku (`dumpsys ims` via UserService).
 * Tracks Shizuku binder & permission events reactively and falls back transparently
 * to [StandardImsProbe] whenever Shizuku is unavailable or denied.
 */
class ShizukuImsProbe(
    private val fallback: StandardImsProbe,
) : ImsProbe {

    private val mutex = Mutex()
    @Volatile
    private var remoteService: IImsDumpService? = null
    @Volatile
    private var isBound = false
    @Volatile
    private var listenersRegistered = false
    private var cachedSlots: Map<Int, ParsedImsSlotState> = emptyMap()
    private var lastFetchMs: Long = 0L
    private var onStateUpdated: (() -> Unit)? = null

    private val _statusFlow = MutableStateFlow(computeStatus())
    val statusFlow: StateFlow<ShizukuStatus> = _statusFlow.asStateFlow()

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, ImsDumpUserService::class.java.name),
    )
        .daemon(false)
        .processNameSuffix("ims_probe")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            remoteService = IImsDumpService.Stub.asInterface(service)
            isBound = remoteService != null
            lastFetchMs = 0L
            onStateUpdated?.invoke()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remoteService = null
            isBound = false
            onStateUpdated?.invoke()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
        onStateUpdated?.invoke()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        remoteService = null
        isBound = false
        refreshStatus()
        onStateUpdated?.invoke()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            refreshStatus()
            if (_statusFlow.value == ShizukuStatus.READY) {
                ensureBound()
            }
            onStateUpdated?.invoke()
        }
    }

    fun registerListeners(onChanged: () -> Unit) {
        onStateUpdated = onChanged
        if (listenersRegistered) return
        listenersRegistered = true
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshStatus()
    }

    fun unregisterListeners() {
        onStateUpdated = null
        if (!listenersRegistered) return
        listenersRegistered = false
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
    }

    fun status(): ShizukuStatus = refreshStatus()

    private fun refreshStatus(): ShizukuStatus {
        val current = computeStatus()
        _statusFlow.value = current
        return current
    }

    private fun computeStatus(): ShizukuStatus {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return ShizukuStatus.NOT_RUNNING
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.PERMISSION_REQUIRED
    }

    fun requestPermission(requestCode: Int = REQUEST_CODE_SHIZUKU) {
        if (refreshStatus() == ShizukuStatus.PERMISSION_REQUIRED) {
            runCatching { Shizuku.requestPermission(requestCode) }
        }
    }

    fun ensureBound() {
        if (refreshStatus() != ShizukuStatus.READY || isBound) return
        runCatching { Shizuku.bindUserService(userServiceArgs, connection) }
    }

    fun unbind() {
        if (!isBound) return
        runCatching { Shizuku.unbindUserService(userServiceArgs, connection, true) }
        remoteService = null
        isBound = false
    }

    override suspend fun probe(input: ImsProbeInput): ImsSlotReading {
        val standard = fallback.probe(input)
        if (refreshStatus() != ShizukuStatus.READY) return standard

        ensureBound()
        val parsed = fetchCachedSlots()[input.slotIndex] ?: return standard

        val volte = if (parsed.volte.state != CapabilityState.UNKNOWN) parsed.volte else standard.volte
        val vowifi = if (parsed.vowifi.state != CapabilityState.UNKNOWN) parsed.vowifi else standard.vowifi
        val summary = "${parsed.summary} | ${standard.registrationSummary}"
        return ImsSlotReading(volte = volte, vowifi = vowifi, registrationSummary = summary)
    }

    private suspend fun fetchCachedSlots(): Map<Int, ParsedImsSlotState> = mutex.withLock {
        val now = System.currentTimeMillis()
        if ((now - lastFetchMs) < CACHE_TTL_MS && cachedSlots.isNotEmpty()) {
            return cachedSlots
        }
        val service = remoteService ?: return emptyMap()
        val rawDump = withContext(Dispatchers.IO) {
            runCatching { service.dumpImsAndTelephony() }.getOrDefault("")
        }
        if (rawDump.isNotBlank()) {
            cachedSlots = ShizukuImsParser.parseBySlot(rawDump)
            lastFetchMs = now
        }
        return cachedSlots
    }

    companion object {
        const val REQUEST_CODE_SHIZUKU = 4102
        private const val CACHE_TTL_MS = 3_000L
    }
}
