package dev.jarvis.assistant.chat.drafts

// Pure Kotlin on purpose (no android.* imports): everything in this package is unit-tested without a device.

/** The composer's own limit. A draft is never longer than this. */
const val MAX_DRAFT_CHARS = 8000

/** Written into a draft's record just before its message is saved, so a later launch can prove whether it was sent. */
data class SendIntent(val messageId: String, val conversationId: String, val atMillis: Long)

/**
 * One draft, as it is stored. Only [text] is encrypted. [originalConversationId] is set once and never changed;
 * [lastConversationId] follows the draft as it is edited. Both may be absent (a draft needs no saved conversation).
 */
data class DraftRecord(
    val id: String,
    val originalConversationId: String?,
    val lastConversationId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val revision: Long,
    val text: String,
    val sendIntent: SendIntent? = null,
)

/** What the store found for one draft id. An unreadable draft is kept, never deleted by the store on its own. */
sealed interface StoredDraft {
    val id: String

    data class Readable(val record: DraftRecord) : StoredDraft {
        override val id: String get() = record.id
    }

    /** The file exists but its text can't be read. [temporary] means the key is only unavailable right now. */
    data class Unreadable(override val id: String, val temporary: Boolean) : StoredDraft
}

enum class DropReason {
    /** The draft was removed; a late write may not bring it back (I7). */
    REMOVED,

    /** The stored record already has a newer revision (I7). */
    STALE,
}

sealed interface WriteResult {
    /** A completed write: the file is flushed and has replaced the old one. This is the persistence boundary. */
    data object Written : WriteResult

    /** [storedRevision] is the revision already on disk when the write was dropped as stale. */
    data class Dropped(val reason: DropReason, val storedRevision: Long? = null) : WriteResult

    /** Nothing reached the disk. The cause is never shown to the user and never contains draft text. */
    data class Failed(val cause: Throwable) : WriteResult
}

/** Android-free store of drafts: one record, one file, per draft id. */
interface DraftStore {
    /** Never throws (except cancellation). Writes older than the stored revision, or for a removed id, are dropped. */
    fun write(record: DraftRecord): WriteResult

    /** Null when there is no file for [id]. */
    fun read(id: String): StoredDraft?

    /**
     * Every draft on disk, except ones marked for removal ([pendingRemovals]). An empty list means the store is really
     * empty (no folder yet, or no files). Throws [java.io.IOException] if the folder exists but cannot be listed: that is
     * a failure, never "no drafts".
     */
    fun list(): List<StoredDraft>

    /** Ids whose automatic removal failed earlier and was marked on disk. Throws [java.io.IOException] like [list]. */
    fun pendingRemovals(): List<String>

    /**
     * Automatic removal (cleared box, verified send, saved message) of exactly [id]. The id is remembered at once, so a
     * late write can't bring it back, and it stays remembered if the file can't be deleted. If the delete fails, a small
     * marker is written (best effort) so that [list] no longer offers the record after a restart and [pendingRemovals]
     * names it; the file is then deleted by a later call. Throws [java.io.IOException] if the file is still there.
     */
    fun removeForGood(id: String)

    /**
     * Removes the one record [id] (nothing else is ever touched) and remembers the id so a late write can't bring it
     * back. Safe to repeat. Throws [java.io.IOException] if the file could not be removed; the id is then not remembered.
     */
    fun remove(id: String)
}

/** Looks a conversation up to check whether a message exists. Null means missing or unreadable. */
fun interface ConversationLookup {
    fun load(id: String): dev.jarvis.assistant.chat.Conversation?
}
