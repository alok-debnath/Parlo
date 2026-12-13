package io.github.alokdebnath.parlo.core.recorder

import io.github.alokdebnath.parlo.recorder.daemon.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DaemonLaunchTest {
    private val apk = "/data/app/~~x==/io.github.parlo-y==/base.apk"
    private val command = DaemonLaunch.command(apk, "abc123", "7-99")

    @Test
    fun tokenAndBuildAreEnvironmentAssignmentsInFrontOfTheCommand() {
        assertTrue(command.contains("${Protocol.ENV_TOKEN}=abc123 ${Protocol.ENV_BUILD}=7-99 CLASSPATH="))
    }

    @Test
    fun tokenIsNotInArgv() {
        // Everything after "app_process" is argv; the token must only appear before it.
        assertEquals(1, Regex("abc123").findAll(command).count())
        assertTrue(command.indexOf("abc123") < command.indexOf("app_process"))
    }

    @Test
    fun apkPathIsQuotedEvenWithAQuoteInIt() {
        val tricky = DaemonLaunch.command("/a b/it's.apk", "t", "1")
        assertTrue(tricky.contains("CLASSPATH='/a b/it'\\''s.apk' "))
    }

    @Test
    fun replacesTheOldDaemonByExactName() {
        assertTrue(command.contains("pkill -f '^${Protocol.PROCESS_NAME}\$';"))
    }

    @Test
    fun emptiesTheOldLogBeforeStarting() {
        assertTrue(command.indexOf("rm -f ${Protocol.WORK_DIR}/daemon.log;") < command.indexOf("app_process"))
    }

    @Test
    fun rootHandsTheFolderToTheShellUser() {
        assertTrue(command.contains("[ \"\$(id -u)\" = 0 ] && chown 2000:2000 ${Protocol.WORK_DIR};"))
    }

    @Test
    fun usbCommandUsesThePackagesAuthority() {
        assertEquals(
            "adb shell \"content read --uri content://x.parlo.debug.recorder.start/script | sh\"",
            UsbStart.command("x.parlo.debug"),
        )
    }
}
