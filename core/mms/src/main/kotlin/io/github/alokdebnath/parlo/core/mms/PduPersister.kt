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

package io.github.alokdebnath.parlo.core.mms

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Threads
import android.telephony.PhoneNumberUtils
import io.github.alokdebnath.parlo.core.mms.pdu.AcknowledgeInd
import io.github.alokdebnath.parlo.core.mms.pdu.CharacterSets
import io.github.alokdebnath.parlo.core.mms.pdu.DeliveryInd
import io.github.alokdebnath.parlo.core.mms.pdu.EncodedStringValue
import io.github.alokdebnath.parlo.core.mms.pdu.GenericPdu
import io.github.alokdebnath.parlo.core.mms.pdu.InvalidHeaderValueException
import io.github.alokdebnath.parlo.core.mms.pdu.MmsContentType
import io.github.alokdebnath.parlo.core.mms.pdu.MmsException
import io.github.alokdebnath.parlo.core.mms.pdu.MultimediaMessagePdu
import io.github.alokdebnath.parlo.core.mms.pdu.NotificationInd
import io.github.alokdebnath.parlo.core.mms.pdu.NotifyRespInd
import io.github.alokdebnath.parlo.core.mms.pdu.PduBody
import io.github.alokdebnath.parlo.core.mms.pdu.PduHeaders
import io.github.alokdebnath.parlo.core.mms.pdu.PduPart
import io.github.alokdebnath.parlo.core.mms.pdu.ReadOrigInd
import io.github.alokdebnath.parlo.core.mms.pdu.ReadRecInd
import io.github.alokdebnath.parlo.core.mms.pdu.RetrieveConf
import io.github.alokdebnath.parlo.core.mms.pdu.SendReq
import java.io.IOException

/** The folders of the Telephony MMS provider that a message can be stored in. */
enum class MmsBox(internal val uri: Uri, internal val code: Int) {
    INBOX(Mms.Inbox.CONTENT_URI, Mms.MESSAGE_BOX_INBOX),
    SENT(Mms.Sent.CONTENT_URI, Mms.MESSAGE_BOX_SENT),
    DRAFTS(Mms.Draft.CONTENT_URI, Mms.MESSAGE_BOX_DRAFTS),
    OUTBOX(Mms.Outbox.CONTENT_URI, Mms.MESSAGE_BOX_OUTBOX),
}

/**
 * Stores MMS messages in the Telephony provider (`content://mms`, its `part` and `addr` tables) and
 * reads them back as PDUs. Only the default SMS app may write there.
 *
 * Calls block on the provider and the part files: run them off the main thread.
 */
