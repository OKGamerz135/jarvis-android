package dev.jarvis.assistant.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferredOnFirstKeyTest {
    @Test fun firstKeyBecomesThePreferredProvider() {
        val s = JarvisSettings(provider = AiProvider.GEMINI)
        assertEquals(AiProvider.GROQ, PreferredOnFirstKey.apply(s, AiProvider.GROQ, otherProviderHasUsableKey = false).provider)
    }

    @Test fun aSecondKeyNeverSwitchesAwayFromAWorkingProvider() {
        val s = JarvisSettings(provider = AiProvider.GEMINI)
        assertEquals(s, PreferredOnFirstKey.apply(s, AiProvider.GROQ, otherProviderHasUsableKey = true))
    }

    @Test fun savingTheKeyOfTheAlreadyPreferredProviderChangesNothing() {
        val s = JarvisSettings(provider = AiProvider.GROQ)
        assertEquals(s, PreferredOnFirstKey.apply(s, AiProvider.GROQ, false))
    }

    @Test fun aProviderTheUserDisabledIsNeverMadePreferred() {
        val s = JarvisSettings(provider = AiProvider.GEMINI, disabledProviders = setOf(AiProvider.GROQ))
        assertEquals(s, PreferredOnFirstKey.apply(s, AiProvider.GROQ, false))
    }

    @Test fun onlyTheProviderFieldIsEverChanged() {
        val s = JarvisSettings(provider = AiProvider.GEMINI, profanity = 3, addressAs = "boss")
        assertEquals(s.copy(provider = AiProvider.ZAI), PreferredOnFirstKey.apply(s, AiProvider.ZAI, false))
    }

    @Test fun theViewModelAppliesItOnlyAfterAKeyWasReallyStored() {
        val vm = File("src/main/java/dev/jarvis/assistant/settings/SettingsViewModel.kt").readText()
        val block = vm.substringAfter("fun saveKey(").substringBefore("fun removeKey(")
        assertTrue(block.contains("PreferredOnFirstKey.apply("))
        assertTrue("only inside the stored branch", block.indexOf("PreferredOnFirstKey.apply(") > block.indexOf("if (stored)"))
        assertTrue(block.contains("toAiProviderOrNull()"))
    }
}
