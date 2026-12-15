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

import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * Parses the binary encoding of an MMS PDU (OMA MMS encapsulation 1.2, WSP primitives) into the
 * matching [GenericPdu] subclass: [SendReq], [SendConf], [NotificationInd], [NotifyRespInd],
 * [RetrieveConf], [DeliveryInd], [AcknowledgeInd], [ReadOrigInd] or [ReadRecInd].
 *
 * Message bytes come from the network and may be corrupt; [parse] returns null for anything it
 * cannot read, never throws. Relative expiry and delivery times are turned into absolute ones with
 * [nowMillis].
 */
class PduParser(data: ByteArray, private val nowMillis: () -> Long = System::currentTimeMillis) {
    private val reader = WspReader(data)

    /** The Content-Type `start` and `type` parameters, which say which part goes first. */
    private var startParam: String? = null
    private var typeParam: String? = null

    /** The PDU, or null when the data is not a supported, well-formed MMS message. */
    fun parse(): GenericPdu? = try {
        parseMessage()
    } catch (_: MalformedPduException) {
        null
    } catch (_: InvalidHeaderValueException) {
        null
    }

    private fun parseMessage(): GenericPdu? {
        val headers = parseHeaders()
        if (!hasMandatoryHeaders(headers)) return null
        val type = headers.octet(PduHeaders.MESSAGE_TYPE)
        val retrieveStatus = headers.octet(PduHeaders.RETRIEVE_STATUS) ?: PduHeaders.RETRIEVE_STATUS_OK
        val hasBody = type == PduHeaders.MESSAGE_TYPE_SEND_REQ ||
            (type == PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF && retrieveStatus == PduHeaders.RETRIEVE_STATUS_OK)
        val body = if (hasBody) parseParts(reader) else null
        return when (type) {
            PduHeaders.MESSAGE_TYPE_SEND_REQ -> SendReq(headers, body)

            PduHeaders.MESSAGE_TYPE_SEND_CONF -> SendConf(headers)

            PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND -> NotificationInd(headers)

            PduHeaders.MESSAGE_TYPE_NOTIFYRESP_IND -> NotifyRespInd(headers)

            PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF ->
                RetrieveConf(headers, body).takeIf {
                    retrieveStatus != PduHeaders.RETRIEVE_STATUS_OK || it.contentType in RETRIEVE_CONTENT_TYPES
                }

            PduHeaders.MESSAGE_TYPE_DELIVERY_IND -> DeliveryInd(headers)

            PduHeaders.MESSAGE_TYPE_ACKNOWLEDGE_IND -> AcknowledgeInd(headers)

            PduHeaders.MESSAGE_TYPE_READ_ORIG_IND -> ReadOrigInd(headers)

            PduHeaders.MESSAGE_TYPE_READ_REC_IND -> ReadRecInd(headers)

            else -> null
        }
    }

