package com.myquest.data.adb

import com.myquest.protocol.proto.AdbPairingInfoResponse
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WirelessPairingTest {

    @Test
    fun returnsImmediatelyWhenStartIncludesConnectPort() = runTest {
        var detailCalls = 0
        var sleeps = 0
        val resolved = resolveWirelessPairing(
            readDetails = {
                detailCalls++
                AdbPairingInfoResponse("", 0, "", 0)
            },
            startPairing = {
                AdbPairingInfoResponse("192.168.1.40", 37111, "123456", 42888)
            },
            sleep = { sleeps++ },
        )
        assertEquals(42888, resolved?.info?.connectPort)
        assertEquals(42888, resolved?.preferredConnectPort)
        assertNull(resolved?.fallbackConnectPort)
        assertEquals(1, detailCalls)
        assertEquals(0, sleeps)
    }

    @Test
    fun waitsBrieflyForConnectPortBroadcastAfterPairingInfoArrives() = runTest {
        val responses = ArrayDeque(
            listOf(
                AdbPairingInfoResponse("", 0, "", 0),
                AdbPairingInfoResponse("192.168.1.40", 37111, "123456", 0),
                AdbPairingInfoResponse("192.168.1.40", 37111, "123456", 0),
                AdbPairingInfoResponse("192.168.1.40", 37111, "123456", 44123),
            ),
        )
        val resolved = resolveWirelessPairing(
            readDetails = { responses.removeFirstOrNull() },
            startPairing = { AdbPairingInfoResponse("", 0, "", 0) },
            sleep = {},
        )
        assertEquals(44123, resolved?.info?.connectPort)
        assertEquals(44123, resolved?.preferredConnectPort)
        assertNull(resolved?.fallbackConnectPort)
    }

    @Test
    fun preservesPriorConnectPortWipedByStart() = runTest {
        val responses = ArrayDeque(
            listOf(
                AdbPairingInfoResponse("192.168.1.40", 35000, "999999", 41999),
                AdbPairingInfoResponse("192.168.1.40", 38111, "654321", 0),
                AdbPairingInfoResponse("192.168.1.40", 38111, "654321", 0),
            ),
        )
        val resolved = resolveWirelessPairing(
            readDetails = { responses.removeFirstOrNull() ?: AdbPairingInfoResponse("192.168.1.40", 38111, "654321", 0) },
            startPairing = { AdbPairingInfoResponse("", 0, "", 0) },
            connectPortPolls = 2,
            sleep = {},
        )
        assertEquals(0, resolved?.info?.connectPort)
        assertEquals(41999, resolved?.fallbackConnectPort)
        assertEquals(41999, resolved?.preferredConnectPort)
    }

    @Test
    fun fallsBackToCachedConnectPortWhenHeadsetReturnsZero() = runTest {
        val responses = ArrayDeque(
            listOf(
                AdbPairingInfoResponse("", 0, "", 0),
                AdbPairingInfoResponse("192.168.1.40", 38111, "654321", 0),
            ),
        )
        val resolved = resolveWirelessPairing(
            readDetails = { responses.removeFirstOrNull() ?: AdbPairingInfoResponse("192.168.1.40", 38111, "654321", 0) },
            startPairing = { AdbPairingInfoResponse("", 0, "", 0) },
            cachedConnectPort = 43210,
            connectPortPolls = 2,
            sleep = {},
        )
        assertEquals(43210, resolved?.fallbackConnectPort)
        assertEquals(43210, resolved?.preferredConnectPort)
    }

    @Test
    fun freshConnectPortOverridesPriorAndCachedPorts() = runTest {
        val responses = ArrayDeque(
            listOf(
                AdbPairingInfoResponse("192.168.1.40", 35000, "999999", 41000),
                AdbPairingInfoResponse("192.168.1.40", 38111, "654321", 45555),
            ),
        )
        val resolved = resolveWirelessPairing(
            readDetails = { responses.removeFirstOrNull() },
            startPairing = { AdbPairingInfoResponse("", 0, "", 0) },
            cachedConnectPort = 40000,
            sleep = {},
        )
        assertEquals(45555, resolved?.info?.connectPort)
        assertNull(resolved?.fallbackConnectPort)
        assertEquals(45555, resolved?.preferredConnectPort)
    }

    @Test
    fun returnsNullWhenPairingInfoNeverArrives() = runTest {
        val resolved = resolveWirelessPairing(
            readDetails = { AdbPairingInfoResponse("", 0, "", 0) },
            startPairing = { AdbPairingInfoResponse("", 0, "", 0) },
            pairingPolls = 3,
            sleep = {},
        )
        assertNull(resolved)
    }
}
