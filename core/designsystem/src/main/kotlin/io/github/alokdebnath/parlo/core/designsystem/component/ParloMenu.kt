package io.github.alokdebnath.parlo.core.designsystem.component

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.colorOf
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** One entry of a [ParloMenu]. */
data class MenuEntry(
    val label: String,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    /** For a menu of choices: true marks the current one with a tick; null for plain actions. */
    val selected: Boolean? = null,
    val onClick: () -> Unit,
)

/**
 * A frosted pop-up menu in the style of ColorOS: one rounded card of text rows that opens from
 * the button that shows it, its top corner over the button, and grows out of that corner with a
 * slight stretch. Press and slide across the rows to pick one without lifting.
 *
 * Behind the card the screen is blurred when the screen marked its content with
 * [HazeSourceHost] and the phone can blur (Android 12+); otherwise the card is opaque.
 *
 * Place it in the same box as its button; it positions itself over that box. [containerColor]
 * tints the glass, or fills the card when blur is unavailable; it defaults to the overlay colour
 * ([Backdrop.Overlay]).
 */
@Composable
fun ParloMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<MenuEntry>,
    containerColor: Color = Color.Unspecified,
) {
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(expanded) { visible.targetState = expanded }
    if (visible.currentState || visible.targetState) {
        MenuPopup(
            visible,
            onDismiss,
            entries,
            containerColor.takeOrElse {
                MaterialTheme.colorScheme.colorOf(Backdrop.Overlay)
            },
        )
    }
}

/** Room around the card inside the popup window, so its shadow isn't cut off. */
private val ShadowMargin = 28.dp
private val CardShape = RoundedCornerShape(CARD_RADIUS)
private val PillInset = 6.dp

/** The least room kept between a menu and the screen's edges, clear of rounded corners. */
private val MenuEdgeGap = 8.dp

/** How long the menu takes to fade once a row is picked: about as fast as Android clears its own. */
private const val PICKED_FADE = 70
private val PillShape = 18.dp

