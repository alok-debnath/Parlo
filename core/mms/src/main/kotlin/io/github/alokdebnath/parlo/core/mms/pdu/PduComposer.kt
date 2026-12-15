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
import java.io.IOException
import java.io.InputStream

/**
 * Composes the binary encoding of a [GenericPdu] (OMA MMS encapsulation 1.2, WSP primitives).
 *
 * Only the PDUs a client sends are supported: [SendReq], [NotifyRespInd], [AcknowledgeInd],
 * [ReadRecInd] and [NotificationInd]. Parts that carry a [PduPart.dataUri] instead of bytes are read
 * through [openPartData].
 *
 * Addresses should be digits with an optional leading plus (`+15551234567`) or an email address; a
 * phone number gets the `/TYPE=PLMN` suffix the MMSC expects.
 */
class PduComposer(private val pdu: GenericPdu, private val openPartData: (uri: String) -> InputStream? = { null }) {
    private val headers = pdu.headers

    /** The encoded PDU. Throws [MmsException] when the PDU type is unsupported or a required field is missing. */
    fun make(): ByteArray {
        val out = WspWriter()
        out.octet(PduHeaders.MESSAGE_TYPE)
        out.octet(pdu.messageType)
        when (pdu.messageType) {
            PduHeaders.MESSAGE_TYPE_SEND_REQ -> sendReq(out)

            PduHeaders.MESSAGE_TYPE_NOTIFYRESP_IND -> {
                requiredString(out, PduHeaders.TRANSACTION_ID)
                version(out)
                requiredOctet(out, PduHeaders.STATUS)
            }

            PduHeaders.MESSAGE_TYPE_ACKNOWLEDGE_IND -> {
                requiredString(out, PduHeaders.TRANSACTION_ID)
                version(out)
                optionalOctet(out, PduHeaders.REPORT_ALLOWED)
            }

            PduHeaders.MESSAGE_TYPE_READ_REC_IND -> {
                version(out)
                requiredString(out, PduHeaders.MESSAGE_ID)
                recipients(out, PduHeaders.TO, required = true)
                from(out)
                optionalDate(out)
                requiredOctet(out, PduHeaders.READ_STATUS)
            }

            PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND -> {
                requiredString(out, PduHeaders.TRANSACTION_ID)
                version(out)
                from(out)
                optionalSubject(out)
                messageClass(out, required = true)
                requiredLong(out, PduHeaders.MESSAGE_SIZE) { longInteger(it) }
                requiredLong(out, PduHeaders.EXPIRY) { relativeTime(it) }
                requiredString(out, PduHeaders.CONTENT_LOCATION)
            }

            else -> throw MmsException("Cannot compose PDU type 0x${pdu.messageType.toString(16)}")
        }
        return out.toByteArray()
    }

    private fun sendReq(out: WspWriter) {
        requiredString(out, PduHeaders.TRANSACTION_ID)
        version(out)
        optionalDate(out)
        from(out)
        val recipientCount = intArrayOf(PduHeaders.TO, PduHeaders.CC, PduHeaders.BCC)
            .sumOf { recipients(out, it, required = false) }
        if (recipientCount == 0) throw MmsException("A message needs at least one recipient")
        optionalSubject(out)
        messageClass(out, required = false)
        headers.long(PduHeaders.EXPIRY)?.let {
            out.octet(PduHeaders.EXPIRY)
            out.relativeTime(it)
        }
        optionalOctet(out, PduHeaders.PRIORITY)
        optionalOctet(out, PduHeaders.DELIVERY_REPORT)
        optionalOctet(out, PduHeaders.READ_REPORT)
        out.octet(PduHeaders.CONTENT_TYPE)
        body(out, (pdu as SendReq).body)
    }

    private fun version(out: WspWriter) {
        out.octet(PduHeaders.MMS_VERSION)
        out.shortInteger(headers.octet(PduHeaders.MMS_VERSION) ?: PduHeaders.CURRENT_MMS_VERSION)
    }

    private fun requiredString(out: WspWriter, field: Int) {
        val value = headers.string(field) ?: throw missing(field)
        out.octet(field)
        out.textString(value.toByteArray(Charsets.ISO_8859_1))
    }

    private fun requiredOctet(out: WspWriter, field: Int) {
        out.octet(field)
        out.octet(headers.octet(field) ?: throw missing(field))
    }

