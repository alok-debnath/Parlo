package io.github.alokdebnath.parlo.feature.recorder.autopair

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.alokdebnath.parlo.core.designsystem.component.ButtonStyle
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import io.github.alokdebnath.parlo.feature.recorder.R

/** What the overlay shows: a stage while working, or the end. */
internal sealed interface OverlayState {
    data class Working(val stage: AutoPairStage) : OverlayState

    data object Done : OverlayState

    data class Failed(val reason: AutoPairFailure) : OverlayState
}

/**
 * A small card at the bottom of the screen while the helper works in Settings, saying what it is
 * doing and offering Stop. It is an accessibility overlay, so it needs no "draw over other apps"
 * permission; it takes no focus, and touches outside it reach Settings.
 */
internal class AutoPairOverlay(private val context: Context, private val onStop: () -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var state by mutableStateOf<OverlayState>(OverlayState.Working(AutoPairStage.OpeningSettings))
    private var shown = false
    private var aside = false

    fun show(next: OverlayState) {
        state = next
        shown = true
        attach()
    }

    fun hide() {
        shown = false
        detach()
    }

    /** Takes the card off the screen while [away], keeping what it says, and puts it back after. */
    fun stepAside(away: Boolean) {
        if (away == aside) return
        aside = away
        if (away) {
            detach()
        } else if (shown) {
            attach()
        }
    }

    private fun attach() {
        if (view != null || aside) return
        val owner = OverlayOwner().also { it.start() }
        val compose = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { ParloTheme { OverlayCard(state, onStop) } }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            title = "Parlo pairing"
        }
        runCatching { windows.addView(compose, params) }.onSuccess {
            view = compose
            this.owner = owner
        }.onFailure { owner.destroy() }
    }

    private fun detach() {
        view?.let { runCatching { windows.removeView(it) } }
        owner?.destroy()
        view = null
        owner = null
    }

    /** Where the card is on screen, so a tap gesture never lands on it; null when hidden. */
    fun bounds(): Rect? = view?.takeIf { it.isAttachedToWindow }?.let { v ->
        val location = IntArray(2)
        v.getLocationOnScreen(location)
        Rect(location[0], location[1], location[0] + v.width, location[1] + v.height)
    }
}

@Composable
private fun OverlayCard(state: OverlayState, onStop: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .shadow(16.dp, shape)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                StateIcon(state)
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(
                        stringResource(
                            when (state) {
                                is OverlayState.Working -> R.string.feature_recorder_autopair_overlay_title
                                OverlayState.Done -> R.string.feature_recorder_autopair_overlay_done
                                is OverlayState.Failed -> R.string.feature_recorder_autopair_overlay_failed
                            },
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AnimatedContent(
                        targetState = state,
                        transitionSpec = {
                            (fadeIn(ParloMotion.standard()) + slideInVertically(ParloMotion.standard()) { it / 2 })
                                .togetherWith(fadeOut(ParloMotion.standard()) + slideOutVertically { -it / 2 })
                        },
                        label = "overlay stage",
                    ) { shown ->
                        Text(
                            stringResource(shown.line()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state is OverlayState.Working) {
                    ParloButton(
                        text = stringResource(R.string.feature_recorder_autopair_stop),
                        onClick = onStop,
                        style = ButtonStyle.Text,
                    )
                }
            }
            val fraction by animateFloatAsState(
                when (state) {
                    is OverlayState.Working -> (state.stage.ordinal + 1f) / (AutoPairStage.entries.size + 1)
                    else -> 1f
                },
                ParloMotion.gentle(),
                label = "overlay progress",
            )
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp).height(4.dp).clip(CircleShape),
                color = if (state is OverlayState.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun StateIcon(state: OverlayState) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = state is OverlayState.Working,
            transitionSpec = {
                (fadeIn(ParloMotion.standard()) + scaleIn(ParloMotion.bouncy(), initialScale = 0.6f))
                    .togetherWith(fadeOut(ParloMotion.standard()) + scaleOut(ParloMotion.standard()))
            },
            label = "overlay icon",
        ) { working ->
            if (working) {
                CircularProgressIndicator(
                    Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Icon(
                    if (state is OverlayState.Failed) ParloIcons.WarningCircle else ParloIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun OverlayState.line(): Int = when (this) {
    is OverlayState.Working -> stage.line()
    OverlayState.Done -> R.string.feature_recorder_autopair_overlay_done_text
    is OverlayState.Failed -> reason.message()
}

internal fun AutoPairStage.line(): Int = when (this) {
    AutoPairStage.OpeningSettings -> R.string.feature_recorder_autopair_stage_opening
    AutoPairStage.TurningOnWireless -> R.string.feature_recorder_autopair_stage_turning_on
    AutoPairStage.AllowingNetwork -> R.string.feature_recorder_autopair_stage_network
    AutoPairStage.OpeningPairing -> R.string.feature_recorder_autopair_stage_pairing_dialog
    AutoPairStage.ReadingCode -> R.string.feature_recorder_autopair_stage_reading
    AutoPairStage.Pairing -> R.string.feature_recorder_autopair_stage_pairing
    AutoPairStage.StartingRecorder -> R.string.feature_recorder_autopair_stage_starting
}

internal fun AutoPairFailure.message(): Int = when (this) {
    AutoPairFailure.SettingsNotRecognised -> R.string.feature_recorder_autopair_failed_settings
    AutoPairFailure.CodeNotFound -> R.string.feature_recorder_autopair_failed_code
    AutoPairFailure.PairingFailed -> R.string.feature_recorder_autopair_failed_pairing
    AutoPairFailure.RecorderDidNotStart -> R.string.feature_recorder_autopair_failed_start
    AutoPairFailure.Stopped -> R.string.feature_recorder_autopair_failed_stopped
}

/** The lifecycle a Compose view needs outside an activity. */
private class OverlayOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry

    fun start() {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        if (registry.currentState != Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.DESTROYED
    }
}
