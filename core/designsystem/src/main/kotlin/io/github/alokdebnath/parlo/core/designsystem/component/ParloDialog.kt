package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf

/**
 * One UI's confirmation dialog: a rounded card floating near the bottom of the screen, within
 * thumb reach, with its buttons side by side. It rises in and sinks away; keep it composed and
 * flip [visible] so the exit can play.
 *
 * Every way out runs [onDismiss], which should just hide the dialog. [onConfirm] runs after it
 * for Confirm; [onCancel] runs before it for Cancel, Back or a tap outside, for callers whose
 * "no" is an answer of its own. An optional third button, [neutralLabel], sits between the two (a "Remove" next to
 * "Cancel" and "Save"); like Confirm it closes the card, then runs [onNeutral]. [confirmEnabled]
 * greys Confirm out until the input is valid.
 */
@Composable
fun ParloDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String = stringResource(R.string.core_designsystem_cancel),
    modifier: Modifier = Modifier,
    title: String? = null,
    text: String? = null,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    neutralLabel: String? = null,
    onNeutral: () -> Unit = {},
    neutralDestructive: Boolean = false,
    onCancel: () -> Unit = {},
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val state = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) { state.targetState = visible }
    // One choice per opening: a second tap while the card closes does nothing.
    var decided by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (visible) decided = false }
    if (!state.currentState && !state.targetState) return
    val cancel = {
        if (!decided) {
            decided = true
            onCancel()
            onDismiss()
        }
    }
    Dialog(
        onDismissRequest = cancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // The window's own dim would linger after the card has gone; this scrim fades with it.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        // A dialog is its own window, so it watches for taps outside its text fields itself:
        // around both the scrim and the card.
        KeyboardDismissOnTapOutside(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visibleState = state,
                    enter = fadeIn(ParloMotion.standard()),
                    exit = fadeOut(ParloMotion.standard()),
                ) {
                    // The card fills the window, so a tap beside it lands here, not "outside".
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = SCRIM_ALPHA))
                            .pointerInput(Unit) { detectTapGestures { cancel() } },
                    )
                }
            }
            Box(
                Modifier.fillMaxSize().navigationBarsPadding().imePadding(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                AnimatedVisibility(
                    visibleState = state,
                    // The card turns opaque quickly, so nothing behind it shows through as it rises.
                    enter = slideInVertically(ParloMotion.standard()) { it / 3 } +
                        scaleIn(ParloMotion.standard(), initialScale = 0.94f) + fadeIn(tween(CARD_FADE_MILLIS)),
                    exit = slideOutVertically(ParloMotion.standard()) { it / 3 } +
                        scaleOut(ParloMotion.standard(), targetScale = 0.94f) + fadeOut(tween(CARD_FADE_MILLIS)),
                ) {
                    val shape = RoundedCornerShape(28.dp)
                    Column(
                        modifier
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .widthIn(max = 520.dp)
                            .fillMaxWidth()
                            .softShadow(shape, Lift.Low)
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.colorOf(Backdrop.Overlay))
                            .shineEdge(shape)
                            // Taps on the card itself must not reach the scrim and close it.
                            .pointerInput(Unit) { detectTapGestures { } }
                            .semantics { if (title != null) paneTitle = title }
                            .padding(top = 24.dp, bottom = 8.dp),
                    ) {
                        if (title != null) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                        if (text != null) {
                            Text(
                                text,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = if (title != null) 12.dp else 0.dp,
                                ),
                            )
                        }
                        content?.invoke(this)
                        Row(
                            Modifier.fillMaxWidth().padding(top = 16.dp, start = 8.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            ParloButton(
                                text = dismissLabel,
                                onClick = {
                                    if (!decided) {
                                        decided = true
                                        onCancel()
                                        onDismiss()
                                    }
                                },
                                style = ButtonStyle.Text,
                                modifier = Modifier.weight(1f),
                            )
                            DialogDivider()
                            if (neutralLabel != null) {
                                ParloButton(
                                    text = neutralLabel,
                                    onClick = {
                                        if (!decided) {
                                            decided = true
                                            onDismiss()
                                            onNeutral()
                                        }
                                    },
                                    style = ButtonStyle.Text,
                                    contentColor = if (neutralDestructive) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                DialogDivider()
                            }
                            ParloButton(
                                text = confirmLabel,
                                onClick = {
                                    if (!decided) {
                                        decided = true
                                        onDismiss()
                                        onConfirm()
                                    }
                                },
                                style = ButtonStyle.Text,
                                enabled = confirmEnabled,
                                contentColor = if (destructive) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(20.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

/**
 * The latest non-null [value], kept after it turns null. A dialog opened from nullable state
 * ("which row is being edited") reads this, so its content stays put while the exit plays.
 */
@Composable
fun <T : Any> rememberLastNonNull(value: T?): T? {
    val holder = remember { arrayOfNulls<Any>(1) }
    if (value != null) holder[0] = value
    @Suppress("UNCHECKED_CAST")
    return holder[0] as T?
}

private const val SCRIM_ALPHA = 0.4f
private const val CARD_FADE_MILLIS = 90
