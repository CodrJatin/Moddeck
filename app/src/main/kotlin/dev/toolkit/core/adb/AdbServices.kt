package dev.toolkit.core.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.NetworkInterface
import kotlin.coroutines.resume

/**
 * Finds the ports Wireless debugging listens on. Android advertises them over mDNS on the
 * Wi-Fi network: the pairing port only while "Pair device with pairing code" is open, the
 * connect port whenever Wireless debugging is on.
 */
object AdbServices {
    const val PAIRING = "_adb-tls-pairing._tcp"
    const val CONNECT = "_adb-tls-connect._tcp"
    private const val TAG = "AdbServices"

    /** This phone's port for [type], or null if it isn't advertised within [timeoutMs]. */
    suspend fun findOwnPort(context: Context, type: String, timeoutMs: Long): Int? {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return null
        val found = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Discovery of $serviceType failed: $errorCode")
                found.close()
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceFound(info: NsdServiceInfo) { found.trySend(info) }
            override fun onServiceLost(info: NsdServiceInfo) {}
        }
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            return withTimeoutOrNull(timeoutMs) {
                val own = ownAddresses()
                // Resolve one at a time: older Android versions refuse a second resolve in flight.
                for (info in found) {
                    val resolved = resolve(nsd, info) ?: continue
                    @Suppress("DEPRECATION") // getHost: the replacement (hostAddresses) is API 34+.
                    val host = resolved.host?.hostAddress
                    if (PairingLogic.isOwnAddress(host, own) && resolved.port > 0) return@withTimeoutOrNull resolved.port
                }
                null
            }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
            found.close()
        }
    }

    @Suppress("DEPRECATION") // resolveService: still works; its replacement is API 34+ only.
    private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): NsdServiceInfo? =
        suspendCancellableCoroutine { cont ->
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    if (cont.isActive) cont.resume(null)
                }
                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    if (cont.isActive) cont.resume(serviceInfo)
                }
            })
        }

    private fun ownAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .mapNotNull { it.hostAddress }
    }.getOrDefault(emptyList())
}
