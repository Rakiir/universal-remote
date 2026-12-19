package io.github.rakiir.universalremote.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL

data class LocalEndpoint(val address: InetAddress, val port: Int, val useTls: Boolean = false) {
    init {
        require(port in 1..65535) { "Port out of range" }
        LocalNetworkPolicy.requireLocal(address)
    }

    fun url(path: String): URL {
        require(path.startsWith("/") && !path.contains("://") && !path.startsWith("//")) { "Path must be a local path" }
        val host = address.hostAddress.let { if (address is Inet6Address) "[${it.substringBefore('%')}]" else it }
        val scheme = if (useTls) "https" else "http"
        return URL("$scheme://$host:$port$path")
    }
}

data class HttpResult(val status: Int, val body: String) {
    val isSuccess: Boolean get() = status in 200..299
}

/**
 * Minimal HTTP client for talking to devices on the local network. Built on
 * the platform's HttpURLConnection, so no third-party networking library is
 * shipped. Redirects are never followed (a redirect could point off-network),
 * caches are disabled, and every request is re-checked against
 * [LocalNetworkPolicy]. Request and response bodies are never logged.
 */
class LocalHttpClient(
    private val connectTimeoutMillis: Int = 3_000,
    private val readTimeoutMillis: Int = 5_000,
    private val maxBodyBytes: Int = 256 * 1024,
) {
    suspend fun request(
        endpoint: LocalEndpoint,
        method: String,
        path: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): HttpResult = withContext(Dispatchers.IO) {
        require(method in ALLOWED_METHODS) { "Unsupported HTTP method" }
        LocalNetworkPolicy.requireLocal(endpoint.address)
        val connection = endpoint.url(path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = connectTimeoutMillis
            connection.readTimeout = readTimeoutMillis
            connection.requestMethod = method
            headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray()) }
            } else if (method == "POST" || method == "PUT") {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(0)
                connection.outputStream.close()
            }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val text = stream?.use { input ->
                val bytes = input.readNBytesCompat(maxBodyBytes)
                String(bytes)
            } ?: ""
            HttpResult(status, text)
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    companion object {
        val ALLOWED_METHODS = setOf("GET", "POST", "PUT", "DELETE")
    }
}
