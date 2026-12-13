package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalFocusManager

/**
 * The text field that has focus in one window, so a tap elsewhere can close the keyboard. Only its
 * layout is kept; its bounds are read at the moment of a tap, so they are never stale.
 */
private class FocusedField {
    var owner: Any? = null
    var coordinates: LayoutCoordinates? = null
}

private val LocalFocusedField = staticCompositionLocalOf<FocusedField?> { null }

/**
 * Closes the keyboard when the user taps anywhere outside the focused text field, as most Android
 * apps do. Put it once at the root of each window (the app, a dialog, a sheet) around content that
 * stacks, as in a [Box]; every text field that uses [Modifier.keyboardDismissTarget] then gets the
 * behaviour. The tap is only watched, never taken, so the button or row under it still works.
 * Drags, long presses and two-finger gestures don't count, and a tap on another text field moves
 * the focus there without closing the keyboard in between.
 */
@Composable
fun KeyboardDismissOnTapOutside(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val field = remember { FocusedField() }
    val focusManager = LocalFocusManager.current
    val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(
        modifier
            .onPlaced { root[0] = it }
            .pointerInput(field, focusManager) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val owner = field.owner ?: return@awaitEachGesture
                    val target = field.coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                    val from = root[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                    if (target.boundsInWindow().contains(from.localToWindow(down.position))) return@awaitEachGesture
                    // Only a tap: one finger that lifts soon, without moving past the slop.
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } > 1) return@awaitEachGesture
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            return@awaitEachGesture
                        }
                        if (change.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) {
                            return@awaitEachGesture
                        }
                        if (!change.pressed) break
                    }
                    // Let the tap land first: if it focused another field, the keyboard stays.
                    awaitPointerEvent(PointerEventPass.Final)
                    if (field.owner === owner) focusManager.clearFocus()
                }
            },
    ) {
        CompositionLocalProvider(LocalFocusedField provides field) { content() }
    }
}

/**
 * Marks a text field (put it on the field's outer shape, clear button included) so a tap outside it
 * closes the keyboard, under a [KeyboardDismissOnTapOutside].
 */
@Composable
fun Modifier.keyboardDismissTarget(): Modifier {
    val field = LocalFocusedField.current ?: return this
    val self = remember { Any() }
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(field, self) {
        onDispose {
            if (field.owner === self) {
                field.owner = null
                field.coordinates = null
            }
        }
    }
    return this
        .onPlaced { coordinates ->
            placed[0] = coordinates
            if (field.owner === self) field.coordinates = coordinates
        }
        .onFocusChanged { state ->
            if (state.hasFocus) {
                field.owner = self
                field.coordinates = placed[0]
            } else if (field.owner === self) {
                field.owner = null
                field.coordinates = null
            }
        }
}
