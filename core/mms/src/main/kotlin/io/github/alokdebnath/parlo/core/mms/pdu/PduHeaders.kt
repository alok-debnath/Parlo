/*
 * Copyright (C) 2007 Esmertec AG.
 * Copyright (C) 2007 The Android Open Source Project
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
 * The header fields of one MMS PDU (OMA MMS encapsulation 1.2), plus the wire constants for their
 * names and values. Field ids and values are wire format: do not renumber.
 *
 * Typed access goes through the [GenericPdu] subclasses; this class only stores and validates.
 * Dates are seconds since the epoch, as on the wire.
 */
class PduHeaders {
    private val values = HashMap<Int, Any>()

    internal fun has(field: Int) = field in values

    internal fun octet(field: Int): Int? = values[field] as? Int

    /** Stores an octet, rejecting out-of-range values or, for status fields, mapping them to a valid one. */
    internal fun setOctet(field: Int, value: Int) {
        val checked = when (field) {
            REPORT_ALLOWED, ADAPTATION_ALLOWED, DELIVERY_REPORT, DRM_CONTENT, DISTRIBUTION_INDICATOR,
            QUOTAS, READ_REPORT, STORE, STORED, TOTALS, SENDER_VISIBILITY,
            -> value.requireIn(VALUE_YES..VALUE_NO)

            READ_STATUS -> value.requireIn(READ_STATUS_READ..READ_STATUS_DELETED_WITHOUT_BEING_READ)

            CANCEL_STATUS -> value.requireIn(
                CANCEL_STATUS_REQUEST_SUCCESSFULLY_RECEIVED..CANCEL_STATUS_REQUEST_CORRUPTED,
            )

            PRIORITY -> value.requireIn(PRIORITY_LOW..PRIORITY_HIGH)

            STATUS -> value.requireIn(STATUS_EXPIRED..STATUS_UNREACHABLE)

            REPLY_CHARGING -> value.requireIn(REPLY_CHARGING_REQUESTED..REPLY_CHARGING_ACCEPTED_TEXT_ONLY)

            MM_STATE -> value.requireIn(MM_STATE_DRAFT..MM_STATE_FORWARDED)

            RECOMMENDED_RETRIEVAL_MODE -> value.requireIn(
                RECOMMENDED_RETRIEVAL_MODE_MANUAL..RECOMMENDED_RETRIEVAL_MODE_MANUAL,
            )

            CONTENT_CLASS -> value.requireIn(CONTENT_CLASS_TEXT..CONTENT_CLASS_CONTENT_RICH)

            MESSAGE_TYPE -> value.requireIn(MESSAGE_TYPE_SEND_REQ..MESSAGE_TYPE_CANCEL_CONF)

            MMS_VERSION -> if (value in MMS_VERSION_1_0..MMS_VERSION_1_3) value else CURRENT_MMS_VERSION

            RETRIEVE_STATUS -> value.toValidStatus(
                RETRIEVE_STATUS_OK..RETRIEVE_STATUS_OK,
                RETRIEVE_STATUS_ERROR_TRANSIENT_FAILURE..RETRIEVE_STATUS_ERROR_TRANSIENT_NETWORK_PROBLEM,
                RETRIEVE_STATUS_ERROR_PERMANENT_FAILURE..RETRIEVE_STATUS_ERROR_PERMANENT_CONTENT_UNSUPPORTED,
            )

            STORE_STATUS -> value.toValidStatus(
                STORE_STATUS_SUCCESS..STORE_STATUS_SUCCESS,
                STORE_STATUS_ERROR_TRANSIENT_FAILURE..STORE_STATUS_ERROR_TRANSIENT_NETWORK_PROBLEM,
                STORE_STATUS_ERROR_PERMANENT_FAILURE..STORE_STATUS_ERROR_PERMANENT_MMBOX_FULL,
            )

            RESPONSE_STATUS -> value.toValidStatus(
                RESPONSE_STATUS_OK..RESPONSE_STATUS_ERROR_UNSUPPORTED_MESSAGE,
                RESPONSE_STATUS_ERROR_TRANSIENT_FAILURE..RESPONSE_STATUS_ERROR_TRANSIENT_PARTIAL_SUCCESS,
                RESPONSE_STATUS_ERROR_PERMANENT_FAILURE..RESPONSE_STATUS_ERROR_PERMANENT_LACK_OF_PREPAID,
            )

            else -> throw IllegalArgumentException("Not an octet header: 0x${field.toString(16)}")
        }
        values[field] = checked
    }

