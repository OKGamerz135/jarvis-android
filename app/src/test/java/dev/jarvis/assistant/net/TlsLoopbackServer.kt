package dev.jarvis.assistant.net

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory

/** One request as the server read it: request line, header lines, and the body bytes. */
internal class RecordedTlsRequest(val requestLine: String, val headers: List<String>, val body: ByteArray)

/**
 * A minimal HTTPS server on 127.0.0.1 for the tier R harness (H1a-3b-2). It serves one request per
 * connection and then closes it, and counts what it sees: accepted connections, completed and failed
 * TLS handshakes, and requests. It is deliberately small: no streaming, no chunked bodies, no keep-alive.
 * Later stages extend it only when a test needs more.
 *
 * [reply] returns the full response bytes for a request, or null to close without replying.
 * JDK TLS only. It shows nothing about Android or Conscrypt.
 */
internal class TlsLoopbackServer(
    identity: TestPkiIdentity,
    private val reply: (RecordedTlsRequest) -> ByteArray?,
) : AutoCloseable {
    val requests = CopyOnWriteArrayList<RecordedTlsRequest>()
    val acceptedConnections = AtomicInteger()
    val completedHandshakes = AtomicInteger()
    val failedHandshakes = AtomicInteger()

    private val server: SSLServerSocket
    private val open = CopyOnWriteArrayList<Socket>()
    private val pool = Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }

    val port: Int get() = server.localPort
    val boundAddress: InetAddress get() = server.inetAddress

    init {
        val secret = UUID.randomUUID().toString().toCharArray()
        val store = KeyStore.getInstance("PKCS12")
        store.load(null, null)
        store.setKeyEntry("server", identity.serverKey, secret, identity.serverChain.toTypedArray())
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keyManagers.init(store, secret)
        val context = SSLContext.getInstance("TLS")
        context.init(keyManagers.keyManagers, null, null)
        server = context.serverSocketFactory.createServerSocket(0, 50, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        secret.fill('\u0000')
        pool.execute { acceptLoop() }
    }

    private fun acceptLoop() {
        while (!server.isClosed) {
            val socket = try {
                server.accept() as SSLSocket
            } catch (e: IOException) {
                break
            }
            acceptedConnections.incrementAndGet()
            open.add(socket)
            try {
                pool.execute { serve(socket) }
            } catch (e: RejectedExecutionException) {
                closeQuietly(socket)
                break
            }
        }
    }

    private fun serve(socket: SSLSocket) {
        try {
            socket.soTimeout = 10_000
            try {
                socket.startHandshake()
                completedHandshakes.incrementAndGet()
            } catch (e: IOException) {
                failedHandshakes.incrementAndGet()
                return
            }
            val input = socket.inputStream.buffered()
            val requestLine = readLine(input) ?: return
            val headers = ArrayList<String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                headers.add(line)
            }
            val length = headers.firstOrNull { it.startsWith("content-length:", ignoreCase = true) }
                ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
            val body = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(body, read, length - read)
                if (n < 0) break
                read += n
            }
            val request = RecordedTlsRequest(requestLine, headers, body.copyOf(read))
            requests.add(request)
            val response = reply(request)
            if (response != null) {
                socket.outputStream.write(response)
                socket.outputStream.flush()
            }
        } catch (e: IOException) {
            // The peer went away or the server is closing.
        } finally {
            closeQuietly(socket)
            open.remove(socket)
        }
    }

    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (line.isEmpty()) null else line.toString()
            if (b == '\n'.code) return line.toString()
            if (b != '\r'.code) line.append(b.toChar())
        }
    }

    private fun closeQuietly(socket: Socket) {
        try {
            socket.close()
        } catch (e: IOException) {
            // Already closed.
        }
    }

    override fun close() {
        try {
            server.close()
        } catch (e: IOException) {
            // Already closed.
        }
        for (socket in open) closeQuietly(socket)
        pool.shutdownNow()
    }
}

/** Client side of the self-test, on plain JDK TLS. */
internal object TlsTestClient {
    /** A context that trusts only [ca]. */
    fun trusting(ca: X509Certificate): SSLContext {
        val trust = KeyStore.getInstance(KeyStore.getDefaultType())
        trust.load(null, null)
        trust.setCertificateEntry("test-ca", ca)
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(trust)
        val context = SSLContext.getInstance("TLS")
        context.init(null, factory.trustManagers, null)
        return context
    }

    /**
     * Connects to 127.0.0.1:[port] while naming [serverName] explicitly as the peer. The TCP address is
     * built with that name, the TLS layer is created with that host name, the SNI name is set, and HTTPS
     * endpoint identification is switched on before the handshake starts. Nothing relies on the peer host
     * of an IP-connected socket. Returns the response text; a failed handshake throws.
     */
    fun exchange(context: SSLContext, port: Int, serverName: String, request: String): String {
        val address = InetAddress.getByAddress(serverName, byteArrayOf(127, 0, 0, 1))
        val plain = Socket()
        val ssl: SSLSocket
        try {
            plain.connect(InetSocketAddress(address, port), 5000)
            ssl = context.socketFactory.createSocket(plain, serverName, port, true) as SSLSocket
        } catch (e: IOException) {
            plain.close()
            throw e
        }
        ssl.use {
            ssl.soTimeout = 5000
            val params = ssl.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            params.serverNames = listOf(SNIHostName(serverName))
            ssl.sslParameters = params
            check(ssl.sslParameters.endpointIdentificationAlgorithm == "HTTPS") { "endpoint identification is not enabled" }
            ssl.startHandshake()
            ssl.outputStream.write(request.toByteArray(Charsets.ISO_8859_1))
            ssl.outputStream.flush()
            return String(ssl.inputStream.readBytes(), Charsets.ISO_8859_1)
        }
    }
}
