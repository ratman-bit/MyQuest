package com.myquest.data.remote

import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HeadsetRemoteTest {

    private class FakeLink : RemoteLink {
        val written = StringBuilder()
        val commands = mutableListOf<String>()
        val incoming = LinkedBlockingQueue<Int>()
        var closed = false
        var failWrites = false

        override fun write(data: ByteArray) {
            if (failWrites) throw IOException("gone")
            written.append(String(data, Charsets.UTF_8))
        }

        override fun read(buffer: ByteArray): Int = incoming.take()

        override fun run(command: String) {
            commands += command
        }

        override fun close() {
            closed = true
            incoming.offer(-1)
        }

        fun lines(): List<String> = written.lines().filter { it.isNotBlank() }
    }

    private val dispatcher = StandardTestDispatcher()
    private val owner = CoroutineScope(dispatcher + SupervisorJob())

    private val links = mutableListOf<FakeLink>()

    private fun remote(link: FakeLink): HeadsetRemote {
        links += link
        return HeadsetRemote(link, owner, dispatcher, readDispatcher = Dispatchers.IO)
    }

    @After
    fun releaseReaders() {
        links.forEach { it.close() }
        owner.cancel()
    }

    @Test
    fun registersEachDeviceOnceBeforeItsFirstEvent() = runTest(dispatcher) {
        val link = FakeLink()
        val remote = remote(link)
        remote.press(RemoteButton.A, true)
        remote.press(RemoteButton.A, false)
        remote.move(3f, -2f)
        advanceUntilIdle()

        val lines = link.lines()
        assertTrue(lines[0].contains(""""command":"register"""") && lines[0].contains(""""id":1"""))
        assertTrue(lines[1].contains(""""command":"delay""""))
        assertEquals("""{"id":1,"command":"inject","events":[1,304,1,0,0,0]}""", lines[2])
        assertEquals("""{"id":1,"command":"inject","events":[1,304,0,0,0,0]}""", lines[3])
        assertTrue(lines[4].contains(""""command":"register"""") && lines[4].contains(""""id":2"""))
        assertEquals("""{"id":2,"command":"inject","events":[2,0,3,2,1,-2,0,0,0]}""", lines[6])
        assertEquals(2, lines.count { it.contains("register") })
    }

    @Test
    fun metaIsSentAsTheShellHomeKey() = runTest(dispatcher) {
        val link = FakeLink()
        remote(link).pressMeta()
        advanceUntilIdle()
        assertEquals(listOf("input keyevent 125"), link.commands)
        assertTrue(link.lines().isEmpty())
    }

    @Test
    fun triggersAlsoMoveTheirAxis() = runTest(dispatcher) {
        val link = FakeLink()
        remote(link).press(RemoteButton.RightTrigger, true)
        advanceUntilIdle()
        assertTrue(link.lines().last().contains("[1,313,1,3,9,255,0,0,0]"))
    }

    @Test
    fun pointerKeepsFractionsAndSticksSkipRepeats() = runTest(dispatcher) {
        val link = FakeLink()
        val remote = remote(link)
        remote.move(0.4f, 0f)
        remote.move(0.4f, 0f)
        remote.move(0.4f, 0f)
        remote.stick(Stick.Left, 0.5f, 0f)
        remote.stick(Stick.Left, 0.5f, 0f)
        advanceUntilIdle()
        val injects = link.lines().filter { it.contains("inject") }
        assertEquals(listOf("""{"id":2,"command":"inject","events":[2,0,1,0,0,0]}"""), injects.filter { it.contains(""""id":2""") })
        assertEquals(1, injects.count { it.contains(""""id":1""") })
    }

    @Test
    fun typingUsesShiftAndCountsSkippedCharacters() = runTest(dispatcher) {
        val link = FakeLink()
        val skipped = remote(link).type("Hi é")
        advanceUntilIdle()
        assertEquals(1, skipped)
        val injects = link.lines().filter { it.contains("inject") }
        assertEquals(3, injects.size)
        assertEquals("""{"id":3,"command":"inject","events":[1,42,1,1,35,1,0,0,0,1,35,0,1,42,0,0,0,0]}""", injects[0])
    }

    @Test
    fun aFailedWriteClosesTheRemoteAndReportsIt() = runTest(dispatcher) {
        val link = FakeLink().apply { failWrites = true }
        val remote = remote(link)
        var reported: Throwable? = null
        remote.onClosed = { reported = it }
        remote.press(RemoteButton.B, true)
        advanceUntilIdle()
        assertFalse(remote.isOpen)
        assertTrue(link.closed)
        assertTrue(reported is IOException)
    }

    @Test
    fun closingByHandDoesNotReport() = runTest(dispatcher) {
        val link = FakeLink()
        val remote = remote(link)
        var reported = false
        remote.onClosed = { reported = true }
        remote.close()
        advanceUntilIdle()
        assertFalse(remote.isOpen)
        assertTrue(link.closed)
        assertFalse(reported)
    }
}
