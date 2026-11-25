package com.myquest.util

object Hex {
    private val HEX_CHARS = "0123456789ABCDEF".toCharArray()

    fun encode(bytes: ByteArray): String {
        val result = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val value = b.toInt() and 0xff
            result.append(HEX_CHARS[value ushr 4])
            result.append(HEX_CHARS[value and 0x0f])
        }
        return result.toString()
    }

    fun decodeOrNull(value: String): ByteArray? {
        val cleaned = value.filterNot { it == ' ' || it == '\n' || it == '\r' || it == ':' }
        if (cleaned.length < 2 || cleaned.length % 2 != 0) return null
        return try {
            ByteArray(cleaned.length / 2) { index ->
                val hi = Character.digit(cleaned[index * 2], 16)
                val lo = Character.digit(cleaned[index * 2 + 1], 16)
                if (hi < 0 || lo < 0) return null
                ((hi shl 4) or lo).toByte()
            }
        } catch (error: Exception) {
            null
        }
    }
}
