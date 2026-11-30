package dev.jarvis.assistant.net

import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Self-test of the tier R HTTPS loopback server (H1a-3b-2), with positive and negative controls: the
 * same server and client succeed when the test CA is trusted and the name matches, and fail, for the
 * right reason, when trust or the name is wrong. JVM evidence only.
 */
class TlsLoopbackServerTest {

    private companion object {
        val identity: TestPkiIdentity by lazy { TestPki.generate() }
        val otherIdentity: TestPkiIdentity by lazy { TestPki.generate() }

        const val GET = "GET /ping HTTP/1.1\r\nHost: api.example.test\r\nConnection: close\r\n\r\n"
        val OK = "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray(Charsets.ISO_8859_1)

        fun awaitTrue(what: String, timeoutMillis: Long = 5000, condition: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (!condition()) {
                assertTrue("timed out waiting for: $what", System.currentTimeMillis() < deadline)
                Thread.sleep(10)
            }
        }

        fun messagesOf(e: Throwable): List<String> = generateSequence(e) { it.cause }.mapNotNull { it.message }.toList()
    }

    @Test
    fun positive_control_handshake_and_request_with_the_test_ca_and_the_right_name() {
        TlsLoopbackServer(identity) { OK }.use { server ->
            val client = TlsTestClient.trusting(identity.caCertificate)
            val response = TlsTestClient.exchange(client, server.port, TestPki.SERVER_NAME, GET)
            assertTrue(response, response.startsWith("HTTP/1.1 200"))
            assertTrue(response, response.endsWith("ok"))
            awaitTrue("one completed handshake") { server.completedHandshakes.get() == 1 }
            assertEquals(1, server.acceptedConnections.get())
            assertEquals(0, server.failedHandshakes.get())
            assertEquals(1, server.requests.size)
            assertEquals("GET /ping HTTP/1.1", server.requests[0].requestLine)
        }
    }

    @Test
    fun negative_control_platform_trust_rejects_the_test_ca() {
        TlsLoopbackServer(identity) { OK }.use { server ->
            assertThrows(SSLHandshakeException::class.java) {
                TlsTestClient.exchange(SSLContext.getDefault(), server.port, TestPki.SERVER_NAME, GET)
            }
            awaitTrue("one failed handshake") { server.failedHandshakes.get() == 1 }
            assertEquals(0, server.completedHandshakes.get())
            assertEquals(0, server.requests.size)
        }
    }

    @Test
    fun negative_control_a_wrong_server_name_is_rejected() {
        TlsLoopbackServer(identity) { OK }.use { server ->
            val client = TlsTestClient.trusting(identity.caCertificate)
            val e = assertThrows(SSLHandshakeException::class.java) {
                TlsTestClient.exchange(client, server.port, "other.example.test", GET)
            }
            // The failure is about the name that was asked for, not about trust.
            assertTrue(messagesOf(e).toString(), messagesOf(e).any { it.contains("other.example.test") })
            awaitTrue("one failed handshake") { server.failedHandshakes.get() == 1 }
            assertEquals(0, server.requests.size)
        }
    }

    @Test
    fun negative_control_an_independent_second_ca_is_rejected() {
        TlsLoopbackServer(identity) { OK }.use { server ->
            val client = TlsTestClient.trusting(otherIdentity.caCertificate)
            assertThrows(SSLHandshakeException::class.java) {
                TlsTestClient.exchange(client, server.port, TestPki.SERVER_NAME, GET)
            }
            awaitTrue("one failed handshake") { server.failedHandshakes.get() == 1 }
            assertEquals(0, server.requests.size)
        }
    }

    @Test
    fun the_server_records_connections_handshakes_and_requests_exactly() {
        val handler = { request: RecordedTlsRequest -> if (request.requestLine.startsWith("POST /echo")) OK else null }
        TlsLoopbackServer(identity, handler).use { server ->
            val client = TlsTestClient.trusting(identity.caCertificate)
            val post = "POST /echo HTTP/1.1\r\nHost: api.example.test\r\nContent-Length: 5\r\nConnection: close\r\n\r\nhello"
            assertTrue(TlsTestClient.exchange(client, server.port, TestPki.SERVER_NAME, post).startsWith("HTTP/1.1 200"))
            // The second request is read, then the connection is closed without a reply.
            val silent = "GET /silent HTTP/1.1\r\nHost: api.example.test\r\nConnection: close\r\n\r\n"
            assertEquals("", TlsTestClient.exchange(client, server.port, TestPki.SERVER_NAME, silent))

            awaitTrue("two requests") { server.requests.size == 2 }
            assertEquals(2, server.acceptedConnections.get())
            assertEquals(2, server.completedHandshakes.get())
            assertEquals(0, server.failedHandshakes.get())
            val first = server.requests[0]
            assertEquals("POST /echo HTTP/1.1", first.requestLine)
            assertTrue(first.headers.toString(), first.headers.contains("Content-Length: 5"))
            assertEquals("hello", String(first.body, Charsets.ISO_8859_1))
            val second = server.requests[1]
            assertEquals("GET /silent HTTP/1.1", second.requestLine)
            assertEquals(0, second.body.size)
        }
    }

    @Test
    fun the_server_is_loopback_only_and_stops_accepting_after_close() {
        val server = TlsLoopbackServer(identity) { null }
        val port = server.port
        assertTrue(port > 0)
        assertTrue(server.boundAddress.isLoopbackAddress)
        assertEquals("127.0.0.1", server.boundAddress.hostAddress)
        server.close()
        assertThrows(ConnectException::class.java) {
            Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 2000) }
        }
        server.close() // closing twice is harmless
    }
}
