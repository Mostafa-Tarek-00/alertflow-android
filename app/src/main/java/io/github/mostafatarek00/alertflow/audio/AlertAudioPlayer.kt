package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import io.github.mostafatarek00.alertflow.domain.model.InCallAudioBehavior
import io.github.mostafatarek00.alertflow.domain.model.PlaybackMode
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

/**
 * Token-guarded, mutex-serialized alert audio player with:
 * - Max ring duration timeout (prevents endless battery drain if phone is unattended)
 * - Optional gradual crescendo volume ramp (0..30s)
 * - Optional force-speaker routing with clean restore
 * - Safe volume override + crash-recoverable restore
 * - Fallback to a phone tone when the chosen sound is missing
 * - Silence during phone calls, with the alert ringing once the call is over
 * - CPU wake lock for the whole alarm, including the pauses between repeats
 */
class AlertAudioPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val volumeRestoreGuard: VolumeRestoreGuard,
    private val vibrationController: VibrationController,
    private val callGate: CallGate,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val soundResolver = AlertSoundResolver(context)
    private val wakeLock = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AlertFlow:ringing")
        .apply { setReferenceCounted(false) }
    private val lifecycleMutex = Mutex()
    private val playerLock = Any()
    private val tokenGenerator = AtomicLong(0L)
    private val activeToken = AtomicLong(0L)

    private var playbackJob: Job? = null
    private var crescendoJob: Job? = null
    private var currentPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var currentGain: Float = 1.0f
    private var didOverrideSpeaker: Boolean = false
    private var previousLegacySpeakerphone: Boolean? = null

    private val _playingRuleId = MutableStateFlow<String?>(null)
    val playingRuleId: StateFlow<String?> = _playingRuleId.asStateFlow()

    /**
     * @param onSoundProblem called once when the chosen sound cannot be played and another one is
     * used instead.
     */
    fun startPlayback(
        ruleId: String,
        config: SoundConfig,
        onSoundProblem: () -> Unit = {},
        onCompleted: () -> Unit = {},
    ) {
        scope.launch {
            lifecycleMutex.withLock {
                stopLocked()
                val myToken = tokenGenerator.incrementAndGet()
                activeToken.set(myToken)

                if (config.playbackMode == PlaybackMode.SILENT) {
                    // There is no sound to catch up on, so a call only decides about the vibration.
                    if (!callGate.isCallActive || config.inCallBehavior != InCallAudioBehavior.MUTE_AUDIO) {
                        vibrationController.start(config.vibration, repeat = false)
                    }
                    activeToken.compareAndSet(myToken, 0L)
                    onCompleted()
                    return@withLock
                }

                _playingRuleId.value = ruleId
                val problemReported = AtomicBoolean(false)
                val session = RingSession(
                    token = myToken,
                    config = config,
                    sounds = soundResolver.candidates(config).toMutableList(),
                    onSoundProblem = { if (problemReported.compareAndSet(false, true)) onSoundProblem() },
                )

                playbackJob = scope.launch(Dispatchers.IO) {
                    try {
                        if (config.inCallBehavior == InCallAudioBehavior.ALLOW_PLAYBACK) {
                            ring(session)
                        } else {
                            callGate.ringOutsideCalls(
                                onHold = { holdForCall(session) },
                                onCallEnded = { whileActive(session) { keepCpuAwake() } },
                                ring = { ring(session) },
                            )
                        }
                    } catch (_: CancellationException) {
                        // Expected on user stop / linked restore cancel
                    } finally {
                        withContext(Dispatchers.Main.immediate) {
                            lifecycleMutex.withLock {
                                if (activeToken.get() == myToken) {
                                    activeToken.set(0L)
                                    playbackJob = null
                                    cleanupResources()
                                    _playingRuleId.value = null
                                    onCompleted()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** One alert's ringing. What is left of it survives being interrupted by a phone call. */
    private class RingSession(
        val token: Long,
        val config: SoundConfig,
        val sounds: MutableList<Uri>,
        val onSoundProblem: () -> Unit,
    ) {
        val loops = config.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED
        val pauseMs = config.pauseBetweenPlaysSec.coerceIn(0, 30) * 1000L
        var playsLeft = if (config.playbackMode == PlaybackMode.REPEAT_N_TIMES) config.repeatCount.coerceIn(1, 20) else 1

        /** Ringing time left before the alert gives up, or null for no limit. */
        var remainingMs: Long? = config.maxRingDurationSec.coerceIn(0, 3600)
            .takeIf { loops && it > 0 }
            ?.let { it * 1000L }
    }

    private suspend fun ring(session: RingSession) {
        startEffects(session)
        val limitMs = session.remainingMs
        if (limitMs == null) {
            playRepeats(session)
            return
        }
        val startedAtMs = SystemClock.elapsedRealtime()
        try {
            withTimeoutOrNull(limitMs) { playRepeats(session) }
        } finally {
            session.remainingMs = limitMs - (SystemClock.elapsedRealtime() - startedAtMs)
        }
    }

    private suspend fun playRepeats(session: RingSession) {
        val attributes = buildAudioAttributes(effectiveStream(session.config))
        while (activeToken.get() == session.token && (session.loops || session.playsLeft > 0)) {
            keepCpuAwake()
            val played = playNextSound(session, attributes, loopNatively = session.loops && session.pauseMs == 0L)
            if (session.loops) {
                // With nothing left to play, only the vibration goes on.
                delay(if (played) session.pauseMs else maxOf(session.pauseMs, NOTHING_TO_PLAY_DELAY_MS))
            } else {
                session.playsLeft -= 1
                if (session.playsLeft > 0) delay(session.pauseMs)
            }
        }
    }

    /** Everything around the sound itself: volume, routing, focus, vibration, and the volume ramp. */
    private suspend fun startEffects(session: RingSession) = whileActive(session) {
        val config = session.config
        val stream = effectiveStream(config)
        keepCpuAwake()
        config.overrideVolumePercent?.let { volumeRestoreGuard.applyOverride(stream, it) }
        if (config.forceSpeakerOutput) enableSpeakerRouting()
        requestFocus(buildAudioAttributes(stream))
        vibrationController.start(pattern = config.vibration, repeat = session.loops)

        val crescendoSec = config.crescendoSec.coerceIn(0, 30)
        currentGain = if (crescendoSec > 0) CRESCENDO_START_GAIN else 1.0f
        if (crescendoSec > 0) crescendoJob = launchCrescendo(session.token, crescendoSec)
    }

    /** Gives the volume, the speaker, and audio focus back to the call. */
    private suspend fun holdForCall(session: RingSession) = whileActive(session) {
        cleanupResources()
        if (session.config.inCallBehavior == InCallAudioBehavior.VIBRATE_ONLY) {
            vibrationController.start(session.config.vibration, repeat = false)
        }
    }

    /** Serializes changes to shared audio state with [startPlayback] and [stop]. */
    private suspend fun whileActive(session: RingSession, change: suspend () -> Unit) {
        withContext(Dispatchers.Main.immediate) {
            lifecycleMutex.withLock {
                if (activeToken.get() == session.token) change()
            }
        }
    }

    fun stop(ruleId: String? = null) {
        scope.launch {
            lifecycleMutex.withLock {
                if (ruleId == null || _playingRuleId.value == ruleId) {
                    stopLocked()
                }
            }
        }
    }

    private fun launchCrescendo(token: Long, durationSec: Int): Job = scope.launch(Dispatchers.Default) {
        val steps = (durationSec * 4).coerceAtLeast(1)
        val stepDelayMs = (durationSec * 1000L) / steps
        for (i in 1..steps) {
            delay(stepDelayMs)
            if (activeToken.get() != token) break
            val progress = i.toFloat() / steps.toFloat()
            val gain = (CRESCENDO_START_GAIN + (1.0f - CRESCENDO_START_GAIN) * progress).coerceIn(0.1f, 1.0f)
            synchronized(playerLock) {
                currentGain = gain
                runCatching { currentPlayer?.setVolume(gain, gain) }
            }
        }
    }

    private suspend fun stopLocked() {
        activeToken.set(0L)
        val jobToCancel = playbackJob
        playbackJob = null
        releasePlayer()
        jobToCancel?.cancel()
        cleanupResources()
        _playingRuleId.value = null
    }

    private suspend fun cleanupResources() {
        crescendoJob?.cancel()
        crescendoJob = null
        releasePlayer()
        vibrationController.stop()
        restoreSpeakerRouting()
        abandonFocus()
        volumeRestoreGuard.restoreIfOverridden()
        currentGain = 1.0f
        if (wakeLock.isHeld) runCatching { wakeLock.release() }
    }

    /** Without this the phone can fall asleep in the pause between two rings and never ring again. */
    private fun keepCpuAwake() {
        runCatching { wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS) }
    }

    /**
     * Plays the first sound that works and drops the broken ones, so that a missing file is not
     * retried on every repeat. Returns false once nothing is playable.
     */
    private suspend fun playNextSound(
        session: RingSession,
        attributes: AudioAttributes,
        loopNatively: Boolean,
    ): Boolean {
        while (session.sounds.isNotEmpty()) {
            if (playOneCycle(session.sounds.first(), attributes, loopNatively)) return true
            // Stopping releases the player mid-play, which is not a broken sound.
            if (activeToken.get() != session.token) return false
            session.sounds.removeAt(0)
            session.onSoundProblem()
        }
        return false
    }

    private suspend fun playOneCycle(uri: Uri, attributes: AudioAttributes, loopNatively: Boolean): Boolean {
        val player = MediaPlayer()
        synchronized(playerLock) { currentPlayer = player }
        return try {
            val prepared = withTimeoutOrNull(PREPARE_TIMEOUT_MS) { prepare(player, uri, attributes) }
            prepared == true && playToEnd(player, loopNatively)
        } finally {
            synchronized(playerLock) {
                if (currentPlayer === player) currentPlayer = null
            }
            releaseQuietly(player)
        }
    }

    private suspend fun prepare(player: MediaPlayer, uri: Uri, attributes: AudioAttributes): Boolean =
        suspendCancellableCoroutine { cont ->
            player.setOnPreparedListener { if (cont.isActive) cont.resume(true) }
            player.setOnErrorListener { _, _, _ ->
                if (cont.isActive) cont.resume(false)
                true
            }
            runCatching {
                player.setAudioAttributes(attributes)
                player.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                player.setDataSource(context, uri)
                player.prepareAsync()
            }.onFailure { if (cont.isActive) cont.resume(false) }
        }

    private suspend fun playToEnd(player: MediaPlayer, loopNatively: Boolean): Boolean =
        suspendCancellableCoroutine { cont ->
            player.setOnCompletionListener { if (!loopNatively && cont.isActive) cont.resume(true) }
            player.setOnErrorListener { _, _, _ ->
                if (cont.isActive) cont.resume(false)
                true
            }
            runCatching {
                player.isLooping = loopNatively
                synchronized(playerLock) { player.setVolume(currentGain, currentGain) }
                player.start()
            }.onFailure { if (cont.isActive) cont.resume(false) }
        }

    private fun releasePlayer() {
        val player = synchronized(playerLock) {
            val p = currentPlayer
            currentPlayer = null
            p
        } ?: return
        releaseQuietly(player)
    }

    private fun releaseQuietly(player: MediaPlayer) {
        runCatching { if (player.isPlaying) player.stop() }
        runCatching { player.release() }
    }

    private fun enableSpeakerRouting() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val speaker = runCatching {
                audioManager.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            }.getOrNull()
            if (speaker != null) {
                val applied = runCatching { audioManager.setCommunicationDevice(speaker) }.getOrDefault(false)
                if (applied) didOverrideSpeaker = true
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                previousLegacySpeakerphone = audioManager.isSpeakerphoneOn
                audioManager.isSpeakerphoneOn = true
                didOverrideSpeaker = true
            }
        }
    }

    private fun restoreSpeakerRouting() {
        if (!didOverrideSpeaker) return
        didOverrideSpeaker = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        } else {
            val prev = previousLegacySpeakerphone
            previousLegacySpeakerphone = null
            if (prev != null) {
                @Suppress("DEPRECATION")
                runCatching { audioManager.isSpeakerphoneOn = prev }
            }
        }
    }

    private fun requestFocus(attributes: AudioAttributes) {
        abandonFocus()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setAcceptsDelayedFocusGain(false)
            .build()
        focusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonFocus() {
        val req = focusRequest ?: return
        focusRequest = null
        runCatching { audioManager.abandonAudioFocusRequest(req) }
    }

    companion object {
        private const val CRESCENDO_START_GAIN = 0.15f
        private const val PREPARE_TIMEOUT_MS = 8_000L
        private const val NOTHING_TO_PLAY_DELAY_MS = 1_000L

        /** Renewed before every repeat, so it only matters if playback hangs. */
        private const val WAKE_LOCK_TIMEOUT_MS = 10 * 60_000L

        fun effectiveStream(config: SoundConfig): AlertAudioStream =
            if (config.bypassSilentAndDnd) AlertAudioStream.ALARM else config.audioStream

        fun buildAudioAttributes(stream: AlertAudioStream): AudioAttributes {
            val usage = when (stream) {
                AlertAudioStream.ALARM -> AudioAttributes.USAGE_ALARM
                AlertAudioStream.RINGTONE -> AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                AlertAudioStream.MEDIA -> AudioAttributes.USAGE_MEDIA
            }
            return AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }
    }
}
