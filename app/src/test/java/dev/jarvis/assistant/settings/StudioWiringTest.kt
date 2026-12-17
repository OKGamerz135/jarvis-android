package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.NavState
import dev.jarvis.assistant.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** D-5f. Source-text checks prove the wiring exists; they do not prove how the screen looks or behaves on a phone. */
class StudioWiringTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant/$rel"), File("app/src/main/java/dev/jarvis/assistant/$rel")).first { it.isFile }.readText()

    @Test fun theStudioIsAScreenOpenedFromTheHub_andSurvivesSavedState() {
        assertEquals("Appearance", Screen.Appearance.title)
        val n = NavState().open(Screen.Settings).open(Screen.Appearance)
        assertEquals(Screen.Appearance, n.current)
        assertEquals(n, NavState.decode(n.encode()))
        assertEquals(Screen.Settings, n.back().current)
        val hub = src("ui/settings/SettingsScreens.kt")
        assertTrue(hub.contains("onOpenAppearance: () -> Unit"))
        assertTrue(hub.contains("onClick = onOpenAppearance"))
        assertTrue("one compact card, no inline controls", hub.contains("title = \"Appearance\",") && hub.contains("SettingsHubModel.appearanceSubtitle("))
        assertFalse(hub.contains("AppearanceCard"))
        assertFalse(hub.contains("Appearance Studio"))
        val hubBody = hub.substringAfter("fun SettingsHubScreen").substringBefore("\n@Composable")
        assertFalse("no appearance controls in the hub", hubBody.contains("ChipGroup") || hubBody.contains("setMode"))
        assertFalse("the old inline card file is gone", File("src/main/java/dev/jarvis/assistant/ui/settings/AppearanceCard.kt").exists() || File("app/src/main/java/dev/jarvis/assistant/ui/settings/AppearanceCard.kt").exists())
        val main = src("MainActivity.kt")
        assertTrue(main.contains("onOpenAppearance = { nav = nav.open(Screen.Appearance) }"))
        assertTrue(main.contains("Screen.Appearance -> AppearanceStudioScreen(modifier)"))
    }

    @Test fun changesGoThroughOneAtomicEditAndTheLibraryRules() {
        val r = src("settings/AppearanceThemeRepository.kt")
        assertTrue(r.contains("ThemeLibrary.apply(prefs[THEMES], op, newId)"))
        assertEquals(1, Regex("""ThemeLibrary\.apply\(""").findAll(r).count())
        assertTrue(r.contains("prefs.remove(ACTIVE)"))
        // the custom themes are only ever written with the library's own output
        assertEquals(1, Regex("""prefs\[THEMES\] = """).findAll(r).count())
    }

    @Test fun everyStudioActionWaitsForTheSavedThemesToBeRead() {
        val v = src("settings/AppearanceViewModel.kt")
        for (fn in listOf("fun useTheme", "fun duplicate", "fun rename", "fun delete", "fun resetAll")) {
            val body = v.substringAfter(fn).substringBefore("\n    }\n")
            assertTrue("$fn must check themesReady()", body.contains("themesReady()"))
        }
    }

    @Test fun resetKeepsCustomThemes() {
        val v = src("settings/AppearanceViewModel.kt")
        val body = v.substringAfter("fun resetAll").substringBefore("private fun change")
        assertTrue(body.contains("repo.setAppearance(AppearanceMode.System)"))
        assertTrue(body.contains("themeRepo.setActive(ThemeRef.DEFAULT)"))
        assertFalse(body.contains("Delete"))
        assertFalse(body.contains("THEMES"))
    }

    @Test fun deletingAndResettingAskFirst() {
        val s = src("ui/settings/AppearanceStudioScreen.kt")
        assertTrue(s.contains("title = \"Delete \u201c\${deletingItem.name}\u201d?\","))
        assertTrue(s.contains("vm.delete(deleting!!)"))
        // the delete button on a card only opens the dialog
        assertTrue(s.contains("onClick = { deleting = id }"))
        assertTrue(s.contains("onClick = { confirmResetAll = true }"))
        assertTrue(s.contains("onClick = { confirmJarvis = true }"))
        assertEquals("delete, use JARVIS and reset all use the shared dialog", 3, Regex("""ConfirmDialog\(""").findAll(s).count())
        assertEquals("only rename keeps its own dialog (it has a text field)", 1, Regex("""AlertDialog\(""").findAll(s).count())
        // Cancel stays the default dismissal, and confirming still runs the same view-model calls
        assertTrue(s.contains("vm.useJarvisTheme(); confirmJarvis = false"))
        assertTrue(s.contains("vm.resetAll(); confirmResetAll = false"))
    }

    @Test fun theStudioStaysInsideTheAgreedBoundaries() {
        val s = src("ui/settings/AppearanceStudioScreen.kt")
        for (banned in listOf("providers", "SecretStore", "ChatRunner", "ChatViewModel", "net.")) assertFalse(banned, s.contains(banned))
        assertTrue(s.contains("clearAndSetSemantics"))
    }

    @Test fun theEditorPreviewStaysPinnedWhileTheEditorScrolls() {
        val studio = src("ui/settings/AppearanceStudioScreen.kt")
        val editor = src("ui/settings/ThemeEditor.kt")
        val container = src("ui/components/ScreenContainer.kt")
        assertTrue(studio.contains("ScreenContainer(modifier, pinned = pinnedPreview)"))
        assertTrue(studio.contains("ThemePreview(draft.opaque(), previewDark, compact = true)"))
        assertTrue("the editor no longer scrolls its own copy", !editor.contains("ThemePreview(clean"))
        assertTrue(container.contains("pinned: (@Composable () -> Unit)? = null"))
        assertTrue("without a pinned slot the container is unchanged", container.contains("if (pinned != null) {") && container.contains("verticalScroll(rememberScrollState())"))
    }

    @Test fun createYourOwnThemeUsesTheCheckedCopyPathAndOpensTheEditor() {
        val studio = src("ui/settings/AppearanceStudioScreen.kt")
        val vm = src("settings/AppearanceViewModel.kt")
        assertTrue(studio.contains("vm.createOwnTheme { id -> draftList = null; editingId = id }"))
        assertTrue("off when not ready or at the limit", studio.contains("enabled = ready && StudioModel.canAddMore(customCount),\n                modifier = Modifier.semantics { contentDescription = \"Create your own theme\" }"))
        val fn = vm.substring(vm.indexOf("fun createOwnTheme("), vm.indexOf("private fun change("))
        assertTrue(fn.contains("if (!themesReady()) return") && fn.contains("ThemeOp.Duplicate(source)"))
        assertTrue("no new stored keys, no new write path", !fn.contains("edit {") && !fn.contains("Keys.") && !fn.contains("stringPreferencesKey"))
    }
}
