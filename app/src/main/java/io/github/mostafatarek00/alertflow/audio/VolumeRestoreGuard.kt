package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.AudioManager
import io.github.mostafatarek00.alertflow.data.AppSettingsRepository
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/**
 * Snapshots a stream's original volume before temporarily overriding it for an alert,
 * persists the snapshot in DataStore for crash recovery, and restores it cleanly when stopped.
 */
class VolumeRestoreGuard(
    context: Context,
    private val settingsRepository: AppSettingsRepository,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mutex = Mutex()

    private var savedStreamType: Int? = null
    private var savedVolumeIndex: Int? = null

    suspend fun applyOverride(stream: AlertAudioStream, percent: Int) = mutex.withLock {
        val androidStream = toAndroidStream(stream)
        val clampedPct = percent.coerceIn(5, 100)

        if (savedStreamType != null && savedStreamType != androidStream) {
            restoreLocked()
        }

        if (savedStreamType == null) {
            val currentVol = runCatching { audioManager.getStreamVolume(androidStream) }.getOrNull() ?: return
            savedStreamType = androidStream
            savedVolumeIndex = currentVol
            settingsRepository.savePendingVolumeRestore(androidStream, currentVol)
        }

        val maxVol = runCatching { audioManager.getStreamMaxVolume(androidStream) }.getOrDefault(0)
        if (maxVol > 0) {
            val targetVol = ((clampedPct / 100f) * maxVol).roundToInt().coerceIn(1, maxVol)
            runCatching { audioManager.setStreamVolume(androidStream, targetVol, 0) }
        }
    }

    suspend fun restoreIfOverridden() = mutex.withLock {
        restoreLocked()
    }

    suspend fun restorePendingAfterCrash() = mutex.withLock {
        val pending = settingsRepository.readPendingVolumeRestore() ?: return
        runCatching {
            val maxVol = audioManager.getStreamMaxVolume(pending.streamType)
            val safeVol = pending.originalVolume.coerceIn(0, maxVol)
            audioManager.setStreamVolume(pending.streamType, safeVol, 0)
        }
        settingsRepository.clearPendingVolumeRestore()
    }

    private suspend fun restoreLocked() {
        val stream = savedStreamType
        val original = savedVolumeIndex
        savedStreamType = null
        savedVolumeIndex = null
        if (stream != null && original != null) {
            runCatching {
                val maxVol = audioManager.getStreamMaxVolume(stream)
                audioManager.setStreamVolume(stream, original.coerceIn(0, maxVol), 0)
            }
        }
        settingsRepository.clearPendingVolumeRestore()
    }

    companion object {
        fun toAndroidStream(stream: AlertAudioStream): Int = when (stream) {
            AlertAudioStream.ALARM -> AudioManager.STREAM_ALARM
            AlertAudioStream.RINGTONE -> AudioManager.STREAM_RING
            AlertAudioStream.MEDIA -> AudioManager.STREAM_MUSIC
        }
    }
}
