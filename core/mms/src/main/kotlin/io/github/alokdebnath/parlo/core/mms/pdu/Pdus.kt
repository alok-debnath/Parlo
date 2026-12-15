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
 * Converted to Kotlin and modified for Parlo. Merges GenericPdu, MultimediaMessagePdu, SendReq,
 * SendConf, NotificationInd, NotifyRespInd, AcknowledgeInd, RetrieveConf, DeliveryInd, ReadOrigInd
 * and ReadRecInd.
 */

package io.github.alokdebnath.parlo.core.mms.pdu

/** An MMS PDU: its message type, version and sender. Subclasses add the fields of one message type. */
open class GenericPdu internal constructor(internal val headers: PduHeaders) {
    /** One of the `PduHeaders.MESSAGE_TYPE_*` values. */
    val messageType: Int get() = headers.octet(PduHeaders.MESSAGE_TYPE) ?: 0

    /** The MMS version, as `PduHeaders.MMS_VERSION_*`. */
    var mmsVersion: Int
        get() = headers.octet(PduHeaders.MMS_VERSION) ?: 0
        set(value) = headers.setOctet(PduHeaders.MMS_VERSION, value)

    var from: EncodedStringValue?
        get() = headers.encoded(PduHeaders.FROM)
        set(value) = headers.put(PduHeaders.FROM, value)
}

/** A PDU with a body: m-send-req and m-retrieve-conf. */
open class MultimediaMessagePdu internal constructor(headers: PduHeaders, var body: PduBody?) :
    GenericPdu(headers) {
    var subject: EncodedStringValue?
        get() = headers.encoded(PduHeaders.SUBJECT)
        set(value) = headers.put(PduHeaders.SUBJECT, value)

    /** The `To` recipients, in order. */
    var to: List<EncodedStringValue>
        get() = headers.addresses(PduHeaders.TO)
        set(value) = headers.put(PduHeaders.TO, value.toList())

    /** One of `PduHeaders.PRIORITY_*`; null when unset. */
    var priority: Int?
        get() = headers.octet(PduHeaders.PRIORITY)
        set(value) = headers.setOptionalOctet(PduHeaders.PRIORITY, value)

    /** Seconds since the epoch; null when unset. */
    var date: Long?
        get() = headers.long(PduHeaders.DATE)
        set(value) = headers.put(PduHeaders.DATE, value)

    fun addTo(value: EncodedStringValue) = headers.addAddress(PduHeaders.TO, value)
}

/** m-send-req: a message to send. Recipients are the `To`, `Cc` and `Bcc` lists. */
class SendReq internal constructor(headers: PduHeaders, body: PduBody?) : MultimediaMessagePdu(headers, body) {
    /** A new request from "insert-address" (the MMSC fills in the sender), with a fresh transaction id. */
    constructor(body: PduBody? = null) : this(PduHeaders(), body) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_SEND_REQ)
        mmsVersion = PduHeaders.CURRENT_MMS_VERSION
        contentType = MmsContentType.MULTIPART_RELATED
        from = EncodedStringValue(PduHeaders.FROM_INSERT_ADDRESS_TOKEN_STR)
        transactionId = "T" + System.currentTimeMillis().toString(16)
    }

    var cc: List<EncodedStringValue>
        get() = headers.addresses(PduHeaders.CC)
        set(value) = headers.put(PduHeaders.CC, value.toList())

    var bcc: List<EncodedStringValue>
        get() = headers.addresses(PduHeaders.BCC)
        set(value) = headers.put(PduHeaders.BCC, value.toList())

    fun addCc(value: EncodedStringValue) = headers.addAddress(PduHeaders.CC, value)

    fun addBcc(value: EncodedStringValue) = headers.addAddress(PduHeaders.BCC, value)

    var contentType: String?
        get() = headers.string(PduHeaders.CONTENT_TYPE)
        set(value) = headers.put(PduHeaders.CONTENT_TYPE, value)

    /** `PduHeaders.VALUE_YES` or `VALUE_NO`; null when unset. */
    var deliveryReport: Int?
        get() = headers.octet(PduHeaders.DELIVERY_REPORT)
        set(value) = headers.setOptionalOctet(PduHeaders.DELIVERY_REPORT, value)

    /** `PduHeaders.VALUE_YES` or `VALUE_NO`; null when unset. */
    var readReport: Int?
        get() = headers.octet(PduHeaders.READ_REPORT)
        set(value) = headers.setOptionalOctet(PduHeaders.READ_REPORT, value)

    /** How long the MMSC keeps the message: seconds from sending when composed, absolute when parsed. */
    var expiry: Long?
        get() = headers.long(PduHeaders.EXPIRY)
        set(value) = headers.put(PduHeaders.EXPIRY, value)

    var messageSize: Long?
        get() = headers.long(PduHeaders.MESSAGE_SIZE)
        set(value) = headers.put(PduHeaders.MESSAGE_SIZE, value)

    /** `personal`, `advertisement`, `informational` or `auto`. */
    var messageClass: String?
        get() = headers.string(PduHeaders.MESSAGE_CLASS)
        set(value) = headers.put(PduHeaders.MESSAGE_CLASS, value)

    var transactionId: String?
        get() = headers.string(PduHeaders.TRANSACTION_ID)
        set(value) = headers.put(PduHeaders.TRANSACTION_ID, value)
}

