package com.universalremote.protocols.androidtv

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream

/**
 * The small part of the protocol buffers format that Android TV's messages need: integers, strings, bytes and nested
 * messages.
 */
internal class ProtoMessage private constructor(private val fields: Map<Int, List<Any>>) {
    fun has(field: Int) = field in fields

    fun int(field: Int): Int = (fields[field]?.last() as? Long)?.toInt() ?: 0

    fun bytes(field: Int): ByteArray = fields[field]?.last() as? ByteArray ?: ByteArray(0)

    fun string(field: Int): String = bytes(field).decodeToString()

    fun message(field: Int): ProtoMessage = parse(bytes(field))

    companion object {
        fun parse(data: ByteArray): ProtoMessage {
            val fields = mutableMapOf<Int, MutableList<Any>>()
            val input = data.inputStream()
            while (input.available() > 0) {
                val tag = input.readVarint()
                val value: Any = when (val type = (tag and 7).toInt()) {
                    0 -> input.readVarint()
                    1 -> input.readExactly(8)
                    2 -> input.readExactly(input.readVarint())
                    5 -> input.readExactly(4)
                    else -> throw IOException("Unknown field type $type")
                }
                fields.getOrPut((tag ushr 3).toInt()) { mutableListOf() } += value
            }
            return ProtoMessage(fields)
        }
    }
}

internal class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun int(field: Int, value: Int) = apply {
        out.writeVarint(field.toLong() shl 3)
        out.writeVarint(value.toLong())
    }

    fun bytes(field: Int, value: ByteArray) = apply {
        out.writeVarint(field.toLong() shl 3 or 2)
        out.writeVarint(value.size.toLong())
        out.write(value)
    }

    fun string(field: Int, value: String) = bytes(field, value.encodeToByteArray())

    fun message(field: Int, build: ProtoWriter.() -> Unit) = bytes(field, proto(build))

    fun toByteArray(): ByteArray = out.toByteArray()
}

internal fun proto(build: ProtoWriter.() -> Unit): ByteArray = ProtoWriter().apply(build).toByteArray()

/** Messages on the wire are preceded by their length. */
internal fun framed(message: ByteArray): ByteArray =
    ByteArrayOutputStream().apply { writeVarint(message.size.toLong()); write(message) }.toByteArray()

/** Returns null when the stream ends between messages. */
internal fun InputStream.readFramed(): ProtoMessage? {
    val first = read()
    if (first < 0) return null
    return ProtoMessage.parse(readExactly(readVarint(first)))
}

private const val MAX_LENGTH = 1024L * 1024

private fun InputStream.readExactly(length: Long): ByteArray {
    if (length !in 0..MAX_LENGTH) throw IOException("Message of $length bytes")
    val result = ByteArray(length.toInt())
    var done = 0
    while (done < result.size) {
        val n = read(result, done, result.size - done)
        if (n < 0) throw EOFException()
        done += n
    }
    return result
}

private fun InputStream.readVarint(first: Int = read()): Long {
    var byte = first
    var result = 0L
    var shift = 0
    while (true) {
        if (byte < 0) throw EOFException()
        result = result or ((byte and 0x7F).toLong() shl shift)
        if (byte and 0x80 == 0) return result
        shift += 7
        if (shift >= 64) throw IOException("Number too long")
        byte = read()
    }
}

private fun ByteArrayOutputStream.writeVarint(value: Long) {
    var rest = value
    while (rest and 0x7F.inv().toLong() != 0L) {
        write((rest and 0x7F or 0x80).toInt())
        rest = rest ushr 7
    }
    write(rest.toInt())
}
