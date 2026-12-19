package io.github.rakiir.universalremote.core.catalog

import kotlinx.serialization.Serializable

/**
 * The bundled device and protocol metadata shipped inside the APK.
 *
 * Device definitions (this file and `catalog.json`) are deliberately kept
 * separate from protocol implementation code (`core.protocol`): adding a
 * manufacturer or model is a data change, adding a protocol is a code change.
 * Nothing in the catalog is ever downloaded; new entries arrive with app releases.
 */
@Serializable
data class DeviceCatalog(
    val schemaVersion: Int,
    val catalogVersion: Int,
    val protocols: List<ProtocolDefinition>,
    val categories: List<CategoryDefinition>,
    val manufacturers: List<ManufacturerDefinition>,
    val commandSets: List<CommandSetDefinition>,
) {
    fun protocol(id: String): ProtocolDefinition? = protocols.firstOrNull { it.id == id }
    fun commandSet(id: String): CommandSetDefinition? = commandSets.firstOrNull { it.id == id }
}

@Serializable
enum class Transport { HTTP, HTTPS, WEBSOCKET, TCP, UDP, BLUETOOTH, INFRARED, MOCK }

@Serializable
enum class DiscoveryMethod { MDNS, SSDP }

@Serializable
data class DiscoveryHint(
    val method: DiscoveryMethod,
    /** SSDP search target (`ST`) or DNS-SD service type, e.g. `roku:ecp` or `_http._tcp`. */
    val value: String,
)

@Serializable
data class ProtocolDefinition(
    val id: String,
    val name: String,
    val transport: Transport,
    val defaultPort: Int? = null,
    val discovery: List<DiscoveryHint> = emptyList(),
    val requiresCredentials: Boolean = false,
    /** Whether the user may add their own commands for this protocol. */
    val allowsCustomCommands: Boolean = false,
    val description: String,
)

@Serializable
data class CategoryDefinition(val id: String, val name: String)

@Serializable
data class ManufacturerDefinition(
    val id: String,
    val name: String,
    val models: List<ModelDefinition> = emptyList(),
)

@Serializable
data class ModelDefinition(
    val id: String,
    val name: String,
    val categoryId: String,
    val protocolIds: List<String>,
    val commandSetId: String? = null,
    val capabilities: List<String> = emptyList(),
    val notes: String? = null,
)

@Serializable
data class CommandSetDefinition(
    val id: String,
    val protocolId: String,
    val commands: List<CommandDefinition>,
)

@Serializable
data class CommandDefinition(
    val id: String,
    val label: String,
    /** Protocol-specific payload, e.g. a Roku ECP key name or `POST /path` for generic HTTP. */
    val payload: String,
    val group: String? = null,
)
