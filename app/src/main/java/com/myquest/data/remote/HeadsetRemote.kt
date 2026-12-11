package com.myquest.data.remote

import com.myquest.data.adb.AdbSession
import com.myquest.util.DebugLog
import io.github.muntashirakon.adb.AdbStream
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface RemoteLink : Closeable {
    fun write(data: ByteArray)
    fun read(buffer: ByteArray): Int
    fun run(command: String)
}

class HeadsetRemote(
    private val link: RemoteLink,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    readDispatcher: CoroutineDispatcher = ioDispatcher,
) {

    var onClosed: ((Throwable?) -> Unit)? = null

    private val outbox = Channel<String>(Channel.UNLIMITED)
    private val lock = Any()
    private val registered = mutableSetOf<VirtualDevice>()
    private val lastStick = mutableMapOf<Stick, Pair<Int, Int>>()
    private var residualX = 0f
    private var residualY = 0f

    private val finished = AtomicBoolean(false)

    val isOpen: Boolean get() = !finished.get()

    init {
        scope.launch(ioDispatcher) { pump() }
        scope.launch(readDispatcher) { drain() }
    }

    fun prepare(device: VirtualDevice) {
        synchronized(lock) { ensure(device) }
    }

    fun press(button: RemoteButton, down: Boolean) {
        val events = buildList {
            key(button.code, down)
            button.axis?.let { add(Evdev.EV_ABS, it, if (down) TRIGGER_RANGE else 0) }
            sync()
        }
        send(VirtualDevice.Controller, events)
    }

    fun stick(stick: Stick, x: Float, y: Float) {
        val rawX = (x.coerceIn(-1f, 1f) * STICK_RANGE).roundToInt()
        val rawY = (y.coerceIn(-1f, 1f) * STICK_RANGE).roundToInt()
        synchronized(lock) {
            if (lastStick[stick] == rawX to rawY) return
            lastStick[stick] = rawX to rawY
            send(
                VirtualDevice.Controller,
                buildList {
                    add(Evdev.EV_ABS, stick.xAxis, rawX)
                    add(Evdev.EV_ABS, stick.yAxis, rawY)
                    sync()
                },
            )
        }
    }

    fun move(dx: Float, dy: Float) {
        synchronized(lock) {
            residualX += dx
            residualY += dy
            val stepX = residualX.toInt()
            val stepY = residualY.toInt()
            if (stepX == 0 && stepY == 0) return
            residualX -= stepX
            residualY -= stepY
            send(
                VirtualDevice.Pointer,
                buildList {
                    if (stepX != 0) add(Evdev.EV_REL, Evdev.REL_X, stepX)
                    if (stepY != 0) add(Evdev.EV_REL, Evdev.REL_Y, stepY)
                    sync()
                },
            )
        }
    }

    fun pressMeta() {
        if (!isOpen) return
        scope.launch(ioDispatcher) {
            try {
                link.run(META_COMMAND)
            } catch (error: IOException) {
                finish(error)
            }
        }
    }

    fun mouseButton(button: MouseButton, down: Boolean) {
        send(VirtualDevice.Pointer, buildList { key(button.code, down); sync() })
    }

    fun scroll(vertical: Int, horizontal: Int = 0) {
        if (vertical == 0 && horizontal == 0) return
        send(
            VirtualDevice.Pointer,
            buildList {
                if (vertical != 0) add(Evdev.EV_REL, Evdev.REL_WHEEL, vertical)
                if (horizontal != 0) add(Evdev.EV_REL, Evdev.REL_HWHEEL, horizontal)
                sync()
            },
        )
    }

    fun tap(key: KeyboardKey) {
        stroke(KeyStroke(key.code, shift = false))
    }

    fun type(text: String): Int {
        var skipped = 0
        for (char in text) {
            if (char == '\r') continue
            val stroke = TextKeys.strokeFor(char)
            if (stroke == null) {
                skipped++
            } else {
                stroke(stroke)
            }
        }
        return skipped
    }

    fun close() {
        if (!finished.compareAndSet(false, true)) return
        outbox.close()
        CoroutineScope(ioDispatcher).launch { runCatching { link.close() } }
    }

    private fun stroke(stroke: KeyStroke) {
        val events = buildList {
            if (stroke.shift) key(Evdev.KEY_LEFTSHIFT, true)
            key(stroke.code, true)
            sync()
            key(stroke.code, false)
            if (stroke.shift) key(Evdev.KEY_LEFTSHIFT, false)
            sync()
        }
        synchronized(lock) {
            send(VirtualDevice.Keyboard, events)
            outbox.trySend(UinputScript.delay(VirtualDevice.Keyboard, KEY_GAP_MS))
        }
    }

    private fun send(device: VirtualDevice, events: List<Int>) {
        synchronized(lock) {
            ensure(device)
            outbox.trySend(UinputScript.inject(device, events))
        }
    }

    private fun ensure(device: VirtualDevice) {
        if (!registered.add(device)) return
        outbox.trySend(UinputScript.register(device))
        outbox.trySend(UinputScript.delay(device, SETTLE_MS))
    }

    private fun MutableList<Int>.add(type: Int, code: Int, value: Int) {
        add(type)
        add(code)
        add(value)
    }

    private fun MutableList<Int>.key(code: Int, down: Boolean) = add(Evdev.EV_KEY, code, if (down) 1 else 0)

    private fun MutableList<Int>.sync() = add(Evdev.EV_SYN, Evdev.SYN_REPORT, 0)

    private suspend fun pump() {
        try {
            for (first in outbox) {
                val batch = StringBuilder(first)
                while (true) {
                    batch.append(outbox.tryReceive().getOrNull() ?: break)
                }
                DebugLog.d { "uinput> ${batch.trimEnd()}" }
                link.write(batch.toString().toByteArray(Charsets.UTF_8))
            }
        } catch (error: IOException) {
            finish(error)
        }
    }

    private fun drain() {
        val buffer = ByteArray(READ_BUFFER_BYTES)
        val error = try {
            while (link.read(buffer) >= 0) Unit
            IOException("The headset closed the remote")
        } catch (error: IOException) {
            error
        }
        finish(error)
    }

    private fun finish(error: Throwable?) {
        if (!finished.compareAndSet(false, true)) return
        outbox.close()
        runCatching { link.close() }
        scope.launch { onClosed?.invoke(error) }
    }

    companion object {
        private const val META_COMMAND = "input keyevent 125"
        private const val SETTLE_MS = 250
        private const val KEY_GAP_MS = 12
        private const val READ_BUFFER_BYTES = 1024
        private const val CHECK_ATTEMPTS = 12
        private const val CHECK_INTERVAL_MS = 400L

        suspend fun start(session: AdbSession, scope: CoroutineScope): HeadsetRemote {
            val stream = withContext(Dispatchers.IO) { session.open("shell:uinput -") }
            val remote = HeadsetRemote(AdbLink(session, stream), scope)
            remote.prepare(VirtualDevice.Controller)
            try {
                if (!awaitDevice(session, remote, VirtualDevice.Controller)) {
                    DebugLog.d {
                        "uinput: " + runCatching { session.shell("logcat -d -t 40 -s UINPUT UinputDevice UinputEvent") }.getOrDefault("")
                    }
                    throw IOException("The headset did not create the virtual controller. Restart the headset and try again.")
                }
            } catch (error: Throwable) {
                remote.close()
                throw error
            }
            return remote
        }

        private suspend fun awaitDevice(session: AdbSession, remote: HeadsetRemote, device: VirtualDevice): Boolean =
            withContext(Dispatchers.IO) {
                repeat(CHECK_ATTEMPTS) {
                    delay(CHECK_INTERVAL_MS)
                    if (!remote.isOpen) return@withContext false
                    val listed = runCatching {
                        session.shell("dumpsys input | grep -c -F '${device.deviceName}'")
                    }.getOrNull()?.trim()?.toIntOrNull() ?: 0
                    if (listed > 0) return@withContext true
                }
                false
            }
    }

    private class AdbLink(private val session: AdbSession, private val stream: AdbStream) : RemoteLink {
        override fun write(data: ByteArray) {
            stream.write(data, 0, data.size)
            stream.flush()
        }

        override fun read(buffer: ByteArray): Int = stream.read(buffer, 0, buffer.size)

        override fun run(command: String) {
            session.shell(command)
        }

        override fun close() {
            runCatching { stream.close() }
            session.close()
        }
    }
}
