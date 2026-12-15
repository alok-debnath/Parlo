package io.github.alokdebnath.parlo.core.messaging.backup

import android.util.Xml
import java.io.InputStream
import org.xmlpull.v1.XmlPullParser

/**
 * Reads an "SMS Backup & Restore" XML file one message at a time:
 * `<smses count="N"><sms .../><mms ...><parts><part .../></parts><addrs><addr .../></addrs></mms></smses>`.
 * Attribute rules live in [BackupLogic].
 */
internal object BackupXml {
    fun read(
        input: InputStream,
        onCount: (Int) -> Unit,
        onSms: (SmsRecord) -> Unit,
        onMms: (MmsRecord) -> Unit,
        onBad: () -> Unit,
    ) {
        val parser = Xml.newPullParser()
        parser.setInput(input, null)
        var mmsAttrs: Map<String, String>? = null
        var addresses = ArrayList<AddrRecord>()
        var parts = ArrayList<PartRecord>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "smses" -> parser.attributes()["count"]?.toIntOrNull()?.let(onCount)

                    "sms" -> BackupLogic.smsFromXml(parser.attributes())?.let(onSms) ?: onBad()

                    "mms" -> {
                        mmsAttrs = parser.attributes()
                        addresses = ArrayList()
                        parts = ArrayList()
                    }

                    "addr" -> BackupLogic.addrFromXml(parser.attributes())?.let(addresses::add)

                    "part" -> BackupLogic.partFromXml(parser.attributes())?.let(parts::add)
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "mms") {
                mmsAttrs?.let { BackupLogic.mmsFromXml(it, addresses, parts)?.let(onMms) ?: onBad() }
                mmsAttrs = null
            }
            event = parser.next()
        }
    }

    private fun XmlPullParser.attributes(): Map<String, String> = HashMap<String, String>(attributeCount).also {
        for (i in 0 until attributeCount) {
            it[getAttributeName(i)] =
                getAttributeValue(i)
        }
    }
}