/** m-send-conf: the MMSC's answer to a [SendReq]. */
class SendConf internal constructor(headers: PduHeaders) : GenericPdu(headers) {
    var messageId: String?
        get() = headers.string(PduHeaders.MESSAGE_ID)
        set(value) = headers.put(PduHeaders.MESSAGE_ID, value)

    /** One of `PduHeaders.RESPONSE_STATUS_*`. */
    var responseStatus: Int
        get() = headers.octet(PduHeaders.RESPONSE_STATUS) ?: 0
        set(value) = headers.setOctet(PduHeaders.RESPONSE_STATUS, value)

    var transactionId: String?
        get() = headers.string(PduHeaders.TRANSACTION_ID)
        set(value) = headers.put(PduHeaders.TRANSACTION_ID, value)
}

/** m-notification-ind: the MMSC announces a message waiting to be downloaded from [contentLocation]. */
class NotificationInd internal constructor(headers: PduHeaders) : GenericPdu(headers) {
    constructor() : this(PduHeaders()) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND)
    }

    /** One of `PduHeaders.CONTENT_CLASS_*`; null when unset. */
    var contentClass: Int?
        get() = headers.octet(PduHeaders.CONTENT_CLASS)
        set(value) = headers.setOptionalOctet(PduHeaders.CONTENT_CLASS, value)

    /** The URL to download the message from. */
    var contentLocation: String?
        get() = headers.string(PduHeaders.CONTENT_LOCATION)
        set(value) = headers.put(PduHeaders.CONTENT_LOCATION, value)

    /** When the MMSC drops the message, in seconds since the epoch. */
    var expiry: Long?
        get() = headers.long(PduHeaders.EXPIRY)
        set(value) = headers.put(PduHeaders.EXPIRY, value)

    var messageClass: String?
        get() = headers.string(PduHeaders.MESSAGE_CLASS)
        set(value) = headers.put(PduHeaders.MESSAGE_CLASS, value)

    /** Size of the message in bytes. */
    var messageSize: Long?
        get() = headers.long(PduHeaders.MESSAGE_SIZE)
        set(value) = headers.put(PduHeaders.MESSAGE_SIZE, value)

    var subject: EncodedStringValue?
        get() = headers.encoded(PduHeaders.SUBJECT)
        set(value) = headers.put(PduHeaders.SUBJECT, value)

    var transactionId: String?
        get() = headers.string(PduHeaders.TRANSACTION_ID)
        set(value) = headers.put(PduHeaders.TRANSACTION_ID, value)

    var deliveryReport: Int?
        get() = headers.octet(PduHeaders.DELIVERY_REPORT)
        set(value) = headers.setOptionalOctet(PduHeaders.DELIVERY_REPORT, value)
}

