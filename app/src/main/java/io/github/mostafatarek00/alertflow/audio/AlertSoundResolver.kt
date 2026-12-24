package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.net.toUri
import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType

/** Turns a [SoundConfig] into playable sounds. */
class AlertSoundResolver(private val context: Context) {

    /**
     * Sounds to try in order: the chosen one, the phone default for its category, then any other
     * phone tone. A deleted file must never turn an alert into silence.
     */
    fun candidates(config: SoundConfig): List<Uri> = buildList {
        val chosen = if (config.sourceType == SoundSourceType.CUSTOM_URI) config.customUri else config.systemToneUri
        RuleBundleCodec.sanitizeAudioUri(chosen)?.let { add(it.toUri()) }
        val categoryType = ringtoneType(config.sourceType)
        for (type in listOfNotNull(categoryType) + FALLBACK_TYPES) {
            RingtoneManager.getDefaultUri(type)?.let { add(it) }
        }
        runCatching { RingtoneManager.getValidRingtoneUri(context) }.getOrNull()?.let { add(it) }
    }.distinct()

    companion object {
        private val FALLBACK_TYPES = listOf(
            RingtoneManager.TYPE_ALARM,
            RingtoneManager.TYPE_NOTIFICATION,
            RingtoneManager.TYPE_RINGTONE,
        )

        fun ringtoneType(source: SoundSourceType): Int? = when (source) {
            SoundSourceType.DEFAULT_RINGTONE -> RingtoneManager.TYPE_RINGTONE
            SoundSourceType.DEFAULT_ALARM -> RingtoneManager.TYPE_ALARM
            SoundSourceType.DEFAULT_NOTIFICATION -> RingtoneManager.TYPE_NOTIFICATION
            SoundSourceType.CUSTOM_URI -> null
        }
    }
}
