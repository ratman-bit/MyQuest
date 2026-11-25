package com.myquest.crypto

import com.myquest.protocol.crypto.NaCl
import com.myquest.protocol.crypto.QuestCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NaClTest {

    private fun hex(value: String): ByteArray =
        ByteArray(value.length / 2) { ((Character.digit(value[it * 2], 16) shl 4) or Character.digit(value[it * 2 + 1], 16)).toByte() }

    @Test
    fun x25519_rfc7748_vector() {
        val scalar = hex("a546e36bf0527c9d3b16154b82465edd62144c0ac1fc5a18506a2244ba449ac4")
        val point = hex("e6db6867583030db3594c1a424b15f7c726624ec26b3353b10a903a6d0ab1c4c")
        val expected = hex("c3da55379de9c6908e94ea4df28d084f32eccf03491c71f754b4075577a28552")
        val result = ByteArray(32)
        NaCl.scalarMult(result, scalar, point)
        assertArrayEquals(expected, result)
    }

    @Test
    fun box_shared_key_is_symmetric() {
        val alice = QuestCrypto.generateEphemeralKeyPair()
        val bob = QuestCrypto.generateEphemeralKeyPair()
        val ab = QuestCrypto.deriveSessionKey(bob.publicKey, alice.privateKey)
        val ba = QuestCrypto.deriveSessionKey(alice.publicKey, bob.privateKey)
        assertArrayEquals(ab, ba)
    }

    @Test
    fun secretbox_round_trip() {
        val alice = QuestCrypto.generateEphemeralKeyPair()
        val bob = QuestCrypto.generateEphemeralKeyPair()
        val key = QuestCrypto.deriveSessionKey(bob.publicKey, alice.privateKey)
        val message = "MyQuest companion handshake payload \u0001\u0002\u0003".toByteArray()
        val sealed = QuestCrypto.seal(message, key)
        val opened = QuestCrypto.open(sealed, QuestCrypto.deriveSessionKey(alice.publicKey, bob.privateKey))
        assertArrayEquals(message, opened)
    }

    @Test
    fun secretbox_rejects_tampered_ciphertext() {
        val pair = QuestCrypto.generateEphemeralKeyPair()
        val key = QuestCrypto.deriveSessionKey(pair.publicKey, pair.privateKey)
        val sealed = QuestCrypto.seal("hello".toByteArray(), key)
        sealed[sealed.size - 1] = (sealed[sealed.size - 1].toInt() xor 0x01).toByte()
        assertNull(QuestCrypto.open(sealed, key))
    }

    @Test
    fun empty_payload_round_trip() {
        val pair = QuestCrypto.generateEphemeralKeyPair()
        val key = QuestCrypto.deriveSessionKey(pair.publicKey, pair.privateKey)
        val sealed = QuestCrypto.seal(ByteArray(0), key)
        val opened = QuestCrypto.open(sealed, key)
        assertTrue(opened != null && opened.isEmpty())
    }
}
