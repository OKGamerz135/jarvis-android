package dev.jarvis.assistant.settings

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Holds the "tour finished or skipped" flag. It starts unknown and only ever writes "done" when the person finishes or skips. */
class OnboardingViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SettingsRepository(app)
    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repo.onboardingDone.collect { _state.value = OnboardingState(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Unknown stays unknown, so the tour does not start by itself. Nothing is written.
            }
        }
    }

    /** The tour was finished or skipped; it will not start by itself again. */
    fun markDone() {
        viewModelScope.launch {
            try {
                repo.setOnboardingDone(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("JarvisOnboarding", "could not save onboarding flag: ${e.javaClass.simpleName}")
            }
        }
    }
}
