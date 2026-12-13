package io.github.alokdebnath.parlo.recorder.daemon

import android.os.Looper
import android.system.Os
import java.io.File
import kotlin.system.exitProcess

/**
 * Entry point of the recorder process.
 *
 * This code does not run inside the app. It runs as the shell user (UID 2000), which holds
 * `CAPTURE_AUDIO_OUTPUT`, so it can record `MediaRecorder.AudioSource.VOICE_CALL`. Parlo starts
 * it over the phone's own wireless debugging, straight from its installed APK:
 *
 * ```
 * PARLO_RECORDER_TOKEN=… PARLO_RECORDER_BUILD=… CLASSPATH=<Parlo's APK> setsid nohup \
 *     app_process / --nice-name=parlo-recorder io.github.alokdebnath.parlo.recorder.daemon.RecorderDaemon
 * ```
 *
 * It then serves [Protocol] requests from the app on the loopback interface until told to quit.
 * It cannot outlive adbd: see docs/ROADMAP.md, "Why the recorder needs debugging left on".
 */
object RecorderDaemon {
    @JvmStatic
    fun main(args: Array<String>) {
        val token = System.getenv(Protocol.ENV_TOKEN)?.let(Protocol::tokenBytes)
        if (token == null) {
            System.err.println("${Protocol.ENV_TOKEN} is not set")
            exitProcess(2)
        }
        val build = System.getenv(Protocol.ENV_BUILD).orEmpty()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            DaemonLog.error("Uncaught on ${thread.name}", error)
            if (thread == Looper.getMainLooper()?.thread) exitProcess(1)
        }
        // Whatever ends the process (exit, a quit, SIGTERM), a call this daemon muted gets its
        // sound back. Only a kill without warning leaves it, which the next daemon or the app undoes.
        Runtime.getRuntime().addShutdownHook(Thread { CallMute.releaseOwn() })
        // Files are readable by the shell user only; the app fetches them over the socket.
        Os.umask(PRIVATE_UMASK)
        val directory = File(Protocol.WORK_DIR).apply { mkdirs() }

        ShellEnvironment.install()
        DaemonLog.info("Parlo recorder v${Protocol.VERSION} ($build) running as uid ${android.os.Process.myUid()}")

        val server = ControlServer(token, build, directory)
        Thread({ runCatching { server.serve { exitProcess(0) } }.onFailure { failed(it) } }, "server").start()
        // The stand-in ActivityThread posts to the main looper, so keep it running.
        Looper.loop()
    }

    private fun failed(error: Throwable) {
        DaemonLog.error("Server stopped", error)
        exitProcess(1)
    }

    private const val PRIVATE_UMASK = 0b000_111_111 // 077 octal
}
