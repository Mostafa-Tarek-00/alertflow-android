package io.github.mostafatarek00.alertflow.monitor

import io.github.mostafatarek00.alertflow.domain.engine.ShizukuImsParser
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Lightweight Shizuku UserService executed under ADB shell UID when the user explicitly
 * enables optional Enhanced IMS Mode. Runs read-only `dumpsys ims` and `dumpsys telephony.registry`
 * to report VoLTE / VoWiFi registration status without requiring root access.
 *
 * Many devices no longer publish an `ims` service, so the registry is always read as well.
 */
class ImsDumpUserService : IImsDumpService.Stub() {

    override fun dumpImsAndTelephony(): String =
        listOf(runDumpsys("ims"), runDumpsys("telephony.registry"))
            .filter { it.isNotBlank() }
            .joinToString("\n${ShizukuImsParser.SOURCE_SEPARATOR}\n")

    override fun destroy() {
        exitProcess(0)
    }

    private fun runDumpsys(serviceName: String): String = runCatching {
        val process = ProcessBuilder("dumpsys", serviceName)
            .redirectErrorStream(true)
            .start()
        val output = StringBuffer()
        // Read on a separate thread: a hung service would otherwise block this call forever.
        val reader = thread(isDaemon = true) {
            runCatching {
                process.inputStream.bufferedReader().use { stream ->
                    val chunk = CharArray(CHUNK_CHARS)
                    while (output.length < MAX_CHARS) {
                        val count = stream.read(chunk)
                        if (count < 0) break
                        output.append(chunk, 0, count)
                    }
                }
            }
        }
        reader.join(TIMEOUT_MS)
        process.destroyForcibly()
        output.toString().takeUnless { it.trimStart().startsWith(MISSING_SERVICE_PREFIX) }.orEmpty()
    }.getOrDefault("")

    private companion object {
        /** Both dumps together have to fit in one binder transaction. */
        const val MAX_CHARS = 100_000
        const val CHUNK_CHARS = 8_192
        const val TIMEOUT_MS = 3_000L
        const val MISSING_SERVICE_PREFIX = "Can't find service"
    }
}
