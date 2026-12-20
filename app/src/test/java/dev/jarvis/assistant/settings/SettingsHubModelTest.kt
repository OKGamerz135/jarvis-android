package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsHubModelTest {
    private fun loaded(mode: AppearanceMode) = AppearanceState(mode, AppearanceLoadStatus.Loaded)
    private fun themes(active: String?, status: AppearanceLoadStatus = AppearanceLoadStatus.Loaded, library: LibraryStatus = LibraryStatus.Ok, vararg t: ThemeSpec) =
        ThemeState(active, t.toList(), library, 0, status)

    @Test fun groupsAreInTheApprovedOrderAndEveryEntryAppearsOnce() {
        assertEquals(listOf("Assistant", "Connections", "Look", "Support"), SettingsHubModel.layout.map { it.first.title })
        assertEquals(
            listOf(
                listOf(HubEntry.PersonalIntelligence, HubEntry.Memory, HubEntry.Drafts),
                listOf(HubEntry.Providers),
                listOf(HubEntry.Appearance, HubEntry.AppIcon),
                listOf(HubEntry.Help, HubEntry.Tour, HubEntry.Diagnostics, HubEntry.FutureUpdates, HubEntry.Updates),
            ),
            SettingsHubModel.layout.map { it.second },
        )
        assertEquals(HubEntry.entries.toSet(), SettingsHubModel.layout.flatMap { it.second }.toSet())
        assertEquals(HubEntry.entries.size, SettingsHubModel.layout.flatMap { it.second }.size)
    }

    @Test fun subtitleNamesTheThemeAndTheMode() {
        assertEquals("JARVIS · System", SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.System), themes(null)))
        assertEquals("Ember · Dark", SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Dark), themes("preset:ember")))
        assertEquals("Aurora · Light", SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Light), themes("preset:aurora")))
    }

    @Test fun aCustomThemeIsNamedAndADanglingOneShowsJarvis() {
        val mine = ThemeFixtures.full
        assertEquals("${mine.name} · Dark", SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Dark), themes("custom:${mine.id}", t = arrayOf(mine))))
        assertEquals("JARVIS · Dark", SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Dark), themes("custom:gone", t = arrayOf(mine))))
    }

    @Test fun beforeTheReadsFinishOrWhenTheyFailTheStaticTextIsShown() {
        val fb = SettingsHubModel.APPEARANCE_FALLBACK
        assertEquals("Mode, themes and text size", fb)
        assertEquals(fb, SettingsHubModel.appearanceSubtitle(AppearanceState(), themes(null)))
        assertEquals(fb, SettingsHubModel.appearanceSubtitle(AppearanceState(AppearanceMode.Dark, AppearanceLoadStatus.Failed), themes(null)))
        assertEquals(fb, SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Dark), themes(null, AppearanceLoadStatus.Loading)))
        assertEquals(fb, SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Dark), themes(null, AppearanceLoadStatus.Failed)))
        assertEquals(fb, SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Dark), themes(null, library = LibraryStatus.Corrupt)))
        assertEquals(fb, SettingsHubModel.appearanceSubtitle(loaded(AppearanceMode.Dark), themes(null, library = LibraryStatus.FutureVersion)))
    }

    @Test fun theSubtitleIsAlwaysOneLineOfPlainText() {
        for (m in AppearanceMode.entries) assertTrue(!SettingsHubModel.appearanceSubtitle(loaded(m), themes(null)).contains('\n'))
    }
}