/** m-notifyresp-ind: tells the MMSC what became of a [NotificationInd]. */
class NotifyRespInd internal constructor(headers: PduHeaders) : GenericPdu(headers) {
    /** [status] is one of `PduHeaders.STATUS_*`. */
    constructor(mmsVersion: Int, transactionId: String, status: Int) : this(PduHeaders()) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_NOTIFYRESP_IND)
        this.mmsVersion = mmsVersion
        this.transactionId = transactionId
        this.status = status
    }

    /** `PduHeaders.VALUE_YES` or `VALUE_NO`; null when unset. */
    var reportAllowed: Int?
        get() = headers.octet(PduHeaders.REPORT_ALLOWED)
        set(value) = headers.setOptionalOctet(PduHeaders.REPORT_ALLOWED, value)

    var status: Int
        get() = headers.octet(PduHeaders.STATUS) ?: 0
        set(value) = headers.setOctet(PduHeaders.STATUS, value)

    var transactionId: String?
        get() = headers.string(PduHeaders.TRANSACTION_ID)
        set(value) = headers.put(PduHeaders.TRANSACTION_ID, value)
}

/** m-acknowledge-ind: confirms to the MMSC that a message was retrieved. */
class AcknowledgeInd internal constructor(headers: PduHeaders) : GenericPdu(headers) {
    constructor(mmsVersion: Int, transactionId: String) : this(PduHeaders()) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_ACKNOWLEDGE_IND)
        this.mmsVersion = mmsVersion
        this.transactionId = transactionId
    }

    /** `PduHeaders.VALUE_YES` or `VALUE_NO`; null when unset. */
    var reportAllowed: Int?
        get() = headers.octet(PduHeaders.REPORT_ALLOWED)
        set(value) = headers.setOptionalOctet(PduHeaders.REPORT_ALLOWED, value)

    var transactionId: String?
        get() = headers.string(PduHeaders.TRANSACTION_ID)
        set(value) = headers.put(PduHeaders.TRANSACTION_ID, value)
}

/** m-retrieve-conf: a downloaded message. [body] is null when [retrieveStatus] is not OK. */
class RetrieveConf internal constructor(headers: PduHeaders, body: PduBody?) : MultimediaMessagePdu(headers, body) {
    constructor(body: PduBody? = null) : this(PduHeaders(), body) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF)
    }

    var cc: List<EncodedStringValue>
        get() = headers.addresses(PduHeaders.CC)
        set(value) = headers.put(PduHeaders.CC, value.toList())

    fun addCc(value: EncodedStringValue) = headers.addAddress(PduHeaders.CC, value)

    var contentType: String?
        get() = headers.string(PduHeaders.CONTENT_TYPE)
        set(value) = headers.put(PduHeaders.CONTENT_TYPE, value)

    var deliveryReport: Int?
        get() = headers.octet(PduHeaders.DELIVERY_REPORT)
        set(value) = headers.setOptionalOctet(PduHeaders.DELIVERY_REPORT, value)

    var messageClass: String?
        get() = headers.string(PduHeaders.MESSAGE_CLASS)
        set(value) = headers.put(PduHeaders.MESSAGE_CLASS, value)

    var messageId: String?
        get() = headers.string(PduHeaders.MESSAGE_ID)
        set(value) = headers.put(PduHeaders.MESSAGE_ID, value)

    var readReport: Int?
        get() = headers.octet(PduHeaders.READ_REPORT)
        set(value) = headers.setOptionalOctet(PduHeaders.READ_REPORT, value)

    /** One of `PduHeaders.RETRIEVE_STATUS_*`; OK when the MMSC sent none. */
    var retrieveStatus: Int
        get() = headers.octet(PduHeaders.RETRIEVE_STATUS) ?: PduHeaders.RETRIEVE_STATUS_OK
        set(value) = headers.setOctet(PduHeaders.RETRIEVE_STATUS, value)

    var retrieveText: EncodedStringValue?
        get() = headers.encoded(PduHeaders.RETRIEVE_TEXT)
        set(value) = headers.put(PduHeaders.RETRIEVE_TEXT, value)

    var transactionId: String?
        get() = headers.string(PduHeaders.TRANSACTION_ID)
        set(value) = headers.put(PduHeaders.TRANSACTION_ID, value)
}

