package com.myquest.protocol.setup

import com.myquest.protocol.client.ProtocolGeneration
import com.myquest.protocol.client.QuestProtocolException
import com.myquest.protocol.client.QuestRequestException
import com.myquest.protocol.command.ErrorDetail
import com.myquest.protocol.command.RequestError
import com.myquest.protocol.command.SkipSetupResult
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.DeviceStatusResponse
import com.myquest.util.DebugLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

class SetupOrchestrator(
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun execute(target: SetupTarget, options: SetupOptions): Flow<SetupEvent> = flow {
        val outcome = Outcome()

        if (!target.authenticated && options.deviceKey != null) {
            step("claim_device", "Pairing with headset", outcome, required = true) {
                target.claimDevice(options.deviceKey)
            }
        }
        if (!target.authenticated) {
            if (outcome.success) {
                emit(SetupEvent.StepStarted("claim_device", "Pairing with headset"))
                emit(
                    SetupEvent.StepFinished(
                        "claim_device",
                        StepStatus.Failed,
                        "The headset did not accept this phone as its owner. Reconnect and try again.",
                    ),
                )
            }
            emit(SetupEvent.Completed(false))
            return@flow
        }

        if (target.generation == ProtocolGeneration.Modern) {
            modernSetup(target, options, outcome)
            return@flow
        }

        if (options.blockSystemUpdate) {
            step("block_update", "Blocking system update", outcome) {
                target.setOtaUpdatesEnabled(false)
            }
        }

        val anonymous = options.mode == SetupMode.AnonymousAutomatic
        var signedIn = false
        step("account", if (anonymous) "Creating local account" else "Signing in", outcome, required = true) {
            signIn(target, loginFor(options))
            signedIn = true
        }

        step("safety_warning", "Acknowledging safety warning", outcome) {
            target.setSafetyWarningAcknowledged(true)
        }

        var finalStatus: DeviceStatusResponse? = null
        if (signedIn && waitForWifi(target, outcome)) {
            finalStatus = finishSetup(target, options, outcome)
        }
        emit(SetupEvent.Completed(outcome.success, summarize(finalStatus ?: readStatus(target))))
    }

    suspend fun signInOnce(target: SetupTarget, options: SetupOptions) {
        signIn(target, loginFor(options))
    }

    private suspend fun FlowCollector<SetupEvent>.modernSetup(target: SetupTarget, options: SetupOptions, outcome: Outcome) {
        val anonymous = options.mode == SetupMode.AnonymousAutomatic
        var signedIn = false
        step("account", if (anonymous) "Creating local account" else "Signing in", outcome, required = true) {
            signIn(target, loginFor(options))
            signedIn = true
        }

        step("safety_warning", "Acknowledging safety warning", outcome) {
            target.setSafetyWarningAcknowledged(true)
        }

        when (if (signedIn) skipFirstTimeSetup(target, options, outcome) else SkipOutcome.Failed) {
            SkipOutcome.Skipped -> {
                val summary = if (options.restartWhenDone) {
                    "The headset restarts in about 10 seconds and opens at its home screen."
                } else {
                    "First-time setup is switched off on the headset. Restart it to land on its home screen."
                }
                emit(SetupEvent.Completed(outcome.success, summary, headsetRestarting = options.restartWhenDone))
            }
            SkipOutcome.Unavailable -> {
                var finalStatus: DeviceStatusResponse? = null
                if (waitForWifi(target, outcome)) finalStatus = finishSetup(target, options, outcome)
                emit(SetupEvent.Completed(outcome.success, summarize(finalStatus ?: readStatus(target))))
            }
            SkipOutcome.Failed -> emit(SetupEvent.Completed(false, summarize(readStatus(target))))
        }
    }

    private enum class SkipOutcome {
        Skipped,
        Unavailable,
        Failed,
    }

    private suspend fun FlowCollector<SetupEvent>.skipFirstTimeSetup(
        target: SetupTarget,
        options: SetupOptions,
        outcome: Outcome,
        id: String = "skip_setup",
        announce: Boolean = true,
    ): SkipOutcome {
        if (announce) emit(SetupEvent.StepStarted(id, "Skipping the headset's first-time setup"))
        var attempt = 0
        while (true) {
            attempt++
            try {
                target.skipFirstTimeSetup(options.restartWhenDone)
                emit(SetupEvent.StepFinished(id, StepStatus.Done))
                return SkipOutcome.Skipped
            } catch (error: QuestRequestException) {
                DebugLog.d { "skip setup: code=${error.errorCode} detail=${error.detailCode} ${error.details}" }
                val text = error.details.orEmpty()
                when {
                    skippedDespite(error) || confirmSkipped(target) -> {
                        emit(SetupEvent.StepFinished(id, StepStatus.Done))
                        return SkipOutcome.Skipped
                    }
                    text.contains("authenticated users", ignoreCase = true) && attempt < SKIP_ATTEMPTS -> {
                        emit(SetupEvent.StepProgress(id, "The headset dropped the account. Sending it again."))
                        quietly { signIn(target, loginFor(options)) }
                    }
                    error.errorCode == RequestError.UNSUPPORTED_METHOD ||
                        text.contains("retail", ignoreCase = true) ||
                        text.contains("login credentials", ignoreCase = true) -> {
                        emit(
                            SetupEvent.StepFinished(
                                id,
                                StepStatus.Skipped,
                                "This firmware cannot skip its first-time setup from a phone. Continuing the long way.",
                            ),
                        )
                        return SkipOutcome.Unavailable
                    }
                    else -> {
                        outcome.success = false
                        emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
                        return SkipOutcome.Failed
                    }
                }
            } catch (error: QuestProtocolException) {
                outcome.success = false
                emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
                return SkipOutcome.Failed
            }
        }
    }

    private fun skippedDespite(error: QuestRequestException): Boolean =
        error.details.orEmpty().contains("NUX skipped", ignoreCase = true) ||
            error.detailCode == ErrorDetail.NOT_DEVELOPER ||
            error.detailCode == ErrorDetail.FAILED_OPERATION

    private suspend fun confirmSkipped(target: SetupTarget): Boolean = try {
        target.firstTimeSetupSkipResult() == SkipSetupResult.SUCCESS
    } catch (error: QuestProtocolException) {
        false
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
            throw QuestProtocolException("The Meta token, the Oculus token and the Oculus user id are all required")
        }
        return Login(
            metaToken = meta,
            oculusToken = oculus,
            oculusUserId = userId,
            metaUserId = if (anonymous) options.anonymousUserId else options.metaUserId,
            youthAccount = if (anonymous) false else null,
        )
    }

    private suspend fun signIn(target: SetupTarget, login: Login) {
        try {
            target.submitCombinedAccessToken(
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
            DebugLog.d { "combined sign-in rejected: code=${error.errorCode} ${error.details}" }
        }
        target.submitMetaAccessToken(login.metaToken, login.metaUserId)
        target.submitOculusAccessToken(login.oculusToken, login.oculusUserId)
    }

    private suspend fun FlowCollector<SetupEvent>.waitForWifi(target: SetupTarget, outcome: Outcome): Boolean {
        val id = "wifi"
        emit(SetupEvent.StepStarted(id, "Connecting headset to Wi-Fi"))
        var prompted = false
        val deadline = clock() + WIFI_WAIT_MS
        while (true) {
            val status = try {
                target.deviceStatus()
            } catch (error: QuestProtocolException) {
                outcome.success = false
                emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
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
            if (clock() > deadline) {
                outcome.success = false
                emit(SetupEvent.StepFinished(id, StepStatus.Skipped, "The headset is still not on Wi-Fi. Connect it and run setup again."))
                return false
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    private suspend fun FlowCollector<SetupEvent>.finishSetup(
        target: SetupTarget,
        options: SetupOptions,
        outcome: Outcome,
    ): DeviceStatusResponse? {
        val refresh = options.mode == SetupMode.AnonymousAutomatic
        val id = "finish"
        emit(SetupEvent.StepStarted(id, "Finishing setup"))
        var signedInAt = clock()
        var confirmed = false
        var skipSentAt: Long? = null
        var lastState: NuxState? = null
        var status: DeviceStatusResponse? = null
        val startedAt = clock()
        val deadline = startedAt + FINISH_TIMEOUT_MS

        suspend fun finish(result: StepStatus, detail: String?): DeviceStatusResponse? {
            if (result != StepStatus.Done) outcome.success = false
            emit(SetupEvent.StepFinished(id, result, detail))
            return status
        }

        while (true) {
            status = try {
                target.deviceStatus()
            } catch (error: QuestProtocolException) {
                return finish(StepStatus.Failed, error.message)
            }
            val state = NuxState.fromCode(status.nuxStatusCode)
            if (state != lastState) {
                lastState = state
                emit(SetupEvent.StepProgress(id, progressLabel(state, status)))
            }
            val online = status.wifiConnected == true

            val postUpdate = state == NuxState.WaitingForApps || state == NuxState.NotifyEndpoint
            if (refresh && online && postUpdate && clock() - signedInAt > RESIGN_MS) {
                signedInAt = clock()
                quietly { signIn(target, loginFor(options)) }
            }

            when (state) {
                NuxState.Complete -> return finish(StepStatus.Done, "The headset reports setup complete")
                NuxState.NoUpdate -> if (!confirmed) {
                    confirmed = true
                    if (!confirmUpdateCheck(target)) {
                        emit(SetupEvent.StepProgress(id, "This firmware finishes setup differently. Skipping its first-time setup instead."))
                        return when (skipFirstTimeSetup(target, options, outcome, id = id, announce = false)) {
                            SkipOutcome.Skipped -> readStatus(target) ?: status
                            else -> {
                                outcome.success = false
                                status
                            }
                        }
                    }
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
                        quietly { target.markNuxCompleted() }
                    }
                }
                NuxState.WaitingForApps -> {
                    val now = clock()
                    val sentAt = skipSentAt
                    if (sentAt == null || now - sentAt > SKIP_RESEND_MS) {
                        skipSentAt = now
                        quietly { target.skipAppsDownload() }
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
                            "The headset dropped off Wi-Fi. Reconnect it in the Headset Wi-Fi card, then run setup again.",
                        )
                    }
                    if (status.wifiOculusReachable == false && clock() - startedAt > NO_INTERNET_GRACE_MS) {
                        return finish(
                            StepStatus.Skipped,
                            "The headset's Wi-Fi cannot reach the internet, so its setup is not moving. Switch it to another network and run setup again.",
                        )
                    }
                }
                NuxState.SafeMode, null -> return finish(
                    StepStatus.Failed,
                    "The headset reported an unexpected setup state (${status.nuxStatusCode})",
                )
            }

            if (clock() > deadline) {
                return finish(
                    StepStatus.Skipped,
                    "Still at \"${state?.label}\". The account is in place, so carry on in the headset; run setup again later to check.",
                )
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    private suspend fun confirmUpdateCheck(target: SetupTarget): Boolean = try {
        target.markNuxCompleted()
        true
    } catch (error: QuestRequestException) {
        DebugLog.d { "update check confirmation rejected: code=${error.errorCode} ${error.details}" }
        error.errorCode != RequestError.UNSUPPORTED_METHOD
    }

    private fun progressLabel(state: NuxState?, status: DeviceStatusResponse): String = when (state) {
        null -> "Unknown state ${status.nuxStatusCode}"
        NuxState.NotifyEndpoint -> "Finalizing. If the headset shows the pairing-code screen, it should move on within a few seconds."
        else -> state.label
    }

    private suspend fun readStatus(target: SetupTarget): DeviceStatusResponse? = try {
        target.deviceStatus()
    } catch (error: QuestProtocolException) {
        null
    }

    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (error: QuestRequestException) {
            DebugLog.d { "optional step rejected: code=${error.errorCode} ${error.details}" }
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
        const val SKIP_ATTEMPTS = 3
    }
}
