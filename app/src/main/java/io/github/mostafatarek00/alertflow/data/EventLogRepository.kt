package io.github.mostafatarek00.alertflow.data

import android.content.Context
import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.model.AlertEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File

class EventLogRepository(private val context: Context) {

    private val mutex = Mutex()
    private val file: File by lazy { File(context.filesDir, "events_v1.json") }
    private val _events = MutableStateFlow<List<AlertEvent>>(emptyList())
    val events: StateFlow<List<AlertEvent>> = _events.asStateFlow()

    suspend fun load() {
        mutex.withLock {
            val loaded = withContext(Dispatchers.IO) {
                if (!file.exists()) {
                    emptyList()
                } else {
                    runCatching {
                        RuleBundleCodec.json.decodeFromString<List<AlertEvent>>(file.readText(Charsets.UTF_8))
                    }.getOrDefault(emptyList())
                }
            }
            _events.value = loaded.take(MAX_EVENTS)
        }
    }

    suspend fun append(event: AlertEvent) {
        mutex.withLock {
            val next = (listOf(event) + _events.value).take(MAX_EVENTS)
            persist(next)
            _events.value = next
        }
    }

    suspend fun clear() {
        mutex.withLock {
            persist(emptyList())
            _events.value = emptyList()
        }
    }

    private suspend fun persist(items: List<AlertEvent>) = withContext(Dispatchers.IO) {
        val serialized = RuleBundleCodec.json.encodeToString(items)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(serialized, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(serialized, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private companion object {
        const val MAX_EVENTS = 300
    }
}