@Composable
private fun MenuPopup(
    visible: MutableTransitionState<Boolean>,
    onDismiss: () -> Unit,
    entries: List<MenuEntry>,
    containerColor: Color,
) {
    val density = LocalDensity.current
    val inset = with(density) { 4.dp.roundToPx() }
    val margin = with(density) { ShadowMargin.roundToPx() }
    val edgeGap = with(density) { MenuEdgeGap.roundToPx() }
    val position = remember(inset, margin, edgeGap) { OverAnchorPosition(inset, margin, edgeGap) }
    val maxHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } - 96.dp
    val title = stringResource(R.string.core_designsystem_menu)
    val haptics = rememberHaptics()
    // One pick per opening: a second tap in the same frame, or during the close, does nothing.
    var picked by remember { mutableStateOf(false) }
    val pick = rememberUpdatedState { entry: MenuEntry ->
        if (!picked && visible.targetState && entry.enabled) {
            picked = true
            // Closes in this frame, not the next, so the menu is gone before the screen it opens moves.
            visible.targetState = false
            onDismiss()
            entry.onClick()
        }
    }

    val transition = rememberTransition(visible, label = "menu")
    // The stretch: the height leads the width, so the card squishes into place.
    val scaleY by transition.animateFloat(
        // A little overshoot on the way open is the stretch; closing just settles.
        transitionSpec = { if (targetState) ParloMotion.bouncy() else ParloMotion.press() },
        label = "menu scale y",
    ) {
        if (it) {
            1f
        } else if (visible.currentState) {
            0.85f
        } else {
            0.4f
        }
    }
    val scaleX by transition.animateFloat(
        transitionSpec = { if (targetState) ParloMotion.standard() else ParloMotion.press() },
        label = "menu scale x",
    ) {
        if (it) {
            1f
        } else if (visible.currentState) {
            0.85f
        } else {
            0.6f
        }
    }
    val alpha by transition.animateFloat(
        // After a pick the menu clears out fast, so it doesn't float over a screen sliding in.
        transitionSpec = {
            tween(
                if (targetState) {
                    120
                } else if (picked) {
                    PICKED_FADE
                } else {
                    140
                },
            )
        },
        label = "menu alpha",
    ) { if (it) 1f else 0f }

    val scrollState = rememberScrollState()
    val latest = rememberUpdatedState(entries)
    val rowTops = remember(entries.size) { IntArray(entries.size) }
    val rowBottoms = remember(entries.size) { IntArray(entries.size) }
    val slide = remember(entries.size) { SlideHighlight() }
    val glass = rememberFrostedSurface(containerColor)

    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        // Unclipped: by default Android pushes a popup below the status bar, so a menu for a button
        // at the very top would open beneath the button instead of over it. The position provider
        // keeps the card on screen itself.
        properties = PopupProperties(focusable = true, clippingEnabled = false),
    ) {
        Box(
            Modifier
                .padding(ShadowMargin)
                .graphicsLayer {
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                    this.alpha = alpha
                    transformOrigin = position.origin
                },
        ) {
            val pillColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
            val pillAlpha by animateFloatAsState(
                if (slide.hovered >= 0) 1f else 0f,
                ParloMotion.press(),
                label = "menu pill alpha",
            )
            LaunchedEffect(slide.hovered) {
                val row = slide.hovered
                if (row >= 0) slide.moveTo(rowTops[row].toFloat(), rowBottoms[row].toFloat())
            }
            // With TalkBack's touch exploration on, a drifting explore gesture must never pick a
            // row: only the rows' own (double-tap) clicks act then.
            val context = LocalContext.current
            val exploring = remember(context) {
                context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
            }
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 168.dp, max = 280.dp)
                    .heightIn(max = maxHeight)
                    .softShadow(CardShape, Lift.Low)
                    .clip(CardShape)
                    .then(glass)
                    .contourGlow(CardShape, containerColor)
                    .semantics { paneTitle = title }
                    .verticalScroll(scrollState)
                    .padding(vertical = 6.dp)
                    .pointerInput(entries.size) {
                        // Only watches (Initial pass), so each row's own click still serves taps and
                        // TalkBack. It takes over once the finger leaves the row it landed on.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (exploring || scrollState.maxValue > 0) return@awaitEachGesture
                            fun rowAt(position: Offset): Int {
                                if (position.x < 0f || position.x >= size.width) return -1
                                return menuRowAt(position.y, rowTops, rowBottoms)
                                    .takeIf { it >= 0 && latest.value[it].enabled } ?: -1
                            }
                            val start = rowAt(down.position)
                            slide.hovered = start
                            var sliding = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val row = rowAt(change.position)
                                if (row != slide.hovered) {
                                    slide.hovered = row
                                    sliding = true
                                    if (row >= 0) haptics.tick()
                                }
                                if (!change.pressed) {
                                    if (sliding) {
                                        change.consume()
                                        if (row >= 0) pick.value(latest.value[row])
                                    }
                                    break
                                }
                                if (sliding) change.consume()
                            }
                            slide.hovered = -1
                        }
                    }
                    .drawBehind {
                        if (pillAlpha > 0f) {
                            val inset = PillInset.toPx()
                            val top = slide.top.value
                            drawRoundRect(
                                color = pillColor.copy(alpha = pillColor.alpha * pillAlpha),
                                topLeft = Offset(inset, top),
                                size = Size(size.width - 2 * inset, (slide.bottom.value - top).coerceAtLeast(0f)),
                                cornerRadius = CornerRadius(PillShape.toPx()),
                            )
                        }
                    },
            ) {
                entries.forEachIndexed { index, entry ->
                    MenuRow(
                        entry = entry,
                        modifier = Modifier.onGloballyPositioned {
                            val top = it.positionInParent().y.roundToInt()
                            rowTops[index] = top
                            rowBottoms[index] = top + it.size.height
                        },
                        onClick = { pick.value(entry) },
                    )
                }
            }
        }
    }
}

/**
 * The highlight behind the row under the finger. Its two edges are separate springs: the edge
 * heading the way of travel is quick and the other lags, so it stretches toward the new row and
 * then settles.
 */
@Stable
private class SlideHighlight {
    /** Index of the row under the finger, -1 for none. */
    var hovered by mutableIntStateOf(-1)
    val top = Animatable(0f)
    val bottom = Animatable(0f)
    private var placed = false