    private fun optionalOctet(out: WspWriter, field: Int) {
        val value = headers.octet(field) ?: return
        out.octet(field)
        out.octet(value)
    }

    private fun requiredLong(out: WspWriter, field: Int, write: WspWriter.(Long) -> Unit) {
        val value = headers.long(field) ?: throw missing(field)
        out.octet(field)
        out.write(value)
    }

    private fun optionalDate(out: WspWriter) {
        val date = headers.long(PduHeaders.DATE) ?: return
        out.octet(PduHeaders.DATE)
        out.longInteger(date)
    }

    private fun optionalSubject(out: WspWriter) {
        val subject = headers.encoded(PduHeaders.SUBJECT) ?: return
        out.octet(PduHeaders.SUBJECT)
        out.encodedString(subject)
    }

    /** Writes every address of [field] and returns how many there were. */
    private fun recipients(out: WspWriter, field: Int, required: Boolean): Int {
        val addresses = headers.addresses(field)
        if (addresses.isEmpty() && required) throw missing(field)
        for (address in addresses) {
            out.octet(field)
            out.encodedString(withAddressType(address))
        }
        return addresses.size
    }

    private fun from(out: WspWriter) {
        out.octet(PduHeaders.FROM)
        val from = headers.encoded(PduHeaders.FROM)
        if (from == null || from.text.isEmpty() || from.text == PduHeaders.FROM_INSERT_ADDRESS_TOKEN_STR) {
            out.octet(1)
            out.octet(PduHeaders.FROM_INSERT_ADDRESS_TOKEN)
        } else {
            out.withLength {
                octet(PduHeaders.FROM_ADDRESS_PRESENT_TOKEN)
                encodedString(withAddressType(from))
            }
        }
    }

    private fun messageClass(out: WspWriter, required: Boolean) {
        val value = headers.string(PduHeaders.MESSAGE_CLASS)
        if (value == null) {
            if (required) throw missing(PduHeaders.MESSAGE_CLASS)
            return
        }
        out.octet(PduHeaders.MESSAGE_CLASS)
        when (value) {
            PduHeaders.MESSAGE_CLASS_PERSONAL_STR -> out.octet(PduHeaders.MESSAGE_CLASS_PERSONAL)
            PduHeaders.MESSAGE_CLASS_ADVERTISEMENT_STR -> out.octet(PduHeaders.MESSAGE_CLASS_ADVERTISEMENT)
            PduHeaders.MESSAGE_CLASS_INFORMATIONAL_STR -> out.octet(PduHeaders.MESSAGE_CLASS_INFORMATIONAL)
            PduHeaders.MESSAGE_CLASS_AUTO_STR -> out.octet(PduHeaders.MESSAGE_CLASS_AUTO)
            else -> out.textString(value.toByteArray(Charsets.ISO_8859_1))
        }
    }

    /** Expiry is sent as seconds relative to delivery. */
    private fun WspWriter.relativeTime(seconds: Long) = withLength {
        octet(PduHeaders.VALUE_RELATIVE_TOKEN)
        longInteger(seconds)
    }

    /** The Content-Type header value with its start and type parameters, then the multipart body. */
    private fun body(out: WspWriter, body: PduBody?) {
        val contentType = headers.string(PduHeaders.CONTENT_TYPE) ?: throw missing(PduHeaders.CONTENT_TYPE)
        val typeCode = WellKnownContentTypes.indexOf(contentType)
            ?: throw MmsException("Unsupported message content type $contentType")
        if (body == null || body.size == 0) {
            out.shortInteger(typeCode)
            out.uintvar(0)
            return
        }
        val first = body[0]
        out.withLength {
            shortInteger(typeCode)
            first.contentId?.let {
                octet(PartField.DEP_START)
                textString(it.toByteArray())
            }
            octet(PartField.CT_MR_TYPE)
            textString(first.contentType.toByteArray())
        }
        out.uintvar(body.size.toLong())
        for (part in body.parts) {
            val header = partHeader(part)
            val data = partData(part)
            out.uintvar(header.size.toLong())
            out.uintvar(data.size.toLong())
            out.bytes(header)
            out.bytes(data)
        }
    }