class PduPersister(context: Context) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver

    /**
     * Stores [pdu] as a new message in [box], with its addresses and parts, and returns its
     * `content://mms/<id>` URI. [subscriptionId] is the SIM it belongs to; [selfNumbers], the phone's
     * own numbers as far as its SIMs say, keep us out of the conversation of a received group message.
     * A message with no date (an announcement has none) is dated now.
     *
     * Supports [SendReq], [RetrieveConf], [NotificationInd] and the other PDUs that have a message
     * row; a failure leaves nothing behind.
     */
    @Throws(MmsException::class)
    fun persist(pdu: GenericPdu, box: MmsBox, subscriptionId: Int, selfNumbers: Collection<String> = emptyList()): Uri {
        val values = ContentValues()
        if (box != MmsBox.INBOX) {
            values.put(Mms.READ, 1)
            values.put(Mms.SEEN, 1)
        }
        putHeaders(values, pdu.headers)
        if (!values.containsKey(Mms.DATE)) values.put(Mms.DATE, System.currentTimeMillis() / MILLIS_PER_SECOND)
        val recipients = threadRecipients(pdu, selfNumbers.filter { it.isNotBlank() })
        if (recipients.isNotEmpty()) values.put(Mms.THREAD_ID, Threads.getOrCreateThreadId(context, recipients))
        val parts = (pdu as? MultimediaMessagePdu)?.body?.parts.orEmpty()
        values.put(Mms.TEXT_ONLY, if (parts.all { isTextOnlyType(it.contentType) }) 1 else 0)
        values.put(Mms.SUBSCRIPTION_ID, subscriptionId)

        val inserted = try {
            resolver.insert(box.uri, values)
        } catch (e: SQLiteException) {
            throw MmsException(e)
        } ?: throw MmsException("The provider refused the message")
        val id = ContentUris.parseId(inserted)
        val message = ContentUris.withAppendedId(Mms.CONTENT_URI, id)
        try {
            persistAddresses(id, pdu)
            parts.forEach { persistPart(it, id) }
        } catch (e: Exception) {
            runCatching { resolver.delete(message, null, null) }
            throw e as? MmsException ?: MmsException(e)
        }
        return message
    }

    /**
     * The message at [messageUri] (`content://mms/<id>`) as a PDU, with its addresses and parts, or
     * null when there is no such message. Text parts are loaded; image, audio and video parts carry
     * only a [PduPart.dataUri], which the composer reads when needed.
     */
    @Throws(MmsException::class)
    fun load(messageUri: Uri): GenericPdu? {
        val id = ContentUris.parseId(messageUri)
        val headers = PduHeaders()
        try {
            val cursor = resolver.query(messageUri, MESSAGE_PROJECTION, null, null, null) ?: return null
            cursor.use {
                if (it.count != 1 || !it.moveToFirst()) return null
                readHeaders(it, headers)
            }
            readAddresses(id, headers)
            val type = headers.octet(PduHeaders.MESSAGE_TYPE)
            val body = if (type == PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF || type == PduHeaders.MESSAGE_TYPE_SEND_REQ) {
                PduBody(readParts(id))
            } else {
                null
            }
            return createPdu(type, headers, body)
        } catch (e: SQLiteException) {
            throw MmsException(e)
        }
    }

    /** Moves a message to another folder and returns its URI (unchanged). */
    @Throws(MmsException::class)
    fun move(messageUri: Uri, to: MmsBox): Uri {
        val values = ContentValues(1).apply { put(Mms.MESSAGE_BOX, to.code) }
        try {
            resolver.update(messageUri, values, null, null)
        } catch (e: SQLiteException) {
            throw MmsException(e)
        }
        return messageUri
    }

    private fun putHeaders(values: ContentValues, headers: PduHeaders) {
        for ((field, column, charsetColumn) in ENCODED_COLUMNS) {
            val value = headers.encoded(field) ?: continue
            values.put(column, String(value.textBytes(), Charsets.ISO_8859_1))
            values.put(charsetColumn, value.characterSet)
        }
        for ((field, column) in TEXT_COLUMNS) headers.string(field)?.let { values.put(column, it) }
        for ((field, column) in OCTET_COLUMNS) headers.octet(field)?.let { values.put(column, it) }
        for ((field, column) in LONG_COLUMNS) headers.long(field)?.let { values.put(column, it) }
    }

    private fun readHeaders(cursor: Cursor, headers: PduHeaders) {
        for ((field, column, charsetColumn) in ENCODED_COLUMNS) {
            val text = cursor.getStringOrNull(column)?.takeIf { it.isNotEmpty() } ?: continue
            val charset = cursor.getInt(cursor.getColumnIndexOrThrow(charsetColumn))
            headers.put(field, EncodedStringValue(charset, text.toByteArray(Charsets.ISO_8859_1)))
        }
        for ((field, column) in TEXT_COLUMNS) headers.put(field, cursor.getStringOrNull(column))
        for ((field, column) in OCTET_COLUMNS) {
            val index = cursor.getColumnIndexOrThrow(column)
            if (cursor.isNull(index)) continue
            // A stored value the PDU model rejects is left out rather than failing the whole message.
            try {
                headers.setOctet(field, cursor.getInt(index))
            } catch (_: InvalidHeaderValueException) {
            }
        }
        for ((field, column) in LONG_COLUMNS) {
            val index = cursor.getColumnIndexOrThrow(column)
            if (!cursor.isNull(index)) headers.put(field, cursor.getLong(index))
        }
    }

    private fun readAddresses(id: Long, headers: PduHeaders) {
        val uri = Uri.parse("content://mms/$id/addr")
        resolver.query(uri, arrayOf(Mms.Addr.ADDRESS, Mms.Addr.CHARSET, Mms.Addr.TYPE), null, null, null)?.use {
            while (it.moveToNext()) {
                val address = it.getString(0)
                if (address.isNullOrEmpty()) continue
                val value = EncodedStringValue(it.getInt(1), address.toByteArray(Charsets.ISO_8859_1))
                when (val type = it.getInt(2)) {
                    PduHeaders.FROM -> headers.put(type, value)
                    PduHeaders.TO, PduHeaders.CC, PduHeaders.BCC -> headers.addAddress(type, value)
                }
            }
        }
    }

    private fun readParts(id: Long): MutableList<PduPart> {
        val parts = mutableListOf<PduPart>()
        val uri = Uri.parse("content://mms/$id/part")
        resolver.query(uri, PART_PROJECTION, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val partUri = Uri.parse("content://mms/part/${c.getLong(0)}")
                val part = PduPart(
                    contentType = c.getString(5) ?: "application/octet-stream",
                    name = c.getString(7),
                    filename = c.getString(6),
                    contentLocation = c.getString(4),
                    contentDisposition = c.getString(2),
                    charset = if (c.isNull(1)) CharacterSets.ANY_CHARSET else c.getInt(1),
                    dataUri = partUri.toString(),
                )
                c.getString(3)?.takeIf { it.isNotEmpty() }?.let { part.contentId = it }
                val type = part.contentType
                if (MmsContentType.isText(type)) {
                    part.data = (c.getString(8) ?: "").toByteArray(CharacterSets.charsetOf(part.charset))
                } else if (!MmsContentType.isImage(type) && !MmsContentType.isAudio(type) &&
                    !MmsContentType.isVideo(type)
                ) {
                    part.data = readAll(partUri)
                }
                parts += part
            }
        }
        return parts
    }

    private fun createPdu(type: Int?, headers: PduHeaders, body: PduBody?): GenericPdu = when (type) {
        PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND -> NotificationInd(headers)
        PduHeaders.MESSAGE_TYPE_DELIVERY_IND -> DeliveryInd(headers)
        PduHeaders.MESSAGE_TYPE_READ_ORIG_IND -> ReadOrigInd(headers)
        PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF -> RetrieveConf(headers, body)
        PduHeaders.MESSAGE_TYPE_SEND_REQ -> SendReq(headers, body)
        PduHeaders.MESSAGE_TYPE_ACKNOWLEDGE_IND -> AcknowledgeInd(headers)
        PduHeaders.MESSAGE_TYPE_NOTIFYRESP_IND -> NotifyRespInd(headers)
        PduHeaders.MESSAGE_TYPE_READ_REC_IND -> ReadRecInd(headers)
        else -> throw MmsException("Unsupported PDU type: ${type?.toString(16)}")
    }

    private fun persistAddresses(id: Long, pdu: GenericPdu) {
        val uri = Uri.parse("content://mms/$id/addr")
        for (type in ADDRESS_FIELDS) {
            val addresses = if (type == PduHeaders.FROM) {
                listOfNotNull(pdu.headers.encoded(type))
            } else {
                pdu.headers.addresses(type)
            }
            for (address in addresses) {
                val values = ContentValues(3).apply {
                    put(Mms.Addr.ADDRESS, String(address.textBytes(), Charsets.ISO_8859_1))
                    put(Mms.Addr.CHARSET, address.characterSet)
                    put(Mms.Addr.TYPE, type)
                }
                resolver.insert(uri, values) ?: throw MmsException("Failed to store an address")
            }
        }
    }

    private fun persistPart(part: PduPart, messageId: Long) {
        val type = storedContentType(part)
        val values = ContentValues(8)
        if (part.charset != CharacterSets.ANY_CHARSET) values.put(Mms.Part.CHARSET, part.charset)
        values.put(Mms.Part.CONTENT_TYPE, type)
        if (type == MmsContentType.APP_SMIL) values.put(Mms.Part.SEQ, -1)
        part.filename?.let { values.put(Mms.Part.FILENAME, it) }
        part.name?.let { values.put(Mms.Part.NAME, it) }
        part.contentDisposition?.let { values.put(Mms.Part.CONTENT_DISPOSITION, it) }
        part.contentId?.let { values.put(Mms.Part.CONTENT_ID, it) }
        part.contentLocation?.let { values.put(Mms.Part.CONTENT_LOCATION, it) }
        val partUri = resolver.insert(Uri.parse("content://mms/$messageId/part"), values)
            ?: throw MmsException("Failed to store a $type part")
        try {
            if (MmsContentType.isText(type)) {
                val data = part.data ?: return
                val text = ContentValues(1).apply { put(Mms.Part.TEXT, EncodedStringValue(part.charset, data).text) }
                if (resolver.update(partUri, text, null, null) !=
                    1
                ) {
                    throw MmsException("Failed to store text of $partUri")
                }
            } else {
                writePartData(part, partUri)
            }
        } catch (e: IOException) {
            throw MmsException(e)
        } catch (e: SQLiteException) {
            throw MmsException(e)
        }
    }

    private fun writePartData(part: PduPart, partUri: Uri) {
        val data = part.data
        val source = part.dataUri?.let(Uri::parse)
        val output = resolver.openOutputStream(partUri) ?: throw MmsException("Cannot write $partUri")
        output.use { out ->
            if (data != null) {
                out.write(data)
            } else if (source != null && source != partUri) {
                val input = resolver.openInputStream(source) ?: throw MmsException("Cannot read $source")
                input.use { it.copyTo(out) }
            }
        }
    }

    private fun readAll(uri: Uri): ByteArray = try {
        resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
    } catch (e: IOException) {
        throw MmsException(e)
    }

    /** The type a part is stored as: `image/jpg` is `image/jpeg`, and a vCard sent as plain text is a vCard. */
    private fun storedContentType(part: PduPart): String {
        val data = part.data
        return when {
            part.contentType == MmsContentType.IMAGE_JPG -> MmsContentType.IMAGE_JPEG

            part.contentType == MmsContentType.TEXT_PLAIN && data != null &&
                EncodedStringValue(part.charset, data).text.startsWith(BEGIN_VCARD) -> MmsContentType.TEXT_VCARD

            else -> part.contentType
        }
    }

    /** Whether a part keeps the message "text only": the SMIL layout and plain text do. */
    private fun isTextOnlyType(type: String) = type == MmsContentType.APP_SMIL || type == MmsContentType.TEXT_PLAIN

    /** Whose conversation a message belongs to: the sender of one received, the recipients of one sent. */
    private fun threadRecipients(pdu: GenericPdu, own: List<String>): Set<String> = when (pdu) {
        is SendReq -> pdu.to.mapTo(linkedSetOf()) { it.text }

        is NotificationInd -> listOfNotNull(pdu.from?.text).toSet()

        is RetrieveConf -> {
            val others = (pdu.to + pdu.cc).map { it.text }
            val result = linkedSetOf<String>()
            pdu.from?.let { result += it.text }
            // With no own number to filter, a single other address is just us: nothing to add.
            if (!(own.isEmpty() && others.size == 1)) {
                others.filterTo(result) { other -> own.none { PhoneNumberUtils.compare(other, it) } }
            }
            result
        }

        else -> emptySet()
    }

    private fun Cursor.getStringOrNull(column: String): String? = getString(getColumnIndexOrThrow(column))

    private data class EncodedColumn(val field: Int, val column: String, val charsetColumn: String)

    private companion object {
        const val MILLIS_PER_SECOND = 1000L
        const val BEGIN_VCARD = "BEGIN:VCARD"
        val ADDRESS_FIELDS = intArrayOf(PduHeaders.BCC, PduHeaders.CC, PduHeaders.FROM, PduHeaders.TO)

        val ENCODED_COLUMNS = listOf(
            EncodedColumn(PduHeaders.SUBJECT, Mms.SUBJECT, Mms.SUBJECT_CHARSET),
            EncodedColumn(PduHeaders.RETRIEVE_TEXT, Mms.RETRIEVE_TEXT, Mms.RETRIEVE_TEXT_CHARSET),
        )
        val TEXT_COLUMNS = listOf(
            PduHeaders.CONTENT_LOCATION to Mms.CONTENT_LOCATION,
            PduHeaders.CONTENT_TYPE to Mms.CONTENT_TYPE,
            PduHeaders.MESSAGE_CLASS to Mms.MESSAGE_CLASS,
            PduHeaders.MESSAGE_ID to Mms.MESSAGE_ID,
            PduHeaders.TRANSACTION_ID to Mms.TRANSACTION_ID,
        )
        val OCTET_COLUMNS = listOf(
            PduHeaders.CONTENT_CLASS to Mms.CONTENT_CLASS,
            PduHeaders.DELIVERY_REPORT to Mms.DELIVERY_REPORT,
            PduHeaders.MESSAGE_TYPE to Mms.MESSAGE_TYPE,
            PduHeaders.MMS_VERSION to Mms.MMS_VERSION,
            PduHeaders.PRIORITY to Mms.PRIORITY,
            PduHeaders.READ_REPORT to Mms.READ_REPORT,
            PduHeaders.READ_STATUS to Mms.READ_STATUS,
            PduHeaders.REPORT_ALLOWED to Mms.REPORT_ALLOWED,
            PduHeaders.RETRIEVE_STATUS to Mms.RETRIEVE_STATUS,
            PduHeaders.STATUS to Mms.STATUS,
        )
        val LONG_COLUMNS = listOf(
            PduHeaders.DATE to Mms.DATE,
            PduHeaders.DELIVERY_TIME to Mms.DELIVERY_TIME,
            PduHeaders.EXPIRY to Mms.EXPIRY,
            PduHeaders.MESSAGE_SIZE to Mms.MESSAGE_SIZE,
        )

        val MESSAGE_PROJECTION = (
            ENCODED_COLUMNS.flatMap { listOf(it.column, it.charsetColumn) } +
                (TEXT_COLUMNS + OCTET_COLUMNS + LONG_COLUMNS).map { it.second }
            ).toTypedArray()

        val PART_PROJECTION = arrayOf(
            Mms.Part._ID,
            Mms.Part.CHARSET,
            Mms.Part.CONTENT_DISPOSITION,
            Mms.Part.CONTENT_ID,
            Mms.Part.CONTENT_LOCATION,
            Mms.Part.CONTENT_TYPE,
            Mms.Part.FILENAME,
            Mms.Part.NAME,
            Mms.Part.TEXT,
        )
    }
}
