package io.github.alokdebnath.parlo.core.designsystem.component

import android.os.Build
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
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.platform.LocalLayoutDirection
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
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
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
 * tints the glass, or fills the card when blur is unavailable; it defaults to the theme's raised
 * surface.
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
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        )
    }
}

/** Room around the card inside the popup window, so its shadow isn't cut off. */
private val ShadowMargin = 28.dp
private val CardShape = RoundedCornerShape(CARD_RADIUS)
private val PillInset = 6.dp
private val PillShape = 18.dp
private val BlurRadius = 28.dp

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
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val origin = TransformOrigin(if (rtl) 0f else 1f, 0f)
    val maxHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } - 96.dp
    val title = stringResource(R.string.core_designsystem_menu)
    val haptics = rememberHaptics()
    // One pick per opening: a second tap in the same frame, or during the close, does nothing.
    var picked by remember { mutableStateOf(false) }
    val pick = rememberUpdatedState { entry: MenuEntry ->
        if (!picked && visible.targetState && entry.enabled) {
            picked = true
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
        transitionSpec = { tween(if (targetState) 120 else 140) },
        label = "menu alpha",
    ) { if (it) 1f else 0f }

    val scrollState = rememberScrollState()
    val latest = rememberUpdatedState(entries)
    val rowTops = remember(entries.size) { IntArray(entries.size) }
    val rowBottoms = remember(entries.size) { IntArray(entries.size) }
    val slide = remember(entries.size) { SlideHighlight() }
    val glass = rememberGlassSurface(containerColor)

    Popup(
        popupPositionProvider = remember(inset, margin) { OverAnchorPosition(inset, margin) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Box(
            Modifier
                .padding(ShadowMargin)
                .graphicsLayer {
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                    this.alpha = alpha
                    transformOrigin = origin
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
 * The card's surface: the screen behind it blurred under a tint of [color], or [color] opaque
 * when there is no [LocalHazeState] or the phone can't blur (before Android 12).
 */
@Composable
private fun rememberGlassSurface(color: Color): Modifier {
    val state = LocalHazeState.current
    if (state == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return Modifier.background(color)
    val tint = color.copy(alpha = if (color.luminance() < 0.5f) 0.7f else 0.78f)
    val style = remember(tint) {
        HazeBlurStyle {
            blurRadius(BlurRadius)
            noiseFactor(0f)
            colorEffects(listOf(HazeColorEffect.tint(tint)))
        }
    }
    return Modifier.hazeBlur(input = HazeInput.Sources(state), style = style)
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
                Icons.Filled.Check,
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
    icon: ImageVector = Icons.Filled.MoreVert,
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
private class OverAnchorPosition(private val inset: Int, private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width - inset + margin
        } else {
            anchorBounds.left + inset - margin
        }
        val y = anchorBounds.top + inset - margin
        return IntOffset(
            x.coerceIn(-margin, (windowSize.width - popupContentSize.width + margin).coerceAtLeast(-margin)),
            y.coerceIn(-margin, (windowSize.height - popupContentSize.height + margin).coerceAtLeast(-margin)),
        )
    }
}
