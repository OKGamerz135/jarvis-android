package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** D-6a. Source-text checks prove wiring and that protected text is unchanged. They do not prove how the hub looks. */
class SettingsHubWiringTest {
    private fun src(rel: String) = listOf(File("src/main/java/dev/jarvis/assistant/$rel"), File("app/src/main/java/dev/jarvis/assistant/$rel")).first { it.isFile }.readText()
    private val hub get() = src("ui/settings/SettingsScreens.kt")

    @Test fun theHubIsBuiltFromTheGroupedModel() {
        assertTrue(hub.contains("SettingsHubModel.layout.forEach { (group, entries) ->"))
        assertTrue(hub.contains("SectionHeader(group.title)"))
        for (e in HubEntry.entries) assertTrue(e.name, hub.contains("HubEntry.${e.name} ->"))
    }

    @Test fun theProviderCardTextIsExactlyAsBefore() {
        assertTrue(hub.contains("title = \"AI providers\","))
        assertTrue(hub.contains("// The same status model the provider tabs use: configuration and test result are stated separately."))
        assertTrue(hub.contains("vm.registry.all(), keyStates, s.acknowledged.map { it.toId() }.toSet(), testStates, s.provider.toId(), chat.preferredProvider,"))
        assertTrue(hub.contains("onClick = onOpenProvider,"))
    }

    @Test fun theAppearanceSubtitleNeverBlocksAndNeverTouchesStartup() {
        assertTrue(hub.contains("subtitle = SettingsHubModel.appearanceSubtitle(appearance, appearanceThemes),"))
        val body = hub.substringAfter("fun SettingsHubScreen").substringBefore("// ------------------------------------------------- personal intelligence")
        for (banned in listOf("runBlocking", ".first()", "firstOrNull()", "Thread.sleep")) assertFalse(banned, body.contains(banned))
        assertTrue(body.contains("appearanceVm.state.collectAsStateWithLifecycle()"))
        // the hub only reads; it never writes appearance
        assertFalse(body.contains("setMode") || body.contains("useTheme") || body.contains("selectPreset"))
    }

    @Test fun theProviderRegionOfThisFileIsByteIdenticalToTheLastReviewedText() {
        val region = hub.substring(hub.indexOf("fun ProviderScreen"))
        val sha = MessageDigest.getInstance("SHA-256").digest(region.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        assertEquals("ProviderScreen/ProviderContent and the shared provider helpers must not change in D-6", PROVIDER_REGION_SHA256, sha)
    }

    @Test fun theProviderFilesDoNotUseTheNewComponentsOrTheHubModel() {
        for (f in listOf("ui/settings/ProvidersScreen.kt", "ui/settings/ProviderTools.kt")) {
            val t = src(f)
            assertFalse(f, t.contains("assistant.ui.components") || t.contains("SettingsHubModel"))
        }
    }

    private companion object {
        /** SHA-256 of everything from "fun ProviderScreen" to the end of SettingsScreens.kt at 25d7e43 (identical to canonical apart from two helpers removed in D-3b). */
        const val PROVIDER_REGION_SHA256 = "3e4952870edf5a1957039f5c89978bc1aaaf3e6d6a41c2063aea499b1ec13d21"
    }
}
