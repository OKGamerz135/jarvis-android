package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads ChatScreen.kt as text. It proves History uses the tested grouping, shows a loading state first, asks before
 * deleting and keeps open and delete working. It does not show how History looks or feels on a device.
 */
class HistoryWiringTest {
    private val t = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant"))
        .first { it.isDirectory }.let { File(it, "ui/chat/ChatScreen.kt").readText() }
    private val screen get() = t.substring(t.indexOf("fun HistoryScreen("), t.indexOf("private fun HistoryRow("))
    private val row get() = t.substring(t.indexOf("private fun HistoryRow("))

    @Test fun loadingStateComesBeforeTheEmptyStateSoNothingFlashes() {
        val loading = screen.indexOf("if (!ui.loaded)"); val empty = screen.indexOf("if (ui.history.isEmpty())")
        assertTrue(loading in 0 until empty)
        assertTrue(screen.substring(loading, empty).contains("LoadingState(modifier)"))
        assertTrue(screen.contains("EmptyState(\"No saved chats yet."))
    }

    @Test fun groupsAndLabelsComeFromTheTestedLogic() {
        assertTrue(screen.contains("HistoryGrouping.group(ui.history, { it.updatedAt }, now, zone)"))
        assertTrue(screen.contains("HistoryGrouping.whenLabel(c.updatedAt, now, zone, locale)"))
        assertTrue(screen.contains("ConversationLayout.messageCountLabel(c.messageCount)"))
        assertTrue(screen.contains("SectionHeader(g.bucket.title"))
        assertTrue(screen.contains("key = { it.id }"))
        assertTrue(screen.contains("\"header-${'$'}{g.bucket.name}\""))
    }

    @Test fun openingAChatIsUnchanged() {
        assertTrue(screen.contains("onOpen = { vm.open(c.id); onOpened() }"))
        assertTrue(row.contains("onClick = onOpen"))
    }

    @Test fun deleteAsksFirstAndOnlyTheConfirmButtonDeletes() {
        assertTrue(screen.contains("onDelete = { pendingDelete = c }"))
        assertEquals("vm.delete is called from exactly one place", 1, Regex("""vm\.delete\(""").findAll(t).count())
        assertTrue(screen.contains("onClick = { vm.delete(c.id); pendingDelete = null }"))
        assertTrue(screen.contains("dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(\"Cancel\") } }"))
        assertTrue(screen.contains("onDismissRequest = { pendingDelete = null }"))
        assertTrue(screen.contains("\"Delete this chat?\"") && screen.contains("This cannot be undone."))
    }

    @Test fun deleteIsExplainedNotSilentWhileTheChatIsBeingAnswered() {
        assertTrue(screen.contains("val blocked = ui.generating && c.id == ui.conversation.id"))
        assertTrue(screen.contains("enabled = !blocked"))
    }

    @Test fun rowHasTheRightTouchTargetsAndWrapsLongTitles() {
        assertTrue(row.contains("heightIn(min = 56.dp)"))
        assertTrue(row.contains("Modifier.size(48.dp)"))
        assertTrue(row.contains("maxLines = 2, overflow = TextOverflow.Ellipsis"))
        assertTrue(row.contains("contentDescription = \"Delete chat ${'$'}title\""))
    }

    @Test fun theOpenChatIsMarkedInWordsAndNotOnlyByColour() {
        assertTrue(row.contains("\"Open now\""))
        assertTrue(row.contains("BorderStroke(2.dp, colors.primary)"))
        assertTrue(screen.contains("isOpen = c.id == ui.conversation.id"))
    }

    @Test fun noSearchSwipeOrNewControlsWereAdded() {
        for (bad in listOf("SearchBar", "OutlinedTextField", "SwipeToDismiss", "swipeable", "TextField("))
            assertTrue("$bad", !screen.contains(bad) && !row.contains(bad))
    }

    @Test fun historyStillUsesTheWidthLimit() {
        assertTrue(screen.contains("WidthLimited(modifier) { columnModifier ->"))
    }

    @Test fun fullScreenEmptyMessagesAreCentredWithSideSpace() {
        assertTrue(t.contains("Box(modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center)"))
        assertTrue(t.contains("EmptyState(\"No saved chats yet. Your conversations will appear here.\", textAlign = TextAlign.Center)"))
        val drafts = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }.let { File(it, "ui/chat/DraftsScreen.kt").readText() }
        assertTrue(drafts.contains("Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center)"))
        assertTrue(drafts.contains("textAlign = TextAlign.Center"))
    }
}
