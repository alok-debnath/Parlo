package io.github.alokdebnath.parlo.feature.incall

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import io.github.alokdebnath.parlo.core.data.settings.SettingsRepository
import io.github.alokdebnath.parlo.core.designsystem.component.ParloBackButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloButton
import io.github.alokdebnath.parlo.core.designsystem.component.ParloIconButton
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.motion.rememberHaptics
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallCapability
import io.github.alokdebnath.parlo.core.model.CallDirection
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.model.CallStyle
import io.github.alokdebnath.parlo.core.model.CallerInfo
import io.github.alokdebnath.parlo.core.model.DisconnectReason
import io.github.alokdebnath.parlo.core.model.NumberPresentation
import io.github.alokdebnath.parlo.core.model.OngoingCall
import io.github.alokdebnath.parlo.core.model.PhoneAccount
import io.github.alokdebnath.parlo.core.recording.RecordingProblem
import io.github.alokdebnath.parlo.core.telecom.CallsState
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** The call screen of each design, shown with a made-up caller so nothing real is touched. */
@Serializable
data object CallDesignPreviewKey : NavKey

/** Which call screen the preview shows. */
private enum class PreviewStage { Ringing, Active, Ended }

/** A made-up number from the range reserved for fiction; nothing is dialled. */
private const val SAMPLE_NUMBER = "+1 202 555 0143"
private const val SAMPLE_CALL_ID = "preview"
private const val SAMPLE_ELAPSED_MILLIS = 134_000L

@HiltViewModel
class CallDesignPreviewViewModel @Inject constructor(
    private val settings: SettingsRepository,
    contacts: ContactsRepository,
) : ViewModel() {
    /** The saved call settings; null until read. */
    val saved: StateFlow<CallSettings?> = settings.callSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The user's own card when there is one, else a friendly stand-in. */
    val sampleCard: StateFlow<SampleCard?> = contacts.observeProfile()
        .map { profile -> SampleCard(profile?.name?.takeIf { it.isNotBlank() }, profile?.photoUri) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun use(style: CallStyle) {
        viewModelScope.launch { settings.updateCallSettings { it.copy(callStyle = style) } }
    }
}

/** The name and picture the preview's caller takes from the user's own card; null name: use the sample. */
data class SampleCard(val name: String?, val photoUri: String?)

/** Stands in for a call: only the moves between the preview's screens do anything. */
private class PreviewCallActions(
    private val onAnswer: () -> Unit,
    private val onDecline: () -> Unit,
    private val onEnd: () -> Unit,
) : CallActions {
    override val recordingErrors: Flow<RecordingProblem> = emptyFlow()

    override fun answer(call: OngoingCall) = onAnswer()

    override fun decline(call: OngoingCall, message: String?) = onDecline()

    override fun hangUp(call: OngoingCall) = onEnd()

    override fun endAndAnswer(call: OngoingCall) = Unit

    override fun callBack(call: OngoingCall) = Unit

    override fun callTyped(call: OngoingCall) = Unit

    override fun toggleHold(call: OngoingCall) = Unit

    override fun toggleMute(muted: Boolean) = Unit

    override fun toggleSpeaker() = Unit

    override fun setRoute(route: AudioRoute) = Unit

    override fun playDtmf(call: OngoingCall, digit: Char) = Unit

    override fun stopTone() = Unit

    override fun typePlus(call: OngoingCall) = Unit

    override fun clearTyped() = Unit

    override fun setNote(call: OngoingCall, text: String) = Unit

    override fun continuePostDial(call: OngoingCall, proceed: Boolean) = Unit

    override fun merge() = Unit

    override fun swap() = Unit

    override fun separate(child: OngoingCall) = Unit

    override fun requestAddCall() = Unit

    override fun selectAccount(call: OngoingCall, account: PhoneAccount, remember: Boolean) = Unit

    override fun toggleRecording(call: OngoingCall) = Unit

    override fun sendToAssistant(call: OngoingCall) = Unit

    override fun takeOver(call: OngoingCall) = Unit

    override fun setListening(call: OngoingCall, on: Boolean) = Unit
}

private fun sampleCall(state: CallState, connectedAtMillis: Long?) = OngoingCall(
    id = SAMPLE_CALL_ID,
    number = SAMPLE_NUMBER,
    presentation = NumberPresentation.Allowed,
    state = state,
    direction = CallDirection.Incoming,
    connectedAtMillis = connectedAtMillis,
    capabilities = setOf(CallCapability.Hold, CallCapability.Mute, CallCapability.RespondViaText),
    isConference = false,
    childIds = emptyList(),
    parentId = null,
    account = null,
    postDialWait = null,
    disconnectReason = if (state == CallState.Disconnected) DisconnectReason.Remote else null,
    isEmergency = false,
)

private fun previewState(
    stage: PreviewStage,
    style: CallStyle,
    settings: CallSettings,
    caller: CallerInfo,
    now: Long,
): InCallUiState {
    val base = InCallUiState(
        callers = mapOf(SAMPLE_NUMBER to caller),
        settings = settings.copy(callStyle = style),
    )
    return when (stage) {
        PreviewStage.Ringing -> base.copy(calls = CallsState(listOf(sampleCall(CallState.Ringing, null))))

        PreviewStage.Active ->
            base.copy(calls = CallsState(listOf(sampleCall(CallState.Active, now - 12_000L)), canAddCall = true))

        PreviewStage.Ended ->
            base.copy(lastCall = sampleCall(CallState.Disconnected, now - SAMPLE_ELAPSED_MILLIS))
    }
}

/**
 * The real call screen of the design being tried, fed a made-up call: no Telecom, no audio. Answer
 * moves to the call, Decline to the ended screen, End closes the preview; the rest is inert.
 * "Use this design" saves the design on show.
 */
@Composable
fun CallDesignPreviewScreen(onBack: () -> Unit, viewModel: CallDesignPreviewViewModel = hiltViewModel()) {
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val card by viewModel.sampleCard.collectAsStateWithLifecycle()
    val settings = saved
    val sample = card
    val enter = animateFloatAsState(1f, ParloMotion.gentle(), label = "preview enter")
    LightStatusIcons()
    Box(
        Modifier
            .fillMaxSize()
            .background(Chrome)
            .graphicsLayer {
                alpha = enter.value
                val scale = 0.94f + 0.06f * enter.value
                scaleX = scale
                scaleY = scale
            },
    ) {
        if (settings != null && sample != null) {
            // The chrome is dark whatever the app theme, so its controls take the call screen's
            // colours, which read on it in light mode too.
            val base = MaterialTheme.colorScheme
            MaterialTheme(colorScheme = remember(base) { callColorScheme(base) }) {
                PreviewContent(settings, sample, onBack, onUse = viewModel::use)
            }
        }
    }
}

/** The status and navigation bar icons turn light for the dark preview, and are put back on leaving. */
@Composable
private fun LightStatusIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findWindow() ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val statusWasLight = controller.isAppearanceLightStatusBars
        val navigationWasLight = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        onDispose {
            controller.isAppearanceLightStatusBars = statusWasLight
            controller.isAppearanceLightNavigationBars = navigationWasLight
        }
    }
}

