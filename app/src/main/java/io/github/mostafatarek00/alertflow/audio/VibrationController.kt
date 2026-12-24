package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.mostafatarek00.alertflow.domain.model.VibrationPattern

class VibrationController(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val alarmAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun start(pattern: VibrationPattern, repeat: Boolean) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator() || pattern == VibrationPattern.NONE) {
            stop()
            return
        }

        val timings = when (pattern) {
            VibrationPattern.NONE -> return
            VibrationPattern.SHORT_PULSE -> longArrayOf(0, 280, 700)
            VibrationPattern.DOUBLE_PULSE -> longArrayOf(0, 250, 180, 250, 900)
            VibrationPattern.LONG_CONTINUOUS -> longArrayOf(0, 800, 500)
        }
        val repeatIndex = if (repeat) 0 else -1
        runCatching {
            val effect = VibrationEffect.createWaveform(timings, repeatIndex)
            // Vibration without a stated purpose is dropped in Battery Saver, when low-battery alerts matter most.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vib.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(effect, alarmAudioAttributes)
            }
        }
    }

    fun stop() {
        runCatching { vibrator?.cancel() }
    }
}
