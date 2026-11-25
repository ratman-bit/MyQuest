package com.myquest.protocol.setup

import com.myquest.protocol.client.QuestClient
import com.myquest.protocol.client.QuestProtocolException
import com.myquest.protocol.client.QuestRequestException
import com.myquest.protocol.profile.FirmwareProfile
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.RetailNuxConfigurationRequest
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

        if (options.writeDeviceKey && options.deviceKey != null) {
            step("write_device_key", "Writing device key", profile.capabilities.supportsWriteDeviceKey, outcome) {
                client.writeDeviceKey(options.deviceKey)
            }
        }

        when (options.mode) {
            SetupMode.AnonymousAutomatic -> anonymousAccount(client, profile, options, outcome)
            SetupMode.LoggedInAutomatic -> loggedInAccount(client, profile, options, outcome)
            SetupMode.Manual -> Unit
        }

        if (options.acknowledgeSafetyWarning) {
            step("safety_warning", "Acknowledging safety warning", true, outcome) {
                client.setSafetyWarningAcknowledged(true)
            }
        }

        if (options.completeNux) {
            if (profile.capabilities.supportsRetailNuxConfiguration) {
                step("retail_nux", "Configuring guardian and NUX", true, outcome) {
                    client.applyRetailNuxConfiguration(
                        RetailNuxConfigurationRequest(
                            disableGuardian = options.disableGuardian,
                            doNotDisturb = options.doNotDisturb,
                        ),
                    )
                }
            }
            step("nux_completed", "Marking setup complete", true, outcome) {
                client.markNuxCompleted()
            }
        }

        if (options.skipAppsDownload) {
            step("skip_apps", "Skipping apps download", profile.capabilities.supportsSkipAppsDownload, outcome) {
                client.skipAppsDownload()
            }
        }

        step("verify", "Verifying headset state", true, outcome) {
            client.deviceStatus()
        }

        emit(SetupEvent.Completed(outcome.success))
    }

    private suspend fun FlowCollector<SetupEvent>.anonymousAccount(
        client: QuestClient,
        profile: FirmwareProfile,
        options: SetupOptions,
        outcome: Outcome,
    ) {
        if (profile.capabilities.supportsCombinedAccessToken && profile.capabilities.supportsSalsaAccount) {
            step("anonymous_account", "Creating anonymous account", true, outcome) {
                client.submitCombinedAccessToken(
                    CombinedAccessTokenRequest(
                        metaAccessToken = options.anonymousToken,
                        oculusAccessToken = options.anonymousToken,
                        createSalsaAccount = options.createSalsaAccount,
                        salsaStatus = options.salsaStatus,
                    ),
                )
            }
        } else {
            step("anonymous_account", "Creating anonymous session", true, outcome) {
                client.submitOculusAccessToken(options.anonymousToken)
            }
        }
    }

    private suspend fun FlowCollector<SetupEvent>.loggedInAccount(
        client: QuestClient,
        profile: FirmwareProfile,
        options: SetupOptions,
        outcome: Outcome,
    ) {
        val hasOculus = !options.oculusAccessToken.isNullOrBlank()
        val hasMeta = !options.metaAccessToken.isNullOrBlank()
        if (hasOculus && hasMeta && profile.capabilities.supportsCombinedAccessToken) {
            step("account", "Signing in", true, outcome) {
                client.submitCombinedAccessToken(
                    CombinedAccessTokenRequest(
                        metaAccessToken = options.metaAccessToken!!,
                        oculusAccessToken = options.oculusAccessToken!!,
                        oculusUserId = options.oculusUserId,
                        metaUserId = options.metaUserId,
                        createSalsaAccount = false,
                    ),
                )
            }
            return
        }
        if (hasOculus) {
            step("account_oculus", "Signing in with Oculus token", true, outcome) {
                client.submitOculusAccessToken(options.oculusAccessToken!!, options.oculusUserId)
            }
        }
        if (hasMeta) {
            step("account_meta", "Signing in with Meta token", true, outcome) {
                client.submitMetaAccessToken(options.metaAccessToken!!, options.metaUserId)
            }
        }
    }

    private suspend fun FlowCollector<SetupEvent>.step(
        id: String,
        title: String,
        supported: Boolean,
        outcome: Outcome,
        block: suspend () -> Unit,
    ) {
        emit(SetupEvent.StepStarted(id, title))
        if (!supported) {
            emit(SetupEvent.StepFinished(id, StepStatus.Skipped, "Not available on this firmware"))
            return
        }
        try {
            block()
            emit(SetupEvent.StepFinished(id, StepStatus.Done))
        } catch (error: QuestRequestException) {
            emit(SetupEvent.StepFinished(id, StepStatus.Skipped, error.message))
        } catch (error: QuestProtocolException) {
            outcome.success = false
            emit(SetupEvent.StepFinished(id, StepStatus.Failed, error.message))
        }
    }

    private class Outcome(var success: Boolean = true)
}
