package io.github.alokdebnath.parlo.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * Parlo's own palette, muted the way One UI's is: soft grey pages with white (or near-black)
 * cards, one quiet blue-grey accent, and colour used sparingly. Greens and reds are softened and
 * kept for calling, ending and missed calls. Text keeps at least 4.5:1 contrast without harsh
 * pure black-on-white.
 */

/** Ending a call, recording, missed calls and destructive actions. */
val ParloRed = Color(0xFFE5534B)

/** Answering a call and outgoing calls. A white icon on it reads at about 3.6:1, fine for icons. */
val ParloGreen = Color(0xFF2E9A5A)

/**
 * The message action's icon colour, as One UI paints it (calls use [ParloGreen]). Deep enough to
 * read at 3:1 on a grey button in light mode and bright enough on dark ones.
 */
val ActionBlue = Color(0xFF1F80E0)

/** WhatsApp green, deepened like [ActionBlue] so the icon reads on light grey buttons. */
val ActionWhatsApp = Color(0xFF1B984E)

/** The recording mark and other reds on the dark call screen. */
val ParloRedOnDark = Color(0xFFFF7A70)

/** Text-safe reds: [ParloRed] is for fills, these for text on light and dark surfaces. */
internal val RedText = Color(0xFFB83E37)
internal val RedTextDark = Color(0xFFEB8A84)

private val Blue = Color(0xFF4A5E96)
private val BlueDark = Color(0xFFAEBBE6)

val ParloLight: ColorScheme = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E6F2),
    onPrimaryContainer = Color(0xFF1F2A47),
    secondary = Color(0xFF5E6273),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E7EE),
    onSecondaryContainer = Color(0xFF1C1E27),
    tertiary = Color(0xFF2E9A5A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6F5DF),
    onTertiaryContainer = Color(0xFF00391A),
    error = RedText,
    onError = Color.White,
    errorContainer = Color(0xFFFFE0DE),
    onErrorContainer = Color(0xFF41000A),
    background = Color(0xFFEFEFF2),
    onBackground = Color(0xFF1C1C1F),
    surface = Color(0xFFF4F4F6),
    onSurface = Color(0xFF1C1C1F),
    surfaceVariant = Color(0xFFE6E6EB),
    onSurfaceVariant = Color(0xFF65656E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFB),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEDEDF1),
    surfaceContainerHighest = Color(0xFFE4E4E9),
    // Raised on the page, and the colour of dialogs, sheets and menus: see Backdrop.
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDCDCE1),
    outline = Color(0xFF8E8E99),
    outlineVariant = Color(0xFFD9D9E0),
    inverseSurface = Color(0xFF2C2C30),
    inverseOnSurface = Color(0xFFF2F2F7),
    inversePrimary = BlueDark,
    scrim = Color.Black,
)

val ParloDark: ColorScheme = darkColorScheme(
    primary = BlueDark,
    onPrimary = Color(0xFF1A2442),
    primaryContainer = Color(0xFF2E3448),
    onPrimaryContainer = Color(0xFFDDE2F3),
    secondary = Color(0xFFB9BBC8),
    onSecondary = Color(0xFF24262F),
    secondaryContainer = Color(0xFF2C2E36),
    onSecondaryContainer = Color(0xFFE2E3EA),
    tertiary = Color(0xFF7CC99A),
    onTertiary = Color(0xFF00391A),
    tertiaryContainer = Color(0xFF0E5A2E),
    onTertiaryContainer = Color(0xFFD6F5DF),
    error = RedTextDark,
    onError = Color(0xFF41000A),
    errorContainer = Color(0xFF6B0C12),
    onErrorContainer = Color(0xFFFFE0DE),
    background = Color(0xFF050506),
    onBackground = Color(0xFFE8E8EC),
    surface = Color(0xFF050506),
    onSurface = Color(0xFFE8E8EC),
    surfaceVariant = Color(0xFF2A2A2F),
    onSurfaceVariant = Color(0xFF9A9AA4),
    surfaceContainerLowest = Color(0xFF050506),
    surfaceContainerLow = Color(0xFF111113),
    surfaceContainer = Color(0xFF18181B),
    surfaceContainerHigh = Color(0xFF242428),
    surfaceContainerHighest = Color(0xFF303035),
    surfaceBright = Color(0xFF242428),
    surfaceDim = Color(0xFF050506),
    outline = Color(0xFF6E6E78),
    outlineVariant = Color(0xFF38383C),
    inverseSurface = Color(0xFFF2F2F7),
    inverseOnSurface = Color(0xFF1C1C1E),
    inversePrimary = Blue,
    scrim = Color.Black,
)

/**
 * Letter-avatar colours: quiet tints with a muted letter in the same hue, picked by name so a
 * person keeps their colour everywhere. Kept close to grey on purpose; colour is a hint, not a
 * decoration.
 */
internal val AvatarColorsLight = listOf(
    Color(0xFFE6E9F0) to Color(0xFF4E5A74),
    Color(0xFFECE7F0) to Color(0xFF675874),
    Color(0xFFE5ECE7) to Color(0xFF4D6656),
    Color(0xFFEFEAE3) to Color(0xFF6C604E),
    Color(0xFFEFE6E7) to Color(0xFF72585C),
    Color(0xFFE3ECEC) to Color(0xFF4A6768),
)

internal val AvatarColorsDark = listOf(
    Color(0xFF2A2F3A) to Color(0xFFC3CBDB),
    Color(0xFF322C37) to Color(0xFFD1C4D9),
    Color(0xFF29322C) to Color(0xFFC1D2C6),
    Color(0xFF35302A) to Color(0xFFD7CCBB),
    Color(0xFF362B2D) to Color(0xFFD9C3C6),
    Color(0xFF283233) to Color(0xFFBDD3D3),
)
