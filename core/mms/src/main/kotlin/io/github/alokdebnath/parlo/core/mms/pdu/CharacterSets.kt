/*
 * Copyright (C) 2007 Esmertec AG.
 * Copyright (C) 2007 The Android Open Source Project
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

import java.nio.charset.Charset

/** IANA MIBenum values of the character sets MMS uses, and their MIME names. */
object CharacterSets {
    const val ANY_CHARSET = 0x00
    const val US_ASCII = 0x03
    const val ISO_8859_1 = 0x04
    const val UTF_8 = 0x6A
    const val DEFAULT_CHARSET = UTF_8

    private val names = mapOf(
        ANY_CHARSET to "*",
        US_ASCII to "us-ascii",
        ISO_8859_1 to "iso-8859-1",
        0x05 to "iso-8859-2",
        0x06 to "iso-8859-3",
        0x07 to "iso-8859-4",
        0x08 to "iso-8859-5",
        0x09 to "iso-8859-6",
        0x0A to "iso-8859-7",
        0x0B to "iso-8859-8",
        0x0C to "iso-8859-9",
        0x11 to "shift_JIS",
        0x12 to "euc-jp",
        0x26 to "euc-kr",
        0x27 to "iso-2022-jp",
        0x28 to "iso-2022-jp-2",
        UTF_8 to "utf-8",
        0x71 to "gbk",
        0x72 to "gb18030",
        0x07E9 to "gb2312",
        0x07EA to "big5",
        0x03E8 to "iso-10646-ucs-2",
        0x03F7 to "utf-16",
        0x0825 to "hz-gb-2312",
    )
    private val mibEnums = names.entries.associate { (mib, name) -> name.lowercase() to mib }

    /** The MIME name of [mibEnum], or null when MMS does not know it. */
    fun mimeName(mibEnum: Int): String? = names[mibEnum]

    /** The MIBenum value of a MIME charset name (case-insensitive), or null when MMS does not know it. */
    fun mibEnum(mimeName: String): Int? = mibEnums[mimeName.lowercase()]

    /**
     * The Java charset for [mibEnum]. "Any" means the default (UTF-8); an unknown or unsupported
     * charset falls back to ISO-8859-1, which never fails to decode.
     */
    fun charsetOf(mibEnum: Int): Charset {
        if (mibEnum == ANY_CHARSET) return Charsets.UTF_8
        val name = names[mibEnum] ?: return Charsets.ISO_8859_1
        return runCatching { Charset.forName(name) }.getOrDefault(Charsets.ISO_8859_1)
    }
}
