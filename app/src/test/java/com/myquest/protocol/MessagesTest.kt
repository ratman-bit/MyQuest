package com.myquest.protocol

import com.myquest.protocol.proto.BoolResponse
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.DevicePinRequest
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.proto.ForgetWifiRequest
import com.myquest.protocol.proto.IntResponse
import com.myquest.protocol.proto.RequestEnvelope
import com.myquest.protocol.proto.RequestErrorResponse
import com.myquest.protocol.proto.ResponseEnvelope
import com.myquest.protocol.proto.SetBoolRequest
import com.myquest.protocol.proto.SetDeveloperModeRequest
import com.myquest.protocol.proto.WifiConnectionRequest
import com.myquest.protocol.proto.WifiNetworkMessage
import com.myquest.protocol.proto.WifiScanResponse
import com.myquest.protocol.proto.WifiStatusResponse
import com.myquest.protocol.wire.decodeFields
import com.myquest.protocol.wire.encodeMessage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun request_envelope_matches_the_wire_format() {
        val encoded = RequestEnvelope(
            messageType = 1,
            command = 8001,
            sequence = 5,
            payload = bytes(0x08, 0x01),
            deviceAddress = "AB",
        ).encode()
        assertArrayEquals(
            bytes(0x08, 0x01, 0x10, 0xC1, 0x3E, 0x18, 0x05, 0x22, 0x02, 0x08, 0x01, 0x2A, 0x02, 0x41, 0x42),
            encoded,
        )
    }

    @Test
    fun request_envelope_leaves_out_an_absent_payload() {
        val encoded = RequestEnvelope(1, 1, 0, null, "A").encode()
        assertArrayEquals(bytes(0x08, 0x01, 0x10, 0x01, 0x18, 0x00, 0x2A, 0x01, 0x41), encoded)
    }

    @Test
    fun false_and_zero_are_written_explicitly() {
        assertArrayEquals(bytes(0x08, 0x00), SetBoolRequest(false).encode())
        assertArrayEquals(bytes(0x08, 0x01), SetBoolRequest(true).encode())
        assertArrayEquals(bytes(0x08, 0x00), SetDeveloperModeRequest(0).encode())
    }

    @Test
    fun placeholder_login_carries_the_user_id_and_clears_the_youth_flags() {
        val encoded = CombinedAccessTokenRequest(
            metaAccessToken = "0",
            oculusAccessToken = "0",
            oculusUserId = "1",
            metaUserId = "1",
            createSalsaAccount = false,
            salsaStatus = 0,
        ).encode()
        assertArrayEquals(
            bytes(0x0A, 0x01, 0x30, 0x12, 0x01, 0x30, 0x1A, 0x01, 0x31, 0x22, 0x01, 0x31, 0x28, 0x00, 0x30, 0x00),
            encoded,
        )
    }

    @Test
    fun real_login_omits_the_youth_flags() {
        val encoded = CombinedAccessTokenRequest("m", "o", "7").encode()
        assertArrayEquals(bytes(0x0A, 0x01, 0x6D, 0x12, 0x01, 0x6F, 0x1A, 0x01, 0x37), encoded)
    }

    @Test
    fun pin_request_names_the_lock_method() {
        assertArrayEquals(
            bytes(0x0A, 0x04, 0x31, 0x32, 0x33, 0x34, 0x18, 0x02),
            DevicePinRequest(newPin = "1234", oldPin = null, method = 2).encode(),
        )
    }

    @Test
    fun wifi_request_sends_the_security_type() {
        val encoded = WifiConnectionRequest(ssid = "Home", password = "pw", authenticationType = 3).encode()
        assertArrayEquals(bytes(0x0A, 0x04, 0x48, 0x6F, 0x6D, 0x65, 0x12, 0x02, 0x70, 0x77, 0x18, 0x03), encoded)
    }

    @Test
    fun response_envelope_without_a_sequence_is_recognisable() {
        val response = ResponseEnvelope.decode(bytes(0x10, 0x01, 0x1A, 0x02, 0x08, 0x13))
        assertNull(response.echoedSequence)
        assertEquals(1, response.status)
        assertEquals(19, RequestErrorResponse.decode(response.payload!!).errorCode)
    }

    @Test
    fun error_reply_exposes_code_and_text() {
        val body = encodeMessage {
            int32(1, 19)
            string(2, "ADB mode is blocked, do NUX OTA first")
        }
        val error = RequestErrorResponse.decode(body)
        assertEquals(19, error.errorCode)
        assertEquals("ADB mode is blocked, do NUX OTA first", error.details)
        assertNull(error.description)
    }

    @Test
    fun scalar_replies_decode_and_tolerate_empty_bodies() {
        assertEquals(true, BoolResponse.decode(bytes(0x08, 0x01)).enabled)
        assertEquals(false, BoolResponse.decode(bytes(0x08, 0x00)).enabled)
        assertNull(BoolResponse.decode(ByteArray(0)).enabled)
        assertEquals(300, IntResponse.decode(bytes(0x08, 0xAC, 0x02)).value)
    }

    @Test
    fun device_status_reads_setup_fields_and_skips_unknown_ones() {
        val body = encodeMessage {
            uint32(1, 87)
            bool(13, true)
            bool(14, false)
            string(15, "10.0.0.9")
            bool(31, true)
            uint32(33, 40)
            bool(51, true)
            bool(52, false)
            bool(62, true)
            bool(72, false)
            int32(73, 9)
            string(92, "SERIAL123")
            string(200, "ignored")
            uint64(201, 123456789L)
        }
        val status = DeviceStatusResponse.decode(body)
        assertEquals(87, status.batteryLevel)
        assertEquals(true, status.wifiConnected)
        assertEquals(false, status.wifiOculusReachable)
        assertEquals("10.0.0.9", status.wifiIpAddress)
        assertEquals(true, status.otaAvailable)
        assertEquals(40, status.headsetUpdatePercent)
        assertEquals(true, status.horizonLoggedIn)
        assertEquals(false, status.horizonMetaLoggedIn)
        assertEquals(true, status.adbEnabled)
        assertEquals(false, status.nuxCompleted)
        assertEquals(9, status.nuxStatusCode)
        assertEquals("SERIAL123", status.serial)
        assertNull(status.pinConfigured)
    }

    @Test
    fun wifi_messages_round_trip() {
        val network = WifiNetworkMessage(ssid = "Café 5G", capabilities = listOf(3, 1), signalLevel = -61)
        assertEquals(network, WifiNetworkMessage.decode(network.encode()))

        val scan = encodeMessage {
            message(1, network.encode())
            message(1, WifiNetworkMessage(ssid = "Open").encode())
            string(2, "00:11:22:33:44:55")
        }
        val decoded = WifiScanResponse.decode(scan)
        assertEquals(listOf("Café 5G", "Open"), decoded.networks.map { it.ssid })
        assertEquals("00:11:22:33:44:55", decoded.deviceMacAddress)

        val status = encodeMessage {
            bool(1, true)
            message(2, network.encode())
            int32(3, 2)
            message(4, network.encode())
        }
        val wifi = WifiStatusResponse.decode(status)
        assertEquals(true, wifi.enabled)
        assertEquals("Café 5G", wifi.currentNetwork?.ssid)
        assertEquals(2, wifi.reachability)
        assertEquals(1, wifi.storedNetworks.size)
    }

    @Test
    fun forget_request_nests_the_network() {
        var nested: ByteArray? = null
        decodeFields(ForgetWifiRequest(WifiNetworkMessage(ssid = "Home")).encode()) { field, _, reader ->
            if (field == 1) { nested = reader.readBytes(); true } else false
        }
        assertEquals("Home", WifiNetworkMessage.decode(nested!!).ssid)
    }

    @Test
    fun negative_numbers_survive_the_varint_encoding() {
        val body = encodeMessage { int32(3, -61) }
        assertTrue(body.size > 2)
        var value = 0
        decodeFields(body) { field, _, reader ->
            if (field == 3) { value = reader.readInt32(); true } else false
        }
        assertEquals(-61, value)
    }
}