    /** Reads headers up to and including Content-Type, which ends the header section. */
    private fun parseHeaders(): PduHeaders {
        val headers = PduHeaders()
        while (reader.hasMore) {
            val field = reader.read()
            if (field in TEXT_MIN..TEXT_MAX) { // An application header: name and value, both ignored.
                reader.unread()
                reader.wapString()
                reader.skipValue()
                continue
            }
            when (field) {
                PduHeaders.MESSAGE_TYPE -> {
                    val type = reader.read()
                    if (type in PduHeaders.MESSAGE_TYPE_FORWARD_REQ..PduHeaders.MESSAGE_TYPE_CANCEL_CONF) {
                        throw MalformedPduException("Unsupported message type 0x${type.toString(16)}")
                    }
                    headers.setOctet(field, type)
                }

                in OCTET_FIELDS -> headers.setOctet(field, reader.read())

                PduHeaders.DATE, PduHeaders.REPLY_CHARGING_SIZE, PduHeaders.MESSAGE_SIZE ->
                    headers.put(field, reader.longInteger())

                PduHeaders.MESSAGE_COUNT, PduHeaders.START, PduHeaders.LIMIT ->
                    headers.put(field, reader.integerValue())

                in TEXT_FIELDS -> headers.put(field, reader.wapString()?.iso())

                in ENCODED_FIELDS -> headers.put(field, reader.encodedString())

                PduHeaders.BCC, PduHeaders.CC, PduHeaders.TO ->
                    reader.encodedString()?.let { headers.addAddress(field, it.withoutAddressType()) }

                PduHeaders.DELIVERY_TIME, PduHeaders.EXPIRY, PduHeaders.REPLY_CHARGING_DEADLINE -> {
                    reader.valueLength()
                    val relative = reader.read() == PduHeaders.VALUE_RELATIVE_TOKEN
                    val time = reader.longInteger()
                    headers.put(field, if (relative) nowMillis() / 1000 + time else time)
                }

                PduHeaders.FROM -> {
                    reader.valueLength()
                    val from = if (reader.read() == PduHeaders.FROM_ADDRESS_PRESENT_TOKEN) {
                        reader.encodedString()?.withoutAddressType()
                    } else {
                        EncodedStringValue(PduHeaders.FROM_INSERT_ADDRESS_TOKEN_STR)
                    }
                    headers.put(field, from)
                }

                PduHeaders.MESSAGE_CLASS -> {
                    if (reader.peek() >= PduHeaders.MESSAGE_CLASS_PERSONAL) {
                        headers.put(field, MESSAGE_CLASSES[reader.read()])
                    } else {
                        headers.put(field, reader.wapString()?.iso())
                    }
                }

                PduHeaders.MMS_VERSION -> headers.setOctet(field, reader.shortInteger())

                PduHeaders.PREVIOUSLY_SENT_BY -> {
                    reader.valueLength()
                    reader.integerValue()
                    headers.put(field, reader.encodedString())
                }

                PduHeaders.PREVIOUSLY_SENT_DATE -> {
                    reader.valueLength()
                    reader.integerValue()
                    headers.put(field, reader.longInteger())
                }

                PduHeaders.ELEMENT_DESCRIPTOR -> reader.contentType()

                PduHeaders.CONTENT_TYPE -> {
                    val contentType = reader.contentType()
                    headers.put(field, contentType.type)
                    startParam = contentType.start
                    typeParam = contentType.typeParam
                    return headers
                }

                else -> reader.skipValue() // Header we do not model: skip its value, keep going.
            }
        }
        return headers
    }

    /** Reads a multipart body: a count, then per part its header length, data length, headers and data. */
    private fun parseParts(reader: WspReader): PduBody {
        val count = reader.uintvar()
        val body = PduBody()
        var firstPlaced = false
        repeat(count) {
            val headerLength = reader.uintvar()
            val dataLength = reader.uintvar()
            val headerStart = reader.pos
            val contentType = reader.contentType()
            val part = PduPart(contentType.type, name = contentType.name, charset = contentType.charset ?: 0)
            val headerEnd = headerStart + headerLength
            if (reader.pos > headerEnd) throw MalformedPduException("Part header is shorter than its content type")
            parsePartHeaders(reader, part, headerEnd)
            reader.pos = headerEnd.coerceAtMost(reader.end)
            if (part.contentLocation == null && part.name == null && part.filename == null && part.contentId == null) {
                part.contentLocation = nowMillis().toString(8)
            }
            var placed = part
            if (dataLength > 0) {
                val data = reader.readBytes(dataLength)
                if (part.contentType.equals(MmsContentType.MULTIPART_ALTERNATIVE, ignoreCase = true)) {
                    // Keep only the first alternative.
                    parseParts(WspReader(data)).parts.firstOrNull()?.let { placed = it }
                } else {
                    part.data = decodeTransferEncoding(data, part.contentTransferEncoding)
                }
            }
            if (!firstPlaced && isFirstPart(placed)) {
                firstPlaced = true
                body.parts.add(0, placed)
            } else {
                body.parts.add(placed)
            }
        }
        return body
    }

