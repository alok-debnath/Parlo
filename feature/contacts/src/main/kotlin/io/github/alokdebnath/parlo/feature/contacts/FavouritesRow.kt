package io.github.alokdebnath.parlo.feature.contacts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.alokdebnath.parlo.core.designsystem.component.CARD_RADIUS
import io.github.alokdebnath.parlo.core.designsystem.component.avatarColors
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.model.ContactSummary

private val CardWidth = 140.dp
private val CardHeight = 176.dp
private val CardShape = RoundedCornerShape(CARD_RADIUS)

/** Favourites as a horizontally scrolling strip of large photo cards. */
@Composable
internal fun FavouritesRow(
    favourites: List<ContactSummary>,
    displayName: (ContactSummary) -> String,
    selecting: Boolean,
    selected: Set<Long>,
    onClick: (ContactSummary) -> Unit,
    onLongClick: (ContactSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = ParloSpacing.cardMargin),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(favourites, key = { it.id }) { contact ->
            FavouriteCard(
                contact = contact,
                name = displayName(contact),
                selecting = selecting,
                selected = contact.id in selected,
                onClick = { onClick(contact) },
                onLongClick = { onLongClick(contact) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun FavouriteCard(
    contact: ContactSummary,
    name: String,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (tile, letterColor) = avatarColors(name)
    val initial = name.firstOrNull { it.isLetter() }?.uppercaseChar()?.toString().orEmpty()
    val photo = contact.photoUri
    Box(
        modifier = modifier
            .size(width = CardWidth, height = CardHeight)
            .clip(CardShape)
            .background(tile)
            .pressable(
                onClick = onClick,
                onLongClick = onLongClick,
                role = if (selecting) Role.Checkbox else Role.Button,
            )
            .semantics { if (selecting) toggleableState = ToggleableState(selected) },
    ) {
        if (photo != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(photo).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (initial.isNotEmpty()) {
            Text(
                text = initial,
                fontSize = 56.sp,
                fontWeight = FontWeight.Medium,
                color = letterColor,
                modifier = Modifier.align(Alignment.Center).padding(bottom = 24.dp),
            )
        } else {
            Icon(
                Icons.Filled.Person,
                contentDescription = null,
                tint = letterColor,
                modifier = Modifier.align(Alignment.Center).padding(bottom = 24.dp).size(56.dp),
            )
        }
        if (photo != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(CardHeight / 2)
                    .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0x99000000))),
            )
        }
        Text(
            text = name,
            color = if (photo != null) Color.White else letterColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(
                Alignment.BottomStart,
            ).width(CardWidth).padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
        )
        AnimatedVisibility(
            visible = selecting,
            enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard()),
            exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard()),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Box(
                Modifier.padding(8.dp).size(32.dp).clip(CircleShape).background(Color(0x66000000)),
                contentAlignment = Alignment.Center,
            ) {
                Checkbox(checked = selected, onCheckedChange = null)
            }
        }
    }
}
