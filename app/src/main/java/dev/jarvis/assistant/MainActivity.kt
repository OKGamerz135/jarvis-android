package dev.jarvis.assistant

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.content.res.Resources
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import dev.jarvis.assistant.ui.glass.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import dev.jarvis.assistant.ui.glass.TextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.graphicsLayer
import dev.jarvis.assistant.ui.settings.HelpScreen
import dev.jarvis.assistant.ui.tour.AddressPromptDialog
import dev.jarvis.assistant.ui.tour.AddressPromptModel
import dev.jarvis.assistant.ui.tour.WelcomeModel
import dev.jarvis.assistant.ui.tour.WelcomeOverlay
import dev.jarvis.assistant.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import dev.jarvis.assistant.settings.OnboardingViewModel
import dev.jarvis.assistant.ui.tour.LocalTourAnchors
import dev.jarvis.assistant.ui.tour.OnboardingModel
import dev.jarvis.assistant.ui.tour.TourAnchor
import dev.jarvis.assistant.ui.tour.TourAnchors
import dev.jarvis.assistant.ui.tour.TourHost
import dev.jarvis.assistant.ui.tour.tourAnchor
import androidx.compose.runtime.CompositionLocalProvider
import dev.jarvis.assistant.ui.orb.LocalOrbColor
import dev.jarvis.assistant.ui.orb.LocalOrbLook
import dev.jarvis.assistant.ui.orb.LocalOrbVisible
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import dev.jarvis.assistant.chat.ChatViewModel
import dev.jarvis.assistant.diag.DiagnosticsLog
import dev.jarvis.assistant.ui.components.ActionPill
import dev.jarvis.assistant.ui.glass.LocalGlassSource
import dev.jarvis.assistant.ui.glass.rememberGlassSource
import dev.jarvis.assistant.ui.components.JarvisTopBar
import dev.jarvis.assistant.ui.components.compactActions
import dev.jarvis.assistant.ui.chat.ChatScreen
import dev.jarvis.assistant.ui.chat.DraftBubble
import dev.jarvis.assistant.ui.chat.DraftBubbleModel
import dev.jarvis.assistant.ui.chat.DraftLaunchOverlay
import dev.jarvis.assistant.ui.chat.DraftsScreen
import dev.jarvis.assistant.ui.chat.HistoryScreen
import dev.jarvis.assistant.ui.settings.AppearanceStudioScreen
import dev.jarvis.assistant.ui.settings.DiagnosticsScreen
import dev.jarvis.assistant.ui.settings.FutureUpdatesScreen
import dev.jarvis.assistant.ui.settings.MemoryScreen
import dev.jarvis.assistant.ui.settings.PersonalIntelligenceScreen
import dev.jarvis.assistant.ui.NavState
import dev.jarvis.assistant.ui.Screen
import dev.jarvis.assistant.providers.ProviderSetup
import dev.jarvis.assistant.providers.ProviderSetupResolver
import dev.jarvis.assistant.settings.AppearanceResolver
import dev.jarvis.assistant.settings.AppearanceStartup
import dev.jarvis.assistant.settings.AppearanceState
import dev.jarvis.assistant.settings.AppearanceViewModel
import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.ResolvedAppearance
import dev.jarvis.assistant.settings.ThemeState
import dev.jarvis.assistant.settings.SettingsViewModel
import dev.jarvis.assistant.ui.settings.ProviderScreen
import dev.jarvis.assistant.ui.settings.UnavailableProviderCard
import dev.jarvis.assistant.ui.settings.ProvidersScreen
import dev.jarvis.assistant.ui.settings.SettingsHubScreen
import dev.jarvis.assistant.ui.theme.JarvisTheme
import dev.jarvis.assistant.ui.theme.ResolvedTheme
import dev.jarvis.assistant.ui.theme.ThemeResolver
import dev.jarvis.assistant.ui.theme.WindowStyle

class MainActivity : ComponentActivity() {
    private val appearance: AppearanceViewModel by viewModels()