private tailrec fun Context.findWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findWindow()
    else -> null
}

@Composable
private fun PreviewContent(settings: CallSettings, card: SampleCard, onBack: () -> Unit, onUse: (CallStyle) -> Unit) {
    var picked by rememberSaveable { mutableStateOf<CallStyle?>(null) }
    var stage by rememberSaveable { mutableStateOf(PreviewStage.Ringing) }
    val style = picked ?: settings.callStyle
    val back by rememberUpdatedState(onBack)
    val actions = remember {
        PreviewCallActions(
            onAnswer = { stage = PreviewStage.Active },
            onDecline = { stage = PreviewStage.Ended },
            onEnd = { back() },
        )
    }
    val name = card.name ?: stringResource(R.string.feature_incall_preview_sample_name)
    val caller = remember(name, card.photoUri) {
        CallerInfo(SAMPLE_NUMBER, contactId = null, name = name, photoUri = card.photoUri, numberLabel = null)
    }
    val haptics = rememberHaptics()
    val styles = CallStyle.entries
    val index = styles.indexOf(style)
    val isCurrent = style == settings.callStyle

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        // The bars' room is padded, not consumed, so the call screen inside the frame keeps its own.
        Column(
            Modifier
                .fillMaxSize()
                .padding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical).asPaddingValues()),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ParloBackButton(onBack = onBack)
                Text(
                    stringResource(R.string.feature_incall_preview_label),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
            Segments(
                options = PreviewStage.entries,
                selected = stage,
                label = { it.label() },
                onSelect = {
                    haptics.tick()
                    stage = it
                },
                modifier = Modifier.align(Alignment.CenterHorizontally).width(300.dp),
            )
            PhoneFrame(Modifier.weight(1f).fillMaxWidth().padding(vertical = 20.dp)) {
                Crossfade(style, animationSpec = ParloMotion.standard(), label = "design") { shown ->
                    // The same moment in the call for every design, so they can be compared.
                    val now = remember(stage) { System.currentTimeMillis() }
                    val state = remember(stage, shown, settings, caller) {
                        previewState(stage, shown, settings, caller, now)
                    }
                    CallScreenHost(state, actions, onFinished = {})
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 4.dp, bottom = 20.dp)
                    .pointerInput(style) {
                        var travel = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { travel = 0f },
                            onHorizontalDrag = { _, delta -> travel += delta },
                            onDragEnd = {
                                val next = index + if (travel < 0) 1 else -1
                                if (abs(travel) > SWIPE_DISTANCE && next in styles.indices) {
                                    haptics.tick()
                                    picked = styles[next]
                                }
                            },
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ParloIconButton(
                        icon = ParloIcons.CaretLeft,
                        contentDescription = stringResource(R.string.feature_incall_preview_previous),
                        onClick = { picked = styles[index - 1] },
                        enabled = index > 0,
                    )
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedContent(
                            targetState = style,
                            transitionSpec = {
                                fadeIn(ParloMotion.standard()) togetherWith fadeOut(ParloMotion.standard())
                            },
                            label = "design name",
                        ) { shown ->
                            Text(
                                shown.previewLabel(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        PageDots(styles.size, index)
                    }
                    ParloIconButton(
                        icon = ParloIcons.CaretLeft,
                        contentDescription = stringResource(R.string.feature_incall_preview_next),
                        onClick = { picked = styles[index + 1] },
                        enabled = index < styles.lastIndex,
                        modifier = Modifier.graphicsLayer { rotationZ = 180f },
                    )
                }
                Crossfade(isCurrent, animationSpec = ParloMotion.standard(), label = "use button") { current ->
                    ParloButton(
                        text = stringResource(
                            if (current) {
                                R.string.feature_incall_preview_in_use
                            } else {
                                R.string.feature_incall_preview_use
                            },
                        ),
                        onClick = {
                            if (!current) {
                                haptics.confirm()
                                onUse(style)
                            }
                            onBack()
                        },
                        icon = if (current) ParloIcons.Check else null,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    )
                }
            }
        }
    }
}

