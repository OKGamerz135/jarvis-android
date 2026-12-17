package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** D-5g. Source-text checks prove the wiring exists. They do not prove rendering, touch behaviour or TalkBack on a phone. */
class EditorWiringTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant/$rel"), File("app/src/main/java/dev/jarvis/assistant/$rel")).first { it.isFile }.readText()
    private val editor get() = src("ui/settings/ThemeEditor.kt")
    private val studio get() = src("ui/settings/AppearanceStudioScreen.kt")

    @Test fun thePreviewIsAnIsolatedNestedThemeBuiltFromTheDraftOnly() {
        assertTrue(editor.contains("JarvisTheme(darkTheme = dark, theme = resolved)"))
        assertTrue(editor.contains("ThemePresets.resolveSpec(ThemeRef.Custom(spec.id), spec)"))
        // the editor never reads or writes the stores itself
        for (banned in listOf("AppearanceThemeRepository", "themeRepo", "SettingsRepository", "setActive", "ThemeLibrary", "DataStore")) {
            assertFalse(banned, editor.contains(banned))
        }
    }

    @Test fun nothingIsSavedExceptThroughTheViewModelSaveCallback() {
        assertEquals(2, Regex("""onSave\(""").findAll(editor).count())
        assertTrue(studio.contains("vm.saveTheme(draft.opaque(), useAfter)"))
        val vm = src("settings/AppearanceViewModel.kt")
        assertTrue(vm.contains("ThemeOp.Update(spec)"))
        assertTrue(vm.contains("onSaved()"))
        // onSaved runs only in the Saved branch
        assertTrue(vm.substringAfter("is ThemeOpResult.Saved ->").substringBefore("is ThemeOpResult.Refused").contains("onSaved()"))
    }

    @Test fun saveStaysBlockedUntilTheDraftIsAllowedByTheLibraryRules() {
        assertTrue(editor.contains("EditorModel.saveBlockReason(clean, otherNameKeys, report)"))
        assertTrue(editor.contains("enabled = reason == null && dirty"))
        assertTrue(editor.contains("enabled = reason == null)"))
    }

    @Test fun unsavedEditsAreGuardedOnBackAndClose() {
        assertTrue(editor.contains("BackHandler(enabled = true) { if (dirty) confirmDiscard = true else onClose() }"))
        assertTrue(editor.contains("Discard your changes?"))
        assertTrue(editor.contains("TextButton(onClick = { if (dirty) confirmDiscard = true else onClose() })"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("backDispatcher?.onBackPressed() ?: run { nav = nav.back() }"))
        assertTrue(main.contains("BackHandler(enabled = nav.canGoBack) { nav = nav.back() }"))
    }

    @Test fun theDraftAndOpenStateSurviveRotation() {
        assertTrue(studio.contains("var editingId by rememberSaveable"))
        assertTrue(studio.contains("var draftList by rememberSaveable"))
        assertTrue(studio.contains("DraftCodec.fromList(draftList)"))
        assertTrue(studio.contains("onDraft = { draftList = ArrayList(DraftCodec.toList(it)) }"))
        // process death is not claimed or handled
        assertFalse(studio.contains("SavedStateHandle"))
    }

    @Test fun correctionsAreOnlyAppliedWhenThePersonAsks() {
        assertTrue(editor.contains("OutlinedButton(onClick = {"))
        assertEquals(1, Regex("""ContrastCorrection\.apply\(""").findAll(editor).count())
        assertTrue(editor.contains("Apply suggested changes"))
        assertTrue(editor.contains("Suggested changes"))
    }

    @Test fun theColourPickerNeedsNoLibraryAndNamesItsControls() {
        for (line in editor.lines().filter { it.startsWith("import ") }) {
            assertTrue(line, line.startsWith("import androidx.compose") || line.startsWith("import androidx.activity.compose") || line.startsWith("import dev.jarvis.assistant"))
        }
        for (label in listOf("hue", "saturation", "lightness")) assertTrue(editor.contains("\$label $label"))
        assertTrue(editor.contains("Role.Switch"))
        assertTrue(editor.contains("Use six digits, like #2DD4A7."))
    }

    @Test fun optionalColoursStartAutomaticAndChatBackgroundStaysInTheChatArea() {
        for (fn in listOf("withChatBackground", "withText", "withUserBubble", "withAssistantBubble")) assertTrue(fn, editor.contains("EditorModel.$fn("))
        assertTrue(editor.contains("only applies to the chat area"))
    }

    @Test fun theStudioOffersEditOnlyForCustomThemes() {
        val edit = studio.substringAfter("if (item.custom) {\n        val id").substringBefore("TextButton(onClick = { deleting = id }")
        assertTrue(edit.contains("Text(\"Edit\")"))
    }

    @Test fun colourFieldsOfferAWheelAndRedGreenBlueSlidersNextToTheHexAndHslSliders() {
        val editor = src("ui/settings/ThemeEditor.kt")
        assertTrue(editor.contains("ColorWheel(hsl.h, hsl.s) { h, sat -> onChange(hsl.copy(h = h, s = sat).toColor()) }"))
        assertTrue("the wheel is skipped by screen readers", editor.contains(".clearAndSetSemantics { }\n                .pointerInput(Unit)"))
        assertTrue(editor.contains("for (ch in ColorPad.Channel.entries)") && editor.contains("\"\$label \${name.lowercase()} value\""))
        assertTrue("hex field and HSL sliders are still there", editor.contains("HexColor.parse(it)") && editor.contains("\$label hue"))
        assertTrue("no picker library", !editor.contains("import com.") )
    }
}