    /** The resolved non-default theme, or null while JARVIS (the shipped palette) is active. Read by [applyWindowAppearance]. */
    private var activeTheme: ResolvedTheme? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The phone's mode is read once per activity. A change of the phone's mode recreates the activity (the manifest
        // declares no configChanges), which runs this again.
        val systemDark = isSystemDark(resources.configuration)
        applyWindowAppearance(resolve(appearance.state.value, systemDark))
        holdFirstFrameUntilAppearanceRead()
        DiagnosticsLog.init(applicationContext)
        // Window background and system-bar icons follow the very same resolved value as Compose below, including the
        // late switch when the saved value arrives after a timeout.
        lifecycleScope.launch { appearance.state.collect { applyWindowAppearance(resolve(it, systemDark)) } }
        // The theme can arrive after the mode (or change later); the window follows it the same way.
        lifecycleScope.launch {
            appearance.themeState.collect {
                activeTheme = activeThemeFor(it)
                applyWindowAppearance(resolve(appearance.state.value, systemDark))
            }
        }
        setContent {
            val state by appearance.state.collectAsStateWithLifecycle()
            val themeState by appearance.themeState.collectAsStateWithLifecycle()
            val theme = remember(themeState) { activeThemeFor(themeState) }
            val orbColor by appearance.orbColor.collectAsStateWithLifecycle()
            val orbVisible by appearance.orbVisible.collectAsStateWithLifecycle()
            val orbLook by appearance.orbLook.collectAsStateWithLifecycle()
            JarvisTheme(darkTheme = resolve(state, systemDark).dark, theme = theme) {
                CompositionLocalProvider(
                    LocalOrbColor provides orbColor.color?.let { androidx.compose.ui.graphics.Color(it) },
                    LocalOrbVisible provides orbVisible.visible,
                    LocalOrbLook provides orbLook.levels,
                ) {
                    JarvisApp()
                }
            }
        }
    }

    /** Null for plain JARVIS, so the exact shipped palette path is used; otherwise the resolved built-in or custom theme. */
    private fun activeThemeFor(t: ThemeState): ResolvedTheme? =
        if (ThemeResolver.isDefault(t.activeRaw, t.themes)) null
        else ThemeResolver.resolve(
            t.activeRaw, t.themes,
            ColorPair(getColor(R.color.jarvis_background_dark), getColor(R.color.jarvis_background_light)),
        )

    private fun resolve(state: AppearanceState, systemDark: Boolean): ResolvedAppearance =
        AppearanceResolver.resolve(state.mode, systemDark)

