package io.github.alokdebnath.parlo.core.messaging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageLinksTest {
    @Test
    fun `finds web links`() {
        assertTrue(MessageLinks.hasLink("see https://example.com/a?b=1 now"))
        assertTrue(MessageLinks.hasLink("go to www.example.com"))
        assertFalse(MessageLinks.hasLink("no link here, just 3.5 and a.b"))
    }

    @Test
    fun `finds map places`() {
        listOf(
            "meet at geo:12.97,77.59",
            "https://maps.google.com/?q=12,77",
            "https://www.google.com/maps/place/Home",
            "https://goo.gl/maps/abc",
            "maps.app.goo.gl/xyz",
            "http://maps.apple.com/?ll=1,2",
            "https://www.openstreetmap.org/#map=15/1/2",
            "https://osm.org/go/abc",
        ).forEach { assertTrue(it, MessageLinks.hasPlace(it)) }
    }

    @Test
    fun `ignores other links and look-alikes`() {
        listOf(
            "https://example.com/maps",
            "https://notosm.org/x",
            "https://google.com/search?q=maps",
            "the geo: tag",
        ).forEach { assertFalse(it, MessageLinks.hasPlace(it)) }
    }
}
