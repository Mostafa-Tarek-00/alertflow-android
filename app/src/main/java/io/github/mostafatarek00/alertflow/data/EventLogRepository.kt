package io.github.mostafatarek00.alertflow.data

import android.content.Context
import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.model.AlertEvent
import io.github.mostafatarek00.alertflow.utils.AtomicFileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.io.File

class EventLogRepository(private val context: Context) {

    private val mutex = Mutex()
    private val file: File by lazy { File(context.filesDir, "events_v1.json") }
    private val _events = MutableStateFlow<List<AlertEvent>>(emptyList())
    val events: StateFlow<List<AlertEvent>> = _events.asStateFlow()

    @Volatile
    private var loaded = false

    suspend fun load() {
        mutex.withLock {
            val raw = AtomicFileStore.readTextOrNull(file)
            val parsed = if (raw.isNullOrBlank()) {
                emptyList()
            } else {
                runCatching {
                    RuleBundleCodec.json.decodeFromString<List<AlertEvent>>(raw)
                }.getOrDefault(emptyList())
            }
            _events.value = parsed.take(MAX_EVENTS)
            loaded = true
        }
    }

    suspend fun append(event: AlertEvent) {
        mutex.withLock {
            if (!loaded) {
                val raw = AtomicFileStore.readTextOrNull(file)
                if (!raw.isNullOrBlank()) {
                    _events.value = runCatching {
                        RuleBundleCodec.json.decodeFromString<List<AlertEvent>>(raw)
                    }.getOrDefault(emptyList()).take(MAX_EVENTS)
                }
                loaded = true
            }
            val next = (listOf(event) + _events.value).take(MAX_EVENTS)
            AtomicFileStore.writeTextAtomic(file, RuleBundleCodec.json.encodeToString(next))
            _events.value = next
        }
    }

    suspend fun clear() {
        mutex.withLock {
            AtomicFileStore.writeTextAtomic(file, "[]")
            _events.value = emptyList()
            loaded = true
        }
    }

    private companion object {
        const val MAX_EVENTS = 300
    }
}
