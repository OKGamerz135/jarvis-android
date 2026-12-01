package dev.jarvis.assistant.net

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** What a [FakeTransport] does for one call. */
internal sealed class FakeScript {
    /**
     * Returns a response. If [stallBodyAfter] is zero or more, a read past that many body bytes
     * blocks until the call is cancelled or the response is closed.
     */
    class Reply(
        val status: Int,
        val headers: List<Pair<String, String>> = emptyList(),
        val body: ByteArray = ByteArray(0),
        val stallBodyAfter: Int = -1,
    ) : FakeScript()

    /** [FakeTransportCall.execute] blocks until the call is cancelled. */
    object StallUntilCancelled : FakeScript()

    /** [FakeTransportCall.execute] throws a [GuardViolationException] for [reason]. */
    class Violation(val reason: GuardReason) : FakeScript()
}

/**
 * A scripted transport for tests (H1a-3b-3). It uses no network and holds no state outside the
 * object. It shows that a fake follows the contract written in Transport.kt. It shows nothing about
 * a real transport: no network, DNS or timeout behavior, and nothing about a device.
 */
internal class FakeTransport(private val script: (TransportRequest) -> FakeScript) : Transport {
    val requests = CopyOnWriteArrayList<TransportRequest>()
    val responsesIssued = AtomicInteger()

    override fun newCall(request: TransportRequest): FakeTransportCall {
        requests.add(request)
        return FakeTransportCall(this, script(request))
    }
}

internal class FakeTransportCall(private val owner: FakeTransport, private val script: FakeScript) : TransportCall {
    private val cancelled = AtomicBoolean(false)
    private val cancelSignal = CountDownLatch(1)

    /** Counted down when [execute] is about to block in [FakeScript.StallUntilCancelled]. */
    val executeBlocked = CountDownLatch(1)

    override fun execute(): FakeTransportResponse {
        return when (script) {
            // A recorded violation takes precedence over a cancel.
            is FakeScript.Violation -> throw GuardViolationException(script.reason)
            is FakeScript.StallUntilCancelled -> {
                if (!cancelled.get()) {
                    executeBlocked.countDown()
                    cancelSignal.await()
                }
                throw IOException("canceled")
            }
            is FakeScript.Reply -> {
                if (cancelled.get()) throw IOException("canceled")
                val r = FakeTransportResponse(script, cancelled, cancelSignal)
                owner.responsesIssued.incrementAndGet()
                r
            }
        }
    }

    override fun cancel() {
        cancelled.set(true)
        cancelSignal.countDown()
    }
}

internal class FakeTransportResponse(
    private val reply: FakeScript.Reply,
    private val cancelled: AtomicBoolean,
    private val cancelSignal: CountDownLatch,
) : TransportResponse {
    private val closed = AtomicBoolean(false)
    private val closeSignal = CountDownLatch(1)

    /** Counted down when a body read is about to block because of [FakeScript.Reply.stallBodyAfter]. */
    val bodyBlocked = CountDownLatch(1)

    override val status: Int get() = reply.status

    override fun header(name: String): String? =
        if (name.equals("retry-after", ignoreCase = true)) retryAfter() else lastValue(name)

    override fun retryAfter(): String? = lastValue("retry-after")

    private fun lastValue(name: String): String? =
        reply.headers.lastOrNull { it.first.equals(name, ignoreCase = true) }?.second

    override val body: InputStream = object : InputStream() {
        private val data = ByteArrayInputStream(reply.body)
        private var delivered = 0
        private var ended = false

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closed.get()) throw IOException("closed")
            if (ended) return -1
            if (cancelled.get()) throw IOException("canceled")
            if (reply.stallBodyAfter in 0..delivered) {
                bodyBlocked.countDown()
                waitForCancelOrClose()
                throw IOException(if (closed.get()) "closed" else "canceled")
            }
            val limit = if (reply.stallBodyAfter >= 0) minOf(len, reply.stallBodyAfter - delivered) else len
            val n = data.read(b, off, limit)
            if (n < 0) {
                ended = true
                return -1
            }
            delivered += n
            return n
        }

        private fun waitForCancelOrClose() {
            while (!cancelled.get() && !closed.get()) {
                cancelSignal.await(20, java.util.concurrent.TimeUnit.MILLISECONDS)
                closeSignal.await(20, java.util.concurrent.TimeUnit.MILLISECONDS)
            }
        }
    }

    override fun close() {
        closed.set(true)
        closeSignal.countDown()
    }
}
