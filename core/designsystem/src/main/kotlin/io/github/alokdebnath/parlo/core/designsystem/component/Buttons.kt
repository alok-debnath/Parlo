package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

/**
 * A 48dp round icon button that presses in with a haptic tick instead of a ripple, so nothing
 * spills past its circle. Use it for every icon button in the app.
 */
@Composable
fun ParloIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
    container: Color = Color.Transparent,
    iconSize: Int = 24,
) {
    val color by animateColorAsState(
        tint.takeOrElse { LocalContentColor.current }.let { if (enabled) it else it.copy(alpha = ParloAlpha.disabled) },
        ParloMotion.standard(),
        label = "icon tint",
    )
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(
                if (container.isSpecified &&
                    container != Color.Transparent
                ) {
                    Modifier.background(container)
                } else {
                    Modifier
                },
            )
            .pressable(onClick = onClick, enabled = enabled, pressedScale = PressScale.Icon, highlight = true)
            .then(
                if (contentDescription !=
                    null
                ) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(iconSize.dp))
    }
}

/** The top-bar back arrow, mirrored for right-to-left layouts, with its TalkBack label. */
@Composable
fun ParloBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    ParloIconButton(
        icon = ParloIcons.CaretLeft,
        contentDescription = stringResource(R.string.core_designsystem_back),
        onClick = onBack,
        modifier = modifier,
    )
}

/** How prominent a [ParloButton] is. */
enum class ButtonStyle { Filled, Tonal, Text }

/**
 * One UI's pill button: filled (accent), tonal (grey) or plain text, pressing in with a haptic
 * tick. Use it in place of Material's Button, FilledTonalButton and TextButton. A tonal button
 * takes the raised colour for [backdrop], the surface it sits on.
 */
@Composable
fun ParloButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Filled,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
    backdrop: Backdrop = Backdrop.Card,
) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (style) {
        ButtonStyle.Filled -> colors.primary to colors.onPrimary
        ButtonStyle.Tonal -> colors.raisedOn(backdrop) to colors.onSurface
        ButtonStyle.Text -> Color.Transparent to colors.primary
    }
    val fg by animateColorAsState(
        contentColor.takeOrElse { foreground }.let { if (enabled) it else it.copy(alpha = ParloAlpha.disabled) },
        ParloMotion.standard(),
        label = "button text",
    )
    val bg by animateColorAsState(
        if (enabled || style == ButtonStyle.Text) background else colors.onSurface.copy(alpha = 0.10f),
        ParloMotion.standard(),
        label = "button fill",
    )
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(bg)
            .pressable(
                onClick = onClick,
                enabled = enabled,
                pressedScale = PressScale.Button,
                highlight = style == ButtonStyle.Text,
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Text(
            text,
            color = fg,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
