package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Layer 1: pure logic only. Says nothing about persistence on a device or how anything is drawn. */
class AppearanceModeTest {
    @Test fun wireNamesAreStable() {
        assertEquals("appearance_mode", AppearanceCodec.KEY_NAME)
        assertEquals(listOf("System", "Light", "Dark"), AppearanceMode.entries.map { it.wire })
    }

    @Test fun everyModeRoundTrips() {
        for (m in AppearanceMode.entries) assertEquals(m, AppearanceCodec.decode(AppearanceCodec.encode(m)))
    }

    @Test fun missingUnknownAndCorruptValuesAreSystem() {
        for (raw in listOf(null, "", " ", "system", "DARK", "Auto", "Dark ", "\u0000", "Light\nDark", "x".repeat(10_000), "true", "2"))
            assertEquals("raw=<$raw>", AppearanceMode.System, AppearanceCodec.decode(raw))
    }

    @Test fun defaultModeIsSystem() = assertEquals(AppearanceMode.System, JarvisSettings().appearance)

    /** The six combinations of app mode and phone mode. */
    @Test fun sixCombinationsResolveAsExpected() {
        val expected = mapOf(
            Triple(AppearanceMode.System, false, "light") to false,
            Triple(AppearanceMode.System, true, "dark") to true,
            Triple(AppearanceMode.Light, false, "light") to false,
            Triple(AppearanceMode.Light, true, "dark") to false,
            Triple(AppearanceMode.Dark, false, "light") to true,
            Triple(AppearanceMode.Dark, true, "dark") to true,
        )
        assertEquals(6, expected.size)
        for ((k, wantDark) in expected) {
            val r = AppearanceResolver.resolve(k.first, k.second)
            assertEquals("${k.first} on phone ${k.third}", wantDark, r.dark)
            assertNull(r.limit)
        }
    }

    @Test fun lightOnlyThemeShowsLightAndSaysWhy() {
        for (mode in listOf(AppearanceMode.Dark, AppearanceMode.System)) {
            val r = AppearanceResolver.resolve(mode, systemDark = true, supports = ThemeVariants.LightOnly)
            assertEquals(false, r.dark)
            assertEquals(AppearanceLimit.NoDarkVariant, r.limit)
        }
        val ok = AppearanceResolver.resolve(AppearanceMode.Light, systemDark = true, supports = ThemeVariants.LightOnly)
        assertEquals(false, ok.dark); assertNull(ok.limit)
        val sysLight = AppearanceResolver.resolve(AppearanceMode.System, systemDark = false, supports = ThemeVariants.LightOnly)
        assertEquals(false, sysLight.dark); assertNull(sysLight.limit)
    }

    @Test fun darkOnlyThemeShowsDarkAndSaysWhy() {
        for (mode in listOf(AppearanceMode.Light, AppearanceMode.System)) {
            val r = AppearanceResolver.resolve(mode, systemDark = false, supports = ThemeVariants.DarkOnly)
            assertEquals(true, r.dark)
            assertEquals(AppearanceLimit.NoLightVariant, r.limit)
        }
        val ok = AppearanceResolver.resolve(AppearanceMode.Dark, systemDark = false, supports = ThemeVariants.DarkOnly)
        assertEquals(true, ok.dark); assertNull(ok.limit)
    }

    @Test fun resolvingNeverChangesTheSavedChoice() {
        val saved = JarvisSettings(appearance = AppearanceMode.Dark)
        AppearanceResolver.resolve(saved.appearance, systemDark = false, supports = ThemeVariants.LightOnly)
        assertEquals(AppearanceMode.Dark, saved.appearance)
    }
}
