package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.os.Build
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
            vib.vibrate(effect)
        }
    }

    fun stop() {
        runCatching { vibrator?.cancel() }
    }
}