    private fun parsePartHeaders(reader: WspReader, part: PduPart, end: Int) {
        while (reader.pos < end) {
            val header = reader.read()
            when {
                header in TEXT_MIN..TEXT_MAX -> { // An application header such as Content-Transfer-Encoding.
                    reader.unread()
                    val name = reader.wapString()?.iso()
                    val value = reader.textValue()?.iso()
                    if (PartField.CONTENT_TRANSFER_ENCODING.equals(name, ignoreCase = true)) {
                        part.contentTransferEncoding = value
                    }
                }

                header <= TEXT_MAX -> return

                // A header we cannot size: the rest of this part's headers are dropped.
                else -> when (header) {
                    PartField.CONTENT_LOCATION -> reader.wapString()?.let { part.contentLocation = it.utf8() }
                    PartField.CONTENT_ID -> reader.wapString(quoted = true)?.let { part.contentId = it.utf8() }
                    PartField.DEP_CONTENT_DISPOSITION, PartField.CONTENT_DISPOSITION -> parseDisposition(reader, part)
                    else -> reader.skipValue()
                }
            }
        }
    }

    /** `Content-Disposition: <type>; filename=<name>`; only the disposition and the file name are kept. */
    private fun parseDisposition(reader: WspReader, part: PduPart) {
        val valueEnd = reader.valueLength() + reader.pos
        part.contentDisposition = when (reader.read()) {
            PartField.DISPOSITION_FROM_DATA -> "from-data"

            PartField.DISPOSITION_ATTACHMENT -> "attachment"

            PartField.DISPOSITION_INLINE -> "inline"

            else -> {
                reader.unread()
                reader.wapString()?.iso()
            }
        }
        if (reader.pos < valueEnd && reader.read() == PartField.FILENAME) {
            part.filename = reader.wapString()?.utf8()
        }
        if (reader.pos < valueEnd) reader.pos = valueEnd.coerceAtMost(reader.end)
    }

    /** True for the part the Content-Type parameters name as the root (the SMIL part, usually). */
    private fun isFirstPart(part: PduPart): Boolean {
        startParam?.let { return it.asContentId() == part.contentId }
        return typeParam != null && typeParam == part.contentType
    }

    private fun decodeTransferEncoding(data: ByteArray, encoding: String?): ByteArray = when {
        encoding.equals("base64", ignoreCase = true) ->
            runCatching { Base64.getMimeDecoder().decode(data) }.getOrDefault(data)

        encoding.equals("quoted-printable", ignoreCase = true) -> decodeQuotedPrintable(data) ?: data

        else -> data
    }

    private fun hasMandatoryHeaders(headers: PduHeaders): Boolean = with(headers) {
        octet(PduHeaders.MMS_VERSION) != null && when (octet(PduHeaders.MESSAGE_TYPE)) {
            PduHeaders.MESSAGE_TYPE_SEND_REQ ->
                has(PduHeaders.CONTENT_TYPE) && has(PduHeaders.FROM) && has(PduHeaders.TRANSACTION_ID)

            PduHeaders.MESSAGE_TYPE_SEND_CONF -> has(PduHeaders.RESPONSE_STATUS) && has(PduHeaders.TRANSACTION_ID)

            PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND ->
                has(PduHeaders.CONTENT_LOCATION) && has(PduHeaders.EXPIRY) && has(PduHeaders.MESSAGE_CLASS) &&
                    has(PduHeaders.MESSAGE_SIZE) && has(PduHeaders.TRANSACTION_ID)

            PduHeaders.MESSAGE_TYPE_NOTIFYRESP_IND -> has(PduHeaders.STATUS) && has(PduHeaders.TRANSACTION_ID)

            PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF -> has(PduHeaders.CONTENT_TYPE) && has(PduHeaders.DATE)

            PduHeaders.MESSAGE_TYPE_DELIVERY_IND ->
                has(PduHeaders.DATE) && has(PduHeaders.MESSAGE_ID) && has(PduHeaders.STATUS) && has(PduHeaders.TO)

            PduHeaders.MESSAGE_TYPE_ACKNOWLEDGE_IND -> has(PduHeaders.TRANSACTION_ID)

            PduHeaders.MESSAGE_TYPE_READ_ORIG_IND ->
                has(PduHeaders.DATE) && has(PduHeaders.FROM) && has(PduHeaders.MESSAGE_ID) &&
                    has(PduHeaders.READ_STATUS) && has(PduHeaders.TO)

            PduHeaders.MESSAGE_TYPE_READ_REC_IND ->
                has(PduHeaders.FROM) && has(PduHeaders.MESSAGE_ID) && has(PduHeaders.READ_STATUS) &&
                    has(PduHeaders.TO)

            else -> false
        }
    }

