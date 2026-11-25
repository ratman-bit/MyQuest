package com.myquest.protocol.client

import com.myquest.protocol.ble.QuestGatt
import com.myquest.protocol.command.MessageType
import com.myquest.protocol.command.QuestCommand
import com.myquest.protocol.command.ResponseStatus
import com.myquest.protocol.crypto.QuestCrypto
import com.myquest.protocol.proto.AuthenticationRequest
import com.myquest.protocol.proto.KeyExchangeRequest
import com.myquest.protocol.proto.KeyExchangeResponse
import com.myquest.protocol.proto.PinUnlockRequest
import com.myquest.protocol.proto.PinUnlockResponse
import com.myquest.protocol.proto.RequestEnvelope
import com.myquest.protocol.proto.RequestErrorResponse
import com.myquest.protocol.proto.ResponseEnvelope

class HandshakeResult(
    val serverCertificate: ByteArray?,
    val authenticated: Boolean,
    val pinUnlocked: Boolean,
)

class QuestConnection(
    private val gatt: QuestGatt,
    private val clientName: String? = null,
    private val clientVersion: String? = null,
) {

    private var sessionKey: ByteArray? = null
    private var secureChannel = false
    private var sequence = 0

    var serverCertificate: ByteArray? = null
        private set

    suspend fun handshake(
        deviceKey: ByteArray?,
        devicePin: String?,
        pinnedCertificateHash: ByteArray?,
    ): HandshakeResult {
        val keyPair = QuestCrypto.generateEphemeralKeyPair()
        val clientNonce = QuestCrypto.randomBytes(16)
        val request = KeyExchangeRequest(
            clientPublicKey = keyPair.publicKey,
            clientNonce = clientNonce,
            pinnedCertificateHash = pinnedCertificateHash ?: ByteArray(32),
            clientName = clientName,
            clientVersion = clientVersion,
        ).encode()

        val responseBytes = sendEnvelope(QuestCommand.KeyExchange, request, secure = false)
            ?: throw QuestHandshakeException("Empty key exchange response")
        val response = KeyExchangeResponse.decode(responseBytes)
        val parameters = response.parameters
            ?: throw QuestHandshakeException("Key exchange response missing parameters")
        val serverPublicKey = parameters.serverPublicKey
            ?: throw QuestHandshakeException("Key exchange response missing server public key")

        sessionKey = QuestCrypto.deriveSessionKey(serverPublicKey, keyPair.privateKey)
        secureChannel = true
        serverCertificate = response.serverCertificate

        var pinUnlocked = false
        if (parameters.pinUnlockRequired == true) {
            val unlockBytes = sendEnvelope(
                QuestCommand.PinUnlock,
                PinUnlockRequest(devicePin ?: "").encode(),
                secure = true,
            )
            val unlock = unlockBytes?.let { PinUnlockResponse.decode(it) }
            if (unlock?.accepted != true) {
                throw QuestAuthenticationException("Device PIN was rejected")
            }
            pinUnlocked = true
        }

        var authenticated = false
        val challenge = parameters.authenticationChallenge
        if (challenge != null) {
            val key = deviceKey
                ?: throw QuestAuthenticationException("A device key is required to authenticate with this headset")
            val digest = QuestCrypto.hmacSha256(key, challenge)
            sendEnvelope(QuestCommand.Authenticate, AuthenticationRequest(digest).encode(), secure = true)
            authenticated = true
        }

        return HandshakeResult(serverCertificate, authenticated, pinUnlocked)
    }

    suspend fun command(command: QuestCommand, payload: ByteArray? = null): ByteArray? =
        sendEnvelope(command, payload, secure = secureChannel)

    private suspend fun sendEnvelope(command: QuestCommand, payload: ByteArray?, secure: Boolean): ByteArray? {
        val currentSequence = sequence
        val envelope = RequestEnvelope(
            messageType = MessageType.REQUEST,
            command = command.code,
            sequence = currentSequence,
            payload = payload,
            deviceAddress = gatt.deviceAddress,
        ).encode()

        val outbound = if (secure) QuestCrypto.seal(envelope, requireSessionKey()) else envelope
        val inbound = gatt.transact(outbound)
        val responseBytes = if (secure) {
            QuestCrypto.open(inbound, requireSessionKey())
                ?: throw QuestProtocolException("Failed to decrypt headset response")
        } else {
            inbound
        }

        sequence = currentSequence + 1

        val response = ResponseEnvelope.decode(responseBytes)
        if (response.echoedSequence != null && response.echoedSequence != currentSequence) {
            throw QuestProtocolException("Response sequence mismatch")
        }
        if (response.status == ResponseStatus.ERROR) {
            val error = response.payload?.let { RequestErrorResponse.decode(it) }
            throw QuestRequestException(error?.errorCode, error?.description, error?.details)
        }
        return response.payload
    }

    private fun requireSessionKey(): ByteArray =
        sessionKey ?: throw QuestProtocolException("Secure channel not established")
}
