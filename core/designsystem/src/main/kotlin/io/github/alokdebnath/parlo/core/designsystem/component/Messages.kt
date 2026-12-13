package io.github.alokdebnath.parlo.core.designsystem.component

import android.content.Context
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import kotlinx.coroutines.delay

/** Shows short messages, optionally with one action such as Undo. */
fun interface Messenger {
    fun show(text: String, actionLabel: String?, onAction: (() -> Unit)?)
}

fun Messenger.show(text: String) = show(text, null, null)

/** The app's [Messenger]; null where no [MessageHost] is on screen. */
val LocalMessenger = staticCompositionLocalOf<Messenger?> { null }

/** The screen's [Messenger], or a plain toast where there is no [MessageHost]. */
@Composable
fun rememberMessenger(): Messenger {
    val provided = LocalMessenger.current
    val context = LocalContext.current
    return provided ?: remember(context) { ToastMessenger(context.applicationContext) }
}

private class ToastMessenger(private val context: Context) : Messenger {
    override fun show(text: String, actionLabel: String?, onAction: (() -> Unit)?) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }
}

internal data class Message(val id: Long, val text: String, val actionLabel: String?, val onAction: (() -> Unit)?)

/** Holds the message on screen; one at a time, a new one replaces the old. */
@Stable
class MessageHostState : Messenger {
    internal var current by mutableStateOf<Message?>(null)
        private set
    private var next = 0L

    override fun show(text: String, actionLabel: String?, onAction: (() -> Unit)?) {
        current = Message(next++, text, actionLabel, onAction)
    }

    internal fun dismiss(id: Long) {
        if (current?.id == id) current = null
    }
}

/**
 * One UI's message pill: a rounded card that rises from the bottom, stays a few seconds (longer
 * when it has an action) and sinks away. Place it where it should float, above any bottom bar.
 */
@Composable
fun MessageHost(state: MessageHostState, modifier: Modifier = Modifier) {
    val message = state.current
    // Keep the last message drawn while it animates out.
    var shown by remember { mutableStateOf<Message?>(null) }
    val visible = remember { MutableTransitionState(false) }
    val context = LocalContext.current
    val accessibility = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    LaunchedEffect(message) {
        if (message != null) {
            shown = message
            visible.targetState = true
            // Stays as long as the user's accessibility settings ask for, never shorter.
            val base = if (message.actionLabel != null) ACTION_MILLIS else PLAIN_MILLIS
            val flags = AccessibilityManager.FLAG_CONTENT_TEXT or
                if (message.actionLabel != null) AccessibilityManager.FLAG_CONTENT_CONTROLS else 0
            delay(accessibility?.getRecommendedTimeoutMillis(base.toInt(), flags)?.toLong() ?: base)
            state.dismiss(message.id)
        } else {
            visible.targetState = false
        }
    }
    AnimatedVisibility(
        visibleState = visible,
        modifier = modifier,
        enter = slideInVertically(ParloMotion.standard()) { it / 2 } +
            scaleIn(ParloMotion.standard(), initialScale = 0.92f) + fadeIn(ParloMotion.standard()),
        exit = slideOutVertically(ParloMotion.standard()) { it / 2 } +
            scaleOut(ParloMotion.standard(), targetScale = 0.92f) + fadeOut(ParloMotion.standard()),
    ) {
        val shape = RoundedCornerShape(24.dp)
        // A new message replacing a shown one cross-fades and resizes instead of snapping.
        AnimatedContent(
            targetState = shown,
            contentKey = { it?.id },
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.standard(), initialScale = 0.96f)) togetherWith
                    fadeOut(ParloMotion.standard()) using SizeTransform(clip = false)
            },
            label = "message",
        ) { current ->
            if (current == null) return@AnimatedContent
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(max = 480.dp)
                        .heightIn(min = 48.dp)
                        .softShadow(shape, Lift.Low)
                        .background(MaterialTheme.colorScheme.inverseSurface, shape)
                        // Drawn in the inverse colours, so its edge is the other theme's.
                        .shineEdge(shape, colors = LocalEdgeColors.current.inverse())
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(start = 20.dp, end = if (current.actionLabel != null) 6.dp else 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        current.text,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        modifier = Modifier.padding(vertical = 13.dp).weight(1f, fill = false),
                    )
                    if (current.actionLabel != null) {
                        Text(
                            current.actionLabel,
                            color = MaterialTheme.colorScheme.inversePrimary,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .pressable(onClick = {
                                    state.dismiss(current.id)
                                    current.onAction?.invoke()
                                }, pressedScale = PressScale.Tile)
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                        )
                    }
                }
            }
        }
    }
}

private const val PLAIN_MILLIS = 2_800L

private const val ACTION_MILLIS = 4_500L
