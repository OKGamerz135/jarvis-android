package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OrbColorTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private fun src(p: String) = File(root, p).readText()

    @Test fun storedValueRoundTripsAndBadValuesMeanNoChoice() {
        assertEquals("orb_color", OrbColorCodec.KEY_NAME)
        val c = OrbColorCodec.fromWheel(200f, 0.9f)
        assertEquals(0xFF, (c ushr 24) and 0xFF)
        assertEquals(c, OrbColorCodec.decode(OrbColorCodec.encode(c)))
        for (bad in listOf(null, "", "red", "#12345", "#GGGGGG", "12")) assertNull("$bad", OrbColorCodec.decode(bad))
        assertNotNull(OrbColorCodec.decode("#22D3EE"))
    }

    @Test fun theWheelKeepsTheOrbVisibleOnDarkAndLight() {
        for (h in 0..359 step 20) for (s in listOf(0f, 0.5f, 1f)) {
            val hsl = Hsl.of(OrbColorCodec.fromWheel(h.toFloat(), s))
            assertEquals("lightness is fixed", OrbColorCodec.LIGHTNESS, hsl.l, 0.02f)
        }
        assertEquals("out-of-range input is clamped, never thrown on", OrbColorCodec.fromWheel(359.99f, 1f), OrbColorCodec.fromWheel(999f, 5f))
    }

    @Test fun aSavedColourSitsWhereItWasPicked() {
        val (h, s) = OrbColorCodec.toWheel(OrbColorCodec.fromWheel(120f, 0.8f))
        assertEquals(120f, h, 2f)
        assertEquals(0.8f, s, 0.03f)
    }

    @Test fun theOneNewKeyIsWrittenOnItsOwnAndTouchesNothingElse() {
        val repo = src("settings/SettingsRepository.kt")
        assertEquals(1, Regex("""stringPreferencesKey\(OrbColorCodec\.KEY_NAME\)""").findAll(repo).count())
        assertTrue(repo.contains("store.edit { if (argb == null) it.remove(ORB_COLOR) else it[ORB_COLOR] = OrbColorCodec.encode(argb) }"))
        assertEquals("only the one-key writer writes it", 1, Regex("""\[ORB_COLOR\]\s*=""").findAll(repo).count())
        assertFalse("not part of the provider settings object", src("settings/JarvisSettings.kt").contains("orb"))
        assertFalse(src("settings/JarvisSettings.kt").contains("OrbColor"))
        val vm = src("settings/AppearanceViewModel.kt")
        assertTrue("saving waits for a real read", vm.contains("if (!_orbColor.value.loaded) return"))
        assertFalse(vm.contains(".edit"))
    }

    @Test fun theOrbReadsItFromOneAppWideValueAndErrorStaysRed() {
        val orb = src("ui/orb/JarvisOrb.kt")
        assertTrue(orb.contains("if (state == OrbState.Error) MaterialTheme.colorScheme.error else (LocalOrbColor.current ?: MaterialTheme.colorScheme.primary)"))
        assertTrue(src("MainActivity.kt").contains("LocalOrbColor provides orbColor.color?.let { androidx.compose.ui.graphics.Color(it) }"))
        assertTrue(src("ui/settings/AppearanceStudioScreen.kt").contains("OrbColorCard(vm)"))
        val card = src("ui/settings/OrbColorCard.kt")
        assertTrue(card.contains("Use theme colour"))
        for (bad in listOf("DataStore", "SettingsRepository", "ProviderId", "Color(0x")) assertFalse(bad, card.contains(bad))
    }
}
