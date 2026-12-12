package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion

/**
 * One UI's confirmation dialog: a rounded card floating near the bottom of the screen, within
 * thumb reach, with its buttons side by side. It rises in and sinks away; keep it composed and
 * flip [visible] so the exit can play.
 *
 * [onConfirm] runs once the card starts closing; [onDismiss] runs for Cancel, Back or a tap
 * outside.
 */
@Composable
fun ParloDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    text: String? = null,
    destructive: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val state = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) { state.targetState = visible }
    // One choice per opening: a second tap while the card closes does nothing.
    var decided by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (visible) decided = false }
    if (!state.currentState && !state.targetState) return
    Dialog(
        onDismissRequest = {
            if (!decided) {
                decided = true
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(
                visibleState = state,
                enter = slideInVertically(ParloMotion.standard()) { it / 3 } +
                    scaleIn(ParloMotion.standard(), initialScale = 0.94f) + fadeIn(ParloMotion.standard()),
                exit = slideOutVertically(ParloMotion.standard()) { it / 3 } +
                    scaleOut(ParloMotion.standard(), targetScale = 0.94f) + fadeOut(ParloMotion.standard()),
            ) {
                val shape = RoundedCornerShape(28.dp)
                Column(
                    modifier
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .softShadow(shape, Lift.Low)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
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
                                    onDismiss()
                                }
                            },
                            style = ButtonStyle.Text,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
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
