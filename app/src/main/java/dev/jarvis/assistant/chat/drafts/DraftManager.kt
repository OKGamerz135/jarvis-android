package dev.jarvis.assistant.chat.drafts

import dev.jarvis.assistant.chat.PENDING_ID
import dev.jarvis.assistant.chat.SendAttempt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

// Pure Kotlin on purpose. This class never touches memory, diagnostics or any provider: draft text goes only to the
// [DraftStore] and to the screen. The only way text leaves the app is the chat runner's one send function (O8, O11).

enum class DraftStatus { READY, UNSAVED, SAVE_FAILED, CANNOT_VERIFY, UNREADABLE, UNREADABLE_LATER }

/** One row of the draft list. A draft bound to the live composer is never listed (part 4). */
data class DraftItem(
    val id: String,
    /** The first line, truncated. Empty for an unreadable draft. */
    val preview: String,
    val savedAtMillis: Long,
    val originalConversationId: String?,
    val status: DraftStatus,
) {
    /**
     * Paste and restore need a readable draft (I5) whose send is not in doubt. An unreadable draft offers Discard only.
     * A draft whose send could not be checked offers "check again", an explicit paste-anyway, and Discard.
     */
    val canBind: Boolean
        get() = status != DraftStatus.UNREADABLE && status != DraftStatus.UNREADABLE_LATER && status != DraftStatus.CANNOT_VERIFY

    /** The user may paste an unverified draft only by choosing to, after being told it may already have been sent. */
    val canPasteAnyway: Boolean get() = status == DraftStatus.CANNOT_VERIFY
}

/** What the composer shows. The text belongs to [conversationId]; for any other conversation the box is empty. */
data class ComposerView(val conversationId: String?, val text: String, val draftId: String?)

enum class SaveNotice { RETRYING, FAILED, SAVED }

enum class SendNotice { COULDNT_RECORD, SENT, NOT_SENT_KEPT }

enum class InfoNotice { SENT_DRAFT_CLEARED }

data class DraftsState(
    val composer: ComposerView = ComposerView(null, "", null),
    val items: List<DraftItem> = emptyList(),
    val saveNotice: SaveNotice? = null,
    val sendNotice: SendNotice? = null,
    val infoNotice: InfoNotice? = null,
    /** True once the store has been read at launch. */
    val loaded: Boolean = false,
    /** The store could not be read. This is NOT "no drafts": existing drafts may be on disk. Retry reads it again. */
    val loadFailed: Boolean = false,
)

enum class Refusal { NOT_FOUND, UNREADABLE, UNREADABLE_LATER, SENDING, NOT_VERIFIED, SEND_UNCERTAIN, NOT_PARKED, REMOVED, NO_CONVERSATION }

sealed interface BindCheck {
    data object Ok : BindCheck
    data class Refused(val reason: Refusal) : BindCheck
}

enum class DiscardResult { DISCARDED, NOT_FOUND, REFUSED, FAILED }

/**
 * Owns the composer text and every draft, keyed by conversation id. Created and held by the ViewModel (not the screen),
 * so the text survives rotation and moving between screens. Ownership lives in memory only (PD-1 4C): at any moment the
 * composer is bound to at most one draft, a draft is bound to at most one composer, and text is never copied into
 * another record. After process death every draft is simply parked on disk.
 *
 * Timings and retry delays are constructor values because PD-1 marks them as unmeasured targets, not promises.
 */
