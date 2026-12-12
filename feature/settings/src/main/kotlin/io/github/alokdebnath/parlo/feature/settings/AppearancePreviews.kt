package io.github.alokdebnath.parlo.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloDark
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloLight
import io.github.alokdebnath.parlo.core.model.DarkMode
import io.github.alokdebnath.parlo.core.model.ThemeStyle

/** The colours of one drawn screen: page, card, text lines, accent and a few palette swatches. */
private class MockPalette(
    val page: Color,
    val card: Color,
    val ink: Color,
    val accent: Color,
    val swatches: List<Color>,
)

/** The palette as the app itself draws it, read from the theme so the previews never drift from it. */
private fun ColorScheme.mock() = MockPalette(
    page = background,
    card = surfaceContainer,
    ink = outline,
    accent = primary,
    swatches = listOf(primary, secondary, tertiary),
)

private val ParloLightMock = ParloLight.mock()
private val ParloDarkMock = ParloDark.mock()

// Wallpaper colours vary by phone; this is one soft example.
private val WallpaperLight = MockPalette(
    page = Color(0xFFF7F0EC),
    card = Color(0xFFFFFBF8),
    ink = Color(0xFF9A8E8A),
    accent = Color(0xFF6F9C8D),
    swatches = listOf(Color(0xFFC9877B), Color(0xFF6F9C8D), Color(0xFF9A8CC4)),
)

@Composable
private fun ScreenMock(palette: MockPalette, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().background(palette.page).padding(horizontal = 6.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.width(22.dp).height(5.dp).clip(CircleShape).background(palette.ink))
        Box(Modifier.height(3.dp))
        repeat(2) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(palette.card).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.width(26.dp).height(3.dp).clip(CircleShape).background(palette.ink))
                Box(Modifier.width(16.dp).height(3.dp).clip(CircleShape).background(palette.ink.copy(alpha = 0.5f)))
            }
        }
        Box(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            palette.swatches.forEach { Box(Modifier.size(8.dp).clip(CircleShape).background(it)) }
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(palette.accent))
    }
}

/** Parlo's own muted palette beside colours taken from the wallpaper. */
@Composable
internal fun ThemeStylePreview(style: ThemeStyle) {
    ScreenMock(if (style == ThemeStyle.Classic) ParloLightMock else WallpaperLight)
}

/** A phone in light, in dark, or split down the middle when it follows the system. */
@Composable
internal fun DarkModePreview(mode: DarkMode) {
    when (mode) {
        DarkMode.Light -> ScreenMock(ParloLightMock)

        DarkMode.Dark -> ScreenMock(ParloDarkMock)

        DarkMode.System -> Box(Modifier.fillMaxSize()) {
            ScreenMock(ParloLightMock)
            ScreenMock(
                ParloDarkMock,
                Modifier.drawWithContent {
                    clipRect(left = size.width / 2f) { this@drawWithContent.drawContent() }
                },
            )
        }
    }
}
