package io.github.alokdebnath.parlo.core.mms.pdu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PduComposerTest {
    private val now = 1_700_000_000_000L

    private fun parse(bytes: ByteArray) = PduParser(bytes) { now }.parse()

    private fun compose(pdu: GenericPdu, openPartData: (String) -> java.io.InputStream? = { null }) =
        PduComposer(pdu, openPartData).make()

    private fun sendReq(): SendReq {
        val smil = PduPart(MmsContentType.APP_SMIL, "<smil><body/></smil>".toByteArray(), name = "smil.xml").apply {
            contentId = "0000"
        }
        val text = PduPart(
            MmsContentType.TEXT_PLAIN,
            "Grüße ✓".toByteArray(),
            name = "text_0.txt",
            charset = CharacterSets.UTF_8,
        ).apply { contentId = "<text_0>" }
        val image = PduPart(MmsContentType.IMAGE_JPEG, ByteArray(300) { it.toByte() }, name = "pic.jpg").apply {
            contentId = "img_0"
            contentLocation = "pic.jpg"
        }
        return SendReq(PduBody(mutableListOf(smil, text, image))).apply {
            transactionId = "T42"
            to = listOf(EncodedStringValue("+15551234567"), EncodedStringValue("+442071838750"))
            addCc(EncodedStringValue("friend@example.com"))
            subject = EncodedStringValue("Fotos für dich")
            date = 1_699_999_000L
            priority = PduHeaders.PRIORITY_NORMAL
            deliveryReport = PduHeaders.VALUE_YES
            readReport = PduHeaders.VALUE_NO
            messageClass = "personal"
            expiry = 604_800L
        }
    }

    @Test
    fun `send request with text and image parts and several recipients survives a round trip`() {
        val parsed = parse(compose(sendReq())) as SendReq

        assertEquals("T42", parsed.transactionId)
        assertEquals(PduHeaders.MMS_VERSION_1_2, parsed.mmsVersion)
        assertEquals(PduHeaders.FROM_INSERT_ADDRESS_TOKEN_STR, parsed.from?.text)
        assertEquals(listOf("+15551234567", "+442071838750"), parsed.to.map { it.text })
        assertEquals(listOf("friend@example.com"), parsed.cc.map { it.text })
        assertEquals("Fotos für dich", parsed.subject?.text)
        assertEquals(1_699_999_000L, parsed.date)
        assertEquals(PduHeaders.PRIORITY_NORMAL, parsed.priority)
        assertEquals(PduHeaders.VALUE_YES, parsed.deliveryReport)
        assertEquals(PduHeaders.VALUE_NO, parsed.readReport)
        assertEquals("personal", parsed.messageClass)
        assertEquals(now / 1000 + 604_800, parsed.expiry)
        assertEquals(MmsContentType.MULTIPART_RELATED, parsed.contentType)

        val parts = checkNotNull(parsed.body).parts
        assertEquals(
            listOf(MmsContentType.APP_SMIL, MmsContentType.TEXT_PLAIN, MmsContentType.IMAGE_JPEG),
            parts.map {
                it.contentType
            },
        )
        assertEquals("<0000>", parts[0].contentId)
        assertArrayEquals("<smil><body/></smil>".toByteArray(), parts[0].data)
        assertEquals("<text_0>", parts[1].contentId)
        assertEquals(CharacterSets.UTF_8, parts[1].charset)
        assertEquals("text_0.txt", parts[1].name)
        assertEquals("Grüße ✓", String(checkNotNull(parts[1].data), CharacterSets.charsetOf(parts[1].charset)))
        assertEquals("<img_0>", parts[2].contentId)
        assertEquals("pic.jpg", parts[2].contentLocation)
        assertArrayEquals(ByteArray(300) { it.toByte() }, parts[2].data) // 300 bytes: a two-byte data length.
    }

    @Test
    fun `phone numbers are typed on the wire and email addresses are not`() {
        val bytes = compose(sendReq())
        val wire = String(bytes, Charsets.ISO_8859_1)
        assertEquals(2, "/TYPE=PLMN".toRegex().findAll(wire).count())
        assertEquals(0, "example.com/TYPE".toRegex().findAll(wire).count())
    }

    @Test
    fun `part data is read from its uri when not loaded`() {
        val part = PduPart(MmsContentType.IMAGE_JPEG, name = "p.jpg", dataUri = "content://mms/part/7")
        val request = SendReq(PduBody(mutableListOf(part))).apply {
            transactionId = "T1"
            to = listOf(EncodedStringValue("+15551234567"))
        }
        val bytes = compose(request) { uri ->
            assertEquals("content://mms/part/7", uri)
            "pixels".byteInputStream()
        }
        val parsed = parse(bytes) as SendReq
        assertEquals("pixels", String(checkNotNull(parsed.body).parts.single().data!!))
    }

    @Test
    fun `a message needs a recipient and a transaction id`() {
        assertThrows(MmsException::class.java) { compose(SendReq().apply { transactionId = "T1" }) }
        assertThrows(MmsException::class.java) {
            compose(
                SendReq().apply {
                    transactionId = null
                    to = listOf(EncodedStringValue("+1555"))
                },
            )
        }
    }

    @Test
    fun `an empty body is a bare content type and a zero part count`() {
        val request = SendReq().apply { to = listOf(EncodedStringValue("+15551234567")) }
        val parsed = parse(compose(request)) as SendReq
        assertEquals(0, checkNotNull(parsed.body).size)
    }

    @Test
    fun `notify response has exactly the expected bytes`() {
        val bytes = compose(NotifyRespInd(PduHeaders.MMS_VERSION_1_2, "T1", PduHeaders.STATUS_RETRIEVED))
        val expected = TestBytes()
            .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_NOTIFYRESP_IND)
            .byte(PduHeaders.TRANSACTION_ID).text("T1")
            .byte(PduHeaders.MMS_VERSION, 0x92)
            .byte(PduHeaders.STATUS, PduHeaders.STATUS_RETRIEVED)
            .build()
        assertArrayEquals(expected, bytes)
        assertEquals("T1", (parse(bytes) as NotifyRespInd).transactionId)
    }

    @Test
    fun `acknowledge indication round trips`() {
        val ack = AcknowledgeInd(PduHeaders.MMS_VERSION_1_2, "T7").apply { reportAllowed = PduHeaders.VALUE_NO }
        val parsed = parse(compose(ack)) as AcknowledgeInd
        assertEquals("T7", parsed.transactionId)
        assertEquals(PduHeaders.VALUE_NO, parsed.reportAllowed)
    }

    @Test
    fun `read report round trips`() {
        val report = ReadRecInd(
            EncodedStringValue("+15550001111"),
            "msg-9",
            PduHeaders.MMS_VERSION_1_2,
            PduHeaders.READ_STATUS_READ,
            listOf(EncodedStringValue("+15559876543")),
        ).apply { date = 1_700_000_001L }
        val parsed = parse(compose(report)) as ReadRecInd
        assertEquals("msg-9", parsed.messageId)
        assertEquals("+15550001111", parsed.from?.text)
        assertEquals(listOf("+15559876543"), parsed.to.map { it.text })
        assertEquals(PduHeaders.READ_STATUS_READ, parsed.readStatus)
        assertEquals(1_700_000_001L, parsed.date)
    }

    @Test
    fun `notification indication round trips with its size and location`() {
        val notification = NotificationInd().apply {
            mmsVersion = PduHeaders.MMS_VERSION_1_2
            transactionId = "T3"
            from = EncodedStringValue("+15551234567")
            messageClass = "auto"
            messageSize = 70_000
            expiry = 86_400
            contentLocation = "http://mms.example/3"
        }
        val parsed = parse(compose(notification)) as NotificationInd
        assertEquals("T3", parsed.transactionId)
        assertEquals(70_000L, parsed.messageSize)
        assertEquals(now / 1000 + 86_400, parsed.expiry)
        assertEquals("auto", parsed.messageClass)
        assertEquals("http://mms.example/3", parsed.contentLocation)
    }

    @Test
    fun `PDUs a client never sends are refused`() {
        assertThrows(MmsException::class.java) { compose(DeliveryInd()) }
    }

    @Test
    fun `uintvar and long integer encodings`() {
        fun encodedUintvar(value: Long) = WspWriter().apply { uintvar(value) }.toByteArray().map { it.toInt() and 0xFF }
        assertEquals(listOf(0), encodedUintvar(0))
        assertEquals(listOf(127), encodedUintvar(127))
        assertEquals(listOf(0x81, 0x00), encodedUintvar(128))
        assertEquals(listOf(0x82, 0x2C), encodedUintvar(300))
        assertEquals(listOf(0xFF, 0x7F), encodedUintvar(16383))
        fun encodedLong(value: Long) =
            WspWriter().apply { longInteger(value) }.toByteArray().map { it.toInt() and 0xFF }
        assertEquals(listOf(0), encodedLong(0))
        assertEquals(listOf(1, 0xFF), encodedLong(255))
        assertEquals(listOf(2, 0x01, 0x00), encodedLong(256))
        assertEquals(listOf(4, 0x65, 0, 0, 1), encodedLong(0x65000001))
    }

    @Test
    fun `notification parse is not confused by composed output`() {
        assertNotNull(parse(compose(AcknowledgeInd(PduHeaders.MMS_VERSION_1_2, "T"))))
        assertNull(parse(byteArrayOf()))
    }
}