/**
 * A phone-sized frame: [content] is laid out at the full size of this device's screen, then drawn
 * smaller inside rounded corners and a soft shadow, so it reads as a preview and not the real thing.
 */
@Composable
private fun PhoneFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val screen = LocalConfiguration.current
    val aspect = screen.screenWidthDp.toFloat() / screen.screenHeightDp
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val width = minOf(maxWidth * FRAME_WIDTH_SHARE, maxHeight * aspect)
        val height = width / aspect
        val scale = width.value / screen.screenWidthDp
        val shape = RoundedCornerShape(36.dp)
        Box(
            Modifier
                .size(width, height)
                .shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
            contentAlignment = Alignment.TopStart,
        ) {
            // Laid out at the whole screen's size, whatever room the frame has, then drawn smaller.
            Box(
                Modifier
                    .layout { measurable, _ ->
                        val full = Constraints.fixed(
                            screen.screenWidthDp.dp.roundToPx(),
                            screen.screenHeightDp.dp.roundToPx(),
                        )
                        val placeable = measurable.measure(full)
                        layout(width.roundToPx(), height.roundToPx()) { placeable.place(0, 0) }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    },
            ) { content() }
        }
    }
}

private const val FRAME_WIDTH_SHARE = 0.78f

private const val SWIPE_DISTANCE = 60f

/** The dots under the call: one per design, the one on show stretched and bright. */
@Composable
private fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val on = index == current
            val width by animateFloatAsState(if (on) 18f else 6f, ParloMotion.bouncy(), label = "dot width")
            val color by animateColorAsState(
                if (on) Color.White else Color.White.copy(alpha = 0.35f),
                ParloMotion.standard(),
                label = "dot colour",
            )
            Box(Modifier.size(width.dp, 6.dp).clip(CircleShape).background(color))
        }
    }
}

/** A row of labelled choices in a pill; the chosen one is filled. */
@Composable
private fun <T> Segments(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            val fill by animateColorAsState(
                if (on) Color.White.copy(alpha = 0.24f) else Color.Transparent,
                ParloMotion.standard(),
                label = "segment fill",
            )
            val text = label(option)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(fill)
                    .pressable(onClick = { onSelect(option) }, role = Role.Tab, haptic = false)
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = Color.White,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PreviewStage.label() = stringResource(
    when (this) {
        PreviewStage.Ringing -> R.string.feature_incall_preview_stage_ringing
        PreviewStage.Active -> R.string.feature_incall_preview_stage_active
        PreviewStage.Ended -> R.string.feature_incall_preview_stage_ended
    },
)

@Composable
private fun CallStyle.previewLabel() = stringResource(
    when (this) {
        CallStyle.Poster -> R.string.feature_incall_preview_design_poster
        CallStyle.OneUi -> R.string.feature_incall_preview_design_oneui
        CallStyle.Classic -> R.string.feature_incall_preview_design_classic
    },
)

/** Behind the preview's controls and around the call screen. */
private val Chrome = Color(0xFF0B0D12)
