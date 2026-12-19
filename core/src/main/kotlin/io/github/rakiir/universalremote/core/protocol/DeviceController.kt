package io.github.rakiir.universalremote.core.protocol

import io.github.rakiir.universalremote.core.net.LocalEndpoint
import io.github.rakiir.universalremote.core.net.LocalHttpClient
import io.github.rakiir.universalremote.core.net.NonLocalDestinationException

sealed interface CommandResult {
    data object Success : CommandResult
    data class Failure(val reason: String) : CommandResult
}

/** Sends commands to one configured device. Implementations talk only to [LocalEndpoint]s. */
interface DeviceController {
    suspend fun send(payload: String): CommandResult
}

/** Everything a controller needs to reach a device. The credential never leaves the process except to that device. */
data class ControllerConfig(
    val protocolId: String,
    val endpoint: LocalEndpoint?,
    val credential: String? = null,
)

class UnsupportedProtocolException(protocolId: String) : IllegalArgumentException("Unsupported protocol '$protocolId'")

object Protocols {
    const val ROKU_ECP = "roku-ecp"
    const val GENERIC_HTTP = "generic-http"
    const val DEMO = "demo"

    /** Protocol ids that have an implementation in this build. The catalog may only reference these. */
    val IMPLEMENTED = setOf(ROKU_ECP, GENERIC_HTTP, DEMO)
}

class ControllerFactory(
    private val http: LocalHttpClient = LocalHttpClient(),
    private val demo: DemoController = DemoController(),
) {
    fun create(config: ControllerConfig): DeviceController = when (config.protocolId) {
        Protocols.ROKU_ECP -> RokuEcpController(requireEndpoint(config), http)
        Protocols.GENERIC_HTTP -> GenericHttpController(requireEndpoint(config), http, config.credential)
        Protocols.DEMO -> demo
        else -> throw UnsupportedProtocolException(config.protocolId)
    }

    private fun requireEndpoint(config: ControllerConfig) =
        config.endpoint ?: throw IllegalArgumentException("This device needs a network address")
}

internal suspend fun safely(block: suspend () -> CommandResult): CommandResult = try {
    block()
} catch (e: NonLocalDestinationException) {
    CommandResult.Failure("Blocked: destination is not on the local network")
} catch (e: java.net.SocketTimeoutException) {
    CommandResult.Failure("The device did not respond in time")
} catch (e: java.io.IOException) {
    CommandResult.Failure("Could not reach the device")
} catch (e: IllegalArgumentException) {
    CommandResult.Failure(e.message ?: "Invalid command")
}
