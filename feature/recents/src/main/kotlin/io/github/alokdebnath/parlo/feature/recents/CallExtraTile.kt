package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.component.MoreMenuButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import kotlinx.coroutines.delay

private const val COPIED_MILLIS = 2_000L

private val TileShape = RoundedCornerShape(16.dp)

/**
 * One thing kept with a call (the digits typed during it, a note) on its own soft tile, so
 * several read apart: the label and value on the left; Copy, the action used most, and a ⋮ menu
 * with the rest on the right. The label reads "Copied" for a moment after a copy.
 */
@Composable
internal fun CallExtraTile(
    label: String,
    copiedLabel: String,
    copyDescription: String,
    moreDescription: String,
    onCopy: () -> Unit,
    menu: List<MenuEntry>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    value: @Composable () -> Unit,
) {
    val haptics = rememberHaptics()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPIED_MILLIS)
            copied = false
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(TileShape)
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Card))
            .animateContentSize(ParloMotion.standard())
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .then(
                    if (onClick !=
                        null
                    ) {
                        Modifier.pressable(onClickLabel = onClickLabel, onClick = onClick)
                    } else {
                        Modifier
                    },
                )
                .semantics(mergeDescendants = true) {},
        ) {
            AnimatedContent(
                targetState = copied,
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "extra label",
            ) { done ->
                Text(
                    if (done) copiedLabel else label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            value()
        }
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.7f)) togetherWith
                    fadeOut(ParloMotion.standard())
            },
            label = "extra copy icon",
        ) { done ->
            ParloIconButton(
                icon = if (done) ParloIcons.Check else ParloIcons.Copy,
                contentDescription = copyDescription,
                onClick = {
                    onCopy()
                    haptics.confirm()
                    copied = true
                },
            )
        }
        MoreMenuButton(contentDescription = moreDescription, entries = menu)
    }
}