    /** Drops a `/TYPE=PLMN`-style suffix: the address type is not part of the address. */
    private fun EncodedStringValue.withoutAddressType(): EncodedStringValue {
        val bytes = textBytes()
        val slash = bytes.indexOf('/'.code.toByte())
        return if (slash > 0) EncodedStringValue(characterSet, bytes.copyOf(slash)) else this
    }

    private companion object {
        const val TEXT_MIN = 32
        const val TEXT_MAX = 127

        val OCTET_FIELDS = setOf(
            PduHeaders.REPORT_ALLOWED, PduHeaders.ADAPTATION_ALLOWED, PduHeaders.DELIVERY_REPORT,
            PduHeaders.DRM_CONTENT, PduHeaders.DISTRIBUTION_INDICATOR, PduHeaders.QUOTAS,
            PduHeaders.READ_REPORT, PduHeaders.STORE, PduHeaders.STORED, PduHeaders.TOTALS,
            PduHeaders.SENDER_VISIBILITY, PduHeaders.READ_STATUS, PduHeaders.CANCEL_STATUS,
            PduHeaders.PRIORITY, PduHeaders.STATUS, PduHeaders.REPLY_CHARGING, PduHeaders.MM_STATE,
            PduHeaders.RECOMMENDED_RETRIEVAL_MODE, PduHeaders.CONTENT_CLASS, PduHeaders.RETRIEVE_STATUS,
            PduHeaders.STORE_STATUS, PduHeaders.RESPONSE_STATUS,
        )
        val TEXT_FIELDS = setOf(
            PduHeaders.TRANSACTION_ID, PduHeaders.REPLY_CHARGING_ID, PduHeaders.AUX_APPLIC_ID,
            PduHeaders.APPLIC_ID, PduHeaders.REPLY_APPLIC_ID, PduHeaders.MESSAGE_ID, PduHeaders.REPLACE_ID,
            PduHeaders.CANCEL_ID, PduHeaders.CONTENT_LOCATION,
        )
        val ENCODED_FIELDS = setOf(
            PduHeaders.SUBJECT,
            PduHeaders.RECOMMENDED_RETRIEVAL_MODE_TEXT,
            PduHeaders.RETRIEVE_TEXT,
            PduHeaders.STATUS_TEXT,
            PduHeaders.STORE_STATUS_TEXT,
            PduHeaders.RESPONSE_TEXT,
        )
        val MESSAGE_CLASSES = mapOf(
            PduHeaders.MESSAGE_CLASS_PERSONAL to PduHeaders.MESSAGE_CLASS_PERSONAL_STR,
            PduHeaders.MESSAGE_CLASS_ADVERTISEMENT to PduHeaders.MESSAGE_CLASS_ADVERTISEMENT_STR,
            PduHeaders.MESSAGE_CLASS_INFORMATIONAL to PduHeaders.MESSAGE_CLASS_INFORMATIONAL_STR,
            PduHeaders.MESSAGE_CLASS_AUTO to PduHeaders.MESSAGE_CLASS_AUTO_STR,
        )
        val RETRIEVE_CONTENT_TYPES = setOf(
            MmsContentType.MULTIPART_MIXED,
            MmsContentType.MULTIPART_RELATED,
            MmsContentType.MULTIPART_ALTERNATIVE,
        )
    }
}

/** The bytes are not an MMS PDU this parser can read. */
internal class MalformedPduException(message: String) : Exception(message)

/** A Content-Type value: the type, plus the parameters the parser uses. */
internal class ContentTypeValue(val type: String) {
    var start: String? = null
    var typeParam: String? = null
    var name: String? = null
    var charset: Int? = null
}

