package dev.jarvis.assistant.ui.orb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OrbTest {
    private val main = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private fun src(rel: String) = File(main, rel).readText()

    @Test fun stateFollowsTheRequest() {
        assertEquals(OrbState.Idle, OrbModel.stateFor(generating = false, hasText = false, problem = false))
        assertEquals(OrbState.Thinking, OrbModel.stateFor(true, false, false))
        assertEquals(OrbState.Responding, OrbModel.stateFor(true, true, false))
        assertEquals(OrbState.Error, OrbModel.stateFor(false, false, true))
        assertEquals("a new request wins over an old problem", OrbState.Thinking, OrbModel.stateFor(true, false, true))
    }

    @Test fun nothingIsHeldBackWithoutAnimations() {
        assertTrue("with animations off the answer appears at once", OrbModel.revealText(0, reducedMotion = true))
        assertFalse(OrbModel.revealText(0, reducedMotion = false))
        assertFalse(OrbModel.revealText(OrbModel.MIN_THINKING_MS - 1, false))
        assertTrue(OrbModel.revealText(OrbModel.MIN_THINKING_MS, false))
    }

    @Test fun thinkingIsTheBusiestStateAndErrorStaysStill() {
        for (s in OrbState.entries) assertTrue(OrbModel.glow(s) in 0f..1f)
        assertTrue(OrbModel.speed(OrbState.Thinking) > OrbModel.speed(OrbState.Responding))
        assertTrue(OrbModel.speed(OrbState.Responding) > OrbModel.speed(OrbState.Idle))
        assertTrue(OrbModel.glow(OrbState.Thinking) > OrbModel.glow(OrbState.Idle))
        assertEquals(0f, OrbModel.pulse(OrbState.Error), 0f)
        assertEquals(OrbState.entries.size, OrbState.entries.map { OrbModel.description(it) }.toSet().size)
    }

    @Test fun theOrbIsFiftyPercentBiggerAndTheDotIsTheSizeOfTheText() {
        assertEquals("the owner asked for 5 seconds", 5000L, OrbModel.MIN_THINKING_MS)
        assertEquals("112 dp + 50%", 168, OrbModel.MARBLE_DP)
        assertEquals("96 dp + 50%", 144, OrbModel.THINKING_DP)
        assertEquals("140 dp + 50%", 210, OrbModel.BEHIND_DP)
        assertEquals("one line of chat text is 16 sp", 16, OrbModel.DOT_DP)
        assertEquals("the ball drawn inside the compact box is half its width", OrbModel.DOT_DP * 2, OrbModel.COMPACT_DP)
    }

    @Test fun onALightScreenTheOrbIsDeeperAndLessGlowy() {
        val f = src("ui/orb/JarvisOrb.kt")
        assertTrue(f.contains("val lightScreen = MaterialTheme.colorScheme.background.luminance() > 0.5f"))
        assertTrue(f.contains("lerp(tintAnim, Color.Black, 0.40f)"))
        assertTrue(f.contains("glowAnim * 0.45f"))
        assertTrue("the dark look is unchanged", f.contains("else tintAnim") && f.contains("else glowAnim"))
    }

    @Test fun theShaderIsGuardedAndTheCanvasVersionStaysAsFallback() {
        val f = src("ui/orb/JarvisOrb.kt")
        assertTrue(f.contains("if (Build.VERSION.SDK_INT >= 33) OrbShader.create() else null"))
        assertTrue(f.contains("if (!compact && shader != null && Build.VERSION.SDK_INT >= 33)"))
        assertTrue("the old canvas drawing is still there", f.contains("Brush.sweepGradient("))
        val sh = src("ui/orb/OrbShader.kt")
        for (u in listOf("uniform float2 uSize;", "uniform float uTime;", "uniform float3 uTint;", "uniform float uGlow;", "uniform float uEnergy;", "half4 main(float2 fc)")) assertTrue(u, sh.contains(u))
        assertTrue("a refused shader returns null instead of crashing", sh.contains("catch (_: Exception)"))
        for (bad in listOf("Color(0x", "DataStore", "SettingsRepository")) assertFalse(bad, sh.contains(bad))
    }

    @Test fun theChatScreenUsesItWithoutCoveringTextOrChangingSending() {
        val chat = src("ui/chat/ChatScreen.kt")
        assertTrue(chat.contains("JarvisOrb(OrbState.Idle, Modifier.padding(top = 28.dp))"))
        assertTrue(chat.contains("OrbModel.stateFor(generating = ui.generating, hasText = false, problem = ui.problem != null)"))
        assertTrue("drawn before the list, so the list and its opaque bubbles are on top", chat.indexOf("size = OrbModel.BEHIND_DP.dp") < chat.indexOf("LazyColumn(\n                        state = listState"))
        assertTrue("the waiting orb is behind the list, the flying orb and the dot are in front of it",
            chat.indexOf("ReplyRevealOverlay(reveal, front = false)") < chat.indexOf("LazyColumn(\n                        state = listState") &&
                chat.indexOf("LazyColumn(\n                        state = listState") < chat.indexOf("ReplyRevealOverlay(reveal, front = true)"))
        assertTrue("the thinking note is all the live item shows: the answer is never streamed into it", chat.contains("item(key = \"live\") { LiveBubble(ui.note, gap) }"))
        assertTrue("the answer is held out of the list until the hold is over", chat.contains("all.filter { it.id != hiddenId }"))
        assertTrue(chat.contains("ReplyRevealEffect(reveal, ui.conversation.id, messages, ui.generating, holdOn = orbVisible && !OrbModel.revealText(0L, reducedMotion))"))
        assertTrue("copy and share stay unreachable while the letters are written", chat.contains("detectTapGestures { }"))
        assertTrue("the old delay that only hid streamed text is gone", !chat.contains("wordsRevealed"))
    }

    @Test fun theRevealKeepsTheBubbleSizeAndDoesNotTouchSending() {
        val md = src("ui/chat/MarkdownText.kt")
        assertTrue("unwritten letters are transparent, so the layout never changes", md.contains("SpanStyle(color = Color.Transparent, background = Color.Transparent)"))
        assertTrue(md.contains("layout.getCursorRect("))
        val rr = src("ui/chat/ReplyReveal.kt")
        for (bad in listOf("DataStore", "SettingsRepository", "SharedPreferences", "ChatRunner", "ChatViewModel")) assertFalse(bad, rr.contains(bad))
        assertTrue("replies that are too long appear at once", rr.contains("OrbChoreography.animates(total)"))
        assertTrue("the hold is counted from when the question was sent", rr.contains("OrbChoreography.holdRemainingMs(reveal.sentAtMs"))
    }

    @Test fun theOrbUsesThemeColoursNoAssetsAndNoNewStoredSetting() {
        val f = src("ui/orb/JarvisOrb.kt")
        assertTrue(f.contains("MaterialTheme.colorScheme.primary") && f.contains("MaterialTheme.colorScheme.error"))
        assertTrue(f.contains("rememberReducedMotion()"))
        for (bad in listOf("Color(0x", "painterResource", "R.drawable", "DataStore", "SettingsRepository", "SharedPreferences")) assertFalse(bad, f.contains(bad))
    }
}
