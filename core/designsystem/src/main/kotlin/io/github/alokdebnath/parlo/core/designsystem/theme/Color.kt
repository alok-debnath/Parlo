package io.github.alokdebnath.parlo.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * Parlo's own palette. Calm grouped backgrounds with white (or near-black) cards, as in iOS and
 * One UI, and one clear blue accent. Every text colour keeps at least 4.5:1 contrast against the
 * surfaces it sits on, and secondary text stays clearly lighter than primary text.
 */

/** Ending a call, recording, missed calls and destructive actions. */
val ParloRed = Color(0xFFFF3B30)

/** Answering a call. Dark enough for a white icon on it (4.2:1). */
val ParloGreen = Color(0xFF1E8E4A)

/** Text-safe reds: [ParloRed] is for fills, these for text on light and dark surfaces. */
internal val RedText = Color(0xFFD70015)
internal val RedTextDark = Color(0xFFFF6961)

private val Blue = Color(0xFF0066E0)
private val BlueDark = Color(0xFF5AA0FF)

internal val ParloLight: ColorScheme = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF001A43),
    secondary = Color(0xFF5856D6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E4FF),
    onSecondaryContainer = Color(0xFF15134F),
    tertiary = Color(0xFF1E8E4A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6F5DF),
    onTertiaryContainer = Color(0xFF00391A),
    error = RedText,
    onError = Color.White,
    errorContainer = Color(0xFFFFE0DE),
    onErrorContainer = Color(0xFF41000A),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF111114),
    surface = Color(0xFFF2F2F7),
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFE4E4EA),
    onSurfaceVariant = Color(0xFF5A5A66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F8FB),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEAEAF0),
    surfaceContainerHighest = Color(0xFFE0E0E8),
    outline = Color(0xFF8E8E99),
    outlineVariant = Color(0xFFD9D9E0),
    inverseSurface = Color(0xFF2C2C30),
    inverseOnSurface = Color(0xFFF2F2F7),
    inversePrimary = BlueDark,
    scrim = Color.Black,
)

internal val ParloDark: ColorScheme = darkColorScheme(
    primary = BlueDark,
    onPrimary = Color(0xFF00214F),
    primaryContainer = Color(0xFF0B3D86),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = Color(0xFF9D9BFF),
    onSecondary = Color(0xFF1C1A63),
    secondaryContainer = Color(0xFF34318C),
    onSecondaryContainer = Color(0xFFE5E4FF),
    tertiary = Color(0xFF5BD884),
    onTertiary = Color(0xFF00391A),
    tertiaryContainer = Color(0xFF0E5A2E),
    onTertiaryContainer = Color(0xFFD6F5DF),
    error = RedTextDark,
    onError = Color(0xFF41000A),
    errorContainer = Color(0xFF6B0C12),
    onErrorContainer = Color(0xFFFFE0DE),
    background = Color.Black,
    onBackground = Color(0xFFF5F5F7),
    surface = Color.Black,
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF2C2C30),
    onSurfaceVariant = Color(0xFFA8A8B3),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF111113),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
    outline = Color(0xFF6E6E78),
    outlineVariant = Color(0xFF38383C),
    inverseSurface = Color(0xFFF2F2F7),
    inverseOnSurface = Color(0xFF1C1C1E),
    inversePrimary = Blue,
    scrim = Color.Black,
)

/**
 * Letter-avatar colours: soft tints with a strong letter in the same hue, picked by name so a
 * person keeps their colour everywhere.
 */
internal val AvatarColorsLight = listOf(
    Color(0xFFDCE8FF) to Color(0xFF0B4FB3),
    Color(0xFFE5E4FF) to Color(0xFF3B39A8),
    Color(0xFFD6F5DF) to Color(0xFF146B37),
    Color(0xFFFFE7CC) to Color(0xFF9A4A00),
    Color(0xFFFFDEE3) to Color(0xFFAD1F3A),
    Color(0xFFD5F3F5) to Color(0xFF0B6670),
    Color(0xFFF0DEFA) to Color(0xFF7A2C9E),
    Color(0xFFFFF0C2) to Color(0xFF7A5A00),
)

internal val AvatarColorsDark = listOf(
    Color(0xFF173B73) to Color(0xFFBCD4FF),
    Color(0xFF2E2C78) to Color(0xFFD3D2FF),
    Color(0xFF12482A) to Color(0xFFB4EBC6),
    Color(0xFF5A3208) to Color(0xFFFFD3A3),
    Color(0xFF64182A) to Color(0xFFFFC3CD),
    Color(0xFF0C4950) to Color(0xFFB4EEF2),
    Color(0xFF4E1F66) to Color(0xFFEBC9FA),
    Color(0xFF4F3D00) to Color(0xFFFFE699),
)
