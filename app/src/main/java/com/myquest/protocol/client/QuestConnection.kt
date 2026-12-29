package com.myquest.protocol.client

import com.myquest.protocol.ble.BleConstants
import com.myquest.protocol.ble.QuestTransport
import com.myquest.protocol.ble.QuestTransportFactory
import com.myquest.protocol.command.MessageType
import com.myquest.protocol.command.QuestCommand
import com.myquest.protocol.command.RequestError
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
import com.myquest.util.DebugLog
import com.myquest.util.Hex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class ProtocolGeneration {
    Legacy,
    Modern,
}

class HandshakeResult(
    val serverCertificate: ByteArray?,
    val authenticated: Boolean,
    val pinUnlocked: Boolean,
    val generation: ProtocolGeneration = ProtocolGeneration.Legacy,
)

enum class LinkState {
    Up,
    Reconnecting,
    Lost,
}

class QuestConnection(
    private val transportFactory: QuestTransportFactory,
    private val clientName: String? = null,
    private val clientVersion: String? = null,
    private val reconnectAttempts: Int = RECONNECT_ATTEMPTS,
    private val reconnectDelayMs: Long = RECONNECT_DELAY_MS,
) {

    private val lock = Mutex()
    private var sessionKey: ByteArray? = null
    private var secureChannel = false
    private var sequence = 0
    private var deviceKey: ByteArray? = null
    private var devicePin: String? = null
    private var pinnedCertificateHash: ByteArray? = null

    @Volatile private var transport: QuestTransport? = null
    @Volatile private var closed = false

    private val _linkState = MutableStateFlow(LinkState.Up)
    val linkState: StateFlow<LinkState> = _linkState.asStateFlow()

    @Volatile var onLinkLost: (() -> Unit)? = null

    var serverCertificate: ByteArray? = null
        private set

    var lastHandshake: HandshakeResult = HandshakeResult(null, authenticated = false, pinUnlocked = false)
        private set

    suspend fun open(
        deviceKey: ByteArray?,
        devicePin: String?,
        pinnedCertificateHash: ByteArray?,
    ): HandshakeResult = lock.withLock {
        this.deviceKey = deviceKey
        this.devicePin = devicePin
        this.pinnedCertificateHash = pinnedCertificateHash
        try {
            transport = transportFactory.open(::linkLost)
            performHandshake()
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    suspend fun restore() {
        lock.withLock {
            if (closed) throw QuestDisconnectedException()
            if (transport?.isOpen != true) reopen()
        }
    }

    suspend fun claim(newKey: ByteArray): HandshakeResult = lock.withLock {
        val request = WriteDeviceKeyRequest(newKey).encode()
        try {
            ensureLink()
            exchange(QuestCommand.WriteDeviceKey, request, secure = true)
        } catch (error: QuestDisconnectedException) {
            if (closed) throw error
            deviceKey = newKey
            reopen()
            if (lastHandshake.authenticated) return@withLock lastHandshake
            exchange(QuestCommand.WriteDeviceKey, request, secure = true)
        }
        deviceKey = newKey
        if (lastHandshake.generation == ProtocolGeneration.Modern) {
            val result = HandshakeResult(serverCertificate, authenticated = true, lastHandshake.pinUnlocked, ProtocolGeneration.Modern)
            lastHandshake = result
            return@withLock result
        }
        performHandshake()
    }

    suspend fun command(
        command: QuestCommand,
        payload: ByteArray? = null,
        responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS,
    ): ByteArray? = lock.withLock {
        ensureLink()
        try {
            exchange(command, payload, secure = secureChannel, responseBudgetMs = responseBudgetMs)
        } catch (error: QuestDisconnectedException) {
            if (closed) throw error
            reopen()
            exchange(command, payload, secure = secureChannel, responseBudgetMs = responseBudgetMs)
        } catch (error: QuestSessionLostException) {
            if (closed) throw error
            performHandshake()
            exchange(command, payload, secure = secureChannel, responseBudgetMs = responseBudgetMs)
        }
    }

    fun close() {
        closed = true
        onLinkLost = null
        transport?.close()
        transport = null
    }

    private fun linkLost() {
        if (!closed) onLinkLost?.invoke()
    }

    private suspend fun ensureLink() {
        if (closed) throw QuestDisconnectedException()
        if (transport?.isOpen == true) return
        if (_linkState.value == LinkState.Lost) throw QuestDisconnectedException(LOST_MESSAGE)
        reopen()
    }

    private fun dropTransport() {
        transport?.close()
        transport = null
        secureChannel = false
        sessionKey = null
    }

    private suspend fun reopen() {
        _linkState.value = LinkState.Reconnecting
        dropTransport()
        var failure: Throwable? = null
        var attempt = 0
        while (attempt < reconnectAttempts && !closed) {
            attempt++
            try {
                val opened = transportFactory.open(::linkLost)
                if (closed) {
                    opened.close()
                    break
                }
                transport = opened
                performHandshake()
                _linkState.value = LinkState.Up
                return
            } catch (error: CancellationException) {
                dropTransport()
                _linkState.value = LinkState.Lost
                throw error
            } catch (error: QuestAuthenticationException) {
                dropTransport()
                _linkState.value = LinkState.Lost
                throw error
            } catch (error: QuestRequestException) {
                dropTransport()
                _linkState.value = LinkState.Lost
                throw error
            } catch (error: Exception) {
                failure = error
                dropTransport()
                if (attempt < reconnectAttempts) delay(reconnectDelayMs)
            }
        }
        _linkState.value = LinkState.Lost
        throw QuestDisconnectedException(LOST_MESSAGE, failure)
    }

    private suspend fun performHandshake(): HandshakeResult {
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
        val generation = if (response.provisionState != null) ProtocolGeneration.Modern else ProtocolGeneration.Legacy

        var pinUnlocked = false
        if (parameters.pinUnlockRequired == true && generation == ProtocolGeneration.Legacy) {
            val unlockBytes = exchange(
                QuestCommand.PinUnlock,
                PinUnlockRequest(devicePin ?: "").encode(),
                secure = true,
            )
            val unlock = unlockBytes?.let { PinUnlockResponse.decode(it) }
            if (unlock?.accepted != true) {
                throw QuestAuthenticationException("The headset is locked and did not accept the saved PIN", pinRejected = true)
            }
            pinUnlocked = true
        }

        var authenticated = false
        val challenge = parameters.authenticationChallenge
        if (challenge != null) {
            val key = deviceKey
                ?: throw QuestAuthenticationException("This headset is already paired and needs its device key")
            val digest = QuestCrypto.hmacSha256(key, challenge)
            try {
                exchange(QuestCommand.Authenticate, AuthenticationRequest(digest).encode(), secure = true)
            } catch (error: QuestRequestException) {
                if (generation != ProtocolGeneration.Modern || error.errorCode != RequestError.USER_PIN_REQUIRED) throw error
                throw QuestAuthenticationException(
                    "The headset is locked. Put it on, unlock it with its PIN or pattern, then connect again.",
                    lockedOnHeadset = true,
                )
            }
            authenticated = true
        }

        val result = HandshakeResult(serverCertificate, authenticated, pinUnlocked, generation)
        lastHandshake = result
        return result
    }

    private suspend fun exchange(
        command: QuestCommand,
        payload: ByteArray?,
        secure: Boolean,
        responseBudgetMs: Long = BleConstants.RESPONSE_BUDGET_MS,
    ): ByteArray? {
        val link = transport ?: throw QuestDisconnectedException()
        val currentSequence = sequence
        sequence = currentSequence + 1
        val envelope = RequestEnvelope(
            messageType = MessageType.REQUEST,
            command = command.code,
            sequence = currentSequence,
            payload = payload,
            deviceAddress = link.deviceAddress,
        ).encode()

        val outbound = if (secure) QuestCrypto.seal(envelope, requireSessionKey()) else envelope
        DebugLog.d {
            "TX code=${command.code} seq=$currentSequence secure=$secure plainLen=${envelope.size} outLen=${outbound.size}"
        }
        var inbound = withContext(NonCancellable) { link.transact(outbound, responseBudgetMs) }
        var response = decodeResponse(command, currentSequence, inbound, secure)
        var staleSkipped = 0
        while (staleSkipped < MAX_STALE_RESPONSES) {
            val echoed = response.echoedSequence ?: break
            if (echoed >= currentSequence) break
            staleSkipped++
            inbound = withContext(NonCancellable) { link.receive(responseBudgetMs) }
            response = decodeResponse(command, currentSequence, inbound, secure)
        }
        if (response.status == ResponseStatus.ERROR) {
            if (secure && response.echoedSequence == null) {
                secureChannel = false
                throw QuestSessionLostException()
            }
            val error = response.payload?.let { RequestErrorResponse.decode(it) }
            throw QuestRequestException(error?.errorCode, error?.description, error?.details, error?.detailCode)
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
        DebugLog.d {
            "RX code=${command.code} seq=$sequence inLen=${inbound.size} opened=${opened?.let { Hex.encode(it) } ?: "NULL"}"
        }
        if (opened == null) {
            secureChannel = false
            throw QuestSessionLostException()
        }
        return ResponseEnvelope.decode(opened)
    }

    private fun requireSessionKey(): ByteArray =
        sessionKey ?: throw QuestProtocolException("Secure channel not established")

    private companion object {
        const val MAX_STALE_RESPONSES = 4
        const val RECONNECT_ATTEMPTS = 2
        const val RECONNECT_DELAY_MS = 1_000L
        const val LOST_MESSAGE =
            "Lost the Bluetooth connection to the headset. Keep the phone close, wake the headset and reconnect."
    }
}
