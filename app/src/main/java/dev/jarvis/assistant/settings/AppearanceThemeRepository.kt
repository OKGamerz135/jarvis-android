package dev.jarvis.assistant.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

/** The theme store: its own DataStore file, so it can never interfere with the provider settings in `jarvis_settings`. */
private val Context.themeStore by preferencesDataStore(name = "jarvis_appearance")

/**
 * Saved theme choice (D-5c). The appearance MODE stays where it was (see [SettingsRepository.setAppearance]); this file holds
 * only the active theme and, from D-5f on, the custom themes. Reading never writes, and a read error yields "JARVIS, no custom
 * themes" instead of an exception for I/O problems.
 */
class AppearanceThemeRepository(context: Context) {
    private val store = context.applicationContext.themeStore

    /** The active theme and custom themes. Emits again whenever either changes. */
    val stored: Flow<ThemeState> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { ThemeStateFactory.fromStored(it[ACTIVE], it[THEMES]) }

    /** Saves the theme the person picked. A single-key write: the custom themes are never touched. */
    suspend fun setActive(ref: ThemeRef) {
        store.edit { it[ACTIVE] = ThemeRef.format(ref) }
    }

    /**
     * Runs one library change (duplicate, rename, delete) as a single atomic read-modify-write. Nothing is written when the change
     * is refused. Deleting the theme in use also clears the active choice, so JARVIS is shown again instead of a missing theme.
     */
    suspend fun apply(op: ThemeOp, newId: () -> String = { UUID.randomUUID().toString() }): ThemeOpResult {
        var result: ThemeOpResult = ThemeOpResult.Refused(ThemeRefusal.NotFound)
        store.edit { prefs ->
            val r = ThemeLibrary.apply(prefs[THEMES], op, newId)
            result = r
            if (r is ThemeOpResult.Saved) {
                prefs[THEMES] = r.raw
                val removed = r.removedId
                if (removed != null && StudioModel.activeAfterDelete(prefs[ACTIVE], removed) == null) prefs.remove(ACTIVE)
            }
        }
        return result
    }

    private companion object {
        val ACTIVE = stringPreferencesKey(ThemeCodec.KEY_ACTIVE)
        val THEMES = stringPreferencesKey(ThemeCodec.KEY_THEMES)
    }
}
