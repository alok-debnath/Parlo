package io.github.alokdebnath.parlo.core.messaging.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import java.io.Reader
import java.io.Writer

/**
 * Parlo's JSON backup, written and read one message at a time.
 *
 * ```
 * {
 *   "format": "parlo-messages", "version": 1, "exported": <millis>, "count": <messages, optional>,
 *   "messages": [
 *     { "kind": "sms", "address", "body", "date" (ms), "date_sent" (ms), "type", "read", "seen", "status",
 *       "sub_id", "service_center", "subject", "locked" },
 *     { "kind": "mms", "date" (ms), "date_sent" (ms), "msg_box", "read", "seen", "sub", "sub_cs", "m_type",
 *       "m_id", "tr_id", "ct_t", "sub_id",
 *       "addresses": [ { "address", "type", "charset" } ],
 *       "parts": [ { "seq", "ct", "name", "cl", "cid", "chset", "text", "data" (base64, binary parts) } ] }
 *   ]
 * }
 * ```
 * Fields without a value are left out; readers ignore fields they do not know. `read`, `seen` and `locked`
 * are 0 or 1.
 */
internal object BackupJson {
    const val FORMAT = "parlo-messages"
    const val VERSION = 1

    class Writer(output: java.io.Writer, exported: Long, count: Int) {
        private val json = JsonWriter(output)

        init {
            json.beginObject()
            json.name("format").value(FORMAT)
            json.name("version").value(VERSION.toLong())
            json.name("exported").value(exported)
            json.name("count").value(count.toLong())
            json.name("messages").beginArray()
        }

        fun write(sms: SmsRecord) = with(json) {
            beginObject()
            name("kind").value("sms")
            name("address").value(sms.address)
            name("body").value(sms.body)
            name("date").value(sms.date)
            name("date_sent").value(sms.dateSent)
            name("type").value(sms.type.toLong())
            flag("read", sms.read)
            flag("seen", sms.seen)
            name("status").value(sms.status.toLong())
            int("sub_id", sms.subId)
            string("service_center", sms.serviceCenter)
            string("subject", sms.subject)
            flag("locked", sms.locked)
            endObject()
        }

        fun write(mms: MmsRecord) = with(json) {
            beginObject()
            name("kind").value("mms")
            name("date").value(mms.date)
            name("date_sent").value(mms.dateSent)
            name("msg_box").value(mms.msgBox.toLong())
            flag("read", mms.read)
            flag("seen", mms.seen)
            string("sub", mms.subject)
            int("sub_cs", mms.subjectCharset)
            int("m_type", mms.messageType)
            string("m_id", mms.messageId)
            string("tr_id", mms.transactionId)
            string("ct_t", mms.contentType)
            int("sub_id", mms.subId)
            name("addresses").beginArray()
            for (a in mms.addresses) {
                beginObject()
                name("address").value(a.address)
                name("type").value(a.type.toLong())
                int("charset", a.charset)
                endObject()
            }
            endArray()
            name("parts").beginArray()
            for (p in mms.parts) {
                beginObject()
                name("seq").value(p.seq.toLong())
                name("ct").value(p.contentType)
                string("name", p.name)
                string("cl", p.contentLocation)
                string("cid", p.contentId)
                int("chset", p.charset)
                string("text", p.text)
                string("data", p.dataBase64)
                endObject()
            }
            endArray()
            endObject()
        }

        fun finish() {
            json.endArray()
            json.endObject()
            json.flush()
        }

        private fun JsonWriter.flag(name: String, value: Boolean) = name(name).value(if (value) 1L else 0L)

        private fun JsonWriter.int(name: String, value: Int?) {
            if (value != null) name(name).value(value.toLong())
        }

        private fun JsonWriter.string(name: String, value: String?) {
            if (value != null) name(name).value(value)
        }
    }

