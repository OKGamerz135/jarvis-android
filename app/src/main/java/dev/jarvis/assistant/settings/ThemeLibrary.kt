package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.AuditReport
import dev.jarvis.assistant.ui.theme.ContrastAudit

/** What a person asked to do with their custom themes. */
sealed interface ThemeOp {
    /** Saves a new theme. [draft]'s id is ignored: a fresh one is assigned. */
    data class Create(val draft: ThemeSpec) : ThemeOp

    /** Saves changes to an existing custom theme, found by [updated]'s id. */
    data class Update(val updated: ThemeSpec) : ThemeOp

    /** Copies a preset or a custom theme. The copy gets a fresh id and a free "copy" name. */
    data class Duplicate(val source: ThemeSpec) : ThemeOp

    data class Rename(val id: String, val newName: String) : ThemeOp

    data class Delete(val id: String) : ThemeOp
}

/** Why an operation was not carried out. Nothing is changed in any of these cases. */
sealed interface ThemeRefusal {
    data class Name(val problem: NameProblem) : ThemeRefusal
    data object LimitReached : ThemeRefusal
    data object NotFound : ThemeRefusal

    /** A text combination is below 4.5:1. [report] says which. The theme is not saved. */
    data class Unreadable(val report: AuditReport) : ThemeRefusal

    /** The stored themes were written by a newer version of the app and must not be overwritten. */
    data object FutureVersion : ThemeRefusal

    /** An id that is not allowed. */
    data object InvalidId : ThemeRefusal
}

sealed interface ThemeOpResult {
    /**
     * [raw] is the complete new stored text to write, and [themes] what it contains. [affected] is the created, updated, renamed
     * or copied theme (null for a delete). [droppedEntries] counts stored entries that were unreadable and are not in [raw].
     * [removedId] is set by a delete so the caller can move the active theme back to the default when it pointed at it.
     */
    data class Saved(
        val raw: String,
        val themes: List<ThemeSpec>,
        val affected: ThemeSpec?,
        val droppedEntries: Int,
        val removedId: String? = null,
    ) : ThemeOpResult

    data class Refused(val reason: ThemeRefusal) : ThemeOpResult
}

/**
 * Create, update, duplicate, rename and delete for the custom themes, as pure functions of the stored text. The storage
 * repository (D-5c) only has to call [apply] inside one `edit {}` block, so a read-modify-write is a single atomic step and all
 * the rules live here where the JVM can test them.
 *
 * Rules: at most [MAX_THEMES] themes; names follow [ThemeNames]; creating or updating a theme whose text combinations fail the
 * audit is refused. Duplicate and rename do not re-audit, because they do not change colours. Themes written by a newer app
 * version are never overwritten. Stored text that is not valid is replaced only when the person saves something, and
 * unreadable single entries are dropped at that moment (reading alone never writes).
 */
object ThemeLibrary {
    const val MAX_THEMES = 12

    /** [newId] supplies a fresh id for creates and copies (the repository passes a random UUID). */
    fun apply(raw: String?, op: ThemeOp, newId: () -> String): ThemeOpResult {
        val state = ThemeCodec.decode(raw)
        if (state.status == LibraryStatus.FutureVersion) return refuse(ThemeRefusal.FutureVersion)
        val themes = state.themes

        return when (op) {
            is ThemeOp.Create -> {
                if (themes.size >= MAX_THEMES) return refuse(ThemeRefusal.LimitReached)
                val name = when (val c = ThemeNames.check(op.draft.name, keys(themes))) {
                    is NameCheck.Ok -> c.name
                    is NameCheck.Bad -> return refuse(ThemeRefusal.Name(c.problem))
                }
                val id = newId()
                if (!ThemeRef.isValidId(id) || themes.any { it.id == id }) return refuse(ThemeRefusal.InvalidId)
                val spec = op.draft.opaque().copy(id = id, name = name)
                val report = ContrastAudit.audit(spec)
                if (!report.canSave) return refuse(ThemeRefusal.Unreadable(report))
                saved(themes + spec, spec, state.droppedEntries)
            }

            is ThemeOp.Update -> {
                val index = themes.indexOfFirst { it.id == op.updated.id }
                if (index < 0) return refuse(ThemeRefusal.NotFound)
                val name = when (val c = ThemeNames.check(op.updated.name, keys(themes, except = op.updated.id))) {
                    is NameCheck.Ok -> c.name
                    is NameCheck.Bad -> return refuse(ThemeRefusal.Name(c.problem))
                }
                val spec = op.updated.opaque().copy(name = name)
                val report = ContrastAudit.audit(spec)
                if (!report.canSave) return refuse(ThemeRefusal.Unreadable(report))
                saved(themes.toMutableList().also { it[index] = spec }, spec, state.droppedEntries)
            }

            is ThemeOp.Duplicate -> {
                if (themes.size >= MAX_THEMES) return refuse(ThemeRefusal.LimitReached)
                val id = newId()
                if (!ThemeRef.isValidId(id) || themes.any { it.id == id }) return refuse(ThemeRefusal.InvalidId)
                val spec = op.source.opaque().copy(id = id, name = ThemeNames.copyName(op.source.name, keys(themes)))
                saved(themes + spec, spec, state.droppedEntries)
            }

            is ThemeOp.Rename -> {
                val index = themes.indexOfFirst { it.id == op.id }
                if (index < 0) return refuse(ThemeRefusal.NotFound)
                val name = when (val c = ThemeNames.check(op.newName, keys(themes, except = op.id))) {
                    is NameCheck.Ok -> c.name
                    is NameCheck.Bad -> return refuse(ThemeRefusal.Name(c.problem))
                }
                val spec = themes[index].copy(name = name)
                saved(themes.toMutableList().also { it[index] = spec }, spec, state.droppedEntries)
            }

            is ThemeOp.Delete -> {
                if (themes.none { it.id == op.id }) return refuse(ThemeRefusal.NotFound)
                val rest = themes.filter { it.id != op.id }
                ThemeOpResult.Saved(ThemeCodec.encode(rest), rest, null, state.droppedEntries, removedId = op.id)
            }
        }
    }

    private fun keys(themes: List<ThemeSpec>, except: String? = null): Set<String> =
        themes.filter { it.id != except }.map { ThemeNames.key(it.name) }.toSet()

    private fun refuse(r: ThemeRefusal) = ThemeOpResult.Refused(r)

    private fun saved(themes: List<ThemeSpec>, affected: ThemeSpec, dropped: Int) =
        ThemeOpResult.Saved(ThemeCodec.encode(themes), themes, affected, dropped)
}
