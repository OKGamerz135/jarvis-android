package dev.jarvis.assistant.net

import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Self-test of the scripted transport double (H1a-3b-3). It checks that the double follows the
 * contract written in Transport.kt. This is interface-level evidence only. No real transport exists,
 * so nothing here shows network cancellation, DNS cancellation, timeout enforcement or any behavior
 * on a device.
 */
class FakeTransportTest {

    private fun request() = TransportRequest("GET", "https://api.example.test/v1", emptyList(), null, ReadTimeout.MODEL_LIST)

    private fun transport(script: FakeScript) = FakeTransport { script }

    @Test
    fun last_header_value_wins_and_names_are_case_insensitive() {
        val reply = FakeScript.Reply(200, listOf("X-A" to "1", "x-a" to "2", "X-B" to "only"))
        transport(reply).newCall(request()).execute().use { r ->
            assertEquals("2", r.header("X-A"))
            assertEquals("2", r.header("x-A"))
            assertEquals("only", r.header("x-b"))
            assertNull(r.header("missing"))
            assertEquals(200, r.status)
        }
    }

    @Test
    fun retryAfter_returns_the_last_value_or_null() {
        val two = FakeScript.Reply(429, listOf("Retry-After" to "5", "retry-after" to "7"))
        transport(two).newCall(request()).execute().use { r ->
            assertEquals("7", r.retryAfter())
            // The generic accessor returns exactly what retryAfter() returns, in any case.
            assertEquals(r.retryAfter(), r.header("retry-after"))
            assertEquals(r.retryAfter(), r.header("RETRY-AFTER"))
        }
        transport(FakeScript.Reply(503)).newCall(request()).execute().use { r ->
            assertNull(r.retryAfter())
            assertNull(r.header("Retry-After"))
        }
    }

    @Test
    fun cancel_is_idempotent_and_fails_a_blocked_call() {
        val pool = Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }
        try {
            // Before execute: execute fails, no response is issued.
            val before = transport(FakeScript.Reply(200, body = "ok".toByteArray()))
            val early = before.newCall(request())
            early.cancel()
            early.cancel()
            assertThrows(IOException::class.java) { early.execute() }
            assertEquals(0, before.responsesIssued.get())

            // While execute is blocked: it fails with an IOException once the call is cancelled.
            val stalled = transport(FakeScript.StallUntilCancelled).newCall(request())
            val pending = pool.submit<Any?> { stalled.execute() }
            assertTrue("execute should block", stalled.executeBlocked.await(5, TimeUnit.SECONDS))
            assertTrue("execute must still be blocked", !pending.isDone)
            stalled.cancel()
            stalled.cancel()
            val failure = assertThrows(ExecutionException::class.java) { pending.get(5, TimeUnit.SECONDS) }
            assertTrue(failure.cause.toString(), failure.cause is IOException)

            // During a body read: the blocked read fails with an IOException.
            val reading = transport(FakeScript.Reply(200, body = "abcde".toByteArray(), stallBodyAfter = 2))
            val call = reading.newCall(request())
            val response = call.execute()
            val buf = ByteArray(8)
            assertEquals(2, response.body.read(buf, 0, buf.size))
            val blockedRead = pool.submit<Int> { response.body.read(buf, 0, buf.size) }
            assertTrue("read should block", response.bodyBlocked.await(5, TimeUnit.SECONDS))
            call.cancel()
            call.cancel()
            val readFailure = assertThrows(ExecutionException::class.java) { blockedRead.get(5, TimeUnit.SECONDS) }
            assertTrue(readFailure.cause.toString(), readFailure.cause is IOException)
            response.close()

            // After the body was read to its end: cancel has no effect.
            val done = transport(FakeScript.Reply(200, body = "ok".toByteArray()))
            val finished = done.newCall(request())
            val finishedResponse = finished.execute()
            assertEquals("ok", String(finishedResponse.body.readBytes()))
            finished.cancel()
            assertEquals(-1, finishedResponse.body.read())
            finishedResponse.close()
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun close_releases_the_body_and_later_reads_fail() {
        val t = transport(FakeScript.Reply(200, body = "abc".toByteArray()))
        val call = t.newCall(request())
        val response = call.execute()
        response.close()
        response.close() // closing twice is harmless
        assertThrows(IOException::class.java) { response.body.read() }
        call.cancel() // after close: no effect, no exception
        assertThrows(IOException::class.java) { response.body.read(ByteArray(2), 0, 2) }

        // A recorded violation is a GuardViolationException, not an IOException, and it takes
        // precedence over a cancel that came first.
        val violating = transport(FakeScript.Violation(GuardReason.NETWORK_CHANGED)).newCall(request())
        violating.cancel()
        val violation = assertThrows(GuardViolationException::class.java) { violating.execute() }
        assertEquals(GuardReason.NETWORK_CHANGED, violation.reason)
        assertFalse("a violation must not be an IOException", IOException::class.java.isInstance(violation))
        assertEquals("NETWORK_CHANGED", violation.message)
    }
}
