package io.github.alokdebnath.parlo.recorder.daemon

/**
 * Entry point of the recorder process.
 *
 * This code does not run inside the app. It runs as the shell user (UID 2000), started over
 * wireless debugging with:
 *
 * ```
 * CLASSPATH=<path of Parlo's APK> app_process / io.github.alokdebnath.parlo.recorder.daemon.RecorderDaemon
 * ```
 *
 * The shell user holds `CAPTURE_AUDIO_OUTPUT`, so this process can record
 * `MediaRecorder.AudioSource.VOICE_CALL`, which a normal app cannot.
 *
 * Not built yet: call detection, capture, encoding, and the socket back to the app.
 */
object RecorderDaemon {
    const val VERSION = 1

    @JvmStatic
    fun main(args: Array<String>) {
        println("Parlo recorder daemon v$VERSION: not implemented yet")
    }
}
