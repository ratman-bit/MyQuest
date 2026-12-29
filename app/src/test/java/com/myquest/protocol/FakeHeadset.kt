package com.myquest.protocol

import com.myquest.protocol.ble.QuestTransport
import com.myquest.protocol.ble.QuestTransportFactory
import com.myquest.protocol.client.QuestDisconnectedException
import com.myquest.protocol.command.QuestCommand
import com.myquest.protocol.command.RequestError
import com.myquest.protocol.command.ResponseStatus
import com.myquest.protocol.crypto.QuestCrypto
import com.myquest.protocol.wire.decodeFields
import com.myquest.protocol.wire.encodeMessage

class FakeHeadset(
    private var claimedKey: ByteArray? = null,
    private val modern: Boolean = false,
) : QuestTransportFactory {

    data class Seen(val command: Int, val sequence: Int, val link: Int)

    class Reply(val payload: ByteArray? = null, val errorCode: Int? = null, val errorText: String? = null)

    private class Request(val command: Int, val sequence: Int, val payload: ByteArray?)

    val seen = mutableListOf<Seen>()
    val handlers = HashMap<Int, (ByteArray?) -> Reply>()
    var linksOpened = 0
        private set
    var openAttempts = 0
        private set
    var refuseOpens = 0
    var dropBefore: QuestCommand? = null
    var dropAfter: QuestCommand? = null
    var forgetSessionBefore: QuestCommand? = null
    var rejectWithoutSequence: QuestCommand? = null

    val claimed: Boolean get() = claimedKey != null

    private var current: Link? = null

    fun count(command: QuestCommand): Int = seen.count { it.command == command.code }

    fun dropLinkWhileIdle() {
        current?.dropWhileIdle()
    }

    override suspend fun open(onLinkLost: () -> Unit): QuestTransport {
        openAttempts++
        if (refuseOpens > 0) {
            refuseOpens--
            throw QuestDisconnectedException("unreachable")
        }
        linksOpened++
        return Link(linksOpened, onLinkLost).also { current = it }
    }

    private inner class Link(private val index: Int, private val onLinkLost: () -> Unit) : QuestTransport {

        override val deviceAddress: String = "AA:BB:CC:DD:EE:FF"

        override var isOpen: Boolean = true
            private set

        private var sessionKey: ByteArray? = null
        private var challenge: ByteArray? = null
        private var authenticated = false
        private var awaitingHello = false
        private val sequences = HashSet<Int>()

        fun dropWhileIdle() {
            isOpen = false
            onLinkLost()
        }

        override fun close() {
            isOpen = false
        }

        override suspend fun receive(responseBudgetMs: Long): ByteArray = error("No queued response")

        override suspend fun transact(packet: ByteArray, responseBudgetMs: Long): ByteArray {
            if (!isOpen) throw QuestDisconnectedException()
            val opened = sessionKey?.let { QuestCrypto.open(packet, it) }
            val request = decode(opened ?: packet)
            val command = QuestCommand.entries.firstOrNull { it.code == request.command }

            if (command != null && command == dropBefore) {
                dropBefore = null
                isOpen = false
                throw QuestDisconnectedException()
            }
            if (command != null && command == forgetSessionBefore) {
                forgetSessionBefore = null
                sessionKey = null
                return plainError(null, "Protocol message not expected")
            }

            seen += Seen(request.command, request.sequence, index)
            val reply = respond(request, secure = opened != null)

            if (command != null && command == dropAfter) {
                dropAfter = null
                isOpen = false
                throw QuestDisconnectedException()
            }
            return reply
        }

        private fun respond(request: Request, secure: Boolean): ByteArray {
            if (request.command == QuestCommand.KeyExchange.code) return hello(request)
            if (!secure) return plainError(null, "Protocol message not expected")

            val command = QuestCommand.entries.firstOrNull { it.code == request.command }
            if (command != null && command == rejectWithoutSequence) {
                rejectWithoutSequence = null
                return sealed(null, ResponseStatus.ERROR, errorBody(RequestError.BAD_REQUEST, "Protocol message not expected"))
            }
            if (!sequences.add(request.sequence) || awaitingHello) {
                return sealed(null, ResponseStatus.ERROR, errorBody(RequestError.BAD_REQUEST, "Protocol message not expected"))
            }

            if (request.command == QuestCommand.Authenticate.code) {
                val expected = QuestCrypto.hmacSha256(claimedKey ?: ByteArray(0), challenge ?: ByteArray(0))
                val digest = field(request.payload, 1)
                return if (claimedKey != null && digest != null && digest.contentEquals(expected)) {
                    authenticated = true
                    sealed(request.sequence, ResponseStatus.OK, null)
                } else {
                    failure(request, RequestError.AUTHENTICATION_FAILURE, "Authentication failed")
                }
            }
            if (claimedKey != null && !authenticated) {
                return failure(request, RequestError.AUTHENTICATION_FAILURE, "Not authenticated")
            }
            if (request.command == QuestCommand.WriteDeviceKey.code) {
                claimedKey = field(request.payload, 1)
                if (modern) authenticated = true else awaitingHello = true
                return sealed(request.sequence, ResponseStatus.OK, null)
            }
            if (modern && claimedKey == null && request.command !in ALWAYS_ALLOWED) {
                return failure(request, RequestError.UNSUPPORTED_METHOD, "Device not claimed by user")
            }
            if (modern && request.command in DEPRECATED) {
                return failure(request, RequestError.UNSUPPORTED_METHOD, "un-supported")
            }

            val reply = handlers[request.command]?.invoke(request.payload) ?: Reply()
            return if (reply.errorCode != null) {
                failure(request, reply.errorCode, reply.errorText)
            } else {
                sealed(request.sequence, ResponseStatus.OK, reply.payload)
            }
        }

        private fun hello(request: Request): ByteArray {
            val clientPublicKey = field(request.payload, 1) ?: error("Missing client key")
            val pair = QuestCrypto.generateEphemeralKeyPair()
            sessionKey = QuestCrypto.deriveSessionKey(clientPublicKey, pair.privateKey)
            authenticated = false
            awaitingHello = false
            val newChallenge = if (claimedKey != null) QuestCrypto.randomBytes(32) else null
            challenge = newChallenge
            val parameters = encodeMessage {
                bytes(1, pair.publicKey)
                bytes(2, newChallenge)
            }
            val body = encodeMessage {
                message(1, parameters)
                bytes(3, CERTIFICATE)
                if (modern) int32(4, 2)
            }
            return envelope(request.sequence, ResponseStatus.OK, body)
        }

        private fun failure(request: Request, code: Int, text: String?): ByteArray =
            sealed(request.sequence, ResponseStatus.ERROR, errorBody(code, text))

        private fun sealed(sequence: Int?, status: Int, payload: ByteArray?): ByteArray =
            QuestCrypto.seal(envelope(sequence, status, payload), sessionKey ?: error("No session"))

        private fun plainError(sequence: Int?, text: String): ByteArray =
            envelope(sequence, ResponseStatus.ERROR, errorBody(RequestError.BAD_REQUEST, text))
    }

    private fun decode(bytes: ByteArray): Request {
        var command = 0
        var sequence = 0
        var payload: ByteArray? = null
        decodeFields(bytes) { field, _, reader ->
            when (field) {
                2 -> { command = reader.readInt32(); true }
                3 -> { sequence = reader.readUInt32(); true }
                4 -> { payload = reader.readBytes(); true }
                else -> false
            }
        }
        return Request(command, sequence, payload)
    }

    private fun field(bytes: ByteArray?, number: Int): ByteArray? {
        var value: ByteArray? = null
        decodeFields(bytes ?: return null) { field, _, reader ->
            if (field == number) { value = reader.readBytes(); true } else false
        }
        return value
    }

    private fun envelope(sequence: Int?, status: Int, payload: ByteArray?): ByteArray = encodeMessage {
        uint32(1, sequence)
        int32(2, status)
        bytes(3, payload)
    }

    private fun errorBody(code: Int, text: String?): ByteArray = encodeMessage {
        int32(1, code)
        string(2, text)
    }

    companion object {
        val CERTIFICATE: ByteArray = "fake-headset-certificate".toByteArray()
        private val ALWAYS_ALLOWED = setOf(
            QuestCommand.WifiStatus.code,
            QuestCommand.DeviceStatus.code,
            QuestCommand.BuildInfo.code,
            QuestCommand.DevicePinStatus.code,
            QuestCommand.GetOtaEnabled.code,
        )
        private val DEPRECATED = setOf(
            QuestCommand.SetOtaEnabled.code,
            QuestCommand.NuxCompleted.code,
            QuestCommand.SetAdbEnabled.code,
            QuestCommand.GetAdbEnabled.code,
        )
    }
}
