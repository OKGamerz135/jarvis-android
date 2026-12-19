package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** D-6b. Source-text checks prove wiring and that every setting still saves through the same calls. They do not prove looks or TalkBack output. */
class PersonalIntelligenceWiringTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant/$rel"), File("app/src/main/java/dev/jarvis/assistant/$rel")).first { it.isFile }.readText()
    private val screen get() = src("ui/settings/SettingsScreens.kt").substringAfter("private fun PersonalIntelligenceContent").substringBefore("// ------------------------------------------------------------ provider")

    @Test fun theOnePageIsGroupedIntoThreeCards() {
        // The owner removed the Personality card, the Tone and Response length chips and the Preferred language field (19 Dec 2026).
        assertEquals(3, Regex("""JarvisCard \{""").findAll(screen).count())
        for (h in listOf("How JARVIS talks", "Name yourself", "Your own instructions")) assertTrue(h, screen.contains("SectionHeader(\"$h\")"))
        for (gone in listOf("SectionHeader(\"Personality\")", "Language and name", "Preferred language", "Response length", "\"Tone\"")) assertFalse(gone, screen.contains(gone))
        assertEquals(1, Regex("""ScreenContainer\(modifier\)""").findAll(screen).count())
    }

    @Test fun everySettingStillSavesThroughTheSameUpdateCalls() {
        for (call in listOf(
            "vm.update { it.copy(profanity = v) }",
            "vm.update { it.copy(addressAs = t) }",
            "vm.update { it.copy(customInstructions = t) }",
        )) assertTrue(call, screen.contains(call))
        assertEquals(3, Regex("""vm\.update \{""").findAll(screen).count())
        // limits are unchanged
        assertTrue(screen.contains("v.take(PromptBuilder.MAX_SHORT_FIELD)"))
        assertTrue(screen.contains("v.take(PromptBuilder.MAX_CUSTOM)"))
    }

    @Test fun slidersUseTheSharedRowWithTheRealLevelRanges() {
        // 19 Dec: the humour slider was merged into the one Humour, roasts and profanity slider.
        assertEquals(1, Regex("""SliderRow\(""").findAll(screen).count())
        assertFalse(screen.contains("Humour.MAX"))
        assertFalse(screen.contains("Humour and sarcasm"))
        assertTrue(screen.contains("max = Profanity.MAX"))
        assertFalse("no bare Slider any more", Regex("""[^a-zA-Z]Slider\(""").containsMatchIn(screen))
    }

    @Test fun sliderRowAnnouncesNameAndLevel() {
        val r = src("ui/components/SliderRow.kt")
        assertTrue(r.contains("contentDescription = title"))
        assertTrue(r.contains("stateDescription = SliderText.state(valueLabel, value, max)"))
        assertTrue(r.contains("steps = (max - 1).coerceAtLeast(0)"))
        assertTrue(r.contains("valueRange = 0f..max.toFloat()"))
        assertTrue(r.contains("onValueChange(Math.round(it))"))
    }

    @Test fun theProfanitySafetyTextIsStillShown() {
        assertTrue(screen.contains("Off by default. Mild and Casual roast without swearing; Savage and Unhinged add"))
        assertTrue(screen.contains("It adapts to your mood: supportive when you're upset, never slurs, threats or hate."))
        assertTrue(screen.contains("Answers stay correct at every level."))
    }

    @Test fun theSliderHelpNoLongerMentionsHindiOrMarathi() {
        // Owner request 19 Dec: the Hindi/Marathi sentence is off the screen. The prompt rules in LanguageGuidance are unchanged.
        assertTrue(!screen.contains("Hindi"))
        assertTrue(!screen.contains("Marathi"))
        // still the one existing slider and the one existing storage field
        assertEquals(1, Regex("""title = "Humour, roasts and profanity"""").findAll(screen).count())
        assertTrue(screen.contains("vm.update { it.copy(profanity = v) }"))
    }

    @Test fun theKeyboardFixAndProviderRegionAreUntouched() {
        val hub = src("ui/settings/SettingsScreens.kt")
        assertTrue(hub.contains("ScreenContainer(modifier) {"))
        val chat = src("ui/chat/ChatScreen.kt")
        assertTrue(chat.contains("Column(columnModifier.imePadding())"))
    }
}
