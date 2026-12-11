package com.myquest.data.adb

import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException

class AdbSession internal constructor(
    private val manager: AbsAdbConnectionManager,
    val host: String,
    val port: Int,
) : Closeable {

    fun open(service: String): AdbStream = manager.openStream(service)

    fun shell(command: String): String {
        val output = ByteArrayOutputStream()
        open("shell:$command").use { stream ->
            val input = stream.openInputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val read = try {
                    input.read(buffer)
                } catch (error: IOException) {
                    -1
                }
                if (read < 0) break
                output.write(buffer, 0, read)
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    override fun close() {
        runCatching { manager.close() }
    }
}
