package io.github.alokdebnath.parlo.core.designsystem.component

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.designsystem.icon.ParloIcons
import io.github.alokdebnath.parlo.core.designsystem.motion.ParloMotion
import io.github.alokdebnath.parlo.core.designsystem.motion.PressScale
import io.github.alokdebnath.parlo.core.designsystem.motion.pressable
import io.github.alokdebnath.parlo.core.designsystem.theme.Backdrop
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloThemeExtras
import io.github.alokdebnath.parlo.core.designsystem.theme.raisedOn
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A compact player for one audio file (a call recording or a voice message): play/pause, a
 * scrubbable progress bar and the time. The file is opened only when first played, off the main
 * thread; playback takes audio focus and stops when the player leaves the screen.
 */
@Composable
fun AudioClipPlayer(
    /** A `content://` URI or a file path. */
    location: String,
    durationMillis: Long,
    playLabel: String,
    pauseLabel: String,
    modifier: Modifier = Modifier,
    unavailableLabel: String = "",
    positionLabel: String = "",
    /** Called each time playback starts. */
    onPlay: () -> Unit = {},
    /** Starts playing as soon as it appears, for a player opened by a Play button. */
    autoPlay: Boolean = false,
    /** Called when the recording plays to its end. */
    onFinished: () -> Unit = {},
    /** Shows a close button at the end, for a player opened in place of something else. */
    onClose: (() -> Unit)? = null,
    closeLabel: String = "",
    /** The surface the player sits on, which its own fill is raised from. */
    backdrop: Backdrop = Backdrop.Card,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(location) { ClipPlayer(context.applicationContext, location) }
    var playing by remember(location) { mutableStateOf(false) }
    var failed by remember(location) { mutableStateOf(false) }
    var position by remember(location) { mutableIntStateOf(0) }
    var dragging by remember(location) { mutableStateOf<Float?>(null) }
    val total = durationMillis.toInt().coerceAtLeast(1)

    DisposableEffect(player) { onDispose { player.release() } }
    ClipOutputEffects(player, onResumed = { result ->
        failed = result == PlayResult.Failed
        playing = result == PlayResult.Started
    }, onStopped = { playing = false })
    if (autoPlay) {
        LaunchedEffect(player) {
            val result = player.play()
            failed = result == PlayResult.Failed
            playing = result == PlayResult.Started
            if (playing) onPlay()
        }
    }
    LaunchedEffect(playing) {
        while (playing) {
            position = player.position
            if (!player.isPlaying) {
                playing = false
                if (player.completed) {
                    position = 0
                    onFinished()
                }
            }
            delay(TICK_MILLIS)
        }
    }

    val bars by produceState<FloatArray?>(null, location) {
        value = Waveform.of(context.applicationContext, location, BARS, durationMillis)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            // A pill, like the Play button it grows from.
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.raisedOn(backdrop))
            .padding(start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .pressable(onClick = {
                    if (playing) {
                        player.pause()
                        playing = false
                    } else {
                        scope.launch {
                            val result = player.play()
                            failed = result == PlayResult.Failed
                            playing = result == PlayResult.Started
                            if (playing) onPlay()
                        }
                    }
                }, pressedScale = PressScale.Icon)
                .padding(7.dp)
                .clip(CircleShape)
                .background(
                    if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
                )
                .semantics {
                    contentDescription = if (playing) pauseLabel else playLabel
                    if (failed) stateDescription = unavailableLabel
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = if (failed) {
                    2
                } else if (playing) {
                    1
                } else {
                    0
                },
                transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                label = "play-pause",
            ) { icon ->
                Icon(
                    when (icon) {
                        2 -> ParloIcons.WarningCircle
                        1 -> ParloIcons.PauseFill
                        else -> ParloIcons.PlayFill
                    },
                    contentDescription = null,
                    tint = if (failed) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        // Position ticks ten times a second; the bar glides between ticks.
        val smooth by animateFloatAsState(
            targetValue = position.toFloat() / total,
            animationSpec = if (playing) tween(TICK_MILLIS.toInt(), easing = LinearEasing) else snap(),
            label = "progress",
        )
        // Read only while drawing, so playback redraws the bar without recomposing the player.
        WaveformBar(
            bars = bars,
            fraction = { dragging ?: smooth },
            onScrub = { dragging = it },
            onScrubEnd = {
                dragging?.let {
                    position = (it * total).toInt()
                    scope.launch { player.seekTo(position) }
                }
                dragging = null
            },
            stateText = { clock(((dragging ?: smooth) * total).toLong()) + " / " + clock(total.toLong()) },
            label = positionLabel,
            modifier = Modifier.weight(1f).padding(start = 6.dp, end = 12.dp),
        )
        Text(
            text = clock(if (playing || position > 0) position.toLong() else total.toLong()),
            style = ParloThemeExtras.typography.number,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutputButton()
        if (onClose != null) {
            ParloIconButton(
                ParloIcons.X,
                closeLabel,
                onClick = {
                    player.pause()
                    playing = false
                    onClose()
                },
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}

/**
 * A recording as a single small icon, for places with no room for a player: tap to play, tap
 * again to pause. While it plays, the icon turns into a pause mark inside a thin ring that fills
 * as the clip runs.
 */
@Composable
fun ClipPlayButton(
    /** A `content://` URI or a file path. */
    location: String,
    durationMillis: Long,
    idleIcon: ImageVector,
    playLabel: String,
    pauseLabel: String,
    modifier: Modifier = Modifier,
    idleTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** A soft round fill behind the icon; transparent for a bare icon. */
    container: Color = Color.Transparent,
    unavailableLabel: String = "",
    onPlay: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(location) { ClipPlayer(context.applicationContext, location) }
    var playing by remember(location) { mutableStateOf(false) }
    var failed by remember(location) { mutableStateOf(false) }
    var position by remember(location) { mutableIntStateOf(0) }
    val total = durationMillis.toInt().coerceAtLeast(1)

    DisposableEffect(player) { onDispose { player.release() } }
    ClipOutputEffects(player, onResumed = { result ->
        failed = result == PlayResult.Failed
        playing = result == PlayResult.Started
    }, onStopped = { playing = false })
    LaunchedEffect(playing) {
        while (playing) {
            position = player.position
            if (!player.isPlaying) {
                playing = false
                if (player.completed) position = 0
            }
            delay(TICK_MILLIS)
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (playing || position > 0) position.toFloat() / total else 0f,
        animationSpec = if (playing) tween(TICK_MILLIS.toInt(), easing = LinearEasing) else tween(200),
        label = "clip progress",
    )
    val ring = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    val active = playing || position > 0
    val toggle: () -> Unit = {
        if (playing) {
            player.pause()
            playing = false
        } else {
            scope.launch {
                val result = player.play()
                failed = result == PlayResult.Failed
                playing = result == PlayResult.Started
                if (playing) onPlay()
            }
        }
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .pressable(onClick = toggle, pressedScale = PressScale.Icon)
            .semantics {
                contentDescription = if (playing) pauseLabel else playLabel
                if (failed) stateDescription = unavailableLabel
            }
            .drawBehind {
                if (container.alpha > 0f) drawCircle(container, radius = 17.dp.toPx())
                if (active) {
                    val stroke = 2.dp.toPx()
                    val inset = 11.dp.toPx()
                    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                    val topLeft = Offset(inset, inset)
                    drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    drawArc(
                        ring,
                        -90f,
                        360f * progress,
                        false,
                        topLeft,
                        arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = when {
                failed -> 2
                playing -> 1
                else -> 0
            },
            transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
            label = "clip icon",
        ) { state ->
            Icon(
                when (state) {
                    2 -> ParloIcons.WarningCircle
                    1 -> ParloIcons.PauseFill
                    else -> idleIcon
                },
                contentDescription = null,
                tint = when (state) {
                    2 -> MaterialTheme.colorScheme.error
                    1 -> ring
                    else -> idleTint
                },
                modifier = Modifier.size(if (state == 1) 14.dp else 18.dp),
            )
        }
    }
}

/** Follows the shared output choice, and lets go of the earpiece mode when the app leaves the screen. */
@Composable
private fun ClipOutputEffects(player: ClipPlayer, onResumed: (PlayResult) -> Unit, onStopped: () -> Unit) {
    val resumed by rememberUpdatedState(onResumed)
    val stopped by rememberUpdatedState(onStopped)
    LaunchedEffect(player) {
        PlaybackOutput.selected.collect { choice -> player.switchOutput(choice)?.let { resumed(it) } }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // The communication audio mode must never outlive the screen.
        if (player.holdsEarpiece) {
            player.pause()
            stopped()
        }
    }
}

/** A small icon at the end of a player that opens the list of places to hear the clip. */
@Composable
private fun OutputButton(modifier: Modifier = Modifier) {
    val options = rememberOutputOptions()
    val selected by PlaybackOutput.selected.collectAsStateWithLifecycle()
    Box(modifier) {
        MoreMenuButton(
            contentDescription = stringResource(R.string.core_designsystem_output),
            icon = selected.icon(),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            entries = options.map { choice ->
                MenuEntry(label = choice.label(), selected = choice == selected, onClick = {
                    PlaybackOutput.select(choice)
                })
            },
        )
    }
}

/**
 * The recording's waveform as rounded bars, filled up to the play position. Tap or drag to seek.
 * Before the shape is decoded it shows an even row of dots.
 */
@Composable
private fun WaveformBar(
    bars: FloatArray?,
    fraction: () -> Float,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    stateText: () -> String,
    label: String,
    modifier: Modifier = Modifier,
) {
    var width by remember { mutableFloatStateOf(1f) }
    val scrub by rememberUpdatedState(onScrub)
    val end by rememberUpdatedState(onScrubEnd)
    // Quiet by default: bars in the text colour; only what has played picks up the accent.
    val played = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    // The bars rise out of the flat placeholder once the clip's levels are read.
    val reveal = animateFloatAsState(if (bars != null) 1f else 0f, ParloMotion.gentle(), label = "waveform")
    Canvas(
        modifier = modifier
            .height(48.dp)
            .onSizeChanged { width = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    scrub((offset.x / width).coerceIn(0f, 1f))
                    end()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { end() }, onDragCancel = { end() }) { change, _ ->
                    scrub((change.position.x / width).coerceIn(0f, 1f))
                }
            }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(fraction().coerceIn(0f, 1f), 0f..1f, steps = 19)
                stateDescription = stateText()
                setProgress { target ->
                    scrub(target.coerceIn(0f, 1f))
                    end()
                    true
                }
            },
    ) {
        val count = BARS
        val step = size.width / count
        val barWidth = (step * 0.55f).coerceAtMost(3.dp.toPx())
        val maxHeight = size.height * 0.62f
        val minHeight = barWidth
        val cut = size.width * fraction().coerceIn(0f, 1f)
        for (i in 0 until count) {
            val level = (bars?.getOrNull(i) ?: 0f) * reveal.value
            val h = (minHeight + (maxHeight - minHeight) * level)
            val x = step * i + step / 2
            drawLine(
                color = if (x <= cut) played else rest,
                start = Offset(x, size.height / 2 - h / 2),
                end = Offset(x, size.height / 2 + h / 2),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun clock(millis: Long): String {
    val seconds = millis / 1000
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

/** What happened when play was pressed. */
private enum class PlayResult { Started, FocusBusy, Failed }

/**
 * Wraps [MediaPlayer]: prepares once, on a background thread, on first play; takes transient
 * audio focus (so other audio ducks and a call pauses playback); never throws; never leaks a
 * player prepared after [release].
 */
private class ClipPlayer(private val context: Context, private val location: String) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val prepareLock = Mutex()
    private var player: MediaPlayer? = null

    @Volatile private var released = false

    /** Where this clip plays; changed by [switchOutput]. Main thread. */
    private var output: OutputChoice = OutputChoice.Automatic

    /** Where to continue from after the player was rebuilt for another output. */
    private var resumeAt = 0
    private var modeHeld = false

    /** True while this clip has the phone in the communication audio mode. */
    val holdsEarpiece: Boolean get() = modeHeld

    private fun holdMode() {
        if (output == OutputChoice.Earpiece && !modeHeld) {
            EarpieceMode.acquire(context, this)
            modeHeld = true
        }
    }

    private fun dropMode() {
        if (modeHeld) {
            EarpieceMode.release(context, this)
            modeHeld = false
        }
    }

    /**
     * Moves playback to [choice]. A speaker or headset is a preferred device on the running
     * player. The earpiece needs voice-call audio attributes, which can only be set before the
     * player is prepared, so the player is rebuilt and carries on from where it was; the result
     * of restarting is returned then. Null when nothing needed restarting.
     */
    suspend fun switchOutput(choice: OutputChoice): PlayResult? {
        if (choice == output) return null
        val toggledMode = (output == OutputChoice.Earpiece) != (choice == OutputChoice.Earpiece)
        output = choice
        val current = player ?: return null
        if (!toggledMode) {
            runCatching { current.preferredDevice = PlaybackOutput.device(context, choice) }
            return null
        }
        val wasPlaying = isPlaying
        resumeAt = position
        runCatching { current.release() }
        player = null
        dropMode()
        return if (wasPlaying) play() else null
    }

    /** Set when playback reaches the end, so the UI can rewind; a focus pause leaves it false. */
    @Volatile var completed = false
        private set

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(ATTRIBUTES)
        .setOnAudioFocusChangeListener { change -> if (change < 0) pause() }
        .build()

    val position: Int get() = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
    val isPlaying: Boolean get() = runCatching { player?.isPlaying == true }.getOrDefault(false)

    suspend fun play(): PlayResult {
        val ready = prepared() ?: return PlayResult.Failed
        if (audioManager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return PlayResult.FocusBusy
        }
        completed = false
        holdMode()
        val started = runCatching { ready.start() }.isSuccess
        if (!started) dropMode()
        if (started) {
            // One clip at a time: starting this one pauses whichever was playing; its screen
            // notices on its next tick and shows it paused.
            nowPlaying?.takeIf { it !== this }?.pause()
            nowPlaying = this
        }
        return if (started) PlayResult.Started else PlayResult.Failed
    }

    fun pause() {
        runCatching { player?.pause() }
        dropMode()
        audioManager.abandonAudioFocusRequest(focus)
    }

    suspend fun seekTo(millis: Int) {
        completed = false
        runCatching { prepared()?.seekTo(millis) }
    }

    fun release() {
        if (nowPlaying === this) nowPlaying = null
        released = true
        dropMode()
        runCatching { player?.release() }
        player = null
        audioManager.abandonAudioFocusRequest(focus)
    }

    private suspend fun prepared(): MediaPlayer? = prepareLock.withLock {
        player ?: withContext(Dispatchers.IO) {
            val created = MediaPlayer()
            try {
                created.setAudioAttributes(if (output == OutputChoice.Earpiece) CALL_ATTRIBUTES else ATTRIBUTES)
                if (isUri(location)) {
                    created.setDataSource(context, Uri.parse(location))
                } else {
                    created.setDataSource(location)
                }
                created.prepare()
                PlaybackOutput.device(context, output)?.let { created.preferredDevice = it }
                if (resumeAt > 0) created.seekTo(resumeAt)
                resumeAt = 0
                created.setOnCompletionListener {
                    completed = true
                    dropMode()
                    audioManager.abandonAudioFocusRequest(focus)
                }
                created
            } catch (_: Exception) {
                created.release()
                null
            }
        }?.let { created ->
            // Released while preparing: don't keep the new player alive.
            if (released) {
                created.release()
                null
            } else {
                created.also { player = it }
            }
        }
    }

    private companion object {
        /** The clip playing now, across every player on screen; touched on the main thread only. */
        var nowPlaying: ClipPlayer? = null

        /** Earpiece playback: only voice-call audio is allowed to use it. */
        val CALL_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}

private const val TICK_MILLIS = 100L
private const val BARS = 40
