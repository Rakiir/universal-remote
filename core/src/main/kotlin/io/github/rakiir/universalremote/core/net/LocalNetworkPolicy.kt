package io.github.rakiir.universalremote.core.net

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

class NonLocalDestinationException(message: String) : SecurityException(message)

/**
 * The single rule every outgoing connection must pass: the destination is on
 * the user's local network. Public internet addresses are always refused, so
 * the app cannot contact developer-operated or third-party servers even by
 * mistake (for example through a redirect or a hostile discovery response).
 */
object LocalNetworkPolicy {

    /** Hostname suffixes that resolve on the local network rather than via public DNS. */
    private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home", ".home.arpa", ".internal", ".localdomain")

    fun isLocalAddress(address: InetAddress): Boolean = when {
        address.isAnyLocalAddress -> false
        address.isLoopbackAddress -> true
        address.isLinkLocalAddress -> true // 169.254/16, fe80::/10
        address.isSiteLocalAddress -> true // 10/8, 172.16/12, 192.168/16, fec0::/10
        address is Inet6Address && isUniqueLocal(address) -> true // fc00::/7
        address.isMulticastAddress -> isLocalMulticast(address)
        else -> false
    }

    /** Organisation/link-scoped multicast used by SSDP (239.255.255.250) and mDNS (224.0.0.251, ff02::fb). */
    private fun isLocalMulticast(address: InetAddress): Boolean = when (address) {
        is Inet4Address -> {
            val b = address.address
            val first = b[0].toInt() and 0xff
            (first == 224 && b[1].toInt() == 0 && b[2].toInt() == 0) || first == 239
        }
        is Inet6Address -> address.isMCLinkLocal || address.isMCSiteLocal || address.isMCOrgLocal
        else -> false
    }

    private fun isUniqueLocal(address: Inet6Address): Boolean =
        (address.address[0].toInt() and 0xfe) == 0xfc

    /** True if [host] is an IP literal; never triggers a DNS lookup. */
    fun isIpLiteral(host: String): Boolean {
        val h = host.removePrefix("[").removeSuffix("]")
        return IPV4.matches(h) || (h.contains(':') && IPV6_CHARS.matches(h))
    }

    /** Hostnames we are willing to resolve: they cannot leak to a public DNS resolver as a meaningful query. */
    fun isLocalHostname(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        if (h == "localhost") return true
        if (h.isEmpty() || !HOSTNAME.matches(h)) return false
        return !h.contains('.') || LOCAL_SUFFIXES.any { h.endsWith(it) }
    }

    /**
     * Validates [host] (an IP literal or a local hostname) and returns the
     * resolved address to connect to. Every address the name resolves to must
     * be local, which also defeats DNS-rebinding tricks. Callers must connect to
     * the returned address, not re-resolve the name.
     */
    fun requireLocal(
        host: String,
        resolver: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    ): InetAddress {
        val trimmed = host.trim().removePrefix("[").removeSuffix("]")
        if (trimmed.isEmpty()) throw NonLocalDestinationException("No host given")
        if (!isIpLiteral(trimmed) && !isLocalHostname(trimmed)) {
            throw NonLocalDestinationException("'$trimmed' is not a local-network host name")
        }
        val addresses = resolver(trimmed)
        if (addresses.isEmpty()) throw NonLocalDestinationException("'$trimmed' did not resolve")
        val nonLocal = addresses.filterNot(::isLocalAddress)
        if (nonLocal.isNotEmpty()) {
            throw NonLocalDestinationException("'$trimmed' resolves to a non-local address")
        }
        return addresses.first()
    }

    fun requireLocal(address: InetAddress): InetAddress {
        if (!isLocalAddress(address)) throw NonLocalDestinationException("Destination is not on the local network")
        return address
    }

    private val IPV4 = Regex("""^(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(\.(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)){3}$""")
    private val IPV6_CHARS = Regex("""^[0-9a-fA-F:.]+(%[\w.]+)?$""")
    private val HOSTNAME = Regex("""^[a-z0-9]([a-z0-9-]{0,62})(\.[a-z0-9]([a-z0-9-]{0,62}))*$""")
}
