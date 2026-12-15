package io.github.alokdebnath.parlo.core.messaging

import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Telephony.BaseMmsColumns
import android.provider.Telephony.Mms
import android.telephony.SubscriptionManager
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.mms.MmsBox
import io.github.alokdebnath.parlo.core.mms.PduPersister
import io.github.alokdebnath.parlo.core.mms.pdu.CharacterSets
import io.github.alokdebnath.parlo.core.mms.pdu.EncodedStringValue
import io.github.alokdebnath.parlo.core.mms.pdu.GenericPdu
import io.github.alokdebnath.parlo.core.mms.pdu.MmsContentType
import io.github.alokdebnath.parlo.core.mms.pdu.NotificationInd
import io.github.alokdebnath.parlo.core.mms.pdu.PduBody
import io.github.alokdebnath.parlo.core.mms.pdu.PduComposer
import io.github.alokdebnath.parlo.core.mms.pdu.PduHeaders
import io.github.alokdebnath.parlo.core.mms.pdu.PduPart
import io.github.alokdebnath.parlo.core.mms.pdu.SendReq
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sends and downloads picture (MMS) messages. Parlo only builds and stores the message; the system's
 * MMS service carries it over the carrier's MMS network, so no access point settings are needed.
 */
@Singleton
internal class MmsSender @Inject constructor(@ApplicationContext private val context: Context) {
    private val persister = PduPersister(context)
    private val resolver get() = context.contentResolver

