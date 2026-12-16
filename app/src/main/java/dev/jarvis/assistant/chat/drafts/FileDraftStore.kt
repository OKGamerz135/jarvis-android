package dev.jarvis.assistant.chat.drafts

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * One file per draft id in [dir] (never the chats folder). The ids and times are plain fields; only the text is
 * encrypted, with the draft id as authenticated data. Writes go to a temporary file in the same folder, are flushed, and
 * then replace the old file atomically, so a crash leaves the old or the new complete version, never a partial one.
 * One lock serialises every write and removal, which is what makes "a late write can't recreate a removed draft" true.
 */
class FileDraftStore(private val dir: File, private val crypto: DraftCrypto) : DraftStore {
    private val lock = Any()

    /** Ids removed during this process. A write for one of them is dropped. Ids are never reused (I6), so it only grows. */
    private val removed = HashSet<String>()

    private fun safeName(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { "x" }
    private fun fileFor(id: String) = File(dir, safeName(id) + SUFFIX)

    override fun write(record: DraftRecord): WriteResult = synchronized(lock) {
        if (record.id in removed) return WriteResult.Dropped(DropReason.REMOVED)
        val target = fileFor(record.id)
        val stored = if (target.exists()) peekRevision(target) else null
        if (stored != null && record.revision < stored) return WriteResult.Dropped(DropReason.STALE, stored)
        try {
            // Encrypt first: if this fails nothing has been touched, and no plain text is ever written anywhere.
            val packed = crypto.encrypt(record.text.toByteArray(Charsets.UTF_8), record.id.toByteArray(Charsets.UTF_8))
            val bytes = encode(record, packed)
            dir.mkdirs()
            val tmp = File(dir, target.name + TMP)
            dir.listFiles { f -> f.name.endsWith(SUFFIX + TMP) }?.forEach { it.delete() } // only this folder's leftovers
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            try {
                try {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                } catch (e: AtomicMoveNotSupportedException) {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (e: IOException) {
                tmp.delete()
                throw e
            }
            WriteResult.Written
        } catch (e: Exception) {
            WriteResult.Failed(e)
        }
    }

    override fun read(id: String): StoredDraft? = synchronized(lock) {
        val f = fileFor(id)
        if (!f.exists()) null else readFile(f)
    }

    override fun list(): List<StoredDraft> = synchronized(lock) {
        val files = listDir { it.name.endsWith(SUFFIX) }
        val marked = markedStems()
        files.filter { stem(it) !in marked }.sortedBy { it.name }.map { readFile(it) }
    }

    override fun pendingRemovals(): List<String> = synchronized(lock) { markedStems().sorted() }

    /** No folder yet is an empty store. A folder that exists but can't be listed is an error, not an empty store. */
    private fun listDir(filter: (File) -> Boolean): List<File> {
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> filter(f) }?.toList() ?: throw IOException("the drafts folder could not be listed")
    }

    private fun markedStems(): Set<String> = listDir { it.name.endsWith(GONE) }.map { it.name.removeSuffix(GONE) }.toSet()

    private fun goneFor(id: String) = File(dir, safeName(id) + GONE)

    /** Test seam only: how a file is deleted. */
    internal var deleteFile: (java.nio.file.Path) -> Unit = { Files.deleteIfExists(it) }

    override fun removeForGood(id: String) {
        synchronized(lock) {
            removed.add(id) // stays, even if the delete below fails: a late write must never bring the record back
            try {
                deleteFile(fileFor(id).toPath())
                deleteFile(File(dir, fileFor(id).name + TMP).toPath())
            } catch (e: IOException) {
                try {
                    dir.mkdirs()
                    FileOutputStream(goneFor(id)).use { it.fd.sync() }
                } catch (marker: IOException) {
                    // best effort: the in-memory retry still runs; see the report for what this does not cover
                }
                throw e
            }
            try { Files.deleteIfExists(goneFor(id).toPath()) } catch (e: IOException) { /* a stale marker only hides a file that no longer exists */ }
        }
    }

    override fun remove(id: String) {
        synchronized(lock) {
            removed.add(id)
            try {
                Files.deleteIfExists(fileFor(id).toPath())
                Files.deleteIfExists(File(dir, fileFor(id).name + TMP).toPath())
            } catch (e: IOException) {
                removed.remove(id) // the file is still there, so it is not "removed"
                throw e
            }
        }
    }

    private fun stem(f: File) = f.name.removeSuffix(SUFFIX)

    private fun readFile(f: File): StoredDraft {
        val name = stem(f)
        val parsed = try {
            decode(f.readBytes())
        } catch (e: IOException) {
            return StoredDraft.Unreadable(name, temporary = true) // the disk may just be busy; kept and shown
        } ?: return StoredDraft.Unreadable(name, temporary = false) // corrupt or a newer format: kept, never deleted here
        if (safeName(parsed.header.id) != name) return StoredDraft.Unreadable(name, temporary = false)
        return try {
            val plain = crypto.decrypt(parsed.packed, parsed.header.id.toByteArray(Charsets.UTF_8))
            StoredDraft.Readable(parsed.header.copy(text = String(plain, Charsets.UTF_8)))
        } catch (e: DraftKeyUnavailableException) {
            StoredDraft.Unreadable(name, temporary = true)
        } catch (e: Exception) {
            StoredDraft.Unreadable(name, temporary = false)
        }
    }

    private fun peekRevision(f: File): Long? = try { decode(f.readBytes())?.header?.revision } catch (e: IOException) { null }

    private class Parsed(val header: DraftRecord, val packed: ByteArray)

    private fun encode(r: DraftRecord, packed: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { o ->
            o.writeInt(MAGIC)
            o.writeInt(VERSION)
            o.writeUTF(r.id)
            writeOpt(o, r.originalConversationId)
            writeOpt(o, r.lastConversationId)
            o.writeLong(r.createdAt)
            o.writeLong(r.updatedAt)
            o.writeLong(r.revision)
            val intent = r.sendIntent
            o.writeBoolean(intent != null)
            if (intent != null) {
                o.writeUTF(intent.messageId)
                o.writeUTF(intent.conversationId)
                o.writeLong(intent.atMillis)
            }
            o.writeInt(packed.size)
            o.write(packed)
        }
        return bytes.toByteArray()
    }

    /** Null for anything that is not a complete record of this format version. The text field is left empty here. */
    private fun decode(bytes: ByteArray): Parsed? = try {
        DataInputStream(ByteArrayInputStream(bytes)).use { i ->
            if (i.readInt() != MAGIC || i.readInt() != VERSION) return null
            val id = i.readUTF()
            val original = readOpt(i)
            val last = readOpt(i)
            val created = i.readLong()
            val updated = i.readLong()
            val revision = i.readLong()
            val intent = if (i.readBoolean()) SendIntent(i.readUTF(), i.readUTF(), i.readLong()) else null
            val n = i.readInt()
            if (n < 0 || n > MAX_PACKED) return null
            val packed = ByteArray(n)
            i.readFully(packed)
            if (i.read() != -1) return null
            Parsed(DraftRecord(id, original, last, created, updated, revision, "", intent), packed)
        }
    } catch (e: IOException) {
        null
    }

    private fun writeOpt(o: DataOutputStream, s: String?) {
        o.writeBoolean(s != null)
        if (s != null) o.writeUTF(s)
    }

    private fun readOpt(i: DataInputStream): String? = if (i.readBoolean()) i.readUTF() else null

    companion object {
        const val SUFFIX = ".draft"
        private const val TMP = ".tmp"
        private const val GONE = ".draft.gone"
        private const val MAGIC = 0x4A445246 // "JDRF"
        private const val VERSION = 1
        private const val MAX_PACKED = 4 * 1024 * 1024
    }
}
