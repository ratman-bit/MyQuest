package com.myquest.protocol.setup

import com.myquest.protocol.client.ProtocolGeneration
import com.myquest.protocol.proto.CombinedAccessTokenRequest
import com.myquest.protocol.proto.DeviceStatusResponse

interface SetupTarget {

    val authenticated: Boolean

    val generation: ProtocolGeneration

    suspend fun claimDevice(deviceKey: ByteArray)

    suspend fun setOtaUpdatesEnabled(enabled: Boolean)

    suspend fun submitCombinedAccessToken(request: CombinedAccessTokenRequest)

    suspend fun submitMetaAccessToken(accessToken: String, userId: String?)

    suspend fun submitOculusAccessToken(accessToken: String, userId: String?)

    suspend fun setSafetyWarningAcknowledged(acknowledged: Boolean)

    suspend fun deviceStatus(): DeviceStatusResponse

    suspend fun markNuxCompleted()

    suspend fun skipAppsDownload()

    suspend fun skipFirstTimeSetup(restart: Boolean)

    suspend fun firstTimeSetupSkipResult(): Int?
}
