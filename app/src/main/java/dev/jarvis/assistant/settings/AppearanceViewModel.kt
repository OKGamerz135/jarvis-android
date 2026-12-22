package dev.jarvis.assistant.settings

import android.app.Application
import android.os.SystemClock
import android.util.Log
import dev.jarvis.assistant.R
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.assistant.ui.theme.ThemePresets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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

    private val _orbColor = MutableStateFlow(OrbColorState())

    /** The orb colour the person chose (null = follow the theme). Read on its own, so a problem here never blocks the rest. */
    val orbColor: StateFlow<OrbColorState> = _orbColor.asStateFlow()

    private val _orbVisible = MutableStateFlow(OrbVisibleState())

    /** Whether the orb is shown (T-17). Shown until the saved value says otherwise; read on its own like the colour. */
    val orbVisible: StateFlow<OrbVisibleState> = _orbVisible.asStateFlow()

    private val _orbLook = MutableStateFlow(OrbLookState())

    /** The orb darkness and glow levels (null = automatic). Read on its own, like the colour. */
    val orbLook: StateFlow<OrbLookState> = _orbLook.asStateFlow()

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
            try {
                repo.orbVisible.collect { _orbVisible.value = OrbVisibleState(it, loaded = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The orb stays shown; nothing is written.
                _orbVisible.value = OrbVisibleState(OrbVisibility.DEFAULT, loaded = false)
            }
        }
        viewModelScope.launch {
            try {
                combine(repo.orbDarkness, repo.orbGlow) { d, g -> OrbLookLevels(d, g) }
                    .collect { _orbLook.value = OrbLookState(it, loaded = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The automatic look stays in effect; nothing is written.
                _orbLook.value = OrbLookState(OrbLookLevels(), loaded = false)
            }
        }
        viewModelScope.launch {
            try {
                repo.orbColor.collect { _orbColor.value = OrbColorState(it, loaded = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The theme colour stays in effect; nothing is written.
                _orbColor.value = OrbColorState(null, loaded = false)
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

    /** Saves the orb colour from the wheel (null = back to the theme colour). Ignored until the saved value has really been read. */
    fun setOrbColor(argb: Int?) {
        if (!_orbColor.value.loaded) return
        launchWrite("could not save orb colour") { repo.setOrbColor(argb) }
    }

    /** Saves the orb darkness level, or clears it (null = automatic). Ignored until the saved values have been read. */
    fun setOrbDarkness(level: Int?) {
        if (!_orbLook.value.loaded) return
        launchWrite("could not save orb darkness") { repo.setOrbDarkness(level) }
    }

    /** Saves the orb glow level, or clears it (null = automatic). Ignored until the saved values have been read. */
    fun setOrbGlow(level: Int?) {
        if (!_orbLook.value.loaded) return
        launchWrite("could not save orb glow") { repo.setOrbGlow(level) }
    }

    /** Saves "show the orb" (T-17). Ignored until the saved value has really been read. */
    fun setOrbVisible(visible: Boolean) {
        if (!_orbVisible.value.loaded) return
        launchWrite("could not save orb visibility") { repo.setOrbVisible(visible) }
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

    private val _notice = MutableStateFlow<String?>(null)

    /** A one-line result of the last Studio action (done or refused). Cleared by [dismissNotice]. */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun dismissNotice() { _notice.value = null }

    private fun themesReady() = _themeState.value.status == AppearanceLoadStatus.Loaded

    private fun jarvisBackground() = ColorPair(
        getApplication<Application>().getColor(R.color.jarvis_background_dark),
        getApplication<Application>().getColor(R.color.jarvis_background_light),
    )

    /** Uses a built-in or saved custom theme. A reference that no longer exists is ignored. */
    fun useTheme(ref: ThemeRef) {
        if (!themesReady()) return
        val ok = when (ref) {
            is ThemeRef.Preset -> ref.id in ThemePresets.ids
            is ThemeRef.Custom -> _themeState.value.themes.any { it.id == ref.id }
        }
        if (!ok) return
        launchWrite("could not save theme") { themeRepo.setActive(ref) }
    }

    /** Makes an editable custom copy of a built-in or custom theme. The copy is not applied. */
    fun duplicate(ref: ThemeRef) {
        if (!themesReady()) return
        val source = when (ref) {
            is ThemeRef.Preset -> ThemePresets.specFor(ref.id, jarvisBackground())
            is ThemeRef.Custom -> _themeState.value.themes.firstOrNull { it.id == ref.id }
        } ?: return
        change(ThemeOp.Duplicate(source))
    }

    /**
     * Saves an edited custom theme (D-5g) through the library, which refuses unreadable text and bad names. [onSaved] runs only
     * after the change was really stored, so the editor stays open (with the reason shown) when it was refused.
     */
    fun saveTheme(spec: ThemeSpec, useAfter: Boolean, onSaved: () -> Unit) {
        if (!themesReady()) return
        viewModelScope.launch {
            try {
                val op = ThemeOp.Update(spec)
                when (val r = themeRepo.apply(op)) {
                    is ThemeOpResult.Saved -> {
                        if (useAfter) themeRepo.setActive(ThemeRef.Custom(spec.id))
                        _notice.value = StudioModel.savedMessage(op, r.affected?.name)
                        onSaved()
                    }
                    is ThemeOpResult.Refused -> _notice.value = StudioModel.refusalMessage(r.reason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not save theme edits: ${e.javaClass.simpleName}")
                _notice.value = "That could not be saved. Nothing was changed."
            }
        }
    }

    fun rename(id: String, newName: String) {
        if (!themesReady()) return
        change(ThemeOp.Rename(id, newName))
    }

    fun delete(id: String) {
        if (!themesReady()) return
        change(ThemeOp.Delete(id))
    }

    /** Back to the JARVIS theme. Custom themes, the mode and everything else are kept. */
    fun useJarvisTheme() = useTheme(ThemeRef.DEFAULT)

    /** System mode and the JARVIS theme (which has the default text size). Custom themes are kept. */
    fun resetAll() {
        if (!themesReady() || _state.value.status != AppearanceLoadStatus.Loaded) return
        launchWrite("could not reset appearance") {
            repo.setAppearance(AppearanceMode.System)
            themeRepo.setActive(ThemeRef.DEFAULT)
        }
        _notice.value = "Appearance reset: System mode and the JARVIS theme. Your own themes are kept."
    }

    /**
     * Starts a new theme of the person's own from the JARVIS look, through the same checked copy path as "Make a copy"
     * (same limit, same names, same storage; nothing new is stored). [onCreated] gets the new theme's id once it is really
     * saved, so the editor can open on it. The new theme is not applied.
     */
    fun createOwnTheme(onCreated: (String) -> Unit) {
        if (!themesReady()) return
        val source = ThemePresets.specFor(ThemeRef.DEFAULT_PRESET_ID, jarvisBackground()) ?: return
        viewModelScope.launch {
            try {
                when (val r = themeRepo.apply(ThemeOp.Duplicate(source))) {
                    is ThemeOpResult.Saved -> r.affected?.let { onCreated(it.id) }
                    is ThemeOpResult.Refused -> _notice.value = StudioModel.refusalMessage(r.reason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not create theme: ${e.javaClass.simpleName}")
                _notice.value = "That could not be saved. Nothing was changed."
            }
        }
    }

    private fun change(op: ThemeOp) {
        viewModelScope.launch {
            try {
                _notice.value = when (val r = themeRepo.apply(op)) {
                    is ThemeOpResult.Saved -> StudioModel.savedMessage(op, r.affected?.name)
                    is ThemeOpResult.Refused -> StudioModel.refusalMessage(r.reason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not change themes: ${e.javaClass.simpleName}")
                _notice.value = "That could not be saved. Nothing was changed."
            }
        }
    }

    private fun launchWrite(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "$what: ${e.javaClass.simpleName}")
                _notice.value = "That could not be saved. Nothing was changed."
            }
        }
    }

    private companion object {
        const val TAG = "JarvisAppearance"
    }
}
