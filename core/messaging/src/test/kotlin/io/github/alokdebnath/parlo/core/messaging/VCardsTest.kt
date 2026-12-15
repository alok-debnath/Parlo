package io.github.alokdebnath.parlo.core.messaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VCardsTest {
    @Test
    fun `a built card reads back`() {
        val card = VCards.build("Asha; Rao, Jr", listOf("+91 98765 43210", "080 1234"), listOf("asha@example.com"))
        assertEquals(
            VCardContact("Asha; Rao, Jr", listOf("+91 98765 43210", "080 1234"), listOf("asha@example.com")),
            VCards.parse(card),
        )
    }

    @Test
    fun `the name comes from N when FN is missing`() {
        val card = "BEGIN:VCARD\nVERSION:2.1\nN:Rao;Asha;K;;\nTEL;CELL:12345\nEND:VCARD"
        assertEquals(VCardContact("Asha K Rao", listOf("12345"), emptyList()), VCards.parse(card))
    }

    @Test
    fun `grouped and folded lines are read`() {
        val card = "BEGIN:VCARD\r\nitem1.TEL;TYPE=HOME:98\r\n 765\r\nFN:Ravi\r\nEND:VCARD\r\n"
        assertEquals(VCardContact("Ravi", listOf("98765"), emptyList()), VCards.parse(card))
    }

    @Test
    fun `text that is no card reads as nothing`() {
        assertNull(VCards.parse("hello there"))
    }

    @Test
    fun `quoted-printable values are decoded`() {
        val card = "BEGIN:VCARD\nVERSION:2.1\n" +
            "FN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:Ren=C3=A9 =\n=C3=89mile\n" +
            "TEL;CELL:12345\nEND:VCARD"
        assertEquals(VCardContact("Ren\u00e9 \u00c9mile", listOf("12345"), emptyList()), VCards.parse(card))
    }
}
