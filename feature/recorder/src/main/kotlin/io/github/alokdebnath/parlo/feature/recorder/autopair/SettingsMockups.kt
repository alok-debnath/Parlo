package io.github.alokdebnath.parlo.feature.recorder.autopair

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.feature.recorder.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Small moving pictures of the system screens the user goes through to switch the pairing helper
 * on: a finger moves to what to tap, taps it, and the screen answers, on a loop. Every mock is
 * laid out on a fixed 280 × 216 dp screen, so the finger's targets are plain coordinates.
 */

private val MockWidth = 280.dp
private val MockHeight = 216.dp
private val TopBar = 48.dp

/** What the finger taps in the mocks; each is marked on its element with [spot]. */
private enum class Spot { ListRow, Ok, Menu, MenuItem, Switch, Allow }

/**
 * Where each [Spot] is on the mock's screen, measured from the laid-out elements, so the finger
 * lands on them whatever the font size or language.
 */
private class Spots {
    var screen: LayoutCoordinates? = null
    val marks = HashMap<Spot, LayoutCoordinates>()

    /** The middle of [spot] on the screen, or null while it isn't laid out. */
    fun centre(spot: Spot): Offset? {
        val screen = screen?.takeIf { it.isAttached } ?: return null
        val mark = marks[spot]?.takeIf { it.isAttached } ?: return null
        val size = mark.size
        return screen.localPositionOf(mark, Offset(size.width / 2f, size.height / 2f))
    }
}

/** Marks this element as [spot], for the finger to aim at. */
private fun Modifier.spot(spots: Spots, spot: Spot): Modifier = onGloballyPositioned { spots.marks[spot] = it }

/** One beat of a mock's loop. */
private sealed interface Beat {
    /** The finger glides to the middle of [to]. */
    data class Move(val to: Spot) : Beat

    /** The finger presses where it is, and the screen changes to [scene]. */
    data class Tap(val scene: Int) : Beat

    data class Wait(val millis: Long) : Beat
}

/**
 * Plays [script] on a loop over [screen], which draws the given scene and marks its targets in
 * the [Spots] it gets. With animations off in the phone's settings, it shows [stillScene] with
 * the finger resting on [stillSpot].
 */
@Composable
private fun MockScreen(
    description: String,
    script: List<Beat>,
    stillScene: Int,
    stillSpot: Spot,
    modifier: Modifier = Modifier,
    screen: @Composable BoxScope.(scene: Int, spots: Spots) -> Unit,
) {
    var scene by remember { mutableIntStateOf(0) }
    val spots = remember { Spots() }
    val density = LocalDensity.current

    /** Waits a few frames for [spot] to be laid out (it may have just appeared), then gives its middle. */
    suspend fun aimAt(spot: Spot): DpOffset? {
        repeat(SPOT_WAIT_FRAMES) {
            spots.centre(spot)?.let { at -> return with(density) { DpOffset(at.x.toDp(), at.y.toDp()) } }
            withFrameNanos { }
        }
        return null
    }
    val finger = remember { Animatable(FingerRest, DpOffset.VectorConverter) }
    val press = remember { Animatable(0f) }
    val ripple = remember { Animatable(0f) }
    val fingerAlpha = remember { Animatable(0f) }

    // Starting the loop again fades the screen out and back, so going back to the first scene
    // never shows as a page sliding back.
    val screenAlpha = remember { Animatable(1f) }
    LaunchedEffect(script) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            scene = stillScene
            aimAt(stillSpot)?.let { finger.snapTo(it) }
            fingerAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        while (true) {
            if (scene != 0) {
                screenAlpha.animateTo(0f, tween(RESET_FADE_MILLIS))
                scene = 0
                delay(RESET_SETTLE_MILLIS)
                screenAlpha.animateTo(1f, tween(RESET_FADE_MILLIS))
            }
            finger.snapTo(FingerRest)
            fingerAlpha.animateTo(1f, tween(250))
            for (beat in script) {
                when (beat) {
                    is Beat.Move -> aimAt(beat.to)?.let { finger.animateTo(it, ParloMotion.gentle()) }

                    is Beat.Tap -> {
                        press.animateTo(1f, tween(110))
                        launch {
                            ripple.snapTo(0f)
                            ripple.animateTo(1f, tween(520))
                        }
                        scene = beat.scene
                        press.animateTo(0f, ParloMotion.bouncy())
                    }

                    is Beat.Wait -> delay(beat.millis)
                }
            }
            fingerAlpha.animateTo(0f, tween(250))
            delay(LOOP_PAUSE_MILLIS)
        }
    }
    val outline = MaterialTheme.colorScheme.outlineVariant
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(MockWidth, MockHeight)
                .shadow(10.dp, MockShape)
                .clip(MockShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(1.dp, outline, MockShape)
                .onGloballyPositioned { spots.screen = it }
                .clearAndSetSemantics { contentDescription = description },
        ) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = screenAlpha.value }) { screen(scene, spots) }
            // The finger: a soft disc with a ring, pressing in on a tap, and a ring spreading from it.
            val ink = MaterialTheme.colorScheme.onSurface
            Box(
                Modifier
                    .offset {
                        val at = finger.value
                        IntOffset((at.x - FingerSize / 2).roundToPx(), (at.y - FingerSize / 2).roundToPx())
                    }
                    .size(FingerSize)
                    .graphicsLayer {
                        alpha = fingerAlpha.value
                        val s = 1f - 0.18f * press.value
                        scaleX = s
                        scaleY = s
                    }
                    .drawBehind {
                        val spread = ripple.value
                        if (spread in 0.001f..0.999f) {
                            drawCircle(
                                ink.copy(alpha = 0.25f * (1f - spread)),
                                radius = size.minDimension / 2 * (1f + 1.4f * spread),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                        drawCircle(ink.copy(alpha = 0.16f + 0.12f * press.value))
                        drawCircle(
                            ink.copy(alpha = 0.45f),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        drawCircle(ink.copy(alpha = 0.55f), radius = 3.dp.toPx(), center = center)
                    },
            )
        }
    }
}

