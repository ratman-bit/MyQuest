package com.myquest.protocol.proto

import com.myquest.protocol.wire.decodeFields
import com.myquest.protocol.wire.encodeMessage

data class RequestEnvelope(
    val messageType: Int,
    val command: Int,
    val sequence: Int,
    val payload: ByteArray?,
    val deviceAddress: String,
) {
    fun encode(): ByteArray = encodeMessage {
        uint32(1, messageType)
        int32(2, command)
        uint32(3, sequence)
        bytes(4, payload)
        string(5, deviceAddress)
    }
}

data class ResponseEnvelope(
    val echoedSequence: Int?,
    val status: Int?,
    val payload: ByteArray?,
) {
    companion object {
        fun decode(data: ByteArray): ResponseEnvelope {
            var echoed: Int? = null
            var status: Int? = null
            var payload: ByteArray? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { echoed = reader.readUInt32(); true }
                    2 -> { status = reader.readInt32(); true }
                    3 -> { payload = reader.readBytes(); true }
                    else -> false
                }
            }
            return ResponseEnvelope(echoed, status, payload)
        }
    }
}

data class KeyExchangeRequest(
    val clientPublicKey: ByteArray,
    val clientNonce: ByteArray,
    val pinnedCertificateHash: ByteArray,
    val clientName: String? = null,
    val clientVersion: String? = null,
) {
    fun encode(): ByteArray = encodeMessage {
        bytes(1, clientPublicKey)
        bytes(2, clientNonce)
        bytes(3, pinnedCertificateHash)
        string(4, clientName)
        string(5, clientVersion)
    }
}

data class KeyExchangeParameters(
    val serverPublicKey: ByteArray?,
    val authenticationChallenge: ByteArray?,
    val pinUnlockRequired: Boolean?,
) {
    companion object {
        fun decode(data: ByteArray): KeyExchangeParameters {
            var pub: ByteArray? = null
            var challenge: ByteArray? = null
            var pinUnlock: Boolean? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { pub = reader.readBytes(); true }
                    2 -> { challenge = reader.readBytes(); true }
                    3 -> { pinUnlock = reader.readBool(); true }
                    else -> false
                }
            }
            return KeyExchangeParameters(pub, challenge, pinUnlock)
        }
    }
}

data class KeyExchangeResponse(
    val parameters: KeyExchangeParameters?,
    val serverNonce: ByteArray?,
    val serverCertificate: ByteArray?,
) {
    companion object {
        fun decode(data: ByteArray): KeyExchangeResponse {
            var parameters: KeyExchangeParameters? = null
            var serverNonce: ByteArray? = null
            var serverCertificate: ByteArray? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { parameters = KeyExchangeParameters.decode(reader.readBytes()); true }
                    2 -> { serverNonce = reader.readBytes(); true }
                    3 -> { serverCertificate = reader.readBytes(); true }
                    else -> false
                }
            }
            return KeyExchangeResponse(parameters, serverNonce, serverCertificate)
        }
    }
}

data class AuthenticationRequest(val hmacDigest: ByteArray) {
    fun encode(): ByteArray = encodeMessage { bytes(1, hmacDigest) }
}

data class PinUnlockRequest(val devicePin: String) {
    fun encode(): ByteArray = encodeMessage { string(1, devicePin) }
}

data class PinUnlockResponse(val accepted: Boolean?, val errorCode: Int?) {
    companion object {
        fun decode(data: ByteArray): PinUnlockResponse {
            var accepted: Boolean? = null
            var errorCode: Int? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { accepted = reader.readBool(); true }
                    2 -> { errorCode = reader.readUInt32(); true }
                    else -> false
                }
            }
            return PinUnlockResponse(accepted, errorCode)
        }
    }
}

data class WriteDeviceKeyRequest(val deviceKey: ByteArray) {
    fun encode(): ByteArray = encodeMessage { bytes(1, deviceKey) }
}

data class OculusAccessTokenRequest(val accessToken: String, val userId: String? = null) {
    fun encode(): ByteArray = encodeMessage {
        string(1, accessToken)
        string(2, userId)
    }
}

data class MetaAccessTokenRequest(val accessToken: String, val userId: String? = null) {
    fun encode(): ByteArray = encodeMessage {
        string(1, accessToken)
        string(2, userId)
    }
}

