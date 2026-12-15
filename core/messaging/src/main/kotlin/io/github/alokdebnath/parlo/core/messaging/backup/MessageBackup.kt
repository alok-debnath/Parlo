package io.github.alokdebnath.parlo.core.messaging.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import android.util.Log
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.messaging.MessagingSims
import io.github.alokdebnath.parlo.core.messaging.SmsRole
import java.io.BufferedInputStream
import java.io.IOException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Saves every text and picture message to a file and puts them back. The file is Parlo's JSON backup
 * ([BackupJson] documents it); "SMS Backup & Restore" XML files can be restored too. Messages are streamed,
 * so a big backup does not need big memory (one message, with its pictures, is held at a time). A part over
 * 10 MB is not exported (the message is written without it and counted as failed) and a message holding one
 * is not restored (counted as failed): the JSON and XML readers hand over a part as one string.
 */
@Singleton
class MessageBackup @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver get() = context.contentResolver

    /**
     * Writes every SMS and MMS to [target] (a SAF document Uri) as Parlo's JSON backup. [onProgress] gets how
     * many messages are written and how many there are. MMS download notices are left out: they hold no content.
     */
    suspend fun export(target: Uri, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): BackupResult =
        withContext(Dispatchers.IO) {
            val job = currentCoroutineContext()
            var sms = 0
            var mms = 0
            var failed = 0
            val smsCount = count(Sms.CONTENT_URI, null)
            val mmsCount = count(Mms.CONTENT_URI, EXPORTABLE_MMS)
            val total = smsCount + mmsCount
            val output = resolver.openOutputStream(target, "wt") ?: throw IOException("Cannot write $target")
            // A backup cut short (cancelled, or failed) would look like a whole one: it is deleted instead.
            var complete = false
            try {
                output.bufferedWriter(Charsets.UTF_8).use { writer ->
                    val json = BackupJson.Writer(writer, System.currentTimeMillis(), total)
                    fun tick() = everyFew(sms + mms + failed) { onProgress(sms + mms + failed, total) }
                    resolver.query(Sms.CONTENT_URI, SMS_COLUMNS, null, null, "${Sms._ID} ASC")?.use { c ->
                        while (c.moveToNext()) {
                            job.ensureActive()
                            runGuarded({ failed++ }) {
                                json.write(c.toSmsRecord())
                                sms++
                            }
                            tick()
                        }
                    }
                    resolver.query(Mms.CONTENT_URI, MMS_COLUMNS, EXPORTABLE_MMS, null, "${Mms._ID} ASC")?.use { c ->
                        while (c.moveToNext()) {
                            job.ensureActive()
                            runGuarded({ failed++ }) {
                                val (record, brokenParts) = readMms(c)
                                json.write(record)
                                failed += brokenParts
                                mms++
                            }
                            tick()
                        }
                    }
                    json.finish()
                }
                complete = true
            } finally {
                if (!complete) {
                    withContext(NonCancellable) {
                        runCatching { DocumentsContract.deleteDocument(resolver, target) }
                    }
                }
            }
            onProgress(sms + mms + failed, total)
            BackupResult(sms, mms, skipped = 0, failed = failed)
        }

    /**
     * Reads a Parlo JSON backup or an "SMS Backup & Restore" XML file from [source] and adds the messages that
     * aren't already on the phone. A message is already there when the sender, time, text and direction of an SMS,
     * or the time, box and message id of an MMS, match. [onProgress] gets the messages handled so far and how many
     * there are, when the file says (the total is null otherwise).
     *
     * @throws NotDefaultSmsAppException when Parlo is not the default SMS app (nothing is read or changed).
     * @throws UnsupportedBackupException when the file is not a backup Parlo understands.
     */
    suspend fun import(source: Uri, onProgress: (done: Int, total: Int?) -> Unit = { _, _ -> }): BackupResult =
        withContext(Dispatchers.IO) {
            if (!SmsRole.isHeld(context)) throw NotDefaultSmsAppException()
            val importer = Importer(currentCoroutineContext(), onProgress)
            val input = resolver.openInputStream(source) ?: throw IOException("Cannot read $source")
            BufferedInputStream(input).use { stream ->
                stream.mark(HEAD_BYTES)
                val head = ByteArray(HEAD_BYTES)
                val length = stream.read(head).coerceAtLeast(0)
                stream.reset()
                stream.skip(BackupLogic.bomLength(head, length).toLong())
                when (BackupLogic.detect(head, length)) {
                    BackupLogic.Format.Json -> BackupJson.read(
                        stream.reader(Charsets.UTF_8),
                        importer::total,
                        importer::sms,
                        importer::mms,
                        importer::bad,
                    )

                    BackupLogic.Format.Xml -> BackupXml.read(
                        stream,
                        importer::total,
                        importer::sms,
                        importer::mms,
                        importer::bad,
                    )

                    BackupLogic.Format.Unknown -> throw UnsupportedBackupException("Not a message backup")
                }
            }
            importer.finish()
        }

    // ---- Export ----

    private fun count(uri: Uri, selection: String?): Int =
        resolver.query(uri, arrayOf(Sms._ID), selection, null, null)?.use { it.count } ?: 0

    private fun Cursor.toSmsRecord() = SmsRecord(
        address = str(Sms.ADDRESS).orEmpty(),
        body = str(Sms.BODY).orEmpty(),
        date = long(Sms.DATE),
        dateSent = long(Sms.DATE_SENT),
        type = int(Sms.TYPE),
        read = int(Sms.READ) != 0,
        seen = int(Sms.SEEN) != 0,
        status = int(Sms.STATUS),
        subId = int(Sms.SUBSCRIPTION_ID).takeIf { it >= 0 },
        serviceCenter = str(Sms.SERVICE_CENTER),
        subject = str(Sms.SUBJECT),
        locked = int(Sms.LOCKED) != 0,
    )

    /** The message at the cursor with its addresses and parts, and how many parts could not be read. */
    private fun readMms(c: Cursor): Pair<MmsRecord, Int> {
        val id = c.long(Mms._ID)
        val addresses = resolver.query(
            "content://mms/$id/addr".toUri(),
            arrayOf(Mms.Addr.ADDRESS, Mms.Addr.TYPE, Mms.Addr.CHARSET),
            null,
            null,
            null,
        )?.use { a ->
            buildList {
                while (a.moveToNext()) {
                    val address = a.getString(0) ?: continue
                    add(AddrRecord(address, a.getInt(1), a.getInt(2).takeIf { it > 0 }))
                }
            }
        }.orEmpty()
        var broken = 0
        val partSelection = "${Mms.Part.MSG_ID} = ?"
        val parts = resolver.query(PART_URI, PART_COLUMNS, partSelection, arrayOf("$id"), "${Mms.Part.SEQ} ASC")
            ?.use { p ->
                buildList {
                    while (p.moveToNext()) {
                        val partId = p.getLong(0)
                        val text = p.getString(6)
                        var data: String? = null
                        if (text == null) {
                            data = readPartData(partId)
                            if (data == null) broken++
                        }
                        add(
                            PartRecord(
                                seq = p.getInt(1),
                                contentType = p.getString(2).orEmpty(),
                                name = p.getString(3),
                                contentLocation = p.getString(4),
                                contentId = p.getString(5),
                                charset = p.getInt(7).takeIf { it > 0 },
                                text = text,
                                dataBase64 = data,
                            ),
                        )
                    }
                }
            }.orEmpty()
        val record = MmsRecord(
            date = c.long(Mms.DATE) * 1000,
            dateSent = c.long(Mms.DATE_SENT) * 1000,
            msgBox = c.int(Mms.MESSAGE_BOX),
            read = c.int(Mms.READ) != 0,
            seen = c.int(Mms.SEEN) != 0,
            subject = c.str(Mms.SUBJECT),
            subjectCharset = c.int(Mms.SUBJECT_CHARSET).takeIf { it > 0 },
            messageType = c.int(Mms.MESSAGE_TYPE).takeIf { it > 0 },
            messageId = c.str(Mms.MESSAGE_ID),
            transactionId = c.str(Mms.TRANSACTION_ID),
            contentType = c.str(Mms.CONTENT_TYPE),
            subId = c.int(Mms.SUBSCRIPTION_ID).takeIf { it >= 0 },
            addresses = addresses,
            parts = parts,
        )
        return record to broken
    }

    /** The part as Base64, or null when it is unreadable or over [BackupLogic.MAX_PART_BYTES]. */
    private fun readPartData(partId: Long): String? = try {
        resolver.openInputStream(ContentUris.withAppendedId(PART_URI, partId))?.use { input ->
            val bytes = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER_BYTES)
            var tooBig = false
            while (!tooBig) {
                val n = input.read(buffer)
                if (n < 0) break
                bytes.write(buffer, 0, n)
                tooBig = bytes.size() > BackupLogic.MAX_PART_BYTES
            }
            if (tooBig) null else Base64.getEncoder().encodeToString(bytes.toByteArray())
        }
    } catch (e: IOException) {
        Log.w(TAG, "Part $partId unreadable", e)
        null
    }

    // ---- Import ----

    /** Adds messages to the provider as the readers hand them over, and counts what happened. */
    private inner class Importer(
        private val job: CoroutineContext,
        private val onProgress: (done: Int, total: Int?) -> Unit,
    ) {
        private var sms = 0
        private var mms = 0
        private var skipped = 0
        private var failed = 0
        private var total: Int? = null
        private val activeSubs by lazy { MessagingSims(context).active().map { it.subscriptionId }.toSet() }
        private val ownKeys by lazy { MessagingSims(context).ownNumbers().map(BackupLogic::addressKey).toSet() }

        fun total(count: Int) {
            total = count
        }

        fun bad() {
            failed++
            tick()
        }

        fun finish(): BackupResult {
            onProgress(sms + mms + skipped + failed, total)
            return BackupResult(sms, mms, skipped, failed)
        }

        fun sms(record: SmsRecord) {
            job.ensureActive()
            runGuarded({ failed++ }) {
                val key = BackupLogic.smsKey(record)
                if (key in existing) {
                    skipped++
                } else if (insertSms(record)) {
                    existing.add(key)
                    sms++
                } else {
                    failed++
                }
            }
            tick()
        }

        fun mms(record: MmsRecord) {
            job.ensureActive()
            runGuarded({ failed++ }) {
                val key = BackupLogic.mmsKey(record)
                when {
                    record.messageType == BackupLogic.MESSAGE_TYPE_NOTIFICATION_IND -> skipped++

                    key in existing -> skipped++

                    insertMms(record) -> {
                        existing.add(key)
                        mms++
                    }

                    else -> failed++
                }
            }
            tick()
        }

        private fun tick() = everyFew(sms + mms + skipped + failed) { onProgress(sms + mms + skipped + failed, total) }

        /** Every SMS and MMS already on the phone, read once up front. */
        private val existing = BackupLogic.DedupeIndex().also { index ->
            resolver.query(Sms.CONTENT_URI, arrayOf(Sms.ADDRESS, Sms.DATE, Sms.TYPE, Sms.BODY), null, null, null)
                ?.use { c ->
                    while (c.moveToNext()) {
                        index.add(
                            BackupLogic.smsKey(
                                c.getString(0).orEmpty(),
                                c.getLong(1),
                                c.getInt(2),
                                c.getString(3).orEmpty(),
                            ),
                        )
                    }
                }
            val columns = arrayOf(Mms.DATE, Mms.MESSAGE_BOX, Mms.MESSAGE_ID)
            resolver.query(Mms.CONTENT_URI, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) index.add(BackupLogic.mmsKey(c.getLong(0), c.getInt(1), c.getString(2)))
            }
        }

        private fun insertSms(r: SmsRecord): Boolean {
            if (r.address.isBlank()) return false
            val values = ContentValues().apply {
                put(Sms.ADDRESS, r.address)
                put(Sms.BODY, r.body)
                put(Sms.DATE, r.date)
                put(Sms.DATE_SENT, r.dateSent)
                // Only finished messages come back: anything else (a draft, one mid-send) is restored as failed.
                put(Sms.TYPE, if (r.type in RESTORABLE_TYPES) r.type else Sms.MESSAGE_TYPE_FAILED)
                put(Sms.READ, if (r.read) 1 else 0)
                put(Sms.SEEN, if (r.seen) 1 else 0)
                put(Sms.STATUS, r.status)
                put(Sms.LOCKED, if (r.locked) 1 else 0)
                r.serviceCenter?.let { put(Sms.SERVICE_CENTER, it) }
                r.subject?.let { put(Sms.SUBJECT, it) }
                knownSub(r.subId)?.let { put(Sms.SUBSCRIPTION_ID, it) }
                put(Sms.THREAD_ID, Threads.getOrCreateThreadId(context, r.address))
            }
            return resolver.insert(Sms.CONTENT_URI, values) != null
        }

        private fun insertMms(r: MmsRecord): Boolean {
            val recipients = BackupLogic.threadAddresses(r.msgBox, r.addresses) {
                BackupLogic.addressKey(it) in ownKeys
            }
            if (recipients.isEmpty()) return false
            check(r.parts.none { (it.dataBase64?.length ?: 0) > BackupLogic.MAX_PART_BASE64 }) { "Part too large" }
            val incoming = r.msgBox == BackupLogic.BOX_INBOX
            val values = ContentValues().apply {
                put(Mms.THREAD_ID, Threads.getOrCreateThreadId(context, recipients.toSet()))
                put(Mms.DATE, r.date / 1000)
                put(Mms.DATE_SENT, r.dateSent / 1000)
                put(Mms.MESSAGE_BOX, r.msgBox)
                put(Mms.READ, if (r.read) 1 else 0)
                put(Mms.SEEN, if (r.seen) 1 else 0)
                put(
                    Mms.MESSAGE_TYPE,
                    r.messageType
                        ?: if (incoming) BackupLogic.MESSAGE_TYPE_RETRIEVE_CONF else BackupLogic.MESSAGE_TYPE_SEND_REQ,
                )
                put(Mms.CONTENT_TYPE, r.contentType ?: MULTIPART)
                val textOnly = r.parts.all { it.contentType == "text/plain" || it.contentType == "application/smil" }
                put(Mms.TEXT_ONLY, if (textOnly) 1 else 0)
                r.subject?.let { put(Mms.SUBJECT, it) }
                r.subjectCharset?.let { put(Mms.SUBJECT_CHARSET, it) }
                r.messageId?.let { put(Mms.MESSAGE_ID, it) }
                r.transactionId?.let { put(Mms.TRANSACTION_ID, it) }
                knownSub(r.subId)?.let { put(Mms.SUBSCRIPTION_ID, it) }
            }
            val uri = resolver.insert(Mms.CONTENT_URI, values) ?: return false
            return try {
                val id = ContentUris.parseId(uri)
                insertAddresses(id, r)
                r.parts.forEach { insertPart(id, it) }
                true
            } catch (e: Exception) {
                // Never leave a message without its parts behind.
                resolver.delete(uri, null, null)
                throw e
            }
        }

        private fun insertAddresses(id: Long, r: MmsRecord) {
            val addrUri = "content://mms/$id/addr".toUri()
            val all = if (r.msgBox != BackupLogic.BOX_INBOX && r.addresses.none { it.type == BackupLogic.ADDR_FROM }) {
                r.addresses + AddrRecord(BackupLogic.ADDRESS_TOKEN, BackupLogic.ADDR_FROM, null)
            } else {
                r.addresses
            }
            for (a in all) {
                val values = ContentValues().apply {
                    put(Mms.Addr.MSG_ID, id)
                    put(Mms.Addr.ADDRESS, a.address)
                    put(Mms.Addr.TYPE, a.type)
                    put(Mms.Addr.CHARSET, a.charset ?: UTF_8_MIB)
                }
                resolver.insert(addrUri, values) ?: throw IOException("Address not stored")
            }
        }

        private fun insertPart(id: Long, p: PartRecord) {
            val values = ContentValues().apply {
                put(Mms.Part.MSG_ID, id)
                put(Mms.Part.SEQ, p.seq)
                put(Mms.Part.CONTENT_TYPE, p.contentType)
                p.name?.let {
                    put(Mms.Part.NAME, it)
                    put(Mms.Part.FILENAME, it)
                }
                p.contentLocation?.let { put(Mms.Part.CONTENT_LOCATION, it) }
                p.contentId?.let { put(Mms.Part.CONTENT_ID, it) }
                p.charset?.let { put(Mms.Part.CHARSET, it) }
                p.text?.let { put(Mms.Part.TEXT, it) }
            }
            val uri = resolver.insert("content://mms/$id/part".toUri(), values) ?: throw IOException("Part not stored")
            val data = p.dataBase64 ?: return
            val output = resolver.openOutputStream(uri) ?: throw IOException("Cannot write $uri")
            output.use { Base64.getMimeDecoder().wrap(AsciiInputStream(data)).copyTo(it) }
        }

        /** A subscription id means nothing on another phone; keep it only when it is one of this phone's SIMs. */
        private fun knownSub(subId: Int?): Int? = subId?.takeIf { it in activeSubs }
    }

    private companion object {
        private val RESTORABLE_TYPES = setOf(Sms.MESSAGE_TYPE_INBOX, Sms.MESSAGE_TYPE_SENT, Sms.MESSAGE_TYPE_FAILED)
        const val TAG = "MessageBackup"
        const val HEAD_BYTES = 256
        const val BUFFER_BYTES = 64 * 1024
        const val PROGRESS_STEP = 25
        const val MULTIPART = "application/vnd.wap.multipart.related"
        const val UTF_8_MIB = 106
        val PART_URI: Uri = "content://mms/part".toUri()
        val EXPORTABLE_MMS =
            "${Mms.MESSAGE_TYPE} IS NULL OR ${Mms.MESSAGE_TYPE} != ${BackupLogic.MESSAGE_TYPE_NOTIFICATION_IND}"

        val SMS_COLUMNS = arrayOf(
            Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.DATE_SENT, Sms.TYPE, Sms.READ, Sms.SEEN, Sms.STATUS,
            Sms.SUBSCRIPTION_ID, Sms.SERVICE_CENTER, Sms.SUBJECT, Sms.LOCKED,
        )
        val MMS_COLUMNS = arrayOf(
            Mms._ID, Mms.DATE, Mms.DATE_SENT, Mms.MESSAGE_BOX, Mms.READ, Mms.SEEN, Mms.SUBJECT, Mms.SUBJECT_CHARSET,
            Mms.MESSAGE_TYPE, Mms.MESSAGE_ID, Mms.TRANSACTION_ID, Mms.CONTENT_TYPE, Mms.SUBSCRIPTION_ID,
        )
        val PART_COLUMNS = arrayOf(
            Mms.Part._ID,
            Mms.Part.SEQ,
            Mms.Part.CONTENT_TYPE,
            Mms.Part.NAME,
            Mms.Part.CONTENT_LOCATION,
            Mms.Part.CONTENT_ID,
            Mms.Part.TEXT,
            Mms.Part.CHARSET,
        )

        fun Cursor.str(column: String): String? = getString(getColumnIndexOrThrow(column))
        fun Cursor.int(column: String): Int = getInt(getColumnIndexOrThrow(column))
        fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))

        /** Runs [block]; any failure but cancellation is counted through [onFail] and the run carries on. */
        inline fun runGuarded(onFail: () -> Unit, block: () -> Unit) {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Message skipped", e)
                onFail()
            }
        }

        /** Reports every few messages, not every one, so a big backup does not flood the UI. */
        inline fun everyFew(done: Int, report: () -> Unit) {
            if (done % PROGRESS_STEP == 0) report()
        }
    }
}
