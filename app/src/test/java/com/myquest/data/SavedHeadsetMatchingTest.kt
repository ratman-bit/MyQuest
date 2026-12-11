package com.myquest.data

import com.myquest.data.adb.AdbPairingInstructions
import com.myquest.protocol.ble.DiscoveredHeadset
import com.myquest.protocol.proto.AdbPairingInfoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedHeadsetMatchingTest {

    private fun headset(address: String, serial: String?, rssi: Int = -50) =
        DiscoveredHeadset(address = address, name = "Quest 2", rssi = rssi, advertisesCompanionService = true, serial = serial)

    @Test
    fun same_serial_matches_regardless_of_case_and_spacing() {
        assertTrue(SerialMatcher.matches("2QTESTAA00C0001", " 2qtestaa00c0001 "))
    }

    @Test
    fun shortened_serial_from_the_advertisement_matches_the_full_one() {
        assertTrue(SerialMatcher.matches("2QTESTAA00C0001", "2QTESTAA"))
        assertTrue(SerialMatcher.matches("C0001AB", "2QTESTAA00C0001AB"))
    }

    @Test
    fun different_or_missing_serials_do_not_match() {
        assertFalse(SerialMatcher.matches("2QTESTAA00C0001", "2QTESTBB11D0002"))
        assertFalse(SerialMatcher.matches(null, "2QTESTAA00C0001"))
        assertFalse(SerialMatcher.matches("", ""))
    }

    @Test
    fun fragments_too_short_to_be_unique_do_not_match() {
        assertFalse(SerialMatcher.matches("2QTESTAA00C0001", "2QTES"))
    }

    @Test
    fun scan_list_order_depends_on_serial_and_not_on_signal() {
        val near = headset("AA:00", "2B", rssi = -30)
        val far = headset("BB:00", "1A", rssi = -90)
        val unnamed = headset("00:01", null, rssi = -20)
        val sorted = listOf(unnamed, near, far).sortedWith(DiscoveredHeadset.stableOrder)
        assertEquals(listOf(far, near, unnamed), sorted)

        val swapped = listOf(near.copy(rssi = -95), far.copy(rssi = -25), unnamed).sortedWith(DiscoveredHeadset.stableOrder)
        assertEquals(listOf("BB:00", "AA:00", "00:01"), swapped.map { it.address })
    }

    @Test
    fun headsets_without_a_serial_are_ordered_by_address() {
        val sorted = listOf(headset("CC", null), headset("AA", null), headset("BB", null))
            .sortedWith(DiscoveredHeadset.stableOrder)
        assertEquals(listOf("AA", "BB", "CC"), sorted.map { it.address })
    }

    @Test
    fun pairing_commands_are_built_from_the_headset_reply() {
        val instructions = AdbPairingInstructions.from(AdbPairingInfoResponse("192.168.0.20", 40100, "123456", 0))
        assertEquals("adb pair 192.168.0.20:40100 123456", instructions?.pairCommand)
        assertNull(instructions?.connectCommand)
        assertEquals("adb connect 192.168.0.20:40200", instructions?.withConnectPort(40200)?.connectCommand)
    }

    @Test
    fun reported_connect_port_is_used_when_the_firmware_provides_one() {
        val instructions = AdbPairingInstructions.from(AdbPairingInfoResponse("10.0.0.5", 40001, "123456", 40002))
        assertEquals("adb connect 10.0.0.5:40002", instructions?.connectCommand)
    }

    @Test
    fun incomplete_pairing_details_give_no_commands() {
        assertNull(AdbPairingInstructions.from(AdbPairingInfoResponse(null, 40100, "123456", null)))
        assertNull(AdbPairingInstructions.from(AdbPairingInfoResponse("10.0.0.5", 0, "123456", null)))
        assertNull(AdbPairingInstructions.from(AdbPairingInfoResponse("10.0.0.5", 40100, "", null)))
    }
}
