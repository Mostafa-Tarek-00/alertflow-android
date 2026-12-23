package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import io.github.mostafatarek00.alertflow.domain.model.PlaybackMode
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.model.VibrationPattern
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

/**
 * Token-guarded, mutex-serialized alert audio player with:
 * - Max ring duration timeout (prevents endless battery drain if phone is unattended)
 * - Optional gradual crescendo volume ramp (0..30s)
 * - Optional force-speaker routing with clean restore
 * - Safe volume override + crash-recoverable restore
 */
class AlertAudioPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val volumeRestoreGuard: VolumeRestoreGuard,
    private val vibrationController: VibrationController,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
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

    fun triggerVibrateOnly(pattern: VibrationPattern) {
        if (pattern != VibrationPattern.NONE) {
            vibrationController.start(pattern, repeat = false)
        }
    }

    fun startPlayback(ruleId: String, config: SoundConfig, onCompleted: () -> Unit = {}) {
        scope.launch {
            lifecycleMutex.withLock {
                stopLocked()
                val myToken = tokenGenerator.incrementAndGet()
                activeToken.set(myToken)

                if (config.playbackMode == PlaybackMode.SILENT) {
                    if (config.vibration != VibrationPattern.NONE) {
                        vibrationController.start(config.vibration, repeat = false)
                    }
                    activeToken.compareAndSet(myToken, 0L)
                    onCompleted()
                    return@withLock
                }

                _playingRuleId.value = ruleId
                val targetStream = effectiveStream(config)
                val attributes = buildAudioAttributes(targetStream)

                config.overrideVolumePercent?.let { pct ->
                    volumeRestoreGuard.applyOverride(targetStream, pct)
                }
                if (config.forceSpeakerOutput) {
                    enableSpeakerRouting()
                }
                requestFocus(attributes)
                vibrationController.start(
                    pattern = config.vibration,
                    repeat = config.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED,
                )

                val crescendoSec = config.crescendoSec.coerceIn(0, 30)
                currentGain = if (crescendoSec > 0) CRESCENDO_START_GAIN else 1.0f
                if (crescendoSec > 0) {
                    crescendoJob = launchCrescendo(myToken, crescendoSec)
                }

                val uri = resolveSoundUri(config)
                val maxDurationMs = config.maxRingDurationSec.coerceIn(0, 3600) * 1000L
                val pauseMs = config.pauseBetweenPlaysSec.coerceIn(0, 30) * 1000L

                playbackJob = scope.launch(Dispatchers.IO) {
                    try {
                        val runPlayback: suspend () -> Unit = {
                            when (config.playbackMode) {
                                PlaybackMode.LOOP_UNTIL_STOPPED -> {
                                    while (isActive && activeToken.get() == myToken) {
                                        playOneCycle(uri, attributes, loopNatively = (pauseMs == 0L))
                                        if (pauseMs > 0L) delay(pauseMs)
                                    }
                                }
                                PlaybackMode.REPEAT_N_TIMES -> {
                                    val total = config.repeatCount.coerceIn(1, 20)
                                    for (i in 0 until total) {
                                        if (!isActive || activeToken.get() != myToken) break
                                        playOneCycle(uri, attributes, loopNatively = false)
                                        if (i < total - 1 && pauseMs > 0L) delay(pauseMs)
                                    }
                                }
                                PlaybackMode.PLAY_ONCE -> {
                                    playOneCycle(uri, attributes, loopNatively = false)
                                }
                                PlaybackMode.SILENT -> Unit
                            }
                        }

                        if (config.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED && maxDurationMs > 0L) {
                            withTimeoutOrNull(maxDurationMs) { runPlayback() }
                        } else {
                            runPlayback()
                        }
                    } catch (_: CancellationException) {
                        // Expected on user stop / linked restore cancel / max timeout
                    } finally {
                        withContext(Dispatchers.Main.immediate) {
                            lifecycleMutex.withLock {
                                if (activeToken.get() == myToken) {
                                    activeToken.set(0L)
                                    playbackJob = null
                                    crescendoJob?.cancel()
                                    crescendoJob = null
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
        crescendoJob?.cancel()
        crescendoJob = null
        val jobToCancel = playbackJob
        playbackJob = null
        releasePlayer()
        jobToCancel?.cancel()
        cleanupResources()
        _playingRuleId.value = null
    }

    private suspend fun cleanupResources() {
        releasePlayer()
        vibrationController.stop()
        restoreSpeakerRouting()
        abandonFocus()
        volumeRestoreGuard.restoreIfOverridden()
        currentGain = 1.0f
    }

    private suspend fun playOneCycle(
        uri: Uri,
        attributes: AudioAttributes,
        loopNatively: Boolean,
    ) {
        suspendCancellableCoroutine { cont ->
            val player = MediaPlayer()
            val gain = synchronized(playerLock) {
                currentPlayer = player
                currentGain
            }

            fun finishOnce() {
                synchronized(playerLock) {
                    if (currentPlayer === player) currentPlayer = null
                }
                runCatching {
                    if (player.isPlaying) player.stop()
                    player.release()
                }
                if (cont.isActive) cont.resume(Unit)
            }

            cont.invokeOnCancellation {
                synchronized(playerLock) {
                    if (currentPlayer === player) currentPlayer = null
                }
                runCatching {
                    if (player.isPlaying) player.stop()
                    player.release()
                }
            }

            try {
                player.setAudioAttributes(attributes)
                player.setDataSource(context, uri)
                player.isLooping = loopNatively
                player.setVolume(gain, gain)
                player.setOnCompletionListener {
                    if (!loopNatively) finishOnce()
                }
                player.setOnErrorListener { _, _, _ ->
                    finishOnce()
                    true
                }
                player.setOnPreparedListener { mp ->
                    if (cont.isActive) {
                        val latestGain = synchronized(playerLock) { currentGain }
                        runCatching {
                            mp.setVolume(latestGain, latestGain)
                            mp.start()
                        }.onFailure { finishOnce() }
                    } else {
                        finishOnce()
                    }
                }
                player.prepareAsync()
            } catch (_: Exception) {
                finishOnce()
            }
        }
    }

    private fun releasePlayer() {
        val player = synchronized(playerLock) {
            val p = currentPlayer
            currentPlayer = null
            p
        } ?: return
        runCatching {
            if (player.isPlaying) player.stop()
            player.release()
        }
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

    private fun effectiveStream(config: SoundConfig): AlertAudioStream =
        if (config.bypassSilentAndDnd) AlertAudioStream.ALARM else config.audioStream

    private fun buildAudioAttributes(stream: AlertAudioStream): AudioAttributes {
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

    private fun resolveSoundUri(config: SoundConfig): Uri {
        val candidate = when (config.sourceType) {
            SoundSourceType.DEFAULT_RINGTONE ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            SoundSourceType.DEFAULT_ALARM ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            SoundSourceType.DEFAULT_NOTIFICATION ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            SoundSourceType.CUSTOM_URI ->
                RuleBundleCodec.sanitizeAudioUri(config.customUri)?.let {
                    runCatching { it.toUri() }.getOrNull()
                }
        }
        return candidate
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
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

    private companion object {
        const val CRESCENDO_START_GAIN = 0.15f
    }
}
