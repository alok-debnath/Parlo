package io.github.alokdebnath.parlo.feature.messages

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import io.github.alokdebnath.parlo.core.designsystem.component.Lift
import io.github.alokdebnath.parlo.core.designsystem.component.softShadow
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** A message held by a long press: its row, and where the row sat in the window. */
internal class HeldBubble(val row: ChatRow.Bubble, val bounds: Rect)

/** One choice in the message menu. */
internal class MessageAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
)

/**
 * The menu of a long-pressed message, as in iMessage: the chat behind blurs and dims, a copy of the
 * bubble lifts off it with a shadow, and a card of actions opens beside it, under the bubble or over
 * it, on the bubble's side. [progress] (0 hidden, 1 open) is driven here: it opens when this enters
 * and closes when the menu is dismissed or an action is chosen, which runs at once while the
 * menu closes; [onClosed] then ends the hold. The caller reads the same [progress] to blur the chat.
 * [bubble] draws the message, given how far it is lifted.
 */
@Composable
internal fun MessageActionOverlay(
    held: HeldBubble,
    progress: Animatable<Float, AnimationVector1D>,
    actions: List<MessageAction>,
    onClosed: () -> Unit,
    bubble: @Composable (lift: () -> Float) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var closing by remember { mutableStateOf(false) }
    // Set when the message is being deleted: the lifted copy shrinks away instead of settling back.
    var vanishing by remember { mutableStateOf(false) }
    // How far the copy had lifted when the delete began, so choosing mid-opening doesn't make it jump.
    var liftAtVanish by remember { mutableFloatStateOf(1f) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                // Ended even when the screen goes first (Forward leaves it), so the held message
                // isn't left hidden for when the chat comes back.
                try {
                    progress.animateTo(0f, ParloMotion.standard())
                } finally {
                    onClosed()
                }
            }
        }
    }
    // Every choice acts at once, while the menu closes; a deleted message shrinks away meanwhile.
    val choose: (MessageAction) -> Unit = { action ->
        if (!closing) {
            liftAtVanish = progress.value.coerceIn(0f, 1f)
            vanishing = action.destructive
            action.onClick()
            close()
        }
    }
    LaunchedEffect(Unit) { progress.animateTo(1f, ParloMotion.standard()) }
    BackHandler(enabled = !closing) { close() }

    val scrim = MaterialTheme.colorScheme.scrim
    var origin by remember { mutableStateOf(Offset.Zero) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val top = WindowInsets.statusBars.getTop(density) + with(density) { EDGE.toPx() }
    val bottom = WindowInsets.ime.union(WindowInsets.navigationBars).getBottom(density)
    val bounds = held.bounds.translate(-origin)
    val mine = !held.row.message.isIncoming
    val cardWidth = with(density) { CARD_WIDTH.roundToPx() }
    val cardHeight = with(density) { (ACTION_HEIGHT * actions.size + CARD_PADDING * 2).toPx() }
    val placement = menuPlacement(
        rowTop = bounds.top,
        rowHeight = bounds.height,
        areaTop = top,
        areaBottom = area.height - bottom - with(density) { EDGE.toPx() },
        cardHeight = cardHeight,
        gap = with(density) { GAP.toPx() },
    )
    val edge = with(density) { EDGE.roundToPx() }
    val cardLeft = (if (mine) bounds.right - cardWidth else bounds.left)
        .roundToInt().coerceIn(edge, maxOf(edge, area.width - cardWidth - edge))
    val closeLabel = stringResource(R.string.feature_messages_close_menu)
    val menuLabel = stringResource(R.string.feature_messages_message_actions)
    val shape = RoundedCornerShape(CARD_RADIUS)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                origin = it.positionInWindow()
                area = it.size
            }
            .drawBehind { drawRect(scrim, alpha = SCRIM_ALPHA * progress.value.coerceIn(0f, 1f)) }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = closeLabel,
                role = Role.Button,
            ) { close() },
    ) {
        // The bubble rises from where it was to where the menu has room for it.
        Box(
            Modifier
                .offset {
                    IntOffset(
                        bounds.left.roundToInt(),
                        // A deleted message fades where it was lifted to, rather than drifting back.
                        lerp(bounds.top, placement.rowTop, if (vanishing) liftAtVanish else progress.value)
                            .roundToInt(),
                    )
                }
                .width(with(density) { bounds.width.toDp() })
                .graphicsLayer {
                    if (vanishing) {
                        val p = progress.value.coerceIn(0f, 1f)
                        alpha = p
                        scaleX = VANISH_SCALE + (1f - VANISH_SCALE) * p
                        scaleY = scaleX
                    }
                }
                // The real bubble is still in the chat, to TalkBack; this one is only its picture.
                .clearAndSetSemantics {},
        ) {
            bubble { progress.value.coerceIn(0f, 1f) }
        }
        Column(
            Modifier
                .offset { IntOffset(cardLeft, placement.cardTop.roundToInt()) }
                .width(CARD_WIDTH)
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    alpha = p
                    scaleX = CARD_FROM_SCALE + (1f - CARD_FROM_SCALE) * p
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(if (mine) 1f else 0f, if (placement.cardAbove) 1f else 0f)
                }
                .softShadow(shape, Lift.Low)
                .clip(shape)
                .background(MaterialTheme.colorScheme.colorOf(Backdrop.Overlay))
                .semantics { paneTitle = menuLabel }
                .padding(vertical = CARD_PADDING),
        ) {
            actions.forEach { action -> ActionRow(action, onClick = { choose(action) }) }
        }
    }
}

@Composable
private fun ActionRow(action: MessageAction, onClick: () -> Unit) {
    val color = if (action.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .height(ACTION_HEIGHT)
            .pressable(onClick = onClick, pressedScale = 1f, highlight = true)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(action.label, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f))
        Icon(action.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
    }
}

/** Where the lifted bubble ([rowTop]) and the menu card sit, in the overlay's pixels. */
internal data class MenuPlacement(val rowTop: Float, val cardTop: Float, val cardAbove: Boolean)

/**
 * Lays out a bubble of [rowHeight] at [rowTop] with a card of [cardHeight] a [gap] away, inside the
 * room between [areaTop] and [areaBottom]. The card goes under the bubble; failing that over it;
 * and when neither has room (a tall bubble) the bubble moves up until the card fits under it.
 */
internal fun menuPlacement(
    rowTop: Float,
    rowHeight: Float,
    areaTop: Float,
    areaBottom: Float,
    cardHeight: Float,
    gap: Float,
): MenuPlacement {
    val needed = cardHeight + gap
    return when {
        rowTop + rowHeight + needed <= areaBottom -> MenuPlacement(rowTop, rowTop + rowHeight + gap, false)

        rowTop - needed >= areaTop -> MenuPlacement(rowTop, rowTop - needed, true)

        else -> {
            val top = (areaBottom - needed - rowHeight).coerceAtLeast(areaTop)
            MenuPlacement(top, (top + rowHeight + gap).coerceAtMost(areaBottom - cardHeight), false)
        }
    }
}

private val CARD_WIDTH = 240.dp
private val CARD_RADIUS = 20.dp
private val CARD_PADDING = 8.dp
private val ACTION_HEIGHT = 48.dp
private val GAP = 10.dp
private val EDGE = 12.dp
private const val SCRIM_ALPHA = 0.32f
private const val CARD_FROM_SCALE = 0.8f

/** How small a deleted message shrinks as it fades away. */
private const val VANISH_SCALE = 0.8f
