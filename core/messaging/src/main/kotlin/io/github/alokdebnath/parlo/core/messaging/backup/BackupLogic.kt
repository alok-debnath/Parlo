package io.github.alokdebnath.parlo.core.messaging.backup

/** Pure rules of the backup engine: format detection, XML mapping, de-duplication and thread addresses. */
internal object BackupLogic {
    const val ADDR_BCC = 129
    const val ADDR_CC = 130
    const val ADDR_FROM = 137
    const val ADDR_TO = 151
    const val MESSAGE_TYPE_NOTIFICATION_IND = 130
    const val MESSAGE_TYPE_SEND_REQ = 128
    const val MESSAGE_TYPE_RETRIEVE_CONF = 132
    const val BOX_INBOX = 1
    const val SMS_TYPE_INBOX = 1
    const val ADDRESS_TOKEN = "insert-address-token"

    private const val DIGIT_TAIL = 9
    private const val MILLIS_THRESHOLD = 100_000_000_000L

    enum class Format { Json, Xml, Unknown }

    /** Length of a UTF-8 byte order mark at the start of [head], to skip before parsing. */
    fun bomLength(head: ByteArray, length: Int = head.size): Int =
        if (length >= 3 && head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte()) 3 else 0

    /** Tells a Parlo JSON backup from an "SMS Backup & Restore" XML file by its first meaningful byte. */
    fun detect(head: ByteArray, length: Int = head.size): Format {
        var i = bomLength(head, length)
        while (i < length && head[i].toInt().toChar().isWhitespace()) i++
        if (i >= length) return Format.Unknown
        return when (head[i].toInt().toChar()) {
            '{' -> Format.Json
            '<' -> Format.Xml
            else -> Format.Unknown
        }
    }

    // ---- XML attribute mapping ("SMS Backup & Restore") ----

    /** `sms` element attributes to a record, or null when it lacks a date. */
    fun smsFromXml(attrs: Map<String, String>): SmsRecord? {
        val date = attrs.long("date") ?: return null
        val read = attrs.int("read") ?: 1
        return SmsRecord(
            address = attrs.text("address").orEmpty(),
            body = attrs.text("body", nullLiteral = false).orEmpty(),
            date = toMillis(date),
            dateSent = attrs.long("date_sent")?.let(::toMillis) ?: 0L,
            type = attrs.int("type") ?: SMS_TYPE_INBOX,
            read = read != 0,
            seen = (attrs.int("seen") ?: read) != 0,
            status = attrs.int("status") ?: -1,
            subId = attrs.int("sub_id")?.takeIf { it >= 0 },
            serviceCenter = attrs.text("service_center"),
            subject = attrs.text("subject"),
            locked = (attrs.int("locked") ?: 0) != 0,
        )
    }

    /** `mms` element attributes plus its `addr` and `part` children to a record, or null when it lacks a date. */
    fun mmsFromXml(attrs: Map<String, String>, addresses: List<AddrRecord>, parts: List<PartRecord>): MmsRecord? {
        val date = attrs.long("date") ?: return null
        val box = attrs.int("msg_box") ?: BOX_INBOX
        val read = attrs.int("read") ?: 1
        return MmsRecord(
            date = toMillis(date),
            dateSent = attrs.long("date_sent")?.let(::toMillis) ?: 0L,
            msgBox = box,
            read = read != 0,
            seen = (attrs.int("seen") ?: read) != 0,
            subject = attrs.text("sub"),
            subjectCharset = attrs.int("sub_cs"),
            messageType = attrs.int("m_type"),
            messageId = attrs.text("m_id"),
            transactionId = attrs.text("tr_id"),
            contentType = attrs.text("ct_t"),
            subId = attrs.int("sub_id")?.takeIf { it >= 0 },
            addresses = addresses,
            parts = parts,
        )
    }

    fun addrFromXml(attrs: Map<String, String>): AddrRecord? {
        val address = attrs.text("address") ?: return null
        return AddrRecord(address, attrs.int("type") ?: ADDR_TO, attrs.int("charset"))
    }

    fun partFromXml(attrs: Map<String, String>): PartRecord? {
        val type = attrs.text("ct") ?: return null
        return PartRecord(
            seq = attrs.int("seq") ?: 0,
            contentType = type,
            name = attrs.text("name"),
            contentLocation = attrs.text("cl"),
            contentId = attrs.text("cid"),
            charset = attrs.int("chset"),
            text = attrs.text("text", nullLiteral = false),
            dataBase64 = attrs.text("data"),
        )
    }

