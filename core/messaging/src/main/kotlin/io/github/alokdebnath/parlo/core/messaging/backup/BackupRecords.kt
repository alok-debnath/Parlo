package io.github.alokdebnath.parlo.core.messaging.backup

/** What one backup run did. Counts are messages, not parts. */
data class BackupResult(
    /** Text messages written (export) or added (import). */
    val sms: Int,
    /** Picture messages written (export) or added (import). */
    val mms: Int,
    /** Import only: messages already on the phone, and MMS download notices, which carry nothing to restore. */
    val skipped: Int,
    /** Messages that could not be read, understood or stored. The rest of the run carries on. */
    val failed: Int,
)

/** Import needs Parlo to be the default SMS app: the system ignores other apps' writes to the message store. */
class NotDefaultSmsAppException : IllegalStateException("Parlo must be the default SMS app to restore messages")

/** The file is neither a Parlo backup nor an "SMS Backup & Restore" file, or it is from a newer Parlo. */
class UnsupportedBackupException(message: String) : IllegalArgumentException(message)

/** A text message in a backup. Dates are milliseconds, as the provider stores them for SMS. */
internal data class SmsRecord(
    val address: String,
    val body: String,
    val date: Long,
    val dateSent: Long,
    val type: Int,
    val read: Boolean,
    val seen: Boolean,
    val status: Int,
    val subId: Int?,
    val serviceCenter: String?,
    val subject: String?,
    val locked: Boolean,
)

/** One address of a picture message; [type] is the PDU header number (137 From, 151 To, 130 Cc, 129 Bcc). */
internal data class AddrRecord(val address: String, val type: Int, val charset: Int?)

/** One part of a picture message. Text parts carry [text]; the rest carry [dataBase64]. */
internal data class PartRecord(
    val seq: Int,
    val contentType: String,
    val name: String?,
    val contentLocation: String?,
    val contentId: String?,
    val charset: Int?,
    val text: String?,
    val dataBase64: String?,
)

/** A picture message in a backup. Dates are milliseconds here, although the provider stores seconds. */
internal data class MmsRecord(
    val date: Long,
    val dateSent: Long,
    val msgBox: Int,
    val read: Boolean,
    val seen: Boolean,
    val subject: String?,
    val subjectCharset: Int?,
    val messageType: Int?,
    val messageId: String?,
    val transactionId: String?,
    val contentType: String?,
    val subId: Int?,
    val addresses: List<AddrRecord>,
    val parts: List<PartRecord>,
)
