package dev.jarvis.assistant.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-6e: accessibility and large-text invariants for the restyled settings screens. Source-text checks only; they prove the
 * wiring is present, not how it renders or what TalkBack says (that needs a device).
 */
class D6eAccessibilityWiringTest {
    private fun src(p: String): String {
        val c = listOf("app/src/main/java/dev/jarvis/assistant/", "src/main/java/dev/jarvis/assistant/")
        return c.map { File(it + p) }.first { it.exists() }.readText()
    }

    private val restyled = listOf(
        "ui/settings/MemoryScreen.kt", "ui/settings/DiagnosticsScreen.kt", "ui/settings/AppearanceStudioScreen.kt",
        "ui/settings/ThemeEditor.kt", "ui/components/SliderRow.kt", "ui/components/ConfirmDialog.kt",
        "ui/components/SectionHeader.kt", "ui/components/NavCard.kt",
    )

    @Test fun noFixedTextSizesOrFixedHeightsInRestyledScreens() {
        for (f in restyled) {
            val s = src(f)
            assertFalse("$f must use the type scale, not fixed sp", Regex("""\d\s*\.sp\b|fontSize\s*=""").containsMatchIn(s))
            assertFalse("$f must not fix a height that text lives in", Regex("""\.height\(\d+\.dp\)""").containsMatchIn(s))
        }
    }

    @Test fun studioThemeNameWrapsBesideTheSwatches() {
        val s = src("ui/settings/AppearanceStudioScreen.kt")
        assertTrue(s.contains("else item.name,\n                        style = MaterialTheme.typography.titleSmall,"))
        assertTrue(Regex("""titleSmall,\s*//[^\n]*\n\s*modifier = Modifier\.weight\(1f\)""").containsMatchIn(s))
    }

    @Test fun actionRowsThatCanGrowWrapInsteadOfOverflowing() {
        assertTrue(src("ui/settings/AppearanceStudioScreen.kt").contains("FlowRow("))
        assertTrue(src("ui/components/SliderRow.kt").contains("Modifier.weight(1f)"))
        assertTrue(src("ui/settings/MemoryScreen.kt").contains("Modifier.weight(1f)"))
    }

    @Test fun switchRowsAnnounceAsSwitchesAndSlidersAnnounceTheirValue() {
        assertTrue(src("ui/settings/MemoryScreen.kt").contains("role = Role.Switch"))
        assertTrue(src("ui/settings/ThemeEditor.kt").contains("role = Role.Switch"))
        val slider = src("ui/components/SliderRow.kt")
        assertTrue(slider.contains("stateDescription = SliderText.state("))
        assertTrue(slider.contains("contentDescription = title"))
    }

    @Test fun headingsAndNamedControlsAreKept() {
        assertTrue(src("ui/components/SectionHeader.kt").contains("heading()"))
        val studio = src("ui/settings/AppearanceStudioScreen.kt")
        for (d in listOf("Use \${item.name}", "Make a copy of \${item.name}", "Edit \${item.name}", "Rename \${item.name}", "Delete \${item.name}")) {
            assertTrue(d, studio.contains("contentDescription = \"$d\""))
        }
        val memory = src("ui/settings/MemoryScreen.kt")
        assertTrue(memory.contains("contentDescription = \"Edit memory: \${m.content}\""))
        assertTrue(memory.contains("contentDescription = \"Delete memory: \${m.content}\""))
    }

    @Test fun decorativeVisualsAreHiddenFromScreenReaders() {
        assertTrue(src("ui/components/NavCard.kt").contains("contentDescription = null"))
        assertEquals(2, Regex("""clearAndSetSemantics""").findAll(src("ui/settings/ThemeEditor.kt")).count().coerceAtMost(2))
        assertTrue(src("ui/settings/AppearanceStudioScreen.kt").contains("clearAndSetSemantics"))
    }

    @Test fun destructiveActionsStillAskFirst() {
        val memory = src("ui/settings/MemoryScreen.kt")
        assertTrue(memory.contains("Delete this memory?"))
        assertTrue(memory.contains("Clear all memories?"))
        assertTrue(src("ui/components/ConfirmDialog.kt").contains("cancelLabel"))
    }
}