class DraftManager(
    private val store: DraftStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val conversations: ConversationLookup,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val pauseMs: Long = 1_000,
    private val maxUnsavedMs: Long = 5_000,
    private val retryDelaysMs: List<Long> = listOf(1_000, 2_000, 4_000, 8_000),
    private val noticeMs: Long = 2_000,
) {
    internal enum class Phase { BOUND, PARKED, SENDING }
    internal enum class Failure { NONE, RETRYING, FAILED }

    internal class Mem(
        val id: String,
        var original: String?,
        var last: String?,
        var createdAt: Long,
        var text: String,
        var revision: Long,
        /** The highest revision a completed write has covered; -1 if none has completed. */
        var persisted: Long,
        var updatedAt: Long,
        var intent: SendIntent?,
        var phase: Phase,
    ) {
        var unreadable = false
        var unreadableLater = false
        var cannotVerify = false

        /** False while an intent read from disk still waits for the launch check (I9). */
        var verified = true
        var removed = false
        var failure = Failure.NONE
        var timer: Job? = null
        var clearTimer: Job? = null
        var writing = false
        var writer: Job? = null
        var wantWrite = false
        var firstUnsavedAt: Long? = null

        fun record() = DraftRecord(id, original, last, createdAt, updatedAt, revision, text, intent)
    }

    private val lock = Any()
    private val drafts = LinkedHashMap<String, Mem>()
    private var composerConv: String? = null
    private var composerText = ""
    private var boundId: String? = null
    private var loaded = false
    private var loadFailed = false
    private var loading = false
    /** Ids removed in this session. A store listing that was read before the removal must not bring them back. */
    private val gone = HashSet<String>()
    /** Ids whose automatic removal did not finish. Retried on Retry, flush and the next launch (marked on disk). */
    private val pendingRemoval = LinkedHashSet<String>()
    private val removingNow = HashSet<String>()
    private var saveNotice: SaveNotice? = null
    private var sendNotice: SendNotice? = null
    private var infoNotice: InfoNotice? = null
    private var noticeJob: Job? = null
    /** Background jobs (writers and removals) that must be awaited even after their draft left [drafts]. */
    private val removals = ArrayList<Job>()

    private val _state = MutableStateFlow(DraftsState())
    val state: StateFlow<DraftsState> = _state

    // ------------------------------------------------------------------ launch

    /** Reads the store, then checks every record that carries a send intent. Call once. Nothing is sent or bound. */
    fun start() { load() }

    /**
     * Reads the store again after a failed load. Safe to repeat: a draft already known in memory is never replaced,
     * a draft removed in this session never returns, and nothing on disk is deleted or rewritten here.
     */
    fun retryLoad() {
        val again = synchronized(lock) { loadFailed && !loading }
        if (again) load()
    }

    private fun load() {
        synchronized(lock) {
            if (loading) return
            loading = true
        }
        scope.launch(io) {
            val found: List<StoredDraft>?
            val marked: List<String>
            try {
                found = store.list()
                marked = store.pendingRemovals()
            } catch (e: Exception) {
                synchronized(lock) {
                    loading = false
                    loadFailed = true // never published as an empty list
                    publish()
                }
                return@launch
            }
            val toCheck = ArrayList<Mem>()
            synchronized(lock) {
                for (s in found) {
                    if (drafts.containsKey(s.id) || s.id in gone) continue
                    when (s) {
                        is StoredDraft.Readable -> {
                            val r = s.record
                            val m = Mem(r.id, r.originalConversationId, r.lastConversationId, r.createdAt, r.text, r.revision, r.revision, r.updatedAt, r.sendIntent, Phase.PARKED)
                            if (r.sendIntent != null) { m.verified = false; toCheck += m }
                            drafts[m.id] = m
                        }
                        is StoredDraft.Unreadable -> {
                            val m = Mem(s.id, null, null, 0, "", 0, 0, 0, null, Phase.PARKED)
                            m.unreadable = true
                            m.unreadableLater = s.temporary
                            drafts[m.id] = m
                        }
                    }
                }
                for (id in marked) { gone += id; pendingRemoval += id }
                loaded = true
                loadFailed = false
                loading = false
                publish()
            }
            retryRemovals()
            for (m in toCheck) verifyIntent(m)
        }
    }

    /** PD-1 4A: the record is "sent" only if the target conversation loads and holds a message with the intent's id. */
    private fun verifyIntent(m: Mem) {
        val intent = m.intent ?: return
        val conv = try { conversations.load(intent.conversationId) } catch (e: Exception) { null }
        synchronized(lock) {
            if (m.removed || drafts[m.id] !== m) return
            if (m.intent?.messageId != intent.messageId) return // the user already chose to continue with this text
            when {
                // Could not check: stay uncertain. Never treated as "not sent" (no guessing).
                conv == null -> { m.cannotVerify = true; m.verified = true }
                conv.messages.any { it.id == intent.messageId } -> {
                    infoNotice = InfoNotice.SENT_DRAFT_CLEARED
                    removeAutomatically(m)
                }
                // The conversation loaded and has no such message: not sent, recoverable as normal.
                else -> { m.cannotVerify = false; m.verified = true }
            }
            publish()
        }
    }

    /** Checks again every draft whose send could not be checked. Nothing is sent, bound or removed unless the check proves it. */
    fun retryVerification() {
        val ms = synchronized(lock) { drafts.values.filter { it.cannotVerify && it.intent != null && !it.removed }.toList() }
        if (ms.isEmpty()) return
        scope.launch(io) { for (m in ms) verifyIntent(m) }
    }

    /**
     * Reads again every draft that could only not be read for now (the Keystore may be back). A draft that was
     * permanently unreadable stays that way. Nothing is ever deleted here.
     */
    fun retryUnreadable() {
        scope.launch(io) {
            val ids = synchronized(lock) { drafts.values.filter { it.unreadable && it.unreadableLater }.map { it.id } }
            for (id in ids) {
                val stored = try { store.read(id) } catch (e: Exception) { null }
                var check: Mem? = null
                synchronized(lock) {
                    val m = drafts[id] ?: return@synchronized
                    when (stored) {
                        is StoredDraft.Readable -> {
                            val r = stored.record
                            m.unreadable = false
                            m.unreadableLater = false
                            m.original = r.originalConversationId
                            m.last = r.lastConversationId
                            m.createdAt = r.createdAt
                            m.text = r.text
                            m.revision = r.revision
                            m.persisted = r.revision
                            m.updatedAt = r.updatedAt
                            m.intent = r.sendIntent
                            if (r.sendIntent != null) { m.verified = false; check = m }
                        }
                        is StoredDraft.Unreadable -> m.unreadableLater = stored.temporary
                        null -> Unit
                    }
                    publish()
                }
                check?.let { verifyIntent(it) }
            }
        }
    }

    // ------------------------------------------------------------------ the composer

    /** The conversation shown by the chat changed. The box's draft is parked; the box is empty for the new one. */
    fun onConversationChanged(conversationId: String) {
        synchronized(lock) {
            if (conversationId == PENDING_ID) return
            if (composerConv == null || composerConv == PENDING_ID) {
                composerConv = conversationId
            } else if (composerConv != conversationId) {
                switchTo(conversationId)
            }
            publish()
        }
    }

    /**
     * The user edited the box of [conversationId]. Edits are ignored before a real conversation is shown. An edit for a
     * conversation other than the one the composer belongs to parks the old box first: text never follows a switch.
     */
    fun edit(conversationId: String, raw: String) {
        synchronized(lock) {
            if (conversationId == PENDING_ID) return
            if (composerConv != conversationId) {
                if (composerConv == null || composerConv == PENDING_ID) composerConv = conversationId else switchTo(conversationId)
            }
            val text = raw.take(MAX_DRAFT_CHARS)
            if (text != composerText) {
                composerText = text
                val bound = boundId?.let { drafts[it] }
                if (text.isBlank()) {
                    // Clearing by hand: the record goes after the normal pause. Typing again before then removes nothing.
                    if (bound != null) scheduleClear(bound)
                } else {
                    val d = bound ?: createDraft(conversationId) // I6: a new id only when the box is empty and unbound
                    d.clearTimer?.cancel()
                    d.clearTimer = null
                    d.text = text
                    d.revision++
                    d.updatedAt = clock()
                    d.last = conversationId
                    d.intent = null // an edit starts a new attempt; the earlier intent no longer describes this text
                    scheduleWrite(d)
                }
            }
            publish()
        }
    }

    private fun createDraft(conversationId: String): Mem {
        val d = Mem(newId(), conversationId, conversationId, clock(), "", 0, -1, clock(), null, Phase.BOUND)
        drafts[d.id] = d
        boundId = d.id
        return d
    }

    private fun switchTo(conversationId: String) {
        parkBound()
        composerConv = conversationId
        composerText = ""
        boundId = null
    }

    /** I4: parked in memory at once with its newest text, and written in the background. Navigation never waits. */
    private fun parkBound() {
        val d = boundId?.let { drafts[it] }
        boundId = null
        if (d != null) {
            d.clearTimer?.cancel()
            d.clearTimer = null
            if (composerText.isBlank()) {
                removeAutomatically(d) // the user had emptied the box
            } else {
                d.phase = Phase.PARKED
                d.timer?.cancel()
                d.timer = null
                requestWrite(d)
            }
        }
        composerText = ""
    }

    private fun scheduleClear(d: Mem) {
        d.clearTimer?.cancel()
        d.clearTimer = scope.launch {
            delay(pauseMs)
            synchronized(lock) {
                d.clearTimer = null
                if (boundId == d.id && composerText.isBlank()) {
                    boundId = null
                    removeAutomatically(d)
                    publish()
                }
            }
        }
    }

    // ------------------------------------------------------------------ autosave and retries

    private fun scheduleWrite(d: Mem) {
        val now = clock()
        val first = d.firstUnsavedAt ?: now.also { d.firstUnsavedAt = it }
        val wait = minOf(pauseMs, maxOf(0L, first + maxUnsavedMs - now))
        d.timer?.cancel()
        d.timer = scope.launch {
            delay(wait)
            synchronized(lock) {
                d.timer = null
                requestWrite(d)
            }
        }
    }

    /** One writer per draft. Callers hold [lock]. */
    private fun requestWrite(d: Mem) {
        if (d.removed || d.unreadable) return
        if (d.writing) { d.wantWrite = true; return }
        d.writing = true
        d.writer = scope.launch(io) {
            try {
                writeLoop(d)
            } finally {
                synchronized(lock) {
                    d.writing = false
                    d.writer = null
                    if (d.wantWrite) {
                        d.wantWrite = false
                        requestWrite(d)
                    }
                }
            }
        }
        d.writer?.let { removals += it }
        removals.removeAll { !it.isActive }
    }

    /** Every pass writes the newest text, never the snapshot that failed (I7). Bounded rounds with growing delays. */
    private suspend fun writeLoop(d: Mem) {
        var failures = 0
        while (true) {
            val snap = synchronized(lock) {
                if (d.removed || d.unreadable || d.revision <= d.persisted) null else d.record()
            } ?: return
            var wait = 0L
            val result = store.write(snap) // outside the manager's lock; the store serialises writers itself
            synchronized(lock) {
                when (result) {
                    is WriteResult.Written -> {
                        d.persisted = maxOf(d.persisted, snap.revision)
                        if (d.revision <= d.persisted) d.firstUnsavedAt = null
                        val wasFailing = d.failure != Failure.NONE
                        failures = 0
                        d.failure = Failure.NONE
                        updateSaveNotice(savedNow = wasFailing)
                    }
                    is WriteResult.Dropped -> {
                        if (result.reason == DropReason.REMOVED) {
                            d.removed = true
                            return
                        }
                        // The disk holds a newer revision than this snapshot. The newest text in memory still wins:
                        // the revision counter continues above the stored one and the loop writes it.
                        d.revision = maxOf(d.revision, result.storedRevision ?: d.revision) + 1
                        d.updatedAt = clock()
                    }
                    is WriteResult.Failed -> {
                        failures++
                        if (failures > retryDelaysMs.size) {
                            d.failure = Failure.FAILED // this round is over; retries pause until Retry, active or stop
                            updateSaveNotice()
                            publish()
                            return
                        }
                        d.failure = Failure.RETRYING
                        wait = retryDelaysMs[failures - 1]
                        updateSaveNotice()
                    }
                }
                publish()
            }
            if (wait > 0) delay(wait)
        }
    }

    private fun updateSaveNotice(savedNow: Boolean = false) {
        val live = drafts.values.filter { !it.removed }
        saveNotice = when {
            live.any { it.failure == Failure.FAILED } -> SaveNotice.FAILED
            live.any { it.failure == Failure.RETRYING } -> SaveNotice.RETRYING
            savedNow -> SaveNotice.SAVED.also { clearNoticeLater { if (saveNotice == SaveNotice.SAVED) saveNotice = null } }
            saveNotice == SaveNotice.SAVED -> SaveNotice.SAVED
            else -> null
        }
    }

    private fun clearNoticeLater(clear: () -> Unit) {
        noticeJob?.cancel()
        noticeJob = scope.launch {
            delay(noticeMs)
            synchronized(lock) { clear(); publish() }
        }
    }

    /** The stop callback, the app becoming active, a send, Retry: write the newest text of every unsaved draft now. */
    fun flush() {
        synchronized(lock) {
            for (d in drafts.values.toList()) {
                if (d.removed || d.unreadable) continue
                if (d.revision > d.persisted) {
                    d.timer?.cancel()
                    d.timer = null
                    requestWrite(d)
                }
            }
        }
        retryRemovals()
    }

    /** The Retry button on the failure notice. Starts a new round for every draft that is not saved. */
    fun retryNow() { flush() }

    /** Waits for every write and removal that is running right now. For tests and for shutdown paths that may wait. */
    suspend fun awaitWrites() {
        val jobs = synchronized(lock) { removals.filter { it.isActive } }
        jobs.joinAll()
    }

    // ------------------------------------------------------------------ removal (I8)

    /**
     * Clear by hand, a verified send, or a saved message: removes exactly this record. If the file can't be deleted the
     * id is kept as pending (and marked on disk), the removal is repeated a bounded number of times now and again on
     * Retry, flush and the next launch. The draft is already out of the list and the box.
     */
    private fun removeAutomatically(d: Mem) {
        d.removed = true
        d.timer?.cancel()
        d.clearTimer?.cancel()
        d.timer = null
        d.clearTimer = null
        drafts.remove(d.id)
        gone += d.id
        if (boundId == d.id) boundId = null
        updateSaveNotice()
        publish() // the screen state is current before the file goes, so nothing can observe the file gone first
        launchRemoval(d.id)
    }

    private fun launchRemoval(id: String) {
        synchronized(lock) {
            pendingRemoval += id
            if (!removingNow.add(id)) return // already running for this id
            removals += scope.launch(io) {
                try {
                    var attempt = 0
                    while (true) {
                        try {
                            store.removeForGood(id)
                            synchronized(lock) { pendingRemoval -= id }
                            return@launch
                        } catch (e: java.io.IOException) {
                            if (attempt >= retryDelaysMs.size) return@launch // stays in pendingRemoval; retried later
                            delay(retryDelaysMs[attempt++])
                        }
                    }
                } finally {
                    synchronized(lock) { removingNow -= id }
                }
            }
            removals.removeAll { !it.isActive }
        }
    }

    /** Starts the removal again for every record whose earlier removal did not finish and is not running now. */
    private fun retryRemovals() {
        val ids = synchronized(lock) { pendingRemoval.filter { it !in removingNow } }
        for (id in ids) launchRemoval(id)
    }

    /** The user chose Discard on this draft's row. Removes only this record; the conversation is untouched. */
    suspend fun discard(id: String): DiscardResult {
        val d = synchronized(lock) {
            val m = drafts[id] ?: return DiscardResult.NOT_FOUND
            if (m.phase != Phase.PARKED || m.removed) return DiscardResult.REFUSED
            m.removed = true // late writes by this manager stop here; the store also remembers the id once removed
            m.timer?.cancel()
            m.timer = null
            m
        }
        try {
            withContext(io) { store.remove(id) }
        } catch (e: java.io.IOException) {
            synchronized(lock) {
                d.removed = false
                if (d.revision > d.persisted) requestWrite(d) // the writer stopped while it was marked removed
                publish()
            }
            return DiscardResult.FAILED
        }
        synchronized(lock) {
            drafts.remove(id)
            gone += id
            updateSaveNotice()
            publish()
        }
        return DiscardResult.DISCARDED
    }

    // ------------------------------------------------------------------ paste and restore (binding, never copying)

    /**
     * I5: a draft is bound only after its record has been read successfully, or, if its newest text has not reached a
     * completed write, from its current in-memory copy. Does not change anything unless the record turns out unreadable.
     */
    suspend fun verifyBindable(id: String, acknowledgeUnverified: Boolean = false): BindCheck {
        val readFromDisk = synchronized(lock) {
            val d = drafts[id] ?: return BindCheck.Refused(Refusal.NOT_FOUND)
            refusal(d, acknowledgeUnverified)?.let { return BindCheck.Refused(it) }
            d.persisted >= d.revision
        }
        if (!readFromDisk) return BindCheck.Ok
        val stored = withContext(io) { store.read(id) }
        synchronized(lock) {
            val d = drafts[id] ?: return BindCheck.Refused(Refusal.NOT_FOUND)
            refusal(d, acknowledgeUnverified)?.let { return BindCheck.Refused(it) }
            return when (stored) {
                is StoredDraft.Readable -> BindCheck.Ok
                is StoredDraft.Unreadable -> {
                    d.unreadable = true
                    d.unreadableLater = stored.temporary
                    publish()
                    BindCheck.Refused(if (stored.temporary) Refusal.UNREADABLE_LATER else Refusal.UNREADABLE)
                }
                null -> BindCheck.Refused(Refusal.NOT_FOUND)
            }
        }
    }

    private fun refusal(d: Mem, acknowledgeUnverified: Boolean = false): Refusal? = when {
        d.removed -> Refusal.REMOVED
        d.unreadable -> if (d.unreadableLater) Refusal.UNREADABLE_LATER else Refusal.UNREADABLE
        d.phase == Phase.SENDING -> Refusal.SENDING // I9
        !d.verified -> Refusal.NOT_VERIFIED // I9
        d.cannotVerify && !acknowledgeUnverified -> Refusal.SEND_UNCERTAIN // I9: never silently treated as "not sent"
        d.phase != Phase.PARKED -> Refusal.NOT_PARKED // I2
        else -> null
    }

    /**
     * Binds the parked draft [id] to the box of [conversationId]. Any text already in the box is parked first, so
     * nothing is overwritten or merged (O13). Nothing is copied: the same record becomes the composer's. Not sent.
     */
    fun bind(id: String, conversationId: String, acknowledgeUnverified: Boolean = false): BindCheck {
        synchronized(lock) {
            if (conversationId == PENDING_ID) return BindCheck.Refused(Refusal.NO_CONVERSATION)
            val d = drafts[id] ?: return BindCheck.Refused(Refusal.NOT_FOUND)
            refusal(d, acknowledgeUnverified)?.let { return BindCheck.Refused(it) }
            parkBound()
            if (d.cannotVerify) {
                // The user was told this may already have been sent and chose to continue: the old intent no longer
                // describes this text, so it is dropped (persisted by the write below). Still nothing is sent.
                d.cannotVerify = false
                d.intent = null
                d.revision++
                d.updatedAt = clock()
                requestWrite(d)
            }
            d.phase = Phase.BOUND
            boundId = d.id
            composerConv = conversationId
            composerText = d.text
            publish()
            return BindCheck.Ok
        }
    }

    // ------------------------------------------------------------------ sending (PD-1 4A)

    /**
     * Called once the screen has decided to send the box. Marks the box's draft as being sent and empties the box, as
     * today. Returns null if there is nothing to send. If the runner then refuses, call [Handle.abort].
     */
    fun beginSend(conversationId: String): Handle? {
        synchronized(lock) {
            val d = boundId?.let { drafts[it] } ?: return null
            if (composerConv != conversationId || composerText.isBlank()) return null
            d.clearTimer?.cancel()
            d.clearTimer = null
            d.phase = Phase.SENDING
            boundId = null
            composerText = ""
            sendNotice = null
            publish()
            return Handle(d, newId(), conversationId)
        }
    }

    inner class Handle internal constructor(
        private val d: Mem,
        override val messageId: String,
        private val conversationId: String,
    ) : SendAttempt {
        /** The send was refused (a reply is generating). The text goes back into the box; no intent was written. */
        fun abort() {
            synchronized(lock) {
                if (d.removed || d.phase != Phase.SENDING) return
                d.phase = Phase.PARKED
                if (composerConv == conversationId && boundId == null && composerText.isBlank()) {
                    d.phase = Phase.BOUND
                    boundId = d.id
                    composerText = d.text
                } else {
                    requestWrite(d)
                }
                publish()
            }
        }

        /** Writes the send intent with the newest text. Failure never blocks the send: it only shows a notice. */
        override suspend fun beforeSave() {
            val snap = synchronized(lock) {
                if (d.removed) return
                d.intent = SendIntent(messageId, conversationId, clock())
                d.revision++
                d.updatedAt = clock()
                d.timer?.cancel()
                d.timer = null
                d.record()
            }
            val result = withContext(io) { store.write(snap) }
            synchronized(lock) {
                if (result is WriteResult.Written) {
                    d.persisted = maxOf(d.persisted, snap.revision)
                } else {
                    sendNotice = SendNotice.COULDNT_RECORD
                }
                publish()
            }
        }

        /** The message is saved: the record is removed without needing the intent (same session). */
        override suspend fun saved() {
            synchronized(lock) {
                sendNotice = SendNotice.SENT
                clearNoticeLater { if (sendNotice == SendNotice.SENT) sendNotice = null }
                if (!d.removed) removeAutomatically(d)
                publish()
            }
        }

        /** The message could not be saved: the draft returns to the list with its text, and the user is told. */
        override suspend fun notSaved() {
            synchronized(lock) {
                if (d.removed) return
                d.phase = Phase.PARKED
                d.intent = null
                d.revision++
                d.updatedAt = clock()
                sendNotice = SendNotice.NOT_SENT_KEPT
                requestWrite(d)
                publish()
            }
        }
    }

    // ------------------------------------------------------------------ notices

    fun dismissSendNotice() { synchronized(lock) { sendNotice = null; publish() } }

    fun dismissInfoNotice() { synchronized(lock) { infoNotice = null; publish() } }

    // ------------------------------------------------------------------ state

    private fun publish() {
        val items = drafts.values
            .filter { !it.removed && it.verified && it.phase == Phase.PARKED }
            .sortedByDescending { it.updatedAt }
            .map { d ->
                DraftItem(
                    id = d.id,
                    preview = preview(d.text),
                    savedAtMillis = d.updatedAt,
                    originalConversationId = d.original,
                    status = when {
                        d.unreadable -> if (d.unreadableLater) DraftStatus.UNREADABLE_LATER else DraftStatus.UNREADABLE
                        d.cannotVerify -> DraftStatus.CANNOT_VERIFY
                        d.failure == Failure.FAILED -> DraftStatus.SAVE_FAILED
                        d.persisted < d.revision -> DraftStatus.UNSAVED
                        else -> DraftStatus.READY
                    },
                )
            }
        _state.value = DraftsState(
            composer = ComposerView(composerConv, composerText, boundId),
            items = items,
            saveNotice = saveNotice,
            sendNotice = sendNotice,
            infoNotice = infoNotice,
            loaded = loaded,
            loadFailed = loadFailed,
        )
    }

    private fun preview(text: String): String {
        val line = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: return ""
        return if (line.length <= PREVIEW_CHARS) line else line.take(PREVIEW_CHARS).trimEnd() + "…"
    }

    private companion object {
        const val PREVIEW_CHARS = 80
    }
}
