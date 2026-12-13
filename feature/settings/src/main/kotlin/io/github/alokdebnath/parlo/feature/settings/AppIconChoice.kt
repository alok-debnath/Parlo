package io.github.alokdebnath.parlo.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.data.appicon.AppIcon
import io.github.alokdebnath.parlo.core.designsystem.R as DesignR
import io.github.alokdebnath.parlo.core.designsystem.component.IllustratedChoice

/** The launcher icon picker: each icon drawn from its own background and foreground layers. */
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
        // The layers are 108dp but a launcher shows the middle 72 to 90dp, so crop to 90dp as the design sheet does.
        val (background, foreground) = icon.layers()
        Box(Modifier.fillMaxSize().graphicsLayer(scaleX = ADAPTIVE_ZOOM, scaleY = ADAPTIVE_ZOOM)) {
            Image(painterResource(background), contentDescription = null, modifier = Modifier.fillMaxSize())
            Image(painterResource(foreground), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }
}

private const val ADAPTIVE_ZOOM = 108f / 90f

private fun AppIcon.label() = when (this) {
    AppIcon.Cradle -> R.string.feature_settings_app_icon_cradle
    AppIcon.Echo -> R.string.feature_settings_app_icon_echo
    AppIcon.Embrace -> R.string.feature_settings_app_icon_embrace
    AppIcon.Fold -> R.string.feature_settings_app_icon_fold
}

private fun AppIcon.layers(): Pair<Int, Int> = when (this) {
    AppIcon.Cradle -> DesignR.drawable.ic_launcher_cradle_background to DesignR.drawable.ic_launcher_cradle_foreground

    AppIcon.Echo -> DesignR.drawable.ic_launcher_echo_background to DesignR.drawable.ic_launcher_echo_foreground

    AppIcon.Embrace ->
        DesignR.drawable.ic_launcher_embrace_background to
            DesignR.drawable.ic_launcher_embrace_foreground

    AppIcon.Fold -> DesignR.drawable.ic_launcher_fold_background to DesignR.drawable.ic_launcher_fold_foreground
}
