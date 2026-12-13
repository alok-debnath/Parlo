package io.github.alokdebnath.parlo.feature.recents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.component.MenuEntry
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.model.SavedTypedDigits
import io.github.alokdebnath.parlo.core.model.looksLikePhoneNumber
import io.github.alokdebnath.parlo.core.telecom.ExternalActions

/**
 * What was typed on the keypad during the call (an extension, a code, a number read out), kept
 * with it on a [CallExtraTile]: Copy, and in its menu Call, Message and Add to contacts when it
 * looks like a phone number, and Delete. Appears and goes with a fade and a fold, as the row around it does.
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
    val digits = typed.digits
    val dialable = remember(digits) { looksLikePhoneNumber(digits) }
    val label = stringResource(R.string.feature_recents_typed_label)
    val call = stringResource(R.string.feature_recents_extra_call)
    val message = stringResource(R.string.feature_recents_extra_message)
    val addContact = stringResource(R.string.feature_recents_extra_add_contact)
    val delete = stringResource(R.string.feature_recents_extra_delete)
    CallExtraTile(
        label = label,
        copiedLabel = stringResource(R.string.feature_recents_typed_copied),
        copyDescription = stringResource(R.string.feature_recents_typed_copy),
        moreDescription = stringResource(R.string.feature_recents_typed_more),
        // Sensitive: Android 13+ masks it in its clipboard preview.
        onCopy = { ExternalActions.copy(context, label, digits, sensitive = true) },
        menu = buildList {
            if (dialable) {
                add(MenuEntry(call) { onCall(digits) })
                add(MenuEntry(message) { ExternalActions.message(context, digits) })
                add(MenuEntry(addContact) { ExternalActions.addToContact(context, digits) })
            }
            add(MenuEntry(delete, destructive = true) { onDelete(typed) })
        },
    ) {
        Text(
            digits,
            style = ParloThemeExtras.typography.number.copy(fontSize = 18.sp, lineHeight = 24.sp),
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
        )
    }
}
