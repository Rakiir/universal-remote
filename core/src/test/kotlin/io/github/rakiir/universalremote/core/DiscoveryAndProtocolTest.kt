package io.github.rakiir.universalremote.core

import com.sun.net.httpserver.HttpServer
import io.github.rakiir.universalremote.core.discovery.Ssdp
import io.github.rakiir.universalremote.core.discovery.UpnpDescriptionParser
import io.github.rakiir.universalremote.core.log.Redactor
import io.github.rakiir.universalremote.core.net.LocalEndpoint
import io.github.rakiir.universalremote.core.net.LocalHttpClient
import io.github.rakiir.universalremote.core.protocol.CommandResult
import io.github.rakiir.universalremote.core.protocol.ControllerConfig
import io.github.rakiir.universalremote.core.protocol.ControllerFactory
import io.github.rakiir.universalremote.core.protocol.GenericHttpController
import io.github.rakiir.universalremote.core.protocol.Protocols
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Collections

class DiscoveryAndProtocolTest {
    private val sender = InetAddress.getByName("192.168.1.20")

    @Test fun ssdpResponseFromLocalDeviceIsAccepted() {
        val packet = "HTTP/1.1 200 OK\r\nCache-Control: max-age=3600\r\nST: roku:ecp\r\n" +
            "USN: uuid:roku:ecp:X0000\r\nLOCATION: http://192.168.1.20:8060/\r\nServer: Roku/9.0 UPnP/1.0\r\n\r\n"
        val response = Ssdp.parseResponse(packet, sender)
        assertNotNull(response)
        assertEquals("roku:ecp", response!!.searchTarget)
        assertEquals(8060, response.location!!.port)
    }

    @Test fun ssdpLocationPointingElsewhereIsIgnored() {
        val packet = "HTTP/1.1 200 OK\r\nST: roku:ecp\r\nUSN: uuid:x\r\nLOCATION: http://203.0.113.7/desc.xml\r\n\r\n"
        assertNull(Ssdp.parseResponse(packet, sender))
        val other = "HTTP/1.1 200 OK\r\nST: roku:ecp\r\nUSN: uuid:x\r\nLOCATION: http://192.168.1.99/desc.xml\r\n\r\n"
        assertNull(Ssdp.parseResponse(other, sender))
    }

    @Test fun ssdpFromPublicSenderIsIgnored() {
        val packet = "HTTP/1.1 200 OK\r\nST: roku:ecp\r\nUSN: uuid:x\r\n\r\n"
        assertNull(Ssdp.parseResponse(packet, InetAddress.getByName("8.8.8.8")))
    }

    @Test fun upnpDescriptionIsParsed() {
        val xml = "<root><device><friendlyName>Living Room &amp; Den</friendlyName><manufacturer>Roku</manufacturer>" +
            "<modelName>Ultra</modelName><UDN>uuid:1</UDN></device></root>"
        val d = UpnpDescriptionParser.parse(xml)
        assertEquals("Living Room & Den", d.friendlyName)
        assertEquals("Roku", d.manufacturer)
        assertEquals("Ultra", d.modelName)
    }

    @Test fun genericHttpRejectsFullUrls() {
        listOf("GET http://evil.example/x", "POST //evil.example/x", "FETCH /x", "nothing")
            .forEach { p -> assertTrue(runCatching { GenericHttpController.parse(p) }.isFailure) }
        assertEquals("/api/power", GenericHttpController.parse("POST /api/power").path)
    }

    @Test fun endpointRefusesPublicAddress() {
        assertTrue(runCatching { LocalEndpoint(InetAddress.getByName("8.8.8.8"), 80) }.isFailure)
    }

    /** End-to-end against a mock device on loopback: commands reach it, and a redirect to example.com is not followed (only 3 hits). */
    @Test fun rokuAndGenericHttpTalkToMockDevice() = runBlocking {
        val hits = Collections.synchronizedList(mutableListOf<String>())
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            hits += "${exchange.requestMethod} ${exchange.requestURI} auth=${exchange.requestHeaders.getFirst("Authorization")}"
            if (exchange.requestURI.path == "/redirect") {
                exchange.responseHeaders.add("Location", "http://example.com/")
                exchange.sendResponseHeaders(302, -1)
            } else {
                exchange.sendResponseHeaders(200, -1)
            }
            exchange.close()
        }
        server.start()
        try {
            val endpoint = LocalEndpoint(InetAddress.getLoopbackAddress(), server.address.port)
            val factory = ControllerFactory(LocalHttpClient())
            val roku = factory.create(ControllerConfig(Protocols.ROKU_ECP, endpoint))
            assertEquals(CommandResult.Success, roku.send("Home"))
            assertTrue(roku.send("Home/../../x") is CommandResult.Failure)

            val http = factory.create(ControllerConfig(Protocols.GENERIC_HTTP, endpoint, "Bearer abc"))
            assertEquals(CommandResult.Success, http.send("POST /api/power"))
            assertTrue(http.send("GET /redirect") is CommandResult.Failure)

            assertEquals(
                listOf("POST /keypress/Home auth=null", "POST /api/power auth=Bearer abc", "GET /redirect auth=Bearer abc"),
                hits.toList(),
            )
        } finally {
            server.stop(0)
        }
    }

    @Test fun demoDeviceWorksWithoutAnyNetwork() = runBlocking {
        val demo = ControllerFactory().create(ControllerConfig(Protocols.DEMO, null))
        assertEquals(CommandResult.Success, demo.send("Power"))
    }

    @Test fun secretsAreRedacted() {
        val line = "connect password=hunter2 token: abc123 Authorization: Bearer xyz http://admin:pw@10.0.0.2/"
        val redacted = Redactor.redact(line)
        listOf("hunter2", "abc123", "xyz", "admin:pw").forEach { assertFalse(redacted, redacted.contains(it)) }
    }
}
