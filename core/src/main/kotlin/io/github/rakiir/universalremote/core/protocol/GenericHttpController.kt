package io.github.rakiir.universalremote.core.protocol

import io.github.rakiir.universalremote.core.net.LocalEndpoint
import io.github.rakiir.universalremote.core.net.LocalHttpClient

/**
 * User-defined HTTP commands for devices with a simple local HTTP API.
 * Payload format: `METHOD /path` optionally followed by a newline and a body,
 * for example `POST /api/power` or `GET /cmd?key=mute`. Only paths are
 * accepted, never full URLs, so a command can only reach the configured device.
 * If a credential is stored it is sent as the `Authorization` header value.
 */
class GenericHttpController(
    private val endpoint: LocalEndpoint,
    private val http: LocalHttpClient,
    private val authorization: String?,
) : DeviceController {

    override suspend fun send(payload: String): CommandResult = safely {
        val command = parse(payload)
        val headers = buildMap {
            authorization?.let { put("Authorization", it) }
            if (command.body != null) put("Content-Type", "application/json")
        }
        val result = http.request(endpoint, command.method, command.path, command.body, headers)
        if (result.isSuccess) CommandResult.Success else CommandResult.Failure("Device answered HTTP ${result.status}")
    }

    data class HttpCommand(val method: String, val path: String, val body: String?)

    companion object {
        fun parse(payload: String): HttpCommand {
            val firstLine = payload.substringBefore('\n').trim()
            val body = payload.substringAfter('\n', "").takeIf { it.isNotBlank() }
            val parts = firstLine.split(Regex("\\s+"), limit = 2)
            require(parts.size == 2) { "Command must look like 'POST /path'" }
            val method = parts[0].uppercase()
            val path = parts[1]
            require(method in LocalHttpClient.ALLOWED_METHODS) { "Unsupported HTTP method '$method'" }
            require(path.startsWith("/") && !path.startsWith("//") && !path.contains("://")) {
                "Command path must start with '/' and may not be a full URL"
            }
            require(path.none { it == '\r' || it == '\n' || it == ' ' }) { "Command path contains invalid characters" }
            return HttpCommand(method, path, body)
        }
    }
}
