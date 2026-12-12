package io.github.alokdebnath.parlo.core.adb

import io.github.muntashirakon.crypto.spake2.Spake2Context
import io.github.muntashirakon.crypto.spake2.Spake2Role
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pairs with adbd using the six-digit code from "Pair device with pairing code"
 * (AOSP `adb/pairing_connection`).
 *
 * 1. TLS 1.3 to the pairing port; both sides export 64 bytes of keying material.
 * 2. SPAKE2 over the code plus that material gives both sides the same key, but only if the
 *    codes match, without the code ever being sent.
 * 3. Each side sends its identity encrypted with AES-128-GCM under an HKDF of that key: Parlo
 *    sends its ADB public key, which adbd then trusts for later connections.
 */
object AdbPairing {
    private const val EXPORTED_KEY_LABEL = "adb-label\u0000"
    private const val EXPORTED_KEY_SIZE = 64
    private val CLIENT_NAME = "adb pair client\u0000".toByteArray()
    private val SERVER_NAME = "adb pair server\u0000".toByteArray()
    private val HKDF_INFO = "adb pairing_auth aes-128-gcm key".toByteArray()

    private const val HEADER_VERSION: Byte = 1
    private const val TYPE_SPAKE2_MSG: Byte = 0
    private const val TYPE_PEER_INFO: Byte = 1
    private const val PEER_INFO_SIZE = 1 shl 13
    private const val PEER_TYPE_RSA_PUBLIC_KEY: Byte = 0
    private const val MAX_PAYLOAD = 2 * PEER_INFO_SIZE
    private const val AES_KEY_SIZE = 16
    private const val GCM_IV_SIZE = 12
    private const val GCM_TAG_BITS = 128
    private const val TIMEOUT_MILLIS = 15_000

    /** Pairs [key] under [deviceName]; blocking. Throws [IOException] on a wrong code or failure. */
    fun pair(host: String, port: Int, code: String, key: AdbKey, deviceName: String) {
        Socket().use { plain ->
            plain.connect(InetSocketAddress(host, port), TIMEOUT_MILLIS)
            plain.soTimeout = TIMEOUT_MILLIS
            val tls = Tls.handshake(Tls.context(key), plain, host, port)
            val input = DataInputStream(tls.inputStream)
            val output = DataOutputStream(tls.outputStream)
            val password = code.toByteArray() + Tls.exportKeyingMaterial(tls, EXPORTED_KEY_LABEL, EXPORTED_KEY_SIZE)

            val spake2 = Spake2Context(Spake2Role.Alice, CLIENT_NAME, SERVER_NAME)
            try {
                writePacket(output, TYPE_SPAKE2_MSG, spake2.generateMessage(password))
                val sharedKey = spake2.processMessage(readPacket(input, TYPE_SPAKE2_MSG))
                    ?: throw IOException("Pairing code rejected")
                val cipher = PairingCipher(hkdfSha256(sharedKey, HKDF_INFO, AES_KEY_SIZE))

                val peerInfo = ByteBuffer.allocate(PEER_INFO_SIZE)
                    .put(PEER_TYPE_RSA_PUBLIC_KEY)
                    .put(key.adbPublicKey(deviceName).take(PEER_INFO_SIZE - 1).toByteArray())
                    .array()
                writePacket(output, TYPE_PEER_INFO, cipher.encrypt(peerInfo))
                // adbd's identity; decrypting it proves both sides derived the same key.
                val theirs = cipher.decrypt(readPacket(input, TYPE_PEER_INFO))
                if (theirs.size != PEER_INFO_SIZE) throw IOException("Unexpected reply while pairing")
            } catch (e: javax.crypto.AEADBadTagException) {
                throw IOException("Pairing code rejected", e)
            } finally {
                spake2.destroy()
            }
        }
    }

    private fun writePacket(output: DataOutputStream, type: Byte, payload: ByteArray) {
        output.writeByte(HEADER_VERSION.toInt())
        output.writeByte(type.toInt())
        output.writeInt(payload.size)
        output.write(payload)
        output.flush()
    }

    private fun readPacket(input: DataInputStream, expectedType: Byte): ByteArray {
        val version = input.readByte()
        val type = input.readByte()
        val size = input.readInt()
        if (version != HEADER_VERSION || type != expectedType || size !in 1..MAX_PAYLOAD) {
            throw IOException("Pairing code rejected")
        }
        return ByteArray(size).also(input::readFully)
    }

    /** HKDF-SHA256 (RFC 5869) with no salt, as BoringSSL's `HKDF` is called by adb. */
    internal fun hkdfSha256(inputKey: ByteArray, info: ByteArray, length: Int): ByteArray {
        val extract = Mac.getInstance("HmacSHA256")
        extract.init(SecretKeySpec(ByteArray(32), "HmacSHA256"))
        val prk = extract.doFinal(inputKey)
        val expand = Mac.getInstance("HmacSHA256")
        expand.init(SecretKeySpec(prk, "HmacSHA256"))
        var block = ByteArray(0)
        val out = ArrayList<Byte>(length)
        var counter = 1
        while (out.size < length) {
            expand.update(block)
            expand.update(info)
            expand.update(counter++.toByte())
            block = expand.doFinal()
            out.addAll(block.toList())
        }
        return out.take(length).toByteArray()
    }

    /** AES-128-GCM with adb's nonce: a little-endian message counter per direction. */
    private class PairingCipher(private val key: ByteArray) {
        private var encryptCounter = 0L
        private var decryptCounter = 0L

        fun encrypt(plain: ByteArray) = run(Cipher.ENCRYPT_MODE, encryptCounter++, plain)

        fun decrypt(sealed: ByteArray) = run(Cipher.DECRYPT_MODE, decryptCounter++, sealed)

        private fun run(mode: Int, counter: Long, data: ByteArray): ByteArray {
            val iv = ByteBuffer.allocate(GCM_IV_SIZE).order(ByteOrder.LITTLE_ENDIAN).putLong(counter).array()
            return Cipher.getInstance("AES/GCM/NoPadding").run {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                doFinal(data)
            }
        }
    }
}