data class CombinedAccessTokenRequest(
    val metaAccessToken: String,
    val oculusAccessToken: String,
    val oculusUserId: String? = null,
    val metaUserId: String? = null,
    val createSalsaAccount: Boolean? = null,
    val salsaStatus: Int? = null,
) {
    fun encode(): ByteArray = encodeMessage {
        string(1, metaAccessToken)
        string(2, oculusAccessToken)
        string(3, oculusUserId)
        string(4, metaUserId)
        bool(5, createSalsaAccount)
        uint32(6, salsaStatus)
    }
}

data class SetSafetyWarningRequest(val enabled: Boolean) {
    fun encode(): ByteArray = encodeMessage { bool(1, enabled) }
}

data class RetailNuxConfigurationRequest(
    val email: String? = null,
    val password: String? = null,
    val disableGuardian: Boolean? = null,
    val doNotDisturb: Boolean? = null,
    val configurationType: Int? = null,
) {
    fun encode(): ByteArray = encodeMessage {
        string(1, email)
        string(2, password)
        bool(3, disableGuardian)
        bool(5, doNotDisturb)
        int32(6, configurationType)
    }
}

data class SetExperimentGroupRequest(val experimentGroupName: String?) {
    fun encode(): ByteArray = encodeMessage { string(1, experimentGroupName) }
}

data class SetDeveloperModeRequest(val mode: Int) {
    fun encode(): ByteArray = encodeMessage { uint32(1, mode) }
}

data class SetBoolRequest(val enabled: Boolean) {
    fun encode(): ByteArray = encodeMessage { bool(1, enabled) }
}

data class SetDeviceNameRequest(val deviceName: String) {
    fun encode(): ByteArray = encodeMessage { string(1, deviceName) }
}

data class SetSystemTimeRequest(val timeMillis: Long, val timeZoneId: String? = null) {
    fun encode(): ByteArray = encodeMessage {
        uint64(1, timeMillis)
        string(2, timeZoneId)
    }
}

data class ManagedModeLevelRequest(val level: Int) {
    fun encode(): ByteArray = encodeMessage { uint32(1, level) }
}

data class DevicePinRequest(val newPin: String? = null, val oldPin: String? = null, val method: Int? = null) {
    fun encode(): ByteArray = encodeMessage {
        string(1, newPin)
        string(2, oldPin)
        int32(3, method)
    }
}

data class WipeDataRequest(val devicePin: String? = null) {
    fun encode(): ByteArray = encodeMessage { string(1, devicePin) }
}

data class WifiConnectionRequest(
    val ssid: String,
    val password: String? = null,
    val authenticationType: Int? = null,
    val hidden: Boolean? = null,
    val userName: String? = null,
) {
    fun encode(): ByteArray = encodeMessage {
        string(1, ssid)
        string(2, password)
        int32(3, authenticationType)
        bool(4, hidden)
        string(5, userName)
    }
}

data class ConnectStoredWifiRequest(val ssid: String) {
    fun encode(): ByteArray = encodeMessage { string(1, ssid) }
}

data class WifiNetworkMessage(
    val ssid: String? = null,
    val capabilities: List<Int> = emptyList(),
    val signalLevel: Int? = null,
) {
    fun encode(): ByteArray = encodeMessage {
        string(1, ssid)
        for (c in capabilities) int32(2, c)
        int32(3, signalLevel)
    }

    companion object {
        fun decode(data: ByteArray): WifiNetworkMessage {
            var ssid: String? = null
            val caps = mutableListOf<Int>()
            var signal: Int? = null
            decodeFields(data) { field, _, reader ->
                when (field) {
                    1 -> { ssid = reader.readString(); true }
                    2 -> { caps.add(reader.readInt32()); true }
                    3 -> { signal = reader.readInt32(); true }
                    else -> false
                }
            }
            return WifiNetworkMessage(ssid, caps, signal)
        }
    }
}

data class ForgetWifiRequest(val network: WifiNetworkMessage) {
    fun encode(): ByteArray = encodeMessage { message(1, network.encode()) }
}

data class ControllerStatusRequest(val timeoutMillis: Int? = null) {
    fun encode(): ByteArray = encodeMessage { int32(1, timeoutMillis) }
}