private fun ByteArray.iso() = String(this, Charsets.ISO_8859_1)

private fun ByteArray.utf8() = String(this, Charsets.UTF_8)

/** A Content-Id with its angle brackets, whether or not it came with them. */
private fun String.asContentId() = if (length > 1 && startsWith('<') && endsWith('>')) this else "<$this>"

/** RFC 1521 quoted-printable rules 1 and 2; null when the data is not valid quoted-printable. */
private fun decodeQuotedPrintable(bytes: ByteArray): ByteArray? {
    val out = ByteArrayOutputStream(bytes.size)
    var i = 0
    while (i < bytes.size) {
        val b = bytes[i++].toInt()
        if (b != '='.code) {
            out.write(b)
        } else if (i + 1 < bytes.size && bytes[i] == '\r'.code.toByte() && bytes[i + 1] == '\n'.code.toByte()) {
            i += 2 // Soft line break.
        } else {
            val high = bytes.getOrNull(i++)?.toInt()?.toChar()?.digitToIntOrNull(16) ?: return null
            val low = bytes.getOrNull(i++)?.toInt()?.toChar()?.digitToIntOrNull(16) ?: return null
            out.write(high * 16 + low)
        }
    }
    return out.toByteArray()
}

/** Cursor over PDU bytes with the WSP primitives of the MMS encoding. Reads past the end throw. */
internal class WspReader(private val buf: ByteArray) {
    var pos = 0
    val end get() = buf.size
    val hasMore get() = pos < buf.size

    fun peek(): Int = if (pos <
        buf.size
    ) {
        buf[pos].toInt() and 0xFF
    } else {
        throw MalformedPduException("Unexpected end of PDU")
    }

    fun read(): Int = peek().also { pos++ }

    /** Steps back over the byte just read. */
    fun unread() {
        pos--
    }

    /** Up to [length] bytes; fewer when the data is cut short. */
    fun readBytes(length: Int): ByteArray {
        val to = (pos.toLong() + length).coerceAtMost(buf.size.toLong()).toInt()
        return buf.copyOfRange(pos, to).also { pos = to }
    }

    /** A variable-length unsigned integer, seven bits per byte. */
    fun uintvar(): Int {
        var result = 0L
        repeat(MAX_UINTVAR_BYTES) {
            val b = read()
            result = (result shl 7) or (b and 0x7F).toLong()
            if (b and 0x80 == 0) {
                if (result > Int.MAX_VALUE) throw MalformedPduException("Length too large")
                return result.toInt()
            }
        }
        throw MalformedPduException("Variable-length integer too long")
    }

    fun valueLength(): Int {
        val first = read()
        return when {
            first <= SHORT_LENGTH_MAX -> first
            first == LENGTH_QUOTE -> uintvar()
            else -> throw MalformedPduException("Bad value length")
        }
    }

    fun shortInteger(): Int = read() and 0x7F

    fun longInteger(): Long {
        val count = read()
        if (count > LONG_INTEGER_LENGTH_MAX) throw MalformedPduException("Long integer longer than 8 bytes")
        var result = 0L
        repeat(count) { result = (result shl 8) + read() }
        return result
    }

    /** A short integer or a long integer, whichever the next byte announces. */
    fun integerValue(): Long = if (peek() > SHORT_INTEGER_MAX) shortInteger().toLong() else longInteger()

