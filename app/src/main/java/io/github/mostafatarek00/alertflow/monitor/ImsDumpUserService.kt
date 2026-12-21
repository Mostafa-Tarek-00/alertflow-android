package io.github.mostafatarek00.alertflow.monitor

import kotlin.system.exitProcess

/**
 * Lightweight Shizuku UserService executed under ADB shell UID when the user explicitly
 * enables optional Enhanced IMS Mode. Runs read-only `dumpsys ims` to report exact
 * VoLTE / VoWiFi registration status without requiring root access.
 */
class ImsDumpUserService : IImsDumpService.Stub() {

    override fun dumpImsAndTelephony(): String {
        return runCatching {
            val process = ProcessBuilder("dumpsys", "ims")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { reader ->
                val sb = StringBuilder()
                var lines = 0
                while (lines < MAX_LINES) {
                    val line = reader.readLine() ?: break
                    sb.appendLine(line)
                    lines += 1
                }
                sb.toString()
            }
            process.destroy()
            output
        }.getOrDefault("")
    }

    override fun destroy() {
        exitProcess(0)
    }

    private companion object {
        const val MAX_LINES = 600
    }
}
