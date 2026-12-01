package dev.jarvis.assistant.net

import java.io.Closeable
import java.io.InputStream

/**
 * The transport seam (H1a-3b-3). A provider that is migrated to the guarded transport takes one
 * [Transport] as a required constructor parameter and has no default. These are interfaces only. No
 * implementation that uses the network exists in this stage and nothing calls them.
 *
 * What this file states is a contract that a later implementation must meet. In this stage the
 * contract is exercised only against a scripted test double. Real network cancellation, DNS
 * cancellation, timeout enforcement and behavior on a device are not shown by anything here.
 */
internal interface Transport {
    /** Creates a call. Nothing is sent until [TransportCall.execute]. */
    fun newCall(request: TransportRequest): TransportCall
}

/**
 * Selects the read timeout. The durations are an obligation of the later client builder, so no
 * number appears here.
 */
internal enum class ReadTimeout { MODEL_LIST, GENERATE }

/**
 * One request. The body is held in memory in full. [url] is the complete URL and is checked by the
 * guard at call time, not here. The printed form carries no header or body content.
 */
internal class TransportRequest(
    val method: String,
    val url: String,
    val headers: List<Pair<String, String>>,
    val body: ByteArray?,
    val readTimeout: ReadTimeout,
) {
    override fun toString(): String = "TransportRequest"
}

/**
 * A single call. Cancellation is available through this handle, so it can end an operation that is
 * still in progress before any response exists.
 *
 * Contract for an implementation, stated as outcomes and not as timing:
 * - [cancel] before [execute]: [execute] throws an IOException and the network is not used.
 * - [cancel] while [execute] is blocked: no response is returned and [execute] throws an
 *   IOException. How long that takes is bounded by the implementation's timeouts, which are future
 *   obligations of the implementation.
 * - [cancel] during a body read: the next or the blocked read throws an IOException.
 * - [cancel] after the body was read to its end, or after the response was closed: no effect.
 * - [cancel] may be called more than once and from any thread.
 * - A guard violation recorded before [execute] fails is thrown as [GuardViolationException]. It
 *   takes precedence over an IOException caused by a cancel or by teardown.
 * - Body reads throw IOException only.
 */
internal interface TransportCall {
    /** Blocks until the response headers are available. Throws [GuardViolationException] or IOException. */
    fun execute(): TransportResponse

    fun cancel()
}

/**
 * A response. The caller bounds how much of [body] it reads, and closes the response.
 *
 * Header access. [header] returns the last value of a repeated header and ignores case. A request
 * for "retry-after", in any case, returns exactly what [retryAfter] returns. The name under which
 * the transport may keep the server's retry value is owned by net/: it is never returned by
 * [header], and no constant for it exists outside net/. A "location" value is readable only to
 * build a refusal message. Nothing in this contract follows a redirect or issues a second request.
 *
 * The printed form carries no header value.
 */
internal interface TransportResponse : Closeable {
    val status: Int
    fun header(name: String): String?
    fun retryAfter(): String?
    val body: InputStream
}
