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

    @Test fun streamedWordsAreHeldBackForTheMinimumThinkingTime() {
        assertFalse(OrbModel.revealText(0, reducedMotion = false))
        assertFalse(OrbModel.revealText(OrbModel.MIN_THINKING_MS - 1, false))
        assertTrue(OrbModel.revealText(OrbModel.MIN_THINKING_MS, false))
        assertTrue("with animations off nothing is held back", OrbModel.revealText(0, reducedMotion = true))
    }

    @Test fun thinkingIsTheBusiestStateAndErrorStaysStill() {
        for (s in OrbState.entries) assertTrue(OrbModel.glow(s) in 0f..1f)
        assertTrue(OrbModel.speed(OrbState.Thinking) > OrbModel.speed(OrbState.Responding))
        assertTrue(OrbModel.speed(OrbState.Responding) > OrbModel.speed(OrbState.Idle))
        assertTrue(OrbModel.glow(OrbState.Thinking) > OrbModel.glow(OrbState.Idle))
        assertEquals(0f, OrbModel.pulse(OrbState.Error), 0f)
        assertEquals(OrbState.entries.size, OrbState.entries.map { OrbModel.description(it) }.toSet().size)
    }

    @Test fun theOrbIsBigEnoughToSeeAndTheReplyBallIsSmall() {
        assertEquals("the owner asked for 5 seconds", 5000L, OrbModel.MIN_THINKING_MS)
        assertTrue(OrbModel.MARBLE_DP in 96..140)
        assertTrue(OrbModel.THINKING_DP in 80..120)
        assertTrue(OrbModel.COMPACT_DP in 12..24)
        assertTrue(OrbModel.BEHIND_DP in 100..180)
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
        assertTrue(chat.contains("OrbModel.stateFor(generating = false, hasText = false, problem = ui.problem != null)"))
        assertTrue("drawn before the list, so the list and its opaque bubbles are on top", chat.indexOf("size = OrbModel.BEHIND_DP.dp") < chat.indexOf("LazyColumn(\n                        state = listState"))
        assertTrue(chat.contains("LiveBubble(streaming.takeIf { wordsRevealed }, ui.note, gap)"))
        assertTrue(chat.contains("OrbState.Responding, Modifier.padding(top = 14.dp, end = 8.dp), size = OrbModel.COMPACT_DP.dp, compact = true"))
        assertTrue(chat.contains("JarvisOrb(OrbState.Thinking, size = OrbModel.THINKING_DP.dp)"))
        assertTrue("only the display of streamed words is delayed", chat.contains("delay(OrbModel.MIN_THINKING_MS)"))
    }

    @Test fun theOrbUsesThemeColoursNoAssetsAndNoNewStoredSetting() {
        val f = src("ui/orb/JarvisOrb.kt")
        assertTrue(f.contains("MaterialTheme.colorScheme.primary") && f.contains("MaterialTheme.colorScheme.error"))
        assertTrue(f.contains("rememberReducedMotion()"))
        for (bad in listOf("Color(0x", "painterResource", "R.drawable", "DataStore", "SettingsRepository", "SharedPreferences")) assertFalse(bad, f.contains(bad))
    }
}
