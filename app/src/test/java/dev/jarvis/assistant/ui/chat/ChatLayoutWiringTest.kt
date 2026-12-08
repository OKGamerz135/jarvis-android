package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads ChatScreen.kt as text. It proves the width limit, bubble cap and shared components are wired and that
 * the chat logic calls are unchanged. It does not compile Compose or show how the screen looks on a phone or tablet.
 */
class ChatLayoutWiringTest {
    private val t: String = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant"))
        .first { it.isDirectory }.let { File(it, "ui/chat/ChatScreen.kt").readText() }

    @Test fun chatAndHistoryUseTheWidthLimit() {
        assertEquals(2, Regex("""WidthLimited\(modifier\)""").findAll(t).count())
        assertTrue(t.contains("rememberWidthClass().contentMaxWidth()"))
        assertTrue(t.contains("Modifier.widthIn(max = limit)"))
    }

    @Test fun bothBubblesAreCappedByTheSharedConstant() {
        assertEquals(2, Regex("""widthIn\(max = ResponsiveLayout\.BUBBLE_MAX_DP\.dp\)""").findAll(t).count())
        assertTrue(t.contains("fillMaxWidth(if (mine) 0.85f else 0.88f)"))
    }

    @Test fun sharedComponentsReplaceTheLocalOnes() {
        for (c in listOf("LoadingState(", "EmptyState(\"No saved chats yet.\")", "Notice(text, NoticeKind.Error", "JarvisCard("))
            assertTrue(c, t.contains(c))
        assertTrue("no raw Card left", !Regex("""\bCard\(""").containsMatchIn(t.replace("JarvisCard(", "")))
        assertTrue("no CircularProgressIndicator left", !t.contains("CircularProgressIndicator"))
    }

    @Test fun composerAndImeHandlingAreKept() {
        assertTrue(t.contains("imePadding()"))
        assertTrue(t.contains("ImeAction.Send"))
        assertTrue(t.contains("val submit: () -> Unit"))
        assertTrue(t.contains("vm.send(input) == SendResult.ACCEPTED"))
        assertTrue(t.contains("input.isNotBlank() && !ui.generating"))
    }

    @Test fun chatLogicCallsAreUnchanged() {
        for (c in listOf("vm::cancelFailover", "vm::retry", "vm::stop", "vm::dismissRejection", "vm::dismissProblem",
            "vm::acceptRecovery", "vm::declineRecovery", "vm.open(c.id)", "vm.delete(c.id)", "vm.checkRecovery()", "vm.setVisible(true)"))
            assertTrue(c, t.contains(c))
        assertTrue(t.contains("reverseLayout = true"))
    }

    @Test fun noProviderOrNetworkCodeIsImported() {
        for (bad in listOf("dev.jarvis.assistant.providers", "dev.jarvis.assistant.net", "ui.settings"))
            assertTrue(bad, !t.contains("import $bad"))
    }
}
