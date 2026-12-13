package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloSpacing
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras

/**
 * A thin divider between rows. It starts and ends at the row inset, so it lines up with row text; a row with a
 * leading avatar passes a larger [start] to begin under its text.
 */
@Composable
fun RowDivider(modifier: Modifier = Modifier, start: Dp = ParloSpacing.rowInset, end: Dp = ParloSpacing.rowInset) {
    HorizontalDivider(
        modifier = modifier.padding(start = start, end = end),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DIVIDER_ALPHA),
    )
}

internal const val DIVIDER_ALPHA = 0.5f

/** The corner radius of One UI cards across the app. */
val CARD_RADIUS = 26.dp

/** Gap between a card and the screen edge. */
internal val CARD_MARGIN = ParloSpacing.cardMargin

/** Horizontal padding of every settings row, so text, dividers and the card edge line up. */
internal val ROW_PADDING = ParloSpacing.rowInset

/** Tints the row while it is held, with no ripple; the card's clip gives the tint its shape. */
@Composable
internal fun Modifier.pressTint(interaction: InteractionSource, enabled: Boolean = true): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val tint by animateColorAsState(
        targetValue = if (pressed && enabled) {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        } else {
            Color.Transparent
        },
        animationSpec = ParloMotion.press(),
        label = "rowTint",
    )
    return drawBehind { drawRect(tint) }
}

/**
 * One row: optional leading content, a title, an optional subtitle and an optional current [value] in the accent
 * colour (as One UI shows a setting's choice), and optional trailing content.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ParloRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    value: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val clickable = if (onClick == null && onLongClick == null) {
        Modifier
    } else {
        Modifier.pressTint(interaction).combinedClickable(
            interactionSource = interaction,
            indication = null,
            onLongClick = onLongClick?.let { action ->
                {
                    haptics.longPress()
                    action()
                }
            },
            onClick = {
                haptics.tap()
                onClick?.invoke()
            },
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickable)
            .animateContentSize(ParloMotion.standard())
            .heightIn(min = 64.dp)
            .padding(horizontal = ROW_PADDING, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = rowTitleStyle(),
                color = titleColor.takeOrElse { MaterialTheme.colorScheme.onSurface },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitleContent != null) {
                subtitleContent()
            } else {
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = rowSummaryStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (value != null) {
                    AnimatedContent(
                        targetState = value,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                        label = "row value",
                    ) { current ->
                        Text(
                            text = current,
                            style = rowSummaryStyle(),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        trailing?.invoke(this)
    }
}

/** A row's title: the shared list title style (One UI's settings size, regular weight). */
@Composable
internal fun rowTitleStyle() = ParloThemeExtras.typography.listTitle

/** The muted line under a row's title. */
@Composable
internal fun rowSummaryStyle() = ParloThemeExtras.typography.listCaption
