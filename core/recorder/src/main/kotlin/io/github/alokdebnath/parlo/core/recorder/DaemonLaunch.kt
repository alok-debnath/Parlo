package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import io.github.alokdebnath.parlo.recorder.daemon.RecorderDaemon

/**
 * The one shell command that starts the daemon, whichever way it gets the rights it needs: as the
 * shell user over wireless debugging or Shizuku ([RecorderManager]), served to a computer's
 * `adb shell` ([RecorderStartProvider]), or as root through `su` or a root-mode Shizuku.
 */
internal object DaemonLaunch {
    /**
     * Replaces any older daemon and starts this build's, detached from the shell session so it
     * keeps running after the connection closes. The token goes in the environment, which only
     * the shell user can read, rather than in argv, which `ps` shows.
     */
    fun command(apkPath: String, token: String, buildId: String): String {
        val dir = Protocol.WORK_DIR
        val main = RecorderDaemon::class.java.name
        return "mkdir -p $dir && chmod 700 $dir; " +
            // Run as root, the folder still belongs to the shell user, so a later start over
            // wireless debugging or a computer can use it too.
            "[ \"\$(id -u)\" = 0 ] && chown $SHELL_UID:$SHELL_UID $dir; " +
            // The old daemon's name is only in its command line (its process name stays "main",
            // so -x never matches it). An anchored -f pattern matches that line exactly and not
            // this shell, whose command line merely contains it. Wait for it to go, so the new
            // daemon can take the port.
            "pkill -f $OLD_DAEMON; " +
            "for i in 1 2 3 4 5 6 7 8 9 10; do pgrep -f $OLD_DAEMON >/dev/null || break; sleep 0.2; done; " +
            // An old log would end the wait below before this daemon has started. Removed rather
            // than emptied, which the shell user can't do to a log root left.
            "rm -f $dir/daemon.log; " +
            "${Protocol.ENV_TOKEN}=$token ${Protocol.ENV_BUILD}=$buildId " +
            "CLASSPATH=${quote(apkPath)} " +
            "setsid nohup app_process / --nice-name=${Protocol.PROCESS_NAME} $main " +
            "</dev/null >$dir/daemon.log 2>&1 & " +
            // The session ends when its stream closes, so stay until the daemon has detached
            // into its own session and logged its first line.
            "for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do [ -s $dir/daemon.log ] && break; sleep 0.2; done"
    }

    /** [text] as one shell word, safe whatever it contains. */
    private fun quote(text: String) = "'" + text.replace("'", "'\\''") + "'"
}

private const val SHELL_UID = 2000

/** A pattern matching only the daemon's own command line, which is exactly its name. */
private val OLD_DAEMON = "'^${Protocol.PROCESS_NAME}\$'"
