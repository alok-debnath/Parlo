package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn

/**
 * A screen's header actions that turn into a search field in place, as on One UI: the field grows
 * out of the search button across the actions row, the title stays where it is, and closing it
 * (the ✕ or Back) shrinks it back into the buttons.
 */
@Composable
fun RowScope.SearchableActions(
    searching: Boolean,
    query: TextFieldState,
    onClose: () -> Unit,
    hint: String,
    closeLabel: String,
    actions: @Composable RowScope.() -> Unit,
) {
    BackHandler(enabled = searching, onBack = onClose)
    AnimatedContent(
        targetState = searching,
        transitionSpec = {
            if (targetState) {
                (
                    fadeIn(
                        ParloMotion.standard(),
                    ) + expandHorizontally(ParloMotion.standard(), Alignment.End)
                    ) togetherWith
                    fadeOut(ParloMotion.standard())
            } else {
                fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard())
            } using SizeTransform(clip = false)
        },
        contentAlignment = Alignment.CenterEnd,
        label = "header search",
    ) { open ->
        if (open) {
            SearchPill(query, onClose, hint, closeLabel)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

@Composable
private fun SearchPill(query: TextFieldState, onClose: () -> Unit, hint: String, closeLabel: String) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp)
            .keyboardDismissTarget()
            .height(48.dp)
            .background(MaterialTheme.colorScheme.raisedOn(Backdrop.Page), CircleShape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            ParloIcons.MagnifyingGlass,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            androidx.compose.animation.AnimatedVisibility(
                query.text.isEmpty(),
                enter = fadeIn(ParloMotion.standard()),
                exit = fadeOut(ParloMotion.standard()),
            ) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            BasicTextField(
                state = query,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focusManager.clearFocus() },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics { contentDescription = hint },
            )
        }
        Box(
            Modifier
                .size(48.dp)
                .pressable(onClick = onClose, pressedScale = PressScale.Icon)
                .semantics { contentDescription = closeLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                ParloIcons.X,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
