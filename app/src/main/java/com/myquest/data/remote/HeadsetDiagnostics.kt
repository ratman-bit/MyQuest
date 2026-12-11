package com.myquest.data.remote

import com.myquest.data.adb.AdbSession
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class HeadsetDiagnostics(private val directory: File) {

    fun start(session: AdbSession, scope: CoroutineScope) {
        directory.mkdirs()
        val stamp = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) { capture(session, "logcat -v threadtime -T 1", File(directory, "headset-logcat-$stamp.txt")) }
        scope.launch(Dispatchers.IO) { capture(session, "getevent -lt", File(directory, "headset-getevent-$stamp.txt")) }
        scope.launch(Dispatchers.IO) {
            val target = File(directory, "headset-input-$stamp.txt")
            while (isActive) {
                delay(INPUT_DUMP_INTERVAL_MS)
                val dump = runCatching { session.shell("dumpsys input") }.getOrNull() ?: break
                target.writeText(dump)
            }
        }
        scope.launch(Dispatchers.IO) { relay(session) }
    }

    private suspend fun relay(session: AdbSession) {
        val inbox = File(directory, "cmd.txt")
        var count = 0
        while (true) {
            delay(RELAY_POLL_MS)
            if (!inbox.exists()) continue
            val command = inbox.readText().trim()
            inbox.delete()
            if (command.isEmpty()) continue
            val output = try {
                session.shell(command)
            } catch (error: IOException) {
                "error: ${error.message}"
            }
            count++
            File(directory, "out.txt").writeText(output)
            File(directory, "done.txt").writeText(count.toString())
        }
    }

    private fun capture(session: AdbSession, command: String, target: File) {
        try {
            session.open("shell:$command").use { stream ->
                FileOutputStream(target, true).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = stream.read(buffer, 0, buffer.size)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        output.flush()
                    }
                }
            }
        } catch (error: IOException) {
            return
        }
    }

    private companion object {
        const val INPUT_DUMP_INTERVAL_MS = 5_000L
        const val RELAY_POLL_MS = 250L
    }
}
