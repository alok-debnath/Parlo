package io.github.alokdebnath.parlo.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.data.appicon.AppIcon
import io.github.alokdebnath.parlo.core.designsystem.R as DesignR
import io.github.alokdebnath.parlo.core.designsystem.component.IllustratedChoice

/** The launcher icon picker: each style drawn from its own layers, the Phone icon with its Contacts badge. */
@Composable
internal fun AppIconChoice(selected: AppIcon, onSelect: (AppIcon) -> Unit) {
    IllustratedChoice(
        options = AppIcon.entries,
        selected = selected,
        onSelect = onSelect,
        label = { icon -> stringResource(icon.label()) },
        description = stringResource(R.string.feature_settings_app_icon),
        footnote = stringResource(R.string.feature_settings_app_icon_note),
        previewShape = RoundedCornerShape(18.dp),
        previewAspectRatio = 1f,
    ) { icon ->
        // The phone icon fills the frame, with its Contacts companion as a small badge in the corner.
        Box(Modifier.fillMaxSize()) {
            IconLayers(icon.layers(contacts = false), Modifier.fillMaxSize())
            IconLayers(
                icon.layers(contacts = true),
                Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxSize(BADGE_SIZE)
                    .border(BADGE_RING, MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp)),
            )
        }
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

private const val BADGE_SIZE = 0.5f
private val BADGE_RING = 1.5.dp
private const val ADAPTIVE_ZOOM = 108f / 90f

private fun AppIcon.label() = when (this) {
    AppIcon.Cradle -> R.string.feature_settings_app_icon_cradle
    AppIcon.Echo -> R.string.feature_settings_app_icon_echo
    AppIcon.Embrace -> R.string.feature_settings_app_icon_embrace
    AppIcon.Fold -> R.string.feature_settings_app_icon_fold
}

private fun AppIcon.layers(contacts: Boolean): Pair<Int, Int> = when (this) {
    AppIcon.Cradle ->
        if (contacts) {
            DesignR.drawable.ic_launcher_cradle_contacts_background to
                DesignR.drawable.ic_launcher_cradle_contacts_foreground
        } else {
            DesignR.drawable.ic_launcher_cradle_background to DesignR.drawable.ic_launcher_cradle_foreground
        }

    AppIcon.Echo ->
        if (contacts) {
            DesignR.drawable.ic_launcher_echo_contacts_background to
                DesignR.drawable.ic_launcher_echo_contacts_foreground
        } else {
            DesignR.drawable.ic_launcher_echo_background to DesignR.drawable.ic_launcher_echo_foreground
        }

    AppIcon.Embrace ->
        if (contacts) {
            DesignR.drawable.ic_launcher_embrace_contacts_background to
                DesignR.drawable.ic_launcher_embrace_contacts_foreground
        } else {
            DesignR.drawable.ic_launcher_embrace_background to DesignR.drawable.ic_launcher_embrace_foreground
        }

    AppIcon.Fold ->
        if (contacts) {
            DesignR.drawable.ic_launcher_fold_contacts_background to
                DesignR.drawable.ic_launcher_fold_contacts_foreground
        } else {
            DesignR.drawable.ic_launcher_fold_background to DesignR.drawable.ic_launcher_fold_foreground
        }
}
