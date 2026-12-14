package io.github.alokdebnath.parlo.core.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.Executors
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Finds adbd's wireless-debugging ports through mDNS (`NsdManager`).
 *
 * Other phones on the same Wi-Fi advertise the same services, so only a service whose address is
 * one of this phone's own addresses counts. Its port is then used on the loopback interface,
 * because adbd listens on every interface.
 */
class AdbDiscovery(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)

    /** The port of the "Pair device with pairing code" dialog, while that dialog is open. */
    suspend fun findPairingPort(timeoutMillis: Long = 15_000): Int? = findPort(PAIRING, timeoutMillis)

    /** The port wireless debugging accepts paired connections on. */
    suspend fun findConnectPort(timeoutMillis: Long = 10_000): Int? = findPort(CONNECT, timeoutMillis)

    private suspend fun findPort(type: String, timeoutMillis: Long): Int? = withTimeoutOrNull(timeoutMillis) {
        val own = ownAddresses()
        callbackFlow {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onServiceFound(service: NsdServiceInfo) {
                    resolve(service) { resolved ->
                        if (resolved.isOn(own) &&
                            isListening(resolved.port)
                        ) {
                            trySend(resolved.port)
                        }
                    }
                }

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    close()
                }

                override fun onDiscoveryStarted(serviceType: String) = Unit

                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onServiceLost(service: NsdServiceInfo) = Unit

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
        }.firstOrNull()
    }

    /**
     * Resolves one service. Resolution is serialised, because before Android 14 a second resolve
     * while one is running fails with `FAILURE_ALREADY_ACTIVE`.
     */
    private fun resolve(service: NsdServiceInfo, onResolved: (NsdServiceInfo) -> Unit) {
        resolver.execute {
            val done = java.util.concurrent.CountDownLatch(1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val callback = object : NsdManager.ServiceInfoCallback {
                    override fun onServiceUpdated(info: NsdServiceInfo) {
                        onResolved(info)
                        done.countDown()
                    }

                    override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = done.countDown()

                    override fun onServiceLost() = done.countDown()

                    override fun onServiceInfoCallbackUnregistered() = Unit
                }
                nsd.registerServiceInfoCallback(service, resolver, callback)
                done.await(RESOLVE_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
                runCatching { nsd.unregisterServiceInfoCallback(callback) }
            } else {
                @Suppress("DEPRECATION")
                nsd.resolveService(
                    service,
                    object : NsdManager.ResolveListener {
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            onResolved(info)
                            done.countDown()
                        }

                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = done.countDown()
                    },
                )
                done.await(RESOLVE_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }

    private fun NsdServiceInfo.isOn(own: Set<InetAddress>): Boolean {
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            hostAddresses
        } else {
            @Suppress("DEPRECATION")
            listOfNotNull(host)
        }
        return port > 0 && addresses.any { it in own }
    }

    /**
     * Whether something listens on [port] here, tried a few times because adbd may still be coming
     * up. After adbd restarts, the cached advertisement of its old port can outlive it, and only
     * the new one is worth returning.
     */
    private fun isListening(port: Int): Boolean {
        repeat(LISTEN_CHECKS) { attempt ->
            val open = runCatching {
                Socket().use {
                    it.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), LISTEN_CHECK_MILLIS)
                }
            }.isSuccess
            if (open) return true
            if (attempt < LISTEN_CHECKS - 1) Thread.sleep(LISTEN_RETRY_MILLIS)
        }
        return false
    }

    private fun ownAddresses(): Set<InetAddress> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.toSet()
    }.getOrDefault(emptySet())

    private companion object {
        const val PAIRING = "_adb-tls-pairing._tcp"
        const val CONNECT = "_adb-tls-connect._tcp"
        const val RESOLVE_TIMEOUT_SECONDS = 5L
        const val LISTEN_CHECK_MILLIS = 500
        const val LISTEN_CHECKS = 3
        const val LISTEN_RETRY_MILLIS = 300L
        val resolver = Executors.newSingleThreadExecutor { Thread(it, "adb-mdns").apply { isDaemon = true } }
    }
}
