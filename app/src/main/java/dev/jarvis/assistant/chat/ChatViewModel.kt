package dev.jarvis.assistant.chat

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.jarvis.assistant.ai.ProviderAdapters
import dev.jarvis.assistant.ai.Providers
import dev.jarvis.assistant.chat.drafts.AndroidDraftCrypto
import dev.jarvis.assistant.chat.drafts.ConversationLookup
import dev.jarvis.assistant.chat.drafts.DiscardResult
import dev.jarvis.assistant.chat.drafts.DraftCoordinator
import dev.jarvis.assistant.chat.drafts.DraftManager
import dev.jarvis.assistant.chat.drafts.DraftsState
import dev.jarvis.assistant.chat.drafts.FileDraftStore
import dev.jarvis.assistant.diag.DiagnosticsLog
import dev.jarvis.assistant.memory.Memories
import dev.jarvis.assistant.providers.ProviderId
import dev.jarvis.assistant.providers.ProviderRegistry
import dev.jarvis.assistant.providers.providerRegistry
import dev.jarvis.assistant.providers.QuotaLedgers
import dev.jarvis.assistant.settings.AndroidKeyBook
import dev.jarvis.assistant.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Thin Android wrapper: wires the real settings, keys, quota ledger and network to [ChatRunner].
 *
 * It also carries the active conversation id through activity recreation and process death while the task is retained
 * (T-01). Only that one id is saved: never credentials, and never composer or draft text.
 *
 * It also owns the composer and the drafts (DM-01 S1), so they outlive the screen. Drafts are stored encrypted in their own
 * folder, apart from the chats.
 */
class ChatViewModel(app: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(app) {
    /**
     * Read exactly once. The saved value is a one-entry Bundle written by the provider below; a missing or unusable
     * value is a cold launch.
     */
    private val restoredId: String? =
        (savedStateHandle.get<Any>(ACTIVE_CONVERSATION_KEY) as? Bundle)?.getString(ACTIVE_CONVERSATION_KEY)
    private val startupMode: StartupMode = StartupDecision.decide(restoredId)

    private val storage = FileChatStorage(File(app.filesDir, "chats"))
    private val ledger = QuotaLedgers.get(app)
    private val settingsRepo = SettingsRepository(app)
    private val registry = app.providerRegistry()
    private val keyBook = AndroidKeyBook.create(app, registry)
    private val adapters = ProviderAdapters(registry, Providers::forProvider, Providers::diagnosticsFor)
    private val hooks = AndroidMemoryHooks(settingsRepo, Memories.get(app))
    private val source = SettingsProviderSource(
        registry = registry,
        settings = { settingsRepo.settings.first() },
        readKey = { id -> withContext(Dispatchers.IO) { keyBook.read(id) } },
        hasKey = keyBook::has,
        llmFor = adapters::llmFor,
        ledger = ledger,
        savePreferred = { p -> settingsRepo.update { it.copy(provider = p) } },
    )
    private val runner = ChatRunner(
        storage = storage,
        engine = ChatEngine(storage, memory = hooks),
        scope = viewModelScope,
        io = Dispatchers.IO,
        source = source,
        ledger = ledger,
        network = AndroidNetworkWatcher(app),
        trace = DiagnosticsTraceSink(DiagnosticsLog, { DiagnosticsLog.entries.value }),
        memoryObserver = hooks,
        startup = startupMode,
    )

    private val drafts = DraftCoordinator(
        runner = runner,
        manager = DraftManager(
            store = FileDraftStore(File(app.filesDir, "drafts"), AndroidDraftCrypto()),
            scope = viewModelScope,
            io = Dispatchers.IO,
            conversations = ConversationLookup { storage.load(it) },
        ),
        scope = viewModelScope,
    )

    init {
        drafts.start()
    }

    init {
        // Pull at save time: nothing is mirrored or cached. Android asks, and the id is read from the runner's
        // current state at that moment. Before loading finishes this returns the restored id (or nothing on a cold
        // launch), never the placeholder.
        savedStateHandle.setSavedStateProvider(ACTIVE_CONVERSATION_KEY) {
            val id = ActiveIdSnapshot.idToSave(runner.state.value, restoredId)
            Bundle().apply { if (id != null) putString(ACTIVE_CONVERSATION_KEY, id) }
        }
    }

    val state: StateFlow<ChatUiState> = runner.state

    /** Sends what is in the message box. The text comes from the box's own draft, not from the screen. */
    fun send(): SendResult = drafts.send()
    fun retry(): SendResult = runner.retry()
    fun stop() = runner.stop()
    fun newChat() = runner.newChat()
    fun open(id: String) = runner.open(id)
    fun delete(id: String) = runner.delete(id)
    fun dismissProblem() = runner.dismissProblem()
    fun dismissRejection() = runner.dismissRejection()
    fun cancelFailover() = runner.cancelFailover()
    fun setVisible(visible: Boolean) = runner.setVisible(visible)
    fun armSimulation() = runner.armSimulation()
    fun choosePreferred(provider: ProviderId) = runner.choosePreferred(provider)

    /** The name to show for a provider id. Display only. */
    fun labelOf(id: ProviderId): String = source.labelOf(id)
    /**
     * True when at least one provider is enabled and has a usable key saved. Read-only: it reads the same provider snapshot
     * the chat already uses and changes nothing. The chat uses it only to decide whether to show the setup prompt.
     */
    suspend fun hasUsableProvider(): Boolean =
        try { source.snapshot().candidates.any { it.enabled && it.hasKey } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { true } // unknown: don't nag

    /** The profanity slider level (0 to 4), read-only. The message box uses it only to choose its hint text. */
    val profanityLevel: Flow<Int> = settingsRepo.settings.map { it.profanity }

    /** Replaces the newest assistant answer with a fresh one. Only the newest is ever replaced. */
    fun regenerateLast() { runner.regenerateLast() }
    /** Edit the newest user message: it and its answer are replaced by [text] and a new answer is requested. */
    fun editLast(text: String) { runner.editLast(text) }
    fun acceptRecovery() = runner.acceptRecovery()
    fun declineRecovery() = runner.declineRecovery()
    fun checkRecovery() = runner.checkRecovery()

    // ------------------------------------------------------------------ drafts (DM-01 S1)

    val draftState: StateFlow<DraftsState> = drafts.state

    /** The user edited the message box that belongs to [conversationId]. */
    fun onComposerInput(conversationId: String, text: String) = drafts.onInput(conversationId, text)

    /** [onDone] gets null on success, or the sentence to show when nothing was changed. */
    fun pasteDraft(id: String, acknowledgeUnverified: Boolean = false, onDone: (String?) -> Unit) =
        drafts.pasteAsync(id, acknowledgeUnverified, onDone)

    fun restoreDraft(id: String, onDone: (String?) -> Unit) = drafts.restoreAsync(id, onDone)

    fun discardDraft(id: String, onDone: (DiscardResult) -> Unit) = drafts.discardAsync(id, onDone)

    /** The screen stopped or the user left Home: write every unsaved draft now. */
    fun flushDrafts() = drafts.flush()

    /** The app became active again, or Retry was tapped: start a new save round and read drafts that were unreadable for now. */
    fun retryDrafts() = drafts.retry()
    fun dismissSendNotice() = drafts.dismissSendNotice()
    fun dismissDraftInfo() = drafts.dismissInfoNotice()
}
