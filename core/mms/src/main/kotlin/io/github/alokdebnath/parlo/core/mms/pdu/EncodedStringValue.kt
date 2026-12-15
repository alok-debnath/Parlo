/*
 * Copyright (C) 2007-2008 Esmertec AG.
 * Copyright (C) 2007-2008 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Converted to Kotlin and modified for Parlo.
 */

package io.github.alokdebnath.parlo.core.mms.pdu

/**
 * Text in one of the character sets of [CharacterSets], kept as raw bytes so that what was received
 * is what gets stored and sent. Immutable.
 */
class EncodedStringValue(val characterSet: Int, data: ByteArray) {
    private val bytes = data.copyOf()

    /** Encodes [text] in [characterSet] (UTF-8 by default). */
    constructor(text: String, characterSet: Int = CharacterSets.DEFAULT_CHARSET) :
        this(characterSet, text.toByteArray(CharacterSets.charsetOf(characterSet)))

    /** The raw text bytes. */
    fun textBytes(): ByteArray = bytes.copyOf()

    /** The text, decoded with [characterSet]. */
    val text: String get() = String(bytes, CharacterSets.charsetOf(characterSet))

    /** The same text with [suffix] appended to its bytes, in the same character set. */
    internal fun withSuffix(suffix: ByteArray) = EncodedStringValue(characterSet, bytes + suffix)

    override fun equals(other: Any?) =
        other is EncodedStringValue && characterSet == other.characterSet && bytes.contentEquals(other.bytes)

    override fun hashCode() = 31 * characterSet + bytes.contentHashCode()

    override fun toString() = text

    companion object {
        /** Splits [src] at semicolons into addresses; empty parts are dropped. */
        fun extract(src: String): List<EncodedStringValue> =
            src.split(';').filter { it.isNotEmpty() }.map { EncodedStringValue(it) }

        /** Joins the texts of [addresses] with semicolons. */
        fun concat(addresses: List<EncodedStringValue>): String = addresses.joinToString(";") { it.text }
    }
}
