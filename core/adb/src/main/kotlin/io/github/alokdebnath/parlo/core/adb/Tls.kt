package io.github.alokdebnath.parlo.core.adb

import android.annotation.SuppressLint
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager
import org.conscrypt.Conscrypt

/**
 * TLS for adbd, through the bundled Conscrypt (needed for TLS 1.3 keying-material export).
 *
 * adbd's certificate is self-signed and changes with every wireless-debugging session, so it
 * cannot be pinned: Parlo only ever connects to its own phone over the loopback interface, and
 * adbd in turn checks Parlo's key against the one it was given while pairing.
 */
internal object Tls {
    private val provider by lazy { Conscrypt.newProvider() }

    fun context(key: AdbKey): SSLContext = SSLContext.getInstance("TLSv1.3", provider).apply {
        init(arrayOf(ClientKeyManager(key)), arrayOf(AcceptAnyServer), null)
    }

    /** Wraps a connected plain socket in TLS as the client and completes the handshake. */
    fun handshake(context: SSLContext, socket: Socket, host: String, port: Int): SSLSocket =
        (context.socketFactory.createSocket(socket, host, port, true) as SSLSocket).apply {
            useClientMode = true
            startHandshake()
        }

    /** RFC 5705 keying material bound to this TLS session, as pairing mixes into the password. */
    fun exportKeyingMaterial(socket: SSLSocket, label: String, length: Int): ByteArray =
        Conscrypt.exportKeyingMaterial(socket, label, null, length)

    private class ClientKeyManager(private val key: AdbKey) : X509ExtendedKeyManager() {
        override fun chooseClientAlias(keyTypes: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) =
            ALIAS.takeIf { keyTypes.orEmpty().contains("RSA") }

        override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
            arrayOf(key.certificate).takeIf { alias == ALIAS }

        override fun getPrivateKey(alias: String?): PrivateKey? = key.privateKey.takeIf { alias == ALIAS }

        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)

        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?) = null

        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?) = null
    }

    // adbd uses a self-signed certificate, so there is nothing to verify it against. Parlo only
    // connects to wireless debugging on this phone's own addresses (AdbDiscovery keeps only
    // services on them), and adbd accepts Parlo only because the user paired it with the code
    // shown on screen.
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private object AcceptAnyServer : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private const val ALIAS = "parlo"
}
