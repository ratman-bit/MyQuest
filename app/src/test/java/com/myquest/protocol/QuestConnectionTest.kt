package com.myquest.protocol

import com.myquest.protocol.client.LinkState
import com.myquest.protocol.client.ProtocolGeneration
import com.myquest.protocol.client.QuestAuthenticationException
import com.myquest.protocol.client.QuestConnection
import com.myquest.protocol.client.QuestDisconnectedException
import com.myquest.protocol.client.QuestRequestException
import com.myquest.protocol.command.QuestCommand
import com.myquest.protocol.command.RequestError
import com.myquest.protocol.wire.encodeMessage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class QuestConnectionTest {

    private val key = ByteArray(32) { (it * 7 + 1).toByte() }

    private fun connection(headset: FakeHeadset) =
        QuestConnection(headset, clientName = "test", clientVersion = "0", reconnectAttempts = 2, reconnectDelayMs = 10)

    private suspend fun expectDisconnected(block: suspend () -> Unit) {
        try {
            block()
            fail("Expected the link to be reported as lost")
        } catch (expected: QuestDisconnectedException) {
            assertTrue(expected.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun unclaimed_headset_opens_without_authentication() = runTest {
        val headset = FakeHeadset()
        val result = connection(headset).open(null, null, null)
        assertFalse(result.authenticated)
        assertArrayEquals(FakeHeadset.CERTIFICATE, result.serverCertificate)
        assertEquals(listOf(FakeHeadset.Seen(QuestCommand.KeyExchange.code, 0, 1)), headset.seen)
    }

    @Test
    fun latest_firmware_is_recognised_and_claims_without_a_second_handshake() = runTest {
        val headset = FakeHeadset(modern = true)
        val link = connection(headset)
        val opened = link.open(null, null, null)
        assertEquals(ProtocolGeneration.Modern, opened.generation)
        assertFalse(opened.authenticated)

        val claimed = link.claim(key)
        assertTrue(claimed.authenticated)
        assertEquals(ProtocolGeneration.Modern, claimed.generation)
        assertEquals(1, headset.count(QuestCommand.KeyExchange))
        assertEquals(0, headset.count(QuestCommand.Authenticate))

        link.command(QuestCommand.GetDeveloperMode)
        assertEquals(1, headset.count(QuestCommand.KeyExchange))
    }

    @Test
    fun latest_firmware_refuses_other_commands_until_claimed() = runTest {
        val headset = FakeHeadset(modern = true)
        val link = connection(headset)
        link.open(null, null, null)
        try {
            link.command(QuestCommand.WifiScan)
            fail("Expected the scan to be refused")
        } catch (expected: QuestRequestException) {
            assertEquals(RequestError.UNSUPPORTED_METHOD, expected.errorCode)
        }
        link.command(QuestCommand.DeviceStatus)
    }

    @Test
    fun older_firmware_is_recognised_as_legacy() = runTest {
        val result = connection(FakeHeadset()).open(null, null, null)
        assertEquals(ProtocolGeneration.Legacy, result.generation)
    }

    @Test
    fun claimed_headset_authenticates_with_the_saved_key() = runTest {
        val headset = FakeHeadset(key)
        val result = connection(headset).open(key, null, null)
        assertTrue(result.authenticated)
        assertEquals(1, headset.count(QuestCommand.Authenticate))
    }

    @Test
    fun claimed_headset_without_a_key_is_refused_locally() = runTest {
        val headset = FakeHeadset(key)
        try {
            connection(headset).open(null, null, null)
            fail("Expected an authentication failure")
        } catch (expected: QuestAuthenticationException) {
            assertFalse(expected.pinRejected)
        }
        assertEquals(0, headset.count(QuestCommand.Authenticate))
    }

    @Test
    fun wrong_key_is_reported_as_an_authentication_failure() = runTest {
        val headset = FakeHeadset(key)
        try {
            connection(headset).open(ByteArray(32) { 9 }, null, null)
            fail("Expected the headset to reject the key")
        } catch (expected: QuestRequestException) {
            assertEquals(RequestError.AUTHENTICATION_FAILURE, expected.errorCode)
        }
    }

    @Test
    fun sequence_numbers_never_repeat() = runTest {
        val headset = FakeHeadset(key)
        val connection = connection(headset)
        connection.open(key, null, null)
        repeat(5) { connection.command(QuestCommand.DeviceStatus) }
        headset.dropBefore = QuestCommand.BuildInfo
        connection.command(QuestCommand.BuildInfo)
        repeat(3) { connection.command(QuestCommand.DeviceStatus) }
        val sequences = headset.seen.map { it.sequence }
        assertEquals(sequences.size, sequences.toSet().size)
        assertEquals(sequences.sorted(), sequences)
    }

    @Test
    fun command_payload_and_reply_travel_through_the_secure_channel() = runTest {
        val headset = FakeHeadset(key)
        var received: ByteArray? = null
        headset.handlers[QuestCommand.SetOtaEnabled.code] = { payload ->
            received = payload
            FakeHeadset.Reply(payload = byteArrayOf(1, 2, 3))
        }
        val connection = connection(headset)
        connection.open(key, null, null)
        val request = encodeMessage { bool(1, false) }
        assertArrayEquals(byteArrayOf(1, 2, 3), connection.command(QuestCommand.SetOtaEnabled, request))
        assertArrayEquals(request, received)
    }

    @Test
    fun command_is_retried_on_a_new_link_when_the_link_drops() = runTest {
        val headset = FakeHeadset(key)
        headset.handlers[QuestCommand.DeviceStatus.code] = { FakeHeadset.Reply(payload = byteArrayOf(42)) }
        val connection = connection(headset)
        connection.open(key, null, null)

        headset.dropBefore = QuestCommand.DeviceStatus
        assertArrayEquals(byteArrayOf(42), connection.command(QuestCommand.DeviceStatus))

        assertEquals(2, headset.linksOpened)
        assertEquals(LinkState.Up, connection.linkState.value)
        assertEquals(2, headset.count(QuestCommand.Authenticate))
        assertEquals(1, headset.count(QuestCommand.DeviceStatus))
    }

    @Test
    fun reconnect_authenticates_with_the_key_written_during_claim() = runTest {
        val headset = FakeHeadset()
        val connection = connection(headset)
        connection.open(null, null, null)
        assertTrue(connection.claim(key).authenticated)
        assertTrue(headset.claimed)

        headset.dropBefore = QuestCommand.DeviceStatus
        connection.command(QuestCommand.DeviceStatus)
        assertEquals(2, headset.linksOpened)
        assertTrue(connection.lastHandshake.authenticated)
    }

    @Test
    fun claim_is_not_sent_twice_when_it_landed_before_the_drop() = runTest {
        val headset = FakeHeadset()
        val connection = connection(headset)
        connection.open(null, null, null)

        headset.dropAfter = QuestCommand.WriteDeviceKey
        assertTrue(connection.claim(key).authenticated)
        assertEquals(1, headset.count(QuestCommand.WriteDeviceKey))
        assertEquals(2, headset.linksOpened)
    }

    @Test
    fun claim_is_sent_again_when_it_never_reached_the_headset() = runTest {
        val headset = FakeHeadset()
        val connection = connection(headset)
        connection.open(null, null, null)

        headset.dropBefore = QuestCommand.WriteDeviceKey
        assertTrue(connection.claim(key).authenticated)
        assertEquals(1, headset.count(QuestCommand.WriteDeviceKey))
        assertTrue(headset.claimed)
    }

    @Test
    fun forgotten_session_is_renegotiated_on_the_same_link() = runTest {
        val headset = FakeHeadset(key)
        val connection = connection(headset)
        connection.open(key, null, null)

        headset.forgetSessionBefore = QuestCommand.DeviceStatus
        connection.command(QuestCommand.DeviceStatus)

        assertEquals(1, headset.linksOpened)
        assertEquals(2, headset.count(QuestCommand.KeyExchange))
        assertEquals(1, headset.count(QuestCommand.DeviceStatus))
    }

    @Test
    fun encrypted_reply_without_a_sequence_also_triggers_a_new_handshake() = runTest {
        val headset = FakeHeadset(key)
        val connection = connection(headset)
        connection.open(key, null, null)

        headset.rejectWithoutSequence = QuestCommand.DeviceStatus
        connection.command(QuestCommand.DeviceStatus)

        assertEquals(2, headset.count(QuestCommand.KeyExchange))
        assertEquals(2, headset.count(QuestCommand.DeviceStatus))
    }

    @Test
    fun unreachable_headset_ends_in_lost_and_then_fails_fast() = runTest {
        val headset = FakeHeadset(key)
        val connection = connection(headset)
        connection.open(key, null, null)

        headset.dropBefore = QuestCommand.DeviceStatus
        headset.refuseOpens = 2
        expectDisconnected { connection.command(QuestCommand.DeviceStatus) }
        assertEquals(LinkState.Lost, connection.linkState.value)
        assertEquals(3, headset.openAttempts)

        expectDisconnected { connection.command(QuestCommand.DeviceStatus) }
        assertEquals(3, headset.openAttempts)

        connection.restore()
        assertEquals(LinkState.Up, connection.linkState.value)
        connection.command(QuestCommand.DeviceStatus)
        assertEquals(2, headset.linksOpened)
    }

    @Test
    fun idle_drop_notifies_the_listener_and_restore_reopens() = runTest {
        val headset = FakeHeadset(key)
        val connection = connection(headset)
        connection.open(key, null, null)
        var notified = 0
        connection.onLinkLost = { notified++ }

        headset.dropLinkWhileIdle()
        assertEquals(1, notified)

        connection.restore()
        assertEquals(2, headset.linksOpened)
        connection.restore()
        assertEquals(2, headset.linksOpened)
    }

    @Test
    fun closed_connection_does_not_reconnect() = runTest {
        val headset = FakeHeadset(key)
        val connection = connection(headset)
        connection.open(key, null, null)
        connection.close()

        expectDisconnected { connection.command(QuestCommand.DeviceStatus) }
        expectDisconnected { connection.restore() }
        assertEquals(1, headset.openAttempts)
    }

    @Test
    fun headset_errors_surface_as_plain_sentences() = runTest {
        val headset = FakeHeadset(key)
        headset.handlers[QuestCommand.SetDeveloperMode.code] = {
            FakeHeadset.Reply(errorCode = RequestError.OPERATION_NOT_ALLOWED, errorText = "Developer mode is blocked, do NUX OTA first")
        }
        val connection = connection(headset)
        connection.open(key, null, null)
        try {
            connection.command(QuestCommand.SetDeveloperMode)
            fail("Expected the headset to refuse")
        } catch (expected: QuestRequestException) {
            assertEquals(RequestError.OPERATION_NOT_ALLOWED, expected.errorCode)
            assertTrue(expected.message.orEmpty().contains("Force USB ADB"))
            assertFalse(expected.message.orEmpty().contains("NUX"))
        }
        assertEquals(1, headset.linksOpened)
    }
}
