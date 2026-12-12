package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.alokdebnath.parlo.core.designsystem.theme.AvatarColorsDark
import io.github.alokdebnath.parlo.core.designsystem.theme.AvatarColorsLight

/**
 * A contact's photo, or the first letter of their name on a colour of its own, or a person glyph
 * for unknown numbers.
 */
@Composable
fun Avatar(name: String?, modifier: Modifier = Modifier, photoUri: String? = null, size: Dp = 44.dp) {
    val initial = name?.firstOrNull { it.isLetter() }?.uppercaseChar()
    val (container, letter) = if (initial != null && photoUri == null) {
        avatarColors(name)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        when {
            photoUri != null -> AsyncImage(
                model = photoUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )

            initial != null -> Text(
                text = initial.toString(),
                fontSize = (size.value * 0.40f).sp,
                fontWeight = FontWeight.Medium,
                color = letter,
            )

            else -> Icon(
                Icons.Filled.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}

/** The muted tile and letter colours (in that order) a name gets when it has no photo. */
@Composable
fun avatarColors(name: String?): Pair<Color, Color> {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val palette = if (dark) AvatarColorsDark else AvatarColorsLight
    return palette[Math.floorMod(name.hashCode(), palette.size)]
}