    /** Some exporters write seconds; anything below year 5138 in seconds is taken as seconds. */
    fun toMillis(date: Long): Long = if (date in 1 until MILLIS_THRESHOLD) date * 1000 else date

    private fun Map<String, String>.text(key: String, nullLiteral: Boolean = true): String? {
        val value = this[key] ?: return null
        return if (nullLiteral && value == "null") null else value
    }

    private fun Map<String, String>.int(key: String) = text(key)?.trim()?.toIntOrNull()

    private fun Map<String, String>.long(key: String) = text(key)?.trim()?.toLongOrNull()

    // ---- De-duplication ----

    /**
     * What makes two numbers or senders the same: the last nine digits of a phone number (so "+91 98765 43210"
     * equals "098765 43210"), or the lower-cased text of a name or email sender.
     */
    fun addressKey(address: String): String {
        val trimmed = address.trim()
        if (trimmed.any { it.isLetter() }) return trimmed.lowercase()
        return trimmed.filter { it.isDigit() }.takeLast(DIGIT_TAIL)
    }

    /** An SMS is identified by sender, time, direction and a hash of its text (so 50k keys stay small). */
    data class SmsKey(val address: String, val date: Long, val type: Int, val bodyHash: Int)

    fun smsKey(address: String, date: Long, type: Int, body: String) =
        SmsKey(addressKey(address), date, type, body.hashCode())

    fun smsKey(sms: SmsRecord) = smsKey(sms.address, sms.date, sms.type, sms.body)

    /** A picture message is identified by its second, box and, when it has one, message id. */
    data class MmsKey(val dateSeconds: Long, val box: Int, val messageId: String?)

    fun mmsKey(mms: MmsRecord) = mmsKey(mms.date / 1000, mms.msgBox, mms.messageId)

    fun mmsKey(dateSeconds: Long, box: Int, messageId: String?) =
        MmsKey(dateSeconds, box, messageId?.takeIf { it.isNotBlank() })

    /**
     * The messages already on the phone, loaded once, plus every message added since, so a file's own
     * duplicates are skipped too. An MMS with a message id matches only the same id; one without matches
     * any message of the same second and box.
     */
    class DedupeIndex {
        private val sms = HashSet<SmsKey>()
        private val mmsIds = HashSet<MmsKey>()
        private val mmsTimes = HashSet<Pair<Long, Int>>()

        fun add(key: SmsKey) {
            sms.add(key)
        }

        fun add(key: MmsKey) {
            mmsTimes.add(key.dateSeconds to key.box)
            if (key.messageId != null) mmsIds.add(key)
        }

        operator fun contains(key: SmsKey) = key in sms

        operator fun contains(key: MmsKey) =
            if (key.messageId == null) (key.dateSeconds to key.box) in mmsTimes else key in mmsIds
    }

    /** Largest part kept in memory as Base64 (about 10 MB of data); bigger parts are not exported or restored. */
    const val MAX_PART_BYTES = 10 * 1024 * 1024
    const val MAX_PART_BASE64 = MAX_PART_BYTES / 3 * 4 + 4

    // ---- Thread addresses ----

    /**
     * The people a picture message's thread is made of, without the user. Received: sender plus the other
     * To/Cc recipients, minus [isOwn] numbers. Sent: the To/Cc recipients. Falls back to the sender, then to
     * the recipients, so a message never ends up without a thread.
     */
    fun threadAddresses(box: Int, addresses: List<AddrRecord>, isOwn: (String) -> Boolean): List<String> {
        fun of(vararg types: Int) = addresses.filter { it.type in types && it.address != ADDRESS_TOKEN }
            .map { it.address }
        val from = of(ADDR_FROM)
        val others = of(ADDR_TO, ADDR_CC)
        val wanted = if (box == BOX_INBOX) from + others.filterNot(isOwn) else others
        return (wanted.ifEmpty { from + others })
            .distinctBy { addressKey(it) }
    }
}

/** Reads a Base64 string as bytes without copying it. */
internal class AsciiInputStream(private val text: String) : java.io.InputStream() {
    private var index = 0

    override fun read(): Int = if (index < text.length) text[index++].code and 0xFF else -1

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (index >= text.length) return -1
        val count = minOf(length, text.length - index)
        for (i in 0 until count) buffer[offset + i] = text[index++].code.toByte()
        return count
    }
}
