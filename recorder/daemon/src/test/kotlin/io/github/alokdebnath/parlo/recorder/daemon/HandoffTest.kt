package io.github.alokdebnath.parlo.recorder.daemon

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandoffTest {
    private val own = "/data/app/~~aB3_x-9=/io.github.alokdebnath.parlo-Zk1_q==/base.apk"
    private val token = "ab".repeat(32)

    private fun request(apk: String = own, token: String = this.token, build: String = "401-1765000000000") =
        HandoffRequest(apk, token, build)

    @Test
    fun `request round trips`() {
        val bytes = ByteArrayOutputStream().also { request().writeTo(DataOutputStream(it)) }.toByteArray()
        val read = HandoffRequest.readFrom(DataInputStream(ByteArrayInputStream(bytes)))
        assertEquals(own, read.apkPath)
        assertEquals(token, read.token)
        assertEquals("401-1765000000000", read.build)
    }

    @Test
    fun `the new APK of the same package is accepted even in a new folder`() {
        val updated = "/data/app/~~Qq7-new==/io.github.alokdebnath.parlo-Mm2_n9==/base.apk"
        assertTrue(request(updated).isAcceptableFrom(own))
        assertTrue(request("/data/app/io.github.alokdebnath.parlo-1/base.apk").isAcceptableFrom(own))
    }

    @Test
    fun `an APK of another package or outside the app folder is refused`() {
        listOf(
            "/data/app/~~a/com.evil.app-b==/base.apk",
            "/data/app/~~a/io.github.alokdebnath.parlo.debug-b==/base.apk",
            "/data/local/tmp/io.github.alokdebnath.parlo-b/base.apk",
            "/data/app/~~a/io.github.alokdebnath.parlo-b/split_config.apk",
            "/data/app/../../tmp/io.github.alokdebnath.parlo-b/base.apk",
            "/data/app/~~a/io.github.alokdebnath.parlo-b/../../x/base.apk",
            "/data/app/~~a/io.github.alokdebnath.parlo-b/base.apk; rm -rf /",
            "/data/app/~~a/io.github.alokdebnath.parlo-b/base.apk:/sdcard/evil.jar",
            "",
        ).forEach { assertFalse(it, request(it).isAcceptableFrom(own)) }
    }

    @Test
    fun `a daemon not running from an installed APK hands over to nothing`() {
        assertFalse(request().isAcceptableFrom("/sdcard/Download/evil.apk"))
        assertFalse(request().isAcceptableFrom(""))
    }

    @Test
    fun `a malformed token or build id is refused`() {
        assertFalse(request(token = "ab".repeat(31)).isAcceptableFrom(own))
        assertFalse(request(token = "AB".repeat(32)).isAcceptableFrom(own))
        assertFalse(request(token = "zz".repeat(32)).isAcceptableFrom(own))
        assertFalse(request(build = "").isAcceptableFrom(own))
        assertFalse(request(build = "1; reboot").isAcceptableFrom(own))
        assertFalse(request(build = "x".repeat(65)).isAcceptableFrom(own))
    }

    @Test
    fun `package is read from an installed base APK only`() {
        assertEquals("io.github.alokdebnath.parlo", HandoffRequest.packageOf(own))
        assertNull(HandoffRequest.packageOf("/system/app/Foo/Foo.apk"))
    }

    @Test
    fun `the handoff command byte is stable`() {
        assertEquals('H'.code.toByte(), Protocol.HANDOFF)
    }

    @Test
    fun `a class path with several entries is judged by its APK entry`() {
        assertTrue(request().isAcceptableFrom("/system/framework/x.jar:$own"))
        assertTrue(request().isAcceptableFrom("$own:/system/framework/x.jar"))
        assertFalse(request("/data/app/~~a/com.evil.app-b==/base.apk").isAcceptableFrom("/system/x.jar:$own"))
    }

    @Test
    fun `a bare random folder with no package is refused on both sides`() {
        assertFalse(request("/data/app/~~aB3_x-9=/base.apk").isAcceptableFrom(own))
        assertFalse(request().isAcceptableFrom("/data/app/~~aB3_x-9=/base.apk"))
        assertNull(HandoffRequest.packageOf("/data/app/~~aB3_x-9=/base.apk"))
    }
}