    /**
     * A zero-terminated string, without its quote byte and terminator. Control characters are
     * dropped. Null when empty; a string cut off by the end of the data ends there.
     */
    fun wapString(quoted: Boolean = false): ByteArray? {
        if (!hasMore) return null
        if (peek() == if (quoted) QUOTED_STRING_FLAG else QUOTE) pos++
        val out = ByteArrayOutputStream()
        while (hasMore) {
            val b = read()
            if (b == 0) break
            if (b in TEXT_MIN..126 || b >= 128 || b == '\t'.code || b == '\n'.code || b == '\r'.code) out.write(b)
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    /** A text value if one follows, else the value is skipped and null returned. */
    fun textValue(): ByteArray? {
        if (!hasMore) return null
        if (peek() in TEXT_MIN..TEXT_MAX) return wapString()
        skipValue()
        return null
    }

    /** Skips one WSP value: a length-prefixed blob, a text string or a short integer. */
    fun skipValue() {
        if (!hasMore) return
        when (peek()) {
            in 0..LENGTH_QUOTE -> {
                val length = valueLength()
                pos = (pos.toLong() + length).coerceAtMost(buf.size.toLong()).toInt()
            }

            in TEXT_MIN..TEXT_MAX -> wapString()

            else -> pos++
        }
    }

    /** An encoded-string-value: plain text, or a character set and text behind a value length. Null when empty. */
    fun encodedString(): EncodedStringValue? {
        if (peek() == 0) {
            pos++
            return null
        }
        var charset = CharacterSets.ANY_CHARSET
        if (peek() < TEXT_MIN) {
            valueLength()
            charset = shortInteger()
        }
        val text = wapString() ?: return null
        return EncodedStringValue(
            if (charset ==
                CharacterSets.ANY_CHARSET
            ) {
                CharacterSets.DEFAULT_CHARSET
            } else {
                charset
            },
            text,
        )
    }

    /** A Content-Type value: a well-known type code, a type string, or a length-prefixed type with parameters. */
    fun contentType(): ContentTypeValue {
        val first = peek()
        return when {
            first < TEXT_MIN -> contentTypeWithParameters()
            first <= TEXT_MAX -> ContentTypeValue(typeString())
            else -> ContentTypeValue(WellKnownContentTypes.typeAt(shortInteger()) ?: WellKnownContentTypes.ANY)
        }
    }

    private fun contentTypeWithParameters(): ContentTypeValue {
        val length = valueLength()
        val start = pos
        val first = peek()
        val value = when {
            first in TEXT_MIN..TEXT_MAX -> ContentTypeValue(typeString())

            first > TEXT_MAX ->
                ContentTypeValue(WellKnownContentTypes.typeAt(shortInteger()) ?: WellKnownContentTypes.ANY)

            else -> ContentTypeValue(WellKnownContentTypes.ANY)
        }
        val valueEnd = (start.toLong() + length).coerceAtMost(buf.size.toLong()).toInt()
        if (pos > valueEnd) return ContentTypeValue(WellKnownContentTypes.ANY)
        readParameters(value, valueEnd)
        pos = valueEnd
        return value
    }

    private fun readParameters(value: ContentTypeValue, valueEnd: Int) {
        while (pos < valueEnd) {
            when (read()) {
                PartField.TYPE, PartField.CT_MR_TYPE ->
                    value.typeParam = if (peek() > TEXT_MAX) {
                        WellKnownContentTypes.typeAt(shortInteger())
                    } else {
                        wapString()?.let { String(it, Charsets.ISO_8859_1) }
                    }

                PartField.START, PartField.DEP_START ->
                    value.start = wapString()?.let { String(it, Charsets.ISO_8859_1) }

                PartField.CHARSET -> {
                    val first = peek()
                    value.charset = if (first == 0 || first in (TEXT_MIN + 1) until TEXT_MAX) {
                        wapString()?.let { CharacterSets.mibEnum(String(it, Charsets.ISO_8859_1)) }
                            ?: CharacterSets.ANY_CHARSET
                    } else {
                        integerValue().toInt()
                    }
                }

                PartField.DEP_NAME, PartField.NAME -> value.name = wapString()?.let { String(it, Charsets.UTF_8) }

                else -> return // A parameter we do not know has a value we cannot size.
            }
        }
    }

    private fun typeString() = wapString()?.let { String(it, Charsets.ISO_8859_1) } ?: WellKnownContentTypes.ANY

    private companion object {
        const val TEXT_MIN = 32
        const val TEXT_MAX = 127
        const val QUOTE = 127
        const val QUOTED_STRING_FLAG = 34
        const val LENGTH_QUOTE = 31
        const val SHORT_LENGTH_MAX = 30
        const val SHORT_INTEGER_MAX = 127
        const val LONG_INTEGER_LENGTH_MAX = 8
        const val MAX_UINTVAR_BYTES = 5
    }
}
