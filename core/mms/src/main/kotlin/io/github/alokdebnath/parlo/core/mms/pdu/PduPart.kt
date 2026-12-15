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
 * One part of an MMS body: an image, a text, a SMIL layout. Its bytes are either in [data] or, for a
 * part stored in the Telephony provider, behind [dataUri].
 *
 * Text fields hold the received characters; a part's names are UTF-8 on the wire.
 */
class PduPart(
    var contentType: String = WellKnownContentTypes.ANY,
    var data: ByteArray? = null,
    var name: String? = null,
    var filename: String? = null,
    var contentLocation: String? = null,
    var contentDisposition: String? = null,
    var contentTransferEncoding: String? = null,
    /** MIBenum value of the character set of a text part, or [CharacterSets.ANY_CHARSET] (0) when unknown. */
    var charset: Int = CharacterSets.ANY_CHARSET,
    /** Where the bytes live in the provider (a `content://mms/part/<id>` URI), when [data] is not loaded. */
    var dataUri: String? = null,
) {
    /** The part's Content-ID, always wrapped in angle brackets; null when unset. */
    var contentId: String? = null
        set(value) {
            require(value == null || value.isNotEmpty()) { "Content-Id may not be empty." }
            field = value?.let { if (it.length > 1 && it.startsWith('<') && it.endsWith('>')) it else "<$it>" }
        }

    /** The name SMIL refers to this part by: its name, file name or location, else `cid:<id>`. */
    fun generateLocation(): String = name ?: filename ?: contentLocation ?: contentId?.let { "cid:$it" }.orEmpty()
}

/** The Content-Type and part header codes of the WAP binary encoding that the parser and composer share. */
internal object PartField {
    const val CHARSET = 0x81
    const val TYPE = 0x83
    const val DEP_NAME = 0x85
    const val CT_MR_TYPE = 0x89
    const val DEP_START = 0x8A
    const val NAME = 0x97
    const val FILENAME = 0x98
    const val START = 0x99
    const val CONTENT_LOCATION = 0x8E
    const val CONTENT_ID = 0xC0
    const val DEP_CONTENT_DISPOSITION = 0xAE
    const val CONTENT_DISPOSITION = 0xC5
    const val DISPOSITION_FROM_DATA = 0x80
    const val DISPOSITION_ATTACHMENT = 0x81
    const val DISPOSITION_INLINE = 0x82
    const val CONTENT_TRANSFER_ENCODING = "Content-Transfer-Encoding"
}

/** The ordered parts of a multipart MMS body. */
class PduBody(val parts: MutableList<PduPart> = mutableListOf()) {
    operator fun get(index: Int): PduPart = parts[index]

    val size: Int get() = parts.size
}