    /**
     * Reads [input], calling [onCount] if the header says how many messages follow, [onSms] and [onMms] for
     * each message as soon as it is parsed, and [onBad] for one that is not usable. Returns normally at the end.
     * Throws [UnsupportedBackupException] for another format or a newer version.
     */
    fun read(
        input: Reader,
        onCount: (Int) -> Unit,
        onSms: (SmsRecord) -> Unit,
        onMms: (MmsRecord) -> Unit,
        onBad: () -> Unit,
    ) {
        JsonReader(input).use { json ->
            var format: String? = null
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "format" -> format = json.nextString()

                    "version" -> {
                        if (format != FORMAT) throw UnsupportedBackupException("Not a Parlo message backup")
                        val version = json.nextInt()
                        if (version > VERSION) throw UnsupportedBackupException("Backup version $version is newer")
                    }

                    "count" -> onCount(json.nextInt())

                    "messages" -> {
                        if (format != FORMAT) throw UnsupportedBackupException("Not a Parlo message backup")
                        json.beginArray()
                        while (json.hasNext()) readMessage(json, onSms, onMms, onBad)
                        json.endArray()
                    }

                    else -> json.skipValue()
                }
            }
            json.endObject()
        }
    }

    private fun readMessage(
        json: JsonReader,
        onSms: (SmsRecord) -> Unit,
        onMms: (MmsRecord) -> Unit,
        onBad: () -> Unit,
    ) {
        val f = Fields()
        var addresses = emptyList<AddrRecord>()
        var parts = emptyList<PartRecord>()
        json.beginObject()
        while (json.hasNext()) {
            when (val name = json.nextName()) {
                "addresses" -> addresses = json.list { addr(it) }
                "parts" -> parts = json.list { part(it) }
                else -> f.read(name, json)
            }
        }
        json.endObject()
        val date = f.longs["date"]
        when {
            date == null -> onBad()
            f.strings["kind"] == "sms" -> onSms(f.toSms(date))
            f.strings["kind"] == "mms" -> onMms(f.toMms(date, addresses, parts))
            else -> onBad()
        }
    }

    /** Scalar fields of one JSON object, by name. */
    private class Fields {
        val strings = HashMap<String, String>()
        val longs = HashMap<String, Long>()

        fun read(name: String, json: JsonReader) {
            when (json.peek()) {
                JsonToken.STRING -> strings[name] = json.nextString()
                JsonToken.NUMBER -> longs[name] = json.nextLong()
                JsonToken.BOOLEAN -> longs[name] = if (json.nextBoolean()) 1L else 0L
                else -> json.skipValue()
            }
        }

        fun int(name: String) = longs[name]?.toInt()

        fun flag(name: String, default: Boolean) = longs[name]?.let { it != 0L } ?: default

        fun toSms(date: Long) = SmsRecord(
            address = strings["address"].orEmpty(),
            body = strings["body"].orEmpty(),
            date = date,
            dateSent = longs["date_sent"] ?: 0L,
            type = int("type") ?: BackupLogic.SMS_TYPE_INBOX,
            read = flag("read", true),
            seen = flag("seen", true),
            status = int("status") ?: -1,
            subId = int("sub_id"),
            serviceCenter = strings["service_center"],
            subject = strings["subject"],
            locked = flag("locked", false),
        )

        fun toMms(date: Long, addresses: List<AddrRecord>, parts: List<PartRecord>) = MmsRecord(
            date = date,
            dateSent = longs["date_sent"] ?: 0L,
            msgBox = int("msg_box") ?: BackupLogic.BOX_INBOX,
            read = flag("read", true),
            seen = flag("seen", true),
            subject = strings["sub"],
            subjectCharset = int("sub_cs"),
            messageType = int("m_type"),
            messageId = strings["m_id"],
            transactionId = strings["tr_id"],
            contentType = strings["ct_t"],
            subId = int("sub_id"),
            addresses = addresses,
            parts = parts,
        )
    }

    private fun addr(json: JsonReader): AddrRecord? {
        val f = Fields()
        json.beginObject()
        while (json.hasNext()) f.read(json.nextName(), json)
        json.endObject()
        return f.strings["address"]?.let { AddrRecord(it, f.int("type") ?: BackupLogic.ADDR_TO, f.int("charset")) }
    }

    private fun part(json: JsonReader): PartRecord? {
        val f = Fields()
        json.beginObject()
        while (json.hasNext()) f.read(json.nextName(), json)
        json.endObject()
        val type = f.strings["ct"] ?: return null
        return PartRecord(
            seq = f.int("seq") ?: 0,
            contentType = type,
            name = f.strings["name"],
            contentLocation = f.strings["cl"],
            contentId = f.strings["cid"],
            charset = f.int("chset"),
            text = f.strings["text"],
            dataBase64 = f.strings["data"],
        )
    }

    private fun <T : Any> JsonReader.list(item: (JsonReader) -> T?): List<T> {
        val out = ArrayList<T>()
        beginArray()
        while (hasNext()) item(this)?.let(out::add)
        endArray()
        return out
    }
}