    suspend fun moveTo(newTop: Float, newBottom: Float) {
        if (!placed) {
            placed = true
            top.snapTo(newTop)
            bottom.snapTo(newBottom)
            return
        }
        val down = newTop > top.value
        coroutineScope {
            launch { top.animateTo(newTop, if (down) ParloMotion.bouncy() else ParloMotion.press()) }
            launch { bottom.animateTo(newBottom, if (down) ParloMotion.press() else ParloMotion.bouncy()) }
        }
    }
}

/**
 * A hairline along the card's edge, brighter at the top and almost gone at the bottom, like
 * light catching a glass rim. Barely there on purpose.
 */
private fun Modifier.contourGlow(shape: Shape, surface: Color): Modifier {
    val dark = surface.luminance() < 0.5f
    val top = if (dark) 0.20f else 0.5f
    val bottom = if (dark) 0.04f else 0.08f
    return border(
        0.75.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = top), Color.White.copy(alpha = bottom))),
        shape,
    )
}

@Composable
private fun MenuRow(entry: MenuEntry, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val textColor by animateColorAsState(
        when {
            !entry.enabled -> colors.onSurface.copy(alpha = ParloAlpha.disabled)
            entry.destructive -> colors.error
            entry.selected == true -> colors.primary
            else -> colors.onSurface
        },
        ParloMotion.standard(),
        label = "menu text",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressable(
                onClick = onClick,
                enabled = entry.enabled,
                role = if (entry.selected != null) Role.RadioButton else Role.Button,
                pressedScale = PressScale.Row,
            )
            .then(if (entry.selected != null) Modifier.semantics { selected = entry.selected } else Modifier)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = entry.label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
            color = textColor,
            modifier = Modifier.weight(1f),
        )
        AnimatedVisibility(
            visible = entry.selected == true,
            enter = fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy()),
            exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard()),
        ) {
            Icon(
                ParloIcons.Check,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.padding(start = 12.dp).size(18.dp),
            )
        }
    }
}

/** The ⋮ button (or another [icon]) with its [ParloMenu]. */
@Composable
fun MoreMenuButton(
    contentDescription: String,
    entries: List<MenuEntry>,
    icon: ImageVector = ParloIcons.DotsThreeVertical,
    tint: Color = Color.Unspecified,
    menuColor: Color = Color.Unspecified,
) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val iconTint by animateColorAsState(
        tint.takeOrElse { LocalContentColor.current },
        ParloMotion.standard(),
        label = "menu button tint",
    )
    Box {
        ParloIconButton(
            icon = icon,
            contentDescription = contentDescription,
            onClick = {
                haptics.tap()
                open = true
            },
            tint = iconTint,
        )
        ParloMenu(expanded = open, onDismiss = { open = false }, entries = entries, containerColor = menuColor)
    }
}

/**
 * Puts the card's top end corner on the anchor's top end corner (a little inside it), so the
 * menu covers its button; keeps it on screen. The popup is [margin] larger than the card on each
 * side, for its shadow.
 */
private class OverAnchorPosition(private val inset: Int, private val margin: Int, private val edgeGap: Int) :
    PopupPositionProvider {
    /** The corner the card grows from, the one over its button; read while drawing. */
    var origin = TransformOrigin(1f, 0f)
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        // The card covers its button from the corner nearest the screen's middle, so a button near
        // an edge or the bottom opens the menu towards the room there is, clear of the rounded
        // screen corners.
        val centre = anchorBounds.center
        val towardsEnd = if (layoutDirection == LayoutDirection.Ltr) {
            centre.x < windowSize.width / 2
        } else {
            centre.x > windowSize.width / 2
        }
        val upward = centre.y > windowSize.height / 2
        val growsRight = towardsEnd == (layoutDirection == LayoutDirection.Ltr)
        val x = if (growsRight) {
            anchorBounds.left + inset - margin
        } else {
            anchorBounds.right - popupContentSize.width - inset + margin
        }
        val y = if (upward) {
            anchorBounds.bottom - popupContentSize.height - inset + margin
        } else {
            anchorBounds.top + inset - margin
        }
        origin = TransformOrigin(if (growsRight) 0f else 1f, if (upward) 1f else 0f)
        val low = edgeGap - margin
        return IntOffset(
            x.coerceIn(low, (windowSize.width - popupContentSize.width - low).coerceAtLeast(low)),
            y.coerceIn(low, (windowSize.height - popupContentSize.height - low).coerceAtLeast(low)),
        )
    }
}
