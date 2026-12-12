package io.github.alokdebnath.parlo.core.adb

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.interfaces.RSAPublicKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbKeyTest {
    @Test
    fun `key is created once and loaded back`() {
        val dir = Files.createTempDirectory("adbkey").toFile()
        val first = AdbKey.loadOrCreate(dir)
        val second = AdbKey.loadOrCreate(dir)
        assertArrayEquals(first.certificate.encoded, second.certificate.encoded)
        assertArrayEquals(first.privateKey.encoded, second.privateKey.encoded)
        first.certificate.verify(first.publicKey) // Self-signed with its own key.
        assertTrue(first.certificate.subjectX500Principal.name.contains("CN=Parlo"))
    }

    @Test
    fun `adb public key holds modulus, montgomery constants and exponent`() {
        val key = AdbKey.loadOrCreate(Files.createTempDirectory("adbkey").toFile()).publicKey as RSAPublicKey
        val encoded = ByteBuffer.wrap(AdbPublicKey.encode(key)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(524, encoded.capacity())
        assertEquals(64, encoded.int)
        val n0inv = encoded.int.toLong() and 0xFFFFFFFFL
        val modulus = ByteArray(256).also(encoded::get).reversedArray()
        assertEquals(key.modulus, BigInteger(1, modulus))
        // n0inv * n[0] == -1 (mod 2^32)
        val r32 = BigInteger.ONE.shiftLeft(32)
        assertEquals(r32.subtract(BigInteger.ONE), BigInteger.valueOf(n0inv).multiply(key.modulus).mod(r32))
        encoded.position(520)
        assertEquals(65537, encoded.int)
    }

    @Test
    fun `hkdf matches RFC 5869 test case 3`() {
        // RFC 5869 A.3: SHA-256, zero-length salt and info.
        val ikm = ByteArray(22) { 0x0b }
        val okm = AdbPairing.hkdfSha256(ikm, ByteArray(0), 42)
        val expected = "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8"
        assertEquals(expected, okm.joinToString("") { "%02x".format(it) })
    }
}
