package dev.jarvis.assistant.ui.tour

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-18 ending: the first-run welcome, the name prompt and the Help text. Rules only; how it looks is checked on the phone. */
class WelcomeModelTest {
    private fun src(path: String) = File("src/main/java/dev/jarvis/assistant/$path").readText()

    @Test fun theWelcomeShowsOnlyOnAFirstRunAndOnlyOncePerLaunch() {
        assertTrue(WelcomeModel.show(onboardingDone = false, endedThisLaunch = false))
        assertFalse("never once it has ended", WelcomeModel.show(false, true))
        assertFalse("never after the tour was finished or skipped", WelcomeModel.show(true, false))
        assertFalse("unknown (not read yet, or unreadable) never shows it", WelcomeModel.show(null, false))
    }

    @Test fun theTourStartsOnlyAfterTheWelcomeEnded() {
        assertFalse(WelcomeModel.startTour(false, welcomeEnded = false, tourStep = -1))
        assertTrue(WelcomeModel.startTour(false, welcomeEnded = true, tourStep = -1))
        assertFalse("not while a tour is already running", WelcomeModel.startTour(false, true, 2))
        assertFalse(WelcomeModel.startTour(true, true, -1))
        assertFalse(WelcomeModel.startTour(null, true, -1))
    }

    @Test fun theWelcomeEndsByItselfAndIsShorterWithoutAnimations() {
        assertEquals(4500L, WelcomeModel.autoEndMs(false))
        assertEquals(2000L, WelcomeModel.autoEndMs(true))
        assertTrue(WelcomeModel.autoEndMs(false) > WelcomeModel.ORB_FADE_MS + WelcomeModel.TEXT_FADE_MS)
    }

    @Test fun theNamePromptAsksOnlyWhileTheNameIsEmptyOrStillTheDefault() {
        assertEquals("sir", AddressPromptModel.DEFAULT)
        assertTrue(AddressPromptModel.shouldAsk("sir"))
        assertTrue(AddressPromptModel.shouldAsk("  sir "))
        assertTrue(AddressPromptModel.shouldAsk(""))
        assertFalse(AddressPromptModel.shouldAsk("Tony"))
        assertFalse("settings not read yet: never asks", AddressPromptModel.shouldAsk(null))
    }

    @Test fun theNameIsCleanedToOneShortLine() {
        assertEquals("Tony", AddressPromptModel.clean("  Tony \n"))
        assertEquals("Tony Stark", AddressPromptModel.clean("Tony\nStark"))
        assertEquals("Tony Stark", AddressPromptModel.clean("Tony \"Stark"))
        assertNull(AddressPromptModel.clean("   "))
        assertNull(AddressPromptModel.clean("\"\n\""))
        assertEquals(30, AddressPromptModel.clean("x".repeat(80))!!.length)
    }

    @Test fun theNamePromptReusesTheExistingSettingAndNeverSavesOnSkip() {
        val main = src("MainActivity.kt")
        assertTrue(main.contains("settingsVm.update { it.copy(addressAs = name) }"))
        assertTrue(main.contains("onNotNow = { askAddress = false }"))
        val dialog = src("ui/tour/AddressPrompt.kt")
        assertFalse("no storage of its own", dialog.contains("DataStore") || dialog.contains("SettingsRepository") || dialog.contains("stringPreferencesKey"))
    }

    @Test fun theHelpTextHasNoWebAddressAndDescribesTheRealScreens() {
        val all = HelpContentAccess.allText()
        assertFalse(all.contains("http", ignoreCase = true) || all.contains("www.", ignoreCase = true))
        for (word in listOf("Personal Intelligence", "Memory", "Drafts", "AI providers", "Appearance", "Diagnostics log", "Future updates")) assertTrue(word, all.contains(word))
        assertTrue(all.contains("Hindi and Marathi are not supported"))
    }

    @Test fun helpIsOneMoreSupportEntryAndTheFontLicenceShipsWithTheApp() {
        assertTrue(src("settings/SettingsHubModel.kt").contains("HubGroup.Support to listOf(HubEntry.Help, HubEntry.Tour,"))
        assertTrue(src("MainActivity.kt").contains("onOpenHelp = { nav = nav.open(Screen.Help) }"))
        assertTrue(File("src/main/res/raw/inter_license.txt").readText().contains("SIL OPEN FONT LICENSE Version 1.1"))
        for (f in listOf("inter_regular", "inter_medium", "inter_semibold")) assertTrue(f, File("src/main/res/font/$f.ttf").length() > 100_000)
        assertTrue(src("ui/theme/Theme.kt").contains("JarvisFonts.family"))
    }

    @Test fun theOrbSettingIsOneNewKeyWithADefaultOfShownAndNothingElseIsTouched() {
        assertEquals("orb_visible", dev.jarvis.assistant.settings.OrbVisibility.KEY_NAME)
        assertTrue(dev.jarvis.assistant.settings.OrbVisibility.DEFAULT)
        val repo = src("settings/SettingsRepository.kt")
        assertTrue(repo.contains("store.edit { it[ORB_VISIBLE] = visible }"))
        assertTrue(repo.contains("it[ORB_VISIBLE] ?: OrbVisibility.DEFAULT"))
        val chat = src("ui/chat/ChatScreen.kt")
        assertTrue("nothing is held back when the orb is off", chat.contains("holdOn = orbVisible && !OrbModel.revealText(0L, reducedMotion)"))
    }
}

private object HelpContentAccess {
    fun allText(): String = dev.jarvis.assistant.settings.HelpContent.sections.joinToString(" ") { it.title + " " + it.lines.joinToString(" ") } +
        dev.jarvis.assistant.settings.HelpContent.KEYS_INTRO + dev.jarvis.assistant.settings.HelpContent.fontLine("Inter", "SIL Open Font License 1.1")
}
