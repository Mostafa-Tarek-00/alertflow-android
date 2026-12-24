package io.github.mostafatarek00.alertflow.monitor

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.ImsDetectionMode
import io.github.mostafatarek00.alertflow.domain.model.SimSnapshot
import io.github.mostafatarek00.alertflow.utils.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class TelephonyMonitor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val standardImsProbe: StandardImsProbe,
    private val shizukuImsProbe: ShizukuImsProbe,
    private val wifiConnectedProvider: () -> Boolean,
    private val airplaneModeProvider: () -> Boolean,
) {
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private val subscriptionManager =
        context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _sims = MutableStateFlow<List<SimSnapshot>>(emptyList())
    val sims: StateFlow<List<SimSnapshot>> = _sims.asStateFlow()

    private val _imsMode = MutableStateFlow(ImsDetectionMode.STANDARD_API)
    val imsMode: StateFlow<ImsDetectionMode> = _imsMode.asStateFlow()

    private val _isPhoneCallActive = MutableStateFlow(false)
    val isPhoneCallActive: StateFlow<Boolean> = _isPhoneCallActive.asStateFlow()

    private val rawStates = ConcurrentHashMap<Int, RawSimRadioState>()
    private val activeCallbacks = ConcurrentHashMap<Int, () -> Unit>()
    private val callStatesBySub = ConcurrentHashMap<Int, Int>()
    private val reprobeRequests = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @Volatile
    private var enhancedImsRequested = false
    @Volatile
    private var subscriptionsListenerRegistered = false
    private var started = false
    private var reprobeCollectorJob: Job? = null
    private var shizukuPollJob: Job? = null

    private val subscriptionsListener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
        override fun onSubscriptionsChanged() {
            refreshSubscriptions()
        }
    }

    private data class RawSimRadioState(
        val info: SubscriptionInfo,
        val serviceState: ServiceState? = null,
        val signalStrength: SignalStrength? = null,
        val displayInfo: TelephonyDisplayInfo? = null,
    )

    fun setEnhancedImsEnabled(enabled: Boolean) {
        enhancedImsRequested = enabled
        if (enabled) {
            shizukuImsProbe.ensureBound()
        } else {
            shizukuImsProbe.unbind()
        }
        updateImsModeAndPolling()
        requestReprobe()
    }

    fun start() {
        if (started) return
        started = true
        shizukuImsProbe.registerListeners {
            updateImsModeAndPolling()
            requestReprobe()
        }
        reprobeCollectorJob = scope.launch(Dispatchers.Default) {
            reprobeRequests.collectLatest {
                buildAndEmitSnapshots()
            }
        }
        refreshSubscriptions()
        updateImsModeAndPolling()
    }

    fun stop() {
        if (!started) return
        started = false
        reprobeCollectorJob?.cancel()
        reprobeCollectorJob = null
        shizukuPollJob?.cancel()
        shizukuPollJob = null
        if (subscriptionsListenerRegistered) {
            runCatching { subscriptionManager.removeOnSubscriptionsChangedListener(subscriptionsListener) }
            subscriptionsListenerRegistered = false
        }
        clearPerSubCallbacks()
        shizukuImsProbe.unbind()
        shizukuImsProbe.unregisterListeners()
    }

    fun refreshNow() {
        refreshSubscriptions()
        updateImsModeAndPolling()
        requestReprobe()
    }

    fun requestReprobe() {
        reprobeRequests.tryEmit(Unit)
    }

    private fun ensureSubscriptionsListenerRegistered() {
        if (subscriptionsListenerRegistered || !PermissionUtils.hasPhoneState(context)) return
        // Set first: the listener may be called while it is being added, and it ends up here again.
        subscriptionsListenerRegistered = true
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                subscriptionManager.addOnSubscriptionsChangedListener(
                    ContextCompat.getMainExecutor(context),
                    subscriptionsListener,
                )
            } else {
                @Suppress("DEPRECATION")
                subscriptionManager.addOnSubscriptionsChangedListener(subscriptionsListener)
            }
        }.onFailure { subscriptionsListenerRegistered = false }
    }

    @SuppressLint("MissingPermission")
    private fun refreshSubscriptions() {
        if (!PermissionUtils.hasPhoneState(context)) {
            clearPerSubCallbacks()
            rawStates.clear()
            _sims.value = emptyList()
            return
        }

        // Automatically attach the listener as soon as READ_PHONE_STATE is granted at runtime.
        ensureSubscriptionsListenerRegistered()

        val activeList = runCatching {
            subscriptionManager.activeSubscriptionInfoList.orEmpty()
        }.getOrDefault(emptyList()).sortedBy { it.simSlotIndex }

        val newSubIds = activeList.map { it.subscriptionId }.toSet()

        for (oldSubId in activeCallbacks.keys.toList()) {
            if (oldSubId !in newSubIds) {
                activeCallbacks.remove(oldSubId)?.invoke()
                rawStates.remove(oldSubId)
                callStatesBySub.remove(oldSubId)
            }
        }
        updateCallActiveState()

        for (info in activeList) {
            val subId = info.subscriptionId
            val existing = rawStates[subId]
            val subTm = telephonyManager.createForSubscriptionId(subId)
            if (existing == null) {
                val initialService = runCatching { subTm.serviceState }.getOrNull()
                val initialSignal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching { subTm.signalStrength }.getOrNull()
                } else {
                    null
                }
                rawStates[subId] = RawSimRadioState(
                    info = info,
                    serviceState = initialService,
                    signalStrength = initialSignal,
                )
                registerPerSubCallback(subId, subTm)
            } else {
                rawStates[subId] = existing.copy(info = info)
            }
        }

        updateImsModeAndPolling()
        requestReprobe()
    }

    private fun registerPerSubCallback(subId: Int, subTm: TelephonyManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            registerModernCallback(subId, subTm)
        } else {
            registerLegacyListener(subId, subTm)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun registerModernCallback(subId: Int, subTm: TelephonyManager) {
        val callback = object :
            TelephonyCallback(),
            TelephonyCallback.ServiceStateListener,
            TelephonyCallback.SignalStrengthsListener,
            TelephonyCallback.DisplayInfoListener,
            TelephonyCallback.CallStateListener {

            override fun onServiceStateChanged(serviceState: ServiceState) {
                rawStates[subId]?.let { rawStates[subId] = it.copy(serviceState = serviceState) }
                requestReprobe()
            }

            override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                rawStates[subId]?.let { rawStates[subId] = it.copy(signalStrength = signalStrength) }
                requestReprobe()
            }

            override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                rawStates[subId]?.let { rawStates[subId] = it.copy(displayInfo = telephonyDisplayInfo) }
                requestReprobe()
            }

            override fun onCallStateChanged(state: Int) {
                callStatesBySub[subId] = state
                updateCallActiveState()
            }
        }
        runCatching {
            subTm.registerTelephonyCallback(ContextCompat.getMainExecutor(context), callback)
            activeCallbacks[subId] = { runCatching { subTm.unregisterTelephonyCallback(callback) } }
        }
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyListener(subId: Int, subTm: TelephonyManager) {
        mainHandler.post {
            val listener = object : android.telephony.PhoneStateListener() {
                override fun onServiceStateChanged(serviceState: ServiceState?) {
                    rawStates[subId]?.let { rawStates[subId] = it.copy(serviceState = serviceState) }
                    requestReprobe()
                }

                override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
                    rawStates[subId]?.let { rawStates[subId] = it.copy(signalStrength = signalStrength) }
                    requestReprobe()
                }

                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    callStatesBySub[subId] = state
                    updateCallActiveState()
                }
            }
            val events = android.telephony.PhoneStateListener.LISTEN_SERVICE_STATE or
                android.telephony.PhoneStateListener.LISTEN_SIGNAL_STRENGTHS or
                android.telephony.PhoneStateListener.LISTEN_CALL_STATE
            runCatching {
                subTm.listen(listener, events)
                activeCallbacks[subId] = {
                    mainHandler.post {
                        runCatching { subTm.listen(listener, android.telephony.PhoneStateListener.LISTEN_NONE) }
                    }
                }
            }
        }
    }

    private fun updateCallActiveState() {
        val active = callStatesBySub.values.any { state ->
            state == TelephonyManager.CALL_STATE_OFFHOOK || state == TelephonyManager.CALL_STATE_RINGING
        }
        _isPhoneCallActive.value = active
    }

    private fun clearPerSubCallbacks() {
        activeCallbacks.values.forEach { unregister -> runCatching { unregister() } }
        activeCallbacks.clear()
        callStatesBySub.clear()
        _isPhoneCallActive.value = false
    }

    private fun updateImsModeAndPolling() {
        val useShizuku = enhancedImsRequested && shizukuImsProbe.status() == ShizukuStatus.READY
        _imsMode.value = if (useShizuku) ImsDetectionMode.SHIZUKU_ENHANCED else ImsDetectionMode.STANDARD_API

        // Only poll periodically when Shizuku Enhanced IMS mode is active (zero battery wakeups in Standard Mode).
        if (started && useShizuku) {
            if (shizukuPollJob?.isActive != true) {
                shizukuPollJob = scope.launch {
                    while (isActive) {
                        delay(SHIZUKU_IMS_POLL_INTERVAL_MS)
                        requestReprobe()
                    }
                }
            }
        } else {
            shizukuPollJob?.cancel()
            shizukuPollJob = null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun buildAndEmitSnapshots() {
        if (!PermissionUtils.hasPhoneState(context)) return
        val probe: ImsProbe = if (_imsMode.value == ImsDetectionMode.SHIZUKU_ENHANCED) {
            shizukuImsProbe
        } else {
            standardImsProbe
        }
        val wifiConnected = wifiConnectedProvider()
        val airplaneOn = airplaneModeProvider()

        val snapshots = rawStates.values
            .sortedBy { it.info.simSlotIndex }
            .map { raw ->
                val subId = raw.info.subscriptionId
                val subTm = telephonyManager.createForSubscriptionId(subId)
                val voiceType = runCatching { subTm.voiceNetworkType }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)
                val dataType = runCatching { subTm.dataNetworkType }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)
                val imsReading = probe.probe(
                    ImsProbeInput(
                        slotIndex = raw.info.simSlotIndex,
                        subscriptionId = subId,
                        serviceState = raw.serviceState,
                        voiceNetworkType = voiceType,
                        dataNetworkType = dataType,
                        wifiConnected = wifiConnected,
                        airplaneModeOn = airplaneOn,
                    ),
                )
                val isEsim = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) raw.info.isEmbedded else false
                val dbm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    raw.signalStrength?.cellSignalStrengths?.firstOrNull()?.dbm
                } else {
                    null
                }

                SimSnapshot(
                    subscriptionId = subId,
                    slotIndex = raw.info.simSlotIndex,
                    isEmbedded = isEsim,
                    displayName = raw.info.displayName?.toString().orEmpty(),
                    serviceState = mapServiceState(raw.serviceState),
                    signalLevel = raw.signalStrength?.level ?: -1,
                    signalDbm = dbm,
                    voiceNetworkTypeName = StandardImsProbe.networkTypeName(voiceType),
                    dataNetworkTypeName = displayDataRat(raw.displayInfo, dataType),
                    volte = imsReading.volte,
                    vowifi = imsReading.vowifi,
                    registrationSummary = imsReading.registrationSummary,
                )
            }
        _sims.value = snapshots
    }

    private fun mapServiceState(ss: ServiceState?): CellularServiceState = when (ss?.state) {
        ServiceState.STATE_IN_SERVICE -> CellularServiceState.IN_SERVICE
        ServiceState.STATE_OUT_OF_SERVICE -> CellularServiceState.OUT_OF_SERVICE
        ServiceState.STATE_EMERGENCY_ONLY -> CellularServiceState.EMERGENCY_ONLY
        ServiceState.STATE_POWER_OFF -> CellularServiceState.POWER_OFF
        else -> CellularServiceState.UNKNOWN
    }

    @Suppress("DEPRECATION")
    private fun displayDataRat(displayInfo: TelephonyDisplayInfo?, fallbackDataType: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && displayInfo != null) {
            return when (displayInfo.overrideNetworkType) {
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> "5G NSA"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "5G+"
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> "LTE+"
                else -> StandardImsProbe.networkTypeName(displayInfo.networkType)
            }
        }
        return StandardImsProbe.networkTypeName(fallbackDataType)
    }

    private companion object {
        const val SHIZUKU_IMS_POLL_INTERVAL_MS = 10_000L
    }
}
