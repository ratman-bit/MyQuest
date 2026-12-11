package com.myquest.protocol.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class EphemeralKeyPair(val publicKey: ByteArray, val privateKey: ByteArray)

object QuestCrypto {

    private val rng = SecureRandom()

    const val KEY_SIZE = 32
    const val NONCE_SIZE = 24

    fun randomBytes(size: Int): ByteArray {
        val out = ByteArray(size)
        rng.nextBytes(out)
        return out
    }

    fun generateEphemeralKeyPair(): EphemeralKeyPair {
        val priv = randomBytes(KEY_SIZE)
        val pub = ByteArray(KEY_SIZE)
        NaCl.scalarMultBase(pub, priv)
        return EphemeralKeyPair(pub, priv)
    }

    fun deriveSessionKey(serverPublicKey: ByteArray, clientPrivateKey: ByteArray): ByteArray {
        val key = ByteArray(KEY_SIZE)
        NaCl.boxBeforeNm(key, serverPublicKey, clientPrivateKey)
        return key
    }

    fun seal(plaintext: ByteArray, sessionKey: ByteArray): ByteArray =
        sealWithNonce(plaintext, sessionKey, randomBytes(NONCE_SIZE))

    fun sealWithNonce(plaintext: ByteArray, sessionKey: ByteArray, nonce: ByteArray): ByteArray {
        val padded = ByteArray(32 + plaintext.size)
        System.arraycopy(plaintext, 0, padded, 32, plaintext.size)
        val boxed = ByteArray(padded.size)
        NaCl.secretBox(boxed, padded, padded.size, nonce, sessionKey)
        val out = ByteArray(NONCE_SIZE + boxed.size - 16)
        System.arraycopy(nonce, 0, out, 0, NONCE_SIZE)
        System.arraycopy(boxed, 16, out, NONCE_SIZE, boxed.size - 16)
        return out
    }

    fun open(packet: ByteArray, sessionKey: ByteArray): ByteArray? {
        if (packet.size < NONCE_SIZE + 16) return null
        val nonce = packet.copyOfRange(0, NONCE_SIZE)
        val bodySize = packet.size - NONCE_SIZE
        val cFull = ByteArray(16 + bodySize)
        System.arraycopy(packet, NONCE_SIZE, cFull, 16, bodySize)
        val m = ByteArray(cFull.size)
        if (NaCl.secretBoxOpen(m, cFull, cFull.size, nonce, sessionKey) != 0) return null
        return m.copyOfRange(32, m.size)
    }

    fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(message)
    }

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)
}
