package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** D-5h. Source-text checks that the labels are written. Whether TalkBack reads them well is a check for the person's phone. */
class StudioAccessibilityWiringTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant/$rel"), File("app/src/main/java/dev/jarvis/assistant/$rel")).first { it.isFile }.readText()

    @Test fun everyActionOnAThemeCardNamesTheTheme() {
        val s = src("ui/settings/AppearanceStudioScreen.kt")
        for (verb in listOf("Use", "Make a copy of", "Edit", "Rename", "Delete")) {
            assertTrue(verb, s.contains("contentDescription = \"$verb \${item.name}\""))
        }
    }

    @Test fun sectionTitlesAreHeadings() {
        // SectionHeader is the shared component that announces itself as a heading
        assertTrue(Regex("""SectionHeader\(""").findAll(src("ui/settings/AppearanceStudioScreen.kt")).count() >= 4) // incl. the pinned "Preview"
        assertTrue(Regex("""SectionHeader\(""").findAll(src("ui/settings/ThemeEditor.kt")).count() >= 5)
        assertTrue(src("ui/components/SectionHeader.kt").contains("heading()"))
    }

    @Test fun colourSwatchesAreDecorativeBecauseTheHexAndNameCarryTheMeaning() {
        val e = src("ui/settings/ThemeEditor.kt")
        val s = src("ui/settings/AppearanceStudioScreen.kt")
        assertTrue(e.contains("Modifier.clearAndSetSemantics { }.size(36.dp)"))
        assertEquals(2, Regex("""Modifier\.clearAndSetSemantics \{ \}\.size\(20\.dp\)""").findAll(e).count())
        assertTrue(s.contains("Modifier.clearAndSetSemantics { }"))
    }

    @Test fun stateIsNeverCarriedByColourAlone() {
        val s = src("ui/settings/AppearanceStudioScreen.kt")
        assertTrue(s.contains("\"\${item.name} (in use)\""))
        val e = src("ui/settings/ThemeEditor.kt")
        assertTrue(e.contains("Must fix before saving"))
        assertTrue(e.contains("Worth a look (you can still save)"))
    }

    @Test fun sliderValuesAreLabelledPerColour() {
        val e = src("ui/settings/ThemeEditor.kt")
        assertEquals(3, Regex("""contentDescription = "[$]label (hue|saturation|lightness)"""").findAll(e).count())
    }
}
