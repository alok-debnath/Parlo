package io.github.alokdebnath.parlo.recorder.daemon

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Log lines go to stdout, which the launcher redirects to a file in [Protocol.WORK_DIR]. */
internal object DaemonLog {
    private val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun info(message: String) = write("I", message)

    fun warn(message: String) = write("W", message)

    fun error(message: String, error: Throwable? = null) {
        write("E", message)
        error?.printStackTrace(System.out)
    }

    @Synchronized
    private fun write(level: String, message: String) {
        println("${time.format(Date())} $level $message")
        System.out.flush()
    }
}
