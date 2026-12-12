package io.github.alokdebnath.parlo.recorder.daemon

import kotlin.math.max

/**
 * Decides when a caller's message is over. Fed the RMS level of each captured chunk, it ends the
 * message when:
 *
 * - [maxMillis] of audio have been recorded, or
 * - the caller spoke and then stayed quiet for [silenceMillis], or
 * - the caller never spoke and [noSpeechMillis] passed.
 *
 * "Speech" is a chunk louder than both [minSpeechLevel] and three times the noise floor, which is
 * measured in the first 400 ms and adjusted by quiet chunks, so a noisy line does not count as talking. Pure logic, so
 * it is tested without a phone.
 */
class MessageEndDetector(
    private val maxMillis: Long,
    private val silenceMillis: Long,
    private val noSpeechMillis: Long = DEFAULT_NO_SPEECH_MILLIS,
    private val minSpeechLevel: Int = DEFAULT_MIN_SPEECH_LEVEL,
) {
    @Volatile var recordedMillis = 0L
        private set

    /** Total time of chunks that counted as speech. */
    @Volatile var speechMillis = 0L
        private set

    private var quietMillis = 0L
    private var heardSpeech = false
    private var noiseFloor = -1.0

    /** Adds a chunk; returns why the message is over, or null to go on. */
    fun feed(level: Int, chunkMillis: Long): EndReason? {
        val calibrating = recordedMillis < CALIBRATION_MILLIS
        recordedMillis += chunkMillis
        if (calibrating) {
            // The first moments set the noise floor: the quietest chunk seen.
            noiseFloor = if (noiseFloor < 0) level.toDouble() else minOf(noiseFloor, level.toDouble())
        }
        val isSpeech = level >= max(minSpeechLevel.toDouble(), minOf(noiseFloor, FLOOR_CAP) * FLOOR_FACTOR)
        if (isSpeech) {
            heardSpeech = true
            speechMillis += chunkMillis
            quietMillis = 0
        } else {
            quietMillis += chunkMillis
            // Only quiet chunks move the floor, slowly, so a voice never raises its own bar.
            noiseFloor += (level - noiseFloor) * FLOOR_RISE
        }
        return when {
            recordedMillis >= maxMillis -> EndReason.MaxLength
            heardSpeech && quietMillis >= silenceMillis -> EndReason.Silence
            !heardSpeech && recordedMillis >= noSpeechMillis -> EndReason.NoSpeech
            else -> null
        }
    }

    companion object {
        /** About -44 dBFS RMS: above a quiet line's hiss, below a distant voice. */
        const val DEFAULT_MIN_SPEECH_LEVEL = 200
        const val DEFAULT_NO_SPEECH_MILLIS = 10_000L
        private const val FLOOR_FACTOR = 3.0

        /** A floor above this is a caller speaking from the first moment, not noise. */
        private const val FLOOR_CAP = 400.0
        private const val FLOOR_RISE = 0.05
        private const val CALIBRATION_MILLIS = 400L
    }
}
