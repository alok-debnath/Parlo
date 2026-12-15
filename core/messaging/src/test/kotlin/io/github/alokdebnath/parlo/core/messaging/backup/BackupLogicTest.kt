package io.github.alokdebnath.parlo.core.messaging.backup

import io.github.alokdebnath.parlo.core.messaging.backup.BackupLogic.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupLogicTest {
    private fun bytes(s: String) = s.toByteArray()

    @Test fun detectsJson() = assertEquals(Format.Json, BackupLogic.detect(bytes("  \n{\"format\":")))

    @Test fun detectsXmlAfterBom() {
        val head = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes("<?xml version='1.0'?>")
        assertEquals(Format.Xml, BackupLogic.detect(head))
        assertEquals(3, BackupLogic.bomLength(head))
    }

    @Test fun detectsUnknownAndEmpty() {
        assertEquals(Format.Unknown, BackupLogic.detect(bytes("hello")))
        assertEquals(Format.Unknown, BackupLogic.detect(ByteArray(0)))
        assertEquals(Format.Unknown, BackupLogic.detect(bytes("   ")))
    }

    @Test fun mapsSmsAttributes() {
        val sms = BackupLogic.smsFromXml(
            mapOf(
                "address" to "+15551234", "date" to "1700000000000", "type" to "2", "body" to "null",
                "read" to "0", "status" to "-1", "sub_id" to "-1", "subject" to "null",
                "date_sent" to "1700000001000", "locked" to "1",
            ),
        )!!
        assertEquals("+15551234", sms.address)
        assertEquals("null", sms.body)
        assertEquals(1700000000000L, sms.date)
        assertEquals(2, sms.type)
        assertEquals(false, sms.read)
        assertNull(sms.subId)
        assertNull(sms.subject)
        assertEquals(true, sms.locked)
    }

    @Test fun smsWithoutDateIsUnusable() = assertNull(BackupLogic.smsFromXml(mapOf("address" to "1")))

    @Test fun secondsBecomeMillis() {
        assertEquals(1_700_000_000_000L, BackupLogic.toMillis(1_700_000_000L))
        assertEquals(1_700_000_000_000L, BackupLogic.toMillis(1_700_000_000_000L))
        assertEquals(0L, BackupLogic.toMillis(0))
    }

    @Test fun mapsMmsPartsAndAddrs() {
        val part = BackupLogic.partFromXml(
            mapOf(
                "seq" to "0",
                "ct" to "image/jpeg",
                "name" to "a.jpg",
                "chset" to "null",
                "data" to "AAEC",
                "text" to "null",
            ),
        )!!
        assertEquals("image/jpeg", part.contentType)
        assertNull(part.charset)
        assertEquals("AAEC", part.dataBase64)
        assertEquals("null", part.text)
        val addr = BackupLogic.addrFromXml(mapOf("address" to "+1555", "type" to "137", "charset" to "106"))!!
        val mms = BackupLogic.mmsFromXml(
            mapOf("date" to "1700000000000", "msg_box" to "1", "m_id" to "abc", "sub" to "null", "m_type" to "132"),
            listOf(addr),
            listOf(part),
        )!!
        assertEquals("abc", mms.messageId)
        assertNull(mms.subject)
        assertEquals(132, mms.messageType)
        assertNull(BackupLogic.partFromXml(mapOf("seq" to "0")))
    }

    @Test fun phoneNumbersCompareByDigitTail() {
        assertEquals(BackupLogic.addressKey("+91 98765-43210"), BackupLogic.addressKey("098765 43210"))
        assertNotEquals(BackupLogic.addressKey("+1 555 0100"), BackupLogic.addressKey("+1 555 0101"))
        assertEquals("amazon", BackupLogic.addressKey(" AMAZON "))
    }

    @Test fun smsKeysIgnoreNumberFormatting() {
        val a = BackupLogic.smsFromXml(
            mapOf("address" to "+1 (555) 123-4567", "date" to "1700000000000", "body" to "hi"),
        )!!
        val b = a.copy(address = "5551234567")
        assertEquals(BackupLogic.smsKey(a), BackupLogic.smsKey(b))
        assertNotEquals(BackupLogic.smsKey(a), BackupLogic.smsKey(a.copy(body = "ho")))
        assertNotEquals(BackupLogic.smsKey(a), BackupLogic.smsKey(a.copy(type = 2)))
    }

    private fun mms(id: String?, date: Long = 1_700_000_123_456) =
        MmsRecord(date, 0, 1, true, true, null, null, null, id, null, null, null, emptyList(), emptyList())

    @Test fun mmsKeyUsesSecondsAndMessageId() {
        assertEquals(BackupLogic.MmsKey(1_700_000_123, 1, "x"), BackupLogic.mmsKey(mms("x")))
        assertNull(BackupLogic.mmsKey(mms(" ")).messageId)
    }

    @Test fun indexMatchesMmsByIdOrByTime() {
        val index = BackupLogic.DedupeIndex()
        index.add(BackupLogic.mmsKey(1_700_000_123, 1, "x"))
        assertEquals(true, BackupLogic.mmsKey(mms("x")) in index)
        assertEquals(false, BackupLogic.mmsKey(mms("y")) in index)
        assertEquals(true, BackupLogic.mmsKey(mms(null)) in index)
        assertEquals(false, BackupLogic.mmsKey(mms(null, date = 1_800_000_000_000)) in index)
    }

    @Test fun duplicatesInsideOneFileAreSkipped() {
        val index = BackupLogic.DedupeIndex()
        val sms = BackupLogic.smsFromXml(
            mapOf("address" to "+15551234567", "date" to "1700000000000", "body" to "hi"),
        )!!
        val results = listOf(sms, sms.copy(address = "5551234567"), sms.copy(body = "other")).map {
            val key = BackupLogic.smsKey(it)
            (key !in index).also { fresh -> if (fresh) index.add(key) }
        }
        assertEquals(listOf(true, false, true), results)
    }

    @Test fun asciiStreamReadsWithoutCopy() {
        val bytes = AsciiInputStream("QUJD").readBytes()
        assertEquals("QUJD", String(bytes, Charsets.ISO_8859_1))
    }

    private val me = "+1 555 000 1111"
    private fun addrs(vararg a: Pair<String, Int>) = a.map { AddrRecord(it.first, it.second, null) }
    private fun isMe(s: String) = BackupLogic.addressKey(s) == BackupLogic.addressKey(me)

    @Test fun receivedGroupThreadDropsMyNumber() {
        val list = addrs("+15550002222" to 137, "+15550003333" to 151, me to 151, "+15550004444" to 130)
        assertEquals(
            listOf("+15550002222", "+15550003333", "+15550004444"),
            BackupLogic.threadAddresses(1, list, ::isMe),
        )
    }

    @Test fun sentThreadIsRecipientsOnly() {
        val list = addrs(BackupLogic.ADDRESS_TOKEN to 137, "+15550002222" to 151, "+15550003333" to 151)
        assertEquals(listOf("+15550002222", "+15550003333"), BackupLogic.threadAddresses(2, list, ::isMe))
    }

    @Test fun threadFallsBackToSender() {
        val list = addrs("+15550002222" to 137, me to 151)
        assertEquals(listOf("+15550002222"), BackupLogic.threadAddresses(1, list, ::isMe))
        assertEquals(emptyList<String>(), BackupLogic.threadAddresses(1, emptyList(), ::isMe))
    }
}
