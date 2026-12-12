package io.github.alokdebnath.parlo.core.adb

import java.io.ByteArrayOutputStream
import java.math.BigInteger

/**
 * The few DER (ASN.1) encodings a self-signed X.509 certificate needs. Enough for
 * [SelfSignedCertificate]; not a general ASN.1 library.
 */
internal object Der {
    fun sequence(vararg items: ByteArray) = tagged(0x30, concat(items))

    fun set(vararg items: ByteArray) = tagged(0x31, concat(items))

    fun integer(value: BigInteger) = tagged(0x02, value.toByteArray())

    fun nullValue() = byteArrayOf(0x05, 0x00)

    fun utf8(text: String) = tagged(0x0C, text.toByteArray(Charsets.UTF_8))

    fun utcTime(text: String) = tagged(0x17, text.toByteArray(Charsets.US_ASCII))

    /** A BIT STRING with no unused bits, as signatures are. */
    fun bitString(bytes: ByteArray) = tagged(0x03, byteArrayOf(0) + bytes)

    /** `[n] EXPLICIT`, a constructed context-specific tag. */
    fun explicit(tag: Int, content: ByteArray) = tagged(0xA0 or tag, content)

    fun oid(dotted: String): ByteArray {
        val parts = dotted.split('.').map(String::toLong)
        val body = ByteArrayOutputStream()
        body.write((parts[0] * 40 + parts[1]).toInt())
        parts.drop(2).forEach { body.write(base128(it)) }
        return tagged(0x06, body.toByteArray())
    }

    fun tagged(tag: Int, content: ByteArray): ByteArray = byteArrayOf(tag.toByte()) + length(content.size) + content

    private fun length(size: Int): ByteArray = when {
        size < 0x80 -> byteArrayOf(size.toByte())

        else -> {
            val bytes = BigInteger.valueOf(size.toLong()).toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
            byteArrayOf((0x80 or bytes.size).toByte()) + bytes
        }
    }

    private fun base128(value: Long): ByteArray {
        val groups = ArrayList<Int>()
        var rest = value
        do {
            groups.add((rest and 0x7F).toInt())
            rest = rest shr 7
        } while (rest > 0)
        return groups.reversed().mapIndexed { i, group ->
            (if (i < groups.size - 1) group or 0x80 else group).toByte()
        }.toByteArray()
    }

    private fun concat(items: Array<out ByteArray>): ByteArray =
        ByteArrayOutputStream().apply { items.forEach(::write) }.toByteArray()
}
