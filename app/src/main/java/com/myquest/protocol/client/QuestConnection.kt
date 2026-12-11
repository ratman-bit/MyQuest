package com.myquest.protocol.client

import com.myquest.protocol.ble.BleConstants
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
import com.myquest.protocol.proto.WriteDeviceKeyRequest
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

    private val lock = Mutex()
    private var sessionKey: ByteArray? = null
    private var secureChannel = false
    private var sequence = 0
    private var devicePin: String? = null
    private var pinnedCertificateHash: ByteArray? = null

    var serverCertificate: ByteArray? = null
        private set

    var lastHandshake: HandshakeResult = HandshakeResult(null, authenticated = false, pinUnlocked = false)
        private set

    suspend fun handshake(
        deviceKey: ByteArray?,
        devicePin: String?,
        pinnedCertificateHash: ByteArray?,
    ): HandshakeResult = lock.withLock {
        this.devicePin = devicePin
        this.pinnedCertificateHash = pinnedCertificateHash
        performHandshake(deviceKey)
    }

    suspend fun claim(deviceKey: ByteArray): HandshakeResult = lock.withLock {
        exchange(QuestCommand.WriteDeviceKey, WriteDeviceKeyRequest(deviceKey).encode(), secure = true)
        performHandshake(deviceKey)
    }

    suspend fun command(
        command: QuestCommand,
        payload: ByteArray? = null,
        responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS,
    ): ByteArray? = lock.withLock {
        exchange(command, payload, secure = secureChannel, responseBudgetMs = responseBudgetMs)
    }

    private suspend fun performHandshake(deviceKey: ByteArray?): HandshakeResult {
        secureChannel = false
        val keyPair = QuestCrypto.generateEphemeralKeyPair()
        val clientNonce = QuestCrypto.randomBytes(16)
        val request = KeyExchangeRequest(
            clientPublicKey = keyPair.publicKey,
            clientNonce = clientNonce,
            pinnedCertificateHash = pinnedCertificateHash ?: ByteArray(32),
            clientName = clientName,
            clientVersion = clientVersion,
        ).encode()

        val responseBytes = exchange(QuestCommand.KeyExchange, request, secure = false)
            ?: throw QuestHandshakeException("Empty key exchange response")
        val response = KeyExchangeResponse.decode(responseBytes)
        val parameters = response.parameters
            ?: throw QuestHandshakeException("Key exchange response missing parameters")
        val serverPublicKey = parameters.serverPublicKey
            ?: throw QuestHandshakeException("Key exchange response missing server public key")

        sessionKey = QuestCrypto.deriveSessionKey(serverPublicKey, keyPair.privateKey)
        secureChannel = true
        serverCertificate = response.serverCertificate ?: serverCertificate

        var pinUnlocked = false
        if (parameters.pinUnlockRequired == true) {
            val unlockBytes = exchange(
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
            exchange(QuestCommand.Authenticate, AuthenticationRequest(digest).encode(), secure = true)
            authenticated = true
        }

        val result = HandshakeResult(serverCertificate, authenticated, pinUnlocked)
        lastHandshake = result
        return result
    }

    private suspend fun exchange(
        command: QuestCommand,
        payload: ByteArray?,
        secure: Boolean,
        responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS,
    ): ByteArray? {
        val currentSequence = sequence
        sequence = currentSequence + 1
        val envelope = RequestEnvelope(
            messageType = MessageType.REQUEST,
            command = command.code,
            sequence = currentSequence,
            payload = payload,
            deviceAddress = gatt.deviceAddress,
        ).encode()

        val outbound = if (secure) QuestCrypto.seal(envelope, requireSessionKey()) else envelope
        android.util.Log.d(
            "MyQuestProto",
            "TX code=${command.code} seq=$currentSequence secure=$secure plainLen=${envelope.size} outLen=${outbound.size}",
        )
        var inbound = withContext(NonCancellable) { gatt.transact(outbound, responseBudgetMs = responseBudgetMs) }
        var response = decodeResponse(command, currentSequence, inbound, secure)
        var staleSkipped = 0
        while (staleSkipped < MAX_STALE_RESPONSES) {
            val echoed = response.echoedSequence ?: break
            if (echoed >= currentSequence) break
            staleSkipped++
            inbound = withContext(NonCancellable) { gatt.receive(responseBudgetMs = responseBudgetMs) }
            response = decodeResponse(command, currentSequence, inbound, secure)
        }
        if (response.status == ResponseStatus.ERROR) {
            if (secure && response.echoedSequence == null) {
                secureChannel = false
                throw QuestSessionLostException()
            }
            val error = response.payload?.let { RequestErrorResponse.decode(it) }
            throw QuestRequestException(error?.errorCode, error?.description, error?.details)
        }
        if (response.echoedSequence != null && response.echoedSequence != currentSequence) {
            throw QuestProtocolException("Response sequence mismatch")
        }
        return response.payload
    }

    private fun decodeResponse(
        command: QuestCommand,
        sequence: Int,
        inbound: ByteArray,
        secure: Boolean,
    ): ResponseEnvelope {
        val opened = if (secure) QuestCrypto.open(inbound, requireSessionKey()) else inbound
        android.util.Log.d(
            "MyQuestProto",
            "RX code=${command.code} seq=$sequence inLen=${inbound.size} opened=${opened?.let { com.myquest.util.Hex.encode(it) } ?: "NULL"}",
        )
        return ResponseEnvelope.decode(opened ?: throw QuestProtocolException("Failed to decrypt headset response"))
    }

    private fun requireSessionKey(): ByteArray =
        sessionKey ?: throw QuestProtocolException("Secure channel not established")

    private companion object {
        const val MAX_STALE_RESPONSES = 4
    }
}
