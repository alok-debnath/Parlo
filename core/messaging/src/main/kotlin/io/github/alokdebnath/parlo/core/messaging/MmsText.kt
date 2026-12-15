package io.github.alokdebnath.parlo.core.messaging

import java.nio.charset.Charset

/** Text the MMS store keeps in its raw form. */
internal object MmsText {
    /**
     * The store keeps an MMS subject as its original bytes read as ISO-8859-1, with the real
     * character set (an IANA MIBenum) beside it. Turns it back into the text the sender wrote.
     */
    fun decode(stored: String?, charset: Int): String? {
        if (stored == null) return null
        val target = charsetOf(charset) ?: return stored
        if (target == Charsets.ISO_8859_1) return stored
        return runCatching { String(stored.toByteArray(Charsets.ISO_8859_1), target) }.getOrDefault(stored)
    }

    private fun charsetOf(mib: Int): Charset? = when (mib) {
        MIB_US_ASCII -> Charsets.US_ASCII
        MIB_ISO_8859_1 -> Charsets.ISO_8859_1
        MIB_UTF_8 -> Charsets.UTF_8
        MIB_UTF_16 -> Charsets.UTF_16
        MIB_UCS_2 -> Charsets.UTF_16BE
        else -> null
    }

    private const val MIB_US_ASCII = 3
    private const val MIB_ISO_8859_1 = 4
    private const val MIB_UTF_8 = 106
    private const val MIB_UCS_2 = 1000
    private const val MIB_UTF_16 = 1015
}
