package dev.jarvis.assistant.ui.tour

import dev.jarvis.assistant.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OnboardingModelTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }
    private fun src(p: String) = File(root, p).readText()
    private val steps = OnboardingModel.steps

    @Test fun theTourStartsByItselfOnlyWhenTheFlagWasReadAndIsFalse() {
        assertTrue(OnboardingModel.shouldAutoStart(false))
        assertFalse("unknown (not read yet, or unreadable) never starts it", OnboardingModel.shouldAutoStart(null))
        assertFalse("done never starts it again", OnboardingModel.shouldAutoStart(true))
    }

    @Test fun stepsGoForwardBackAndEndCleanly() {
        assertEquals(0, OnboardingModel.back(0))
        assertEquals(0, OnboardingModel.back(-5))
        assertEquals(1, OnboardingModel.next(0))
        assertNull("the last step finishes the tour", OnboardingModel.next(steps.lastIndex))
        assertTrue(OnboardingModel.isFirst(0)); assertFalse(OnboardingModel.isFirst(1))
        assertTrue(OnboardingModel.isLast(steps.lastIndex)); assertFalse(OnboardingModel.isLast(0))
        for (i in 1..steps.lastIndex) assertEquals(i - 1, OnboardingModel.back(i))
    }

    @Test fun skippingAPartLandsOnTheNextPartAndNeverSkipsTheFinish() {
        val aiStart = steps.indexOfFirst { it.part == TourPart.Ai }
        val personal = steps.indexOfFirst { it.part == TourPart.Personal }
        val chat = steps.indexOfFirst { it.part == TourPart.Chat }
        val finish = steps.indexOfFirst { it.part == TourPart.Finish }
        assertEquals(personal, OnboardingModel.skipPart(aiStart))
        assertEquals("from the middle of a part too", personal, OnboardingModel.skipPart(personal - 1))
        assertEquals(chat, OnboardingModel.skipPart(personal))
        assertEquals(finish, OnboardingModel.skipPart(chat))
        assertNull(OnboardingModel.skipPart(finish))
        assertNull(OnboardingModel.skipPart(99))
        assertFalse("the welcome and the finish have no part to skip", OnboardingModel.canSkipPart(0) || OnboardingModel.canSkipPart(finish))
        assertTrue(OnboardingModel.canSkipPart(aiStart))
        // a skip from any step always moves forward
        for (i in steps.indices) OnboardingModel.skipPart(i)?.let { assertTrue(it > i) }
    }

    @Test fun partsAreInOrderAndEveryStepIsComplete() {
        assertEquals(TourPart.Welcome, steps.first().part)
        assertEquals(TourPart.Finish, steps.last().part)
        assertEquals(steps.map { it.part }, steps.map { it.part }.sortedBy { it.ordinal })
        for (s in steps) {
            assertTrue(s.title.isNotBlank() && s.body.isNotBlank())
            assertTrue("one short card each: ${s.title}", s.body.length < 260)
            assertTrue(s.screen in setOf(Screen.Home, Screen.Settings, Screen.Providers))
        }
        assertEquals("a step that lights something up is on the screen that has it", Screen.Home, steps.first { it.anchor == TourAnchor.SettingsButton }.screen)
        assertEquals(Screen.Settings, steps.first { it.anchor == TourAnchor.ProvidersRow }.screen)
        assertEquals(Screen.Home, steps.first { it.anchor == TourAnchor.Composer }.screen)
        assertEquals("1 of ${steps.size}", OnboardingModel.counter(0))
        assertEquals("${steps.size} of ${steps.size}", OnboardingModel.counter(steps.lastIndex))
    }

    @Test fun everyAnchorIsMarkedSomewhereOnScreen() {
        val all = listOf("MainActivity.kt", "ui/settings/SettingsScreens.kt", "ui/chat/ChatScreen.kt").joinToString("\n") { src(it) }
        for (a in TourAnchor.entries) assertTrue("$a is never marked", all.contains("tourAnchor(TourAnchor.${a.name})"))
    }

    @Test fun theTourOnlyExplainsAndNeverTouchesSettingsKeysOrProviders() {
        for (f in listOf("ui/tour/OnboardingModel.kt", "ui/tour/TourAnchors.kt", "ui/tour/TourOverlay.kt")) {
            val t = src(f)
            for (bad in listOf("DataStore", "SettingsRepository", "SecureKeyStore", "ProviderId", "OkHttp", "ChatRunner", "ChatViewModel")) assertFalse("$f mentions $bad", t.contains(bad))
        }
        val vm = src("settings/OnboardingViewModel.kt")
        assertTrue(vm.contains("repo.setOnboardingDone(true)"))
        assertEquals("only ever writes done", 1, Regex("""setOnboardingDone\(""").findAll(vm).count())
        val repo = src("settings/SettingsRepository.kt")
        assertEquals(1, Regex("""\[ONBOARDING_DONE\]\s*=""").findAll(repo).count())
        assertTrue(repo.contains("booleanPreferencesKey(\"onboarding_done\")"))
        assertEquals("onboarding_done", OnboardingModel.KEY_NAME)
        assertFalse("not part of the provider settings object", src("settings/JarvisSettings.kt").contains("onboarding"))
    }

    @Test fun theOverlayBlocksTouchesAndMovesBackOneStepWithTheSystemBackButton() {
        val t = src("ui/tour/TourOverlay.kt")
        assertTrue(t.contains("detectTapGestures { }"))
        assertTrue(t.contains("if (OnboardingModel.isFirst(step)) onFinish() else onStep(OnboardingModel.back(step))"))
        assertTrue("Skip tour is on every step but the last", t.contains("if (!last) TextButton(onClick = onSkipAll)"))
        assertTrue("Back is on every step but the first", t.contains("if (!first) TextButton(onClick = onBack)"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("onFinish = { tourStep = -1; onboardingVm.markDone(); askAddress = true }"))
        assertTrue(main.contains("WelcomeModel.startTour(onboarding.done, welcomeEnded, tourStep)") && !main.contains("if (OnboardingModel.shouldAutoStart(onboarding.done) && tourStep < 0)"))
        assertTrue(main.contains("onReplayTour = { tourStep = 0 }"))
    }
}