private val MockShape = RoundedCornerShape(22.dp)
private val FingerSize = 30.dp
private val FingerRest = DpOffset(210.dp, 196.dp)
private const val LOOP_PAUSE_MILLIS = 700L
private const val SPOT_WAIT_FRAMES = 30
private const val RESET_FADE_MILLIS = 220
private const val RESET_SETTLE_MILLIS = 450L

/**
 * Accessibility → Parlo pairing → the "Restricted setting" message → OK. That first try is what
 * makes "Allow restricted settings" appear in App info.
 */
@Composable
internal fun RestrictedMessageMock(modifier: Modifier = Modifier) {
    MockScreen(
        description = stringResource(R.string.feature_recorder_autopair_mock_restricted_description),
        script = remember {
            listOf(
                Beat.Wait(400),
                Beat.Move(Spot.ListRow),
                Beat.Tap(scene = 1),
                Beat.Wait(1_100),
                Beat.Move(Spot.Ok),
                Beat.Tap(scene = 0),
                Beat.Wait(900),
            )
        },
        stillScene = 1,
        stillSpot = Spot.Ok,
        modifier = modifier,
    ) { scene, spots ->
        AccessibilityList(spots)
        Dialog(visible = scene == 1) {
            DialogTitle(stringResource(R.string.feature_recorder_autopair_mock_restricted_title))
            Placeholder(Modifier.fillMaxWidth())
            Placeholder(Modifier.fillMaxWidth(0.7f))
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.feature_recorder_autopair_mock_ok),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.End).padding(end = 6.dp).spot(spots, Spot.Ok),
            )
        }
    }
}

/** App info → ⋮ → Allow restricted settings → the PIN prompt. */
@Composable
internal fun AllowRestrictedMock(modifier: Modifier = Modifier) {
    MockScreen(
        description = stringResource(R.string.feature_recorder_autopair_mock_allow_description),
        script = remember {
            listOf(
                Beat.Wait(400),
                Beat.Move(Spot.Menu),
                Beat.Tap(scene = 1),
                Beat.Wait(800),
                Beat.Move(Spot.MenuItem),
                Beat.Tap(scene = 2),
                Beat.Wait(1_600),
            )
        },
        stillScene = 1,
        stillSpot = Spot.MenuItem,
        modifier = modifier,
    ) { scene, spots ->
        Column(Modifier.fillMaxSize()) {
            MockTopBar(stringResource(R.string.feature_recorder_autopair_mock_app_info), menu = spots)
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        ParloIcons.Phone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text("Parlo", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Placeholder(Modifier.width(96.dp).height(28.dp), RoundedCornerShape(14.dp))
                    Placeholder(Modifier.width(96.dp).height(28.dp), RoundedCornerShape(14.dp))
                }
                Placeholder(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth())
            }
        }
        // The overflow menu drops from the top-right corner, over the ⋮ it came from.
        AnimatedVisibility(
            visible = scene == 1,
            enter = fadeIn(ParloMotion.standard()) +
                scaleIn(ParloMotion.standard(), initialScale = 0.85f, transformOrigin = TopEnd),
            exit = fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard(), targetScale = 0.9f),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp),
        ) {
            Column(
                Modifier
                    .width(176.dp)
                    .shadow(8.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(vertical = 6.dp),
            ) {
                Text(
                    stringResource(R.string.feature_recorder_autopair_mock_allow_restricted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).spot(spots, Spot.MenuItem),
                )
            }
        }
        // Allowing asks for the screen lock.
        AnimatedVisibility(
            visible = scene == 2,
            enter = fadeIn(ParloMotion.standard()) + slideInVertically(ParloMotion.standard()) { it },
            exit = fadeOut(ParloMotion.standard()) + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.inverseSurface)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    ParloIcons.LockSimple,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    stringResource(R.string.feature_recorder_autopair_mock_pin),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        }
    }
}