    /**
     * Builds an MMS to [addresses] with [text] and [attachments], stores it as Sending (in the
     * conversation with exactly those people), and sends it. Throws [MessageNotSent] when an
     * attachment is too big or unreadable, or the store refuses the message.
     */
    suspend fun send(addresses: List<String>, text: String, attachments: List<Uri>, subscriptionId: Int?) =
        withContext(Dispatchers.IO) {
            val subId = subscriptionId ?: SubscriptionManager.getDefaultSmsSubscriptionId()
            val limits = MmsLimits.of(context, subId.takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID })
            val request = SendReq(PduBody(buildParts(text, attachments, limits).toMutableList()))
            addresses.forEach { request.addTo(EncodedStringValue(wireAddress(it))) }
            request.date = System.currentTimeMillis() / MILLIS_PER_SECOND
            request.messageClass = PduHeaders.MESSAGE_CLASS_PERSONAL_STR
            request.priority = PduHeaders.PRIORITY_NORMAL
            request.expiry = EXPIRY_SECONDS
            request.deliveryReport = PduHeaders.VALUE_NO
            request.readReport = PduHeaders.VALUE_NO
            request.messageSize = request.body?.parts?.sumOf { (it.data?.size ?: 0).toLong() }
            val stored = try {
                persister.persist(request, MmsBox.OUTBOX, subId)
            } catch (e: Exception) {
                Log.w(TAG, "Could not store the picture message", e)
                throw MessageNotSent(MessageNotSent.Reason.Failed, e)
            }
            transmit(stored, request, subId)
        }

    /** Sends a stored message again. */
    suspend fun resend(message: Uri) = withContext(Dispatchers.IO) {
        val pdu = persister.load(message) as? SendReq ?: return@withContext
        val subId = resolver.query(message, arrayOf(BaseMmsColumns.SUBSCRIPTION_ID), null, null, null)
            ?.use { if (it.moveToFirst()) it.getInt(0) else null } ?: SubscriptionManager.getDefaultSmsSubscriptionId()
        val outbox = runCatching { persister.move(message, MmsBox.OUTBOX) }.getOrDefault(message)
        transmit(outbox, pdu, subId)
    }

    /** Asks the system to download an announced MMS; [MmsStatusReceiver] stores it when it arrives. */
    suspend fun download(notification: Uri) = withContext(Dispatchers.IO) {
        val row = resolver.query(
            notification,
            arrayOf(BaseMmsColumns.CONTENT_LOCATION, BaseMmsColumns.SUBSCRIPTION_ID),
            null,
            null,
            null,
        )?.use { if (it.moveToFirst()) it.getString(0) to it.getInt(1) else null } ?: return@withContext
        val (location, subId) = row
        if (location.isNullOrBlank()) return@withContext
        val name = "download-${ContentUris.parseId(notification)}.pdu"
        MmsFileProvider.file(context, name).delete()
        val result = PendingIntent.getBroadcast(
            context,
            ContentUris.parseId(notification).toInt(),
            Intent(MmsStatusReceiver.ACTION_DOWNLOADED, notification, context, MmsStatusReceiver::class.java)
                .putExtra(MmsStatusReceiver.EXTRA_FILE, name)
                .putExtra(MmsStatusReceiver.EXTRA_SUBSCRIPTION, subId),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            context.smsManager(subId).downloadMultimediaMessage(
                context,
                location,
                MmsFileProvider.uriOf(context, name),
                null,
                result,
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not start the download", e)
        }
    }

    /**
     * Tells the carrier's MMS centre what became of a message it announced: retrieved, or deferred
     * when automatic download is off. Without this, some carriers announce the same message again.
     */
    suspend fun respond(pdu: GenericPdu, subscriptionId: Int) = withContext(Dispatchers.IO) {
        val name = "respond-${System.nanoTime()}.pdu"
        val bytes = runCatching { PduComposer(pdu).make() }.getOrNull() ?: return@withContext
        MmsFileProvider.file(context, name).writeBytes(bytes)
        val result = PendingIntent.getBroadcast(
            context,
            name.hashCode(),
            Intent(MmsStatusReceiver.ACTION_RESPONDED, null, context, MmsStatusReceiver::class.java)
                .putExtra(MmsStatusReceiver.EXTRA_FILE, name),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            context.smsManager(subscriptionId)
                .sendMultimediaMessage(context, MmsFileProvider.uriOf(context, name), null, null, result)
        }.onFailure { Log.w(TAG, "Could not answer the MMS centre", it) }
    }

    private fun transmit(stored: Uri, request: SendReq, subId: Int) {
        val name = "send-${ContentUris.parseId(stored)}.pdu"
        try {
            val bytes = PduComposer(request) { uri -> resolver.openInputStream(uri.toUri()) }.make()
            MmsFileProvider.file(context, name).writeBytes(bytes)
            val result = PendingIntent.getBroadcast(
                context,
                ContentUris.parseId(stored).toInt(),
                Intent(MmsStatusReceiver.ACTION_SENT, stored, context, MmsStatusReceiver::class.java)
                    .putExtra(MmsStatusReceiver.EXTRA_FILE, name),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            context.smsManager(
                subId,
            ).sendMultimediaMessage(context, MmsFileProvider.uriOf(context, name), null, null, result)
        } catch (e: Exception) {
            Log.w(TAG, "Could not send the picture message", e)
            MmsFileProvider.file(context, name).delete()
            markFailed(context, stored)
        }
    }

    /**
     * The message's parts: each attachment (photos shrunk to the carrier's limits, sharing what room
     * the text leaves), then the text, then the SMIL layout that some phones need to show them.
     */
    private fun buildParts(text: String, attachments: List<Uri>, limits: MmsLimits): List<PduPart> {
        val parts = ArrayList<PduPart>()
        val textBytes = text.toByteArray(Charsets.UTF_8)
        val others = attachments.filterNot {
            isImage(it)
        }.mapIndexed { index, uri -> fileAttachment(uri, index, limits) }
        val othersSize = others.sumOf { it.data?.size ?: 0 }
        val images = attachments.filter(::isImage)
        val room = limits.maxMessageBytes - textBytes.size - othersSize - SMIL_ALLOWANCE
        images.forEachIndexed { index, uri ->
            val budget = (room / images.size).coerceAtLeast(MIN_IMAGE_BYTES)
            val data = runCatching {
                ImageShrinker.shrink(resolver, uri, limits.maxImageWidth, limits.maxImageHeight, budget)
            }.getOrNull() ?: throw MessageNotSent(MessageNotSent.Reason.AttachmentUnreadable)
            parts += PduPart(contentType = MmsContentType.IMAGE_JPEG, data = data, name = "image$index.jpg").apply {
                contentLocation = "image$index.jpg"
                contentId = "image$index"
            }
        }
        parts += others
        if (text.isNotEmpty()) {
            parts +=
                PduPart(
                    contentType = MmsContentType.TEXT_PLAIN,
                    data = textBytes,
                    charset = CharacterSets.UTF_8,
                ).apply {
                    contentLocation = "text0.txt"
                    contentId = "text0"
                }
        }
        parts.add(0, smil(parts))
        return parts
    }

    /** A file as a part, read whole: refused before reading when the file is bigger than the carrier takes. */
    private fun fileAttachment(uri: Uri, index: Int, limits: MmsLimits): PduPart {
        val type = typeOf(uri) ?: "application/octet-stream"
        val (shownName, size) = resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )
            ?.use { if (it.moveToFirst()) it.getString(0) to (if (it.isNull(1)) null else it.getLong(1)) else null }
            ?: (null to null)
        if (size != null && size > limits.maxMessageBytes) throw MessageNotSent(MessageNotSent.Reason.TooLarge)
        val name = shownName?.filter { it.isLetterOrDigit() || it in ".-_" }?.takeIf { it.isNotEmpty() } ?: "file$index"
        val data = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            ?: throw MessageNotSent(MessageNotSent.Reason.AttachmentUnreadable)
        if (data.size > limits.maxMessageBytes) throw MessageNotSent(MessageNotSent.Reason.TooLarge)
        return PduPart(contentType = type, data = data, name = name).apply {
            contentLocation = name
            contentId = "file$index"
        }
    }

    private fun isImage(uri: Uri): Boolean {
        val type = typeOf(uri).orEmpty()
        // Animated GIFs would lose their animation as JPEG; they go as files.
        return type.startsWith("image/") && type != "image/gif"
    }

    /** A file's type: from its provider, or from its extension for Parlo's own kept copies. */
    private fun typeOf(uri: Uri): String? = resolver.getType(uri)
        ?: MimeTypeMap.getFileExtensionFromUrl(uri.toString()).takeIf { it.isNotEmpty() }
            ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase()) }

    /** A one-page SMIL layout listing every part in order. */
    private fun smil(parts: List<PduPart>): PduPart {
        val body = parts.joinToString("") { part ->
            val src = part.contentLocation.orEmpty()
            when {
                part.contentType.startsWith("image/") -> "<img src=\"$src\" region=\"Image\"/>"
                part.contentType.startsWith("video/") -> "<video src=\"$src\" region=\"Image\"/>"
                part.contentType.startsWith("audio/") -> "<audio src=\"$src\"/>"
                part.contentType == MmsContentType.TEXT_PLAIN -> "<text src=\"$src\" region=\"Text\"/>"
                else -> "<ref src=\"$src\"/>"
            }
        }
        val smil = "<smil><head><layout><root-layout/>" +
            "<region id=\"Image\" fit=\"meet\" top=\"0\" left=\"0\" height=\"80%\" width=\"100%\"/>" +
            "<region id=\"Text\" top=\"80%\" left=\"0\" height=\"20%\" width=\"100%\"/>" +
            "</layout></head><body><par dur=\"5000ms\">$body</par></body></smil>"
        return PduPart(
            contentType = MmsContentType.APP_SMIL,
            data = smil.toByteArray(Charsets.UTF_8),
            name = "smil.xml",
        ).apply {
            contentLocation = "smil.xml"
            contentId = "smil"
        }
    }

    /** Phone numbers go as digits with an optional +; anything else (an email address) as written. */
    private fun wireAddress(address: String): String {
        val digits = address.filter { it.isDigit() || it == '+' }
        return if (address.any { it.isLetter() } || digits.isEmpty()) address else digits
    }

    companion object {
        private const val TAG = "MmsSender"
        private const val MILLIS_PER_SECOND = 1000L
        private const val EXPIRY_SECONDS = 7 * 24 * 60 * 60L
        private const val SMIL_ALLOWANCE = 2 * 1024
        private const val MIN_IMAGE_BYTES = 24 * 1024

        internal fun markFailed(context: Context, message: Uri) {
            runCatching {
                context.contentResolver.update(
                    message,
                    ContentValues().apply { put(BaseMmsColumns.MESSAGE_BOX, BaseMmsColumns.MESSAGE_BOX_FAILED) },
                    null,
                    null,
                )
            }.onFailure { Log.w(TAG, "Could not mark the message as failed", it) }
        }

        /** Whether an announcement is new: the same one can arrive twice. */
        internal fun isNewAnnouncement(context: Context, notification: NotificationInd): Boolean {
            val location = notification.contentLocation ?: return true
            return context.contentResolver.query(
                Mms.CONTENT_URI,
                arrayOf(Mms._ID),
                "${BaseMmsColumns.CONTENT_LOCATION} = ?",
                arrayOf(location),
                null,
            )?.use { it.count == 0 } ?: true
        }
    }
}
