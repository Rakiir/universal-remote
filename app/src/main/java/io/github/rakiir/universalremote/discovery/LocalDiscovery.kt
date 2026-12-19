package io.github.rakiir.universalremote.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import io.github.rakiir.universalremote.core.catalog.DiscoveryMethod
import io.github.rakiir.universalremote.core.discovery.DiscoveredDevice
import io.github.rakiir.universalremote.core.discovery.Ssdp
import io.github.rakiir.universalremote.core.discovery.UpnpDescriptionParser
import io.github.rakiir.universalremote.core.net.LocalEndpoint
import io.github.rakiir.universalremote.core.net.LocalHttpClient
import io.github.rakiir.universalremote.core.net.LocalNetworkPolicy
import io.github.rakiir.universalremote.diagnostics.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

data class DiscoveryTarget(val protocolId: String, val method: DiscoveryMethod, val value: String)

/**
 * Finds devices on the local network with SSDP and mDNS/DNS-SD only. There is
 * no cloud lookup. Discovery runs only while the user has the discovery
 * screen open; nothing runs in the background.
 */
class LocalDiscovery(
    private val context: Context,
    private val http: LocalHttpClient,
) {
    fun isOnLocalNetwork(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun discover(targets: List<DiscoveryTarget>, timeoutMillis: Long = 4_000): Flow<DiscoveredDevice> = channelFlow {
        targets.filter { it.method == DiscoveryMethod.SSDP }.forEach { target ->
            launch(Dispatchers.IO) { ssdp(target, timeoutMillis).collect { send(it) } }
        }
        targets.filter { it.method == DiscoveryMethod.MDNS }.forEach { target ->
            launch { mdns(target, timeoutMillis).collect { send(it) } }
        }
    }

    private fun ssdp(target: DiscoveryTarget, timeoutMillis: Long): Flow<DiscoveredDevice> = channelFlow {
        DatagramSocket().use { socket ->
            socket.soTimeout = 500
            val request = Ssdp.searchRequest(target.value).toByteArray()
            val group = InetAddress.getByName(Ssdp.MULTICAST_ADDRESS)
            repeat(2) { socket.send(DatagramPacket(request, request.size, group, Ssdp.PORT)) }
            val seen = mutableSetOf<String>()
            val deadline = System.currentTimeMillis() + timeoutMillis
            val buffer = ByteArray(2048)
            while (isActive && System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                val response = Ssdp.parseResponse(String(packet.data, 0, packet.length), packet.address) ?: continue
                if (!seen.add(response.usn)) continue
                val port = response.location?.port?.takeIf { it > 0 } ?: continue
                val description = response.location?.let { loc ->
                    runCatching {
                        val endpoint = LocalEndpoint(response.sender, port, loc.scheme == "https")
                        val path = (loc.rawPath?.takeIf { it.isNotEmpty() } ?: "/") + (loc.rawQuery?.let { "?$it" } ?: "")
                        UpnpDescriptionParser.parse(http.request(endpoint, "GET", path).body)
                    }.getOrNull()
                }
                send(
                    DiscoveredDevice(
                        key = "ssdp:${response.usn}",
                        method = DiscoveryMethod.SSDP,
                        protocolId = target.protocolId,
                        address = response.sender,
                        port = port,
                        name = description?.friendlyName ?: response.sender.hostAddress.orEmpty(),
                        manufacturer = description?.manufacturer,
                        model = description?.modelName,
                    ),
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    @Suppress("DEPRECATION") // resolveService is the API available on every supported version.
    private fun mdns(target: DiscoveryTarget, timeoutMillis: Long): Flow<DiscoveredDevice> = callbackFlow {
        val nsd = context.getSystemService(NsdManager::class.java)
        if (nsd == null) {
            close(); return@callbackFlow
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                AppLog.w("mDNS discovery failed to start: $errorCode"); close()
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val host = info.host ?: return
                        if (!LocalNetworkPolicy.isLocalAddress(host)) return
                        trySend(
                            DiscoveredDevice(
                                key = "mdns:${info.serviceName}@${host.hostAddress}",
                                method = DiscoveryMethod.MDNS,
                                protocolId = target.protocolId,
                                address = host,
                                port = info.port,
                                name = info.serviceName,
                            ),
                        )
                    }
                })
            }
        }
        nsd.discoverServices(target.value, NsdManager.PROTOCOL_DNS_SD, listener)
        val timer = launch {
            kotlinx.coroutines.delay(timeoutMillis)
            close()
        }
        awaitClose {
            timer.cancel()
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }
}
