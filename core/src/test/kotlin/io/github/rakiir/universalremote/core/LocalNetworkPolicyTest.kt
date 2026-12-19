package io.github.rakiir.universalremote.core

import io.github.rakiir.universalremote.core.net.LocalNetworkPolicy
import io.github.rakiir.universalremote.core.net.NonLocalDestinationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class LocalNetworkPolicyTest {
    private fun ip(s: String) = InetAddress.getByName(s)

    @Test fun privateAndLinkLocalAddressesAreLocal() {
        listOf("10.0.0.5", "172.16.1.1", "172.31.255.254", "192.168.1.20", "169.254.3.4", "127.0.0.1",
            "fe80::1", "fd12:3456::1", "::1", "239.255.255.250", "224.0.0.251", "ff02::fb")
            .forEach { assertTrue(it, LocalNetworkPolicy.isLocalAddress(ip(it))) }
    }

    @Test fun publicAddressesAreRejected() {
        listOf("8.8.8.8", "1.1.1.1", "172.32.0.1", "100.64.0.1", "2001:4860:4860::8888", "0.0.0.0", "224.0.1.1")
            .forEach { assertFalse(it, LocalNetworkPolicy.isLocalAddress(ip(it))) }
    }

    @Test fun publicHostnamesAreRefusedWithoutAnyLookup() {
        var lookups = 0
        val resolver: (String) -> List<InetAddress> = { lookups++; listOf(ip("192.168.1.2")) }
        listOf("example.com", "api.tracker.io", "telemetry.vendor.net").forEach {
            try {
                LocalNetworkPolicy.requireLocal(it, resolver)
                throw AssertionError("$it should have been refused")
            } catch (expected: NonLocalDestinationException) { }
        }
        assertEquals(0, lookups)
    }

    @Test fun localHostnameResolvingToPublicAddressIsRefused() {
        try {
            LocalNetworkPolicy.requireLocal("tv.local") { listOf(ip("192.168.1.9"), ip("93.184.216.34")) }
            throw AssertionError("rebinding to a public address must be refused")
        } catch (expected: NonLocalDestinationException) { }
    }

    @Test fun localHostnamesAndLiteralsAreAccepted() {
        assertEquals(ip("192.168.1.9"), LocalNetworkPolicy.requireLocal("living-room-tv.local") { listOf(ip("192.168.1.9")) })
        assertEquals(ip("10.1.2.3"), LocalNetworkPolicy.requireLocal("10.1.2.3"))
        assertEquals(ip("fe80::1"), LocalNetworkPolicy.requireLocal("[fe80::1]"))
    }
}
