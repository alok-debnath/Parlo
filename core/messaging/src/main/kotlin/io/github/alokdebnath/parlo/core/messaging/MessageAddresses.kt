package io.github.alokdebnath.parlo.core.messaging

import android.net.Uri

/** Reads the people out of an sms:, smsto:, mms: or mmsto: link. */
object MessageAddresses {
    private val SCHEMES = setOf("sms", "smsto", "mms", "mmsto")

    fun fromUri(uri: Uri): List<String> {
        if (uri.scheme?.lowercase() !in SCHEMES) return emptyList()
        // "smsto:123,456?body=hi": the part before any query, decoded.
        val raw = uri.schemeSpecificPart.orEmpty().substringBefore('?')
        return parse(raw)
    }

    /** Splits a list of numbers written with commas or semicolons. */
    fun parse(raw: String): List<String> = raw.split(',', ';').map(String::trim).filter(String::isNotEmpty).distinct()

    /** The message text a link carries in its ?body= part, if any. */
    fun bodyOf(uri: Uri): String? = uri.encodedSchemeSpecificPart?.substringAfter('?', "")
        ?.split('&')
        ?.firstOrNull { it.startsWith("body=") }
        ?.removePrefix("body=")
        ?.let(Uri::decode)
        ?.takeIf(String::isNotEmpty)
}
