package io.github.rakiir.universalremote.core.discovery

import io.github.rakiir.universalremote.core.catalog.DiscoveryMethod
import java.net.InetAddress

/** A candidate found on the local network. It is never sent anywhere; it is only shown to the user. */
data class DiscoveredDevice(
    val key: String,
    val method: DiscoveryMethod,
    val protocolId: String,
    val address: InetAddress,
    val port: Int,
    val name: String,
    val manufacturer: String? = null,
    val model: String? = null,
)
