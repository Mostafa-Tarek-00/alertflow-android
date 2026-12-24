package io.github.mostafatarek00.alertflow.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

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
        FileOutputStream(tmp).use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            // Without this a sudden power loss can leave an empty file behind the new name.
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
