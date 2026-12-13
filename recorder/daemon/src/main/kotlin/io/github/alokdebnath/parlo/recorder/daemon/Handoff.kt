package io.github.alokdebnath.parlo.recorder.daemon

import java.io.File

/** Starts the next daemon for a [Protocol.HANDOFF]. */
internal object Handoff {
    /**
     * Runs the one fixed command line that starts [RecorderDaemon] from the new APK, detached in
     * its own session as the launcher does, with the new token and build id in its environment
     * (not argv, which `ps` shows). The request is already checked; none of it is shell text,
     * because no shell is involved. The APK must be a real file at exactly that path, not a link
     * out of the app's folder, and the new process must still be alive shortly after, or this
     * throws and the caller keeps serving.
     */
    fun start(request: HandoffRequest, directory: File) {
        val apk = File(request.apkPath)
        require(apk.isFile && apk.canonicalPath == request.apkPath) { "Not an installed APK" }
        val builder = ProcessBuilder(
            "setsid",
            "app_process",
            "/",
            "--nice-name=${Protocol.PROCESS_NAME}",
            RecorderDaemon::class.java.name,
        )
        builder.environment().apply {
            put("CLASSPATH", request.apkPath)
            put(Protocol.ENV_TOKEN, request.token)
            put(Protocol.ENV_BUILD, request.build)
        }
        builder.redirectInput(File("/dev/null"))
        builder.redirectErrorStream(true)
        // Appended to, so this daemon's last lines survive; its own output needs no file of its own.
        builder.redirectOutput(ProcessBuilder.Redirect.appendTo(File(directory, "daemon.log")))
        val child = builder.start()
        Thread.sleep(STARTUP_CHECK_MILLIS)
        check(child.isAlive) { "The new daemon exited with ${child.exitValue()}" }
    }

    private const val STARTUP_CHECK_MILLIS = 300L
}
