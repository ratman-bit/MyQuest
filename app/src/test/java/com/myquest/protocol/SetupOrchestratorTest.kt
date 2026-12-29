package com.myquest.protocol

import com.myquest.protocol.client.ProtocolGeneration
import com.myquest.protocol.client.QuestDisconnectedException
import com.myquest.protocol.client.QuestRequestException
import com.myquest.protocol.command.ErrorDetail
import com.myquest.protocol.command.RequestError
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.protocol.setup.NuxState
import com.myquest.protocol.setup.SetupEvent
import com.myquest.protocol.setup.SetupMode
import com.myquest.protocol.setup.SetupOptions
import com.myquest.protocol.setup.SetupOrchestrator
import com.myquest.protocol.setup.SetupTarget
import com.myquest.protocol.setup.StepStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SetupOrchestratorTest {

    private class FakeTarget : SetupTarget {
        override var authenticated = false
        override var generation = ProtocolGeneration.Legacy
        var nuxCompletedSupported = true
        var skipErrors = ArrayDeque<QuestRequestException>()
        var skipResult: Int? = -999
        var skipRestart: Boolean? = null
        val calls = mutableListOf<String>()
        var combined: CombinedAccessTokenRequest? = null
        var combinedSupported = true
        var claimError: QuestRequestException? = null
        var state = NuxState.NewDevice
        var wifiConnected = true
        var reachesMeta: Boolean? = true
        var pollsUntilUpdateCheckEnds = 2
        var pollsUntilWifi = 0
        var pollsUntilComplete = 2
        var dropLinkAtPoll = -1
        var polls = 0

        fun count(name: String) = calls.count { it == name }

        override suspend fun claimDevice(deviceKey: ByteArray) {
            calls += "claim"
            claimError?.let { throw it }
            authenticated = true
        }

        override suspend fun setOtaUpdatesEnabled(enabled: Boolean) {
            calls += "updates=$enabled"
        }

        override suspend fun submitCombinedAccessToken(request: CombinedAccessTokenRequest) {
            calls += "combined"
            if (!combinedSupported) throw QuestRequestException(RequestError.UNSUPPORTED_METHOD, null, "Not implemented")
            combined = request
        }

        override suspend fun submitMetaAccessToken(accessToken: String, userId: String?) {
            calls += "meta:$accessToken:$userId"
        }

        override suspend fun submitOculusAccessToken(accessToken: String, userId: String?) {
            calls += "oculus:$accessToken:$userId"
        }

        override suspend fun setSafetyWarningAcknowledged(acknowledged: Boolean) {
            calls += "safety=$acknowledged"
        }

        override suspend fun skipFirstTimeSetup(restart: Boolean) {
            calls += "skipSetup"
            skipRestart = restart
            skipErrors.removeFirstOrNull()?.let { throw it }
            skipResult = 0
            state = NuxState.Complete
        }

        override suspend fun firstTimeSetupSkipResult(): Int? {
            calls += "skipResult"
            return skipResult
        }

        override suspend fun markNuxCompleted() {
            calls += "nuxCompleted"
            if (!nuxCompletedSupported) throw QuestRequestException(RequestError.UNSUPPORTED_METHOD, null, "un-supported: NUX_COMPLETED")
            if (state == NuxState.NoUpdate || state == NuxState.UpdateReady) state = NuxState.WaitingForApps
        }

        override suspend fun skipAppsDownload() {
            calls += "skipApps"
            if (state == NuxState.WaitingForApps) state = NuxState.NotifyEndpoint
        }

        override suspend fun deviceStatus(): DeviceStatusResponse {
            polls++
            if (polls == dropLinkAtPoll) throw QuestDisconnectedException("Lost the Bluetooth connection to the headset.")
            if (!wifiConnected && pollsUntilWifi > 0 && --pollsUntilWifi == 0) wifiConnected = true
            if (wifiConnected) {
                when (state) {
                    NuxState.NewDevice -> if (--pollsUntilUpdateCheckEnds <= 0) state = NuxState.NoUpdate
                    NuxState.NotifyEndpoint -> if (--pollsUntilComplete <= 0) state = NuxState.Complete
                    else -> Unit
                }
            }
            return DeviceStatusResponse(
                wifiConnected = wifiConnected,
                wifiOculusReachable = reachesMeta,
                horizonLoggedIn = combined != null,
                horizonMetaLoggedIn = combined != null,
                nuxStatusCode = state.code,
            )
        }
    }

    private val key = ByteArray(32) { 3 }

    private fun anonymous(blockSystemUpdate: Boolean = true) = SetupOptions(
        mode = SetupMode.AnonymousAutomatic,
        deviceKey = key,
        blockSystemUpdate = blockSystemUpdate,
    )

    private suspend fun TestScope.run(target: FakeTarget, options: SetupOptions): List<SetupEvent> =
        SetupOrchestrator(clock = { currentTime }).execute(target, options).toList()

    private fun List<SetupEvent>.finished(id: String): SetupEvent.StepFinished? =
        filterIsInstance<SetupEvent.StepFinished>().lastOrNull { it.id == id }

    private fun List<SetupEvent>.completed(): SetupEvent.Completed = last() as SetupEvent.Completed

    private fun modern() = FakeTarget().apply { generation = ProtocolGeneration.Modern }

    @Test
    fun latest_firmware_pairs_signs_in_and_skips_setup() = runTest {
        val target = modern()
        val events = run(target, anonymous())

        assertEquals(listOf("claim", "combined", "safety=true", "skipSetup"), target.calls)
        assertTrue(events.completed().success)
        assertTrue(events.completed().headsetRestarting)
        assertEquals(true, target.skipRestart)
        assertEquals(StepStatus.Done, events.finished("skip_setup")?.status)
        assertNull(events.finished("block_update"))
        assertNull(events.finished("wifi"))
    }

    @Test
    fun latest_firmware_can_skip_setup_without_restarting() = runTest {
        val target = modern()
        val events = run(target, anonymous().copy(restartWhenDone = false))

        assertEquals(false, target.skipRestart)
        assertTrue(events.completed().success)
        assertFalse(events.completed().headsetRestarting)
    }

    @Test
    fun skip_counts_as_done_when_only_developer_mode_was_refused() = runTest {
        val target = modern()
        target.skipErrors += QuestRequestException(
            RequestError.OPERATION_NOT_ALLOWED,
            null,
            "NUX skipped, but developer mode is blocked, user is not a registered developer",
            ErrorDetail.NOT_DEVELOPER,
        )
        val events = run(target, anonymous())

        assertTrue(events.completed().success)
        assertEquals(StepStatus.Done, events.finished("skip_setup")?.status)
        assertEquals(1, target.count("skipSetup"))
    }

    @Test
    fun skip_sends_the_account_again_when_the_headset_dropped_it() = runTest {
        val target = modern()
        target.skipErrors += QuestRequestException(
            RequestError.UNKNOWN,
            null,
            "java.lang.Exception: Skipping First Time NUX is only available for authenticated users in DEFAULT mode",
        )
        val events = run(target, anonymous())

        assertTrue(events.completed().success)
        assertEquals(2, target.count("combined"))
        assertEquals(2, target.count("skipSetup"))
    }

    @Test
    fun skip_failure_is_reported_with_the_headset_reason() = runTest {
        val target = modern()
        repeat(3) {
            target.skipErrors += QuestRequestException(RequestError.UNKNOWN, null, "OTA Intent Service Error Code: 1")
        }
        val events = run(target, anonymous())

        assertFalse(events.completed().success)
        assertEquals(StepStatus.Failed, events.finished("skip_setup")?.status)
        assertEquals(1, target.count("skipSetup"))
    }

    @Test
    fun old_style_flow_switches_to_skipping_when_the_update_check_command_is_gone() = runTest {
        val target = FakeTarget().apply { nuxCompletedSupported = false }
        val events = run(target, anonymous())

        assertTrue(events.completed().success)
        assertEquals(1, target.count("nuxCompleted"))
        assertEquals(1, target.count("skipSetup"))
        assertEquals(StepStatus.Done, events.finished("finish")?.status)
    }

    @Test
    fun fresh_headset_is_taken_to_complete() = runTest {
        val target = FakeTarget()
        val events = run(target, anonymous())

        assertTrue(events.completed().success)
        assertEquals(StepStatus.Done, events.finished("claim_device")?.status)
        assertEquals(StepStatus.Done, events.finished("finish")?.status)
        assertEquals(1, target.count("claim"))
        assertEquals(1, target.count("nuxCompleted"))
        assertTrue(target.count("skipApps") >= 1)
        assertTrue(events.completed().summary.orEmpty().contains("account present"))
    }

    @Test
    fun update_is_blocked_before_the_account_and_wifi_steps() = runTest {
        val target = FakeTarget()
        run(target, anonymous())
        assertEquals(listOf("claim", "updates=false", "combined", "safety=true"), target.calls.take(4))
    }

    @Test
    fun updates_are_left_alone_when_the_user_keeps_them_on() = runTest {
        val target = FakeTarget()
        run(target, anonymous(blockSystemUpdate = false))
        assertEquals(0, target.count("updates=false"))
    }

    @Test
    fun placeholder_account_is_not_marked_as_a_youth_account() = runTest {
        val target = FakeTarget()
        run(target, anonymous())
        val request = assertNotNullAnd(target.combined)
        assertEquals("0", request.metaAccessToken)
        assertEquals("0", request.oculusAccessToken)
        assertEquals("1", request.oculusUserId)
        assertEquals(false, request.createSalsaAccount)
        assertEquals(0, request.salsaStatus)
    }

    @Test
    fun older_firmware_falls_back_to_separate_token_commands() = runTest {
        val target = FakeTarget().apply { combinedSupported = false }
        val events = run(target, anonymous())
        assertEquals(StepStatus.Done, events.finished("account")?.status)
        assertTrue(target.calls.contains("meta:0:1"))
        assertTrue(target.calls.contains("oculus:0:1"))
    }

    @Test
    fun already_paired_headset_is_not_claimed_again() = runTest {
        val target = FakeTarget().apply { authenticated = true }
        val events = run(target, anonymous())
        assertEquals(0, target.count("claim"))
        assertNull(events.finished("claim_device"))
        assertTrue(events.completed().success)
    }

    @Test
    fun rejected_claim_stops_setup_with_the_headset_reason() = runTest {
        val target = FakeTarget().apply {
            claimError = QuestRequestException(RequestError.AUTHENTICATION_FAILURE, null, "nope")
        }
        val events = run(target, anonymous())
        assertFalse(events.completed().success)
        assertEquals(StepStatus.Failed, events.finished("claim_device")?.status)
        assertTrue(events.finished("claim_device")?.detail.orEmpty().contains("factory reset"))
        assertEquals(listOf("claim"), target.calls)
    }

    @Test
    fun waits_for_wifi_and_asks_the_user_to_pick_a_network() = runTest {
        val target = FakeTarget().apply {
            wifiConnected = false
            pollsUntilWifi = 5
        }
        val events = run(target, anonymous())
        val prompt = events.filterIsInstance<SetupEvent.StepProgress>().first { it.id == "wifi" }
        assertTrue(prompt.detail.contains("Pick a network"))
        assertEquals(StepStatus.Done, events.finished("wifi")?.status)
        assertTrue(events.completed().success)
    }

    @Test
    fun gives_up_on_wifi_after_ten_minutes() = runTest {
        val target = FakeTarget().apply { wifiConnected = false }
        val events = run(target, anonymous())
        assertEquals(StepStatus.Skipped, events.finished("wifi")?.status)
        assertFalse(events.completed().success)
        assertNull(events.finished("finish"))
        assertTrue(currentTime >= 600_000L)
    }

    @Test
    fun stops_instead_of_installing_a_downloaded_update() = runTest {
        val target = FakeTarget().apply { state = NuxState.UpdateReady }
        val events = run(target, anonymous())
        assertEquals(StepStatus.Skipped, events.finished("finish")?.status)
        assertFalse(events.completed().success)
        assertEquals(0, target.count("nuxCompleted"))
    }

    @Test
    fun continues_past_a_downloaded_update_when_updates_are_allowed() = runTest {
        val target = FakeTarget().apply { state = NuxState.UpdateReady }
        val events = run(target, anonymous(blockSystemUpdate = false))
        assertEquals(1, target.count("nuxCompleted"))
        assertTrue(events.completed().success)
    }

    @Test
    fun placeholder_account_is_sent_again_while_the_headset_finalizes() = runTest {
        val target = FakeTarget().apply {
            state = NuxState.NotifyEndpoint
            pollsUntilComplete = 12
        }
        val events = run(target, anonymous())
        assertTrue(events.completed().success)
        assertTrue(target.count("combined") >= 3)
    }

    @Test
    fun real_account_is_not_sent_again() = runTest {
        val target = FakeTarget().apply {
            state = NuxState.NotifyEndpoint
            pollsUntilComplete = 12
        }
        val options = SetupOptions(
            mode = SetupMode.LoggedInAutomatic,
            deviceKey = key,
            oculusAccessToken = "oc",
            oculusUserId = "42",
            metaAccessToken = "fb",
        )
        val events = run(target, options)
        assertTrue(events.completed().success)
        assertEquals(1, target.count("combined"))
        assertNull(target.combined?.createSalsaAccount)
    }

    @Test
    fun missing_tokens_fail_the_account_step_before_anything_is_sent() = runTest {
        val target = FakeTarget()
        val options = SetupOptions(mode = SetupMode.LoggedInAutomatic, deviceKey = key, oculusAccessToken = "oc")
        val events = run(target, options)
        assertEquals(StepStatus.Failed, events.finished("account")?.status)
        assertEquals(0, target.count("combined"))
        assertNull(events.finished("wifi"))
        assertFalse(events.completed().success)
    }

    @Test
    fun network_without_internet_is_reported_instead_of_waiting_forever() = runTest {
        val target = FakeTarget().apply {
            reachesMeta = false
            pollsUntilUpdateCheckEnds = Int.MAX_VALUE
        }
        val events = run(target, anonymous())
        assertEquals(StepStatus.Skipped, events.finished("finish")?.status)
        assertTrue(events.finished("finish")?.detail.orEmpty().contains("cannot reach the internet"))
        assertTrue(currentTime < 120_000L)
    }

    @Test
    fun lost_link_ends_setup_with_the_reason() = runTest {
        val target = FakeTarget().apply { dropLinkAtPoll = 3 }
        val events = run(target, anonymous())
        assertEquals(StepStatus.Failed, events.finished("finish")?.status)
        assertTrue(events.finished("finish")?.detail.orEmpty().contains("Bluetooth"))
        assertFalse(events.completed().success)
    }

    @Test
    fun every_started_step_is_finished() = runTest {
        val events = run(FakeTarget(), anonymous())
        val started = events.filterIsInstance<SetupEvent.StepStarted>().map { it.id }
        val finished = events.filterIsInstance<SetupEvent.StepFinished>().map { it.id }.toSet()
        assertTrue(started.all { it in finished })
        assertEquals(1, events.count { it is SetupEvent.Completed })
    }

    private fun <T : Any> assertNotNullAnd(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
