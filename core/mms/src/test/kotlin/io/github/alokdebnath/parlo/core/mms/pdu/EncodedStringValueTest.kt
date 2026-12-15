package io.github.alokdebnath.parlo.core.mms.pdu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class EncodedStringValueTest {
    @Test
    fun `non-ASCII text round trips through its bytes`() {
        val text = "Zażółć gęślą jaźń — 你好 ✓"
        val value = EncodedStringValue(text)
        assertEquals(CharacterSets.UTF_8, value.characterSet)
        assertArrayEquals(text.toByteArray(Charsets.UTF_8), value.textBytes())
        assertEquals(text, value.text)
    }

    @Test
    fun `the character set decides how bytes are read`() {
        val bytes = byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte()) // "café" in Latin-1
        assertEquals("café", EncodedStringValue(CharacterSets.ISO_8859_1, bytes).text)
        assertEquals("caf�", EncodedStringValue(CharacterSets.UTF_8, bytes).text)
        assertEquals("abc", EncodedStringValue(CharacterSets.US_ASCII, "abc".toByteArray()).text)
        assertEquals("abc", EncodedStringValue("abc", CharacterSets.US_ASCII).text)
    }

    @Test
    fun `unknown and any character sets fall back sensibly`() {
        val utf8 = "é".toByteArray(Charsets.UTF_8)
        assertEquals("é", EncodedStringValue(CharacterSets.ANY_CHARSET, utf8).text)
        assertEquals("Ã©", EncodedStringValue(0x7777, utf8).text) // Unknown: Latin-1, which never fails.
    }

    @Test
    fun `values are immutable and compare by content`() {
        val data = "abc".toByteArray()
        val value = EncodedStringValue(CharacterSets.UTF_8, data)
        data[0] = 'x'.code.toByte()
        value.textBytes()[1] = 'y'.code.toByte()
        assertEquals("abc", value.text)
        assertEquals(EncodedStringValue("abc"), value)
        assertNotEquals(EncodedStringValue("abc", CharacterSets.US_ASCII), value)
    }

    @Test
    fun `address lists split and join on semicolons`() {
        val list = EncodedStringValue.extract("+1555;;friend@example.com;")
        assertEquals(listOf("+1555", "friend@example.com"), list.map { it.text })
        assertEquals("+1555;friend@example.com", EncodedStringValue.concat(list))
    }

    @Test
    fun `charset names map both ways`() {
        assertEquals(CharacterSets.UTF_8, CharacterSets.mibEnum("UTF-8"))
        assertEquals(CharacterSets.US_ASCII, CharacterSets.mibEnum("us-ascii"))
        assertEquals("iso-8859-1", CharacterSets.mimeName(CharacterSets.ISO_8859_1))
        assertNull(CharacterSets.mibEnum("klingon"))
        assertNull(CharacterSets.mimeName(0x7777))
    }

    @Test
    fun `header values are validated`() {
        val request = SendReq()
        assertThrows(InvalidHeaderValueException::class.java) { request.priority = 0x10 }
        val retrieve = RetrieveConf()
        retrieve.retrieveStatus = 0xC5 // Unknown transient error.
        assertEquals(PduHeaders.RETRIEVE_STATUS_ERROR_TRANSIENT_FAILURE, retrieve.retrieveStatus)
        retrieve.retrieveStatus = 0x90 // Unknown: permanent failure.
        assertEquals(PduHeaders.RETRIEVE_STATUS_ERROR_PERMANENT_FAILURE, retrieve.retrieveStatus)
        retrieve.mmsVersion = 0x55 // Unknown version becomes the current one.
        assertEquals(PduHeaders.CURRENT_MMS_VERSION, retrieve.mmsVersion)
        assertEquals(PduHeaders.RETRIEVE_STATUS_OK, RetrieveConf().retrieveStatus)
    }
}
