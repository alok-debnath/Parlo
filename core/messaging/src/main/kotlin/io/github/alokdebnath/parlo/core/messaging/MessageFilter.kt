package io.github.alokdebnath.parlo.core.messaging

/** A kind of message the search can list on its own, whatever its text. */
enum class MessageFilter { Starred, Images, Videos, Links, Places }

/** Finds links and map places in message text. */
object MessageLinks {
    private val link = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)

    private const val PLACE_HOSTS =
        """maps\.google\.[a-z.]+|google\.[a-z.]+/maps|goo\.gl/maps|maps\.app\.goo\.gl|maps\.apple\.com|""" +
            """openstreetmap\.org|osm\.org"""
    private val place = Regex(
        """(?:^|[^\w.])geo:-?\d|(?:^|[^\w./])(?:https?://)?(?:www\.)?(?:$PLACE_HOSTS)(?=[/?#\s]|$)""",
        RegexOption.IGNORE_CASE,
    )

    /** SQL LIKE patterns that every text [hasPlace] accepts matches, to narrow a query before the exact check. */
    internal val PLACE_LIKES = listOf(
        "%geo:%",
        "%maps.google.%",
        "%google.%/maps%",
        "%goo.gl/maps%",
        "%maps.app.goo.gl%",
        "%maps.apple.com%",
        "%openstreetmap.org%",
        "%osm.org%",
    )

    internal val LINK_LIKES = listOf("%://%", "%www.%")

    fun hasLink(text: String): Boolean = link.containsMatchIn(text)

    fun hasPlace(text: String): Boolean = place.containsMatchIn(text)
}
