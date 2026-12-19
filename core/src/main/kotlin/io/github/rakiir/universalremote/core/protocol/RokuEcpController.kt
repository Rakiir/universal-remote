package io.github.rakiir.universalremote.core.protocol

import io.github.rakiir.universalremote.core.net.LocalEndpoint
import io.github.rakiir.universalremote.core.net.LocalHttpClient
import java.net.URLEncoder

/**
 * Roku External Control Protocol: plain HTTP on port 8060 of the device,
 * discovered with SSDP search target `roku:ecp`. Payloads are ECP key names
 * (e.g. `Home`, `Select`, `VolumeUp`) or `Lit_<char>` for text entry.
 */
class RokuEcpController(
    private val endpoint: LocalEndpoint,
    private val http: LocalHttpClient,
) : DeviceController {

    override suspend fun send(payload: String): CommandResult = safely {
        require(KEY.matches(payload)) { "Invalid Roku key '$payload'" }
        val key = URLEncoder.encode(payload, "UTF-8")
        val result = http.request(endpoint, "POST", "/keypress/$key")
        if (result.isSuccess) CommandResult.Success else CommandResult.Failure("Device answered HTTP ${result.status}")
    }

    companion object {
        const val DEFAULT_PORT = 8060
        private val KEY = Regex("""^(Lit_.{1,4}|[A-Za-z0-9]{1,32})$""")
    }
}
