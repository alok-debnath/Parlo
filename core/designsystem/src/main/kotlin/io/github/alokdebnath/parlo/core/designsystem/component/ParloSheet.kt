package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import kotlinx.coroutines.launch

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * A One UI bottom sheet: 28dp top corners on an opaque surface and a drag handle. [content]
 * gets a `close` that runs the chosen action at once while the sheet slides away, then calls
 * [onHidden], so picking an option takes effect without a wait and never snaps the sheet off. It takes the overlay
 * colour ([Backdrop.Overlay]), which the call screen's colours make opaque.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParloSheet(
    onDismiss: () -> Unit,
    onHidden: () -> Unit = onDismiss,
    content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> Unit = { action ->
        if (!closing) {
            closing = true
            action()
            scope.launch { sheet.hide() }.invokeOnCompletion {
                // Also when the sheet left the screen first (the action navigated away), so the
                // caller's "showing" state is cleared and the sheet doesn't come back with the screen.
                onHidden()
                // Ready for the next opening, should the caller keep the sheet composed.
                closing = false
            }
        }
    }
    ModalBottomSheet(
        // A scrim tap while a choice is sliding away must not count as a dismissal.
        onDismissRequest = { if (!closing) onDismiss() },
        sheetState = sheet,
        shape = SheetShape,
        containerColor = MaterialTheme.colorScheme.colorOf(Backdrop.Overlay),
    ) {
        // A sheet is its own window, so it watches for taps outside its text fields itself.
        KeyboardDismissOnTapOutside(Modifier.fillMaxWidth()) { Column { content(close) } }
    }
}
