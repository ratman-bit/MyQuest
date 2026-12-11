package com.myquest.protocol.setup

import com.myquest.protocol.client.QuestClient
import com.myquest.protocol.client.QuestProtocolException
import com.myquest.protocol.client.QuestRequestException
import com.myquest.protocol.client.QuestSessionLostException
import com.myquest.protocol.profile.FirmwareProfile
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.DeviceStatusResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

class SetupOrchestrator {

    fun execute(client: QuestClient, profile: FirmwareProfile, options: SetupOptions): Flow<SetupEvent> = flow {
        if (options.mode == SetupMode.Manual) {
            emit(SetupEvent.Completed(true))
            return@flow
        }

        val outcome = Outcome()

        if (!client.handshake.authenticated && options.deviceKey != null) {
            step("claim_device", "Pairing with headset", outcome, required = true) {
                client.claimDevice(options.deviceKey)
            }
        }
        if (!client.handshake.authenticated) {
            emit(SetupEvent.StepFinished("claim_device", StepStatus.Failed, "Could not pair with the headset"))
            emit(SetupEvent.Completed(false))
            return@flow
        }

        if (options.blockSystemUpdate) {
            step("block_update", "Blocking system update", outcome) {
                client.setOtaUpdatesEnabled(false)
            }
        }

        val signedIn = account(client, profile, options, outcome)

        if (options.acknowledgeSafetyWarning) {
            step("safety_warning", "Acknowledging safety warning", outcome) {
                client.setSafetyWarningAcknowledged(true)
            }
        }

        var finalStatus: DeviceStatusResponse? = null
        if (options.completeNux && signedIn && waitForWifi(client, outcome)) {
            finalStatus = finishSetup(client, profile, options, outcome)
        }
        emit(SetupEvent.Completed(outcome.success, summarize(finalStatus ?: readStatus(client))))
    }

    private class Login(
        val metaToken: String,
        val oculusToken: String,
        val oculusUserId: String,
        val metaUserId: String?,
        val youthAccount: Boolean?,
    )

    private fun loginFor(options: SetupOptions): Login {
        val anonymous = options.mode == SetupMode.AnonymousAutomatic
        val meta = if (anonymous) options.anonymousToken else options.metaAccessToken
        val oculus = if (anonymous) options.anonymousToken else options.oculusAccessToken
        val userId = if (anonymous) options.anonymousUserId else options.oculusUserId
        if (meta.isNullOrBlank() || oculus.isNullOrBlank() || userId.isNullOrBlank()) {
            throw QuestProtocolException("Meta token, Oculus token and Oculus user id are all required")
        }
        return Login(
            metaToken = meta,
            oculusToken = oculus,
            oculusUserId = userId,
            metaUserId = if (anonymous) options.anonymousUserId else options.metaUserId,
            youthAccount = if (anonymous) false else null,
        )
    }

    suspend fun signInOnce(client: QuestClient, profile: FirmwareProfile, options: SetupOptions) {
        signIn(client, profile, loginFor(options))
    }

    private suspend fun FlowCollector<SetupEvent>.account(
        client: QuestClient,
        profile: FirmwareProfile,
        options: SetupOptions,
        outcome: Outcome,
    ): Boolean {
        val anonymous = options.mode == SetupMode.AnonymousAutomatic
        var done = false
        step("account", if (anonymous) "Creating local account" else "Signing in", outcome, required = true) {
            signIn(client, profile, loginFor(options))
            done = true
        }
        return done
    }

    private suspend fun signIn(client: QuestClient, profile: FirmwareProfile, login: Login) {
        if (profile.capabilities.supportsCombinedAccessToken) {
            try {
                client.submitCombinedAccessToken(
                    CombinedAccessTokenRequest(
                        metaAccessToken = login.metaToken,
                        oculusAccessToken = login.oculusToken,
                        oculusUserId = login.oculusUserId,
                        metaUserId = login.metaUserId,
                        createSalsaAccount = login.youthAccount,
                        salsaStatus = login.youthAccount?.let { 0 },
                    ),
                )
                return
            } catch (error: QuestRequestException) {
                android.util.Log.d("MyQuestProto", "combined sign-in rejected: ${error.message}")
            }
        }
        client.submitMetaAccessToken(login.metaToken, login.metaUserId)
        client.submitOculusAccessToken(login.oculusToken, login.oculusUserId)
    }

