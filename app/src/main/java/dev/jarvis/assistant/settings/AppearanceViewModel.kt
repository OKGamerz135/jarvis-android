package dev.jarvis.assistant.settings

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.assistant.ui.theme.ThemePresets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Holds the appearance preference for the activity. The first read is asynchronous and never blocks the main thread. The
 * state starts as the System fallback and only a user tap on the Appearance card ever writes a new value.
 */
class AppearanceViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepository(app)
    private val themeRepo = AppearanceThemeRepository(app)
    private val startedAt = SystemClock.elapsedRealtime()

    private val _state = MutableStateFlow(AppearanceState())
    val state: StateFlow<AppearanceState> = _state.asStateFlow()

    private val _themeState = MutableStateFlow(ThemeState())

    /** The saved theme choice. Read independently of the mode, so a problem with one never blocks the other. */
    val themeState: StateFlow<ThemeState> = _themeState.asStateFlow()

    init {
        viewModelScope.launch {
            var firstTheme = true
            try {
                themeRepo.stored.collect { loaded ->
                    if (firstTheme) {
                        firstTheme = false
                        Log.i(TAG, "theme preference first read after ${SystemClock.elapsedRealtime() - startedAt} ms")
                    }
                    _themeState.value = loaded
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // JARVIS and no custom themes stay in effect; nothing is written.
                _themeState.value = ThemeState(status = AppearanceLoadStatus.Failed)
            }
        }
        viewModelScope.launch {
            var first = true
            try {
                repo.settings.map { it.appearance }.collect { mode ->
                    if (first) {
                        first = false
                        // Measured on the device so the hold limit can be tuned. Contains no user data.
                        Log.i(TAG, "appearance preference first read after ${SystemClock.elapsedRealtime() - startedAt} ms")
                    }
                    _state.value = AppearanceState(mode, AppearanceLoadStatus.Loaded)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep showing whatever mode we have (System if nothing was read). Nothing is written.
                _state.value = _state.value.copy(status = AppearanceLoadStatus.Failed)
            }
        }
    }

    /** Saves a mode the user picked. Ignored until the saved value has really been read, so a fallback can't be mistaken for it. */
    fun setMode(mode: AppearanceMode) {
        if (_state.value.status != AppearanceLoadStatus.Loaded) return
        viewModelScope.launch {
            try {
                repo.setAppearance(mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not save appearance: ${e.javaClass.simpleName}")
            }
        }
    }

    /** Saves a built-in theme the person picked. Ignored until the saved theme has really been read, like [setMode]. */
    fun selectPreset(id: String) {
        if (_themeState.value.status != AppearanceLoadStatus.Loaded) return
        if (id !in ThemePresets.ids) return
        viewModelScope.launch {
            try {
                themeRepo.setActive(ThemeRef.Preset(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not save theme: ${e.javaClass.simpleName}")
            }
        }
    }

    private companion object {
        const val TAG = "JarvisAppearance"
    }
}
