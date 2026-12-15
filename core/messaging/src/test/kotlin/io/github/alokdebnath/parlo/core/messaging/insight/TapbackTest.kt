package io.github.alokdebnath.parlo.core.messaging.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TapbackTest {
    private val heart = "❤️"
    private val like = "👍"
    private val dislike = "👎"
    private val laugh = "😂"
    private val bang = "‼️"
    private val question = "❓"

    @Test
    fun `added reactions`() {
        val cases = listOf(
            "Loved “See you at 8”" to heart,
            "Liked “See you at 8”" to like,
            "Disliked “See you at 8”" to dislike,
            "Laughed at “See you at 8”" to laugh,
            "Emphasized “See you at 8”" to bang,
            "Questioned “See you at 8”" to question,
            "Loved \"See you at 8\"" to heart,
            "liked “See you at 8”" to like,
        )
        cases.forEach { (body, emoji) ->
            assertEquals(body, Tapback(emoji, TapbackAction.Added, "See you at 8", false), parseTapback(body))
        }
    }

    @Test
    fun `removed reactions`() {
        val cases = listOf(
            "Removed a like from “hi”" to like,
            "Removed a heart from “hi”" to heart,
            "Removed a dislike from “hi”" to dislike,
            "Removed a laugh from “hi”" to laugh,
            "Removed an exclamation from “hi”" to bang,
            "Removed a question mark from \"hi\"" to question,
        )
        cases.forEach { (body, emoji) ->
            assertEquals(body, Tapback(emoji, TapbackAction.Removed, "hi", false), parseTapback(body))
        }
    }

    @Test
    fun `emoji reactions`() {
        assertEquals(Tapback("😮", TapbackAction.Added, "wow", false), parseTapback("Reacted 😮 to “wow”"))
        assertEquals(Tapback("😮", TapbackAction.Removed, "wow", false), parseTapback("Removed 😮 from “wow”"))
    }

    @Test
    fun `truncated quotes keep the text and set the flag`() {
        val t = parseTapback("Loved “I will be there by around seven thirty so…”")!!
        assertEquals("I will be there by around seven thirty so", t.quoted)
        assertTrue(t.truncated)
    }

    @Test
    fun `quotes inside the text and line breaks survive`() {
        assertEquals("He said \"yes\"\nok", parseTapback("Liked “He said \"yes\"\nok”")!!.quoted)
    }

    @Test
    fun `reactions to attachments have no quoted text`() {
        assertEquals(Tapback(like, TapbackAction.Added, null, false), parseTapback("Liked an image"))
        assertEquals(Tapback(heart, TapbackAction.Added, null, false), parseTapback("Loved a voice message"))
        assertEquals(Tapback(like, TapbackAction.Removed, null, false), parseTapback("Removed a like from a photo"))
    }

    @Test
    fun `ordinary text is not a tapback`() {
        listOf(
            "Loved it!",
            "Liked your photo yesterday",
            "I Loved “Inception” so much",
            "Reacted to your message",
            "Reacted hello to \"x\"",
            "Removed the file",
            "",
        ).forEach { assertNull(it, parseTapback(it)) }
    }
}