    private fun isSystemDark(c: Configuration): Boolean =
        (c.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /**
     * Window background and system-bar icon style, both from one resolved value. The background is the active theme's (when
     * it is not JARVIS) or else the two plain XML colours; the bar icons follow that background's own lightness.
     */
    private fun applyWindowAppearance(resolved: ResolvedAppearance) {
        val dark = resolved.dark
        val background = activeTheme?.variant(dark)?.roles?.background
            ?: getColor(if (dark) R.color.jarvis_background_dark else R.color.jarvis_background_light)
        window.setBackgroundDrawable(ColorDrawable(background))
        val barsDark = WindowStyle.isDarkBackground(background)
        val detectDark: (Resources) -> Boolean = { barsDark }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT, detectDark),
            // The same scrim colours enableEdgeToEdge() uses by default.
            navigationBarStyle = SystemBarStyle.auto(Color.argb(0xe6, 0xFF, 0xFF, 0xFF), Color.argb(0x80, 0x1b, 0x1b, 0x1b), detectDark),
        )
    }

    /**
     * Keeps the first app frame (and so the system splash) from finishing until the saved appearance has been read, for at
     * most [AppearanceStartup.DEFAULT_HOLD_TIMEOUT_MS]. Nothing here blocks the main thread: each frame asks again, and the
     * read happens on a background coroutine in [AppearanceViewModel]. The splash itself is drawn by Android from the
     * system-qualified theme, so it follows the phone's mode, not a forced app mode. After a timeout the app starts in
     * System mode and switches in place when the saved value arrives (a brief wrong-theme frame is possible).
     */
    private fun holdFirstFrameUntilAppearanceRead() {
        val content = findViewById<View>(android.R.id.content)
        val start = SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val hold = AppearanceStartup.shouldHold(
                    appearance.state.value.status,
                    appearance.themeState.value.status,
                    SystemClock.uptimeMillis() - start,
                )
                if (hold) return false
                val observer = content.viewTreeObserver
                if (observer.isAlive) observer.removeOnPreDrawListener(this)
                return true
            }
        })
        // Make sure a frame is requested at the time limit even if nothing else would trigger one.
        content.postDelayed({ content.invalidate() }, AppearanceStartup.DEFAULT_HOLD_TIMEOUT_MS)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JarvisApp() {
    var nav by rememberSaveable(stateSaver = Saver(save = { it.encode() }, restore = { NavState.decode(it) })) {
        mutableStateOf(NavState())
    }
    val chatVm: ChatViewModel = viewModel()
    val draftState by chatVm.draftState.collectAsStateWithLifecycle()
    // The launch popup (DM-01 S2) is offered once per launch; saved with the screen state so rotation never repeats it.
    var launchPopupHandled by rememberSaveable { mutableStateOf(false) }
    var draftListOpen by rememberSaveable { mutableStateOf(false) }
    val registry = viewModel<SettingsViewModel>().registry
    val screen = nav.current
    // The onboarding tour (see ui/tour): starts by itself once, when the saved flag says it was never finished or skipped.
    val onboardingVm: OnboardingViewModel = viewModel()
    val onboarding by onboardingVm.state.collectAsStateWithLifecycle()
    val tourAnchors = remember { TourAnchors() }
    var tourStep by rememberSaveable { mutableStateOf(-1) }
    // T-18: a first run starts with the welcome; the floating pill fades in when it ends, then the tour starts. Nobody who finished or
    // skipped the tour sees the welcome again. When the tour ends, the name prompt is asked once (only while the name is still "sir").
    var welcomeEnded by rememberSaveable { mutableStateOf(false) }
    var askAddress by rememberSaveable { mutableStateOf(false) }
    val showWelcome = WelcomeModel.show(onboarding.done, welcomeEnded)
    val reducedMotion = rememberReducedMotion()
    val coreBarAlpha by animateFloatAsState(
        targetValue = if (showWelcome) 0f else 1f,
        animationSpec = tween(if (reducedMotion) 0 else WelcomeModel.CORE_BAR_FADE_MS),
        label = "coreBar",
    )
    LaunchedEffect(onboarding.done, welcomeEnded) {
        if (WelcomeModel.startTour(onboarding.done, welcomeEnded, tourStep)) {
            if (!reducedMotion) delay(WelcomeModel.CORE_BAR_FADE_MS.toLong())
            if (tourStep < 0) tourStep = 0
        }
    }
    val settingsVm: SettingsViewModel = viewModel()
    val savedSettings by settingsVm.settings.collectAsStateWithLifecycle()
    LaunchedEffect(askAddress, savedSettings) {
        if (askAddress && savedSettings != null && !AddressPromptModel.shouldAsk(savedSettings?.addressAs)) askAddress = false
    }
    BackHandler(enabled = nav.canGoBack) { nav = nav.back() }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    CompositionLocalProvider(LocalTourAnchors provides tourAnchors) {
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (screen != Screen.Home) JarvisTopBar(
                title = if (screen == Screen.Provider) nav.editing?.let { registry.get(it)?.label } ?: screen.title else screen.title,
                isHome = false,
                // Goes through the back dispatcher, so a screen with unsaved edits (the theme editor) can ask first. The
                // handler registered above is enabled whenever this button is shown, so it still just goes back.
                onBack = if (nav.canGoBack) {
                    { backDispatcher?.onBackPressed() ?: run { nav = nav.back() } }
                } else null,
                // Home has no bar: its Chats / New chat / Settings buttons float over the chat (see Screen.Home below).
                actions = null,
            )
        },
    ) { padding ->
        val modifier = Modifier.padding(padding).consumeWindowInsets(padding)
        // T-13: dark glass on every button, card and chip (flag only; no backdrop).
        val glassSource = rememberGlassSource()
        Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.CompositionLocalProvider(LocalGlassSource provides glassSource) {
        when (screen) {
            Screen.Home -> Box(modifier) {
                // No top bar on Home: the chat starts below a clear strip and the three buttons float in the top right corner.
                ChatScreen(onOpenProvider = { nav = nav.open(Screen.Providers) }, vm = chatVm, modifier = Modifier.padding(top = 56.dp))
                Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 12.dp).graphicsLayer { alpha = coreBarAlpha }) {
                    ActionPill {
                        // At large text or on a narrow window the label becomes an icon so the pill never wraps.
                        if (compactActions()) {
                            IconButton(onClick = { nav = nav.open(Screen.History) }) {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Chats")
                            }
                        } else {
                            TextButton(onClick = { nav = nav.open(Screen.History) }) { Text("Chats") }
                        }
                        IconButton(onClick = { chatVm.newChat() }) {
                            Icon(Icons.Filled.Add, contentDescription = "New chat")
                        }
                        IconButton(onClick = { nav = nav.open(Screen.Settings) }, modifier = Modifier.tourAnchor(TourAnchor.SettingsButton)) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings")
                        }
                    }
                }
                DraftBubble(
                    vm = chatVm,
                    expanded = draftListOpen,
                    onExpandedChange = { draftListOpen = it },
                    onOpenDrafts = { nav = nav.open(Screen.Drafts) },
                    // Sits just under the floating buttons so it opens without covering them.
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 12.dp),
                )
                if (DraftBubbleModel.showLaunchPopup(draftState.loaded, draftState.loadFailed, draftState.items.size, launchPopupHandled)) {
                    DraftLaunchOverlay(
                        count = draftState.items.size,
                        onOpenList = { draftListOpen = true },
                        onFinished = { launchPopupHandled = true },
                    )
                }
            }
            Screen.History -> HistoryScreen(vm = chatVm, onOpened = { nav = nav.home() }, modifier = modifier)
            Screen.Drafts -> DraftsScreen(vm = chatVm, onDone = { nav = nav.home() }, modifier = modifier)
            Screen.Settings -> SettingsHubScreen(
                onOpenPersonalIntelligence = { nav = nav.open(Screen.PersonalIntelligence) },
                onOpenProvider = { nav = nav.open(Screen.Providers) },
                onOpenDiagnostics = { nav = nav.open(Screen.Diagnostics) },
                onOpenMemory = { nav = nav.open(Screen.Memory) },
                onOpenAppearance = { nav = nav.open(Screen.Appearance) },
                onOpenFutureUpdates = { nav = nav.open(Screen.FutureUpdates) },
                onOpenHelp = { nav = nav.open(Screen.Help) },
                onReplayTour = { tourStep = 0 },
                modifier = modifier,
            )
            Screen.PersonalIntelligence -> PersonalIntelligenceScreen(modifier)
            Screen.Providers -> ProvidersScreen(
                tab = nav.providersTab,
                onTabChange = { nav = nav.selectTab(it) },
                onConfigure = { nav = nav.openProvider(it) },
                modifier = modifier,
                chatVm = chatVm,
            )
            Screen.Provider -> {
                val editing = nav.editing
                // Only a registered built-in provider has a working setup screen. Anything else is read-only or leaves the
                // screen; it never shows another provider's.
                when (val setup = editing?.let { ProviderSetupResolver.resolve(it, registry) }) {
                    is ProviderSetup.Editable -> ProviderScreen(
                        editing = setup.provider,
                        onConfigureOther = { nav = nav.openProvider(it) },
                        modifier = modifier,
                    )
                    is ProviderSetup.Unavailable -> Box(modifier) { UnavailableProviderCard(setup.descriptor) }
                    ProviderSetup.Unknown, null -> LaunchedEffect(Unit) { nav = nav.back() }
                }
            }
            Screen.Diagnostics -> DiagnosticsScreen(modifier)
            Screen.Memory -> MemoryScreen(modifier)
            Screen.Appearance -> AppearanceStudioScreen(modifier)
            Screen.FutureUpdates -> FutureUpdatesScreen(modifier)
            Screen.Help -> HelpScreen(providers = registry.all(), onReplayTour = { tourStep = 0 }, modifier = modifier)
        }
        }
        }
    }
    if (tourStep >= 0) {
        TourHost(
            step = tourStep,
            anchors = tourAnchors,
            onStep = { tourStep = it },
            onNavigate = { target ->
                if (nav.current != target) {
                    nav = when (target) {
                        Screen.Settings -> NavState().open(Screen.Settings)
                        Screen.Providers -> NavState().open(Screen.Settings).open(Screen.Providers)
                        else -> NavState()
                    }
                }
            },
            onFinish = { tourStep = -1; onboardingVm.markDone(); askAddress = true },
        )
    }
    AnimatedVisibility(visible = showWelcome, exit = fadeOut(tween(if (reducedMotion) 0 else 400))) {
        WelcomeOverlay(onEnded = { welcomeEnded = true })
    }
    if (askAddress && AddressPromptModel.shouldAsk(savedSettings?.addressAs)) {
        AddressPromptDialog(
            current = savedSettings?.addressAs.orEmpty(),
            onSave = { name -> settingsVm.update { it.copy(addressAs = name) }; askAddress = false },
            onNotNow = { askAddress = false },
        )
    }
    }
    }
}
