package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DraftBubbleTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant"))
        .first { it.isDirectory }.let { File(it, rel).readText() }

    @Test fun popupOnlyForACleanReadWithDraftsOncePerLaunch() {
        val m = DraftBubbleModel
        assertTrue(m.showLaunchPopup(loaded = true, loadFailed = false, count = 2, handled = false))
        assertFalse(m.showLaunchPopup(loaded = false, loadFailed = false, count = 2, handled = false))
        assertFalse("a failed read is not 'no drafts' and not a count", m.showLaunchPopup(true, true, 2, false))
        assertFalse(m.showLaunchPopup(true, false, 0, false))
        assertFalse("already offered", m.showLaunchPopup(true, false, 2, true))
    }

    @Test fun wordingHandlesOneAndMany() {
        assertEquals("1 draft", DraftBubbleModel.bubbleLabel(1))
        assertEquals("3 drafts", DraftBubbleModel.bubbleLabel(3))
        assertEquals("Open drafts, 3 drafts", DraftBubbleModel.bubbleDescription(3))
        assertTrue(DraftBubbleModel.popupText(1).startsWith("You have 1 unsent draft."))
        assertTrue(DraftBubbleModel.popupText(4).startsWith("You have 4 unsent drafts."))
    }

    @Test fun thePiecesAreWiredOnHomeOnlyAndLeadToTheDraftsScreen() {
        val main = src("MainActivity.kt")
        assertTrue(main.contains("var launchPopupHandled by rememberSaveable { mutableStateOf(false) }"))
        assertTrue(main.contains("onClick = { nav = nav.open(Screen.Drafts) },"))
        assertTrue(main.contains("onOpen = { launchPopupHandled = true; nav = nav.open(Screen.Drafts) }"))
        assertTrue(main.contains("onDismiss = { launchPopupHandled = true }"))
    }

    @Test fun noPermissionOverlayOrStorageAndNoDraftIsChanged() {
        val f = src("ui/chat/DraftBubble.kt")
        for (bad in listOf("SYSTEM_ALERT", "WindowManager", "Settings.canDrawOverlays", "DataStore", "SettingsRepository", "discard", "paste", "restore", "ChatViewModel")) {
            assertFalse(bad, f.contains(bad))
        }
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }.readText()
        assertFalse(manifest.contains("SYSTEM_ALERT_WINDOW"))
    }

    @Test fun theBubbleIsAtLeast48dpAndLabelled() {
        val f = src("ui/chat/DraftBubble.kt")
        assertTrue(f.contains("heightIn(min = 48.dp)"))
        assertTrue(f.contains("contentDescription = DraftBubbleModel.bubbleDescription(count)"))
        assertTrue(f.contains("role = Role.Button"))
    }
}
