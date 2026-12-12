package io.github.alokdebnath.parlo.telecom

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.AudioRoute
import io.github.alokdebnath.parlo.core.model.CallSettings
import io.github.alokdebnath.parlo.core.model.CallState
import io.github.alokdebnath.parlo.core.telecom.CallController
import io.github.alokdebnath.parlo.core.telecom.CallsState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One UI's call alerts: a short vibration when a call is answered or ends, a tone when it ends,
 * and answering automatically after a delay when a headset is connected.
 */
@Singleton
class CallAlerts @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controller: CallController,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var previous: Map<String, CallState> = emptyMap()
    private var pendingAutoAnswer: String? = null

    fun onCallsChanged(calls: CallsState, settings: CallSettings) {
        val now = calls.calls.associate { it.id to it.state }
        now.forEach { (id, state) ->
            val before = previous[id]
            if (state == CallState.Active && before != null && before != CallState.Active &&
                before != CallState.Holding
            ) {
                if (settings.vibrateOnAnswer) vibrate()
            }
        }
        val ended = previous.filter { (id, state) ->
            state != CallState.Disconnected && (now[id] == null || now[id] == CallState.Disconnected)
        }
        if (ended.isNotEmpty() && previous.values.any { it == CallState.Active || it == CallState.Holding }) {
            if (settings.vibrateOnEnd) vibrate()
            if (settings.endTone) playEndTone()
        }
        previous = now

        scheduleAutoAnswer(calls, settings)
    }

    fun reset() {
        previous = emptyMap()
        cancelAutoAnswer()
    }

    private fun scheduleAutoAnswer(calls: CallsState, settings: CallSettings) {
        val ringing = calls.incoming
        val headset = calls.audio.route == AudioRoute.WiredHeadset || calls.audio.route is AudioRoute.Bluetooth
        if (ringing == null || calls.foreground != null || !settings.autoAnswerOnHeadset || !headset) {
            cancelAutoAnswer()
            return
        }
        if (pendingAutoAnswer == ringing.id) return
        cancelAutoAnswer()
        pendingAutoAnswer = ringing.id
        handler.postDelayed(autoAnswer, settings.autoAnswerDelaySeconds * 1_000L)
    }

    private val autoAnswer = Runnable {
        val id = pendingAutoAnswer ?: return@Runnable
        pendingAutoAnswer = null
        if (controller.state.value.incoming?.id == id) controller.answer(id)
    }

    private fun cancelAutoAnswer() {
        pendingAutoAnswer = null
        handler.removeCallbacks(autoAnswer)
    }

    private fun vibrate() {
        val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            context.getSystemService<VibratorManager>()?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService<Vibrator>()
        } ?: return
        vibrator.vibrate(VibrationEffect.createOneShot(VIBRATION_MILLIS, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun playEndTone() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, TONE_VOLUME)
            tone.startTone(ToneGenerator.TONE_PROP_PROMPT, TONE_MILLIS)
            handler.postDelayed({ tone.release() }, TONE_MILLIS + 100L)
        }
    }

    private companion object {
        const val VIBRATION_MILLIS = 80L
        const val TONE_MILLIS = 200
        const val TONE_VOLUME = 60
    }
}
