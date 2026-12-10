package dev.jarvis.assistant.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-6d: the Appearance Studio and theme editor use the shared components and spacing tokens. Source-text wiring only; it does not prove rendering. */
class D6dWiringTest {
    private fun src(p: String): String {
        val c = listOf("app/src/main/java/dev/jarvis/assistant/", "src/main/java/dev/jarvis/assistant/")
        return c.map { File(it + p) }.first { it.exists() }.readText()
    }

    private val studio get() = src("ui/settings/AppearanceStudioScreen.kt")
    private val editor get() = src("ui/settings/ThemeEditor.kt")

    @Test fun noAdHocHeadingsRemain() {
        for (s in listOf(studio, editor)) assertFalse(s.contains("typography.titleMedium, modifier = Modifier.semantics { heading() }"))
    }

    @Test fun spacingComesFromTokens() {
        for (s in listOf(studio, editor)) {
            assertFalse(Regex("""spacedBy\(\d+\.dp\)""").containsMatchIn(s.replace("spacedBy(6.dp)", "")))
            assertTrue(s.contains("JarvisTokens.current.spacing"))
        }
    }

    @Test fun discardKeepsItsLabelsAndBehaviour() {
        assertTrue(editor.contains("cancelLabel = \"Keep editing\""))
        assertTrue(editor.contains("confirmLabel = \"Discard\""))
        assertTrue(editor.contains("onConfirm = { confirmDiscard = false; onClose() }"))
        assertEquals(0, Regex("""AlertDialog\(""").findAll(editor).count())
    }

    @Test fun theViewModelCallsAreUnchanged() {
        for (call in listOf("vm.useTheme(", "vm.duplicate(", "vm.rename(", "vm.delete(", "vm.setMode(", "vm.saveTheme(", "vm.useJarvisTheme()", "vm.resetAll()")) {
            assertTrue(call, studio.contains(call))
        }
    }
}
