package dev.jarvis.assistant.ui.theme

import dev.jarvis.assistant.settings.AppearanceMode
import dev.jarvis.assistant.settings.AppearanceResolver
import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.ThemeFixtures
import dev.jarvis.assistant.settings.ThemeNames
import dev.jarvis.assistant.settings.ThemeRef
import dev.jarvis.assistant.settings.ThemeVariants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ThemePresetsTest {
    private fun c(rgb: Int) = rgb or (0xFF shl 24)
    private val xml = ColorPair(c(0x000000), c(0xF4F8FC))
    private val resolve = { raw: String? -> ThemeResolver.resolve(raw, emptyList(), xml) }

    private fun resFile() = listOf(File("src/main/res/values/colors.xml"), File("app/src/main/res/values/colors.xml")).first { it.isFile }.readText()

    @Test fun theTestBackgroundsAreTheXmlBackgrounds() {
        val x = resFile()
        assertTrue(x.contains("""<color name="jarvis_background_dark">#000000</color>"""))
        assertTrue(x.contains("""<color name="jarvis_background_light">#F4F8FC</color>"""))
    }

    @Test fun theCatalogueIsJarvisPlusAuroraEmberGraphiteInThatOrder() {
        assertEquals(listOf("jarvis", "aurora", "ember", "graphite"), ThemePresets.all.map { it.id })
        assertEquals(listOf("JARVIS", "Aurora", "Ember", "Graphite"), ThemePresets.all.map { it.name })
        assertEquals(ThemeNames.RESERVED, ThemePresets.all.map { it.name })
        assertEquals(ThemePresets.all.size, ThemePresets.ids.size)
    }

    @Test fun seedsAreTheApprovedOnesAndMatchTheD5aAuditFixtures() {
        assertEquals(ThemeFixtures.candidates, listOf(ThemePresets.aurora, ThemePresets.ember, ThemePresets.graphite))
    }

    // ---- JARVIS is byte-identical ------------------------------------------------------------------------------------

    @Test fun jarvisIsExactlyTheShippedLiteralPalettesInBothModes() {
        val j = ThemePresets.jarvis(xml)
        assertEquals(JarvisPalettes.dark(xml.dark), j.dark.roles)
        assertEquals(JarvisPalettes.light(xml.light), j.light.roles)
        assertEquals(ThemeRef.DEFAULT, j.id)
        assertTrue(j.dark.adjustments.isEmpty() && j.light.adjustments.isEmpty())
    }

    @Test fun jarvisChatColoursAreExactlyTheD4Mapping() {
        val j = ThemePresets.jarvis(xml)
        assertEquals(ChatPalette.defaultFor(JarvisPalettes.dark(xml.dark)), j.dark.chat)
        assertEquals(ChatPalette.defaultFor(JarvisPalettes.light(xml.light)), j.light.chat)
    }

    @Test fun theDefaultResolutionIsJarvis() {
        for (raw in listOf(null, "", "garbage", "preset:jarvis", "preset:nonexistent", "custom:gone")) {
            assertEquals(raw.toString(), ThemePresets.jarvis(xml), resolve(raw))
        }
    }

    @Test fun jarvisDoesNotDependOnTheDeriver() {
        // Changing nothing about the seeds' derived output must not be able to move JARVIS: it reads the literals.
        assertNotEquals(ThemeDeriver.derive(ThemePresets.jarvisSeeds(xml), PaletteMode.Light).roles.primary, ThemePresets.jarvis(xml).light.roles.primary)
    }

    // ---- the derived presets -----------------------------------------------------------------------------------------

    @Test fun eachDerivedPresetResolvesToItsOwnSeeds() {
        for (spec in listOf(ThemePresets.aurora, ThemePresets.ember, ThemePresets.graphite)) {
            val r = resolve("preset:${spec.id}")
            assertEquals(ThemeRef.Preset(spec.id), r.id)
            assertEquals(spec.name, r.name)
            assertEquals(ThemeDeriver.derive(spec, PaletteMode.Dark), r.dark)
            assertEquals(ThemeDeriver.derive(spec, PaletteMode.Light), r.light)
        }
    }

    @Test fun derivedPresetsKeepTheirBackgroundsSeparatePerMode() {
        val r = resolve("preset:ember")
        assertEquals(c(0x120A06), r.dark.roles.background)
        assertEquals(c(0xFBF5EF), r.light.roles.background)
    }

    @Test fun presetsAreAllDistinctFromEachOther() {
        val prim = ThemePresets.all.map { resolve("preset:${it.id}").dark.roles.primary }
        assertEquals(prim.size, prim.toSet().size)
    }

    @Test fun aCustomThemeResolvesFromItsSpec() {
        val spec = ThemeFixtures.full
        val r = ThemeResolver.resolve("custom:${spec.id}", listOf(spec), xml)
        assertEquals(ThemeRef.Custom(spec.id), r.id)
        assertEquals(spec.name, r.name)
        assertEquals(spec.textSize, r.textSize)
        assertEquals(ThemeDeriver.derive(spec, PaletteMode.Dark), r.dark)
    }

    @Test fun aDeletedCustomThemeFallsBackToJarvis() {
        assertEquals(ThemePresets.jarvis(xml), ThemeResolver.resolve("custom:${ThemeFixtures.full.id}", emptyList(), xml))
    }

    @Test fun duplicatingAPresetStartsFromItsSeeds() {
        assertEquals(ThemePresets.ember, ThemePresets.specFor("ember", xml))
        assertEquals("JARVIS", ThemePresets.specFor("jarvis", xml)!!.name)
        assertEquals(null, ThemePresets.specFor("nope", xml))
        // JARVIS duplicates are derived approximations: same seeds, but not the hand-tuned light accent.
        val dup = ThemePresets.specFor("jarvis", xml)!!
        assertNotEquals(ThemePresets.jarvis(xml).light.roles.primary, ThemeDeriver.derive(dup, PaletteMode.Light).roles.primary)
    }

    // ---- the full audit over every preset ----------------------------------------------------------------------------

    private fun report(id: String) = ContrastAudit.auditThemes(resolve("preset:$id").let { listOf(it.dark, it.light) })

    @Test fun noPresetHasABlockedPairInEitherVariant() {
        for (p in ThemePresets.all) assertEquals(p.name, emptyList<String>(), report(p.id).blocked.map { "${it.mode} ${it.check.id} %.2f".format(it.ratio) })
    }

    @Test fun jarvisWarningsAreExactlyTheOneKnownBaselineOne() {
        // 19 Dec: the neutral black dark palette lifted Dark outlineVariant to 3:1 on surfaceContainerHighest, so only the Light one remains.
        assertEquals(
            listOf("Light outlineVariant/surfaceContainerHighest"),
            report("jarvis").warnings.map { "${it.mode} ${it.check.id}" },
        )
    }

    @Test fun derivedPresetWarningsAreOnlyTheBubbleDistinction() {
        for (id in listOf("aurora", "ember", "graphite")) {
            val w = report(id).warnings
            assertTrue("$id ${w.map { it.check.id }}", w.all { it.check.group == AuditGroup.Distinction })
        }
    }

    @Test fun everyPresetIsSaveable() {
        for (p in ThemePresets.all) assertTrue(p.name, report(p.id).canSave)
    }

    // ---- all six app-mode x system-mode combinations -------------------------------------------------------------------

    @Test fun everyModeAndSystemCombinationPicksTheRightVariantForEveryPreset() {
        var combos = 0
        for (mode in AppearanceMode.entries) for (systemDark in listOf(false, true)) {
            val expectedDark = when (mode) { AppearanceMode.Dark -> true; AppearanceMode.Light -> false; AppearanceMode.System -> systemDark }
            for (p in ThemePresets.all) {
                val theme = resolve("preset:${p.id}")
                val resolved = AppearanceResolver.resolve(mode, systemDark, theme.supports)
                assertEquals("$mode system=$systemDark ${p.id}", expectedDark, resolved.dark)
                assertEquals(null, resolved.limit)
                val v = theme.variant(resolved.dark)
                assertEquals(if (expectedDark) PaletteMode.Dark else PaletteMode.Light, v.mode)
                assertEquals(if (expectedDark) theme.dark.roles.background else theme.light.roles.background, v.roles.background)
            }
            combos++
        }
        assertEquals(6, combos)
    }

    @Test fun everyPresetSupportsBothVariants() {
        for (p in ThemePresets.all) assertEquals(ThemeVariants.Both, resolve("preset:${p.id}").supports)
    }

    // ---- Theme.kt wiring (source text: proves the default path is untouched, not what is drawn) -----------------------

    private fun themeKt(): String =
        listOf(File("src/main/java/dev/jarvis/assistant/ui/theme/Theme.kt"), File("app/src/main/java/dev/jarvis/assistant/ui/theme/Theme.kt")).first { it.isFile }.readText()

    @Test fun jarvisThemeKeepsTheShippedPathWhenNoThemeIsPassed() {
        val t = themeKt()
        assertTrue(t.contains("theme: ResolvedTheme? = null"))
        assertTrue(t.contains("if (darkTheme) JarvisPalettes.dark(background) else JarvisPalettes.light(background)"))
        assertTrue(t.contains("colorResource(if (darkTheme) R.color.jarvis_background_dark else R.color.jarvis_background_light)"))
        assertTrue(t.contains("remember(darkTheme, background, theme)"))
        assertTrue(t.contains("jarvisTypography(family = JarvisFonts.family, factor = textFactor)"))
        assertTrue(t.contains("typography = typography,"))
    }

    @Test fun theActivityPassesATheme_onlyWhenItIsNotTheDefault() {
        val main = listOf(File("src/main/java/dev/jarvis/assistant/MainActivity.kt"), File("app/src/main/java/dev/jarvis/assistant/MainActivity.kt")).first { it.isFile }.readText()
        assertTrue(main.contains("if (ThemeResolver.isDefault(t.activeRaw, t.themes)) null"))
        assertTrue(main.contains("JarvisTheme(darkTheme = resolve(state, systemDark).dark, theme = theme)"))
    }
}
