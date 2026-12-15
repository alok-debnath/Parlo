package io.github.alokdebnath.parlo.core.mms.pdu

import java.io.ByteArrayOutputStream

/** Builds wire bytes by hand, so the parser tests do not depend on the composer. */
internal class TestBytes {
    private val out = ByteArrayOutputStream()

    fun byte(vararg values: Int) = apply { values.forEach { out.write(it) } }

    fun text(value: String) = apply {
        out.write(value.toByteArray(Charsets.UTF_8))
        out.write(0)
    }

    fun raw(value: ByteArray) = apply { out.write(value) }

    /** [block]'s bytes behind a one-byte short length (under 31 bytes). */
    fun lengthPrefixed(block: TestBytes.() -> Unit) = apply {
        val inner = TestBytes().apply(block).build()
        check(inner.size < 31)
        out.write(inner.size)
        out.write(inner)
    }

    /** A part: its header and data lengths (both under 128), headers, then data. */
    fun part(headers: TestBytes.() -> Unit, data: ByteArray) = apply {
        val header = TestBytes().apply(headers).build()
        check(header.size < 128 && data.size < 128)
        out.write(header.size)
        out.write(data.size)
        out.write(header)
        out.write(data)
    }

    fun build(): ByteArray = out.toByteArray()
}

internal fun typeCode(contentType: String) = 0x80 or checkNotNull(WellKnownContentTypes.indexOf(contentType))
