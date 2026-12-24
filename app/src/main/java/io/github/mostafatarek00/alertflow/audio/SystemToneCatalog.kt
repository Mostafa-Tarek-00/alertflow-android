package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.RingtoneManager
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SystemTone(val title: String, val uri: String)

/** The tones that ship with the phone for one category, and the name of its current default. */
data class SystemToneList(val defaultTitle: String?, val tones: List<SystemTone>)

/** Lists the phone's own ringtones, alarm sounds, and notification sounds. Needs no permission. */
class SystemToneCatalog(context: Context) {

    private val appContext = context.applicationContext

    suspend fun load(source: SoundSourceType): SystemToneList = withContext(Dispatchers.IO) {
        val type = AlertSoundResolver.ringtoneType(source) ?: return@withContext SystemToneList(null, emptyList())
        SystemToneList(
            defaultTitle = runCatching { defaultTitle(type) }.getOrNull(),
            tones = runCatching { tones(type) }.getOrDefault(emptyList()),
        )
    }

    private fun defaultTitle(type: Int): String? {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(appContext, type) ?: return null
        return RingtoneManager.getRingtone(appContext, uri)?.getTitle(appContext)
    }

    private fun tones(type: Int): List<SystemTone> {
        val manager = RingtoneManager(appContext).apply { setType(type) }
        return manager.cursor.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                    val uri = manager.getRingtoneUri(cursor.position) ?: continue
                    add(SystemTone(title = title, uri = uri.toString()))
                }
            }
        }.distinctBy { it.uri }
    }
}
