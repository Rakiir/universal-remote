package io.github.rakiir.universalremote.core.discovery

import io.github.rakiir.universalremote.core.net.LocalNetworkPolicy
import java.net.InetAddress
import java.net.URI

/** A device that answered an SSDP M-SEARCH on the local network. */
data class SsdpResponse(
    val sender: InetAddress,
    val searchTarget: String,
    val usn: String,
    val location: URI?,
    val server: String?,
)

object Ssdp {
    const val MULTICAST_ADDRESS = "239.255.255.250"
    const val PORT = 1900

    fun searchRequest(searchTarget: String, maxWaitSeconds: Int = 2): String {
        require(searchTarget.none { it == '\r' || it == '\n' }) { "Invalid search target" }
        return buildString {
            append("M-SEARCH * HTTP/1.1\r\n")
            append("HOST: $MULTICAST_ADDRESS:$PORT\r\n")
            append("MAN: \"ssdp:discover\"\r\n")
            append("MX: ${maxWaitSeconds.coerceIn(1, 5)}\r\n")
            append("ST: $searchTarget\r\n")
            append("\r\n")
        }
    }

    /**
     * Parses and validates a unicast M-SEARCH response. Returns null when the
     * packet is malformed, comes from a non-local sender, or advertises a
     * LOCATION that points somewhere other than the sender itself (a classic
     * way to make a client fetch an arbitrary URL).
     */
    fun parseResponse(packet: String, sender: InetAddress): SsdpResponse? {
        if (!LocalNetworkPolicy.isLocalAddress(sender) || sender.isMulticastAddress) return null
        val lines = packet.split("\r\n", "\n")
        val status = lines.firstOrNull()?.trim() ?: return null
        if (!status.startsWith("HTTP/1.1 200")) return null
        val headers = lines.drop(1).mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) null else line.substring(0, idx).trim().uppercase() to line.substring(idx + 1).trim()
        }.toMap()
        val st = headers["ST"] ?: return null
        val usn = headers["USN"] ?: return null
        val location = headers["LOCATION"]?.let { raw ->
            val uri = runCatching { URI(raw) }.getOrNull() ?: return null
            if (uri.scheme !in setOf("http", "https")) return null
            val host = uri.host?.removePrefix("[")?.removeSuffix("]") ?: return null
            val hostAddress = runCatching {
                if (LocalNetworkPolicy.isIpLiteral(host)) InetAddress.getByName(host) else null
            }.getOrNull() ?: return null
            if (hostAddress != sender) return null
            uri
        }
        return SsdpResponse(sender, st, usn, location, headers["SERVER"])
    }
}

/** Fields of a UPnP device description document we care about. */
data class UpnpDeviceDescription(
    val friendlyName: String?,
    val manufacturer: String?,
    val modelName: String?,
    val modelNumber: String?,
    val serialNumber: String?,
    val udn: String?,
)

object UpnpDescriptionParser {
    fun parse(xml: String): UpnpDeviceDescription {
        // Only the first <device> block; nested embedded devices are ignored.
        val device = Regex("""<device>([\s\S]*)</device>""").find(xml)?.groupValues?.get(1) ?: xml
        fun tag(name: String): String? = Regex("""<$name>\s*([^<]*?)\s*</$name>""")
            .find(device)?.groupValues?.get(1)?.let(::unescape)?.takeIf { it.isNotBlank() }
        return UpnpDeviceDescription(
            friendlyName = tag("friendlyName"),
            manufacturer = tag("manufacturer"),
            modelName = tag("modelName"),
            modelNumber = tag("modelNumber"),
            serialNumber = tag("serialNumber"),
            udn = tag("UDN"),
        )
    }

    private fun unescape(s: String) = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")
}
