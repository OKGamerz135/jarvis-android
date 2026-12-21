package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads ChatScreen.kt as text. It proves the composer is wired to the tested Send/Stop policy and stays inside the
 * single keyboard-padded Column. It does not prove how it looks or that the keyboard behaves; that needs the phone.
 */
class ComposerWiringTest {
    private val t = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant"))
        .first { it.isDirectory }.let { File(it, "ui/chat/ChatScreen.kt").readText() }

    @Test fun oneButtonIsSendOrStopFromThePolicyAndNeverBoth() {
        assertEquals(1, Regex("""FilledIconButton\(""").findAll(t).count())
        assertTrue(t.contains("onClick = if (isStop) onStop else onSend"))
        assertTrue(t.contains("val isStop = action.button == ComposerButton.Stop"))
        assertTrue(t.contains("enabled = action.enabled"))
    }

    @Test fun sendAndStopAreTellApartByNameIconAndColour() {
        assertTrue(t.contains("""if (isStop) "Stop generating" else "Send message""""))
        assertTrue(t.contains("Icons.AutoMirrored.Filled.Send"))
        assertTrue(t.contains("if (isStop) colors.errorContainer else colors.primary"))
        assertTrue(t.contains("if (isStop) colors.onErrorContainer else colors.onPrimary"))
    }

    @Test fun stopCallsTheExistingStopAndOnlyWhenThePolicyAllowsIt() {
        assertTrue(t.contains("a.button == ComposerButton.Stop && a.enabled"))
        assertTrue(t.contains("vm.stop()"))
        assertTrue("the old separate Stop button is gone", !t.contains("OutlinedButton(enabled = !ui.stopping, onClick = vm::stop)"))
    }

    @Test fun onlyTheRoundButtonSendsAndItUsesTheGuardedPath() {
        assertTrue(t.contains("a.button == ComposerButton.Send && a.enabled && vm.send() == SendResult.ACCEPTED"))
        assertEquals("send is called from exactly one place", 1, Regex("""vm\.send\(""").findAll(t).count())
        assertEquals("the guarded submit is reached only from the round button", 1, Regex("""onClick = if \(isStop\) onStop else onSend""").findAll(t).count())
    }

    @Test fun theKeyboardEnterKeyIsANewLineAndCannotSubmit() {
        assertTrue(t.contains("keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default)"))
        assertTrue("no Send IME action anywhere", !t.contains("ImeAction.Send"))
        assertTrue("no keyboard action handler anywhere", !t.contains("KeyboardActions") && !t.contains("keyboardActions"))
        assertTrue("the field is multi-line, never single-line", !t.contains("singleLine = true") && t.contains("maxLines = 6"))
    }

    @Test fun bothDoubleTapGuardsAreRecordedAndTimedOut() {
        assertTrue(t.contains("lastStopPressedAtMs = lastStopAt"))
        assertTrue(t.contains("lastSendAtMs = lastSendAt"))
        assertTrue(t.contains("lastSendAt = SystemClock.elapsedRealtime()"))
        assertTrue(t.contains("lastStopAt = SystemClock.elapsedRealtime()"))
        assertTrue(t.contains("delay(ComposerPolicy.SEND_AFTER_STOP_GUARD_MS + 30)"))
        assertTrue(t.contains("delay(ComposerPolicy.STOP_AFTER_SEND_GUARD_MS + 30)"))
    }

    // DM-01 S1 moved the box text from a screen-local rememberSaveable into the ViewModel's conversation-keyed draft state.
    // The 8000-character limit is unchanged; what is pinned now is that the screen keeps no copy of its own.
    @Test fun inputLimitIsKeptAndTheBoxTextIsOwnedByTheViewModelNotTheScreen() {
        assertTrue(t.contains("onInput = { vm.onComposerInput(ui.conversation.id, it.take(8000)) }"))
        assertTrue(t.contains("val input = drafts.composer.takeIf { it.conversationId == ui.conversation.id }?.text.orEmpty()"))
        assertTrue("no screen-local copy of the text", !t.contains("var input by") && !t.contains("input = \"\""))
        assertTrue("the draft state comes from the ViewModel", t.contains("vm.draftState.collectAsStateWithLifecycle()"))
        assertEquals("the text is passed to the field only from the ViewModel's state", 1, Regex("""vm\.onComposerInput\(""").findAll(t).count())
    }

    @Test fun composerIsInsideTheSingleKeyboardPaddedColumnWithNoExtraInsets() {
        val column = t.indexOf("Column(columnModifier.imePadding())")
        val composer = t.indexOf("ChatComposer(\n                input = input")
        val declaration = t.indexOf("private fun ChatComposer(")
        assertTrue(column in 0 until composer && composer < declaration)
        for (bad in listOf("windowInsetsPadding", "navigationBarsPadding", "safeDrawing", "systemBarsPadding", "imeNestedScroll", "WindowInsets"))
            assertTrue("$bad must not appear in chat", !t.contains(bad))
        assertEquals(1, Regex("""\.imePadding\(\)""").findAll(t).count())
    }

    @Test fun composerSurfaceHasABorderThatChangesOnFocusAndTheRightTouchTarget() {
        assertTrue(t.contains("BorderStroke(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant)"))
        assertTrue(t.contains(".size(48.dp)"))
        assertTrue(t.contains("maxLines = 6"))
        assertTrue(t.contains("shape = JarvisTokens.current.shapes.large"))
    }

    @Test fun theHintFollowsTheSliderMovesOnlyAfterASendAndFades() {
        val chat = File(listOf("src/main/java", "app/src/main/java").first { File(it).isDirectory }, "dev/jarvis/assistant/ui/chat/ChatScreen.kt").readText()
        assertTrue(chat.contains("hint = ComposerPlaceholder.pick(profanity, sentCount, hintStart)"))
        assertEquals("counted in exactly one place, on an accepted send", 1, Regex("""sentCount\+\+""").findAll(chat).count())
        assertTrue(chat.indexOf("sentCount++") > chat.indexOf("vm.send() == SendResult.ACCEPTED"))
        assertTrue(chat.contains("Crossfade(targetState = hint, animationSpec = tween(350)"))
        assertTrue("no timer drives it", !Regex("""LaunchedEffect\([^)]*(hint|sentCount)""").containsMatchIn(chat))
        assertTrue("the old fixed text is gone", !chat.contains("Text(\"Message JARVIS\")"))
    }

    @Test fun aLongHintWrapsAndTheBoxGrowsInsteadOfCuttingIt() {
        val chat = File(listOf("src/main/java", "app/src/main/java").first { File(it).isDirectory }, "dev/jarvis/assistant/ui/chat/ChatScreen.kt").readText()
        val hint = chat.substring(chat.indexOf("private fun HintText("), chat.indexOf("One rounded surface holding"))
        assertTrue(hint.contains("maxLines = 3") && hint.contains("TextOverflow.Ellipsis") && !hint.contains("softWrap = false") && !hint.contains("maxLines = 1"))
        assertTrue("one size, no shrinking", hint.contains("fontSize = 16.sp") && !hint.contains("didOverflowWidth"))
        assertTrue(chat.contains("HintText(it)"))
        assertTrue("plus and round button share the same bottom gap", chat.contains("Modifier.align(Alignment.Bottom).padding(bottom = 4.dp)"))
    }

    @Test fun theWaveformIsAnInertPlaceholderAndNeedsNoPermission() {
        val chat = File(listOf("src/main/java", "app/src/main/java").first { File(it).isDirectory }, "dev/jarvis/assistant/ui/chat/ChatScreen.kt").readText()
        val voice = chat.substring(chat.indexOf("var voiceOpen"), chat.indexOf("FilledIconButton("))
        assertTrue("the waveform sits next to Send, it does not replace it", !chat.contains("showVoice"))
        for (entry in listOf("Camera", "Photos", "Documents", "Other tools")) assertTrue(entry, chat.contains("Text(\"$entry (coming later)\")"))
        assertTrue(voice.contains("Voice (coming later)") && voice.contains("enabled = false"))
        assertTrue("it never sends, records or asks for anything", !voice.contains("onSend") && !voice.contains("vm.") && !voice.contains("RECORD_AUDIO") && !voice.contains("SpeechRecognizer"))
        val manifest = File(listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml").first { File(it).isFile }).readText()
        assertTrue(!manifest.contains("RECORD_AUDIO") && !manifest.contains("android.permission.CAMERA"))
    }

    @Test fun anUnansweredNewestMessageAlwaysOffersRetryUntilAnotherMessageIsSent() {
        val chat = File(listOf("src/main/java", "app/src/main/java").first { File(it).isDirectory }, "dev/jarvis/assistant/ui/chat/ChatScreen.kt").readText()
        assertTrue(chat.contains("onRetryUnsent = if (i == 0 && m.role == ChatRole.USER && ui.conversation.awaitingReply && !ui.generating) ({ vm.retry() }) else null"))
        assertTrue("it does not depend on the error banner", !chat.substring(chat.indexOf("onRetryUnsent = if"), chat.indexOf("onRetryUnsent = if") + 200).contains("problem"))
        assertTrue(chat.contains("Text(\"No reply yet. Retry\""))
    }
}
