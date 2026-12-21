package io.github.mostafatarek00.alertflow.monitor

import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Lightweight Shizuku UserService executed under ADB shell UID when the user explicitly
 * enables optional Enhanced IMS Mode. Runs read-only `dumpsys ims` (with timeout guard
 * and `telephony.registry` fallback) to report exact VoLTE / VoWiFi registration status
 * without requiring root access.
 */
class ImsDumpUserService : IImsDumpService.Stub() {

    override fun dumpImsAndTelephony(): String {
        val imsDump = runDumpsys("ims")
        if (imsDump.isNotBlank()) return imsDump
        return runDumpsys("telephony.registry")
    }

    override fun destroy() {
        exitProcess(0)
    }

    private fun runDumpsys(serviceName: String): String = runCatching {
        val process = ProcessBuilder("dumpsys", serviceName)
            .redirectErrorStream(true)
            .start()
        val sb = StringBuilder()
        process.inputStream.bufferedReader().use { reader ->
            var lines = 0
            while (lines < MAX_LINES) {
                val line = reader.readLine() ?: break
                sb.appendLine(line)
                lines += 1
            }
        }
        val exited = process.waitFor(PROCESS_TIMEOUT_SEC, TimeUnit.SECONDS)
        if (!exited) {
            process.destroyForcibly()
        }
        sb.toString()
    }.getOrDefault("")

    private companion object {
        const val MAX_LINES = 600
        const val PROCESS_TIMEOUT_SEC = 3L
    }
}
