package io.github.mostafatarek00.alertflow.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Atomic UTF-8 file persistence helper (write to sibling `.tmp`, then rename)
 * to avoid half-written JSON files if the process is killed mid-write.
 */
object AtomicFileStore {

    suspend fun readTextOrNull(file: File): String? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun writeTextAtomic(file: File, content: String) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