/** Accessibility → Parlo pairing → its switch → Allow → on. */
@Composable
internal fun TurnOnHelperMock(modifier: Modifier = Modifier) {
    MockScreen(
        description = stringResource(R.string.feature_recorder_autopair_mock_turn_on_description),
        script = remember {
            listOf(
                Beat.Wait(400),
                Beat.Move(Spot.ListRow),
                Beat.Tap(scene = 1),
                Beat.Wait(600),
                Beat.Move(Spot.Switch),
                Beat.Tap(scene = 2),
                Beat.Wait(800),
                Beat.Move(Spot.Allow),
                Beat.Tap(scene = 3),
                Beat.Wait(1_600),
            )
        },
        stillScene = 2,
        stillSpot = Spot.Allow,
        modifier = modifier,
    ) { scene, spots ->
        AnimatedContent(
            targetState = scene >= 1,
            transitionSpec = {
                (slideInHorizontally(ParloMotion.standard()) { it / 3 } + fadeIn(ParloMotion.standard()))
                    .togetherWith(
                        slideOutHorizontally(ParloMotion.standard()) { -it / 3 } + fadeOut(ParloMotion.standard()),
                    )
            },
            label = "mock page",
        ) { onPage ->
            if (onPage) HelperPage(on = scene == 3, spots) else AccessibilityList(spots)
        }
        Dialog(visible = scene == 2) {
            DialogTitle(stringResource(R.string.feature_recorder_autopair_mock_full_control))
            Placeholder(Modifier.fillMaxWidth(0.8f))
            Spacer(Modifier.height(4.dp))
            DialogButton(
                stringResource(R.string.feature_recorder_autopair_mock_allow),
                primary = true,
                modifier = Modifier.spot(spots, Spot.Allow),
            )
            DialogButton(stringResource(R.string.feature_recorder_autopair_mock_deny), primary = false)
        }
    }
}

@Composable
private fun AccessibilityList(spots: Spots) {
    Column(Modifier.fillMaxSize()) {
        MockTopBar(stringResource(R.string.feature_recorder_autopair_mock_accessibility))
        Text(
            stringResource(R.string.feature_recorder_autopair_mock_downloaded_apps),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp).height(18.dp),
        )
        // The row the finger aims for.
        Row(
            Modifier.fillMaxWidth().height(48.dp).spot(spots, Spot.ListRow).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    ParloIcons.Phone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Column {
                Text(
                    stringResource(R.string.feature_recorder_autopair_service_label),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.feature_recorder_autopair_mock_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        PlaceholderRow()
        PlaceholderRow()
    }
}

@Composable
private fun HelperPage(on: Boolean, spots: Spots) {
    Column(Modifier.fillMaxSize()) {
        MockTopBar(stringResource(R.string.feature_recorder_autopair_service_label))
        Row(
            Modifier
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.feature_recorder_autopair_mock_use_helper),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            MockSwitch(on, Modifier.spot(spots, Spot.Switch))
        }
        Placeholder(Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Placeholder(Modifier.padding(horizontal = 16.dp).fillMaxWidth(0.6f))
    }
}

@Composable
private fun MockSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val track by animateColorAsState(
        if (on) colors.primary else colors.surfaceContainerHighest,
        ParloMotion.standard(),
        label = "track",
    )
    val thumb by animateColorAsState(
        if (on) colors.onPrimary else colors.outline,
        ParloMotion.standard(),
        label = "thumb",
    )
    val x by animateDpAsState(if (on) 18.dp else 2.dp, ParloMotion.bouncy(), label = "thumb x")
    Box(modifier.size(40.dp, 24.dp).clip(CircleShape).background(track)) {
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 2.dp.roundToPx()) }
                .size(20.dp)
                .clip(CircleShape)
                .background(thumb),
        )
    }
}

/** A top bar; with [menu], it has a ⋮ marked as [Spot.Menu] in those spots. */
@Composable
private fun MockTopBar(title: String, menu: Spots? = null) {
    Row(
        Modifier.fillMaxWidth().height(TopBar).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            ParloIcons.CaretLeft,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
        if (menu != null) {
            Icon(
                ParloIcons.DotsThreeVertical,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp).spot(menu, Spot.Menu),
            )
        }
    }
}

/** A system dialog over a dimmed screen. */
@Composable
private fun BoxScope.Dialog(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(ParloMotion.standard()),
        exit = fadeOut(ParloMotion.standard()),
        modifier = Modifier.matchParentSize(),
    ) {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .animateEnterExit(
                        enter = scaleIn(ParloMotion.bouncy(), initialScale = 0.9f),
                        exit = scaleOut(ParloMotion.standard(), targetScale = 0.95f),
                    )
                    .width(232.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun DialogTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
}

@Composable
private fun DialogButton(text: String, primary: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(
                if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun PlaceholderRow() {
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Placeholder(Modifier.size(28.dp), CircleShape)
        Placeholder(Modifier.fillMaxWidth(0.6f))
    }
}

@Composable
private fun Placeholder(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(4.dp)) {
    Box(modifier.height(8.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

private val TopEnd = TransformOrigin(1f, 0f)
