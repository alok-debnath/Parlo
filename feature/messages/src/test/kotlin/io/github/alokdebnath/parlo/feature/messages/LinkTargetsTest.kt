package io.github.alokdebnath.parlo.feature.messages

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkTargetsTest {
    // A Sunday.
    private val today = LocalDate.of(2026, 12, 13)

    private fun links(text: String, monthFirst: Boolean = false) = findLinks(text, today, monthFirst)

    private fun targets(text: String) = links(text).map { it.target }

    private fun slice(text: String) = links(text).map { text.substring(it.start, it.end) }

    private fun date(year: Int, month: Int, day: Int, hour: Int? = null, minute: Int = 0) =
        LinkTarget.Date(LocalDateTime.of(year, month, day, hour ?: 0, minute), allDay = hour == null)

    @Test
    fun `web addresses and emails`() {
        assertEquals(
            listOf(LinkTarget.Web("https://example.com/a?b=1")),
            targets("See https://example.com/a?b=1."),
        )
        assertEquals(listOf(LinkTarget.Web("https://bit.ly/3xYz")), targets("pay at bit.ly/3xYz now"))
        assertEquals(listOf(LinkTarget.Email("ann@mail.example.in")), targets("write ann@mail.example.in today"))
        // The email's domain isn't a second link.
        assertEquals(1, links("ann@example.com").size)
    }

    @Test
    fun `indian and toll free phone numbers`() {
        assertEquals(listOf(LinkTarget.Phone("+919876543210")), targets("call +91 98765 43210"))
        assertEquals(listOf(LinkTarget.Phone("9876543210")), targets("call me on 9876543210."))
        assertEquals(listOf(LinkTarget.Phone("918765432109")), targets("91 87654 32109"))
        assertEquals(listOf(LinkTarget.Phone("18001234567")), targets("Toll free 1800 123 4567"))
        assertEquals(listOf(LinkTarget.Phone("1800123456")), targets("helpline 1800-123-456"))
        assertEquals(listOf(LinkTarget.Phone("08012345678")), targets("office 08012345678"))
        assertEquals(listOf(LinkTarget.Phone("4155552671")), targets("(415) 555-2671"))
    }

    @Test
    fun `a number after the phone number is left out of it`() {
        assertEquals(listOf("9876543210"), slice("call 9876543210 2 times"))
    }

    @Test
    fun `codes, amounts and account numbers are not phone numbers`() {
        for (text in listOf(
            "Your OTP is 482913. Do not share.",
            "OTP 4829",
            "Rs 12,345.00 debited from A/c XX1234",
            "Rs.9876543210 credited",
            "INR 98765432",
            "A/c no 9876543210 debited",
            "Ref no. 9876543210",
            "UTR 123456789012",
            "Balance 1234567890123",
            "Order 12345678",
        )) {
            assertTrue("$text -> ${targets(text)}", targets(text).isEmpty())
        }
    }

    @Test
    fun `dates with a month name`() {
        assertEquals(listOf(date(2026, 12, 13)), targets("Due 13 Dec"))
        assertEquals(listOf(date(2026, 12, 13)), targets("Due 13th December, thanks"))
        assertEquals(listOf(date(2027, 1, 9)), targets("on Jan 9, 2027"))
        assertEquals(listOf("13 Dec 2026"), slice("on 13 Dec 2026 ok"))
        assertEquals(listOf(date(2026, 12, 15, 17)), targets("Dec 15 at 5 PM"))
        assertEquals(listOf("Dec 15 at 5 PM"), slice("meet Dec 15 at 5 PM sharp"))
        assertEquals(listOf(date(2026, 12, 15, 17, 30)), targets("15 Dec, 17:30"))
        assertEquals(listOf(date(2026, 12, 15, 9, 5)), targets("15 Dec 9:05 am"))
    }

    @Test
    fun `a month name without a year picks the coming one`() {
        assertEquals(listOf(date(2027, 1, 5)), findLinks("see you Jan 5", LocalDate.of(2026, 12, 30)).map { it.target })
        // Not long ago: still this year.
        assertEquals(listOf(date(2026, 12, 1)), targets("paid on 1 Dec"))
        assertEquals(listOf(date(2027, 3, 10)), findLinks("due 10 Mar", LocalDate.of(2026, 12, 20)).map { it.target })
    }

    @Test
    fun `numeric dates are day first`() {
        assertEquals(listOf(date(2026, 12, 13)), targets("on 2026-12-13"))
        assertEquals(listOf(date(2026, 12, 13, 17, 30)), targets("2026-12-13T17:30"))
        assertEquals(listOf(date(2026, 12, 13)), targets("on 13/12/2026"))
        assertEquals(listOf(date(2026, 12, 13)), targets("on 13-12-26"))
        // Month 13 isn't a month.
        assertTrue(targets("on 12/13/2026").isEmpty())
    }

    @Test
    fun `numeric dates follow the locale order`() {
        assertEquals(listOf(date(2026, 12, 13)), links("on 12/13/2026", monthFirst = true).map { it.target })
        assertEquals(listOf(date(2026, 3, 4)), links("on 3/4/2026", monthFirst = true).map { it.target })
        assertEquals(listOf(date(2026, 4, 3)), links("on 3/4/2026").map { it.target })
        assertTrue(localeIsMonthFirst(java.util.Locale.US))
        assertTrue(!localeIsMonthFirst(java.util.Locale.UK))
        assertTrue(!localeIsMonthFirst(java.util.Locale("en", "IN")))
    }

    @Test
    fun `a lowercase may is a word unless a time or year follows`() {
        assertTrue(targets("you may 10 times").isEmpty())
        assertTrue(targets("10 may be late").isEmpty())
        assertEquals(listOf(date(2027, 5, 10)), targets("May 10"))
        assertEquals(listOf(date(2027, 5, 10, 17)), targets("may 10 at 5pm"))
        assertEquals(listOf(date(2027, 5, 10)), targets("may 10 2027"))
    }

    @Test
    fun `bare hosts that end like words need a path or www`() {
        for (text in listOf("Thanks.me", "please log.in", "ok.co", "try this.app")) {
            assertTrue("$text -> ${targets(text)}", targets(text).isEmpty())
        }
        assertEquals(listOf(LinkTarget.Web("https://example.in/x")), targets("see example.in/x"))
        assertEquals(listOf(LinkTarget.Web("https://www.x.in")), targets("see www.x.in"))
        assertEquals(listOf(LinkTarget.Web("https://example.com")), targets("see example.com"))
    }

    @Test
    fun `an account cue only counts as a whole word`() {
        assertEquals(listOf(LinkTarget.Phone("9876543210")), targets("paid 9876543210"))
        assertEquals(listOf(LinkTarget.Phone("9876543210")), targets("valid 9876543210"))
        assertEquals(listOf(LinkTarget.Phone("9876543210")), targets("Mac 9876543210"))
        assertTrue(targets("ID: 9876543210").isEmpty())
    }

    @Test
    fun `relative days need a time`() {
        assertEquals(listOf(date(2026, 12, 14, 17)), targets("tomorrow 5pm"))
        assertEquals(listOf(date(2026, 12, 13, 20, 30)), targets("today at 8:30 PM"))
        assertEquals(listOf(date(2026, 12, 18, 15)), targets("on Friday at 3 PM"))
        assertEquals(listOf(date(2026, 12, 20, 9)), targets("next Sunday 9am"))
        assertTrue(targets("I will call tomorrow").isEmpty())
        assertTrue(targets("see you on Friday").isEmpty())
    }

    @Test
    fun `an impossible date is not a link`() {
        assertTrue(targets("on 31 Feb").isEmpty())
        assertTrue(targets("on 2026-13-40").isEmpty())
    }

    @Test
    fun `numbers that are only numbers stay plain`() {
        assertTrue(targets("5 PM").isEmpty())
        assertTrue(targets("1,23,456.78 and 99.5%").isEmpty())
        assertTrue(targets("your code is 123456, valid 10 mins").isEmpty())
    }

    @Test
    fun `links keep their order and never overlap`() {
        val text = "Call 9876543210 or mail a@b.com by 14 Dec 4pm, see www.x.in/p"
        val found = links(text)
        assertEquals(
            listOf(
                LinkTarget.Phone("9876543210"),
                LinkTarget.Email("a@b.com"),
                date(2026, 12, 14, 16),
                LinkTarget.Web("https://www.x.in/p"),
            ),
            found.map { it.target },
        )
        assertTrue(found.zipWithNext().all { (a, b) -> a.end <= b.start })
    }
}
