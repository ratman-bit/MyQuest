package com.myquest.protocol

import com.myquest.protocol.client.HeadsetErrors
import com.myquest.protocol.client.QuestRequestException
import com.myquest.protocol.command.RequestError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadsetErrorsTest {

    @Test
    fun unsupported_command_reads_as_a_firmware_limit() {
        assertEquals(
            "This is not available on this headset's firmware.",
            HeadsetErrors.describe(RequestError.UNSUPPORTED_METHOD, "Not implemented"),
        )
    }

    @Test
    fun setup_stage_gate_points_at_the_ways_forward() {
        val message = HeadsetErrors.describe(RequestError.OPERATION_NOT_ALLOWED, "ADB mode is blocked, do NUX OTA first")
        assertTrue(message.contains("automatic setup"))
        assertTrue(message.contains("Force USB ADB"))
        assertFalse(message.contains("NUX"))
    }

    @Test
    fun account_block_is_told_apart_from_the_setup_stage_gate() {
        val message = HeadsetErrors.describe(RequestError.OPERATION_NOT_ALLOWED, "Developer mode is blocked for this account")
        assertTrue(message.contains("account"))
        assertFalse(message.contains("update check"))
    }

    @Test
    fun wifi_errors_are_specific() {
        assertEquals("The Wi-Fi password is wrong.", HeadsetErrors.describe(RequestError.WIFI_INVALID_AUTH, null))
        assertTrue(HeadsetErrors.describe(RequestError.WIFI_NO_INTERNET, null).contains("Meta's servers"))
        assertTrue(HeadsetErrors.describe(RequestError.WIFI_IP_CONFIG_FAIL, null).contains("IP address"))
    }

    @Test
    fun generic_errors_keep_what_the_headset_said() {
        assertEquals(
            "The headset rejected the request. (NUX OTA already completed)",
            HeadsetErrors.describe(RequestError.BAD_REQUEST, " NUX OTA already completed "),
        )
        assertEquals("The headset rejected the request.", HeadsetErrors.describe(RequestError.BAD_REQUEST, null))
    }

    @Test
    fun unknown_codes_stay_visible() {
        assertEquals("The headset reported error 777. (odd)", HeadsetErrors.describe(777, "odd"))
        assertEquals("The headset reported an error.", HeadsetErrors.describe(null, null))
    }

    @Test
    fun every_known_code_has_a_sentence_without_raw_code_numbers() {
        val codes = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 11, 12, 13, 14, 15, 16, 17, 18, 19, 401, 402, 403, 801, 901, 1002, 1003, 1004, 1005)
        for (code in codes) {
            val message = HeadsetErrors.describe(code, null)
            assertTrue("code $code", message.endsWith("."))
            assertFalse("code $code", message.contains("error $code"))
        }
    }

    @Test
    fun request_exception_uses_the_plain_sentence_and_keeps_the_details() {
        val error = QuestRequestException(RequestError.BAD_LOCK_PIN, null, "Incorrect pin")
        assertEquals("That PIN is wrong.", error.message)
        assertEquals(RequestError.BAD_LOCK_PIN, error.errorCode)
        assertEquals("Incorrect pin", error.details)
    }
}
