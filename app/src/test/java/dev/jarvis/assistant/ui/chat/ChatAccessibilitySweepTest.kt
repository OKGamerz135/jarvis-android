package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * D-4f sweep, Layer 1: reads source as text. It proves the accessibility wiring is present, not what TalkBack announces
 * and not how large anything looks on a screen. Those need the owner's device.
 */
class ChatAccessibilitySweepTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private val chat = File(root, "ui/chat/ChatScreen.kt").readText()

    @Test fun everyIconButtonHasANameAndATouchTargetOfAtLeast48dp() {
        val buttons = Regex("""(FilledIconButton|IconButton)\(""").findAll(chat).count()
        assertEquals("send/stop, delete, the message Copy, Share and More, and the composer plus", 6, buttons)
        // T-08: the waveform placeholder is a plain round surface (not an icon button) with a name and a 48 dp target; counted separately below.
        assertEquals(7, Regex("""\.size\(48\.dp\)""").findAll(chat).count())
        assertEquals(7, Regex("""contentDescription = (if \(isStop\)|"Voice \(coming later\)"|"Add to message"|"Delete chat|if \(copied\) "Copied" else "Copy message"|"Share message"|"More about this message")""").findAll(chat).count())
    }

    @Test fun iconsInsideNamedButtonsAreDecorative() {
        assertTrue(chat.contains("Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)"))
        assertTrue(chat.contains("Icon(Icons.Filled.Delete, contentDescription = null"))
    }

    @Test fun stopAndSendShareOneButtonSoFocusStaysPut() {
        assertEquals(1, Regex("""FilledIconButton\(""").findAll(chat).count())
    }

    @Test fun disabledStopStillHasADescription() {
        assertTrue(chat.contains("\"Stop generating\"") && chat.contains("\"Send message\""))
    }

    @Test fun deleteDialogKeepsBothChoicesReachable() {
        assertTrue(chat.contains("\"Delete this chat?\""))
        assertTrue(chat.contains("pendingDelete = null"))
        assertEquals(1, Regex("""vm\.delete\(""").findAll(chat).count())
    }

    @Test fun keyboardFixStillInPlace() {
        assertEquals(1, root.walkTopDown().filter { it.extension == "kt" }.sumOf { Regex("""\.imePadding\(\)""").findAll(it.readText()).count() })
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }.readText()
        assertTrue(manifest.contains("""android:windowSoftInputMode="adjustResize""""))
    }
}