/** m-delivery-ind: the MMSC reports whether a sent message reached a recipient. */
class DeliveryInd internal constructor(headers: PduHeaders) : GenericPdu(headers) {
    constructor() : this(PduHeaders()) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_DELIVERY_IND)
    }

    /** Seconds since the epoch; null when unset. */
    var date: Long?
        get() = headers.long(PduHeaders.DATE)
        set(value) = headers.put(PduHeaders.DATE, value)

    /** The `Message-Id` of the message this reports on. */
    var messageId: String?
        get() = headers.string(PduHeaders.MESSAGE_ID)
        set(value) = headers.put(PduHeaders.MESSAGE_ID, value)

    /** One of `PduHeaders.STATUS_*`. */
    var status: Int
        get() = headers.octet(PduHeaders.STATUS) ?: 0
        set(value) = headers.setOctet(PduHeaders.STATUS, value)

    /** The recipient the report is about. */
    var to: List<EncodedStringValue>
        get() = headers.addresses(PduHeaders.TO)
        set(value) = headers.put(PduHeaders.TO, value.toList())
}

/** m-read-orig-ind: a recipient has read (or deleted unread) a message we sent. */
class ReadOrigInd internal constructor(headers: PduHeaders) : GenericPdu(headers) {
    constructor() : this(PduHeaders()) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_READ_ORIG_IND)
    }

    var date: Long?
        get() = headers.long(PduHeaders.DATE)
        set(value) = headers.put(PduHeaders.DATE, value)

    var messageId: String?
        get() = headers.string(PduHeaders.MESSAGE_ID)
        set(value) = headers.put(PduHeaders.MESSAGE_ID, value)

    /** `PduHeaders.READ_STATUS_READ` or `READ_STATUS_DELETED_WITHOUT_BEING_READ`. */
    var readStatus: Int
        get() = headers.octet(PduHeaders.READ_STATUS) ?: 0
        set(value) = headers.setOctet(PduHeaders.READ_STATUS, value)

    /** Our own address, as the recipient's read report names it. */
    var to: List<EncodedStringValue>
        get() = headers.addresses(PduHeaders.TO)
        set(value) = headers.put(PduHeaders.TO, value.toList())
}

/** m-read-rec-ind: tells the sender that we read a message. */
class ReadRecInd internal constructor(headers: PduHeaders) : GenericPdu(headers) {
    /** [readStatus] is `PduHeaders.READ_STATUS_READ` or `READ_STATUS_DELETED_WITHOUT_BEING_READ`. */
    constructor(
        from: EncodedStringValue,
        messageId: String,
        mmsVersion: Int,
        readStatus: Int,
        to: List<EncodedStringValue>,
    ) : this(PduHeaders()) {
        headers.setOctet(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_READ_REC_IND)
        this.from = from
        this.messageId = messageId
        this.mmsVersion = mmsVersion
        this.readStatus = readStatus
        this.to = to
    }

    var date: Long?
        get() = headers.long(PduHeaders.DATE)
        set(value) = headers.put(PduHeaders.DATE, value)

    var messageId: String?
        get() = headers.string(PduHeaders.MESSAGE_ID)
        set(value) = headers.put(PduHeaders.MESSAGE_ID, value)

    var readStatus: Int
        get() = headers.octet(PduHeaders.READ_STATUS) ?: 0
        set(value) = headers.setOctet(PduHeaders.READ_STATUS, value)

    var to: List<EncodedStringValue>
        get() = headers.addresses(PduHeaders.TO)
        set(value) = headers.put(PduHeaders.TO, value.toList())
}
