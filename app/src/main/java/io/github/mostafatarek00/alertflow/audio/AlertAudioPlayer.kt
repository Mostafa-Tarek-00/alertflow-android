package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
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
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

/**
 * Token-guarded, mutex-serialized alert audio player.
 * Prevents concurrent MediaPlayer leaks and guarantees a cancelled playback can never
 * clobber a newer playback's audio focus, vibration, or volume restore state.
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
    private var currentPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null

    private val _playingRuleId = MutableStateFlow<String?>(null)
    val playingRuleId: StateFlow<String?> = _playingRuleId.asStateFlow()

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
                requestFocus(attributes)
                vibrationController.start(
                    pattern = config.vibration,
                    repeat = config.playbackMode == PlaybackMode.LOOP_UNTIL_STOPPED,
                )

                val uri = resolveSoundUri(config)
                playbackJob = scope.launch(Dispatchers.IO) {
                    try {
                        val pauseMs = config.pauseBetweenPlaysSec.coerceIn(0, 30) * 1000L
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

    fun stop(ruleId: String? = null) {
        scope.launch {
            lifecycleMutex.withLock {
                if (ruleId == null || _playingRuleId.value == ruleId) {
                    stopLocked()
                }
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
        releasePlayer()
        vibrationController.stop()
        abandonFocus()
        volumeRestoreGuard.restoreIfOverridden()
    }

    private suspend fun playOneCycle(
        uri: Uri,
        attributes: AudioAttributes,
        loopNatively: Boolean,
    ) {
        suspendCancellableCoroutine { cont ->
            val player = MediaPlayer()
            synchronized(playerLock) {
                currentPlayer = player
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
                player.setOnCompletionListener {
                    if (!loopNatively) finishOnce()
                }
                player.setOnErrorListener { _, _, _ ->
                    finishOnce()
                    true
                }
                player.setOnPreparedListener { mp ->
                    if (cont.isActive) {
                        runCatching { mp.start() }.onFailure { finishOnce() }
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
}
