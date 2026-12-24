package io.github.mostafatarek00.alertflow.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Plays one tone while the user is choosing a sound. Stops when [scope] is cancelled. */
class TonePreviewPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    private val _playing = MutableStateFlow<Uri?>(null)
    val playing: StateFlow<Uri?> = _playing.asStateFlow()

    fun play(uri: Uri, stream: AlertAudioStream, onError: () -> Unit) {
        stop()
        job = scope.launch {
            val player = MediaPlayer()
            _playing.value = uri
            try {
                withContext(Dispatchers.IO) {
                    player.setAudioAttributes(AlertAudioPlayer.buildAudioAttributes(stream))
                    player.setDataSource(context, uri)
                    player.prepare()
                }
                playToEnd(player)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onError()
            } finally {
                player.release()
                if (_playing.value == uri) _playing.value = null
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _playing.value = null
    }

    private suspend fun playToEnd(player: MediaPlayer) = suspendCancellableCoroutine { cont ->
        player.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
        player.setOnErrorListener { _, _, _ ->
            if (cont.isActive) cont.resumeWithException(IOException("Playback failed"))
            true
        }
        player.start()
    }
}
