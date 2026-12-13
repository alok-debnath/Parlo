package io.github.alokdebnath.parlo.core.updater

import org.junit.Assert.assertEquals
import org.junit.Test

class ApkCheckTest {
    private val installed =
        ApkFacts("io.github.alokdebnath.parlo", versionCode = 3, versionName = "0.2.0", signerSha256 = setOf("aa"))

    @Test
    fun `a newer Parlo with the same key passes`() {
        assertEquals(ApkCheck.Ok, checkApk(installed.copy(versionCode = 4), installed, "0.2.0"))
    }

    @Test
    fun `an unreadable file fails`() {
        assertEquals(ApkCheck.Unreadable, checkApk(null, installed, "0.2.0"))
    }

    @Test
    fun `another app fails`() {
        assertEquals(
            ApkCheck.WrongApp,
            checkApk(installed.copy(packageName = "com.example", versionCode = 4), installed, "0.2.0"),
        )
    }

    @Test
    fun `the same or an older versionCode fails`() {
        assertEquals(ApkCheck.NotNewer, checkApk(installed, installed, "0.2.0"))
        assertEquals(ApkCheck.NotNewer, checkApk(installed.copy(versionCode = 2), installed, "0.2.0"))
    }

    @Test
    fun `another key, an extra key or no key fails`() {
        val newer = installed.copy(versionCode = 4)
        assertEquals(ApkCheck.WrongSigner, checkApk(newer.copy(signerSha256 = setOf("bb")), installed, "0.2.0"))
        assertEquals(ApkCheck.WrongSigner, checkApk(newer.copy(signerSha256 = setOf("aa", "bb")), installed, "0.2.0"))
        assertEquals(ApkCheck.WrongSigner, checkApk(newer.copy(signerSha256 = emptySet()), installed, "0.2.0"))
    }

    @Test
    fun `a different version than the release offered fails`() {
        assertEquals(
            ApkCheck.WrongVersion,
            checkApk(installed.copy(versionCode = 4, versionName = "0.3.0"), installed, "0.2.0"),
        )
    }
}
