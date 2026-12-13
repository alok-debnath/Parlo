package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.SavedTypedDigits
import io.github.alokdebnath.parlo.core.model.looksLikePhoneNumber
import io.github.alokdebnath.parlo.core.telecom.ExternalActions
import kotlinx.coroutines.delay

private const val COPIED_MILLIS = 2_000L

/**
 * What was typed on the keypad during the call (an extension, a code, a number read out), kept
 * with it. Copy is always offered; Call, Message and Add to contacts only when it looks like a
 * phone number. Appears and goes with a fade and a fold, as the row around it does.
 */
@Composable
internal fun TypedDigitsLine(
    typed: SavedTypedDigits?,
    onCall: (String) -> Unit,
    onDelete: (SavedTypedDigits) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Kept while it folds away, so the text does not vanish before the space does.
    var shown by remember { mutableStateOf(typed) }
    LaunchedEffect(typed) { if (typed != null) shown = typed }
    AnimatedVisibility(
        visible = typed != null,
        modifier = modifier,
        enter = expandVertically(ParloMotion.standard()) + fadeIn(ParloMotion.standard()),
        exit = shrinkVertically(ParloMotion.standard()) + fadeOut(ParloMotion.standard()),
    ) {
        shown?.let { TypedDigitsContent(it, onCall, onDelete) }
    }
}

@Composable
private fun TypedDigitsContent(
    typed: SavedTypedDigits,
    onCall: (String) -> Unit,
    onDelete: (SavedTypedDigits) -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val digits = typed.digits
    val dialable = remember(digits) { looksLikePhoneNumber(digits) }
    var copied by remember(typed.id) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPIED_MILLIS)
            copied = false
        }
    }
    val label = stringResource(R.string.feature_recents_typed_label)
    Column(Modifier.fillMaxWidth().animateContentSize(ParloMotion.standard()).padding(top = 12.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            AnimatedContent(
                targetState = copied,
                transitionSpec = { fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard()) },
                label = "typed label",
            ) { done ->
                Text(
                    stringResource(
                        if (done) R.string.feature_recents_typed_copied else R.string.feature_recents_typed_label,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Text(
                digits,
                style = ParloThemeExtras.typography.number.copy(fontSize = 18.sp, lineHeight = 24.sp),
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        // Pulled left so the first icon's glyph lines up with the text above it.
        Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(
                targetState = copied,
                transitionSpec = {
                    (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.7f)) togetherWith
                        fadeOut(ParloMotion.standard())
                },
                label = "copy icon",
            ) { done ->
                ParloIconButton(
                    icon = if (done) ParloIcons.Check else ParloIcons.Copy,
                    contentDescription = stringResource(R.string.feature_recents_typed_copy),
                    onClick = {
                        // Sensitive: Android 13+ masks it in its clipboard preview.
                        ExternalActions.copy(context, label, digits, sensitive = true)
                        haptics.confirm()
                        copied = true
                    },
                )
            }
            if (dialable) {
                ParloIconButton(
                    ParloIcons.Phone,
                    stringResource(R.string.feature_recents_typed_call),
                    { onCall(digits) },
                )
                ParloIconButton(
                    ParloIcons.ChatCircleDots,
                    stringResource(R.string.feature_recents_typed_message),
                    { ExternalActions.message(context, digits) },
                )
                ParloIconButton(
                    ParloIcons.UserPlus,
                    stringResource(R.string.feature_recents_typed_add_contact),
                    { ExternalActions.addToContact(context, digits) },
                )
            }
            ParloIconButton(
                ParloIcons.Trash,
                stringResource(R.string.feature_recents_typed_delete),
                { onDelete(typed) },
            )
        }
    }
}