    /** Like [setOctet], but a null [value] removes the field. */
    internal fun setOptionalOctet(field: Int, value: Int?) {
        if (value == null) values.remove(field) else setOctet(field, value)
    }

    internal fun long(field: Int): Long? = values[field] as? Long

    internal fun string(field: Int): String? = values[field] as? String

    internal fun encoded(field: Int): EncodedStringValue? = values[field] as? EncodedStringValue

    @Suppress("UNCHECKED_CAST")
    internal fun addresses(field: Int): List<EncodedStringValue> =
        (values[field] as? List<EncodedStringValue>).orEmpty()

    /** Stores [value] under [field], or removes the field when it is null. */
    internal fun put(field: Int, value: Any?) {
        if (value == null) values.remove(field) else values[field] = value
    }

    internal fun addAddress(field: Int, value: EncodedStringValue) {
        values[field] = addresses(field) + value
    }

    private fun Int.requireIn(range: IntRange): Int {
        if (this !in range) throw InvalidHeaderValueException("Invalid octet value 0x${toString(16)}")
        return this
    }

    /**
     * Status codes come in an OK range, transient errors (0xC0 and up) and permanent errors (0xE0 and
     * up). An unknown code is mapped to the generic failure of its class; anything else is a
     * permanent failure.
     */
    private fun Int.toValidStatus(ok: IntRange, transient: IntRange, permanent: IntRange): Int = when {
        this in ok || this in transient || this in permanent -> this
        this > transient.last && this < permanent.first -> transient.first
        else -> permanent.first
    }

