package com.myquest.protocol.wire

import java.io.ByteArrayOutputStream

const val WIRE_VARINT = 0
const val WIRE_FIXED64 = 1
const val WIRE_LENGTH = 2
const val WIRE_FIXED32 = 5

class ProtoWriter {
    private val buf = ByteArrayOutputStream()

    fun toByteArray(): ByteArray = buf.toByteArray()

    private fun writeVarint(value: Long) {
        var v = value
        while (true) {
            val b = (v and 0x7f).toInt()
            v = v ushr 7
            if (v != 0L) {
                buf.write(b or 0x80)
            } else {
                buf.write(b)
                return
            }
        }
    }

    private fun tag(field: Int, wire: Int) = writeVarint(((field shl 3) or wire).toLong())

    fun uint32(field: Int, value: Int?) {
        if (value == null) return
        tag(field, WIRE_VARINT)
        writeVarint(value.toLong() and 0xffffffffL)
    }

    fun int32(field: Int, value: Int?) {
        if (value == null) return
        tag(field, WIRE_VARINT)
        writeVarint(value.toLong())
    }

    fun uint64(field: Int, value: Long?) {
        if (value == null) return
        tag(field, WIRE_VARINT)
        writeVarint(value)
    }

    fun bool(field: Int, value: Boolean?) {
        if (value == null) return
        tag(field, WIRE_VARINT)
        writeVarint(if (value) 1L else 0L)
    }

    fun bytes(field: Int, value: ByteArray?) {
        if (value == null) return
        tag(field, WIRE_LENGTH)
        writeVarint(value.size.toLong())
        buf.write(value)
    }

    fun string(field: Int, value: String?) {
        if (value == null) return
        bytes(field, value.toByteArray(Charsets.UTF_8))
    }

    fun message(field: Int, value: ByteArray?) {
        if (value == null) return
        bytes(field, value)
    }

    fun repeatedMessage(field: Int, values: List<ByteArray>?) {
        if (values == null) return
        for (v in values) bytes(field, v)
    }
}

class ProtoReader(private val data: ByteArray, private var pos: Int = 0, private val end: Int = data.size) {

    fun hasMore(): Boolean = pos < end

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            val b = data[pos++].toInt() and 0xff
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        return result
    }

    fun readTag(): Int = if (!hasMore()) 0 else readVarint().toInt()

    fun readInt32(): Int = readVarint().toInt()

    fun readUInt32(): Int = readVarint().toInt()

    fun readInt64(): Long = readVarint()

    fun readUInt64(): Long = readVarint()

    fun readBool(): Boolean = readVarint() != 0L

    fun readBytes(): ByteArray {
        val len = readVarint().toInt()
        val out = data.copyOfRange(pos, pos + len)
        pos += len
        return out
    }

    fun readString(): String = String(readBytes(), Charsets.UTF_8)

    fun readMessageSlice(): ProtoReader {
        val len = readVarint().toInt()
        val reader = ProtoReader(data, pos, pos + len)
        pos += len
        return reader
    }

    fun skip(wire: Int) {
        when (wire) {
            WIRE_VARINT -> readVarint()
            WIRE_LENGTH -> {
                val len = readVarint().toInt()
                pos += len
            }
            WIRE_FIXED32 -> pos += 4
            WIRE_FIXED64 -> pos += 8
            else -> pos = end
        }
    }
}

inline fun encodeMessage(block: ProtoWriter.() -> Unit): ByteArray {
    val writer = ProtoWriter()
    writer.block()
    return writer.toByteArray()
}

inline fun decodeFields(data: ByteArray, block: (field: Int, wire: Int, reader: ProtoReader) -> Boolean) {
    val reader = ProtoReader(data)
    while (reader.hasMore()) {
        val tag = reader.readTag()
        if (tag == 0) break
        val field = tag ushr 3
        val wire = tag and 0x7
        if (!block(field, wire, reader)) reader.skip(wire)
    }
}
