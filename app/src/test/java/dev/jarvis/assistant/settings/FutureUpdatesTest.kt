package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.NavState
import dev.jarvis.assistant.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FutureUpdatesTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant"))
        .first { it.isDirectory }.let { File(it, rel).readText() }

    @Test fun fourPlannedEntriesWithNoDatesOrPromises() {
        assertEquals(listOf("Voice", "Advanced memory", "Photos and files", "Android actions"), FutureUpdates.entries.map { it.title })
        val all = FutureUpdates.entries.joinToString(" ") { it.title + " " + it.text } + FutureUpdates.NOTE
        assertFalse(Regex("""20\d\d|Q[1-4]|\bsoon\b|next (week|month)""", RegexOption.IGNORE_CASE).containsMatchIn(all))
        assertTrue(FutureUpdates.NOTE.contains("none of them has a date"))
    }

    @Test fun itIsReachableFromSettingsAndGoesBack() {
        assertEquals("Future updates", Screen.FutureUpdates.title)
        val n = NavState().open(Screen.Settings).open(Screen.FutureUpdates)
        assertEquals(Screen.FutureUpdates, n.current)
        assertEquals(Screen.Settings, n.back().current)
        val main = src("MainActivity.kt")
        assertTrue(main.contains("onOpenFutureUpdates = { nav = nav.open(Screen.FutureUpdates) }"))
        assertTrue(main.contains("Screen.FutureUpdates -> FutureUpdatesScreen(modifier)"))
    }

    @Test fun theScreenIsReadOnlyAndStoresNothing() {
        val screen = src("ui/settings/FutureUpdatesScreen.kt")
        for (bad in listOf("Button", "Switch", "clickable", "SettingsRepository", "edit {", "DataStore")) assertFalse(bad, screen.contains(bad))
    }
}