    private fun partHeader(part: PduPart): ByteArray {
        val out = WspWriter()
        out.withLength {
            val code = WellKnownContentTypes.indexOf(part.contentType)
            if (code == null) textString(part.contentType.toByteArray()) else shortInteger(code)
            octet(PartField.DEP_NAME)
            textString((part.name ?: part.filename ?: part.contentLocation ?: DEFAULT_PART_NAME).toByteArray())
            if (part.charset != CharacterSets.ANY_CHARSET) {
                octet(PartField.CHARSET)
                shortInteger(part.charset)
            }
        }
        part.contentId?.let {
            out.octet(PartField.CONTENT_ID)
            out.quotedString(it.toByteArray())
        }
        part.contentLocation?.let {
            out.octet(PartField.CONTENT_LOCATION)
            out.textString(it.toByteArray())
        }
        return out.toByteArray()
    }

    private fun partData(part: PduPart): ByteArray {
        part.data?.let { return it }
        val uri = part.dataUri ?: return ByteArray(0)
        val stream = openPartData(uri) ?: throw MmsException("Cannot open the data of part $uri")
        return try {
            stream.use { it.readBytes() }
        } catch (e: IOException) {
            throw MmsException("Cannot read the data of part $uri", e)
        }
    }

    private fun withAddressType(address: EncodedStringValue): EncodedStringValue {
        val suffix = when {
            IPV4.matches(address.text) -> "/TYPE=IPV4"
            PHONE.matches(address.text) -> "/TYPE=PLMN"
            IPV6.matches(address.text) -> "/TYPE=IPV6"
            else -> return address
        }
        return address.withSuffix(suffix.toByteArray())
    }

    private fun missing(field: Int) = MmsException("Required header 0x${field.toString(16)} is not set")

    private companion object {
        const val DEFAULT_PART_NAME = "smil.xml"
        val PHONE = Regex("""\+?[0-9.\-]+""")
        val IPV4 = Regex("""[0-9]{1,3}(\.[0-9]{1,3}){3}""")
        val IPV6 = Regex("""[a-fA-F0-9]{4}(:[a-fA-F0-9]{4}){7}""")
    }
}

/** The WSP primitives of the binary MMS encoding, written to a growing buffer. */
internal class WspWriter {
    private val out = ByteArrayOutputStream()

    fun toByteArray(): ByteArray = out.toByteArray()

    fun octet(value: Int) = out.write(value)

    fun bytes(value: ByteArray) = out.write(value)

    /** A value 0..127, sent with the high bit set. */
    fun shortInteger(value: Int) = octet(value or 0x80)

    /** Up to 8 bytes, most significant first, after a one-byte length. */
    fun longInteger(value: Long) {
        val size = if (value == 0L) 0 else (64 - java.lang.Long.numberOfLeadingZeros(value) + 7) / 8
        octet(size)
        for (shift in (size - 1) downTo 0) octet((value ushr (shift * 8)).toInt() and 0xFF)
    }

    /** A variable-length unsigned integer: seven bits per byte, the high bit marking more to come. */
    fun uintvar(value: Long) {
        var shift = 0
        while (shift < 28 && value ushr (shift + 7) != 0L) shift += 7
        while (shift > 0) {
            octet(((value ushr shift) and 0x7F).toInt() or 0x80)
            shift -= 7
        }
        octet((value and 0x7F).toInt())
    }

    fun valueLength(length: Int) {
        if (length < LENGTH_QUOTE) {
            octet(length)
        } else {
            octet(LENGTH_QUOTE)
            uintvar(length.toLong())
        }
    }

    /** A zero-terminated string; one starting with a high-bit byte is quoted so it is not read as a token. */
    fun textString(text: ByteArray) {
        if (text.isNotEmpty() && text[0].toInt() and 0xFF > TEXT_MAX) octet(TEXT_MAX)
        bytes(text)
        octet(0)
    }

    fun quotedString(text: ByteArray) {
        octet(QUOTED_STRING_FLAG)
        bytes(text)
        octet(0)
    }

    /** A character set code followed by the text, as one length-prefixed value. */
    fun encodedString(value: EncodedStringValue) = withLength {
        shortInteger(value.characterSet)
        textString(value.textBytes())
    }

    /** Writes what [block] produces behind its value-length. */
    inline fun withLength(block: WspWriter.() -> Unit) {
        val inner = WspWriter().apply(block).toByteArray()
        valueLength(inner.size)
        bytes(inner)
    }

    private companion object {
        const val LENGTH_QUOTE = 31
        const val TEXT_MAX = 127
        const val QUOTED_STRING_FLAG = 34
    }
}
