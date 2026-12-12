package io.github.alokdebnath.parlo.core.adb

import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Parlo's ADB identity: an RSA key and a self-signed certificate for it.
 *
 * Pairing hands the public key to adbd, which remembers it; later connections prove the key in
 * the TLS handshake. Making a new key therefore un-pairs Parlo, so the key is created once and
 * kept in [directory] (app-private storage).
 */
class AdbKey private constructor(val privateKey: PrivateKey, val certificate: X509Certificate) {
    val publicKey: RSAPublicKey get() = certificate.publicKey as RSAPublicKey

    /** The public key in adbd's own format, followed by " [name]" and a NUL, as pairing sends it. */
    fun adbPublicKey(name: String): ByteArray =
        Base64.getEncoder().encode(AdbPublicKey.encode(publicKey)) + " $name\u0000".toByteArray()

    companion object {
        private const val KEY_FILE = "adb_key.pk8"
        private const val CERT_FILE = "adb_key.crt"

        /** Loads the saved key, or makes and saves a new one. Blocking. */
        fun loadOrCreate(directory: File): AdbKey {
            directory.mkdirs()
            val keyFile = File(directory, KEY_FILE)
            val certFile = File(directory, CERT_FILE)
            if (keyFile.isFile && certFile.isFile) {
                runCatching { return load(keyFile, certFile) }
            }
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
            val certificate = SelfSignedCertificate.create(pair.public as RSAPublicKey, pair.private)
            certFile.writeBytes(certificate.encoded)
            keyFile.writeBytes(pair.private.encoded)
            return AdbKey(pair.private, certificate)
        }

        /** True when a key exists, which is when Parlo may already be paired. */
        fun exists(directory: File) = File(directory, KEY_FILE).isFile

        private fun load(keyFile: File, certFile: File): AdbKey {
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
            val certificate = certFile.inputStream().use {
                CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
            }
            return AdbKey(key, certificate)
        }
    }
}

/**
 * adbd's `RSAPublicKey` struct (`android_pubkey.cpp`): modulus size in words, the Montgomery
 * constant `-1/n[0] mod 2^32`, the modulus and `R^2 mod n` as little-endian 2048-bit numbers, and
 * the exponent.
 */
internal object AdbPublicKey {
    private const val MODULUS_BYTES = 2048 / 8
    private const val ENCODED_SIZE = 3 * 4 + 2 * MODULUS_BYTES

    fun encode(key: RSAPublicKey): ByteArray {
        val n = key.modulus
        require(n.bitLength() <= MODULUS_BYTES * 8) { "ADB keys are 2048-bit RSA" }
        val r32 = BigInteger.ONE.shiftLeft(32)
        val n0inv = r32.subtract(n.mod(r32).modInverse(r32))
        val rr = BigInteger.ONE.shiftLeft(MODULUS_BYTES * 8).modPow(BigInteger.valueOf(2), n)
        return ByteBuffer.allocate(ENCODED_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(MODULUS_BYTES / 4)
            .putInt(n0inv.toInt())
            .put(littleEndian(n))
            .put(littleEndian(rr))
            .putInt(key.publicExponent.toInt())
            .array()
    }

    private fun littleEndian(value: BigInteger): ByteArray {
        val bigEndian = value.toByteArray().dropWhile { it == 0.toByte() }
        return ByteArray(MODULUS_BYTES).also { out ->
            bigEndian.reversed().forEachIndexed { i, byte -> out[i] = byte }
        }
    }
}

/** A minimal self-signed X.509 v3 certificate, signed SHA256withRSA. adbd only reads its key. */
internal object SelfSignedCertificate {
    private const val SHA256_WITH_RSA = "1.2.840.113549.1.1.11"
    private const val COMMON_NAME = "2.5.4.3"

    fun create(publicKey: RSAPublicKey, privateKey: PrivateKey, name: String = "Parlo"): X509Certificate {
        val algorithm = Der.sequence(Der.oid(SHA256_WITH_RSA), Der.nullValue())
        val subject = Der.sequence(Der.set(Der.sequence(Der.oid(COMMON_NAME), Der.utf8(name))))
        val now = System.currentTimeMillis()
        val tbs = Der.sequence(
            Der.explicit(0, Der.integer(BigInteger.valueOf(2))),
            Der.integer(BigInteger(63, SecureRandom()).add(BigInteger.ONE)),
            algorithm,
            subject,
            Der.sequence(Der.utcTime(utc(now - DAY_MILLIS)), Der.utcTime(NOT_AFTER)),
            subject,
            publicKey.encoded,
        )
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(privateKey)
            update(tbs)
            sign()
        }
        val der = Der.sequence(tbs, algorithm, Der.bitString(signature))
        return CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
    }

    private fun utc(millis: Long): String = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(millis))

    /** The last moment UTCTime can express. */
    private const val NOT_AFTER = "491231235959Z"
    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
}