    private suspend fun FlowCollector<SetupEvent>.waitForWifi(client: QuestClient, outcome: Outcome): Boolean {
        val id = "wifi"
        emit(SetupEvent.StepStarted(id, "Connecting headset to Wi-Fi"))
        var prompted = false
        val deadline = System.currentTimeMillis() + WIFI_WAIT_MS
        while (true) {
            val status = try {
                client.deviceStatus()
            } catch (error: QuestSessionLostException) {
                emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
                throw error
            } catch (error: QuestProtocolException) {
                outcome.success = false
                emit(SetupEvent.StepFinished(id, StepStatus.Failed, "Lost contact with the headset"))
                return false
            }
            if (status.wifiConnected == true) {
                emit(SetupEvent.StepFinished(id, StepStatus.Done))
                return true
            }
            if (!prompted) {
                prompted = true
                emit(SetupEvent.StepProgress(id, "Pick a network in the Headset Wi-Fi card above. Setup continues once the headset is online."))
            }
            if (System.currentTimeMillis() > deadline) {
                outcome.success = false
                emit(SetupEvent.StepFinished(id, StepStatus.Skipped, "The headset is still not on Wi-Fi. Connect it and run setup again."))
                return false
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    private suspend fun FlowCollector<SetupEvent>.finishSetup(
        client: QuestClient,
        profile: FirmwareProfile,
        options: SetupOptions,
        outcome: Outcome,
    ): DeviceStatusResponse? {
        val refresh = options.mode == SetupMode.AnonymousAutomatic
        var signedInAt = System.currentTimeMillis()
        val id = "finish"
        emit(SetupEvent.StepStarted(id, "Finishing setup"))
        var confirmed = false
        var skipSentAt = 0L
        var lastState: NuxState? = null
        var status: DeviceStatusResponse? = null
        val startedAt = System.currentTimeMillis()
        val deadline = startedAt + FINISH_TIMEOUT_MS

        suspend fun finish(result: StepStatus, detail: String): DeviceStatusResponse? {
            if (result != StepStatus.Done) outcome.success = false
            emit(SetupEvent.StepFinished(id, result, detail))
            return status
        }

        while (true) {
            status = try {
                client.deviceStatus()
            } catch (error: QuestSessionLostException) {
                emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
                throw error
            } catch (error: QuestProtocolException) {
                return finish(StepStatus.Failed, "Lost contact with the headset. It may be restarting; reconnect and run setup again.")
            }
            val state = NuxState.fromCode(status.nuxStatusCode)
            if (state != lastState) {
                lastState = state
                emit(SetupEvent.StepProgress(id, progressLabel(state, status)))
            }
            val online = status.wifiConnected == true

            val postUpdate = state == NuxState.WaitingForApps || state == NuxState.NotifyEndpoint
            if (refresh && online && postUpdate && System.currentTimeMillis() - signedInAt > RESIGN_MS) {
                signedInAt = System.currentTimeMillis()
                quietly { signIn(client, profile, loginFor(options)) }
            }

            when (state) {
                NuxState.Complete -> return finish(StepStatus.Done, "Headset reports setup complete")
                NuxState.NoUpdate -> if (!confirmed) {
                    confirmed = true
                    quietly { client.markNuxCompleted() }
                }
                NuxState.UpdateReady -> {
                    if (options.blockSystemUpdate) {
                        return finish(
                            StepStatus.Skipped,
                            "A system update is already downloaded. Continuing would install it, so setup stopped here.",
                        )
                    }
                    if (!confirmed) {
                        confirmed = true
                        quietly { client.markNuxCompleted() }
                    }
                }
                NuxState.WaitingForApps -> {
                    val now = System.currentTimeMillis()
                    if (now - skipSentAt > SKIP_RESEND_MS) {
                        skipSentAt = now
                        quietly { client.skipAppsDownload() }
                    }
                }
                NuxState.WaitingForReboot, NuxState.Rebooting -> return finish(
                    StepStatus.Skipped,
                    "The headset is restarting. Reconnect when it is back and run setup again.",
                )
                NuxState.NewDevice, NuxState.OkayToReboot, NuxState.NotifyEndpoint -> {
                    if (!online) {
                        return finish(
                            StepStatus.Skipped,
                            "The headset is not on Wi-Fi. Connect it on the headset or from the Wi-Fi screen, then run setup again.",
                        )
                    }
                    if (status.wifiOculusReachable == false && System.currentTimeMillis() - startedAt > NO_INTERNET_GRACE_MS) {
                        return finish(
                            StepStatus.Skipped,
                            "The headset's Wi-Fi cannot reach the internet, so its setup is not moving. Switch it to another network and run setup again.",
                        )
                    }
                }
                NuxState.SafeMode, null -> return finish(
                    StepStatus.Failed,
                    "Unexpected setup state ${status.nuxStatusCode}",
                )
            }

            if (System.currentTimeMillis() > deadline) {
                return finish(
                    StepStatus.Skipped,
                    "Still at \"${state?.label}\". The account is in place, so carry on in the headset; run setup again later to check.",
                )
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    private fun progressLabel(state: NuxState?, status: DeviceStatusResponse): String = when (state) {
        null -> "Unknown state ${status.nuxStatusCode}"
        NuxState.NotifyEndpoint -> "Finalizing. If the headset shows the pairing-code screen, it should move on within a few seconds."
        else -> state.label
    }

    private suspend fun readStatus(client: QuestClient): DeviceStatusResponse? = try {
        client.deviceStatus()
    } catch (error: QuestSessionLostException) {
        null
    } catch (error: QuestProtocolException) {
        null
    }

    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (error: QuestRequestException) {
            android.util.Log.d("MyQuestProto", "optional step rejected: ${error.message}")
        }
    }

    private fun summarize(status: DeviceStatusResponse?): String? {
        status ?: return null
        val account = when {
            status.horizonLoggedIn == true && status.horizonMetaLoggedIn == true -> "account present"
            status.horizonLoggedIn == true || status.horizonMetaLoggedIn == true -> "account incomplete"
            else -> "no account"
        }
        val state = NuxState.fromCode(status.nuxStatusCode)?.label ?: "unknown"
        val wifi = if (status.wifiConnected == true) "Wi-Fi connected" else "no Wi-Fi"
        return "Headset: $account · $wifi · ${state.replaceFirstChar { it.lowercase() }}"
    }

    private suspend fun FlowCollector<SetupEvent>.step(
        id: String,
        title: String,
        outcome: Outcome,
        required: Boolean = false,
        block: suspend () -> Unit,
    ) {
        emit(SetupEvent.StepStarted(id, title))
        try {
            block()
            emit(SetupEvent.StepFinished(id, StepStatus.Done))
        } catch (error: QuestSessionLostException) {
            emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
            throw error
        } catch (error: QuestRequestException) {
            if (required) outcome.success = false
            emit(SetupEvent.StepFinished(id, if (required) StepStatus.Failed else StepStatus.Skipped, error.message))
        } catch (error: QuestProtocolException) {
            outcome.success = false
            emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
        }
    }

    private class Outcome(var success: Boolean = true)

    private companion object {
        const val FINISH_TIMEOUT_MS = 480_000L
        const val WIFI_WAIT_MS = 600_000L
        const val POLL_INTERVAL_MS = 3_000L
        const val SKIP_RESEND_MS = 20_000L
        const val NO_INTERNET_GRACE_MS = 45_000L
        const val RESIGN_MS = 8_000L
    }
}
