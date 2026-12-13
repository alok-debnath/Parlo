package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.model.AppIcon
import io.github.alokdebnath.parlo.core.model.LauncherNames

// The pickers for how Parlo shows on the home screen, shared by Settings → Appearance and the
// first-run setup.

/** The launcher icon picker: each style drawn from its own layers, the Phone icon with its Contacts badge. */
@Composable
fun AppIconChoice(selected: AppIcon, onSelect: (AppIcon) -> Unit, modifier: Modifier = Modifier) {
    IllustratedChoice(
        options = AppIcon.entries,
        selected = selected,
        onSelect = onSelect,
        label = { icon -> stringResource(icon.label()) },
        modifier = modifier,
        description = stringResource(R.string.core_designsystem_app_icon),
        footnote = stringResource(R.string.core_designsystem_app_icon_note),
        previewShape = RoundedCornerShape(18.dp),
        previewAspectRatio = 1f,
        // The Contacts companion is a small icon of its own, hanging off the corner of the Phone
        // icon, ringed in the card's colour so the two read as separate icons.
        overlay = { icon ->
            val shape = RoundedCornerShape(BADGE_CORNER)
            IconLayers(
                icon.layers(contacts = true),
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = BADGE_OVERHANG, y = BADGE_OVERHANG)
                    .fillMaxSize(BADGE_SIZE)
                    .border(BADGE_RING, MaterialTheme.colorScheme.surfaceContainer, shape)
                    .padding(BADGE_RING)
                    .clip(shape),
            )
        },
    ) { icon ->
        // The Phone icon fills the frame, untouched.
        IconLayers(icon.layers(contacts = false), Modifier.fillMaxSize())
    }
}

/**
 * What the two launcher icons are called, each option drawn as a corner of a home screen: the
 * [icon] style's Phone and Contacts icons with their names under them.
 */
@Composable
fun LauncherNamesChoice(
    selected: LauncherNames,
    onSelect: (LauncherNames) -> Unit,
    icon: AppIcon,
    modifier: Modifier = Modifier,
) {
    IllustratedChoice(
        options = LauncherNames.entries,
        selected = selected,
        onSelect = onSelect,
        label = { names -> stringResource(names.label()) },
        modifier = modifier,
        description = stringResource(R.string.core_designsystem_launcher_names),
        footnote = stringResource(R.string.core_designsystem_launcher_names_note),
        previewShape = RoundedCornerShape(14.dp),
        previewAspectRatio = 1f,
    ) { names ->
        val (phone, contacts) = names.names()
        // Icons in line, whether or not a name takes two lines.
        Box(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MiniLauncherIcon(icon.layers(contacts = false), stringResource(phone), Modifier.weight(1f))
                MiniLauncherIcon(icon.layers(contacts = true), stringResource(contacts), Modifier.weight(1f))
            }
        }
    }
}

/** [icon]'s Phone icon as the launcher shows it; clip it to the shape wanted. */
@Composable
fun LauncherIconImage(icon: AppIcon, modifier: Modifier = Modifier) {
    IconLayers(icon.layers(contacts = false), modifier)
}

@Composable
private fun MiniLauncherIcon(layers: Pair<Int, Int>, name: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        IconLayers(layers, Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)))
        Spacer(Modifier.height(3.dp))
        Text(
            name,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, lineHeight = 8.sp),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** One icon drawn from its background and foreground layers. */
@Composable
private fun IconLayers(layers: Pair<Int, Int>, modifier: Modifier) {
    // The layers are 108dp but a launcher shows the middle 72 to 90dp, so crop to 90dp as the design sheet does.
    Box(modifier) {
        Box(Modifier.fillMaxSize().graphicsLayer(scaleX = ADAPTIVE_ZOOM, scaleY = ADAPTIVE_ZOOM)) {
            Image(painterResource(layers.first), contentDescription = null, modifier = Modifier.fillMaxSize())
            Image(painterResource(layers.second), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }
}

private const val BADGE_SIZE = 0.48f
private val BADGE_RING = 2.5.dp
private val BADGE_CORNER = 10.dp
private val BADGE_OVERHANG = 7.dp
private const val ADAPTIVE_ZOOM = 108f / 90f

private fun AppIcon.label() = when (this) {
    AppIcon.Cradle -> R.string.core_designsystem_app_icon_cradle
    AppIcon.Echo -> R.string.core_designsystem_app_icon_echo
    AppIcon.Embrace -> R.string.core_designsystem_app_icon_embrace
    AppIcon.Fold -> R.string.core_designsystem_app_icon_fold
}

private fun LauncherNames.label() = when (this) {
    LauncherNames.System -> R.string.core_designsystem_launcher_names_system
    LauncherNames.Parlo -> R.string.core_designsystem_launcher_names_parlo
}

/** The Phone icon's name, then the Contacts icon's. */
private fun LauncherNames.names() = when (this) {
    LauncherNames.System -> R.string.core_designsystem_launcher_phone to R.string.core_designsystem_launcher_contacts

    LauncherNames.Parlo ->
        R.string.core_designsystem_launcher_parlo to
            R.string.core_designsystem_launcher_parlo_contacts
}

private fun AppIcon.layers(contacts: Boolean): Pair<Int, Int> = when (this) {
    AppIcon.Cradle ->
        if (contacts) {
            R.drawable.ic_launcher_cradle_contacts_background to R.drawable.ic_launcher_cradle_contacts_foreground
        } else {
            R.drawable.ic_launcher_cradle_background to R.drawable.ic_launcher_cradle_foreground
        }

    AppIcon.Echo ->
        if (contacts) {
            R.drawable.ic_launcher_echo_contacts_background to R.drawable.ic_launcher_echo_contacts_foreground
        } else {
            R.drawable.ic_launcher_echo_background to R.drawable.ic_launcher_echo_foreground
        }

    AppIcon.Embrace ->
        if (contacts) {
            R.drawable.ic_launcher_embrace_contacts_background to R.drawable.ic_launcher_embrace_contacts_foreground
        } else {
            R.drawable.ic_launcher_embrace_background to R.drawable.ic_launcher_embrace_foreground
        }

    AppIcon.Fold ->
        if (contacts) {
            R.drawable.ic_launcher_fold_contacts_background to R.drawable.ic_launcher_fold_contacts_foreground
        } else {
            R.drawable.ic_launcher_fold_background to R.drawable.ic_launcher_fold_foreground
        }
}
