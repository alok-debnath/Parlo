package io.github.alokdebnath.parlo.feature.messages

import io.github.alokdebnath.parlo.core.messaging.insight.Sender
import io.github.alokdebnath.parlo.core.messaging.insight.businessName
import io.github.alokdebnath.parlo.core.messaging.insight.parseSender

/**
 * How a sender shows without a contact: a known business by its name ("HDFC Bank" for
 * "VM-HDFCBK-S"), anything else as written.
 */
internal fun displayAddress(address: String): String = when (val sender = parseSender(address)) {
    is Sender.Business -> businessName(sender.header) ?: address
    else -> address
}
