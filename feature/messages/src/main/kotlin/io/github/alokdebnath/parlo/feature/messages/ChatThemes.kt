package io.github.alokdebnath.parlo.feature.messages

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** The fill of the bubbles I send, and the colour of the text on it. */
internal data class BubbleColors(val bubble: Color, val onBubble: Color)

/**
 * A colour for the bubbles I send, set per conversation. Like the app's own primary, each theme
 * is a deep tone with white text in the light palette and a pale tone with dark text in the dark
 * one, so the bubble reads on the page, cards and raised buttons and its text reads on it:
 * `ChatThemesTest` holds every theme to that, in both palettes. The Default theme (null) takes
 * the app's accent, which follows the wallpaper colours when those are on.
 */
internal class ChatTheme(val nameRes: Int, val light: BubbleColors, val dark: BubbleColors) {
    fun colors(dark: Boolean): BubbleColors = if (dark) this.dark else light
}

internal object ChatThemes {
    private fun theme(name: Int, light: Long, dark: Long, onDark: Long) = ChatTheme(
        name,
        BubbleColors(Color(light), Color.White),
        BubbleColors(Color(dark), Color(onDark)),
    )

    /** The choices after Default; a conversation stores the 1-based position of its theme. */
    val all: List<ChatTheme> = listOf(
        theme(R.string.feature_messages_theme_blue, 0xFF2C5AA0, 0xFFA9C6F2, 0xFF102A4F),
        theme(R.string.feature_messages_theme_green, 0xFF2A7045, 0xFFA5D8B5, 0xFF0C3A1D),
        theme(R.string.feature_messages_theme_orange, 0xFF9A4A0B, 0xFFF2C08F, 0xFF4A2300),
        theme(R.string.feature_messages_theme_rose, 0xFFA8334F, 0xFFF0B1C3, 0xFF52122A),
        theme(R.string.feature_messages_theme_purple, 0xFF74449F, 0xFFD3BAF0, 0xFF2F1650),
        theme(R.string.feature_messages_theme_teal, 0xFF1B6E74, 0xFF9ADADD, 0xFF04373B),
        theme(R.string.feature_messages_theme_graphite, 0xFF54575F, 0xFFC9CBD3, 0xFF23252B),
    )

    /** The theme stored as [index], or null (Default) when there is none or it is unknown. */
    fun byIndex(index: Int?): ChatTheme? = index?.let { all.getOrNull(it - 1) }
}

/** The colours of my bubbles in the conversation whose stored theme is [index]. */
@Composable
internal fun chatBubbleColors(index: Int?): BubbleColors {
    val scheme = MaterialTheme.colorScheme
    val theme = ChatThemes.byIndex(index) ?: return BubbleColors(scheme.primary, scheme.onPrimary)
    return theme.colors(dark = scheme.background.luminance() < DARK_PAGE_LUMINANCE)
}

private const val DARK_PAGE_LUMINANCE = 0.5f

/** [content] with the conversation's bubble colour as the accent (the send arrow, links), unless that is the app's own. */
@Composable
internal fun WithBubbleAccent(colors: BubbleColors, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (colors.bubble == scheme.primary) {
        content()
        return
    }
    val themed = remember(scheme, colors) { scheme.copy(primary = colors.bubble, onPrimary = colors.onBubble) }
    MaterialTheme(
        colorScheme = themed,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content,
    )
}