    companion object {
        const val BCC = 0x81
        const val CC = 0x82
        const val CONTENT_LOCATION = 0x83
        const val CONTENT_TYPE = 0x84
        const val DATE = 0x85
        const val DELIVERY_REPORT = 0x86
        const val DELIVERY_TIME = 0x87
        const val EXPIRY = 0x88
        const val FROM = 0x89
        const val MESSAGE_CLASS = 0x8A
        const val MESSAGE_ID = 0x8B
        const val MESSAGE_TYPE = 0x8C
        const val MMS_VERSION = 0x8D
        const val MESSAGE_SIZE = 0x8E
        const val PRIORITY = 0x8F
        const val READ_REPORT = 0x90
        const val REPORT_ALLOWED = 0x91
        const val RESPONSE_STATUS = 0x92
        const val RESPONSE_TEXT = 0x93
        const val SENDER_VISIBILITY = 0x94
        const val STATUS = 0x95
        const val SUBJECT = 0x96
        const val TO = 0x97
        const val TRANSACTION_ID = 0x98
        const val RETRIEVE_STATUS = 0x99
        const val RETRIEVE_TEXT = 0x9A
        const val READ_STATUS = 0x9B
        const val REPLY_CHARGING = 0x9C
        const val REPLY_CHARGING_DEADLINE = 0x9D
        const val REPLY_CHARGING_ID = 0x9E
        const val REPLY_CHARGING_SIZE = 0x9F
        const val PREVIOUSLY_SENT_BY = 0xA0
        const val PREVIOUSLY_SENT_DATE = 0xA1
        const val STORE = 0xA2
        const val MM_STATE = 0xA3
        const val MM_FLAGS = 0xA4
        const val STORE_STATUS = 0xA5
        const val STORE_STATUS_TEXT = 0xA6
        const val STORED = 0xA7
        const val ATTRIBUTES = 0xA8
        const val TOTALS = 0xA9
        const val MBOX_TOTALS = 0xAA
        const val QUOTAS = 0xAB
        const val MBOX_QUOTAS = 0xAC
        const val MESSAGE_COUNT = 0xAD
        const val CONTENT = 0xAE
        const val START = 0xAF
        const val ADDITIONAL_HEADERS = 0xB0
        const val DISTRIBUTION_INDICATOR = 0xB1
        const val ELEMENT_DESCRIPTOR = 0xB2
        const val LIMIT = 0xB3
        const val RECOMMENDED_RETRIEVAL_MODE = 0xB4
        const val RECOMMENDED_RETRIEVAL_MODE_TEXT = 0xB5
        const val STATUS_TEXT = 0xB6
        const val APPLIC_ID = 0xB7
        const val REPLY_APPLIC_ID = 0xB8
        const val AUX_APPLIC_ID = 0xB9
        const val CONTENT_CLASS = 0xBA
        const val DRM_CONTENT = 0xBB
        const val ADAPTATION_ALLOWED = 0xBC
        const val REPLACE_ID = 0xBD
        const val CANCEL_ID = 0xBE
        const val CANCEL_STATUS = 0xBF
        const val MESSAGE_TYPE_SEND_REQ = 0x80
        const val MESSAGE_TYPE_SEND_CONF = 0x81
        const val MESSAGE_TYPE_NOTIFICATION_IND = 0x82
        const val MESSAGE_TYPE_NOTIFYRESP_IND = 0x83
        const val MESSAGE_TYPE_RETRIEVE_CONF = 0x84
        const val MESSAGE_TYPE_ACKNOWLEDGE_IND = 0x85
        const val MESSAGE_TYPE_DELIVERY_IND = 0x86
        const val MESSAGE_TYPE_READ_REC_IND = 0x87
        const val MESSAGE_TYPE_READ_ORIG_IND = 0x88
        const val MESSAGE_TYPE_FORWARD_REQ = 0x89
        const val MESSAGE_TYPE_FORWARD_CONF = 0x8A
        const val MESSAGE_TYPE_MBOX_STORE_REQ = 0x8B
        const val MESSAGE_TYPE_MBOX_STORE_CONF = 0x8C
        const val MESSAGE_TYPE_MBOX_VIEW_REQ = 0x8D
        const val MESSAGE_TYPE_MBOX_VIEW_CONF = 0x8E
        const val MESSAGE_TYPE_MBOX_UPLOAD_REQ = 0x8F
        const val MESSAGE_TYPE_MBOX_UPLOAD_CONF = 0x90
        const val MESSAGE_TYPE_MBOX_DELETE_REQ = 0x91
        const val MESSAGE_TYPE_MBOX_DELETE_CONF = 0x92
        const val MESSAGE_TYPE_MBOX_DESCR = 0x93
        const val MESSAGE_TYPE_DELETE_REQ = 0x94
        const val MESSAGE_TYPE_DELETE_CONF = 0x95
        const val MESSAGE_TYPE_CANCEL_REQ = 0x96
        const val MESSAGE_TYPE_CANCEL_CONF = 0x97
        const val VALUE_YES = 0x80
        const val VALUE_NO = 0x81
        const val VALUE_ABSOLUTE_TOKEN = 0x80
        const val VALUE_RELATIVE_TOKEN = 0x81
        const val MMS_VERSION_1_3 = 0x13
        const val MMS_VERSION_1_2 = 0x12
        const val MMS_VERSION_1_1 = 0x11
        const val MMS_VERSION_1_0 = 0x10
        const val CURRENT_MMS_VERSION = MMS_VERSION_1_2
        const val FROM_ADDRESS_PRESENT_TOKEN = 0x80
        const val FROM_INSERT_ADDRESS_TOKEN = 0x81
        const val FROM_ADDRESS_PRESENT_TOKEN_STR = "address-present-token"
        const val FROM_INSERT_ADDRESS_TOKEN_STR = "insert-address-token"
        const val STATUS_EXPIRED = 0x80
        const val STATUS_RETRIEVED = 0x81
        const val STATUS_REJECTED = 0x82
        const val STATUS_DEFERRED = 0x83
        const val STATUS_UNRECOGNIZED = 0x84
        const val STATUS_INDETERMINATE = 0x85
        const val STATUS_FORWARDED = 0x86
        const val STATUS_UNREACHABLE = 0x87
        const val MM_FLAGS_ADD_TOKEN = 0x80
        const val MM_FLAGS_REMOVE_TOKEN = 0x81
        const val MM_FLAGS_FILTER_TOKEN = 0x82
        const val MESSAGE_CLASS_PERSONAL = 0x80
        const val MESSAGE_CLASS_ADVERTISEMENT = 0x81
        const val MESSAGE_CLASS_INFORMATIONAL = 0x82
        const val MESSAGE_CLASS_AUTO = 0x83
        const val MESSAGE_CLASS_PERSONAL_STR = "personal"
        const val MESSAGE_CLASS_ADVERTISEMENT_STR = "advertisement"
        const val MESSAGE_CLASS_INFORMATIONAL_STR = "informational"
        const val MESSAGE_CLASS_AUTO_STR = "auto"
        const val PRIORITY_LOW = 0x80
        const val PRIORITY_NORMAL = 0x81
        const val PRIORITY_HIGH = 0x82
        const val RESPONSE_STATUS_OK = 0x80
        const val RESPONSE_STATUS_ERROR_UNSPECIFIED = 0x81
        const val RESPONSE_STATUS_ERROR_SERVICE_DENIED = 0x82
        const val RESPONSE_STATUS_ERROR_MESSAGE_FORMAT_CORRUPT = 0x83
        const val RESPONSE_STATUS_ERROR_SENDING_ADDRESS_UNRESOLVED = 0x84
        const val RESPONSE_STATUS_ERROR_MESSAGE_NOT_FOUND = 0x85
        const val RESPONSE_STATUS_ERROR_NETWORK_PROBLEM = 0x86
        const val RESPONSE_STATUS_ERROR_CONTENT_NOT_ACCEPTED = 0x87
        const val RESPONSE_STATUS_ERROR_UNSUPPORTED_MESSAGE = 0x88
        const val RESPONSE_STATUS_ERROR_TRANSIENT_FAILURE = 0xC0
        const val RESPONSE_STATUS_ERROR_TRANSIENT_SENDING_ADDRESS_UNRESOLVED = 0xC1
        const val RESPONSE_STATUS_ERROR_TRANSIENT_MESSAGE_NOT_FOUND = 0xC2
        const val RESPONSE_STATUS_ERROR_TRANSIENT_NETWORK_PROBLEM = 0xC3
        const val RESPONSE_STATUS_ERROR_TRANSIENT_PARTIAL_SUCCESS = 0xC4
        const val RESPONSE_STATUS_ERROR_PERMANENT_FAILURE = 0xE0
        const val RESPONSE_STATUS_ERROR_PERMANENT_SERVICE_DENIED = 0xE1
        const val RESPONSE_STATUS_ERROR_PERMANENT_MESSAGE_FORMAT_CORRUPT = 0xE2
        const val RESPONSE_STATUS_ERROR_PERMANENT_SENDING_ADDRESS_UNRESOLVED = 0xE3
        const val RESPONSE_STATUS_ERROR_PERMANENT_MESSAGE_NOT_FOUND = 0xE4
        const val RESPONSE_STATUS_ERROR_PERMANENT_CONTENT_NOT_ACCEPTED = 0xE5
        const val RESPONSE_STATUS_ERROR_PERMANENT_REPLY_CHARGING_LIMITATIONS_NOT_MET = 0xE6
        const val RESPONSE_STATUS_ERROR_PERMANENT_REPLY_CHARGING_REQUEST_NOT_ACCEPTED = 0xE7
        const val RESPONSE_STATUS_ERROR_PERMANENT_REPLY_CHARGING_FORWARDING_DENIED = 0xE8
        const val RESPONSE_STATUS_ERROR_PERMANENT_REPLY_CHARGING_NOT_SUPPORTED = 0xE9
        const val RESPONSE_STATUS_ERROR_PERMANENT_ADDRESS_HIDING_NOT_SUPPORTED = 0xEA
        const val RESPONSE_STATUS_ERROR_PERMANENT_LACK_OF_PREPAID = 0xEB
        const val RESPONSE_STATUS_ERROR_PERMANENT_END = 0xFF
        const val RETRIEVE_STATUS_OK = 0x80
        const val RETRIEVE_STATUS_ERROR_TRANSIENT_FAILURE = 0xC0
        const val RETRIEVE_STATUS_ERROR_TRANSIENT_MESSAGE_NOT_FOUND = 0xC1
        const val RETRIEVE_STATUS_ERROR_TRANSIENT_NETWORK_PROBLEM = 0xC2
        const val RETRIEVE_STATUS_ERROR_PERMANENT_FAILURE = 0xE0
        const val RETRIEVE_STATUS_ERROR_PERMANENT_SERVICE_DENIED = 0xE1
        const val RETRIEVE_STATUS_ERROR_PERMANENT_MESSAGE_NOT_FOUND = 0xE2
        const val RETRIEVE_STATUS_ERROR_PERMANENT_CONTENT_UNSUPPORTED = 0xE3
        const val RETRIEVE_STATUS_ERROR_END = 0xFF
        const val SENDER_VISIBILITY_HIDE = 0x80
        const val SENDER_VISIBILITY_SHOW = 0x81
        const val READ_STATUS_READ = 0x80
        const val READ_STATUS_DELETED_WITHOUT_BEING_READ = 0x81
        const val CANCEL_STATUS_REQUEST_SUCCESSFULLY_RECEIVED = 0x80
        const val CANCEL_STATUS_REQUEST_CORRUPTED = 0x81
        const val REPLY_CHARGING_REQUESTED = 0x80
        const val REPLY_CHARGING_REQUESTED_TEXT_ONLY = 0x81
        const val REPLY_CHARGING_ACCEPTED = 0x82
        const val REPLY_CHARGING_ACCEPTED_TEXT_ONLY = 0x83
        const val MM_STATE_DRAFT = 0x80
        const val MM_STATE_SENT = 0x81
        const val MM_STATE_NEW = 0x82
        const val MM_STATE_RETRIEVED = 0x83
        const val MM_STATE_FORWARDED = 0x84
        const val RECOMMENDED_RETRIEVAL_MODE_MANUAL = 0x80
        const val CONTENT_CLASS_TEXT = 0x80
        const val CONTENT_CLASS_IMAGE_BASIC = 0x81
        const val CONTENT_CLASS_IMAGE_RICH = 0x82
        const val CONTENT_CLASS_VIDEO_BASIC = 0x83
        const val CONTENT_CLASS_VIDEO_RICH = 0x84
        const val CONTENT_CLASS_MEGAPIXEL = 0x85
        const val CONTENT_CLASS_CONTENT_BASIC = 0x86
        const val CONTENT_CLASS_CONTENT_RICH = 0x87
        const val STORE_STATUS_SUCCESS = 0x80
        const val STORE_STATUS_ERROR_TRANSIENT_FAILURE = 0xC0
        const val STORE_STATUS_ERROR_TRANSIENT_NETWORK_PROBLEM = 0xC1
        const val STORE_STATUS_ERROR_PERMANENT_FAILURE = 0xE0
        const val STORE_STATUS_ERROR_PERMANENT_SERVICE_DENIED = 0xE1
        const val STORE_STATUS_ERROR_PERMANENT_MESSAGE_FORMAT_CORRUPT = 0xE2
        const val STORE_STATUS_ERROR_PERMANENT_MESSAGE_NOT_FOUND = 0xE3
        const val STORE_STATUS_ERROR_PERMANENT_MMBOX_FULL = 0xE4
        const val STORE_STATUS_ERROR_END = 0xFF
    }
}
