package dev.jarvis.assistant.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads source as text. It proves the welcome screen, banners and dispatch caption are wired as designed and that
 * every existing action and diagnostic text is still there. It does not show how they look or how the keyboard behaves.
 */
class WelcomeAndBannerWiringTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private val chat = File(root, "ui/chat/ChatScreen.kt").readText()
    private val memory = File(root, "ui/chat/MemoryApprovalBanner.kt").readText()
    private val card = File(root, "ui/components/JarvisCard.kt").readText()

    private fun body(src: String, start: String): String {
        val a = src.indexOf(start); require(a >= 0) { start }
        val b = src.indexOf("\n@Composable", a + 1).let { if (it < 0) src.length else it }
        return src.substring(a, b)
    }

    // ---- welcome
    private val welcome get() = body(chat, "private fun WelcomeState(")

    @Test fun welcomeUsesTheApprovedTypographyAndColours() {
        assertTrue(welcome.contains("style = MaterialTheme.typography.headlineLarge,\n            color = MaterialTheme.colorScheme.primary"))
        assertEquals(2, Regex("""style = MaterialTheme\.typography\.bodyLarge,\n\s+color = MaterialTheme\.colorScheme\.onSurfaceVariant""").findAll(welcome).count())
        assertTrue(welcome.contains("semantics { heading() }"))
    }

    @Test fun welcomeShowsTheProviderOrKeepsTheOldSentence() {
        assertTrue(welcome.contains("\"Replying via ${'$'}providerLabel\""))
        assertTrue(welcome.contains("\"At your service. Type a message below. Your replies come from the provider selected in Settings.\""))
        assertTrue(chat.contains("WelcomeState(ui.preferredProvider?.let { vm.labelOf(it) })"))
    }

    @Test fun theSetupPromptIsInTheEmptyChatOnlyWhileNoProviderIsConnected() {
        assertEquals(1, Regex("""if \(providerConnected == false\) SetupPrompt\(onOpenProvider""").findAll(chat).count())
        val a = chat.indexOf("WelcomeState(ui.preferredProvider"); val b = chat.indexOf("SetupPrompt(onOpenProvider")
        assertTrue("it sits in the empty-chat branch, right after the welcome", a in 0 until b && b - a < 200)
        assertTrue("re-read on every return to the screen", chat.contains("LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { providerConnected = null }"))
        assertTrue(!welcome.contains("SetupPrompt"))
    }

    @Test fun copyShareAndTheModelNameSitBelowTheBubbleNotInsideIt() {
        val body = body(chat, "private fun BubbleBody(")
        assertTrue("sentence selection kept", body.contains("SelectionContainer {"))
        for (inside in listOf("MessageMeta", "IconButton", "footer")) assertTrue("not inside the bubble: $inside", !body.contains(inside))
        val bubble = body(chat, "private fun Bubble(")
        assertTrue(bubble.indexOf("BubbleBody(") in 0 until bubble.indexOf("MessageMeta("))
        assertEquals("only finished messages get the row", 1, Regex("""MessageMeta\(""").findAll(chat).count { true } - 1)
        assertTrue("the live (streaming) bubble has no row", !body(chat, "private fun LiveBubble(").contains("MessageMeta"))
        val meta = body(chat, "private fun MessageMeta(")
        assertTrue(meta.contains("clipboard.setText(AnnotatedString(text))"))
        assertTrue(meta.contains("Intent.ACTION_SEND") && meta.contains("\"text/plain\""))
        assertTrue("icon only, with spoken names", meta.contains("contentDescription = if (copied) \"Copied\" else \"Copy message\"") && meta.contains("contentDescription = \"Share message\""))
        assertTrue("Copy and Share are icons; the only text button is the unsent-message Retry", Regex("""TextButton\(""").findAll(meta).count() == 1 && meta.contains("TextButton(onClick = onRetryUnsent"))
        assertTrue("the model name lives in the three-dot menu, not on the row", meta.contains("DropdownMenu(expanded = menuOpen") && meta.contains("Text(modelLine,"))
        assertTrue("the menu shows the time", meta.contains("MessageTime.label("))
        assertTrue("Retry only when the screen offers it", meta.contains("if (onRetry != null) {") && meta.contains("DropdownMenuItem(text = { Text(\"Retry\") }"))
        assertTrue("no Branch or web search entries", !meta.contains("Branch") && !meta.contains("Search the web"))
        assertTrue("only the newest assistant message can retry", chat.contains("onRetry = if (i == 0 && m.role != ChatRole.USER && !ui.generating) vm::regenerateLast else null"))
    }

    @Test fun welcomeIsScrollableCentredAndHasNoFixedSizesOrFakeControls() {
        assertTrue(welcome.contains("verticalScroll(rememberScrollState())"))
        assertTrue(welcome.contains("horizontalAlignment = Alignment.CenterHorizontally"))
        for (bad in listOf(".height(", ".size(", "Button", "Chip", "Image(", "Icon(", "clickable"))
            assertTrue("welcome must not contain $bad", !welcome.contains(bad))
    }

    // ---- banners
    private val problem get() = body(chat, "private fun ProblemBanner(")

    @Test fun problemBannerUsesTheErrorContainerPairForEverything() {
        assertTrue(problem.contains("containerColor = colors.errorContainer"))
        assertTrue(problem.contains("border = BorderStroke(1.dp, colors.error)"))
        assertTrue(!problem.contains("colors.primary") && !problem.contains("colorScheme.primary"))
        assertEquals(5, Regex("""onErrorContainer""").findAll(problem).count().coerceAtMost(5))
    }

    @Test fun problemBannerKeepsEveryActionAndTheLiveRegion() {
        for (s in listOf("\"Retry\"", "\"Open AI providers\"", "\"Dismiss\"", "if (canRetry)", "if (problem.needsSetup)", "onClick = onRetry", "onClick = onOpenProvider", "onClick = onDismiss", "liveRegion = LiveRegionMode.Polite", "problem.details"))
            assertTrue(s, problem.contains(s))
    }

    @Test fun failoverCardStillUsesTheSharedCardWithItsCancelAction() {
        val a = chat.indexOf("ui.failover?.let { f ->"); val block = chat.substring(a, a + 900)
        assertTrue(block.contains("JarvisCard(") && block.contains("vm::cancelFailover") && block.contains("f.announcement") && block.contains("f.disclosure") && block.contains("f.resetNote"))
    }

    @Test fun memoryBannerUsesTheSharedCardAndKeepsItsActions() {
        assertTrue(memory.contains("JarvisCard(") && memory.contains("containerColor = MaterialTheme.colorScheme.secondaryContainer"))
        assertTrue(memory.contains("BorderStroke(1.dp, MaterialTheme.colorScheme.outline)"))
        for (s in listOf("vm.approve(proposal.id)", "vm.dismiss(proposal.id)", "\"Don't save\"", "\"Update\"", "\"Save\"", "Remember this?", "Update what JARVIS remembers?", "Stays on this phone."))
            assertTrue(s, memory.contains(s))
        assertTrue("no raw Card left", !Regex("""\bCard\(""").containsMatchIn(memory.replace("JarvisCard(", "")))
    }

    @Test fun sharedCardTakesAnOptionalBorderAndDefaultsToNone() {
        assertTrue(card.contains("border: BorderStroke? = null"))
        assertEquals(2, Regex("""border = border""").findAll(card).count())
    }

    // ---- dispatch diagnostics
    @Test fun dispatchLinesAreOneMergedMutedBlockWithAllTextKept() {
        val a = chat.indexOf("ui.dispatch?.takeIf { it.mismatch || it.simulated }?.let { d ->"); val block = chat.substring(a, chat.indexOf("val temp = ui.temporaryProvider"))
        assertEquals("one Column holds both lines", 1, Regex("""Column\(""").findAll(block).count())
        assertTrue(block.contains("semantics(mergeDescendants = true)"))
        for (s in listOf("\"Last request: ${'$'}{d.line}\"", "(simulated, nothing sent)", "\"Confirmed by the adapter: ${'$'}{d.stageText}.\"", " WARNING: adapter does not match the provider.", "d.mismatch", "labelSmall"))
            assertTrue(s, block.contains(s))
        assertTrue("muted unless the adapter mismatches", block.contains("if (d.mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant"))
        assertTrue("still inside the chat Column, not moved", chat.indexOf("Column(columnModifier.imePadding())") < a)
    }

    @Test fun theRoutingTraceIsHiddenInANormalChatAndShownOnlyForMismatchOrSimulation() {
        assertEquals("the trace is gated exactly once", 1, Regex("""ui\.dispatch\?\.takeIf \{ it\.mismatch \|\| it\.simulated \}""").findAll(chat).count())
        assertTrue("no ungated dispatch block remains", !chat.contains("ui.dispatch?.let"))
    }

    // ---- large fonts
    @Test fun composerAndBannersHaveNoFixedHeights() {
        val composer = body(chat, "private fun ChatComposer(")
        assertTrue(!composer.contains(".height(") && !composer.contains("fixedHeight"))
        assertTrue(!problem.contains(".height("))
    }
}
