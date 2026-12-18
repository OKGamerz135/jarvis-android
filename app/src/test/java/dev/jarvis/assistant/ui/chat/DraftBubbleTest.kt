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

    @Test fun thePiecesAreWiredOnHomeOnly() {
        val main = src("MainActivity.kt")
        assertTrue(main.contains("var launchPopupHandled by rememberSaveable { mutableStateOf(false) }"))
        assertTrue(main.contains("var draftListOpen by rememberSaveable { mutableStateOf(false) }"))
        assertTrue(main.contains("expanded = draftListOpen,"))
        assertTrue(main.contains("onExpandedChange = { draftListOpen = it },"))
        assertTrue(main.contains("onOpenDrafts = { nav = nav.open(Screen.Drafts) },"))
        assertTrue("Open drafts opens the list, not the screen", main.contains("onOpenList = { draftListOpen = true },"))
        assertTrue(main.contains("onFinished = { launchPopupHandled = true },"))
    }

    @Test fun thereIsOnlyOneDraftsEntryOnHomeAndItIsTheBubble() {
        val main = src("MainActivity.kt")
        assertFalse(main.contains("Drafts (\$draftCount)"))
        assertFalse(main.contains("contentDescription = if (draftCount > 0)"))
        assertTrue("the Chats action is still there", main.contains("TextButton(onClick = { nav = nav.open(Screen.History) }) { Text(\"Chats\") }"))
        assertTrue("the Drafts screen is still reachable (from the bubble's Open all)", main.contains("Screen.Drafts -> DraftsScreen("))
    }

    @Test fun theLaunchPopupAnimatesIntoTheListOrShrinksAwayAndNothingIsChanged() {
        val f = src("ui/chat/DraftLaunchOverlay.kt")
        for (needle in listOf("PopupExit.ToList", "PopupExit.Vanish", "NarrowingShape", "BackHandler(enabled = exit == PopupExit.None)", "if (kind == PopupExit.ToList) onOpenList()")) assertTrue(needle, f.contains(needle))
        for (bad in listOf("vm.", "ChatViewModel", "discard", "SettingsRepository", "DataStore")) assertFalse(bad, f.contains(bad))
        assertTrue(f.contains("heightIn(min = 48.dp)"))
    }

    @Test fun popupMotionRunsInTwoHalvesAndFadesAtTheEnd() {
        val m = PopupMotion
        assertEquals(0f, m.q1(0f), 0f); assertEquals(1f, m.q1(0.5f), 0f); assertEquals(1f, m.q1(1f), 0f)
        assertEquals(0f, m.q2(0.5f), 0f); assertEquals(1f, m.q2(1f), 0f)
        assertEquals(1f, m.fade(0.7f), 0f); assertEquals(0f, m.fade(1f), 0f)
        assertEquals(5f, m.lerp(0f, 10f, 0.5f), 0f)
    }

    @Test fun noPermissionOverlayOrStorageAndOnlyTheExistingDraftCallsAreUsed() {
        val f = src("ui/chat/DraftBubble.kt")
        for (bad in listOf("SYSTEM_ALERT", "WindowManager", "canDrawOverlays", "DataStore", "SettingsRepository", "DraftManager", "DraftStore", "send(")) {
            assertFalse(bad, f.contains(bad))
        }
        // S3 reuses the three calls the Drafts screen uses; nothing new was added to the ViewModel for it.
        for (call in listOf("vm.pasteDraft(", "vm.restoreDraft(", "vm.discardDraft(")) assertTrue(call, f.contains(call))
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }.readText()
        assertFalse(manifest.contains("SYSTEM_ALERT_WINDOW"))
    }

    @Test fun theBubbleGrowsIntoTheListAndShrinksBackWithAnimation() {
        val f = src("ui/chat/DraftBubble.kt")
        assertTrue(f.contains("AnimatedContent("))
        assertTrue(f.contains("SizeTransform(clip = true)"))
        assertTrue(f.contains("BackHandler(enabled = expanded) { onExpandedChange(false) }"))
        assertTrue("discard is confirmed before anything is deleted", f.contains("Discard this draft?"))
        assertTrue(f.contains("contentDescription = \"Close drafts\""))
    }

    @Test fun touchTargetsAre48dpAndLabelled() {
        val f = src("ui/chat/DraftBubble.kt")
        assertTrue(f.contains("heightIn(min = 48.dp)"))
        assertTrue(f.contains("contentDescription = DraftBubbleModel.bubbleDescription(count)"))
        assertTrue(f.contains("role = Role.Button"))
        assertFalse("every TextButton in the panel keeps the 48 dp height", Regex("""TextButton\(onClick = [^\n]*\)\s*\{\s*Text\("(Paste|Restore|Manage|Open all)"\)""").findAll(f).any { !it.value.contains("48.dp") })
    }

    @Test fun actionsAreOffWhileAReplyIsWrittenAndRestoreNeedsTheOriginal() {
        assertFalse(DraftBubbleModel.canAct(busy = true, canBind = true))
        assertTrue(DraftBubbleModel.canAct(busy = false, canBind = true))
        assertFalse(DraftBubbleModel.canAct(busy = false, canBind = false))
        assertFalse(DraftBubbleModel.canRestore(false, true, null))
        assertTrue(DraftBubbleModel.canRestore(false, true, "Chat"))
    }

    @Test fun deleteAllWordingAndCounting() {
        val m = DraftsDeleteModel
        assertEquals("Delete 1 draft?", m.confirmTitle(1))
        assertEquals("Delete all 3 drafts?", m.confirmTitle(3))
        assertTrue(m.summary(0, false).startsWith("No drafts"))
        assertTrue("a failed read is not 'no drafts'", m.summary(0, true).contains("could not be read"))
        assertEquals("Deleted 3 drafts.", m.result(3, 0))
        assertEquals("Deleted 1 draft.", m.result(1, 0))
        assertEquals("Deleted 2. 1 could not be deleted and is still in the list.", m.result(3, 1))
        assertEquals("Couldn't delete the drafts. They are still in the list.", m.result(2, 2))
    }

    @Test fun settingsDeleteAllIsConfirmedUsesTheDiscardCallAndTouchesNothingElse() {
        val card = src("ui/settings/DraftsSettingsCard.kt")
        assertTrue(card.contains("vm.discardDraft(id)"))
        assertTrue(card.contains("enabled = drafts.loaded && !drafts.loadFailed && count > 0"))
        assertTrue(card.contains("AlertDialog("))
        for (bad in listOf("DataStore", "SettingsRepository", "File(", "delete()", "deleteRecursively")) assertFalse(bad, card.contains(bad))
        assertTrue(src("ui/settings/SettingsScreens.kt").contains("HubEntry.Drafts -> DraftsSettingsCard(chatVm)"))
    }
}
