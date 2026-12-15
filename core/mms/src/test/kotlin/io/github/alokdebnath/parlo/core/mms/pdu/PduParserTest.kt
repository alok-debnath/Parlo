package io.github.alokdebnath.parlo.core.mms.pdu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PduParserTest {
    private val now = 1_700_000_000_000L

    private fun parse(bytes: ByteArray) = PduParser(bytes) { now }.parse()

    private fun notificationInd() = TestBytes()
        .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND)
        .byte(PduHeaders.TRANSACTION_ID).text("T1234")
        .byte(PduHeaders.MMS_VERSION, 0x92)
        .byte(PduHeaders.FROM).lengthPrefixed {
            byte(PduHeaders.FROM_ADDRESS_PRESENT_TOKEN)
            text("+15551234567/TYPE=PLMN")
        }
        .byte(PduHeaders.MESSAGE_CLASS, PduHeaders.MESSAGE_CLASS_PERSONAL)
        .byte(PduHeaders.MESSAGE_SIZE, 2, 0x04, 0x00)
        .byte(PduHeaders.EXPIRY).lengthPrefixed { byte(PduHeaders.VALUE_RELATIVE_TOKEN, 3, 0x03, 0xF4, 0x80) }
        .byte(PduHeaders.CONTENT_LOCATION).text("http://mms.example/msg?id=1")

    @Test
    fun `notification indication`() {
        val pdu = parse(notificationInd().build()) as NotificationInd
        assertEquals(PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND, pdu.messageType)
        assertEquals("T1234", pdu.transactionId)
        assertEquals(PduHeaders.MMS_VERSION_1_2, pdu.mmsVersion)
        assertEquals("+15551234567", pdu.from?.text) // The /TYPE=PLMN suffix is not part of the number.
        assertEquals("personal", pdu.messageClass)
        assertEquals(1024L, pdu.messageSize)
        assertEquals(now / 1000 + 259_200, pdu.expiry) // Relative expiry becomes absolute.
        assertEquals("http://mms.example/msg?id=1", pdu.contentLocation)
        assertNull(pdu.subject)
    }

    @Test
    fun `notification indication with a subject and an absolute expiry`() {
        val bytes = TestBytes()
            .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND)
            .byte(PduHeaders.TRANSACTION_ID).text("T2")
            .byte(PduHeaders.MMS_VERSION, 0x92)
            .byte(PduHeaders.SUBJECT).text("Hi")
            .byte(PduHeaders.MESSAGE_CLASS).text("custom")
            .byte(PduHeaders.MESSAGE_SIZE, 1, 0x7F)
            .byte(PduHeaders.EXPIRY).lengthPrefixed { byte(PduHeaders.VALUE_ABSOLUTE_TOKEN, 1, 0x64) }
            .byte(PduHeaders.CONTENT_LOCATION).text("http://x/y")
            .build()
        val pdu = parse(bytes) as NotificationInd
        assertEquals("Hi", pdu.subject?.text)
        assertEquals("custom", pdu.messageClass)
        assertEquals(0x64L, pdu.expiry)
    }

    @Test
    fun `an unknown application header does not derail the headers after it`() {
        val bytes = TestBytes()
            .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_ACKNOWLEDGE_IND)
            .text("X-Carrier").text("some value")
            .byte(0xC3, 0x80) // A header code we do not model, with a short-integer value.
            .byte(PduHeaders.TRANSACTION_ID).text("T9")
            .byte(PduHeaders.MMS_VERSION, 0x92)
            .build()
        assertEquals("T9", (parse(bytes) as AcknowledgeInd).transactionId)
    }

    @Test
    fun `delivery indication`() {
        val bytes = TestBytes()
            .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_DELIVERY_IND)
            .byte(PduHeaders.MMS_VERSION, 0x92)
            .byte(PduHeaders.MESSAGE_ID).text("msg-1")
            .byte(PduHeaders.TO).lengthPrefixed {
                byte(0xEA)
                text("+15559876543/TYPE=PLMN")
            }
            .byte(PduHeaders.DATE, 4, 0x65, 0x00, 0x00, 0x01)
            .byte(PduHeaders.STATUS, PduHeaders.STATUS_RETRIEVED)
            .build()
        val pdu = parse(bytes) as DeliveryInd
        assertEquals("msg-1", pdu.messageId)
        assertEquals(listOf("+15559876543"), pdu.to.map { it.text })
        assertEquals(0x65000001L, pdu.date)
        assertEquals(PduHeaders.STATUS_RETRIEVED, pdu.status)
    }

    @Test
    fun `read originator indication`() {
        val bytes = TestBytes()
            .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_READ_ORIG_IND)
            .byte(PduHeaders.MMS_VERSION, 0x92)
            .byte(PduHeaders.MESSAGE_ID).text("msg-2")
            .byte(PduHeaders.TO).lengthPrefixed {
                byte(0xEA)
                text("+15550001111/TYPE=PLMN")
            }
            .byte(PduHeaders.FROM).lengthPrefixed {
                byte(PduHeaders.FROM_ADDRESS_PRESENT_TOKEN)
                text("+15559876543/TYPE=PLMN")
            }
            .byte(PduHeaders.DATE, 1, 0x10)
            .byte(PduHeaders.READ_STATUS, PduHeaders.READ_STATUS_READ)
            .build()
        val pdu = parse(bytes) as ReadOrigInd
        assertEquals("+15559876543", pdu.from?.text)
        assertEquals(listOf("+15550001111"), pdu.to.map { it.text })
        assertEquals(PduHeaders.READ_STATUS_READ, pdu.readStatus)
    }

    @Test
    fun `send confirmation maps an unknown response status to a permanent failure`() {
        val bytes = TestBytes()
            .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_SEND_CONF)
            .byte(PduHeaders.TRANSACTION_ID).text("T5")
            .byte(PduHeaders.MMS_VERSION, 0x92)
            .byte(PduHeaders.RESPONSE_STATUS, 0xB0)
            .byte(PduHeaders.MESSAGE_ID).text("id-5")
            .build()
        val pdu = parse(bytes) as SendConf
        assertEquals(PduHeaders.RESPONSE_STATUS_ERROR_PERMANENT_FAILURE, pdu.responseStatus)
        assertEquals("id-5", pdu.messageId)
    }

    private val related = typeCode(MmsContentType.MULTIPART_RELATED)

    private fun retrieveConf(body: TestBytes.() -> Unit) = TestBytes()
        .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF)
        .byte(PduHeaders.MMS_VERSION, 0x92)
        .byte(PduHeaders.DATE, 1, 0x20)
        .byte(PduHeaders.FROM).lengthPrefixed {
            byte(PduHeaders.FROM_ADDRESS_PRESENT_TOKEN)
            text("+15551234567/TYPE=PLMN")
        }
        .byte(PduHeaders.SUBJECT).lengthPrefixed {
            byte(0xEA)
            text("Voilà")
        }
        .byte(PduHeaders.CONTENT_TYPE)
        .apply(body)
        .build()

    @Test
    fun `retrieve confirmation with a SMIL, text and image part`() {
        val image = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())
        val smil = "<smil/>".toByteArray()
        val text = "héllo ✓".toByteArray()
        val bytes = retrieveConf {
            // The start parameter names the SMIL part, which sits last in the data.
            lengthPrefixed {
                byte(related)
                byte(PartField.DEP_START).text("<smil>")
                byte(PartField.CT_MR_TYPE).text(MmsContentType.APP_SMIL)
            }
            byte(3)
            part(
                {
                    lengthPrefixed { byte(typeCode(MmsContentType.TEXT_PLAIN), PartField.CHARSET, 0xEA) }
                    byte(PartField.CONTENT_LOCATION).text("text_0.txt")
                },
                text,
            )
            part(
                {
                    lengthPrefixed { byte(typeCode(MmsContentType.IMAGE_JPEG), PartField.DEP_NAME).text("pic.jpg") }
                    byte(PartField.CONTENT_ID).byte(0x22).text("<img>")
                },
                image,
            )
            part(
                {
                    lengthPrefixed { text(MmsContentType.APP_SMIL) }
                    byte(PartField.CONTENT_ID).byte(0x22).text("<smil>")
                },
                smil,
            )
        }

        val pdu = parse(bytes) as RetrieveConf
        assertEquals("+15551234567", pdu.from?.text)
        assertEquals("Voilà", pdu.subject?.text)
        assertEquals(0x20L, pdu.date)
        assertEquals(MmsContentType.MULTIPART_RELATED, pdu.contentType)
        val parts = checkNotNull(pdu.body).parts
        assertEquals(3, parts.size)
        assertEquals(MmsContentType.APP_SMIL, parts[0].contentType) // Moved to the front by `start`.
        assertEquals("<smil>", parts[0].contentId)
        assertArrayEquals(smil, parts[0].data)
        assertEquals(MmsContentType.TEXT_PLAIN, parts[1].contentType)
        assertEquals(CharacterSets.UTF_8, parts[1].charset)
        assertEquals("text_0.txt", parts[1].contentLocation)
        assertEquals("héllo ✓", String(checkNotNull(parts[1].data), CharacterSets.charsetOf(parts[1].charset)))
        assertEquals(MmsContentType.IMAGE_JPEG, parts[2].contentType)
        assertEquals("pic.jpg", parts[2].name)
        assertArrayEquals(image, parts[2].data)
    }

    @Test
    fun `part charset given as a name and as a base64 transfer encoding`() {
        val bytes = retrieveConf {
            lengthPrefixed { byte(related) }
            byte(1)
            part(
                {
                    lengthPrefixed { byte(typeCode(MmsContentType.TEXT_PLAIN), PartField.CHARSET).text("us-ascii") }
                    text(PartField.CONTENT_TRANSFER_ENCODING).text("base64")
                    byte(PartField.CONTENT_LOCATION).text("a.txt")
                },
                "aGVsbG8=".toByteArray(),
            )
        }
        val part = checkNotNull((parse(bytes) as RetrieveConf).body).parts.single()
        assertEquals(CharacterSets.US_ASCII, part.charset)
        assertEquals("base64", part.contentTransferEncoding)
        assertEquals("hello", String(checkNotNull(part.data), Charsets.US_ASCII))
    }

    @Test
    fun `quoted-printable part and disposition with a file name`() {
        val bytes = retrieveConf {
            lengthPrefixed { byte(related) }
            byte(1)
            part(
                {
                    lengthPrefixed { byte(typeCode(MmsContentType.TEXT_PLAIN)) }
                    text(PartField.CONTENT_TRANSFER_ENCODING).text("Quoted-Printable")
                    byte(PartField.CONTENT_DISPOSITION).lengthPrefixed {
                        byte(PartField.DISPOSITION_ATTACHMENT, PartField.FILENAME).text("note.txt")
                    }
                },
                "caf=C3=A9".toByteArray(),
            )
        }
        val part = checkNotNull((parse(bytes) as RetrieveConf).body).parts.single()
        assertEquals("café", String(checkNotNull(part.data), Charsets.UTF_8))
        assertEquals("attachment", part.contentDisposition)
        assertEquals("note.txt", part.filename)
    }

    @Test
    fun `a part with no name gets a generated location`() {
        val bytes = retrieveConf {
            lengthPrefixed { byte(related) }
            byte(1)
            part({ lengthPrefixed { byte(typeCode(MmsContentType.TEXT_PLAIN)) } }, "x".toByteArray())
        }
        assertEquals(now.toString(8), checkNotNull((parse(bytes) as RetrieveConf).body).parts.single().contentLocation)
    }

    @Test
    fun `retrieve confirmation with a failed status has no body`() {
        val bytes = TestBytes()
            .byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF)
            .byte(PduHeaders.MMS_VERSION, 0x92)
            .byte(PduHeaders.DATE, 1, 0x20)
            .byte(PduHeaders.RETRIEVE_STATUS, PduHeaders.RETRIEVE_STATUS_ERROR_PERMANENT_MESSAGE_NOT_FOUND)
            .byte(PduHeaders.CONTENT_TYPE, typeCode(MmsContentType.MULTIPART_MIXED))
            .build()
        val pdu = parse(bytes) as RetrieveConf
        assertEquals(PduHeaders.RETRIEVE_STATUS_ERROR_PERMANENT_MESSAGE_NOT_FOUND, pdu.retrieveStatus)
        assertNull(pdu.body)
    }

    @Test
    fun `bad input gives null and never throws`() {
        val good = notificationInd().build()
        assertNull(parse(ByteArray(0)))
        assertNull(parse(byteArrayOf(1, 2, 3)))
        for (cut in good.indices) parse(good.copyOf(cut)) // Every truncation is handled.
        assertNotNull(parse(good))
        // A message type that is not supported.
        assertNull(parse(TestBytes().byte(PduHeaders.MESSAGE_TYPE, PduHeaders.MESSAGE_TYPE_FORWARD_REQ).build()))
        // An out-of-range octet value.
        assertNull(
            parse(
                TestBytes().byte(
                    PduHeaders.MESSAGE_TYPE,
                    PduHeaders.MESSAGE_TYPE_ACKNOWLEDGE_IND,
                    PduHeaders.PRIORITY,
                    0x10,
                ).build(),
            ),
        )
        // A retrieve confirmation whose content type is not multipart.
        assertNull(
            parse(
                retrieveConf {
                    byte(typeCode(MmsContentType.TEXT_PLAIN))
                    byte(0)
                },
            ),
        )
    }

    @Test
    fun `truncated part data is kept as far as it goes`() {
        val bytes = retrieveConf {
            lengthPrefixed { byte(related) }
            byte(1)
            val header = TestBytes().lengthPrefixed {
                byte(typeCode(MmsContentType.TEXT_PLAIN))
            }.byte(PartField.CONTENT_LOCATION).text("a").build()
            byte(header.size, 100)
            raw(header)
            raw("short".toByteArray())
        }
        assertEquals(
            "short",
            String(checkNotNull(checkNotNull((parse(bytes) as RetrieveConf).body).parts.single().data)),
        )
    }
}
