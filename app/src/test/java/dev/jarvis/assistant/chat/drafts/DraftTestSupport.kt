package dev.jarvis.assistant.chat.drafts

import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * A reversible stand-in for the Keystore cipher. It is NOT cryptography: it only has to make the stored text differ from
 * the plain text, bind it to the associated data (the draft id), and fail on demand. What it does not verify: real
 * AES-GCM, a real Keystore, key invalidation, or any Android behaviour.
 */
class FakeCrypto : DraftCrypto {
    @Volatile var encryptFails: Throwable? = null
    @Volatile var decryptFails: Throwable? = null
    val encryptAads = CopyOnWriteArrayList<String>()
    val decryptAads = CopyOnWriteArrayList<String>()

    private fun tag(aad: ByteArray): Byte = (aad.fold(7) { a, b -> a * 31 + b }).toByte()

    override fun encrypt(plain: ByteArray, aad: ByteArray): ByteArray {
        encryptFails?.let { throw it }
        encryptAads += String(aad)
        return byteArrayOf(tag(aad)) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }

    override fun decrypt(packed: ByteArray, aad: ByteArray): ByteArray {
        decryptFails?.let { throw it }
        decryptAads += String(aad)
        if (packed.isEmpty() || packed[0] != tag(aad)) throw DraftUnreadableException("does not match this record")
        return packed.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

/**
 * Wraps a store to inject failures and to hold a write at a chosen point. [writeAttempts] counts every write call,
 * including failed ones; [written] holds the records that reached the wrapped store, in order.
 */
class ControlledStore(val inner: DraftStore) : DraftStore {
    @Volatile var failWrites = false
    @Volatile var failRemoves = false
    @Volatile var gate: Gate? = null
    val writeAttempts = AtomicInteger(0)
    val written = CopyOnWriteArrayList<DraftRecord>()
    val results = CopyOnWriteArrayList<WriteResult>()

    /** Holds the next write that reaches it before it touches the wrapped store, until [release]. */
    class Gate {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val consumed = AtomicBoolean(false)
    }

    override fun write(record: DraftRecord): WriteResult {
        writeAttempts.incrementAndGet()
        gate?.let { g ->
            if (g.consumed.compareAndSet(false, true)) {
                g.entered.countDown()
                check(g.release.await(10, TimeUnit.SECONDS)) { "test never released the write" }
            }
        }
        if (failWrites) return WriteResult.Failed(IOException("injected")).also { results += it }
        val r = inner.write(record)
        if (r is WriteResult.Written) written += record
        results += r
        return r
    }

    @Volatile var failList: Throwable? = null
    /** When set, [list] returns this (a listing that was read earlier) instead of the wrapped store's. */
    @Volatile var listOverride: List<StoredDraft>? = null
    @Volatile var failRemoveForGood = 0 // number of upcoming removeForGood calls that fail
    val removeForGoodAttempts = AtomicInteger(0)

    override fun read(id: String) = inner.read(id)
    override fun list(): List<StoredDraft> {
        failList?.let { throw it }
        return listOverride ?: inner.list()
    }
    override fun pendingRemovals(): List<String> {
        failList?.let { throw it }
        return inner.pendingRemovals()
    }
    override fun remove(id: String) {
        if (failRemoves) throw IOException("injected")
        inner.remove(id)
    }
    override fun removeForGood(id: String) {
        removeForGoodAttempts.incrementAndGet()
        if (failRemoves || failRemoveForGood > 0) {
            if (failRemoveForGood > 0) failRemoveForGood--
            throw IOException("injected")
        }
        inner.removeForGood(id)
    }
}

fun File.draftFiles(): List<File> = (listFiles { f -> f.name.endsWith(FileDraftStore.SUFFIX) } ?: emptyArray()).sortedBy { it.name }

/** Polls until [cond] holds; fails with [what] after the timeout. Used instead of sleeping a fixed time. */
fun await(what: String, timeoutMs: Long = 5_000, cond: () -> Boolean) {
    val end = System.nanoTime() + timeoutMs * 1_000_000
    while (!cond()) {
        if (System.nanoTime() > end) throw AssertionError("timed out waiting for: $what")
        Thread.sleep(2)
    }
}
