package dev.jarvis.assistant.settings

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
    private val startedAt = SystemClock.elapsedRealtime()

    private val _state = MutableStateFlow(AppearanceState())
    val state: StateFlow<AppearanceState> = _state.asStateFlow()

    init {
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

    private companion object {
        const val TAG = "JarvisAppearance"
    }
}
